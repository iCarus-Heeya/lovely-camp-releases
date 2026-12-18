package com.lovelyreader.ui.video

import android.content.Context
import android.content.ContextWrapper
import android.content.ClipData
import android.content.ClipboardManager
import android.view.ViewGroup
import android.view.View
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LightMode
import com.lovelyreader.ui.Gold
import com.lovelyreader.ui.Cinema
import com.lovelyreader.ui.Orb
import com.lovelyreader.ui.Word
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.core.content.pm.PackageInfoCompat
import androidx.mediarouter.app.MediaRouteButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forward5
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay5
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.google.android.gms.cast.framework.CastButtonFactory
import com.lovelyreader.video.VideoCastController
import com.lovelyreader.video.DlnaController
import com.lovelyreader.video.DlnaRenderer
import com.lovelyreader.video.VideoDownloadTask
import com.lovelyreader.video.VideoDownloadStatus
import com.lovelyreader.video.VideoEpisode
import com.lovelyreader.video.VideoRecentViewing
import com.lovelyreader.video.VideoSource
import com.lovelyreader.video.VideoTitle
import com.lovelyreader.video.VideoWatchItem
import com.lovelyreader.video.VideoWatchStatus
import com.lovelyreader.video.VideoPlaybackMode
import com.lovelyreader.video.VideoRequestDiagnostic
import com.lovelyreader.video.videoDiagnosticsVersionLabel
import com.lovelyreader.video.videoDiagnosticsClipboardText
import com.lovelyreader.video.castMediaTarget
import com.lovelyreader.ui.SoftPanel
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.lovelyreader.ui.Choice
import com.lovelyreader.ui.theme.appColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.lovelyreader.ui.video.ranking.RankingScreen
import com.lovelyreader.ui.video.ranking.RankingSearchIntent
import com.lovelyreader.ui.video.ranking.RankingUiState
import com.lovelyreader.ui.video.ranking.RankingViewModel

@Composable
internal fun DramaScreen(
    startPage: DramaPage = DramaPage.Home,
    viewModel: DramaViewModel,
    rankingViewModel: RankingViewModel? = null,
    onRankingSearch: (RankingSearchIntent) -> Unit = {},
    diagnosticsProvider: () -> List<VideoRequestDiagnostic>,
    onHomeBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val rootStatus by viewModel.rootStatus.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val search by viewModel.searchResults.collectAsState()
    val detail by viewModel.selectedTitle.collectAsState()
    val source by viewModel.selectedSource.collectAsState()
    val episodes by viewModel.sourceEpisodes.collectAsState()
    val selectedEpisodeIds by viewModel.selectedEpisodeIds.collectAsState()
    val downloads by viewModel.downloadTasks.collectAsState()
    val playback by viewModel.playback.collectAsState()
    val recentViewingHistory by viewModel.recentViewingHistory.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val watchlist by viewModel.watchlist.collectAsState()
    val rankingState = if (rankingViewModel != null) {
        val collected by rankingViewModel.state.collectAsState()
        collected
    } else {
        RankingUiState.Empty()
    }
    var page by remember { mutableStateOf(startPage) }
    val directEntry = startPage != DramaPage.Home
    fun goUp(destination: DramaPage) {
        if (destination == DramaPage.Home && directEntry &&
            (page == startPage || (page == DramaPage.Detail && startPage == DramaPage.Player))) onHomeBack()
        else page = destination
    }
    var detailOrigin by remember { mutableStateOf(DramaPage.Home) }
    var rankingSearchOrigin by remember { mutableStateOf(false) }
    var visitedRankings by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    val homeListState = rememberLazyListState()
    val rankingListState = rememberLazyListState()
    BackHandler(enabled = page != DramaPage.Home) {
        if (page == DramaPage.Player) viewModel.closePlayback()
        goUp(dramaBackDestination(page, detailOrigin) ?: DramaPage.Home)
    }
    // Android Back must not finish the Activity while the user is at the
    // drama root. The shared experience switch is the previous surface, so
    // return there just like Search/Settings return to the bookshelf.
    fun leaveFinder() {
        val returnPage = dramaHomeBackDestination(page, rankingSearchOrigin)
        if (returnPage != null) {
            rankingSearchOrigin = false
            viewModel.submitSearch("")
            page = returnPage
        } else {
            onHomeBack()
        }
    }

    BackHandler(enabled = shouldHandleDramaHomeSystemBack(page)) { leaveFinder() }
    LaunchedEffect(page, rankingViewModel) {
        if (page == DramaPage.Rankings && rankingViewModel != null && !visitedRankings) {
            visitedRankings = true
            rankingViewModel.refreshInitial()
        }
    }

    when (page) {
        DramaPage.Home -> StarFilmFinder(
            rootStatus = rootStatus,
            query = query,
            search = search,
            recent = recentViewingHistory.firstOrNull(),
            searchHistory = searchHistory,
            onBack = ::leaveFinder,
            onClearSearchHistory = viewModel::clearSearchHistory,
            onResumeRecent = { recent ->
                viewModel.resumeViewing(recent)
                page = DramaPage.Player
            },
            onSearch = { queryText ->
                if (queryText.isEmpty()) rankingSearchOrigin = false
                viewModel.submitSearch(queryText)
            },
            onRetrySearch = viewModel::retrySearch,
            onOpenTitle = {
                viewModel.openTitle(it)
                detailOrigin = DramaPage.Home
                page = DramaPage.Detail
            },
            onOpenRankings = {
                rankingSearchOrigin = false
                page = DramaPage.Rankings
            },
            onOpenDownloads = {
                viewModel.refreshDownloads()
                page = DramaPage.Downloads
            },
            onShowDiagnostics = { showDiagnostics = true },
            listState = homeListState,
            modifier = modifier
        )
        DramaPage.Detail -> DramaDetailCompactScreen(
            detailTitle = detail.detail?.title,
            detailMessage = detail.message,
            isLoading = detail.isLoading,
            detailCanRetry = detail.canRetry,
            onRetry = if (detail.canRetry) {
                if (detail.detail == null) viewModel::retrySelectedTitle else viewModel::retrySelectedSource
            } else null,
            sources = detail.detail?.sources.orEmpty(),
            selectedSource = source,
            episodes = episodes,
            selectedEpisodeIds = selectedEpisodeIds,
            onBack = { goUp(detailOrigin) },
            onSelectSource = viewModel::selectSource,
            onToggleEpisode = viewModel::toggleEpisode,
            onPlayEpisode = {
                viewModel.openEpisode(it)
                page = DramaPage.Player
            },
            onEnqueueSelected = viewModel::enqueueSelectedEpisodes,
            isWatched = detail.detail?.title?.let { title -> watchlist.any { it.id == com.lovelyreader.video.videoWatchTitleKey(title) } } == true,
            onToggleWatch = viewModel::toggleWatchTitle,
            modifier = modifier
        )
        DramaPage.Rankings -> RankingScreen(
            state = rankingState,
            onBack = { goUp(DramaPage.Home) },
            onRefresh = { rankingViewModel?.retry() },
            onRequest = { request -> rankingViewModel?.refresh(request) },
            onLoadNextPage = { rankingViewModel?.loadNextPage() },
            onOpenSearch = {
                rankingSearchOrigin = true
                page = DramaPage.Home
            },
            onSearch = { intent ->
                rankingSearchOrigin = true
                page = DramaPage.Home
                onRankingSearch(intent)
            },
            listState = rankingListState,
            modifier = modifier
        )
        DramaPage.Downloads -> DownloadQueueStyledScreen(
            tasks = downloads,
            onBack = { goUp(DramaPage.Home) },
            onRefresh = viewModel::refreshDownloads,
            modifier = modifier
        )
        DramaPage.Player -> DramaPlayerScreen(
            playback = playback,
            episodes = episodes,
            sources = detail.detail?.sources.orEmpty(),
            selectedSource = source,
            onPlayEpisode = viewModel::openEpisode,
            onSelectSource = { viewModel.selectPlaybackSource(it) },
            onRetryPlayback = viewModel::retryPlayback,
            hasAlternativeSource = viewModel.hasAlternativePlaybackSource(),
            onSwitchSource = viewModel::tryNextPlaybackSource,
            onBack = {
                viewModel.closePlayback()
                page = DramaPage.Detail
            },
            modifier = modifier,
            onPlaybackPositionChanged = viewModel::recordPlaybackPosition
        )
    }
    if (showDiagnostics) {
        VideoDiagnosticsDialog(diagnostics = diagnosticsProvider(), onDismiss = { showDiagnostics = false })
    }
}

