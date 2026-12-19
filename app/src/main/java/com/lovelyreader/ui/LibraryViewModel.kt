package com.lovelyreader.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lovelyreader.data.LibraryPersistence
import com.lovelyreader.data.LibraryRepository
import com.lovelyreader.data.LibrarySnapshot
import com.lovelyreader.domain.AppTheme
import com.lovelyreader.domain.Book
import com.lovelyreader.domain.BookDetail
import com.lovelyreader.domain.BookStatus
import com.lovelyreader.domain.ChapterContent
import com.lovelyreader.domain.RankingPeriod
import com.lovelyreader.domain.SearchResult
import com.lovelyreader.domain.SourceCapability
import com.lovelyreader.source.BrowsableNovelSource
import com.lovelyreader.source.CategoryBrowseResult
import com.lovelyreader.source.DiscoveryCoordinator
import com.lovelyreader.source.DiscoveryEndpoint
import com.lovelyreader.source.DiscoveryLoadStatus
import com.lovelyreader.source.DiscoveryRequestGate
import com.lovelyreader.source.DiscoveryRotation
import com.lovelyreader.source.IjjxsSource
import com.lovelyreader.source.IxdzsSource
import com.lovelyreader.source.NovelSource
import com.lovelyreader.source.QinkanSource
import com.lovelyreader.source.QisuwangSource
import com.lovelyreader.source.SearchResultMerger
import com.lovelyreader.source.HttpTextClient
import com.lovelyreader.source.collectNovelSearch
import com.lovelyreader.data.CheckedLibrary
import com.lovelyreader.source.SourceHealthLedger
import com.lovelyreader.source.ZxcsSource
import com.lovelyreader.source.normalizedBookIdentity
import com.lovelyreader.source.compatibleWithAny
import com.lovelyreader.source.receiveCategory
import com.lovelyreader.source.searchInteractive
import com.lovelyreader.source.inspectInteractivePage
import com.lovelyreader.source.browseIssue
import com.lovelyreader.source.stableBookId
import com.lovelyreader.sync.ReadingEvent
import com.lovelyreader.sync.ReadingEventType
import com.lovelyreader.sync.ReadingLogSync
import com.lovelyreader.ui.downloadBookWithFallback
import com.lovelyreader.ui.navigation.nextReaderRoute
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class ShelfSortMode {
    Default, ByProgress, ByTitle
}

/** Schedules persistence exactly once; file I/O remains inside [LibraryPersistence]. */
internal fun persistLibrarySnapshot(
    scope: CoroutineScope,
    persistence: LibraryPersistence,
    snapshot: () -> LibrarySnapshot
): Job = scope.launch {
    persistence.save(snapshot())
}

