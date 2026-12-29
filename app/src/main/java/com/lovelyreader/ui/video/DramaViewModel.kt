package com.lovelyreader.ui.video

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lovelyreader.video.DownloadResult
import com.lovelyreader.video.hasActiveCopy
import com.lovelyreader.video.videoDownloadHash
import com.lovelyreader.video.VideoDownloadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.lovelyreader.video.VideoDownloadTask
import com.lovelyreader.video.VideoLibraryRepository
import com.lovelyreader.video.VideoRootResolution
import com.lovelyreader.video.VideoRootResolutionStatus
import com.lovelyreader.video.VideoSiteAdapter
import com.lovelyreader.video.VideoSiteResolver
import com.lovelyreader.video.VideoSearchPageException
import com.lovelyreader.video.VideoSiteRoot
import com.lovelyreader.video.VideoSource
import com.lovelyreader.video.VideoTitle
import com.lovelyreader.video.VideoTitleDetail
import com.lovelyreader.video.mergeVideoTitleMetadata
import com.lovelyreader.video.VideoEpisode
import com.lovelyreader.video.VideoMediaLink
import com.lovelyreader.video.VideoRecentViewing
import com.lovelyreader.video.matchesSavedTab
import com.lovelyreader.video.VideoWatchItem
import com.lovelyreader.video.VideoLibraryTransfer
import com.lovelyreader.video.latestNumberedVideoEpisode
import com.lovelyreader.video.videoPageRoute
import com.lovelyreader.video.watchSource
import com.lovelyreader.video.watchSourceId
import com.lovelyreader.video.videoWatchTitleKey
import com.lovelyreader.video.isTransientVideoNetworkFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.URI
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/** Injectable boundary around [VideoSiteResolver] so the screen never depends on fetching details. */
fun interface DramaRootResolver {
    suspend fun resolve(): VideoRootResolution
}

fun interface DramaDownloadEnqueuer {
    fun enqueue(url: String): DownloadResult
}

/** Metadata-only library operations required by the drama UI. */
interface DramaLibrary {
    fun selectedSourceId(titleId: String): String?
    fun selectSource(titleId: String, sourceId: String)
    fun recordViewing(title: VideoTitle, source: VideoSource, episode: VideoEpisode)
    fun recentViewing(): VideoRecentViewing?
    fun recentViewingHistory(): List<VideoRecentViewing> = recentViewing()?.let(::listOf).orEmpty()
    fun recordSearchQuery(query: String) = Unit
    fun searchHistory(): List<String> = emptyList()
    fun clearSearchHistory() = Unit
    fun watchlist(): List<VideoWatchItem> = emptyList()
    fun toggleWatchTitle(title: VideoTitle, now: Long): Boolean = false
    fun removeWatchItem(id: String) = Unit
    fun acknowledgeWatchUpdate(id: String) = Unit
    fun observeWatchItem(item: VideoWatchItem, source: String?, latest: Int?, now: Long) = Unit
    fun episodePosition(title: VideoTitle, source: VideoSource, episode: VideoEpisode): Long = 0L
    fun recordEpisodePosition(title: VideoTitle, source: VideoSource, episode: VideoEpisode, position: Long, now: Long) = Unit
    fun mergeTransfer(transfer: VideoLibraryTransfer) = Unit
    fun exportTransfer(): VideoLibraryTransfer = VideoLibraryTransfer()
    fun recordSourceResult(titleId: String, sourceId: String, success: Boolean)
    fun orderSources(titleId: String, sources: List<VideoSource>): List<VideoSource>
    fun enqueueDownload(titleId: String, sourceId: String, episodeId: String, directUrl: String): VideoDownloadTask
    fun downloadQueue(): List<VideoDownloadTask>
    fun registerDownload(task: VideoDownloadTask, replaceHash: String?)
    fun applyDownloadStates(updated: List<VideoDownloadTask>)
}