@Composable
fun DramaExperience(
    viewModel: DramaViewModel,
    diagnosticsProvider: () -> List<VideoRequestDiagnostic>,
    onHomeBack: () -> Unit = {},
    modifier: Modifier = Modifier
) = DramaScreen(viewModel = viewModel, diagnosticsProvider = diagnosticsProvider, onHomeBack = onHomeBack, modifier = modifier)

internal enum class DramaPage { Home, Rankings, Detail, Downloads, Player }

internal fun usesDetailExperienceSwitch(page: DramaPage): Boolean = page == DramaPage.Detail

internal fun dramaBackDestination(page: DramaPage, detailOrigin: DramaPage = DramaPage.Home): DramaPage? = when (page) {
    DramaPage.Rankings -> DramaPage.Home
    DramaPage.Detail -> if (detailOrigin == DramaPage.Rankings) DramaPage.Rankings else DramaPage.Home
    DramaPage.Downloads -> DramaPage.Home
    DramaPage.Player -> DramaPage.Detail
    DramaPage.Home -> null
}

internal fun shouldHandleDramaHomeSystemBack(page: DramaPage): Boolean = page == DramaPage.Home

internal fun dramaHomeBackDestination(page: DramaPage, rankingSearchOrigin: Boolean): DramaPage? =
    if (page == DramaPage.Home && rankingSearchOrigin) DramaPage.Rankings else null

internal fun dramaRankingSubtitle(): String = "公开评分排行"