internal class LibraryViewModel(
    private val repository: LibraryRepository,
    private val persistence: LibraryPersistence,
    private val sync: ReadingLogSync,
    private val downloadScheduler: BookDownloadScheduler
) : ViewModel() {

    private fun interactiveClient(interval: Long = 1200) = HttpTextClient(
        minimumIntervalMillis = interval, connectTimeoutMillis = 6000,
        readTimeoutMillis = 8000, closeConnectionOnCancellation = true,
        responseInspector = ::inspectInteractivePage
    )
    // Downloads retain their longer, independent budgets in BookDownloadWorker.
    private val sources = listOf(
        IxdzsSource(interactiveClient(300)), IjjxsSource(interactiveClient()),
        QisuwangSource(interactiveClient(), interactiveClient()),
        QinkanSource(interactiveClient(), interactiveClient()),
        ZxcsSource(interactiveClient(), interactiveClient())
    )
    private val sourceHealth = SourceHealthLedger()
    private val _sourceStatus = MutableStateFlow<Map<String,String>>(emptyMap())
    val sourceStatus = _sourceStatus.asStateFlow()
    private var lastTerm = ""
    private var lastCategory: String? = null
    private val found = linkedMapOf<String,List<SearchResult>>()
    private val picks = linkedMapOf<String,List<SearchResult>>()
    private val _catalog = MutableStateFlow<List<SearchResult>>(emptyList())
    val catalog = _catalog.asStateFlow()
    private fun rememberRows(items: List<SearchResult>) {
        if (items.isNotEmpty()) _catalog.value = indexCatalog(_catalog.value,items)
    }
    private fun status(id:String, text:String) {
        _sourceStatus.value = _sourceStatus.value + (id to text)
    }

    fun retrySource(id:String) {
        if (id !in bookSourceNames || _isSearching.value || lastTerm.isBlank()) return
        performSearch(lastTerm,id)
    }
    private val discoveryRotation = DiscoveryRotation()
    private val discoveryCoordinator = DiscoveryCoordinator(discoveryRotation)

    private val _screen = MutableStateFlow<Screen>(Screen.Shelf)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _shelfBooks = MutableStateFlow<List<Book>>(emptyList())
    val shelfBooks: StateFlow<List<Book>> = _shelfBooks.asStateFlow()

    private val _searchResults = MutableStateFlow<List<SearchResult>>(emptyList())
    val searchResults: StateFlow<List<SearchResult>> = _searchResults.asStateFlow()

    private val _rankingResults = MutableStateFlow<List<SearchResult>>(emptyList())
    val rankingResults: StateFlow<List<SearchResult>> = _rankingResults.asStateFlow()

    private val _randomResults = MutableStateFlow<List<SearchResult>>(emptyList())
    val randomResults: StateFlow<List<SearchResult>> = _randomResults.asStateFlow()

    private val _searchMessage = MutableStateFlow(WarmPhrases.searchIdle.random())
    val searchMessage: StateFlow<String> = _searchMessage.asStateFlow()

    private val _rankingMessage = MutableStateFlow("打开首页精选时会刷新真实来源。")
    val rankingMessage: StateFlow<String> = _rankingMessage.asStateFlow()

    private val _randomMessage = MutableStateFlow("选择类型后会从真实来源随机换一批，默认全部。")
    val randomMessage: StateFlow<String> = _randomMessage.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _isLoadingRanking = MutableStateFlow(false)
    val isLoadingRanking: StateFlow<Boolean> = _isLoadingRanking.asStateFlow()

    private val _isLoadingRandom = MutableStateFlow(false)
    val isLoadingRandom: StateFlow<Boolean> = _isLoadingRandom.asStateFlow()

    private val _isRandomExhausted = MutableStateFlow(false)
    val isRandomExhausted: StateFlow<Boolean> = _isRandomExhausted.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _searchSeed = MutableStateFlow("")
    val searchSeed: StateFlow<String> = _searchSeed.asStateFlow()

    private var searchJob: Job? = null
    private var rankingJob: Job? = null
    private var randomJob: Job? = null
    private var searchRunId = 0
    private val rankingGate = DiscoveryRequestGate()
    private val randomGate = DiscoveryRequestGate()

    private val _selectedDetail = MutableStateFlow<BookDetail?>(null)
    val selectedDetail: StateFlow<BookDetail?> = _selectedDetail.asStateFlow()

    private val _readerChapter = MutableStateFlow<ChapterContent?>(null)
    val readerChapter: StateFlow<ChapterContent?> = _readerChapter.asStateFlow()

    private val _isLoadingChapter = MutableStateFlow(false)
    val isLoadingChapter: StateFlow<Boolean> = _isLoadingChapter.asStateFlow()

    private val _chapterLoadAttempted = MutableStateFlow(false)
    val chapterLoadAttempted: StateFlow<Boolean> = _chapterLoadAttempted.asStateFlow()

    private val _lastReaderBookId = MutableStateFlow<String?>(null)
    val lastReaderBookId: StateFlow<String?> = _lastReaderBookId.asStateFlow()

    private val _downloadStatuses = MutableStateFlow<Map<String, BookDownloadStatus>>(emptyMap())
    val downloadStatuses: StateFlow<Map<String, BookDownloadStatus>> = _downloadStatuses.asStateFlow()

    private val _downloadingBookIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingBookIds: StateFlow<Set<String>> = _downloadingBookIds.asStateFlow()
    private val downloadWatchJobs = mutableMapOf<String, Job>()

    private val _syncConfigured = MutableStateFlow(sync.isConfigured)
    val syncConfigured: StateFlow<Boolean> = _syncConfigured.asStateFlow()

    private val _syncMessage = MutableStateFlow("")
    val syncMessage: StateFlow<String> = _syncMessage.asStateFlow()

    private val _appTheme = MutableStateFlow(AppTheme.Warm)
    val appTheme: StateFlow<AppTheme> = _appTheme.asStateFlow()

    var libraryReady by androidx.compose.runtime.mutableStateOf(false)
        private set
    var libraryError by androidx.compose.runtime.mutableStateOf(false)
        private set

    init { restoreOnStartup() }

    fun restoreOnStartup() {
        libraryError = false
        viewModelScope.launch {
            try {
                persistence.load()?.let { snapshot ->
                    repository.restoreChecked(withContext(Dispatchers.Default) { CheckedLibrary(snapshot) })
                }
            } catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                libraryError = true
                return@launch
            }
            _appTheme.value = repository.appTheme
            _shelfBooks.value = repository.bookshelf()
            _downloadStatuses.value = repository.bookshelf().associate { book ->
                book.id to when {
                    isBookReady(book.id) -> {
                        BookDownloadStatus(DownloadState.Ready, 100)
                    }
                    repository.partialChaptersFor(book.id).isNotEmpty() -> {
                        val cached = repository.partialChaptersFor(book.id)
                        BookDownloadStatus(
                            DownloadState.Downloading,
                            0,
                            "已缓存 ${cached.size} 章，点击继续"
                        )
                    }
                    else -> BookDownloadStatus()
                }
            }
            _shelfBooks.value.filterNot { LOCAL_TXT in it.sourceIds }.forEach { watchDownload(it.id) }
            libraryReady = true
        }
    }

    fun setSyncEnabled(enabled: Boolean) {
        sync.setEnabled(enabled)
    }

    fun updateSyncCredentials(token: String, gistId: String) {
        sync.githubToken = token.trim()
        sync.gistId = gistId.trim()
        _syncConfigured.value = sync.isConfigured
        _syncMessage.value = if (sync.isConfigured) "已保存 GitHub 凭证" else "Token 或 Gist ID 为空"
    }

    fun clearSyncMessage() {
        _syncMessage.value = ""
    }

    fun clearSyncAuth() {
        sync.clearAuth()
        _syncConfigured.value = false
    }

    fun isBookReady(bookId: String): Boolean {
        if (bookId in _downloadingBookIds.value) return false
        val content = repository.offlineChapterFor(bookId)?.content ?: return false
        // Restore and worker ingestion validate the exact string before publishing.
        // Opening a multi-megabyte book must not reparse all its HTML on Main.
        return if (repository.bookById(bookId)?.sourceIds?.contains(LOCAL_TXT) == true)
            content.isNotEmpty() else content.length >= 500
    }

    fun openShelf() {
        cancelDiscoveryJobs()
        recordReaderExitProgress()
        _screen.value = Screen.Shelf
    }

    fun clearBookSearchHistory() {
        _searchHistory.value = emptyList()
        _catalog.value = emptyList()
    }

    fun openSearch() {
        recordReaderExitProgress()
        _searchSeed.value = ""
        _screen.value = Screen.Search
    }

    fun openSearchFor(author: String) {
        val query = author.trim()
        recordReaderExitProgress()
        _searchSeed.value = query
        _screen.value = Screen.Search
        performSearch(query)
    }

    fun openReader() {
        recordReaderExitProgress()
        val bookId = _lastReaderBookId.value?.takeIf(::isBookReady)
            ?: repository.bookshelf().firstOrNull { isBookReady(it.id) }?.id
        if (bookId == null) return
        val current = _screen.value
        if (current is Screen.Reader && current.bookId == bookId) return
        _lastReaderBookId.value = bookId
        _readerChapter.value = null
        _chapterLoadAttempted.value = false
        _isLoadingChapter.value = true
        _screen.value = Screen.Reader(bookId)
    }

    fun openAudioBooks() {
        recordReaderExitProgress()
        _screen.value = Screen.AudioBooks
    }

    fun openNotes() {
        recordReaderExitProgress()
        _screen.value = Screen.Settings
    }

    fun navigateBack() {
        nextReaderRoute(_screen.value)?.let { destination ->
            if (destination == Screen.Shelf) cancelDiscoveryJobs()
            _screen.value = destination
        }
    }

    private fun recordReaderExitProgress() {
        val current = _screen.value
        if (current is Screen.Reader) {
            val bookId = current.bookId
            val percent = progressFor(bookId)
            repository.bookById(bookId)?.let { book ->
                recordEvent(ReadingEventType.READ_PROGRESS, book = book, progressPercent = percent)
            }
        }
    }

    fun navigateToDetail(result: SearchResult) {
        repository.markSeenBook(result.title, result.author)
        persist()
        _selectedDetail.value = null
        _readerChapter.value = null
        _chapterLoadAttempted.value = false
        _screen.value = Screen.Detail(result)
    }

    private var readingOrigin: Screen = Screen.Shelf

    fun closeReader() {
        recordReaderExitProgress()
        _screen.value = readingOrigin
        readingOrigin = Screen.Shelf
    }

    fun navigateToReader(bookId: String) {
        readingOrigin = when (val from = _screen.value) {
            Screen.Search, is Screen.Detail -> from
            else -> Screen.Shelf
        }
        _lastReaderBookId.value = bookId
        _readerChapter.value = null
        _chapterLoadAttempted.value = false
        _isLoadingChapter.value = true
        _screen.value = Screen.Reader(bookId)
        repository.bookById(bookId)?.let { book ->
            val percent = progressFor(bookId)
            recordEvent(ReadingEventType.OPEN_BOOK, book = book, progressPercent = percent)
        }
    }

    fun clearReaderState() {
        _readerChapter.value = null
        _chapterLoadAttempted.value = false
    }

    fun clearLastReaderBookId() {
        _lastReaderBookId.value = null
    }

    @Suppress("UNUSED_PARAMETER")
    fun retryPicks(id: String) {
        val category = lastCategory ?: return
        if (!_isLoadingRanking.value) refreshRanking(RankingPeriod.MONTH,category,id)
    }

    fun refreshRanking(period: RankingPeriod, category: String = "全部", only: String? = null) {
        cancelDiscoveryJobs()
        val requestId = rankingGate.begin()
        _isLoadingRanking.value = true
        if (only == null) _sourceStatus.value = emptyMap()
        if (category != lastCategory) { picks.clear(); _rankingResults.value = emptyList() }
        lastCategory = category
        _rankingMessage.value = if (category == "全部") {
            "正在从各来源首页刷新精选。"
        } else {
            "正在从真实分类页刷新「$category」精选。"
        }
        rankingJob = viewModelScope.launch {
            try {
                val sourceResults = sources.mapNotNull { source ->
                    if (source !is BrowsableNovelSource || (only != null && source.sourceId != only)) return@mapNotNull null
                    if (only == null && !sourceHealth.canRequest(source.sourceId)) {
                        status(source.sourceId,"稍后重试")
                        return@mapNotNull null
                    }
                    status(source.sourceId,"查询中")
                    source to (source as BrowsableNovelSource)
                }.map { (source,browse) ->
                    async {
                        val result = receiveCategory(viewModelScope, if (only == null) 10_000 else 32_000) {
                            withContext(Dispatchers.Default) {
                                if (category == "全部") browse.homepageFeatured()
                                else browse.categoryBrowse(category, 1)
                            }
                        }
                        if (!rankingGate.isCurrent(requestId)) return@async source.sourceId to result
                        when (result) {
                            is CategoryBrowseResult.Success -> {
                                sourceHealth.recordSuccess(source.sourceId)
                                status(source.sourceId,"精选 · ${result.items.size} 本")
                                rememberRows(result.items)
                                picks[source.sourceId] = result.items
                                val seen = repository.seenBookIdentities()
                                _rankingResults.value = SearchResultMerger.merge(picks.values.flatten())
                                    .filterNot { compatibleWithAny(normalizedBookIdentity(it), seen) }
                            }
                            is CategoryBrowseResult.Failure -> {
                                sourceHealth.recordFailure(source.sourceId,result.reason)
                                status(source.sourceId, browseIssue(result.reason))
                            }
                            CategoryBrowseResult.Unsupported -> status(source.sourceId,"无此分类")
                        }
                        source.sourceId to result
                    }
                }
                .awaitAll()
                if (rankingGate.isCurrent(requestId)) {
                    val successes = sourceResults.mapNotNull { (_, result) -> result as? CategoryBrowseResult.Success }
                    val failures = sourceResults.count { it.second is CategoryBrowseResult.Failure }
                    val seenBooks = repository.seenBookIdentities()
                    _rankingResults.value = SearchResultMerger.merge(picks.values.flatten())
                        .filterNot { compatibleWithAny(normalizedBookIdentity(it), seenBooks) }
                    _rankingMessage.value = when {
                        _rankingResults.value.isNotEmpty() && successes.isEmpty() -> "部分来源未连接，保留上次的精选"
                        sourceResults.isEmpty() && sources.any { !sourceHealth.canRequest(it.sourceId) } ->
                            "来源暂时不可用，请稍后重试；这不是“没有找到”。"
                        successes.isEmpty() && failures > 0 -> sourceResults.mapNotNull { (id, result) ->
                            val failure = result as? CategoryBrowseResult.Failure ?: return@mapNotNull null
                            val reason = browseIssue(failure.reason)
                            "${sources.first { it.sourceId == id }.displayName}  ·  $reason"
                        }.joinToString("\n")
                        successes.isEmpty() -> "没有来源能精确提供「$category」分类，不会回退到近似栏目。"
                        _rankingResults.value.isEmpty() -> if (category == "全部") {
                            "来源首页当前没有未读的精选内容。"
                        } else {
                            "「$category」当前没有未读的分类精选。"
                        }
                        failures > 0 || successes.any { it.partialFailure } -> {
                            "已保留可用来源的 ${_rankingResults.value.size} 条精选，部分来源暂时连接失败。"
                        }
                        category == "全部" -> "已刷新 ${_rankingResults.value.size} 条来源首页精选。"
                        else -> "已从真实分类页刷新 ${_rankingResults.value.size} 条「$category」精选。"
                    }
                }
            } finally {
                if (rankingGate.isCurrent(requestId)) _isLoadingRanking.value = false
            }
        }
    }

    fun refreshRandomBrowse(category: String) {
        cancelDiscoveryJobs()
        val requestId = randomGate.begin()
        _isLoadingRandom.value = true
        _isRandomExhausted.value = false
        _randomResults.value = emptyList()
        _randomMessage.value = "正在从真实来源按「$category」随机拉取。"
        randomJob = viewModelScope.launch {
            val endpoints = sources.mapNotNull { source ->
                val browse = source as? BrowsableNovelSource ?: return@mapNotNull null
                DiscoveryEndpoint(source.sourceId) { requestedCategory, page ->
                    receiveCategory(viewModelScope, 8_000) {
                        withContext(Dispatchers.Default) { browse.categoryBrowse(requestedCategory, page) }
                    }
                }
            }
            try {
                val outcome = discoveryCoordinator.load(
                    category = category,
                    sources = endpoints,
                    seenTitles = repository.seenTitles(),
                    seenBooks = repository.seenBookIdentities(),
                    seed = requestId,
                    isCurrent = { randomGate.isCurrent(requestId) }
                )
                if (randomGate.isCurrent(requestId)) {
                    rememberRows(outcome.items)
                    _randomResults.value = outcome.items
                    _isRandomExhausted.value = outcome.status == DiscoveryLoadStatus.EXHAUSTED
                    _randomMessage.value = when (outcome.status) {
                        DiscoveryLoadStatus.SUCCESS -> "已从「$category」真实分类页换来 ${outcome.items.size} 本；本轮不会重复。"
                        DiscoveryLoadStatus.PARTIAL_SUCCESS -> {
                            if (outcome.items.isEmpty()) "部分来源暂时连接失败，浏览进度和历史已保留。"
                            else "已保留可用来源的 ${outcome.items.size} 本，部分来源暂时连接失败。"
                        }
                        DiscoveryLoadStatus.FAILURE -> "来源网络请求失败，请稍后重试；浏览进度和去重历史均已保留。"
                        DiscoveryLoadStatus.UNSUPPORTED -> "没有来源能精确提供「$category」分类，不会回退到近似栏目。"
                        DiscoveryLoadStatus.EXHAUSTED -> "「$category」本轮已经看完，不会自动重复；可点“重新开始”重置。"
                        DiscoveryLoadStatus.NO_NEW_ITEMS -> "这一页没有未展示过的新书，页码已继续向后；再点一次换一批。"
                        DiscoveryLoadStatus.SOURCE_UNAVAILABLE -> "来源暂时不可用，请稍后重试；这不是“没有找到”。"
                        DiscoveryLoadStatus.STALE -> return@launch
                    }
                }
            } finally {
                if (randomGate.isCurrent(requestId)) _isLoadingRandom.value = false
            }
        }
    }

    fun restartRandomBrowse(category: String) {
        cancelDiscoveryJobs()
        discoveryRotation.reset(category)
        refreshRandomBrowse(category)
    }

    fun cancelDiscoveryLoads() {
        cancelDiscoveryJobs()
    }

    private fun cancelDiscoveryJobs() {
        _sourceStatus.value = _sourceStatus.value.mapValues { (_, text) -> stoppedStatus(text) }
        if (_isSearching.value) _searchMessage.value = stoppedMessage(_searchResults.value.size)
        if (_isLoadingRanking.value) _rankingMessage.value = stoppedMessage(_rankingResults.value.size)
        if (_isLoadingRandom.value) _randomMessage.value = stoppedMessage(_randomResults.value.size)
        // Invalidate delivery before cancellation can synchronously run a job's finally block.
        searchRunId += 1
        rankingGate.begin()
        randomGate.begin()
        searchJob?.cancel()
        rankingJob?.cancel()
        randomJob?.cancel()
        _isSearching.value = false
        _isLoadingRanking.value = false
        _isLoadingRandom.value = false
    }

    fun performSearch(query: String, only: String? = null) {
        cancelDiscoveryJobs()
        val runId = ++searchRunId
        if (lastTerm != query) {
            found.clear()
            _searchResults.value = emptyList()
            lastTerm = query
        }
        if (query.isBlank()) {
            _searchMessage.value = WarmPhrases.searchIdle.random()
            return
        }
        if (only == null) {
            _sourceStatus.value = emptyMap()
            _searchHistory.value = (listOf(query) + _searchHistory.value.filter { it != query }).take(8)
            recordEvent(ReadingEventType.SEARCH, keyword = query)
        }
        _isSearching.value = true
        _searchMessage.value = "正在查询书源"
        val byId = sources.filter { if (only != null) it.sourceId == only else sourceHealth.canRequest(it.sourceId) }
            .associateBy { it.sourceId }
        if (only == null) sources.filterNot { it.sourceId in byId }.forEach { status(it.sourceId,"稍后重试") }
        byId.keys.forEach { status(it,"查询中") }
        searchJob = viewModelScope.launch {
            try {
                val batch = collectNovelSearch(viewModelScope, byId.keys.toList(),
                    if (only == null) 12_000L else 32_000L,
                    report = { id, rows, error, done ->
                        if (searchRunId == runId) {
                            rememberRows(rows)
                            if (error == null || rows.isNotEmpty()) found[id] = rows
                            _searchResults.value = SearchResultMerger.merge(found.values.flatten())
                            status(id, when {
                                error != null && !found[id].isNullOrEmpty() -> "保留 ${found[id]?.size} 本 · $error"
                                error != null -> error
                                !done -> "已找到 ${rows.size} 本"
                                rows.isEmpty() -> "未匹配"
                                else -> "找到 ${rows.size} 本"
                            })
                        }
                    }) { id, publish ->
                    withContext(Dispatchers.Default) {
                        searchInteractive { byId.getValue(id).searchWithProgress(query, publish) }
                    }
                }
                if (searchRunId == runId) {
                    batch.completed.forEach(sourceHealth::recordSuccess)
                    batch.failed.forEach { sourceHealth.recordFailure(it, batch.reasons[it] ?: "查询失败") }
                    val count = _searchResults.value.size
                    _searchMessage.value = when {
                        count > 0 && (batch.failed.isNotEmpty() || (only==null && byId.size<sources.size)) ->
                            "部分站点未响应，保留 $count 本可用结果"
                        count > 0 -> "找到 $count 本"
                        byId.isEmpty() -> "书源暂时不可用，可单独重试。"
                        batch.completed.isEmpty() -> "书源网络暂时不可用，请单独重试。"
                        batch.failed.isNotEmpty() -> "暂未找到，部分书源连接失败。"
                        else -> "没有找到匹配的作品，试试书名或作者。"
                    }
                }
            } finally { if (searchRunId == runId) _isSearching.value = false }
        }
    }

    fun startDownloadToShelf(
        result: SearchResult, preferredBook: Book? = null, keepBrowsing: Boolean = false
    ) {
        val existing = repository.bookById(result.shelfKey)
            ?: preferredBook?.let { repository.bookById(it.id) }
        // A detail response can correct title or author. Keep the search row's identity
        // for a new addition, and always retain the ID (and progress) of an existing book.
        val book = existing ?: preferredBook?.let { if (keepBrowsing) it.copy(id=result.shelfKey) else it }
            ?: result.toBook()
        if (book.id in _downloadingBookIds.value || (existing != null && isBookReady(book.id))) return
        repository.addToShelf(book)
        _shelfBooks.value = repository.bookshelf()
        repository.markSeenBook(book.title, book.author)
        repository.rebindChapter(book.id,result.bookUrl)
        if (existing == null) recordEvent(ReadingEventType.ADD_SHELF, book = book, sourceId = result.sourceId)
        if (!keepBrowsing) {
            _selectedDetail.value = null
            _readerChapter.value = null
            _chapterLoadAttempted.value = false
            _lastReaderBookId.value = book.id
        }
        updateDownloadStatus(book.id, BookDownloadStatus(DownloadState.Downloading, 1, "准备下载"))
        _downloadingBookIds.value = _downloadingBookIds.value + book.id
        if (!keepBrowsing) _screen.value = Screen.Shelf

        // Save the shelf snapshot before WorkManager starts. A worker may be
        // launched immediately, so an asynchronous persist after enqueue can
        // otherwise race with the worker's initial restore.
        viewModelScope.launch {
            runCatching {
                persistence.saveShelfEntry(repository.snapshot(), book.id)
                downloadScheduler.enqueue(
                    BookDownloadWorkInput(
                        bookId = book.id,
                        bookTitle = book.title,
                        author = book.author,
                        result = result
                    )
                )
                watchDownload(book.id)
            }.onFailure { error ->
                _downloadingBookIds.value = _downloadingBookIds.value - book.id
                updateDownloadStatus(
                    book.id,
                    BookDownloadStatus(
                        state = DownloadState.Failed,
                        percent = 0,
                        message = "无法开始下载：${error.message.orEmpty()}"
                    )
                )
            }
        }
    }

    fun retryDownload(book: Book) {
        val sourceUrl = repository.progressFor(book.id)?.chapterUrl.orEmpty()
        if (sourceUrl.isNotBlank()) {
            startDownloadToShelf(book.toSearchResult(sourceUrl), book)
        }
    }

    fun deleteBook(bookId: String) {
        downloadScheduler.cancel(bookId)
        downloadWatchJobs.remove(bookId)?.cancel()
        val book = repository.bookById(bookId)
        repository.deleteBook(bookId)
        _shelfBooks.value = repository.bookshelf()
        _downloadStatuses.value = _downloadStatuses.value - bookId
        if (_lastReaderBookId.value == bookId) {
            _lastReaderBookId.value = null
            _readerChapter.value = null
            _chapterLoadAttempted.value = false
        }
        _downloadingBookIds.value = _downloadingBookIds.value - bookId
        viewModelScope.launch { persistence.saveShelfEntry(repository.snapshot(), bookId) }
        book?.let { recordEvent(ReadingEventType.DELETE_BOOK, book = it) }
    }

    fun loadDetail(result: SearchResult) {
        viewModelScope.launch {
            val source = sources.firstOrNull { it.sourceId == result.sourceId }
            val detail = source?.loadDetailOrFallback(result)
            if (_screen.value == Screen.Detail(result)) _selectedDetail.value = detail
        }
    }

    fun loadChapter(bookId: String) {
        viewModelScope.launch {
            _isLoadingChapter.value = true
            _chapterLoadAttempted.value = false
            _readerChapter.value = if (isBookReady(bookId)) repository.offlineChapterFor(bookId) else null
            _chapterLoadAttempted.value = true
            _isLoadingChapter.value = false
        }
    }

    fun updateProgress(bookId: String, percent: Int, lastReadIndex: Int, textOffset: Int) {
        val existing = repository.progressFor(bookId)
        if (existing != null && existing.percent == percent && existing.lastReadIndex == lastReadIndex &&
            existing.textOffset == textOffset) return
        repository.updateProgress(
            bookId = bookId,
            chapterUrl = existing?.chapterUrl ?: _readerChapter.value?.url.orEmpty(),
            percent = percent,
            lastReadIndex = lastReadIndex,
            lastReadOffset = existing?.takeIf { it.lastReadIndex == lastReadIndex }?.lastReadOffset ?: 0,
            textOffset = textOffset
        )
        persist()
        // 阅读进度不再每次滚动都上报，只在打开书和退出阅读器时各记录一次。
    }

    suspend fun importLocal(story: LocalStory): Book {
        check(libraryReady)
        val book = story.book
        val existing = repository.bookById(book.id)
        if (existing != null && isBookReady(book.id)) return existing
        repository.addToShelf(book)
        repository.cacheOfflineChapter(book.id, story.chapter)
        if (repository.progressFor(book.id) == null) repository.updateProgress(book.id, story.chapter.url, 0)
        _shelfBooks.value = repository.bookshelf()
        _lastReaderBookId.value = book.id
        updateDownloadStatus(book.id, BookDownloadStatus(DownloadState.Ready, 100))
        persistence.saveShelfEntry(repository.snapshot(), book.id)
        return book
    }

    fun marks(bookId: String) = repository.bookmarksFor(bookId)

    fun removeMark(mark: com.lovelyreader.domain.Bookmark) {
        repository.removeBookmark(mark)
        persist()
    }

    fun saveMark(bookId: String, mark: StarMark) {
        if (marks(bookId).any { it.label == mark.label() }) return
        repository.addBookmark(com.lovelyreader.domain.Bookmark(bookId, _readerChapter.value?.url.orEmpty(), mark.label()))
        persist()
    }

    fun addBookmark(bookId: String) {
        repository.addBookmark(
            com.lovelyreader.domain.Bookmark(
                bookId = bookId,
                chapterUrl = _readerChapter.value?.url ?: repository.progressFor(bookId)?.chapterUrl.orEmpty()
            )
        )
        persist()
        repository.bookById(bookId)?.let { book ->
            recordEvent(ReadingEventType.ADD_BOOKMARK, book = book)
        }
    }

    private val _shelfSortMode = MutableStateFlow(ShelfSortMode.Default)
    val shelfSortMode: StateFlow<ShelfSortMode> = _shelfSortMode.asStateFlow()

    fun setShelfSortMode(mode: ShelfSortMode) {
        _shelfSortMode.value = mode
    }

    fun bookshelf(): List<Book> = repository.bookshelf()

    fun sortBooks(books: List<Book>, mode: ShelfSortMode): List<Book> {
        return when (mode) {
            ShelfSortMode.ByProgress -> books.sortedByDescending { progressFor(it.id) }
            ShelfSortMode.ByTitle -> books.sortedBy { it.title }
            // 默认把后加入的书放顶部，方便找到刚下载/添加的书
            ShelfSortMode.Default -> books.reversed()
        }
    }

    fun sortedBookshelf(): List<Book> = sortBooks(_shelfBooks.value, _shelfSortMode.value)
    fun progressFor(bookId: String): Int = repository.progressFor(bookId)?.percent ?: 0
    fun lastReadPositionFor(bookId: String) = repository.progressFor(bookId)
    fun readerPreferences(): Pair<Int, Boolean> = repository.readerPreferences()
    fun updateReaderFontSize(fontSize: Int) {
        if (fontSize == repository.readerPreferences().first) return
        repository.updateReaderPreferences(fontSize = fontSize)
        persist()
    }

    fun readerLineSpacing(): Int = repository.readerLineSpacing()

    fun updateReaderLineSpacing(lineSpacing: Int) {
        if (lineSpacing == repository.readerLineSpacing()) return
        repository.updateReaderPreferences(lineSpacing = lineSpacing)
        persist()
    }
    fun updateReaderNightMode(nightMode: Boolean) {
        if (nightMode == repository.readerPreferences().second) return
        repository.updateReaderPreferences(nightMode = nightMode)
        persist()
    }

    fun setAppTheme(theme: AppTheme) {
        _appTheme.value = theme
        repository.updateReaderPreferences(theme = theme)
        persist()
    }

    fun bookById(bookId: String): Book? = repository.bookById(bookId)
    fun notes(): List<String> = repository.husbandNotes().map { it.message }

    fun snapshotForBackup(): LibrarySnapshot = repository.snapshot()

    suspend fun restoreBackup(snapshot: LibrarySnapshot) {
        check(libraryReady && downloadingBookIds.value.isEmpty()) { "请等书籍下载完成后再合并" }
        val merged = persistence.importBooks(repository.snapshot(), snapshot)
        repository.restoreChecked(withContext(Dispatchers.Default) { CheckedLibrary(merged) })
        _appTheme.value = repository.appTheme
        _shelfBooks.value = repository.bookshelf()
        _downloadStatuses.value = repository.bookshelf().associate { book ->
            book.id to if (isBookReady(book.id)) {
                BookDownloadStatus(DownloadState.Ready, 100)
            } else {
                BookDownloadStatus()
            }
        }
    }

    fun downloadStatusFor(bookId: String): BookDownloadStatus {
        return _downloadStatuses.value[bookId] ?: if (isBookReady(bookId)) {
            BookDownloadStatus(DownloadState.Ready, 100)
        } else {
            BookDownloadStatus()
        }
    }

    private fun updateDownloadStatus(bookId: String, status: BookDownloadStatus) {
        _downloadStatuses.value = _downloadStatuses.value + (bookId to status)
    }

    private fun watchDownload(bookId: String) {
        downloadWatchJobs.remove(bookId)?.cancel()
        downloadWatchJobs[bookId] = viewModelScope.launch {
            var handledFinal = false
            downloadScheduler.observe(bookId).collect { task ->
                val finished = task.state == BookDownloadTaskState.SUCCEEDED ||
                    task.state == BookDownloadTaskState.FAILED || task.state == BookDownloadTaskState.CANCELLED
                if (!finished) updateDownloadStatus(bookId, task.progress)
                if (task.state == BookDownloadTaskState.ENQUEUED ||
                    task.state == BookDownloadTaskState.RUNNING
                ) {
                    _downloadingBookIds.value = _downloadingBookIds.value + bookId
                }
                if (finished) {
                    if (!handledFinal) {
                        handledFinal = true
                        // Only absorb this worker's changes. Never reset other books or marks.
                        // WorkManager also replays completed jobs on cold start.
                        // Skip a second disk load and parse if restore already supplied the text.
                        if (!isBookReady(bookId)) {
                            val fresh = persistence.loadBook(bookId)?.let { snapshot ->
                                withContext(Dispatchers.Default) { CheckedLibrary(snapshot).snapshot }
                            }
                            if (fresh != null && repository.bookById(bookId) != null) {
                                repository.acceptDownload(bookId, fresh)
                            }
                        }
                        _shelfBooks.value = repository.bookshelf()
                    }
                    _downloadingBookIds.value = _downloadingBookIds.value - bookId
                    updateDownloadStatus(bookId, when {
                        isBookReady(bookId) -> BookDownloadStatus(DownloadState.Ready, 100, "可以阅读")
                        task.state == BookDownloadTaskState.SUCCEEDED -> BookDownloadStatus(DownloadState.Failed, message = "正文不完整，请重试")
                        else -> task.progress
                    })
                }
            }
        }
    }

    private fun recordEvent(
        type: ReadingEventType,
        book: Book? = null,
        progressPercent: Int = 0,
        keyword: String = "",
        sourceId: String = "",
        note: String = ""
    ) {
        if (!sync.isEnabled) return
        val event = ReadingEvent(
            type = type,
            deviceName = sync.currentDeviceName(),
            bookTitle = book?.title ?: "",
            bookAuthor = book?.author ?: "",
            progressPercent = progressPercent,
            keyword = keyword,
            sourceId = sourceId,
            note = note
        )
        viewModelScope.launch {
            runCatching { sync.syncEvent(event) }
        }
    }

    private fun persist() {
        viewModelScope.launch { persistence.saveReadingState(repository.snapshot()) }
    }

    private fun SearchResult.toBook(): Book {
        return Book(
            id = shelfKey,
            title = title,
            author = author,
            status = BookStatus.UNKNOWN,
            summary = summary,
            coverUrl = coverUrl,
            sourceIds = listOf(sourceId)
        )
    }

    private fun Book.toSearchResult(bookUrl: String): SearchResult {
        return SearchResult(
            sourceId = sourceIds.firstOrNull().orEmpty(),
            title = title,
            author = author,
            bookUrl = bookUrl,
            summary = summary,
            coverUrl = coverUrl,
            capabilities = setOf(SourceCapability.READ_CHAPTER)
        )
    }

    private suspend fun NovelSource.loadDetailOrFallback(result: SearchResult): BookDetail {
        return withTimeoutOrNull(12_000) {
            runCatching { getBookDetail(result.bookUrl) }.getOrNull()
        } ?: BookDetail(
            book = result.toBook(),
            sourceUrl = result.bookUrl,
            latestChapter = result.latestChapter,
            offlineLabel = "暂不支持站内下载"
        )
    }
}

internal val SearchResult.shelfKey: String
    get() = stableBookId(sourceId, title, author)
