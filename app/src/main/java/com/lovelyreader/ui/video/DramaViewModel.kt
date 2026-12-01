package com.lovelyreader.ui.video

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lovelyreader.video.DownloadResult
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
import com.lovelyreader.video.isTransientVideoNetworkFailure
import kotlinx.coroutines.CoroutineScope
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
    fun recordSourceResult(titleId: String, sourceId: String, success: Boolean)
    fun orderSources(titleId: String, sources: List<VideoSource>): List<VideoSource>
    fun enqueueDownload(titleId: String, sourceId: String, episodeId: String, directUrl: String): VideoDownloadTask
    fun downloadQueue(): List<VideoDownloadTask>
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
        repository.recordViewing(title, source, episode, positionMillis = 0L, viewedAtMillis = System.currentTimeMillis())
    }

    override fun recentViewing(): VideoRecentViewing? = repository.recentViewing()

    override fun recentViewingHistory(): List<VideoRecentViewing> = repository.recentViewingHistory()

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
    val message: String = ""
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
    private val searchTimeoutMillis: Long = DRAMA_SEARCH_TIMEOUT_MILLIS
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
            }
        }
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
        _searchQuery.value = query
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
                    searchGate.withLock { adapter.search(root, trimmedQuery) }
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
        scope.launch {
            val result = runCatchingCancellable { adapter.loadDetail(root, title.detailUrl) }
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
            val orderedSources = library.orderSources(mergedTitle.id, detail.sources.map { it.copy(titleId = mergedTitle.id) })
            val orderedDetail = detail.copy(title = mergedTitle, sources = orderedSources)
            _selectedTitle.value = DramaDetailUiState(detail = orderedDetail, message = "请选择播放源")
            val selected = orderedSources.firstOrNull { it.id == library.selectedSourceId(mergedTitle.id) }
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
        library.selectSource(detail.title.id, source.id)
        _selectedSource.value = source
        if (!preservePlayback) unavailablePlaybackSources.remove(source.id)
        _sourceEpisodes.value = emptyList()
        _selectedEpisodeIds.value = emptySet()
        if (preservePlayback) {
            playbackRequest++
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
                            message = if (matchingEpisodes.isEmpty()) "该播放源暂未提供选集" else "请选择一集或多集",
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
        val next = candidates.firstOrNull() ?: return false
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
            openEpisode(episode)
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

    fun openEpisode(episode: VideoEpisode) {
        val root = rootStatus.value.root
        val adapter = siteAdapter
        val source = selectedSource.value
        if (root == null || adapter == null || source == null || episode.sourceId != source.id ||
            _sourceEpisodes.value.none { it.id == episode.id }
        ) {
            _playback.value = DramaPlaybackUiState(message = "这一集暂时无法播放")
            return
        }
        val titleName = selectedTitle.value.detail?.title?.name
        val posterUrl = selectedTitle.value.detail?.title?.posterUrl
        val request = ++playbackRequest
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
                unavailablePlaybackSources.remove(source.id)
                library.recordSourceResult(selectedTitle.value.detail?.title?.id ?: return@launch, source.id, success = true)
                library.recordViewing(selectedTitle.value.detail?.title ?: return@launch, source, episode)
                refreshRecentViewingState()
                DramaPlaybackUiState(titleName = titleName, episode = episode, media = media, posterUrl = posterUrl)
            }
        }
    }

    fun closePlayback() {
        playbackRequest++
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
            _playback.value = DramaPlaybackUiState(isLoading = true, message = "正在连接片源后继续观看…")
            return
        }
        if (root == null || adapter == null || recent.titleDetailUrl.isBlank()) {
            _playback.value = DramaPlaybackUiState(message = "暂时无法继续观看，请从搜索结果重新打开这部剧。")
            return
        }
        pendingResumeViewing = null
        val request = ++detailRequest
        _playback.value = DramaPlaybackUiState(isLoading = true, message = "正在恢复上次观看…")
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
            val sources = library.orderSources(detail.title.id, detail.sources)
            val source = sources.firstOrNull { source -> matchesSavedSource(source.id, recent.sourceId) }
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
            val episode = findSavedEpisode(episodes, recent)
            if (episode == null) {
                _playback.value = DramaPlaybackUiState(message = "上次观看的剧集已不可用，请重新选择。")
                return@launch
            }
            openEpisode(episode)
        }
    }

    /** Provider domains can rotate; retain only the title path when restoring stored metadata. */
    private fun rebindSavedTitleUrl(root: VideoSiteRoot, savedUrl: String): String {
        val saved = runCatching { URI(savedUrl) }.getOrNull()
            ?.takeIf { it.isAbsolute && it.host != null }
            ?: return savedUrl
        val rootUri = runCatching { URI(root.url) }.getOrNull() ?: return savedUrl
        val rootRelative = URI(null, null, saved.rawPath ?: "/", saved.rawQuery, null)
        return rootUri.resolve(rootRelative).toString()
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

    fun enqueueSelectedEpisodes() {
        val root = rootStatus.value.root
        val adapter = siteAdapter
        val detail = selectedTitle.value.detail
        val source = selectedSource.value
        val enqueuer = downloadEnqueuer
        if (root == null || adapter == null || detail == null || source == null || enqueuer == null) {
            _selectedTitle.value = _selectedTitle.value.copy(message = "下载服务暂未就绪")
            return
        }
        val requested = _sourceEpisodes.value.filter { it.id in _selectedEpisodeIds.value }
        if (requested.isEmpty()) {
            _selectedTitle.value = _selectedTitle.value.copy(message = "请先选择至少一集")
            return
        }
        scope.launch {
            var queued = 0
            requested.forEach { episode ->
                val media = runCatching { adapter.loadMedia(root, episode) }.getOrNull()
                val directUrl = media?.directMp4Url
                if (directUrl != null && adapter.isDirectMp4(directUrl) && enqueuer.enqueue(directUrl) is DownloadResult.Accepted) {
                    library.enqueueDownload(detail.title.id, source.id, episode.id, directUrl)
                    queued++
                }
            }
            refreshDownloads()
            _selectedTitle.value = _selectedTitle.value.copy(
                message = if (queued == 0) noPublicVideoDownloadMessage() else "已将 $queued 集加入下载列表"
            )
        }
    }

    fun refreshDownloads() {
        _downloadTasks.value = runCatching { library.downloadQueue() }.getOrDefault(emptyList())
    }

    private fun VideoRootResolution.toUiState(): DramaRootUiState = when (status) {
        VideoRootResolutionStatus.RESOLVED -> DramaRootUiState(root = root, message = detail)
        VideoRootResolutionStatus.USING_CACHED_ROOT -> DramaRootUiState(root = root, isUsingCachedRoot = true, message = detail)
        VideoRootResolutionStatus.USING_BOOTSTRAP_ROOT -> DramaRootUiState(root = root, message = detail)
        VideoRootResolutionStatus.UNAVAILABLE -> DramaRootUiState(message = detail)
    }
}

private const val DRAMA_SEARCH_TIMEOUT_MILLIS = 30_000L