@Composable
fun DramaHomeScreen(
    rootStatus: DramaRootUiState,
    query: String,
    search: DramaSearchUiState,
    onSearch: (String) -> Unit,
    onRetrySearch: () -> Unit = {},
    onOpenTitle: (VideoTitle) -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editableQuery by remember(query) { mutableStateOf(query) }
    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("追剧", style = MaterialTheme.typography.headlineMedium)
        dramaHomeAvailabilityMessage(rootStatus)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = editableQuery,
                onValueChange = { editableQuery = it },
                modifier = Modifier.weight(1f),
                label = { Text("剧名") },
                singleLine = true
            )
            Button(onClick = { onSearch(editableQuery) }, enabled = !search.isLoading, modifier = Modifier.padding(top = 8.dp)) { Text("搜索") }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (search.isLoading) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(search.message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            if (search.canRetry) OutlinedButton(onClick = onRetrySearch, enabled = !search.isLoading) { Text("重试") }
        }
        Button(onClick = onOpenDownloads) { Text("下载列表") }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(search.results, key = { it.id }) { title ->
                Card(modifier = Modifier.fillMaxWidth().clickable { onOpenTitle(title) }) {
                    Column(Modifier.padding(12.dp)) {
                        Text(title.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        title.summary?.takeIf(String::isNotBlank)?.let { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoDiagnosticsDialog(
    diagnostics: List<VideoRequestDiagnostic>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val packageInfo = remember(context.packageName) {
        context.packageManager.getPackageInfo(context.packageName, 0)
    }
    val versionName = packageInfo.versionName ?: "未知"
    val versionCode = PackageInfoCompat.getLongVersionCode(packageInfo)
    val versionLabel = videoDiagnosticsVersionLabel(versionName, versionCode)
    val copiedText = videoDiagnosticsClipboardText(versionName, versionCode, diagnostics)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("片源调试")
                Text(versionLabel, style = MaterialTheme.typography.bodySmall)
            }
        },
        text = {
            LazyColumn {
                item { Text("复制内容包含网络与 DNS 信息；网址不含路径和参数。") }
                item { Spacer(Modifier.height(8.dp)) }
                items(diagnostics) { event ->
                    Text(event.displayText, style = MaterialTheme.typography.bodySmall)
                }
                if (diagnostics.isEmpty()) item { Text("尚未记录片源请求。请先搜索一次后再打开此处。") }
            }
        },
        confirmButton = {
            Button(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("片源调试", copiedText))
            }) { Text("复制诊断") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
fun DramaDetailScreen(
    detailTitle: VideoTitle?,
    detailMessage: String,
    isLoading: Boolean,
    detailCanRetry: Boolean = false,
    onRetry: (() -> Unit)? = null,
    sources: List<VideoSource>,
    selectedSource: VideoSource?,
    episodes: List<VideoEpisode>,
    selectedEpisodeIds: Set<String>,
    onBack: () -> Unit,
    onSelectSource: (VideoSource) -> Unit,
    onToggleEpisode: (String) -> Unit,
    onPlayEpisode: (VideoEpisode) -> Unit,
    onEnqueueSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onBack) { Text("返回") }
        Text(detailTitle?.name ?: "剧集详情", style = MaterialTheme.typography.headlineSmall)
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isLoading) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(if (isLoading) "加载中…" else detailMessage, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            if (detailCanRetry && onRetry != null) OutlinedButton(onClick = onRetry, enabled = !isLoading) { Text("重试") }
        }
        when (sourceSelectorLayoutFor(sources.size)) {
            SourceSelectorLayout.STATIC -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sources.forEach { source ->
                    SourceFilterChip(source, selectedSource, onSelectSource)
                }
            }
            SourceSelectorLayout.HORIZONTALLY_SCROLLABLE -> LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sources, key = { it.id }) { source ->
                    SourceFilterChip(source, selectedSource, onSelectSource)
                }
            }
        }
        Button(onClick = onEnqueueSelected, enabled = selectedEpisodeIds.isNotEmpty()) {
            Text("下载选中 (${selectedEpisodeIds.size})")
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(episodes, key = { it.id }) { episode ->
                val selected = episode.id in selectedEpisodeIds
                Card(modifier = Modifier.fillMaxWidth().clickable { onToggleEpisode(episode.id) }) {
                    Row(
                        Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(if (selected) "✓" else "○", modifier = Modifier.size(20.dp))
                        Text(episode.label, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { onPlayEpisode(episode) }) { Text("播放") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceFilterChip(
    source: VideoSource,
    selectedSource: VideoSource?,
    onSelectSource: (VideoSource) -> Unit
) {
    FilterChip(
        selected = selectedSource?.id == source.id,
        onClick = { onSelectSource(source) },
        label = { Text(source.label) }
    )
}

@OptIn(UnstableApi::class)
@Composable
fun DramaPlayerScreen(
    playback: DramaPlaybackUiState,
    episodes: List<VideoEpisode>,
    onPlayEpisode: (VideoEpisode) -> Unit,
    sources: List<VideoSource> = emptyList(),
    selectedSource: VideoSource? = null,
    onSelectSource: (VideoSource) -> Unit = {},
    onRetryPlayback: () -> Unit = {},
    hasAlternativeSource: Boolean = false,
    onSwitchSource: () -> Boolean = { false },
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    previewPosterUrl: String? = null,
    /** Position resolved for this exact source/episode; never inferred across sources. */
    initialPositionMs: Long = playback.initialPositionMs,
    /** Opaque ViewModel playback identity used to reject late checkpoints. */
    playbackToken: Int = playback.playbackToken,
    /** Persists local Media3 checkpoints; site players and cast do not call it. */
    onPlaybackPositionChanged: (Int, Long) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val playbackUrl = playback.media?.playbackUrl
    var castRetry by remember { mutableStateOf(0) }
    var discoveredMedia by remember(playback.episode?.id, playbackUrl) {
        mutableStateOf<com.lovelyreader.video.VideoMediaLink?>(null)
    }
    val effectiveMedia = playbackMedia(playback.media, discoveredMedia)
    val effectivePlaybackUrl = effectiveMedia?.playbackUrl
    val usesSitePlayer = effectiveMedia?.playbackMode == VideoPlaybackMode.SITE_PLAYER
    val castableMedia = effectiveMedia
    val castTarget = remember(castableMedia) { castMediaTarget(castableMedia) }
    val playerLayout = com.lovelyreader.ui.highFidelityPlayerLayout()
    val isPosterPreview = previewPosterUrl != null
    val mediaHeight = if (isPosterPreview) {
        playerLayout.previewMediaHeightDp.dp
    } else {
        (LocalConfiguration.current.screenWidthDp * 9 / 16).coerceIn(220, 380).dp
    }

    // The concept player is a true dark surface, including the system status
    // bar. Restore the paper chrome when leaving the player so other pages do
    // not inherit white-on-black system icons.
    DisposableEffect(Unit) {
        val activity = context as? android.app.Activity
        val window = activity?.window
        val previousStatusBarColor = window?.statusBarColor
        val previousSystemUiVisibility = window?.decorView?.systemUiVisibility
        window?.statusBarColor = android.graphics.Color.BLACK
        window?.decorView?.systemUiVisibility = (previousSystemUiVisibility ?: 0) and
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        onDispose {
            previousStatusBarColor?.let { window?.statusBarColor = it }
            previousSystemUiVisibility?.let { window?.decorView?.systemUiVisibility = it }
        }
    }
    val castController = remember(context.applicationContext) {
        VideoCastController(context.applicationContext)
    }
    val dlnaController = remember(context.applicationContext) {
        DlnaController(context.applicationContext)
    }
    val playerScope = rememberCoroutineScope()
    var dlnaRenderer by remember { mutableStateOf<DlnaRenderer?>(null) }
    var stoppingDlna by remember { mutableStateOf(false) }
    var dlnaStopFailed by remember { mutableStateOf(false) }
    val googleConnected by castController.connectionActive.collectAsState()
    val castingToTv = dlnaRenderer != null || googleConnected
    var selectionRevision by remember { mutableStateOf(0) }
    val revision = selectionRevision
    var castMessage by remember(revision, playbackUrl, castRetry) { mutableStateOf("") }
    var castFailed by remember(revision, playbackUrl, castRetry) { mutableStateOf(false) }
    var castProbingTimedOut by remember(playbackUrl, castRetry, playback.episode?.id) { mutableStateOf(false) }
    val tvPreferences = remember(context) { context.getSharedPreferences("drama_tv_playback", Context.MODE_PRIVATE) }
    var autoPlayOnTv by remember { mutableStateOf(tvPreferences.getBoolean("autoplay", false)) }
    val localPreferences = remember(context) { context.getSharedPreferences("drama_local_playback", Context.MODE_PRIVATE) }
    var autoPlayOnPhone by remember { mutableStateOf(localPreferences.getBoolean("autoplay", false)) }
    var localPlaybackMessage by remember(playback.episode?.id, playbackUrl) { mutableStateOf("") }
    var showPlaybackHelp by remember { mutableStateOf(false) }
    var playbackFinished by remember(playback.episode?.id, playbackUrl) { mutableStateOf(false) }
    val adjacent = adjacentEpisodes(playback.episode, episodes)
    // These indirections let the episode/source buttons checkpoint the old
    // Media3 item immediately before the ViewModel starts the next request.
    // The ViewModel still validates the opaque token, so a late callback cannot
    // overwrite a newer episode.
    var savePlaybackCheckpoint: (Long?) -> Unit = { _ -> }
    var onLocalEpisodeFinished: () -> Unit = {}
    val selectEpisode: (VideoEpisode) -> Unit = { episode ->
        if (!stoppingDlna && episode.id != playback.episode?.id) {
            if (!playbackFinished) savePlaybackCheckpoint(null)
            dlnaStopFailed = false
            selectionRevision++
            castController.clearMedia()
            onPlayEpisode(episode)
        }
    }
    val selectSource: (VideoSource) -> Unit = { source ->
        savePlaybackCheckpoint(null)
        dlnaStopFailed = false
        selectionRevision++
        castController.clearMedia()
        onSelectSource(source)
    }
    val onTvFinished by rememberUpdatedState<(Int) -> Unit> { completedRevision ->
        if (!stoppingDlna && completedRevision == selectionRevision) {
            val next = adjacent.next
            if (autoPlayOnTv && next != null) selectEpisode(next)
            else castMessage = "本集已播完"
        }
    }
    var dlnaRenderers by remember(playbackUrl) { mutableStateOf<List<DlnaRenderer>>(emptyList()) }
    var dlnaMessage by remember(playbackUrl) { mutableStateOf("") }
    var showDlnaPicker by remember(playbackUrl) { mutableStateOf(false) }
    var lightsOut by remember { mutableStateOf(false) }
    val cinemaScroll = rememberScrollState()
    BackHandler(enabled=lightsOut) { lightsOut=false }
    LaunchedEffect(lightsOut) { if(lightsOut) cinemaScroll.scrollTo(0) }
    var showNativeFullscreen by remember(effectivePlaybackUrl) { mutableStateOf(false) }
    val player = remember(effectivePlaybackUrl, usesSitePlayer, playback.episode?.id, playbackToken) {
        effectivePlaybackUrl?.takeUnless { usesSitePlayer }?.let { url ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(url))
            }
        }
    }
    val latestPlayer by rememberUpdatedState(player)
    val latestInitialPositionMs by rememberUpdatedState(initialPositionMs)
    val latestCastingToTv by rememberUpdatedState(castingToTv)
    var resumeApplied by remember(player, playbackToken) { mutableStateOf(false) }
    savePlaybackCheckpoint = { requestedPositionMs ->
        val localPlayer = player
        val explicitCheckpoint = requestedPositionMs != null
        val playerReadyForCheckpoint = resumeApplied &&
            localPlayer?.playbackState != Player.STATE_IDLE &&
            localPlayer?.playbackState != Player.STATE_ENDED &&
            !playbackFinished
        if (localPlayer != null && !usesSitePlayer && !latestCastingToTv && playback.episode != null &&
            (explicitCheckpoint || playerReadyForCheckpoint)
        ) {
            val position = (requestedPositionMs ?: localPlayer.currentPosition).coerceAtLeast(0L)
            onPlaybackPositionChanged(playbackToken, position)
        }
    }
    onLocalEpisodeFinished = {
        if (!latestCastingToTv && !usesSitePlayer) {
            savePlaybackCheckpoint(0L)
            val next = adjacent.next
            if (autoPlayOnPhone && next != null) {
                localPlaybackMessage = "本集已播完，正在播放下一集…"
                selectEpisode(next)
            } else {
                localPlaybackMessage = if (next == null) {
                    "本集已播完"
                } else {
                    "本集已播完，可点击“下一集”继续"
                }
            }
        }
    }
    val closePlayer: () -> Unit = {
        savePlaybackCheckpoint(null)
        onBack()
    }
    LaunchedEffect(player, castingToTv) {
        if (player != null && castingToTv) {
            player.pause()
        } else if (player != null) {
            if (player.playbackState == Player.STATE_IDLE && player.playerError == null) {
                // The ready listener applies the exact-episode checkpoint
                // before playWhenReady is enabled.
                player.playWhenReady = false
                player.prepare()
            } else if (player.playbackState == Player.STATE_READY) {
                if (!resumeApplied) {
                    val resumePosition = safeResumePositionMillis(initialPositionMs, player.duration)
                    if (resumePosition > 0L) player.seekTo(resumePosition)
                    resumeApplied = true
                }
                player.play()
            }
        }
    }
    LaunchedEffect(player, castingToTv, usesSitePlayer, playbackToken) {
        if (player == null || usesSitePlayer || castingToTv) return@LaunchedEffect
        while (true) {
            delay(8_000)
            if (!latestCastingToTv && player.isPlaying) savePlaybackCheckpoint(null)
        }
    }

    var nativePlaybackError by remember(player) { mutableStateOf(player?.playerError != null) }
    var nativeBuffering by remember(player) { mutableStateOf(player?.playbackState == Player.STATE_BUFFERING) }
    var nativeBufferingTimedOut by remember(player) { mutableStateOf(false) }
    var nativeRetryKey by remember(player) { mutableStateOf(0) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { nativePlaybackError = true }
            override fun onPlaybackStateChanged(playbackState: Int) {
                nativeBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    nativePlaybackError = false
                    playbackFinished = false
                    if (!resumeApplied) {
                        val resumePosition = safeResumePositionMillis(
                            latestInitialPositionMs,
                            player?.duration ?: 0L
                        )
                        if (resumePosition > 0L) player?.seekTo(resumePosition)
                        resumeApplied = true
                        if (!latestCastingToTv) player?.playWhenReady = true
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    playbackFinished = true
                    onLocalEpisodeFinished()
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying && !latestCastingToTv) savePlaybackCheckpoint(null)
            }
        }
        player?.addListener(listener)
        nativeBuffering = player?.playbackState == Player.STATE_BUFFERING
        if (player?.playerError != null) nativePlaybackError = true
        onDispose {
            if (!latestCastingToTv) savePlaybackCheckpoint(null)
            player?.removeListener(listener)
            player?.release()
        }
    }
    LaunchedEffect(player, nativeBuffering, nativeRetryKey) {
        nativeBufferingTimedOut = false
        if (player != null && nativeBuffering) {
            delay(15_000)
            if (player.playbackState == Player.STATE_BUFFERING) nativeBufferingTimedOut = true
        }
    }

    val retryCurrentPlayback: () -> Unit = {
        showPlaybackHelp = false
        if (!usesSitePlayer && player != null && (nativePlaybackError || nativeBufferingTimedOut)) {
            nativePlaybackError = false
            nativeRetryKey++
            player.prepare()
            player.playWhenReady = true
        } else {
            onRetryPlayback()
        }
    }
    val switchPlaybackSource: () -> Unit = {
        savePlaybackCheckpoint(null)
        if (onSwitchSource()) {
            showPlaybackHelp = false
        } else {
            localPlaybackMessage = "暂时没有可切换的片源"
        }
    }

    DisposableEffect(castController) {
        castController.register()
        onDispose {
            castController.clearMedia()
            castController.close()
        }
    }

    DisposableEffect(dlnaController) {
        onDispose { dlnaController.close() }
    }

    DisposableEffect(castableMedia, playback.episode?.id, castController, isPosterPreview, dlnaRenderer, castRetry, revision) {
        if (!isPosterPreview && dlnaRenderer == null && shouldConfigureCast(castableMedia)) {
            castController.setMedia(
                media = castableMedia,
                title = dramaPlayerHeaderLabel(playback.titleName, playback.episode?.label),
                currentPositionMs = { latestPlayer?.currentPosition ?: 0L },
                onRemotePlaybackStarted = { if (revision == selectionRevision) latestPlayer?.pause() },
                onMessage = { if (revision == selectionRevision) castMessage = it },
                onRemotePlaybackFinished = { onTvFinished(revision) },
                onRemotePlaybackFailed = { if (revision == selectionRevision) castFailed = true }
            )
        } else {
            castController.clearMedia()
        }
        onDispose { castController.clearMedia() }
    }

    LaunchedEffect(dlnaRenderer, castTarget, castRetry, playback.episode?.id, revision, stoppingDlna, dlnaStopFailed) {
        val renderer = dlnaRenderer ?: return@LaunchedEffect
        val target = castTarget ?: return@LaunchedEffect
        if (stoppingDlna || dlnaStopFailed) return@LaunchedEffect
        castFailed = false
        castMessage = "正在发送到 ${renderer.friendlyName}…"
        val accepted = dlnaController.playOn(renderer, target) {
            if (revision == selectionRevision) castMessage = it
        }
        if (revision != selectionRevision) return@LaunchedEffect
        if (!accepted) {
            castFailed = true
            castMessage = "电视未能播放这集，可以重试或换源。"
            return@LaunchedEffect
        }
        castMessage = "电视正在准备播放…"
        var playingObserved = false
        val finished = dlnaController.watchPlayback(renderer, target) {
            playingObserved = true
            if (revision == selectionRevision) castMessage = "已投屏，正在电视上播放"
        }
        if (revision != selectionRevision) return@LaunchedEffect
        if (finished) onTvFinished(revision)
        else {
            castFailed = !playingObserved
            castMessage = "未能确认电视播放状态，仍可手动换集。"
        }
    }

    val probingForTv = castingToTv && usesSitePlayer && castTarget == null && !castProbingTimedOut
    LaunchedEffect(probingForTv, playbackUrl, castRetry) {
        if (probingForTv) {
            delay(15_000)
            castProbingTimedOut = true
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(cinemaScroll)
            .background(if (lightsOut) Color.Black else Cinema),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(if(lightsOut) Color.Black else Cinema)
                .padding(horizontal = 18.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Orb(Icons.AutoMirrored.Outlined.ArrowBack,"返回选集",Gold,closePlayer)
            Text(
                dramaPlayerHeaderLabel(playback.titleName, playback.episode?.label),
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Orb(if(lightsOut) Icons.Outlined.LightMode else Icons.Outlined.Lightbulb,
                if(lightsOut) "开灯" else "熄灯", Gold) { lightsOut = !lightsOut }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if(lightsOut) (LocalConfiguration.current.screenHeightDp - 66).coerceAtLeast(160).dp else mediaHeight)
                .background(Color.Black),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            if (previewPosterUrl != null) {
                DramaPreviewSurface(
                    posterUrl = previewPosterUrl,
                    elapsedLabel = "00:21:41",
                    durationLabel = "39:08",
                    modifier = Modifier.fillMaxSize()
                )
            } else when {
                castingToTv -> {
                    if (probingForTv && playbackUrl != null) {
                        key(castRetry) {
                            SitePlayerWebView(
                                episodeUrl = playbackUrl,
                                onMediaDiscovered = { candidate -> discoveredMedia = candidate },
                                probeForTv = true,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    val unavailable = !playback.isLoading && castTarget == null && !probingForTv
                    if (castFailed || unavailable) {
                        PlayerProblemPanel(
                            title = "这集暂未投放到电视",
                            message = if (unavailable) {
                                "未找到电视可播放的地址，可重试或更换片源。"
                            } else castMessage.ifBlank { "电视暂时无法播放这集，可重试或更换片源。" },
                            onRetry = if (playback.episode != null && !stoppingDlna) ({
                                dlnaStopFailed = false
                                castFailed = false
                                if (castTarget == null) onRetryPlayback()
                                castRetry++
                            }) else null,
                            onSwitchSource = null,
                            retryLabel = "重试投屏"
                        )
                    } else {
                        Column(
                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }
                        ) {
                            Icon(Icons.Outlined.Cast, contentDescription = null, tint = Color(0xFFEAA18F))
                            Text(dlnaRenderer?.friendlyName ?: "电视投屏", color = Color.White, style = MaterialTheme.typography.titleMedium)
                            Text(
                                when {
                                    stoppingDlna -> "正在结束投屏…"
                                    playback.isLoading -> playback.message.ifBlank { "正在准备剧集…" }
                                    probingForTv -> "正在查找电视可播放的地址…"
                                    else -> castMessage.ifBlank { "正在准备电视播放…" }
                                },
                                color = Color.LightGray,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
                playback.isLoading -> PlayerLoadingIndicator(playback.message)
                usesSitePlayer && playbackUrl != null -> SitePlayerWebView(
                    episodeUrl = playbackUrl,
                    onMediaDiscovered = { candidate -> discoveredMedia = candidate },
                    hasAlternativeSource = hasAlternativeSource,
                    onSwitchSource = onSwitchSource,
                    modifier = Modifier.fillMaxSize()
                )
                player != null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    NativePlayerSurface(
                        player = player,
                        onFullscreen = { showNativeFullscreen = true },
                        onCheckpoint = { savePlaybackCheckpoint(null) },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (nativePlaybackError || nativeBufferingTimedOut) {
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .82f)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        PlayerProblemPanel(
                            title = if (nativePlaybackError) "播放遇到问题" else "播放器加载较慢",
                            message = if (nativePlaybackError) "当前片源暂时无法播放，请重试或选择其他片源。" else "等待超过 15 秒，可以重试或选择其他片源。",
                            onRetry = retryCurrentPlayback,
                            onSwitchSource = if (hasAlternativeSource) switchPlaybackSource else null
                        )
                        }
                    } else if (nativeBuffering) {
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        PlayerLoadingIndicator("正在加载视频…")
                        }
                    }
                }
                else -> PlayerProblemPanel(
                    title = "本集暂时无法播放",
                    message = playback.message.ifBlank { "当前片源暂时不可用，请选择其他片源。" },
                    onRetry = if (playback.episode != null &&
                        (playback.episode.sourceId == selectedSource?.id || episodes.isEmpty())) retryCurrentPlayback else null,
                    onSwitchSource = if (hasAlternativeSource) switchPlaybackSource else null
                )
            }
        }
        if (!lightsOut) {
        if (!isPosterPreview && playback.episode != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp),
                verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                Word("放映厅",22,Gold,Modifier.weight(1f),brush=true)
                if (episodes.isNotEmpty()) {
                    androidx.compose.material3.IconButton(onClick={adjacent.previous?.let(selectEpisode)},
                        enabled=adjacent.previous!=null && !stoppingDlna && !playback.isLoading) {
                        Icon(Icons.Outlined.SkipPrevious,"上一集",tint=if(adjacent.previous!=null && !stoppingDlna && !playback.isLoading) Gold else Color.White.copy(.38f))
                    }
                    androidx.compose.material3.IconButton(onClick={adjacent.next?.let(selectEpisode)},
                        enabled=adjacent.next!=null && !stoppingDlna && !playback.isLoading) {
                        Icon(Icons.Outlined.SkipNext,"下一集",tint=if(adjacent.next!=null && !stoppingDlna && !playback.isLoading) Gold else Color.White.copy(.38f))
                    }
                }
                androidx.compose.material3.IconButton(onClick = { showPlaybackHelp = true }) {
                    Icon(Icons.Outlined.HelpOutline, "播放帮助", tint=Gold)
                }
                if (player != null && !castingToTv) {
                    var speed by remember(player) { mutableStateOf(1f) }
                    TextButton(onClick={
                        speed=when(speed){1f->1.25f;1.25f->1.5f;1.5f->2f;2f->.75f;else->1f}
                        player.setPlaybackSpeed(speed)
                    }) { Word("$speed×",15,Gold) }
                }
            }
            if (localPlaybackMessage.isNotBlank()) {
                Text(
                    localPlaybackMessage,
                    color = Color(0xFFFFD6C9),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal=16.dp).padding(bottom=26.dp),
            verticalArrangement=Arrangement.spacedBy(9.dp)) {
            if(episodes.isNotEmpty()){
                val episodeScroll=rememberLazyListState()
                LaunchedEffect(episodes,playback.episode?.id) {
                    val current=episodes.indexOfFirst {it.id==playback.episode?.id}
                    if(current>=0) episodeScroll.scrollToItem((current-2).coerceAtLeast(0))
                }
                LazyRow(state=episodeScroll,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    items(episodes,key={it.id}){episode->
                        val active=episode.id==playback.episode?.id
                        Box(Modifier.widthIn(min=54.dp).height(49.dp).clip(RoundedCornerShape(13.dp))
                            .background(if(active)Gold else Color.White.copy(.09f))
                            .semantics {contentDescription=if(active) "正在播放 ${episode.label}" else "播放 ${episode.label}"}
                            .clickable(enabled=!active && !stoppingDlna) {selectEpisode(episode)}.padding(horizontal=9.dp),
                            contentAlignment=androidx.compose.ui.Alignment.Center){
                            Word(dramaEpisodeDisplayLabel(episode.label),15,if(active)Cinema else Color.White,bold=active)
                        }
                    }
                }
            }
            if(sources.isNotEmpty()) {
                LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp),
                    verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    item { Word("片源",14,Color.LightGray) }
                    items(sources,key={it.id}) { item ->
                        val chosen=item.id==selectedSource?.id
                        Choice(item.label,chosen,true,Modifier.widthIn(max=180.dp)) {
                            if(!chosen && playback.episode!=null && !stoppingDlna) selectSource(item)
                        }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                if (castTarget != null && !castingToTv) {
                    Button(onClick = {
                        showDlnaPicker = true
                        dlnaRenderers = emptyList()
                        dlnaMessage = "正在搜索同一无线网络下支持投屏的电视…"
                        dlnaController.discover { devices, message ->
                            dlnaRenderers = devices
                            dlnaMessage = message
                        }
                    }, colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color.White), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 4.dp)) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Cast, contentDescription = "投屏到电视", tint = Color.White, modifier = Modifier.size(22.dp))
                            Text("投屏到电视")
                        }
                    }
                } else if (isPosterPreview) {
                    // Keep the concept's cast affordance visible in the
                    // visual fixture, but make it explicitly inert because
                    // the poster preview has no receiver-loadable media.
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.Cast, contentDescription = "投屏到电视", tint = Color.White.copy(alpha = .78f), modifier = Modifier.size(22.dp))
                        Text("投屏到电视", color = Color.White.copy(alpha = .78f))
                    }
                }
                if (dlnaRenderer == null && (castTarget != null || googleConnected) && castController.isAvailable) {
                    AndroidView(
                        factory = { viewContext ->
                            MediaRouteButton(viewContext).apply {
                                contentDescription = "选择投屏设备"
                                CastButtonFactory.setUpMediaRouteButton(viewContext, this)
                            }
                        },
                        modifier = Modifier.size(40.dp)
                    )
                }
                if (!castingToTv && usesSitePlayer && castTarget == null) {
                    Text(dramaStatusCopy(DramaStatus.CastTargetUnavailable), modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Color.LightGray)
                }
                if (isPosterPreview && castTarget == null) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = "投屏状态", tint = Color.LightGray, modifier = Modifier.size(18.dp))
                        Text(
                            "当前片源使用站内播放器时不可投屏",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                            color = Color.LightGray,
                            maxLines = 1,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
            if (castingToTv) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text("电视自动连播", color = Color.White, modifier = Modifier.weight(1f))
                    Switch(
                        checked = autoPlayOnTv,
                        onCheckedChange = {
                            autoPlayOnTv = it
                            tvPreferences.edit().putBoolean("autoplay", it).apply()
                        },
                        modifier = Modifier.semantics { contentDescription = "电视自动连播" }
                    )
                }
                dlnaRenderer?.let { renderer ->
                    TextButton(
                        enabled = !stoppingDlna,
                        onClick = {
                            stoppingDlna = true
                            playerScope.launch {
                                val stopped = dlnaController.stop(renderer)
                                dlnaStopFailed = !stopped
                                if (stopped) {
                                    dlnaRenderer = null
                                } else {
                                    castMessage = "未能确认电视已停止，请重试或用电视遥控器停止。"
                                }
                                stoppingDlna = false
                            }
                        }
                    ) { Text("结束投屏", color = Color(0xFFEAA18F)) }
                }
                if (dlnaStopFailed) {
                    TextButton(onClick = {
                        dlnaRenderer = null
                        dlnaStopFailed = false
                        castMessage = "已切回手机；电视未确认停止。"
                    }) { Text("切回手机", color = Color(0xFFEAA18F)) }
                } else if (dlnaRenderer == null && googleConnected) {
                    TextButton(onClick = castController::endSession) { Text("结束投屏", color = Color(0xFFEAA18F)) }
                }
            } else if (castMessage.isNotBlank()) {
                Text(castMessage, style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
            }
            if (!castingToTv && !isPosterPreview && player != null && adjacent.next != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("手机自动连播", color = Color.White)
                        Text(
                            "本地视频播完后自动打开下一集",
                            color = Color.LightGray,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Switch(
                        checked = autoPlayOnPhone,
                        onCheckedChange = {
                            autoPlayOnPhone = it
                            localPreferences.edit().putBoolean("autoplay", it).apply()
                        },
                        modifier = Modifier.semantics { contentDescription = "手机自动连播" }
                    )
                }
            }

        }
        }
    }
    if (showDlnaPicker) {
        AlertDialog(
            onDismissRequest = { showDlnaPicker = false },
            title = { Text("选择电视") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(dlnaMessage, style = MaterialTheme.typography.bodyMedium)
                    dlnaRenderers.forEach { renderer ->
                        OutlinedButton(
                            onClick = {
                                showDlnaPicker = false
                                if (castTarget != null && !castController.isConnected) {
                                    dlnaStopFailed = false
                                    dlnaRenderer = renderer
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(renderer.friendlyName) }
                    }
                }
            },
            confirmButton = {
                OutlinedButton(onClick = { showDlnaPicker = false }) { Text("关闭") }
            }
        )
    }
    if (showPlaybackHelp) {
        PlaybackHelpDialog(
            usesSitePlayer = usesSitePlayer,
            canSwitchSource = hasAlternativeSource,
            onRetry = retryCurrentPlayback,
            onSwitchSource = switchPlaybackSource,
            onDismiss = { showPlaybackHelp = false }
        )
    }
    if (showNativeFullscreen && player != null) {
        val activity = context.findMainActivity()
        DisposableEffect(activity) {
            activity?.enterVideoImmersive()
            onDispose { activity?.exitVideoImmersive() }
        }
        Dialog(
            onDismissRequest = { showNativeFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = androidx.compose.ui.Alignment.Center) {
            AndroidView(
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        this.player = player
                        useController = true
                        controllerAutoShow = true
                        controllerHideOnTouch = nativePlayerControls().hideOnTouch
                        controllerShowTimeoutMs = nativePlayerControls().showTimeoutMs
                        setFullscreenButtonClickListener {
                            showNativeFullscreen = false
                        }
                    }
                },
                update = { it.player = player },
                modifier = Modifier.fillMaxSize().background(Color.Black)
            )
            if (nativePlaybackError || nativeBufferingTimedOut) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .82f)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                PlayerProblemPanel(
                    title = if (nativePlaybackError) "播放遇到问题" else "播放器加载较慢",
                    message = if (nativePlaybackError) "当前片源暂时无法播放，请重试或选择其他片源。" else "等待超过 15 秒，可以重试或选择其他片源。",
                    onRetry = retryCurrentPlayback,
                    onSwitchSource = if (hasAlternativeSource) ({
                        showNativeFullscreen = false
                        switchPlaybackSource()
                        Unit
                    }) else null
                )
                }
            } else if (nativeBuffering) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                PlayerLoadingIndicator("正在加载视频…")
                }
            }
            }
        }
    }
}