/** Like runCatching, but never converts coroutine cancellation into a user-facing error. */
private suspend fun <T> runCatchingCancellable(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (error: TimeoutCancellationException) {
    Result.failure(error)
} catch (error: CancellationException) {
    throw error
} catch (error: Throwable) {
    Result.failure(error)
}

internal fun classifyDramaRequestError(error: Throwable): DramaRequestError = when {
    error is TimeoutCancellationException -> DramaRequestError.Network
    generateSequence(error) { it.cause }.any { it is javax.net.ssl.SSLException } ->
        DramaRequestError.TargetTls
    isTransientVideoNetworkFailure(error) -> DramaRequestError.Network
    else -> DramaRequestError.Unavailable
}

/** Never silently start a different episode just because it occupies the same list index. */
internal fun matchingPlaybackEpisode(current: VideoEpisode, candidates: List<VideoEpisode>): VideoEpisode? {
    candidates.firstOrNull { it.label.trim().equals(current.label.trim(), ignoreCase = true) }?.let { return it }
    val currentNumber = dramaEpisodeDisplayLabel(current.label).toLongOrNull() ?: return null
    return candidates.firstOrNull { dramaEpisodeDisplayLabel(it.label).toLongOrNull() == currentNumber }
}

class VideoLibraryDramaStore(
    private val repository: VideoLibraryRepository
) : DramaLibrary {
    override fun selectedSourceId(titleId: String): String? = repository.selectedSourceId(titleId)

    override fun selectSource(titleId: String, sourceId: String) {
        repository.selectSource(titleId, sourceId)
    }

    override fun recordViewing(title: VideoTitle, source: VideoSource, episode: VideoEpisode) {
        repository.recordViewing(title, source, episode, repository.episodePosition(title, source, episode), System.currentTimeMillis())
    }

    override fun recentViewing(): VideoRecentViewing? = repository.recentViewing()

    override fun recentViewingHistory(): List<VideoRecentViewing> = repository.recentViewingHistory()

    override fun watchlist(): List<VideoWatchItem> = repository.watchlist()
    override fun toggleWatchTitle(title: VideoTitle, now: Long): Boolean = repository.toggleWatchTitle(title, now)
    override fun removeWatchItem(id: String) = repository.removeWatchItem(id)
    override fun acknowledgeWatchUpdate(id: String) = repository.acknowledgeWatchUpdate(id)
    override fun observeWatchItem(item: VideoWatchItem, source: String?, latest: Int?, now: Long) =
        repository.observeWatchItem(item, source, latest, now)
    override fun episodePosition(title: VideoTitle, source: VideoSource, episode: VideoEpisode): Long =
        repository.episodePosition(title, source, episode)
    override fun recordEpisodePosition(title: VideoTitle, source: VideoSource, episode: VideoEpisode, position: Long, now: Long) =
        repository.recordEpisodePosition(title, source, episode, position, now)
    override fun mergeTransfer(transfer: VideoLibraryTransfer) = repository.mergeTransfer(transfer)
    override fun exportTransfer() = repository.exportTransfer()

    override fun recordSearchQuery(query: String) {
        repository.recordSearchQuery(query)
    }

    override fun searchHistory(): List<String> = repository.searchHistory()

    override fun clearSearchHistory() {
        repository.clearSearchHistory()
    }

    override fun recordSourceResult(titleId: String, sourceId: String, success: Boolean) {
        repository.recordSourceResult(titleId, sourceId, success)
    }

    override fun orderSources(titleId: String, sources: List<VideoSource>): List<VideoSource> {
        val ordered = repository.orderSources(titleId, sources.map(VideoSource::id))
        return ordered.mapNotNull { id -> sources.firstOrNull { it.id == id } }
    }

    override fun enqueueDownload(
        titleId: String,
        sourceId: String,
        episodeId: String,
        directUrl: String
    ): VideoDownloadTask = repository.enqueueDownload(titleId, sourceId, episodeId, directUrl)

    override fun downloadQueue(): List<VideoDownloadTask> = repository.downloadQueue()
    override fun registerDownload(task: VideoDownloadTask, replaceHash: String?) = repository.registerDownload(task, replaceHash)
    override fun applyDownloadStates(updated: List<VideoDownloadTask>) = repository.applyDownloadStates(updated)
}

data class DramaRootUiState(
    val root: VideoSiteRoot? = null,
    val isRefreshing: Boolean = false,
    val isUsingCachedRoot: Boolean = false,
    val message: String = "片源地址尚未检查"
)

data class DramaSearchUiState(
    val isLoading: Boolean = false,
    val results: List<VideoTitle> = emptyList(),
    val message: String = "输入剧名后开始找剧",
    val error: DramaRequestError? = null,
    val canRetry: Boolean = false
)

data class DramaDetailUiState(
    val detail: VideoTitleDetail? = null,
    val isLoading: Boolean = false,
    val message: String = "请选择一部剧查看播放源",
    val error: DramaRequestError? = null,
    val canRetry: Boolean = false
)

data class DramaPlaybackUiState(
    val titleName: String? = null,
    val episode: VideoEpisode? = null,
    val media: VideoMediaLink? = null,
    val posterUrl: String? = null,
    val isLoading: Boolean = false,
    val message: String = "",
    val initialPositionMs: Long = 0L,
    val playbackToken: Int = 0,
    val restoringEpisode: String? = null,
    /** Stable across verified in-place transfers, distinct on a new user request. */
    val sessionToken: Int = playbackToken,
    /** Retry from the help sheet resolves the episode again and must also refresh WebView. */
    val refreshWebPage: Boolean = false
)

/**
 * Owns only drama state. The host app can opt into it later without changing the
 * novel shelf's navigation or state model.
 */
class DramaViewModel(
    private val rootResolver: DramaRootResolver?,
    private val siteAdapter: VideoSiteAdapter?,
    private val library: DramaLibrary,
    private val downloadEnqueuer: DramaDownloadEnqueuer?,
    private val coroutineScope: CoroutineScope? = null,
    private val searchTimeoutMillis: Long = DRAMA_SEARCH_TIMEOUT_MILLIS,
    private val inspectDownloads: (suspend (List<VideoDownloadTask>) -> List<VideoDownloadTask>)? = null
) : ViewModel() {
    private val _rootStatus = MutableStateFlow(DramaRootUiState())
    val rootStatus: StateFlow<DramaRootUiState> = _rootStatus.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow(DramaSearchUiState())
    val searchResults: StateFlow<DramaSearchUiState> = _searchResults.asStateFlow()

    private val _selectedTitle = MutableStateFlow(DramaDetailUiState())
    val selectedTitle: StateFlow<DramaDetailUiState> = _selectedTitle.asStateFlow()

    private val _selectedSource = MutableStateFlow<VideoSource?>(null)
    val selectedSource: StateFlow<VideoSource?> = _selectedSource.asStateFlow()

    private val _sourceEpisodes = MutableStateFlow<List<VideoEpisode>>(emptyList())
    val sourceEpisodes: StateFlow<List<VideoEpisode>> = _sourceEpisodes.asStateFlow()

    private val _selectedEpisodeIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedEpisodeIds: StateFlow<Set<String>> = _selectedEpisodeIds.asStateFlow()

    private val _downloadTasks = MutableStateFlow(library.downloadQueue())
    val downloadTasks: StateFlow<List<VideoDownloadTask>> = _downloadTasks.asStateFlow()

    private val _playback = MutableStateFlow(DramaPlaybackUiState())
    val playback: StateFlow<DramaPlaybackUiState> = _playback.asStateFlow()

    private val _recentViewing = MutableStateFlow(library.recentViewing())
    val recentViewing: StateFlow<VideoRecentViewing?> = _recentViewing.asStateFlow()

    private val _recentViewingHistory = MutableStateFlow(library.recentViewingHistory())
    val recentViewingHistory: StateFlow<List<VideoRecentViewing>> = _recentViewingHistory.asStateFlow()

    private val _searchHistory = MutableStateFlow(library.searchHistory())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _watchlist = MutableStateFlow(library.watchlist())
    val watchlist: StateFlow<List<VideoWatchItem>> = _watchlist.asStateFlow()
    private val _watchlistRefreshing = MutableStateFlow(false)
    val watchlistRefreshing: StateFlow<Boolean> = _watchlistRefreshing.asStateFlow()
    private val _watchlistMessage = MutableStateFlow("")
    val watchlistMessage: StateFlow<String> = _watchlistMessage.asStateFlow()
    private var playbackOwner: PlaybackOwner? = null
    internal var routeHistory = PlaybackHistory()
    private var attemptedEpisodeTitle: Pair<String, String>? = null
    private val attemptedPlaybackSources = linkedSetOf<String>()

    private var rootRequest = 0
    private var searchRequest = 0
    private var detailRequest = 0
    private var episodesRequest = 0
    private var playbackRequest = 0
    private var searchJob: Job? = null
    private val searchGate = Mutex()
    private var pendingResumeViewing: VideoRecentViewing? = null
    private var pendingSearchQuery: String? = null
    private var pendingTitle: VideoTitle? = null
    private var pendingSourceId: String? = null
    private var pendingSourcePreservesPlayback = false
    private var pendingPlaybackEpisode: VideoEpisode? = null
    private val unavailablePlaybackSources = linkedSetOf<String>()
    private var lastOpenedTitle: VideoTitle? = null
    internal val openingTitle: VideoTitle? get() = lastOpenedTitle
    private val scope: CoroutineScope
        get() = coroutineScope ?: viewModelScope

    init {
        refreshRoot()
    }

    fun refreshRoot() {
        val request = ++rootRequest
        val resolver = rootResolver
        if (resolver == null) {
            _rootStatus.value = DramaRootUiState(message = "片源地址解析服务暂不可用。")
            return
        }
        _rootStatus.value = _rootStatus.value.copy(isRefreshing = true, message = "正在更新片源地址…")
        scope.launch {
            val resolution = runCatchingCancellable { resolver.resolve() }.getOrElse {
                VideoRootResolution(null, VideoRootResolutionStatus.UNAVAILABLE, "片源地址刷新失败。")
            }
            if (request == rootRequest) {
                _rootStatus.value = resolution.toUiState()
                pendingResumeViewing?.let { recent ->
                    pendingResumeViewing = null
                    resumeViewing(recent)
                }
                pendingSearchQuery?.let { query ->
                    pendingSearchQuery = null
                    search(query, recordHistory = false)
                }
                pendingTitle?.let { title ->
                    pendingTitle = null
                    openTitle(title)
                }
                pendingSourceId?.let { sourceId ->
                    pendingSourceId = null
                    val preservePlayback = pendingSourcePreservesPlayback
                    pendingSourcePreservesPlayback = false
                    _selectedTitle.value.detail?.sources?.firstOrNull { it.id == sourceId }
                        ?.let { source -> selectSource(source, preservePlayback) }
                }
                refreshWatchlist(force = false)
            }
        }
    }

    // Only a single, explicit catalogue pick can take this shortcut. A manual query,
    // a retry, or leaving the finder must never open a detail screen on its own.
    private var cataloguePick: Pair<String, Int>? = null

    internal fun findCatalogueTitle(title: String, year: Int?) {
        search(title, recordHistory = true)
        cataloguePick = year?.let { title.trim() to it }
    }

    internal fun cancelCataloguePick() { cataloguePick = null }

    internal fun takeCatalogueMatch(current: DramaSearchUiState): VideoTitle? {
        val (title, year) = cataloguePick ?: return null
        if (current !== searchResults.value || current.isLoading) return null
        cancelCataloguePick()
        if (title != searchQuery.value.trim() || current.error != null || current.canRetry) return null
        return exactCatalogueResult(title, year, current.results)
    }

    /** Records a deliberate search before starting its network request. */
    fun submitSearch(query: String) {
        search(query, recordHistory = true)
    }

    /**
     * Search remains the compatibility entry point used by the host and ranking
     * bridge. Calls made by those surfaces are deliberate submissions. Retries
     * and root-refresh continuations use the private flag to avoid duplicates.
     */
    fun search(query: String) {
        search(query, recordHistory = true)
    }

    private fun search(query: String, recordHistory: Boolean) {
        if (recordHistory) cancelCataloguePick()
        _searchQuery.value = query
        pendingSearchQuery = null
        searchJob?.cancel()
        val request = ++searchRequest
        val root = rootStatus.value.root
        val adapter = siteAdapter
        val trimmedQuery = query.trim()
        if (recordHistory && trimmedQuery.isNotBlank()) {
            library.recordSearchQuery(trimmedQuery)
            _searchHistory.value = library.searchHistory()
        }
        if (trimmedQuery.isBlank()) {
            _searchResults.value = DramaSearchUiState(message = "输入剧名后开始找剧")
            return
        }
        if (root == null && rootStatus.value.isRefreshing) {
            pendingSearchQuery = trimmedQuery
            _searchResults.value = DramaSearchUiState(isLoading = true, message = "正在连接片源后搜索…")
            return
        }
        if (root == null || adapter == null) {
            _searchResults.value = DramaSearchUiState(
                message = dramaHomeAvailabilityMessage(rootStatus.value) ?: "片源地址尚未就绪，请稍后再试。",
                error = DramaRequestError.Unavailable,
                canRetry = true
            )
            return
        }
        _searchResults.value = DramaSearchUiState(isLoading = true, message = dramaStatusCopy(DramaStatus.Searching))
        searchJob = scope.launch {
            val result = runCatchingCancellable {
                withTimeout(searchTimeoutMillis.coerceAtLeast(1L)) {
                    searchGate.withLock {
                        val generation = rootRequest
                        try {
                            adapter.search(root, trimmedQuery)
                        } catch (failure: Exception) {
                            // A move while the app is open can invalidate both a cached homepage
                            // and its form action. Discover once, then submit a fresh form only to
                            // a different, verified catalogue. Never replay a redirecting POST.
                            val resolver = rootResolver
                            if (resolver == null || failure is kotlinx.coroutines.CancellationException ||
                                failure is com.lovelyreader.video.VideoHttpResponseException ||
                                (failure !is java.io.IOException && failure !is IllegalArgumentException) ||
                                request != searchRequest || rootStatus.value.isRefreshing) throw failure
                            val refreshed = resolver.resolve()
                            val next = refreshed.root
                            if (generation != rootRequest || request != searchRequest ||
                                refreshed.status != com.lovelyreader.video.VideoRootResolutionStatus.RESOLVED ||
                                next == null || next.url == root.url) throw failure
                            _rootStatus.value = refreshed.toUiState()
                            adapter.search(next, trimmedQuery)
                        }
                    }
                }
            }
            if (request == searchRequest) {
                _searchResults.value = result.fold(
                    onSuccess = { results ->
                        DramaSearchUiState(
                            results = results,
                            message = if (results.isEmpty()) dramaStatusCopy(DramaStatus.NoSearchResults) else "找到 ${results.size} 部剧集"
                        )
                    },
                    onFailure = { error ->
                        val requestError = classifyDramaRequestError(error)
                        DramaSearchUiState(
                            message = if (error is VideoSearchPageException) {
                                "搜索结果暂时无法确认，请重试"
                            } else {
                                dramaRequestErrorCopy(requestError)
                            },
                            error = requestError,
                            canRetry = true
                        )
                    }
                )
            }
        }
    }

    /** Repeats the last search without treating the prior failure as an empty catalogue. */
    fun retrySearch() {
        cancelCataloguePick()
        val query = searchQuery.value.trim()
        if (query.isBlank()) return
        if (rootStatus.value.root == null) {
            if (rootResolver == null) {
                _searchResults.value = DramaSearchUiState(
                    message = "片源地址解析服务暂不可用。",
                    error = DramaRequestError.Unavailable,
                    canRetry = true
                )
                return
            }
            pendingSearchQuery = query
            _searchResults.value = DramaSearchUiState(isLoading = true, message = "正在连接片源后搜索…")
            if (!rootStatus.value.isRefreshing) refreshRoot()
        } else {
            search(query, recordHistory = false)
        }
    }

    fun openTitle(title: VideoTitle) {
        lastOpenedTitle = title
        val root = rootStatus.value.root
        val adapter = siteAdapter
        closePlayback()
        val request = ++detailRequest
        pendingTitle = null
        pendingSourceId = null
        _selectedSource.value = null
        _sourceEpisodes.value = emptyList()
        _selectedEpisodeIds.value = emptySet()
        pendingPlaybackEpisode = null
        pendingSourcePreservesPlayback = false
        unavailablePlaybackSources.clear()
        attemptedEpisodeTitle = null
        attemptedPlaybackSources.clear()
        if (root == null && rootStatus.value.isRefreshing) {
            pendingTitle = title
            _selectedTitle.value = DramaDetailUiState(isLoading = true, message = "正在连接片源后加载详情…")
            return
        }
        if (root == null || adapter == null) {
            _selectedTitle.value = DramaDetailUiState(
                message = "片源尚未就绪，暂时无法加载剧集详情",
                error = DramaRequestError.Unavailable,
                canRetry = true
            )
            return
        }
        _selectedTitle.value = DramaDetailUiState(isLoading = true, message = "正在加载播放源…")
        val watched = isWatchedTitle(title)
        val lastSource = _recentViewingHistory.value.firstOrNull {
            com.lovelyreader.video.videoTitleKey(it.titleId,it.titleName,it.titleDetailUrl)==videoWatchTitleKey(title)
        }?.sourceId
        val saved = watched || lastSource!=null
        scope.launch {
            val result = runCatchingCancellable {
                val url = if (saved) rebindSavedTitleUrl(root, title.detailUrl) else title.detailUrl
                adapter.loadDetail(root, url)?.takeIf {
                    !saved || it.title.name.trim().equals(title.name.trim(), ignoreCase = true)
                }
            }
            if (request != detailRequest) return@launch
            val detail = result.getOrNull()
            if (detail == null) {
                val requestError = result.exceptionOrNull()?.let(::classifyDramaRequestError)
                    ?: DramaRequestError.Unavailable
                _selectedTitle.value = DramaDetailUiState(
                    message = dramaRequestErrorCopy(requestError),
                    error = requestError,
                    canRetry = true
                )
                return@launch
            }
            val searchTitle = _searchResults.value.results.firstOrNull { candidate ->
                candidate.id == title.id || candidate.detailUrl == title.detailUrl
            } ?: title
            val mergedTitle = mergeVideoTitleMetadata(searchTitle, detail.title)
            val orderedSources = routeHistory.rank(
                library.orderSources(mergedTitle.id, detail.sources.map { it.copy(titleId = mergedTitle.id) })
            )
            val orderedDetail = detail.copy(title = mergedTitle, sources = orderedSources)
            _selectedTitle.value = DramaDetailUiState(detail = orderedDetail, message = "请选择播放源")
            if (watched) {
                library.acknowledgeWatchUpdate(videoWatchTitleKey(title))
                _watchlist.value = library.watchlist()
            }
            val selected = orderedSources.firstOrNull { it.id == library.selectedSourceId(mergedTitle.id) }
                ?: lastSource?.let { last ->
                    orderedSources.singleOrNull { matchesSavedSource(it.id, last) }
                        ?: orderedSources.singleOrNull { it.matchesSavedTab(last) }
                }
                ?: orderedSources.firstOrNull()
            if (selected == null) {
                _selectedTitle.value = DramaDetailUiState(detail = orderedDetail, message = "这部剧暂未提供可用播放源")
            } else {
                selectSource(selected)
            }
        }
    }

    /** Retries the last title request while keeping the user on the detail surface. */
    fun retrySelectedTitle() {
        val title = lastOpenedTitle ?: return
        if (rootStatus.value.root != null) {
            openTitle(title)
            return
        }
        if (rootResolver == null) {
            _selectedTitle.value = DramaDetailUiState(
                message = "片源地址解析服务暂不可用。",
                error = DramaRequestError.Unavailable,
                canRetry = true
            )
            return
        }
        pendingTitle = title
        pendingSourceId = null
        _selectedTitle.value = DramaDetailUiState(isLoading = true, message = "正在连接片源后加载详情…")
        if (!rootStatus.value.isRefreshing) refreshRoot()
    }

    fun selectSource(source: VideoSource, preservePlayback: Boolean = false) {
        val detail = selectedTitle.value.detail ?: return
        if (source.titleId != detail.title.id || detail.sources.none { it.id == source.id }) return
        val root = rootStatus.value.root
        val adapter = siteAdapter
        val request = ++episodesRequest
        pendingSourceId = null
        pendingSourcePreservesPlayback = false
        if (!preservePlayback) library.selectSource(detail.title.id, source.id)
        _selectedSource.value = source
        if (!preservePlayback) unavailablePlaybackSources.remove(source.id)
        _sourceEpisodes.value = emptyList()
        _selectedEpisodeIds.value = emptySet()
        if (preservePlayback) {
            playbackRequest++
            playbackOwner = null
        } else {
            pendingPlaybackEpisode = null
            closePlayback()
        }
        if (root == null && rootStatus.value.isRefreshing) {
            pendingSourceId = source.id
            pendingSourcePreservesPlayback = preservePlayback
            _selectedTitle.value = _selectedTitle.value.copy(
                isLoading = true,
                message = "正在连接片源后加载选集…",
                error = null,
                canRetry = false
            )
            return
        }
        if (root == null || adapter == null) {
            if (preservePlayback) {
                pendingPlaybackEpisode = null
                _playback.value = _playback.value.copy(isLoading = false, message = "片源尚未就绪，请重试或选择其他片源。")
            }
            _selectedTitle.value = _selectedTitle.value.copy(
                isLoading = false,
                message = "片源尚未就绪，暂时无法加载选集",
                error = DramaRequestError.Unavailable,
                canRetry = true
            )
            return
        }
        _selectedTitle.value = _selectedTitle.value.copy(
            isLoading = true,
            message = "正在加载 ${source.label} 的选集…",
            error = null,
            canRetry = false
        )
        scope.launch {
            val result = runCatchingCancellable { adapter.loadEpisodes(root, source) }
            if (request == episodesRequest && _selectedSource.value?.id == source.id) {
                result.fold(
                    onSuccess = { episodes ->
                        val matchingEpisodes = episodes.filter { it.sourceId == source.id }.sortedBy { it.position }
                        _sourceEpisodes.value = matchingEpisodes
                        _selectedTitle.value = _selectedTitle.value.copy(
                            isLoading = false,
                            message = if (matchingEpisodes.isEmpty()) "该播放源暂未提供选集" else "",
                            error = null,
                            canRetry = false
                        )
                        if (preservePlayback) {
                            val pendingEpisode = pendingPlaybackEpisode
                            pendingPlaybackEpisode = null
                            if (pendingEpisode != null) {
                                val replacement = matchingPlaybackEpisode(pendingEpisode, matchingEpisodes)
                                if (replacement != null) {
                                    openEpisode(replacement)
                                } else {
                                    _playback.value = _playback.value.copy(
                                        isLoading = false,
                                        message = "当前片源没有找到相同集数，请在下方手动选择。"
                                    )
                                }
                            }
                        }
                    },
                    onFailure = { error ->
                        if (preservePlayback) {
                            if (pendingPlaybackEpisode != null) {
                                pendingPlaybackEpisode = null
                                _playback.value = _playback.value.copy(
                                    isLoading = false,
                                    message = "切换片源失败，请重试或选择其他片源。"
                                )
                            }
                        }
                        val requestError = classifyDramaRequestError(error)
                        _selectedTitle.value = _selectedTitle.value.copy(
                            isLoading = false,
                            message = dramaRequestErrorCopy(requestError),
                            error = requestError,
                            canRetry = true
                        )
                    }
                )
            }
        }
    }

    /** Whether the current title has another source that can be tried in-place. */
    fun hasAlternativePlaybackSource(): Boolean {
        val detail = selectedTitle.value.detail ?: return false
        val current = selectedSource.value ?: return false
        return detail.sources.any { it.id != current.id && it.id !in unavailablePlaybackSources }
    }

    /**
     * Move to the next source without forcing the user back through the detail
     * page. The current episode position is retained so a working source can
     * resume the same episode automatically.
     */
    fun tryNextPlaybackSource(): Boolean {
        val detail = selectedTitle.value.detail ?: return false
        val current = selectedSource.value ?: return false
        val episode = playback.value.episode ?: return false
        val currentIndex = detail.sources.indexOfFirst { it.id == current.id }
        val candidates = if (currentIndex >= 0) {
            detail.sources.drop(currentIndex + 1) + detail.sources.take(currentIndex)
        } else {
            detail.sources
        }.filter { it.id != current.id && it.id !in unavailablePlaybackSources }
        val ranked = routeHistory.rank(candidates)
        val next = ranked.firstOrNull { it.id !in attemptedPlaybackSources }
            ?: ranked.firstOrNull() ?: return false
        unavailablePlaybackSources += current.id
        return beginPlaybackSourceSwitch(next, episode)
    }

    /** Explicit in-player source selection does not mark the old source as failed. */
    fun selectPlaybackSource(source: VideoSource): Boolean {
        val detail = selectedTitle.value.detail ?: return false
        val current = selectedSource.value ?: return false
        val episode = playback.value.episode ?: return false
        if (source.id == current.id || source.titleId != detail.title.id || detail.sources.none { it.id == source.id }) return false
        unavailablePlaybackSources.remove(source.id)
        return beginPlaybackSourceSwitch(source, episode)
    }

    private fun beginPlaybackSourceSwitch(source: VideoSource, episode: VideoEpisode): Boolean {
        pendingPlaybackEpisode = episode
        _playback.value = playback.value.copy(
            media = null,
            isLoading = true,
            message = "正在切换到 ${source.label}…"
        )
        selectSource(source, preservePlayback = true)
        return true
    }

    /** Retry either the selected episode or a source switch that could not load its episodes. */
    fun retryPlayback() {
        val episode = playback.value.episode ?: return
        val source = selectedSource.value ?: return
        if (episode.sourceId == source.id && sourceEpisodes.value.any { it.id == episode.id }) {
            openEpisode(episode, refreshWebPage = true)
        } else {
            beginPlaybackSourceSwitch(source, episode)
        }
    }

    /** Retries loading episodes for the currently selected source. */
    fun retrySelectedSource() {
        val source = selectedSource.value ?: return
        if (rootStatus.value.root != null) {
            selectSource(source)
            return
        }
        if (rootResolver == null) {
            _selectedTitle.value = _selectedTitle.value.copy(
                isLoading = false,
                message = "片源地址解析服务暂不可用。",
                error = DramaRequestError.Unavailable,
                canRetry = true
            )
            return
        }
        pendingSourceId = source.id
        _selectedTitle.value = _selectedTitle.value.copy(
            isLoading = true,
            message = "正在连接片源后加载选集…",
            error = null,
            canRetry = false
        )
        if (!rootStatus.value.isRefreshing) refreshRoot()
    }

    fun toggleEpisode(episodeId: String) {
        if (_sourceEpisodes.value.none { it.id == episodeId }) return
        _selectedEpisodeIds.value = _selectedEpisodeIds.value.let { selected ->
            if (episodeId in selected) selected - episodeId else selected + episodeId
        }
    }

    fun openEpisode(episode: VideoEpisode) = openEpisode(episode, refreshWebPage = false)

    private fun openEpisode(episode: VideoEpisode, refreshWebPage: Boolean) {
        val root = rootStatus.value.root
        val adapter = siteAdapter
        val source = selectedSource.value
        if (root == null || adapter == null || source == null || episode.sourceId != source.id ||
            _sourceEpisodes.value.none { it.id == episode.id }
        ) {
            _playback.value = DramaPlaybackUiState(message = "这一集暂时无法播放")
            return
        }
        val title = selectedTitle.value.detail?.title ?: return
        val titleName = title.name
        val posterUrl = title.posterUrl
        val episodeIdentity = videoWatchTitleKey(title) to dramaEpisodeDisplayLabel(episode.label)
        if (attemptedEpisodeTitle != episodeIdentity) {
            attemptedEpisodeTitle = episodeIdentity
            attemptedPlaybackSources.clear()
            unavailablePlaybackSources.clear()
        }
        attemptedPlaybackSources += source.id
        val request = ++playbackRequest
        playbackOwner = null
        _playback.value = DramaPlaybackUiState(
            titleName = titleName,
            episode = episode,
            posterUrl = posterUrl,
            isLoading = true,
            message = "正在准备播放…"
        )
        scope.launch {
            val result = runCatchingCancellable { adapter.loadMedia(root, episode) }
            if (request != playbackRequest) return@launch
            val media = result.getOrNull()?.takeUnless(VideoMediaLink::isEncrypted)
            _playback.value = if (result.isFailure) {
                val requestError = classifyDramaRequestError(result.exceptionOrNull() ?: IllegalStateException())
                DramaPlaybackUiState(
                    titleName = titleName,
                    episode = episode,
                    posterUrl = posterUrl,
                    message = dramaRequestErrorCopy(requestError)
                )
            } else if (media == null) {
                library.recordSourceResult(selectedTitle.value.detail?.title?.id ?: return@launch, source.id, success = false)
                DramaPlaybackUiState(
                    titleName = titleName,
                    episode = episode,
                    posterUrl = posterUrl,
                    message = "当前片源没有可播放的地址，可以重试或选择其他片源。"
                )
            } else {
                // Resolving a URL does not prove that the stream plays.
                playbackOwner = PlaybackOwner(title, source, episode)
                DramaPlaybackUiState(
                    titleName = titleName, episode = episode, media = media, posterUrl = posterUrl,
                    playbackToken = request, initialPositionMs = library.episodePosition(title, source, episode),
                    refreshWebPage = refreshWebPage
                )
            }
        }
    }

    fun closePlayback() {
        playbackRequest++
        playbackOwner = null
        detailRequest++
        pendingResumeViewing = null
        pendingPlaybackEpisode = null
        pendingSourcePreservesPlayback = false
        _playback.value = DramaPlaybackUiState()
    }

    private fun refreshRecentViewingState() {
        val latest = library.recentViewing()
        _recentViewing.value = latest
        val history = library.recentViewingHistory()
        _recentViewingHistory.value = if (history.isNotEmpty()) history else latest?.let(::listOf).orEmpty()
    }

    fun clearSearchHistory() {
        library.clearSearchHistory()
        _searchHistory.value = library.searchHistory()
    }

    private data class PlaybackOwner(val title: VideoTitle, val source: VideoSource, val episode: VideoEpisode) {
        var started = false
    }

    private fun activeOwner(token: Int): PlaybackOwner? {
        val current = _playback.value
        if (token != playbackRequest || current.playbackToken != token || current.isLoading) return null
        return playbackOwner?.takeIf {
            it.episode == current.episode && it.source == _selectedSource.value &&
                it.title.id == _selectedTitle.value.detail?.title?.id
        }
    }

    internal fun reportRoute(token: Int, score: Int) {
        val owner = activeOwner(token) ?: return
        routeHistory.record(owner.source, score)
    }

    // A blocking page read can outlive a cancelled coroutine. Keep one slot for a different
    // route and cap outstanding work even when a help sheet or a new episode interrupts us.
    private val recoveryLookups = Semaphore(2)

    internal class RecoverySearch(val window: CoroutineScope, var spare: VideoSiteAdapter?) {
        val tried = mutableSetOf<String>()
        val urls = mutableSetOf<String>()
        val pending = mutableListOf<Deferred<RecoveryRoute?>>()
        val hasMore get() = pending.isNotEmpty() || tried.size < 3
        fun cancel() {
            pending.forEach { it.cancel() }
            pending.clear()
        }
    }

    internal fun newRecoverySearch(window: CoroutineScope = scope) =
        siteAdapter?.let { RecoverySearch(window, it.forRecovery()) }

    /** Resolve in isolation. Neither the selected source nor either checkpoint changes during a probe. */
    internal suspend fun findRecovery(
        token: Int, playingUrl: String, search: RecoverySearch? = null
    ): RecoveryRoute? {
        val owner = activeOwner(token)?.takeIf { it.started } ?: return null
        val root = rootStatus.value.root ?: return null
        val provider = siteAdapter ?: return null
        val round = search ?: newRecoverySearch() ?: return null
        val options = routeHistory.rank(selectedTitle.value.detail?.sources.orEmpty()).filter {
            it.titleId == owner.title.id && it.id != owner.source.id &&
                it.id !in attemptedPlaybackSources && it.id !in unavailablePlaybackSources
        }
        fun start(source: VideoSource) {
            round.tried.add(source.id)
            // Concurrent requests must never share the mutable, single-document cache.
            val adapter = round.spare ?: provider.forRecovery()
            round.spare = null
            round.pending += round.window.async {
                // The screen waits only for the route budget. The ViewModel owns and bounds any
                // underlying blocking I/O until it returns. A late result cannot commit a route.
                val lookup = scope.async {
                    recoveryLookups.withPermit {
                        runCatchingCancellable {
                            if (activeOwner(token) !== owner) return@runCatchingCancellable null
                            val episodes = adapter.loadEpisodes(root, source).filter {
                                it.sourceId == source.id && (it.titleId.isBlank() || it.titleId == owner.title.id)
                            }.sortedBy { it.position }
                            ensureActive()
                            val episode = recoveryEpisode(owner.episode, episodes) ?: return@runCatchingCancellable null
                            if (activeOwner(token) !== owner) return@runCatchingCancellable null
                            val media = adapter.loadMedia(root, episode)
                                ?.takeIf { compatibleRecoveryMedia(it, playingUrl) } ?: return@runCatchingCancellable null
                            RecoveryRoute(token, source, episode, episodes, media)
                        }.getOrNull()
                    }
                }
                try {
                    withTimeoutOrNull(3_500L) { lookup.await() }
                } finally {
                    if (!lookup.isCompleted) lookup.cancel()
                    else if (!lookup.isCancelled) round.spare = adapter
                }
            }
        }

        suspend fun firstReady() = select<Deferred<RecoveryRoute?>> {
            round.pending.forEach { item -> item.onAwait { item } }
        }
        try {
            while (activeOwner(token) === owner) {
                val next = if (round.tried.size < 3) options.firstOrNull { it.id !in round.tried } else null
                if (round.pending.isEmpty()) {
                    start(next ?: return null)
                    continue
                }
                // Give the preferred route a head start. Keep the other result if the
                // winner's actual video later fails verification. Never race two decoders.
                val done = if (next != null && round.pending.size == 1) {
                    val ready = withTimeoutOrNull(1_200L) { firstReady() }
                    if (ready == null) {
                        if (activeOwner(token) !== owner) return null
                        start(next)
                        continue
                    }
                    ready
                } else firstReady()
                round.pending.remove(done)
                val route = done.await() ?: continue
                if (activeOwner(token) === owner && round.urls.add(route.media.playbackUrl)) return route
            }
            return null
        } finally {
            if (search == null) round.cancel()
        }
    }

    /** Called on the player thread only after the paused replacement has buffered at the exact position. */
    internal fun commitRecovery(route: RecoveryRoute, stalled: PlaybackPoint, prepared: PlaybackPoint): Int? {
        val old = activeOwner(route.token)?.takeIf { it.started } ?: return null
        if (!stalled.accepts(prepared) || route.source.id in attemptedPlaybackSources ||
            route.source.titleId != old.title.id || route.episode.sourceId != route.source.id ||
            route.source !in selectedTitle.value.detail?.sources.orEmpty() ||
            recoveryEpisode(old.episode, route.episodes) != route.episode
        ) return null
        val owner = PlaybackOwner(old.title, route.source, route.episode)
        val now = System.currentTimeMillis()
        library.recordEpisodePosition(old.title, old.source, old.episode, stalled.position, now)
        // Change the active identity before the old player's final pause or disposal callback.
        val next = ++playbackRequest
        playbackOwner = owner
        attemptedPlaybackSources += route.source.id
        episodesRequest++
        _selectedSource.value = route.source
        _sourceEpisodes.value = route.episodes
        _selectedEpisodeIds.value = emptySet()
        library.recordEpisodePosition(owner.title, owner.source, owner.episode, stalled.position, now)
        recordStarted(owner)
        _playback.value = _playback.value.copy(
            episode = route.episode, media = route.media, playbackToken = next,
            initialPositionMs = stalled.position, message = ""
        )
        return next
    }

    fun confirmPlayback(token: Int) {
        activeOwner(token)?.let(::recordStarted)
    }

    private fun recordStarted(owner: PlaybackOwner) {
        if (owner.started) return
        owner.started = true
        val (title, source, episode) = owner
        unavailablePlaybackSources.remove(source.id)
        library.selectSource(title.id, source.id)
        library.recordSourceResult(title.id, source.id, success = true)
        library.recordViewing(title, source, episode)
        refreshRecentViewingState()
    }

    /** A final disposal callback can arrive after switching away from this episode. */
    fun recordPlaybackPosition(playbackToken: Int, positionMs: Long) {
        val owner = activeOwner(playbackToken)?.takeIf { it.started } ?: return
        library.recordEpisodePosition(owner.title, owner.source, owner.episode, positionMs, System.currentTimeMillis())
        refreshRecentViewingState()
    }

    fun restoreDramaBackup(transfer: VideoLibraryTransfer) {
        playbackOwner = null
        library.mergeTransfer(transfer)
        _watchlist.value = library.watchlist()
        refreshRecentViewingState()
    }

    fun dramaBackup(): VideoLibraryTransfer = library.exportTransfer()

    fun isWatchedTitle(title: VideoTitle): Boolean =
        watchlist.value.any { it.id == videoWatchTitleKey(title) }

    fun toggleWatchTitle() {
        val title = selectedTitle.value.detail?.title ?: return
        if (library.toggleWatchTitle(title, System.currentTimeMillis())) {
            _watchlist.value = library.watchlist()
            _watchlistMessage.value = ""
            if (isWatchedTitle(title)) refreshWatchlist(force = false)
        } else {
            _watchlistMessage.value = "暂时无法收藏这部剧。想看列表最多保留 60 部。"
        }
    }

    fun removeWatchItem(item: VideoWatchItem) {
        library.removeWatchItem(item.id)
        _watchlist.value = library.watchlist()
    }

    fun openWatchItem(item: VideoWatchItem) {
        openTitle(item.title)
    }

    fun refreshWatchlist(force: Boolean = true) {
        if (watchlistRefreshing.value || watchlist.value.isEmpty()) return
        val root = rootStatus.value.root
        val adapter = siteAdapter
        if (root == null || adapter == null) {
            _watchlistMessage.value = "暂时连不上片源，无法检查更新。"
            return
        }
        val now = System.currentTimeMillis()
        val candidates = watchlist.value
            .filter { force || now - it.lastCheckedAtMillis >= 30 * 60 * 1000L }
            .sortedBy(VideoWatchItem::lastCheckedAtMillis)
        if (candidates.isEmpty()) return
        _watchlistRefreshing.value = true
        _watchlistMessage.value = ""
        scope.launch {
            var checked = 0
            var unavailable = 0
            val batch = candidates.take(6)
            try {
                for (item in batch) {
                    if (rootStatus.value.root?.url != root.url) break
                    val found = withTimeoutOrNull(4_500L) {
                        runCatchingCancellable { checkWatchItem(adapter, root, item) }.getOrNull()
                    }
                    if (rootStatus.value.root?.url != root.url) break
                    library.observeWatchItem(item, found?.first, found?.second, System.currentTimeMillis())
                    _watchlist.value = library.watchlist()
                    checked++
                    if (found == null) unavailable++
                }
            } finally {
                _watchlistRefreshing.value = false
                val pending = candidates.size - checked
                _watchlistMessage.value = buildList {
                    if (unavailable > 0) add("${unavailable} 部暂时查不到更新")
                    if (pending > 0) add("还有 ${pending} 部待查，可继续检查")
                    if (isEmpty() && force) add("已检查 ${checked} 部")
                }.joinToString(" · ")
            }
        }
    }

    private suspend fun checkWatchItem(
        adapter: VideoSiteAdapter,
        root: VideoSiteRoot,
        item: VideoWatchItem
    ): Pair<String, Int>? {
        val detail = adapter.loadDetail(root, rebindSavedTitleUrl(root, item.title.detailUrl)) ?: return null
        if (!detail.title.name.trim().equals(item.title.name.trim(), ignoreCase = true)) return null
        val source = item.watchSource(detail.sources) ?: return null
        val episode = latestNumberedVideoEpisode(adapter.loadEpisodes(root, source)) ?: return null
        return (item.trackedSourceId ?: source.watchSourceId()) to episode
    }

    /** Re-enters the normal title/source/episode pipeline without exposing a stored raw media URL. */
    fun resumeRecentViewing() {
        recentViewing.value?.let(::resumeViewing)
    }

    /** Resumes exactly the history entry selected by the caller. */
    fun resumeViewing(recent: VideoRecentViewing) {
        // A resume is a navigation intent of its own. Clear the previous title
        // pipeline immediately so a failed lookup cannot leave stale episodes
        // from another history item visible underneath the error.
        closePlayback()
        lastOpenedTitle = null
        pendingTitle = null
        pendingSourceId = null
        _selectedTitle.value = DramaDetailUiState()
        _selectedSource.value = null
        _sourceEpisodes.value = emptyList()
        _selectedEpisodeIds.value = emptySet()
        val root = rootStatus.value.root
        val adapter = siteAdapter
        if (root == null && rootStatus.value.isRefreshing) {
            pendingResumeViewing = recent
            _playback.value = DramaPlaybackUiState(
                titleName = recent.titleName, posterUrl = recent.posterUrl,
                restoringEpisode = recent.episodeLabel, isLoading = true, message = "正在连接片源后继续观看…")
            return
        }
        if (root == null || adapter == null || recent.titleDetailUrl.isBlank()) {
            _playback.value = DramaPlaybackUiState(message = "暂时无法继续观看，请从搜索结果重新打开这部剧。")
            return
        }
        pendingResumeViewing = null
        val request = ++detailRequest
        _playback.value = DramaPlaybackUiState(
                titleName = recent.titleName, posterUrl = recent.posterUrl,
                restoringEpisode = recent.episodeLabel, isLoading = true, message = "正在恢复上次观看…")
        scope.launch {
            val detailResult = runCatchingCancellable {
                adapter.loadDetail(root, rebindSavedTitleUrl(root, recent.titleDetailUrl))
            }
            val detail = detailResult.getOrNull()
            if (request != detailRequest || detail == null) {
                if (request == detailRequest) {
                    val requestError = detailResult.exceptionOrNull()?.let(::classifyDramaRequestError)
                        ?: DramaRequestError.Unavailable
                    _playback.value = DramaPlaybackUiState(
                        message = "${dramaRequestErrorCopy(requestError)}，请返回选集后重试。"
                    )
                }
                return@launch
            }
            val sources = routeHistory.rank(library.orderSources(detail.title.id, detail.sources))
            val exactSource = sources.singleOrNull { matchesSavedSource(it.id, recent.sourceId) }
            val source = exactSource ?: sources.singleOrNull { it.matchesSavedTab(recent.sourceId) }
            _selectedTitle.value = DramaDetailUiState(detail = detail.copy(sources = sources), message = "请选择播放源")
            if (source == null) {
                _playback.value = DramaPlaybackUiState(message = "上次使用的播放源已不可用，请重新选择播放源。")
                return@launch
            }
            library.selectSource(detail.title.id, source.id)
            _selectedSource.value = source
            val episodesResult = runCatchingCancellable { adapter.loadEpisodes(root, source) }
            if (request != detailRequest) return@launch
            if (episodesResult.isFailure) {
                val requestError = episodesResult.exceptionOrNull()?.let(::classifyDramaRequestError)
                    ?: DramaRequestError.Unavailable
                _playback.value = DramaPlaybackUiState(
                    message = "${dramaRequestErrorCopy(requestError)}，请返回选集后重试。"
                )
                return@launch
            }
            val episodes = episodesResult.getOrDefault(emptyList())
                .filter { it.sourceId == source.id }.sortedBy { it.position }
            _sourceEpisodes.value = episodes
            val episode = if (exactSource != null) findSavedEpisode(episodes, recent) else {
                // A different display index needs positive episode identity, never just a label.
                val path = recent.episodeId.takeIf { it.startsWith(recent.sourceId + "#episode-") }
                    ?.substringAfter("#episode-")?.let(::videoPageRoute)
                episodes.singleOrNull { path != null && videoPageRoute(it.url) == path &&
                    it.label.trim() == recent.episodeLabel?.trim() }
            }
            if (episode == null) {
                _playback.value = DramaPlaybackUiState(message = "上次观看的剧集已不可用，请重新选择。")
                return@launch
            }
            openEpisode(episode)
        }
    }

    /** Provider domains can rotate; retain only the title path when restoring stored metadata. */
    private fun rebindSavedTitleUrl(root: VideoSiteRoot, savedUrl: String): String {
        val route = videoPageRoute(savedUrl) ?: return savedUrl
        val rootUri = runCatching { URI(root.url) }.getOrNull() ?: return savedUrl
        return rootUri.resolve(route).toString()
    }

    private fun matchesSavedSource(candidateId: String, savedId: String): Boolean =
        candidateId == savedId || candidateId.substringAfter("#source-", "")
            .takeIf(String::isNotBlank)
            ?.let { candidateSuffix ->
                savedId.substringAfter("#source-", "")
                    .takeIf(String::isNotBlank)
                    ?.let { savedSuffix -> candidateSuffix == savedSuffix }
            } == true

    private fun findSavedEpisode(episodes: List<VideoEpisode>, recent: VideoRecentViewing): VideoEpisode? {
        episodes.firstOrNull { it.id == recent.episodeId }?.let { return it }
        val savedUrl = recent.episodeId.substringAfter("#episode-", "")
        val savedPath = savedUrl.takeIf(String::isNotBlank)?.let(::resumePathKey)
        if (savedPath != null) {
            episodes.firstOrNull { candidate -> resumePathKey(candidate.url) == savedPath }?.let { return it }
        }
        val savedLabel = recent.episodeLabel?.trim()?.takeIf(String::isNotEmpty) ?: return null
        return episodes.filter { candidate -> candidate.label.trim().equals(savedLabel, ignoreCase = true) }
            .singleOrNull()
    }

    private fun resumePathKey(url: String): String? = runCatching { URI(url) }.getOrNull()
        ?.takeIf { it.isAbsolute && it.host != null }
        ?.let { uri -> uri.rawPath.orEmpty() + "?" + uri.rawQuery.orEmpty() }

    private val queueLock = Mutex()
    private val _queueMessage = MutableStateFlow("")
    val queueMessage = _queueMessage.asStateFlow()
    private val _submitting = MutableStateFlow(false)
    val submitting = _submitting.asStateFlow()

    private suspend fun reconcile() {
        val saved = library.downloadQueue()
        val rows = inspectDownloads?.invoke(saved) ?: saved
        library.applyDownloadStates(rows)
        _downloadTasks.value = rows
    }

    fun refreshDownloads() {
        if (queueLock.isLocked) return
        scope.launch {
            queueLock.withLock {
                runCatchingCancellable { reconcile() }.onFailure {
                    _queueMessage.value = "暂时无法读取系统下载，请稍后刷新"
                }.onSuccess {
                    if (_queueMessage.value.startsWith("暂时无法读取")) _queueMessage.value = ""
                }
            }
        }
    }

    private suspend fun submit(title: VideoTitle, source: VideoSource, ep: VideoEpisode,
                               root: VideoSiteRoot, retry: String? = null): Boolean {
        val adapter = siteAdapter ?: return false
        val media = adapter.loadMedia(root,ep) ?: return false
        if (media.isEncrypted || media.playbackMode != com.lovelyreader.video.VideoPlaybackMode.DIRECT_MEDIA) return false
        val url = media.directMp4Url?.takeIf(adapter::isDirectMp4) ?: return false
        val hash = videoDownloadHash(url)
        val queue = library.downloadQueue()
        if (queue.hasActiveCopy(title.id,source.id,ep.id,hash)) return false
        val old = retry ?: queue.find { it.titleId == title.id && it.sourceId == source.id && it.episodeId == ep.id }?.directUrlHash
        val result = withContext(Dispatchers.IO) { downloadEnqueuer?.enqueue(url) } as? DownloadResult.Accepted ?: return false
        val task = VideoDownloadTask("video-$hash",title.id,source.id,ep.id,hash,result.systemId,
            titleName=title.name,episodeLabel=ep.label)
        library.registerDownload(task,old)
        _downloadTasks.value = library.downloadQueue()
        return true
    }

    fun enqueueSelectedEpisodes() {
        if (_submitting.value) return
        val root = rootStatus.value.root ?: return
        val detail = selectedTitle.value.detail ?: return
        val source = selectedSource.value ?: return
        val requested = _sourceEpisodes.value.filter { it.id in _selectedEpisodeIds.value }
        if (requested.isEmpty()) return
        val owner = detailRequest
        _submitting.value = true
        scope.launch {
            try {
                val message = runCatchingCancellable {
                    queueLock.withLock {
                        reconcile()
                        var queued = 0
                        var existing = 0
                        requested.forEach { episode ->
                            if (library.downloadQueue().hasActiveCopy(detail.title.id,source.id,episode.id,"")) existing++
                            else if (runCatchingCancellable { submit(detail.title,source,episode,root) }.getOrDefault(false)) queued++
                        }
                        when {
                            queued > 0 -> "已提交 $queued 集" + if (queued < requested.size) "，其余未重复提交或无可用直链" else ""
                            existing == requested.size -> "所选剧集已在下载列表"
                            else -> noPublicVideoDownloadMessage()
                        }
                    }
                }.getOrElse { "无法连接系统下载，请稍后重试" }
                _queueMessage.value = message
                if (owner == detailRequest && selectedSource.value?.id == source.id)
                    _selectedTitle.value = _selectedTitle.value.copy(message=message)
            } finally { _submitting.value = false }
        }
    }

    fun retryDownload(task: VideoDownloadTask) {
        if (_submitting.value || task.status != VideoDownloadStatus.FAILED) return
        val root = rootStatus.value.root
        val adapter = siteAdapter
        if (root == null || adapter == null) {
            _queueMessage.value = "正在检查片源，稍后请再试"
            refreshRoot()
            return
        }
        _submitting.value = true
        _queueMessage.value = "正在重新获取下载地址…"
        scope.launch {
            try {
                val success = runCatchingCancellable {
                    queueLock.withLock {
                        reconcile()
                        if (library.downloadQueue().none { it == task }) return@withLock false
                        if (videoPageRoute(task.titleId) == null) return@withLock false
                        val detail = adapter.loadDetail(root,rebindSavedTitleUrl(root,task.titleId)) ?: return@withLock false
                        val source = detail.sources.firstOrNull { matchesSavedSource(it.id,task.sourceId) } ?: return@withLock false
                        val recent = VideoRecentViewing(task.titleId,task.titleName,task.sourceId,task.episodeId,
                            0,0,task.titleId,task.episodeLabel)
                        val episode = findSavedEpisode(adapter.loadEpisodes(root,source),recent) ?: return@withLock false
                        submit(detail.title,source,episode,root,task.directUrlHash)
                    }
                }.getOrDefault(false)
                _queueMessage.value = if (success) "已重新提交下载" else "未能重新下载，请返回剧集详情选择可下载的片源"
            } finally { _submitting.value = false }
        }
    }

    private fun VideoRootResolution.toUiState(): DramaRootUiState = when (status) {
        VideoRootResolutionStatus.RESOLVED -> DramaRootUiState(root = root, message = detail)
        VideoRootResolutionStatus.USING_CACHED_ROOT -> DramaRootUiState(root = root, isUsingCachedRoot = true, message = detail)
        VideoRootResolutionStatus.USING_BOOTSTRAP_ROOT -> DramaRootUiState(root = root, message = detail)
        VideoRootResolutionStatus.UNAVAILABLE -> DramaRootUiState(message = detail)
    }
}

private const val DRAMA_SEARCH_TIMEOUT_MILLIS = 30_000L