@Composable
private fun PlayerLoadingIndicator(message: String) {
    Column(
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(20.dp)
    ) {
        CircularProgressIndicator(color = Color(0xFFEAA18F), modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
        Text(message.ifBlank { "正在加载播放器…" }, color = Color.White, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun PlaybackHelpDialog(
    usesSitePlayer: Boolean,
    canSwitchSource: Boolean,
    onRetry: () -> Unit,
    onSwitchSource: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Color(0xFFB34F3A)) },
        title = { Text("没有画面？") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("先重试当前片源；如果仍然没有画面，再换一个片源。")
                Text(
                    if (usesSitePlayer) {
                        "当前是站内播放器，画面由第三方页面渲染，应用不一定能准确观察到页面内部的黑屏或卡住。"
                    } else {
                        "当前是本地视频播放器，应用可以观察加载和播放状态；网络或片源异常时仍可能需要换源。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onDismiss) { Text("关闭") }
                Button(onClick = onRetry) { Text("重试当前片源") }
            }
        },
        dismissButton = if (canSwitchSource) {
            {
                OutlinedButton(onClick = onSwitchSource) { Text("换个片源") }
            }
        } else null
    )
}

@Composable
private fun PlayerProblemPanel(
    title: String,
    message: String,
    onRetry: (() -> Unit)?,
    onSwitchSource: (() -> Unit)?,
    retryLabel: String = "重新播放"
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1F1B25)),
        border = BorderStroke(1.dp, Gold.copy(.21f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Gold, modifier = Modifier.size(23.dp))
                Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(message, color = Color(0xFFD1CAD4), style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (onRetry != null || onSwitchSource != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (onRetry != null) {
                        Button(
                            onClick = onRetry,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Cinema)
                        ) { Text(retryLabel, maxLines = 1) }
                    }
                    if (onSwitchSource != null) {
                        OutlinedButton(onClick = onSwitchSource, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, Gold)) {
                            Text("换个片源", color = Color.White, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Debug-only poster preview. It deliberately does not construct a media
 * player; the label below the controls makes the missing live media explicit
 * while keeping the concept's image/control geometry available for visual QA.
 */
@Composable
private fun DramaPreviewSurface(
    posterUrl: String,
    elapsedLabel: String,
    durationLabel: String,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.background(Color.Black)) {
        DramaPoster(
            url = posterUrl,
            title = "播放器预览",
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEA000000))))
                .padding(horizontal = 18.dp, vertical = 18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = "播放", tint = Color.White, modifier = Modifier.size(28.dp))
                    Text("$elapsedLabel / $durationLabel", color = Color.White, fontSize = 14.sp)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Outlined.Fullscreen, contentDescription = "全屏", tint = Color.White, modifier = Modifier.size(24.dp))
                    Text("全屏", color = Color.White, fontSize = 13.sp)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = .42f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(.56f)
                            .fillMaxHeight()
                            .background(Gold)
                    )
                    Box(
                        modifier = Modifier
                            .align(androidx.compose.ui.Alignment.CenterStart)
                            .padding(start = 56.dp)
                            .size(12.dp)
                            .background(Color.White, androidx.compose.foundation.shape.CircleShape)
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun NativePlayerSurface(
    player: ExoPlayer,
    onFullscreen: () -> Unit,
    onCheckpoint: () -> Unit = {},
    modifier: Modifier = Modifier,
    immersive: Boolean = false
) {
    var positionMs by remember(player) { mutableStateOf(0L) }
    var durationMs by remember(player) { mutableStateOf(0L) }
    var isPlaying by remember(player) { mutableStateOf(player.isPlaying) }
    var draggedProgress by remember(player) { mutableStateOf<Float?>(null) }

    LaunchedEffect(player) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.takeIf { it > 0L } ?: 0L
            isPlaying = player.isPlaying
            delay(500)
        }
    }

    val progress = draggedProgress ?: if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    var quick by remember(player) { mutableStateOf(false) }
    var controls by remember(player, immersive) { mutableStateOf(true) }
    LaunchedEffect(immersive, controls, isPlaying, draggedProgress, quick) {
        if (immersive && isPlaying && controls && draggedProgress == null && !quick) {
            delay(3500)
            controls = false
        }
        if (!isPlaying) controls = true
    }
    Box(modifier = modifier.background(Color.Black)) {
        AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )
        Box(Modifier.fillMaxSize().pointerInput(player, immersive) {
            awaitEachGesture {
                val down=awaitFirstDown()
                if (awaitLongPressOrCancellation(down.id) != null) {
                    val original = player.playbackParameters
                    try {
                        player.setPlaybackSpeed(2f)
                        quick=true
                        waitForUpOrCancellation()
                    } finally {
                        player.playbackParameters=original
                        quick=false
                    }
                } else if (immersive) controls = !controls
            }
        })
        if (quick) Word("2×  快进中",14,Gold,Modifier.align(androidx.compose.ui.Alignment.TopCenter).padding(12.dp))
        if (controls) Box(
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000))))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Slider(
                    value = progress,
                    onValueChange = { draggedProgress = it },
                    onValueChangeFinished = {
                        draggedProgress?.let { player.seekTo((it * durationMs).toLong()) }
                        draggedProgress = null
                        onCheckpoint()
                    },
                    enabled = durationMs > 0L,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Gold,
                        inactiveTrackColor = Color.White.copy(alpha = .42f),
                        disabledThumbColor = Color.White.copy(alpha = .5f),
                        disabledActiveTrackColor = Color.White.copy(alpha = .32f),
                        disabledInactiveTrackColor = Color.White.copy(alpha = .18f)
                    ),
                    modifier = Modifier.fillMaxWidth().height(24.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(onClick = { player.seekBack() }) {
                        Icon(Icons.Outlined.Replay5, contentDescription = "后退 5 秒", tint = Color.White)
                    }
                    IconButton(onClick = {
                        if (player.isPlaying) {
                            player.pause()
                            onCheckpoint()
                        } else {
                            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                            player.play()
                        }
                        isPlaying = player.isPlaying
                    }) {
                        Icon(
                            if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = if (isPlaying) "暂停" else "播放",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = { player.seekForward() }) {
                        Icon(Icons.Outlined.Forward5, contentDescription = "前进 5 秒", tint = Color.White)
                    }
                    Text(
                        "${formatVideoTime(positionMs)} / ${formatVideoTime(durationMs)}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onFullscreen) {
                        Icon(Icons.Outlined.Fullscreen, contentDescription = "全屏", tint = Color.White)
                    }
                }
            }
        }
    }
}

private fun formatVideoTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}

/** Hosts only the provider's player entry point. It never extracts or rewrites player data. */
@Composable
private fun SitePlayerWebView(
    episodeUrl: String,
    onMediaDiscovered: (com.lovelyreader.video.VideoMediaLink) -> Unit,
    hasAlternativeSource: Boolean = false,
    onSwitchSource: () -> Boolean = { false },
    probeForTv: Boolean = false,
    modifier: Modifier = Modifier
) {
    var retryKey by remember(episodeUrl) { mutableStateOf(0) }
    key(episodeUrl, retryKey) {
    var playerReady by remember { mutableStateOf(false) }
    var entryPageFinished by remember { mutableStateOf(false) }
    var mainFrameFailed by remember { mutableStateOf(false) }
    var providerFailed by remember { mutableStateOf(false) }
    var confirmedPlayerUrl by remember { mutableStateOf<String?>(null) }
    var loadTimedOut by remember { mutableStateOf(false) }
    LaunchedEffect(episodeUrl, retryKey) {
        loadTimedOut = false
        delay(15_000)
        if (!playerReady && !providerFailed) loadTimedOut = true
    }
    Box(modifier = modifier) {
    AndroidView(
        factory = { viewContext ->
            WebView(viewContext).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                // The provider gateway is embedded cross-origin. Chrome sends
                // the browser UA and permits the provider's session cookies;
                // the default Android WebView marker (`; wv`) otherwise makes
                // several gateways return only an empty black shell.
                settings.userAgentString = browserCompatibleSitePlayerUserAgent(settings.userAgentString)
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.mediaPlaybackRequiresUserGesture = probeForTv
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                setBackgroundColor(android.graphics.Color.BLACK)
                overScrollMode = WebView.OVER_SCROLL_NEVER
                addJavascriptInterface(
                    SitePlayerFrameBridge(
                        episodeUrl = episodeUrl,
                        onPlayerFrameFound = { playerUrl ->
                            post {
                                confirmedPlayerUrl = playerUrl
                            }
                        },
                        onPlayerContainerFound = {
                            post { playerReady = shouldRevealProviderPlayerContainer(true) }
                        }
                    ),
                    "LovelyPlayerBridge"
                )
                if (probeForTv) {
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    isFocusable = false
                    setOnTouchListener { _, _ -> true }
                } else {
                    webChromeClient = SitePlayerWebChromeClient(viewContext, episodeUrl) { playerUrl ->
                        confirmedPlayerUrl = playerUrl
                    }
                }
                webViewClient = SitePlayerWebViewClient(
                    episodeUrl = episodeUrl,
                    onPlayerFrameFound = { playerUrl ->
                        confirmedPlayerUrl = playerUrl
                    },
                    onPlayerReady = { playerReady = true },
                    onEntryPageFinished = { entryPageFinished = true },
                    onMainFrameFailed = { mainFrameFailed = true },
                    onProviderFrameFailed = { providerFailed = true },
                    onMediaDiscovered = onMediaDiscovered,
                    confirmedPlayerUrl = { confirmedPlayerUrl }
                )
                alpha = 0f
                loadUrl(episodeUrl)
            }
        },
        update = { webView ->
            webView.alpha = if (probeForTv) 0f else when (sitePlayerContentVisibility(entryPageFinished, playerReady, mainFrameFailed, providerFailed)) {
                SitePlayerContentVisibility.Visible -> 1f
                SitePlayerContentVisibility.Hidden, SitePlayerContentVisibility.Failed -> 0f
            }
            if (shouldLoadSitePlayerEntry(webView.url, episodeUrl, confirmedPlayerUrl)) {
                webView.loadUrl(episodeUrl)
            }
        },
        onRelease = { webView ->
            // A switched-away provider must not keep playing in a detached WebView.
            // Pending site probes may still run briefly, so do not destroy the view here.
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.onPause()
        },
        modifier = Modifier.fillMaxSize()
    )
    val visibility = sitePlayerContentVisibility(entryPageFinished, playerReady, mainFrameFailed, providerFailed)
    if (!probeForTv) when (sitePlayerFeedback(playerReady, visibility == SitePlayerContentVisibility.Failed, loadTimedOut)) {
        SitePlayerFeedback.Failed -> Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            PlayerProblemPanel(
                title = "播放器连接失败",
                message = "当前片源暂时无法连接，请重试或选择其他片源。",
                onRetry = { retryKey++ },
                onSwitchSource = if (hasAlternativeSource) ({ onSwitchSource(); Unit }) else null
            )
        }
        SitePlayerFeedback.Slow -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .90f)), contentAlignment = androidx.compose.ui.Alignment.Center) {
            PlayerProblemPanel(
                title = "播放器加载较慢",
                message = "等待超过 15 秒，可以重试或选择其他片源。",
                onRetry = { retryKey++ },
                onSwitchSource = if (hasAlternativeSource) ({ onSwitchSource(); Unit }) else null
            )
        }
        SitePlayerFeedback.Loading -> Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = androidx.compose.ui.Alignment.Center) {
            PlayerLoadingIndicator("正在加载播放器…")
        }
        SitePlayerFeedback.None -> Unit
    }
    }
    }
}

private class SitePlayerWebViewClient(
    private val episodeUrl: String,
    private val onPlayerFrameFound: (String) -> Unit,
    private val onPlayerReady: () -> Unit,
    private val onEntryPageFinished: () -> Unit,
    private val onMainFrameFailed: () -> Unit,
    private val onProviderFrameFailed: () -> Unit,
    private val onMediaDiscovered: (com.lovelyreader.video.VideoMediaLink) -> Unit,
    private val confirmedPlayerUrl: () -> String?
) : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        !isAllowedSitePlayerNavigation(request.url.toString())

    override fun onPageFinished(view: WebView, url: String) {
        super.onPageFinished(view, url)
        // Some WebView versions report the iframe's completed URL without a
        // preceding onLoadResource callback. Treat that completed external
        // player page as a confirmed frame so the app does not leave the
        // player permanently transparent.
        visibleProviderPlayerUrl(url, episodeUrl)?.let { playerUrl ->
            Log.i("LovelyPlayer", "provider frame finished url=${redactPlayerDiagnosticUrl(playerUrl)}")
            onPlayerFrameFound(playerUrl)
            onPlayerReady()
            return
        }
        if (shouldRevealConfirmedProviderPlayer(url, confirmedPlayerUrl())) {
            onPlayerReady()
            return
        }
        if (!isSitePlayerEntryPage(url, episodeUrl)) return
        onEntryPageFinished()
        // The page replaces its document while bootstrapping the provider player.
        // A probe injected before that replacement is discarded, so check again
        // after the site's scripts have completed their own player setup.
        probeProviderFrame(view)
        view.postDelayed({ probeProviderFrame(view) }, 1_000)
        view.postDelayed({ probeProviderFrame(view) }, 3_000)
        view.postDelayed({ probeProviderFrame(view) }, 6_000)
        view.postDelayed({ probeProviderFrame(view) }, 10_000)
        view.postDelayed({ probeProviderFrame(view) }, 15_000)
        view.postDelayed({ probeProviderFrame(view) }, 20_000)
    }

    override fun onLoadResource(view: WebView, url: String) {
        super.onLoadResource(view, url)
        com.lovelyreader.video.runtimeMediaFromLoadedUrl(url)?.let { media ->
            Log.i("LovelyCast", "runtimeMediaCandidate=${com.lovelyreader.video.redactVideoUrl(media.playbackUrl)}")
            onMediaDiscovered(media)
        }
        if (isProviderFrameRequest(url, episodeUrl)) {
            Log.i("LovelyPlayer", "provider frame request url=${redactPlayerDiagnosticUrl(url)}")
            onPlayerFrameFound(url)
            isolateProviderPlayer(view)
            view.postDelayed({ isolateProviderPlayer(view) }, 500)
            view.postDelayed({ isolateProviderPlayer(view) }, 2_000)
        }
        if (url.contains("quanzhantonglan.js", ignoreCase = true)) {
            view.postDelayed({ hideProviderAnnouncement(view) }, 250)
            view.postDelayed({ hideProviderAnnouncement(view) }, 1_000)
            view.postDelayed({ hideProviderAnnouncement(view) }, 3_000)
        }
    }

    override fun onReceivedError(
        view: WebView,
        request: WebResourceRequest,
        error: android.webkit.WebResourceError
    ) {
        super.onReceivedError(view, request, error)
        val resourceUrl = request.url.toString()
        Log.w(
            "LovelyPlayer",
            "web resource error main=${request.isForMainFrame} code=${error.errorCode} " +
                "description=${error.description} url=${redactPlayerDiagnosticUrl(resourceUrl)}"
        )
        // A failed optional asset must not hide a provider frame that can
        // still render.  Only the iframe navigation (the opaque `url` request)
        // is a fatal WebView error; later asset failures are handled by the
        // provider controls or the bounded loading timeout.
        if (isFatalSitePlayerRequest(resourceUrl, episodeUrl)) {
            onProviderFrameFailed()
        }
        if (request.isForMainFrame) onMainFrameFailed()
    }

    override fun onReceivedHttpError(
        view: WebView,
        request: WebResourceRequest,
        errorResponse: android.webkit.WebResourceResponse
    ) {
        super.onReceivedHttpError(view, request, errorResponse)
        val resourceUrl = request.url.toString()
        Log.w(
            "LovelyPlayer",
            "web http error main=${request.isForMainFrame} status=${errorResponse.statusCode} " +
                "url=${redactPlayerDiagnosticUrl(resourceUrl)}"
        )
        if (errorResponse.statusCode >= 400 &&
            isFatalSitePlayerRequest(resourceUrl, episodeUrl)
        ) {
            onProviderFrameFailed()
        }
        if (request.isForMainFrame && errorResponse.statusCode >= 400) onMainFrameFailed()
    }

    private fun probeProviderFrame(view: WebView) {
        isolateProviderPlayer(view)
        view.evaluateJavascript(
            """(function(){var p=document.querySelector('.MacPlayer');var f=p?p.querySelector('iframe[src]'):document.querySelector('iframe[src]');var u=f?f.src:'';var inlineMedia=p&&p.querySelector('video,audio,canvas,object,embed');if(p&&inlineMedia&&window.LovelyPlayerBridge){window.LovelyPlayerBridge.onPlayerContainer();}if(u&&window.LovelyPlayerBridge){window.LovelyPlayerBridge.onFrame(u);}return u;})()"""
        ) { rawUrl ->
            val candidate = rawUrl?.trim()?.removePrefix("\"")?.removeSuffix("\"")?.takeIf(String::isNotBlank)
            val playerUrl = visibleProviderPlayerUrl(candidate, episodeUrl) ?: return@evaluateJavascript
            onPlayerFrameFound(playerUrl)
        }
    }

    private fun hideProviderAnnouncement(view: WebView) {
        view.evaluateJavascript(
            """(function(){var notice=document.querySelector('.global_notice_wrapper');if(notice){notice.style.setProperty('display','none','important');}return '';})()""",
            null
        )
    }

    /**
     * Preserve the provider iframe in its original page context, while removing the catalogue
     * site's logo, navigation, advertisements and page title from the WebView viewport.
     */
    private fun isolateProviderPlayer(view: WebView) {
        val selectors = providerSiteChromeSelectors().joinToString(",")
        view.evaluateJavascript(
            """(function(){
                var player=document.querySelector('.MacPlayer');
                if(!player){return false;}
                document.querySelectorAll('$selectors').forEach(function(node){
                    if(node!==player&&!node.contains(player)){node.style.setProperty('display','none','important');}
                });
                var parent=player.parentElement;
                while(parent&&parent!==document.body){
                    Array.prototype.forEach.call(parent.children,function(sibling){
                        if(sibling!==player&&!sibling.contains(player)){sibling.style.setProperty('display','none','important');}
                    });
                    parent=parent.parentElement;
                }
                document.body.style.setProperty('margin','0','important');
                document.documentElement.style.setProperty('margin','0','important');
                document.documentElement.style.setProperty('width','100%','important');
                document.documentElement.style.setProperty('height','100%','important');
                document.documentElement.style.setProperty('overflow','hidden','important');
                document.body.style.setProperty('width','100%','important');
                document.body.style.setProperty('height','100%','important');
                document.body.style.setProperty('overflow','hidden','important');
                player.style.setProperty('margin','0','important');
                player.style.setProperty('position','fixed','important');
                player.style.setProperty('inset','0','important');
                player.style.setProperty('width','100vw','important');
                player.style.setProperty('height','100vh','important');
                player.querySelectorAll('iframe,video').forEach(function(media){
                    media.style.setProperty('width','100%','important');
                    media.style.setProperty('height','100%','important');
                });
                return true;
            })()""".trimIndent(),
            null
        )
    }
}

private fun redactPlayerDiagnosticUrl(value: String): String = runCatching {
    val uri = android.net.Uri.parse(value)
    uri.buildUpon().clearQuery().fragment(null).build().toString()
}.getOrDefault(value.substringBefore('?').substringBefore('#'))

private class SitePlayerFrameBridge(
    private val episodeUrl: String,
    private val onPlayerFrameFound: (String) -> Unit,
    private val onPlayerContainerFound: () -> Unit
) {
    @JavascriptInterface
    fun onFrame(candidate: String?) {
        val playerUrl = visibleProviderPlayerUrl(candidate, episodeUrl)
        playerUrl?.let(onPlayerFrameFound)
    }

    @JavascriptInterface
    fun onPlayerContainer() {
        onPlayerContainerFound()
    }
}

private class SitePlayerWebChromeClient(
    private val context: android.content.Context,
    private val episodeUrl: String,
    private val onPlayerFrameFound: (String) -> Unit
) : android.webkit.WebChromeClient() {
    override fun onShowCustomView(
        view: android.view.View,
        callback: android.webkit.WebChromeClient.CustomViewCallback
    ) {
        context.findMainActivity()?.enterVideoFullscreen(view, callback)
            ?: callback.onCustomViewHidden()
    }

    @Suppress("DEPRECATION")
    override fun onShowCustomView(
        view: android.view.View,
        requestedOrientation: Int,
        callback: android.webkit.WebChromeClient.CustomViewCallback
    ) = onShowCustomView(view, callback)

    override fun onHideCustomView() {
        context.findMainActivity()?.exitVideoFullscreen(notifyPage = false)
    }

    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
        val prefix = "__LOVELY_PLAYER_FRAME__"
        val candidate = message.message().removePrefix(prefix).takeIf { message.message().startsWith(prefix) }
        val playerUrl = visibleProviderPlayerUrl(candidate, episodeUrl)
        if (playerUrl != null) onPlayerFrameFound(playerUrl)
        return super.onConsoleMessage(message)
    }
}

private tailrec fun Context.findMainActivity(): com.lovelyreader.MainActivity? = when (this) {
    is com.lovelyreader.MainActivity -> this
    is ContextWrapper -> baseContext.findMainActivity()
    else -> null
}

@Composable
fun DownloadQueueScreen(
    tasks: List<VideoDownloadTask>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack) { Text("返回") }
            Button(onClick = onRefresh) { Text("刷新") }
        }
        Text("下载列表", style = MaterialTheme.typography.headlineSmall)
        if (tasks.isEmpty()) Text("还没有下载记录")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tasks, key = { it.id }) { task -> DownloadTaskCard(task) }
        }
    }
}

@Composable
private fun DownloadTaskCard(task: VideoDownloadTask) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text("${downloadSourceDisplayLabel(task.sourceId)} · ${recentEpisodeDisplayLabel(task.episodeId)}", style = MaterialTheme.typography.titleSmall)
            Text(task.status.label(), style = MaterialTheme.typography.bodySmall)
            task.localUri?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

internal fun VideoDownloadStatus.label(): String = when (this) {
    VideoDownloadStatus.QUEUED -> "等待下载"
    VideoDownloadStatus.DOWNLOADING -> "正在下载"
    VideoDownloadStatus.COMPLETED -> "已下载完成"
    VideoDownloadStatus.FAILED -> "下载没有完成"
}
