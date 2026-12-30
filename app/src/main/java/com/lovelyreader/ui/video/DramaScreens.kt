package com.lovelyreader.ui.video

import android.content.Context
import android.content.ContextWrapper
import android.content.ClipData
import android.content.ClipboardManager
import android.view.LayoutInflater
import android.view.View
import android.util.Log
import com.lovelyreader.video.PlayerScriptRecovery
import com.lovelyreader.video.EntryConnection
import com.lovelyreader.video.isPlayerDecodingFailure
import com.lovelyreader.video.playerAssetHost
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Refresh
import com.lovelyreader.ui.campScene
import com.lovelyreader.ui.campClick
import com.lovelyreader.ui.LocalStill
import com.lovelyreader.ui.Gold
import com.lovelyreader.ui.Cinema
import com.lovelyreader.ui.CampSheet
import com.lovelyreader.ui.Cloud
import com.lovelyreader.ui.Mist
import com.lovelyreader.ui.Capsule
import com.lovelyreader.ui.Orb
import com.lovelyreader.ui.Word
import androidx.core.content.pm.PackageInfoCompat
import androidx.mediarouter.app.MediaRouteButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.semantics.stateDescription
import kotlin.math.roundToLong
import kotlin.math.roundToInt
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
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
    val queueMessage by viewModel.queueMessage.collectAsState()
    val submitting by viewModel.submitting.collectAsState()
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
    var resumeEntry by remember { mutableStateOf(startPage == DramaPage.Player) }
    val detailState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    fun leavePlayer() {
        val destination = playerReturnPage(resumeEntry, detail.detail != null)
        viewModel.closePlayback()
        goUp(destination)
    }
    BackHandler(enabled = page != DramaPage.Home) {
        if (page == DramaPage.Player) leavePlayer()
        else goUp(dramaBackDestination(page, detailOrigin) ?: DramaPage.Home)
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

    fun showListing(title: VideoTitle) {
        detailState.removeState("detail")
        viewModel.openTitle(title)
        detailOrigin = DramaPage.Home
        page = DramaPage.Detail
    }
    LaunchedEffect(page, search, query) {
        if (page == DramaPage.Home && !showDiagnostics) {
            viewModel.takeCatalogueMatch(search)?.let(::showListing)
        }
    }
    if (page == DramaPage.Home) {
        androidx.compose.runtime.DisposableEffect(viewModel) {
            onDispose { viewModel.cancelCataloguePick() }
        }
    }

    val sceneLevel = when (page) {
        DramaPage.Home -> if (rankingSearchOrigin) 2 else 0
        DramaPage.Detail -> 3
        DramaPage.Rankings, DramaPage.Downloads -> 1
        DramaPage.Player -> 4
    }
    // The player owns its insets so the picture can use the whole window.
    val target = (if (page == DramaPage.Player) modifier else modifier.safeDrawingPadding())
        .campScene(page, sceneLevel, enabled=page!=DramaPage.Player, fullPage=true)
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
                resumeEntry = true
                viewModel.resumeViewing(recent)
                page = DramaPage.Player
            },
            onSearch = { queryText ->
                if (queryText.isEmpty()) rankingSearchOrigin = false
                viewModel.submitSearch(queryText)
            },
            onRetrySearch = viewModel::retrySearch,
            onOpenTitle = ::showListing,
            onPick = { viewModel.findCatalogueTitle(it.title,it.year) },
            onEdit = viewModel::cancelCataloguePick,
            onOpenRankings = {
                rankingSearchOrigin = false
                page = DramaPage.Rankings
            },
            onOpenDownloads = {
                viewModel.refreshDownloads()
                page = DramaPage.Downloads
            },
            onShowDiagnostics = { viewModel.cancelCataloguePick(); showDiagnostics = true },
            listState = homeListState,
            modifier = target
        )
        DramaPage.Detail -> detailState.SaveableStateProvider("detail") {
            DramaDetailCompactScreen(
            detailTitle = detail.detail?.title ?: viewModel.openingTitle,
            confirmed = detail.detail != null,
            history = recentViewingHistory,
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
                resumeEntry = false
                viewModel.openEpisode(it)
                page = DramaPage.Player
            },
            onEnqueueSelected = viewModel::enqueueSelectedEpisodes,
            submitting = submitting,
            isWatched = detail.detail?.title?.let { title -> watchlist.any { it.id == com.lovelyreader.video.videoWatchTitleKey(title) } } == true,
            onToggleWatch = viewModel::toggleWatchTitle,
            modifier = target
        )
        }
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
            modifier = target
        )
        DramaPage.Downloads -> DownloadQueueStyledScreen(
            tasks = downloads,
            message = queueMessage, submitting = submitting, retry = viewModel::retryDownload,
            onBack = { goUp(DramaPage.Home) },
            onRefresh = viewModel::refreshDownloads,
            modifier = target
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
            onBack = ::leavePlayer,
            modifier = target,
            onPlaybackPositionChanged = viewModel::recordPlaybackPosition,
            onPlaybackStarted = viewModel::confirmPlayback,
            recoveryOwner = viewModel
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

internal fun playerReturnPage(resumeEntry: Boolean, hasDetail: Boolean): DramaPage =
    if (resumeEntry && !hasDetail) DramaPage.Home else DramaPage.Detail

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
            if (search.isLoading && !LocalStill.current) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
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
    CampSheet("片源诊断",true,onDismiss) {
        Word(versionLabel,14,Gold,lines=3)
        Word("诊断含网络与 DNS 信息，已省略网址路径和参数。",14,Mist,lines=4)
        LazyColumn(Modifier.fillMaxWidth().weight(1f,fill=false),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            items(diagnostics) { event ->
                Word(event.displayText,14,Cloud,lines=Int.MAX_VALUE)
            }
            if (diagnostics.isEmpty()) item { Word("搜索或播放后，可在这里查看请求记录。",15,Cloud,lines=4) }
        }
        Capsule("复制诊断",Gold,Cinema,modifier=Modifier.fillMaxWidth()) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("片源调试", copiedText))
            onDismiss()
        }
    }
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
            if (isLoading && !LocalStill.current) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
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
    onPlaybackPositionChanged: (Int, Long) -> Unit = { _, _ -> },
    onPlaybackStarted: (Int) -> Unit = {},
    recoveryOwner: DramaViewModel? = null
) {
    val context = LocalContext.current
    val marks = remember(episodes) { episodeMarks(episodes) }
    val playingLabel = playback.episode?.let { marks[it.id]?.label ?: it.label }
    val playbackUrl = playback.media?.playbackUrl
    var castRetry by remember { mutableStateOf(0) }
    var discoveredMedia by remember(playback.episode?.id, playbackUrl, playbackToken) {
        mutableStateOf<com.lovelyreader.video.VideoMediaLink?>(null)
    }
    // A TV-only probe must not replace or restart the local web player.
    var discoveredCastMedia by remember(playback.episode?.id, playbackUrl, playbackToken) {
        mutableStateOf<com.lovelyreader.video.VideoMediaLink?>(null)
    }
    val effectiveMedia = playbackMedia(playback.media, discoveredMedia)
    val effectivePlaybackUrl = effectiveMedia?.playbackUrl
    val usesSitePlayer = effectiveMedia?.playbackMode == VideoPlaybackMode.SITE_PLAYER
    val castableMedia = castPlaybackMedia(effectiveMedia, discoveredCastMedia)
    val castTarget = remember(castableMedia) { castMediaTarget(castableMedia) }
    val playerLayout = com.lovelyreader.ui.highFidelityPlayerLayout()
    val isPosterPreview = previewPosterUrl != null
    val canPickCastDevice = !isPosterPreview && playback.episode != null &&
        !playback.isLoading && canSelectCastDevice(castableMedia)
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
    var castCandidatesAmbiguous by remember(playbackUrl, castRetry, playback.episode?.id) { mutableStateOf(false) }
    val tvPreferences = remember(context) { context.getSharedPreferences("drama_tv_playback", Context.MODE_PRIVATE) }
    var autoPlayOnTv by remember { mutableStateOf(tvPreferences.getBoolean("autoplay", false)) }
    val localPreferences = remember(context) { context.getSharedPreferences("drama_local_playback", Context.MODE_PRIVATE) }
    var autoRecover by remember { mutableStateOf(localPreferences.getBoolean("recover_at_position", true)) }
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
    var lookingForTv by remember(playbackUrl) { mutableStateOf(false) }
    var searchRound by remember(playbackUrl) { mutableStateOf(0) }
    DisposableEffect(showDlnaPicker,playbackUrl,searchRound) {
        val discovery = if (showDlnaPicker) {
            lookingForTv = true
            dlnaRenderers = emptyList()
            dlnaMessage = "正在搜索同一无线网络下支持投屏的电视…"
            dlnaController.discover { devices, message ->
                lookingForTv = false
                dlnaRenderers = devices
                dlnaMessage = message
            }
        } else null
        onDispose { discovery?.cancel() }
    }
    var lightsOut by remember { mutableStateOf(false) }
    val cinemaScroll = rememberScrollState()
    BackHandler(enabled=lightsOut) { lightsOut=false }
    LaunchedEffect(lightsOut) { if(lightsOut) cinemaScroll.scrollTo(0) }
    var showNativeFullscreen by remember(playback.sessionToken) { mutableStateOf(false) }
    var siteFrameVisible by remember(playbackToken, playbackUrl, castingToTv) { mutableStateOf(false) }
    val handoff = remember(playback.sessionToken) { StreamHandoff() }
    DisposableEffect(handoff) { onDispose { handoff.release() } }
    val nativeUrl = effectivePlaybackUrl?.takeUnless { usesSitePlayer }
    val slot = remember(handoff, nativeUrl, playback.episode?.id, playbackToken) {
        mutableStateOf(nativeUrl?.let { handoff.take(playbackToken) })
    }
    var initFailed by remember(slot) { mutableStateOf(false) }
    // Own the slot before launching the builder. A late result must be released even if
    // navigation happens before the next composition attaches the player's listeners.
    DisposableEffect(slot) { onDispose { slot.value?.release() } }
    LaunchedEffect(slot) {
        if (nativeUrl != null && slot.value == null) {
            try {
                slot.value = NativeStream.create(context, nativeUrl)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: RuntimeException) {
                initFailed = true
            }
        }
    }
    val stream = slot.value
    val player = stream?.player
    val preparedAtPosition = remember(player) { player?.playbackState == Player.STATE_READY }
    val allowRecovery = autoRecover && hasAlternativeSource && !isPosterPreview
    val monitor = rememberStreamMonitor(
        stream, playbackToken, handoff, effectivePlaybackUrl, recoveryOwner, castingToTv, allowRecovery, showPlaybackHelp
    )
    LaunchedEffect(preparedAtPosition, playbackToken) {
        if (preparedAtPosition) {
            localPlaybackMessage = "已换至 " + selectedSource?.label.orEmpty() + "，从 " + formatVideoTime(initialPositionMs) + " 继续"
            delay(3_000)
            localPlaybackMessage = ""
        }
    }
    // Keep the explicit speed for this screen, not a temporary long-press boost.
    var chosenSpeed by remember { mutableStateOf(player?.playbackParameters?.speed ?: 1f) }
    val latestPlayer by rememberUpdatedState(player)
    val latestInitialPositionMs by rememberUpdatedState(initialPositionMs)
    val latestCastingToTv by rememberUpdatedState(castingToTv)
    var resumeApplied by remember(player, playbackToken) { mutableStateOf(preparedAtPosition) }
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
    fun retireUnresponsivePlayer() {
        if (stream == null) return
        monitor.foreground(false)
        stream.player.pause()
        stream.release()
    }
    val closePlayer: () -> Unit = {
        savePlaybackCheckpoint(null)
        if (monitor.unresponsive) retireUnresponsivePlayer()
        onBack()
    }
    var nativePlaybackError by remember(player) { mutableStateOf(player?.playerError != null) }
    // A replacement that required a new surface is prepared, but the window is not.
    // Hold its exact seek position until Media3 confirms the first visible video frame.
    val freshFrame = remember(player, playbackToken) {
        if (preparedAtPosition && handoff.freshOutputToken == playbackToken) CompletableDeferred<Unit>() else null
    }
    // Snapshot the live point before the parent's navigation invalidates the playback token.
    BackHandler(enabled = !lightsOut && !showNativeFullscreen && !isPosterPreview) { closePlayer() }
    LaunchedEffect(player, castingToTv) {
        if (player != null && castingToTv) {
            player.pause()
        } else if (player != null) {
            if (player.playbackState == Player.STATE_IDLE && player.playerError == null) {
                // The ready listener applies the exact-episode checkpoint
                // before playWhenReady is enabled.
                player.playWhenReady = false
                player.setPlaybackSpeed(chosenSpeed)
                player.prepare()
            } else if (player.playbackState == Player.STATE_READY) {
                if (freshFrame != null && withTimeoutOrNull(2_000L) { freshFrame.await() } == null) {
                    nativePlaybackError = true
                    return@LaunchedEffect
                }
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

    var nativeBuffering by remember(player) { mutableStateOf(player?.playbackState == Player.STATE_BUFFERING) }
    var wantsPlayback by remember(player) { mutableStateOf(player?.playWhenReady == true) }
    var nativeBufferingTimedOut by remember(player) { mutableStateOf(false) }
    var nativeRetryKey by remember(player) { mutableStateOf(0) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { freshFrame?.complete(Unit) }
            override fun onPlayerError(error: PlaybackException) {
                if (resumeApplied && !latestCastingToTv && player != null && player.currentPosition > 0L) {
                    savePlaybackCheckpoint(player.currentPosition)
                }
                nativePlaybackError = true
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                wantsPlayback = playWhenReady
            }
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
                if (isPlaying && !latestCastingToTv) onPlaybackStarted(playbackToken)
                if (!isPlaying && !latestCastingToTv) savePlaybackCheckpoint(null)
            }
        }
        player?.addListener(listener)
        nativeBuffering = player?.playbackState == Player.STATE_BUFFERING
        if (player?.playerError != null) nativePlaybackError = true
        onDispose {
            if (!latestCastingToTv) savePlaybackCheckpoint(null)
            player?.removeListener(listener)
        }
    }
    // Preparation intentionally keeps playWhenReady false until the checkpoint is applied.
    val waitingForPlayback = (nativeBuffering || monitor.clockStalled) && !castingToTv &&
        (!resumeApplied || wantsPlayback)
    LaunchedEffect(player, waitingForPlayback, nativeRetryKey) {
        nativeBufferingTimedOut = false
        if (player != null && waitingForPlayback) {
            delay(if (monitor.clockStalled) 11_000L else 15_000L)
            if ((!resumeApplied || player.playWhenReady) &&
                (player.playbackState == Player.STATE_BUFFERING || monitor.clockStalled)
            ) nativeBufferingTimedOut = true
        }
    }

    val retryCurrentPlayback: () -> Unit = {
        savePlaybackCheckpoint(null)
        val rebuildPlayer = monitor.clockStalled || monitor.unresponsive
        if (monitor.unresponsive) retireUnresponsivePlayer()
        monitor.manualRetry()
        showPlaybackHelp = false
        if (!usesSitePlayer && !rebuildPlayer && player != null && (nativePlaybackError || nativeBufferingTimedOut)) {
            nativePlaybackError = false
            nativeRetryKey++
            // prepare() outside IDLE is a no-op. Stop loading but keep this timeline.
            if (player.playbackState != Player.STATE_IDLE) {
                val before = player.currentPosition
                val restore = resumeApplied && before > 0 && player.isCurrentMediaItemSeekable &&
                    !player.isCurrentMediaItemLive && !player.isCurrentMediaItemDynamic
                player.stop()
                if (restore && player.currentPosition != before) player.seekTo(before)
            }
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

    DisposableEffect(castableMedia, playback.episode?.id, castController, googleConnected,
        isPosterPreview, dlnaRenderer, castRetry, revision) {
        if (!isPosterPreview && dlnaRenderer == null && shouldConfigureCast(castableMedia, googleConnected)) {
            castFailed = false
            castController.setMedia(
                media = castableMedia,
                title = dramaPlayerHeaderLabel(playback.titleName, playingLabel),
                currentPositionMs = { latestPlayer?.currentPosition ?: 0L },
                onRemotePlaybackStarted = {
                    if (revision == selectionRevision) {
                        onPlaybackStarted(playbackToken)
                        latestPlayer?.pause()
                    }
                },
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
            if (revision == selectionRevision) {
                onPlaybackStarted(playbackToken)
                castMessage = "已投屏，正在电视上播放"
            }
        }
        if (revision != selectionRevision) return@LaunchedEffect
        if (finished) onTvFinished(revision)
        else {
            castFailed = !playingObserved
            castMessage = "未能确认电视播放状态，仍可手动换集。"
        }
    }

    val probingForTv = castingToTv && usesSitePlayer && castTarget == null &&
        !castProbingTimedOut && !castCandidatesAmbiguous
    LaunchedEffect(probingForTv, playbackUrl, castRetry) {
        if (probingForTv) {
            delay(15_000)
            castProbingTimedOut = true
        }
    }

    // Retain a single PlayerView, its decoder and its surface when changing modes.
    // A second window has its own insets and can steal the player from the inline view.
    val fullscreen = showNativeFullscreen && (player != null || (usesSitePlayer && siteFrameVisible)) &&
        !castingToTv && !isPosterPreview
    // WebView supplies its own playback controls. Keep our exit affordance
    // in sync with touch without taking the gesture away from the website.
    var siteExitVisible by remember(playback.sessionToken) { mutableStateOf(true) }
    var siteTouching by remember(playback.sessionToken) { mutableStateOf(false) }
    var siteInteraction by remember(playback.sessionToken) { mutableStateOf(0) }
    val siteAccessibility = androidx.compose.ui.platform.LocalAccessibilityManager.current
    LaunchedEffect(fullscreen, usesSitePlayer, playbackToken) {
        if (fullscreen && usesSitePlayer) {
            siteExitVisible = true
            siteTouching = false
        }
    }
    LaunchedEffect(fullscreen, usesSitePlayer, siteExitVisible, siteTouching, siteInteraction, siteAccessibility) {
        if (fullscreen && usesSitePlayer && siteExitVisible && !siteTouching) {
            val timeout = siteAccessibility?.calculateRecommendedTimeoutMillis(4_200L, true, true, true) ?: 4_200L
            delay(timeout)
            siteExitVisible = false
        }
    }
    // Give the surface its final size immediately. Build secondary controls on a
    // separate frame, only on entry and rotation, never during a rebuffer or swap.
    var toolsReady by remember(fullscreen) { mutableStateOf(isPosterPreview) }
    LaunchedEffect(fullscreen) {
        withFrameNanos { }
        toolsReady = true
    }
    val episodeScroll = rememberLazyListState()
    val sourceScroll = rememberLazyListState()
    LaunchedEffect(episodes, playback.episode?.id) {
        val current = episodes.indexOfFirst { it.id == playback.episode?.id }
        if (current >= 0) episodeScroll.scrollToItem((current - 2).coerceAtLeast(0))
    }
    val nativeOverlay = nativePlaybackOverlay(
        resumeApplied, waitingForPlayback, if (waitingForPlayback) player?.currentPosition ?: 0L else 0L, fullscreen
    )
    // Without a failed media request an unresponsive renderer is not permission
    // to probe another source. Offer a local restart while keeping fullscreen exit.
    val restartNeeded = monitor.unresponsive && !monitor.clockStalled
    val canControl = player != null && !restartNeeded && !nativePlaybackError && !nativeBufferingTimedOut &&
        nativeOverlay != NativePlaybackOverlay.Standby
    BackHandler(enabled = fullscreen) { showNativeFullscreen = false }
    if (fullscreen) {
        val activity = context.findMainActivity()
        DisposableEffect(activity) {
            activity?.enterVideoImmersive()
            onDispose { activity?.exitVideoImmersive() }
        }
    }
    LaunchedEffect(castingToTv) {
        if (castingToTv) {
            showNativeFullscreen = false
            castProbingTimedOut = false
            castCandidatesAmbiguous = false
        } else {
            // Stream URLs can expire between separate casting sessions.
            discoveredCastMedia = null
        }
    }

    Column(
        modifier = modifier.fillMaxSize()
            .then(if (fullscreen) Modifier else Modifier.safeDrawingPadding().verticalScroll(cinemaScroll))
            .background(if (lightsOut || fullscreen) Color.Black else Cinema),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        if (!fullscreen) Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min=56.dp)
                .background(if(lightsOut) Color.Black else Cinema)
                .padding(horizontal = 18.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Orb(Icons.AutoMirrored.Outlined.ArrowBack,"返回",Gold,closePlayer)
            Text(
                dramaPlayerHeaderLabel(playback.titleName, playingLabel ?: playback.restoringEpisode),
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                style = MaterialTheme.typography.titleMedium.copy(fontSize=15.sp,lineHeight=19.sp),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Orb(if(lightsOut) Icons.Outlined.LightMode else Icons.Outlined.Lightbulb,
                if(lightsOut) "开灯" else "熄灯", Gold) { lightsOut = !lightsOut }
        }
        Box(
            modifier = (if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
                .height(when {
                    lightsOut -> (LocalConfiguration.current.screenHeightDp - 66).coerceAtLeast(160).dp
                    isPosterPreview -> playerLayout.previewMediaHeightDp.dp
                    else -> (LocalConfiguration.current.screenWidthDp * 9 / 16).coerceIn(220, 380).dp
                }))
                .then(if (fullscreen && usesSitePlayer) Modifier.pointerInput(playbackToken) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        siteTouching = true
                        siteExitVisible = true
                        try {
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                            } while (event.changes.any { it.pressed })
                        } finally {
                            siteTouching = false
                            siteInteraction++
                        }
                    }
                } else Modifier)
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
                                onMediaDiscovered = { candidate -> discoveredCastMedia = candidate },
                                onAmbiguousMedia = { castCandidatesAmbiguous = true },
                                probeForTv = true,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    val unavailable = !playback.isLoading && castTarget == null && !probingForTv
                    if (castFailed || unavailable) {
                        PlayerProblemPanel(
                            title = "这集暂未投放到电视",
                            message = if (unavailable && castCandidatesAmbiguous) {
                                "找到多个视频地址，暂时无法确认正片，可重试或更换片源。"
                            } else if (unavailable) {
                                "未找到电视可播放的地址，可重试或更换片源。"
                            } else castMessage.ifBlank { "电视暂时无法播放这集，可重试或更换片源。" },
                            onRetry = if (playback.episode != null && !stoppingDlna) ({
                                dlnaStopFailed = false
                                castFailed = false
                                if (usesSitePlayer) discoveredCastMedia = null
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
                            Icon(Icons.Outlined.Cast, contentDescription = null, tint = Gold)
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
                playback.isLoading -> PlayerStandby(playback, playback.message)
                nativeUrl != null && player == null && !initFailed ->
                    PlayerStandby(playback, "正在准备视频…", lastWatchedMs = initialPositionMs)
                usesSitePlayer && playbackUrl != null -> SitePlayerWebView(
                    contextInfo = playback,
                    monitor = monitor,
                    allowAutoSwitch = autoRecover && initialPositionMs == 0L,
                    pauseRecovery = showPlaybackHelp || showDlnaPicker || isPosterPreview,
                    onPlaying = { onPlaybackStarted(playbackToken) },
                    onVisible = { siteFrameVisible = true },
                    episodeUrl = playbackUrl,
                    onMediaDiscovered = { candidate -> discoveredMedia = candidate },
                    hasAlternativeSource = hasAlternativeSource,
                    onSwitchSource = onSwitchSource,
                    modifier = Modifier.fillMaxSize()
                )
                player != null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    NativePlayerSurface(
                        player = player,
                        monitor = monitor,
                        onFullscreen = { showNativeFullscreen = !showNativeFullscreen },
                        onCheckpoint = { savePlaybackCheckpoint(null) },
                        immersive = fullscreen || lightsOut,
                        fullscreen = fullscreen,
                        showActions = toolsReady,
                        surfaceGeneration = handoff.surfaceGeneration,
                        interactive = canControl,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (nativePlaybackError && allowRecovery && !showPlaybackHelp && monitor.networkStopped) {
                        Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                            PlayerLoadingIndicator("正在从当前位置恢复…")
                            androidx.compose.material3.TextButton(onClick = monitor::finishFailureCheck) {
                                Text("取消换源", color = Color.White)
                            }
                        }
                    } else if (restartNeeded) {
                        PlayerProblemPanel(
                            title = "播放器没有响应",
                            message = "可以从当前位置重新播放。",
                            onRetry = retryCurrentPlayback,
                            onSwitchSource = null,
                            retryLabel = "重启播放器"
                        )
                    } else if (nativePlaybackError || nativeBufferingTimedOut) {
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .82f)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                            PlayerProblemPanel(
                                title = if (nativePlaybackError) "播放遇到问题" else "播放器加载较慢",
                                message = if (nativePlaybackError) "当前片源暂时无法播放，请重试或选择其他片源。" else "等待超过 15 秒，可以重试或选择其他片源。",
                                onRetry = retryCurrentPlayback,
                                onSwitchSource = if (hasAlternativeSource) switchPlaybackSource else null
                            )
                        }
                    } else when (nativeOverlay) {
                        NativePlaybackOverlay.Standby -> PlayerStandby(
                            playback, "正在缓冲视频…", lastWatchedMs = if (resumeApplied) 0L else initialPositionMs
                        )
                        NativePlaybackOverlay.Buffering -> Box(
                            Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)),
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            PlayerLoadingIndicator("正在缓冲…")
                        }
                        NativePlaybackOverlay.None -> Unit
                    }
                }
                else -> PlayerProblemPanel(
                    title = "本集暂时无法播放",
                    message = if (initFailed) "播放器未能启动，请重试。" else
                        playback.message.ifBlank { "当前片源暂时不可用，请选择其他片源。" },
                    onRetry = if (playback.episode != null &&
                        (playback.episode.sourceId == selectedSource?.id || episodes.isEmpty())) retryCurrentPlayback else null,
                    onSwitchSource = if (hasAlternativeSource) switchPlaybackSource else null
                )
            }
            if (fullscreen && (!canControl || playback.isLoading) && (!usesSitePlayer || siteExitVisible)) {
                Box(Modifier.align(androidx.compose.ui.Alignment.TopCenter)) {
                    FullscreenActions(exit = { showNativeFullscreen = false })
                }
            }
        }
        if (toolsReady && !lightsOut && !fullscreen) {
        if (!isPosterPreview && playback.episode != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp),
                verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                // Keep the right-hand cluster fixed as playback resolves and when speed changes.
                val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                val width = LocalConfiguration.current.screenWidthDp
                val headingSize = playerHeadingSize(width, scale)
                if (headingSize >= 14) Word("放映厅",headingSize,Gold,Modifier.weight(1f),brush=true)
                else Spacer(Modifier.weight(1f))
                if (usesSitePlayer && siteFrameVisible && !castingToTv) {
                    androidx.compose.material3.IconButton(onClick = { showNativeFullscreen = true }) {
                        Icon(Icons.Outlined.Fullscreen, "全屏", tint = Gold)
                    }
                }
                if (player != null && !castingToTv) {
                    val label = chosenSpeed.toString().removeSuffix(".0")
                    TextButton(
                        onClick = {
                            chosenSpeed = nextPlaybackSpeed(chosenSpeed)
                            player.setPlaybackSpeed(chosenSpeed)
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
                        modifier = Modifier.semantics { contentDescription = "切换倍速，当前 $label 倍" }
                    ) {
                        Word("$label×",15,Gold,Modifier.campScene(chosenSpeed, animateInitial=false),bold=true)
                    }
                }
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
                LazyRow(state=episodeScroll,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    items(episodes,key={it.id}){episode->
                        val active=episode.id==playback.episode?.id
                        val mark = marks[episode.id]
                        Box(Modifier.widthIn(min=54.dp).height(49.dp).clip(RoundedCornerShape(13.dp))
                            .background(if(active)Gold else Color.White.copy(.09f))
                            .semantics {contentDescription=(if(active) "当前选择 " else "播放 ")+(mark?.label ?: episode.label)}
                            .campClick(enabled=!stoppingDlna) { if(!active) selectEpisode(episode) }.padding(horizontal=9.dp),
                            contentAlignment=androidx.compose.ui.Alignment.Center){
                            Word(mark?.chip ?: dramaEpisodeDisplayLabel(episode.label),15,if(active)Cinema else Color.White,bold=active)
                        }
                    }
                }
            }
            if(sources.isNotEmpty()) {
                LazyRow(state=sourceScroll, horizontalArrangement=Arrangement.spacedBy(8.dp),
                    verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    item { Word("片源",14,Color.LightGray) }
                    items(sources,key={it.id}) { item ->
                        val chosen=item.id==selectedSource?.id
                        Choice(item.label,chosen,Modifier.widthIn(max=180.dp)) {
                            if(!chosen && playback.episode!=null && !stoppingDlna) selectSource(item)
                        }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                if (canPickCastDevice && !castingToTv) {
                    Button(onClick = {
                        showDlnaPicker = true
                    }, colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color.White), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 4.dp)) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Cast, contentDescription = "投屏到电视", tint = Color.White, modifier = Modifier.size(22.dp))
                            Word("投屏到电视",15,Gold)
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
                if (dlnaRenderer == null && (canPickCastDevice || googleConnected) && castController.isAvailable) {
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
                if (!castingToTv && !isPosterPreview && !playback.isLoading && playback.media != null && !canPickCastDevice) {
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
                    ) { Text("结束投屏", color = Gold) }
                }
                if (dlnaStopFailed) {
                    TextButton(onClick = {
                        dlnaRenderer = null
                        dlnaStopFailed = false
                        castMessage = "已切回手机；电视未确认停止。"
                    }) { Text("切回手机", color = Gold) }
                } else if (dlnaRenderer == null && googleConnected) {
                    TextButton(onClick = castController::endSession) { Text("结束投屏", color = Gold) }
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
                            "这集播完后，自动播放下一集",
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
        CampSheet("选择电视",true,{showDlnaPicker=false}) {
            Word(dlnaMessage,15,Mist,lines=6)
            if(lookingForTv && !LocalStill.current) androidx.compose.material3.LinearProgressIndicator(modifier=Modifier.fillMaxWidth(),color=Gold)
            else if (!lookingForTv && dlnaRenderers.isEmpty()) Capsule("重新搜索",Gold,Cinema,Icons.Outlined.Cast,Modifier.fillMaxWidth()) {
                searchRound++
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f,fill=false),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                items(dlnaRenderers) { renderer ->
                    Row(Modifier.fillMaxWidth().background(Cloud.copy(.07f),RoundedCornerShape(18.dp)).clickable {
                        showDlnaPicker=false
                        if (canPickCastDevice && !castController.isConnected) {
                            dlnaStopFailed=false
                            dlnaRenderer=renderer
                        }
                    }.padding(16.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Cast,null,tint=Gold)
                        Word(renderer.friendlyName,16,Cloud,Modifier.padding(start=12.dp),lines=3)
                    }
                }
            }
        }
    }
    if (showPlaybackHelp) {
        PlaybackHelpDialog(
            monitor = monitor,
            autoRecover = autoRecover,
            onToggleRecovery = {
                autoRecover = !autoRecover
                localPreferences.edit().putBoolean("recover_at_position", autoRecover).apply()
            },
            usesSitePlayer = usesSitePlayer,
            canSwitchSource = hasAlternativeSource,
            onRetry = retryCurrentPlayback,
            onSwitchSource = switchPlaybackSource,
            onDismiss = { showPlaybackHelp = false }
        )
    }
}

@Composable
private fun PlayerLoadingIndicator(message: String) {
    Column(
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(20.dp)
    ) {
        if (!LocalStill.current) CircularProgressIndicator(color = Gold, modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
        Text(message.ifBlank { "正在加载播放器…" }, color = Color.White, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun PlaybackHelpDialog(
    monitor: StreamMonitor,
    autoRecover: Boolean,
    onToggleRecovery: () -> Unit,
    usesSitePlayer: Boolean,
    canSwitchSource: Boolean,
    onRetry: () -> Unit,
    onSwitchSource: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val incidents by SitePlaybackIncidents.recent.collectAsState()
    LaunchedEffect(context) { SitePlaybackIncidents.load(context) }
    CampSheet("播放帮助",true,onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f,fill=false),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item {
                var lines by remember(monitor) { mutableStateOf(monitor.summary()) }
                LaunchedEffect(monitor) {
                    while (true) {
                        delay(1_000)
                        lines = monitor.summary()
                    }
                }
                Word("播放诊断",17,Gold,bold=true)
                for (line in lines) Word(line,14,Cloud,lines=3)
                TextButton(onClick = {
                    val version = runCatching {
                        val info = context.packageManager.getPackageInfo(context.packageName, 0)
                        "${info.versionName} (${androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info)})"
                    }.getOrDefault("未知")
                    val webVersion = runCatching { WebView.getCurrentWebViewPackage()?.versionName }.getOrNull()
                        ?.takeIf { it.matches(Regex("[0-9.]{1,40}")) } ?: "未知"
                    val report = buildString {
                        appendLine("版本 $version · Android API ${android.os.Build.VERSION.SDK_INT} · WebView $webVersion")
                        append(monitor.summary().joinToString("\n"))
                        if (incidents.isNotEmpty()) {
                            append("\n近期网页播放故障（本机）")
                            incidents.asReversed().forEach { append("\n${it.summary()}") }
                        }
                    }
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.setPrimaryClip(ClipData.newPlainText("播放诊断", report))
                    android.widget.Toast.makeText(context, "播放诊断已复制", android.widget.Toast.LENGTH_SHORT).show()
                }) { Text("复制播放诊断", color = Gold) }
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Word("卡顿时自动换源",16,Cloud,Modifier.weight(1f),bold=true)
                    androidx.compose.material3.Switch(
                        checked = autoRecover, onCheckedChange = { onToggleRecovery() },
                        modifier = Modifier.semantics { contentDescription = "卡顿时自动换源" },
                        colors = androidx.compose.material3.SwitchDefaults.colors(
                            checkedThumbColor = Cinema, checkedTrackColor = Gold
                        )
                    )
                }
                Word(if (usesSitePlayer && !autoRecover) "已关闭自动恢复。连接失败时，可点“重新播放”刷新当前片源。"
                    else if (usesSitePlayer) "起播遇到临时连接错误时，会先刷新一次原片源。开始播放后，无法核对进度就保留当前线路。"
                    else "播放中只在同一集能从当前时间续播时切换。找不到合适的线路就留在原片源。",14,Mist,lines=5)
            }
            if (!usesSitePlayer) item {
                Word("横拖画面预览时间，松手跳转。双击左右两侧快退或快进 10 秒，双击中间暂停或播放。按住画面临时加速到 2 倍，松手恢复。",15,Mist,lines=8)
            }
            item {
                Word("没有画面？",17,Gold,bold=true)
                Word(if (usesSitePlayer) "站内播放器可能没有返回画面。先重新加载，仍然黑屏时再换片源。"
                    else "先重连当前片源。若仍卡在加载中，可切换到同一集的其他片源。",16,Cloud,lines=8)
            }
            item { Capsule("重试当前片源",Gold,Cinema,Icons.Outlined.Refresh,Modifier.fillMaxWidth(),onRetry) }
            if (canSwitchSource) item {
                Capsule("换个片源",Cloud.copy(.1f),Gold,modifier=Modifier.fillMaxWidth(),action=onSwitchSource)
            }
            if (incidents.isNotEmpty()) item {
                Word("近期网页播放故障", 16, Gold, bold = true)
                Word("仅在本机记录最近 48 小时内的 4 次故障，复制诊断时会一并包含。", 14, Mist, lines = 3)
                incidents.asReversed().forEach { Word(it.summary(), 14, Cloud, lines = 4) }
                TextButton(onClick = { SitePlaybackIncidents.clear(context) }) {
                    Text("清除故障记录", color = Gold)
                }
            }
        }
    }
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
        colors = CardDefaults.cardColors(containerColor = Color(0xFF142436)),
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

private fun Player.transport() = nativeTransport(playWhenReady, playbackState)

@Composable
private fun FullscreenBufferingHint(modifier: Modifier) {
    var visible by remember { mutableStateOf(false) }
    // Brief stalls should not disturb the last picture. Leaving Waiting cancels this job.
    LaunchedEffect(Unit) {
        delay(400)
        visible = true
    }
    if (visible) Row(
        modifier.background(Color.Black.copy(alpha = .62f), RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        if (!LocalStill.current) CircularProgressIndicator(
            modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Gold
        )
        Text("正在缓冲…", color = Color.White, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun NativePlayerSurface(
    player: ExoPlayer,
    onFullscreen: () -> Unit,
    onCheckpoint: () -> Unit = {},
    modifier: Modifier = Modifier,
    immersive: Boolean = false,
    fullscreen: Boolean = false,
    interactive: Boolean,
    showActions: Boolean = true,
    surfaceGeneration: Int = 0,
    monitor: StreamMonitor? = null
) {
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var video by remember(player) { mutableStateOf(player.videoSize) }
    var manualScale by remember { mutableStateOf<Float?>(null) }
    val fill = screenFillScale(video.width, video.height, video.pixelWidthHeightRatio, viewport.width, viewport.height)
    val automatic = fullscreen && fillByDefault(
        video.width, video.height, video.pixelWidthHeightRatio, viewport.width, viewport.height
    )
    val scale = if (!fullscreen) 1f else manualScale ?: if (automatic) fill ?: 1f else 1f
    val filled = scale > 1f && scale == fill
    val magnification = if (filled) 1f else scale.coerceIn(1f, MAX_MANUAL_ZOOM)
    var positionMs by remember(player) { mutableStateOf(player.currentPosition.coerceAtLeast(0L)) }
    var durationMs by remember(player) { mutableStateOf(player.duration.coerceAtLeast(0L)) }
    var seekable by remember(player) { mutableStateOf(player.isCurrentMediaItemSeekable) }
    var isPlaying by remember(player) { mutableStateOf(player.isPlaying) }
    var transport by remember(player) { mutableStateOf(player.transport()) }
    val wantsPlayback = transport.wantsPlayback
    var draggedProgress by remember(player, immersive, interactive) { mutableStateOf<Float?>(null) }
    var dragOrigin by remember(player, immersive, interactive) { mutableStateOf<Long?>(null) }
    var controls by remember(immersive, fullscreen) { mutableStateOf(true) }
    val checkpoint by rememberUpdatedState(onCheckpoint)
    fun togglePlayback(): String {
        return if (player.transport().wantsPlayback) {
            player.pause()
            checkpoint()
            "已暂停"
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
            "继续播放"
        }
    }
    fun seekTo(target: Long) {
        val duration = player.duration
        if (player.isCurrentMediaItemSeekable && duration > 0L) {
            positionMs = target.coerceIn(0L, duration)
            player.seekTo(positionMs)
            checkpoint()
        }
    }
    DisposableEffect(player, immersive, monitor) {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && monitor?.handingOff != true) controls = true
            }
            override fun onEvents(player: Player, events: Player.Events) {
                video = player.videoSize
                isPlaying = player.isPlaying
                transport = player.transport()
                durationMs = player.duration.coerceAtLeast(0L)
                seekable = player.isCurrentMediaItemSeekable
                positionMs = player.currentPosition.coerceAtLeast(0L)
                if (!seekable || events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                    draggedProgress = null
                    dragOrigin = null
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    // Do not invalidate the entire native video surface when controls are hidden.
    LaunchedEffect(player, isPlaying, controls, interactive) {
        if (interactive && controls) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            while (isPlaying) {
                delay(500)
                positionMs = player.currentPosition.coerceAtLeast(0L)
            }
        }
    }

    var quick by remember(player) { mutableStateOf(false) }
    val manipulating = dragOrigin != null || draggedProgress != null || quick
    DisposableEffect(monitor, manipulating) {
        monitor?.manipulating = manipulating
        onDispose { monitor?.manipulating = false }
    }
    var hint by remember(player) { mutableStateOf<Pair<Long,String>?>(null) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(hint) { if (hint!=null) { delay(870); hint=null } }
    // A rebuffer must neither reveal hidden controls nor restart the hide timer.
    val accessibility = androidx.compose.ui.platform.LocalAccessibilityManager.current
    LaunchedEffect(immersive, fullscreen, controls, wantsPlayback, draggedProgress != null, quick, manualScale, interactive, accessibility) {
        if (immersive && interactive && wantsPlayback && controls && draggedProgress == null && !quick) {
            val timeout = if (fullscreen) 4200L else 3500L
            delay(accessibility?.calculateRecommendedTimeoutMillis(timeout, true, true, true) ?: timeout)
            controls = false
        }
    }
    Box(modifier = modifier.background(Color.Black).clipToBounds().onSizeChanged { viewport = it }) {
        NativeVideoPicture(player, filled, magnification, surfaceGeneration)
        // Keep the surface attached for Media3 preparation. Do not expose a
        // hidden seek bar, a false zero duration or gesture targets under the cover.
        if (!interactive) return@Box
        Box(Modifier.fillMaxSize().pointerInput(player, immersive) {
            var distance = 0f
            detectHorizontalDragGestures(
                onDragStart = {
                    if (player.isCurrentMediaItemSeekable && player.duration > 0L && !quick) {
                        distance = 0f
                        dragOrigin = player.currentPosition.coerceAtLeast(0L)
                    }
                },
                onDragCancel = {
                    dragOrigin = null
                    draggedProgress = null
                },
                onDragEnd = {
                    if (dragOrigin != null) draggedProgress?.let { seekTo((it.toDouble() * durationMs).roundToLong()) }
                    dragOrigin = null
                    draggedProgress = null
                },
                onHorizontalDrag = { change, delta ->
                    val origin = dragOrigin
                    if (origin != null && size.width > 0 && durationMs > 0L) {
                        change.consume()
                        distance += delta
                        val target = scrubPosition(origin, durationMs, distance / size.width)
                        draggedProgress = target.toFloat() / durationMs
                    }
                }
            )
        }.pointerInput(player, immersive) {
            detectTapGestures(
                onPress = {
                    val speed = player.playbackParameters
                    try { tryAwaitRelease() }
                    finally {
                        if (quick) {
                            player.playbackParameters = speed
                            quick = false
                        }
                    }
                },
                onLongPress = {
                    if(player.isPlaying) {
                        player.setPlaybackSpeed(2f)
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        quick=true
                    }
                },
                onDoubleTap = { at ->
                    val jump = playerJump(at.x/size.width)
                    val caption = when {
                        jump==0L -> togglePlayback()
                        player.isCurrentMediaItemSeekable && player.duration>0L -> {
                            val next = (player.currentPosition+jump).coerceIn(0,player.duration)
                            seekTo(next)
                            (if(jump>0) "快进" else "快退") + "  ·  " + formatVideoTime(next)
                        }
                        else -> "暂时无法跳转"
                    }
                    hint = System.nanoTime() to caption
                },
                onTap = { if (immersive) controls = !controls }
            )
        })
        val badge = when {
            quick -> "2×  快进中"
            draggedProgress != null -> {
                val target = ((draggedProgress ?: 0f).toDouble() * durationMs).roundToLong()
                val from = dragOrigin ?: positionMs
                val diff = (target - from) / 1000
                formatVideoTime(target) + if (diff == 0L) "" else "    " + (if (diff > 0) "+" else "") + "$diff 秒"
            }
            else -> hint?.second
        }
        if (fullscreen && transport == NativeTransport.Waiting && badge == null) {
            FullscreenBufferingHint(Modifier.align(androidx.compose.ui.Alignment.Center))
        }
        if(badge!=null) Word(badge,14,Gold,Modifier.align(androidx.compose.ui.Alignment.TopCenter)
            .padding(top=if (fullscreen) 66.dp else 12.dp).campScene(when { quick->"quick"; draggedProgress!=null->"scrub"; else->hint?.first ?: 0L })
            .background(com.lovelyreader.ui.NightSky.copy(.88f),RoundedCornerShape(20.dp)).padding(horizontal=16.dp,vertical=7.dp)
            .semantics { if (draggedProgress == null) liveRegion = LiveRegionMode.Polite })
        if (controls) PlaybackTimeline(
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.BottomCenter)
                .fillMaxWidth().campScene(controls,enabled=immersive)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF006101E))))
                .then(if (fullscreen) Modifier.safeDrawingPadding() else Modifier)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            val progress = draggedProgress ?: if (durationMs > 0L) {
                (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
            } else 0f
            val elapsed=formatVideoTime(if(draggedProgress!=null) (progress*durationMs).toLong() else positionMs)
            val total=if (durationMs > 0) formatVideoTime(durationMs) else "--:--"
            val splitClock = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.10f ||
                LocalConfiguration.current.screenWidthDp < 350 || (elapsed.length + total.length > 12 && !immersive)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (splitClock) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Text(elapsed,color=Color.White,style=MaterialTheme.typography.labelLarge,maxLines=1)
                    Text(total,color=Color.White,style=MaterialTheme.typography.labelLarge,maxLines=1)
                }
                Slider(
                    value = progress,
                    modifier = Modifier.fillMaxWidth().height(32.dp).semantics {
                        contentDescription = "播放进度"
                        stateDescription = "$elapsed / $total"
                    },
                    onValueChange = { draggedProgress = it },
                    onValueChangeFinished = {
                        draggedProgress?.let { seekTo((it.toDouble() * durationMs).roundToLong()) }
                        draggedProgress = null
                    },
                    enabled = seekable && durationMs > 0L,
                    colors = SliderDefaults.colors(
                        thumbColor = Gold,
                        activeTrackColor = Gold,
                        inactiveTrackColor = Color.White.copy(alpha = .42f),
                        disabledThumbColor = Color.White.copy(alpha = .5f),
                        disabledActiveTrackColor = Color.White.copy(alpha = .32f),
                        disabledInactiveTrackColor = Color.White.copy(alpha = .18f)
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = if (splitClock) Arrangement.SpaceBetween else Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(enabled = seekable && durationMs > 0, onClick = { seekTo(player.currentPosition - 5_000L) }) {
                        Icon(Icons.Outlined.Replay5, contentDescription = "后退 5 秒", tint = Color.White)
                    }
                    IconButton(onClick = { togglePlayback() }) {
                        Icon(
                            if (wantsPlayback) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = if (wantsPlayback) "暂停" else "播放",
                            tint = com.lovelyreader.ui.NightSky,
                            modifier = Modifier.size(38.dp).background(Gold,androidx.compose.foundation.shape.CircleShape)
                                .padding(6.dp).campScene(wantsPlayback, animateInitial=false)
                        )
                    }
                    IconButton(enabled = seekable && durationMs > 0, onClick = { seekTo(player.currentPosition + 5_000L) }) {
                        Icon(Icons.Outlined.Forward5, contentDescription = "前进 5 秒", tint = Color.White)
                    }
                    if (!splitClock) Text(
                        "$elapsed / $total",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f)
                    )
                    if (!fullscreen) IconButton(onClick = onFullscreen) {
                        Icon(Icons.Outlined.Fullscreen, contentDescription = "全屏", tint = Color.White)
                    }
                }
            }
        }
        if (fullscreen && controls && showActions) {
            Box(Modifier.align(androidx.compose.ui.Alignment.TopCenter).campScene(controls)) {
                FullscreenActions(onFullscreen, scale, fill) { next ->
                    manualScale = next
                    hint = System.nanoTime() to when {
                        next == 1f -> "已显示完整画面"
                        next == fill -> "已居中铺满 · 边缘有裁切"
                        scale == 1f -> "居中放大 · 字幕可能被裁切"
                        else -> "画面  ${(next * 100).roundToInt()}%"
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun NativeVideoPicture(player: ExoPlayer, filled: Boolean, magnification: Float, generation: Int) {
    AndroidView(
        factory = { VideoPictureHost(it) },
        update = { it.bind(player, filled, generation) },
        onRelease = { it.disconnect() },
        // Enlarge only the centred picture. Its controls, insets and gesture
        // coordinates stay in window space, including for hard-coded bars.
        modifier = Modifier.fillMaxSize().layout { measurable, bounds ->
            val width = bounds.maxWidth
            val height = bounds.maxHeight
            val picture = measurable.measure(Constraints.fixed(
                (width * magnification).roundToInt(), (height * magnification).roundToInt()
            ))
            layout(width, height) {
                picture.place((width - picture.width) / 2, (height - picture.height) / 2)
            }
        }
    )
}

// Keep the same measured AndroidView host. On an unresponsive decoder only, dispose
// its entire window surface before inserting the fresh, match-parent PlayerView.
@OptIn(UnstableApi::class)
private class VideoPictureHost(context: Context) : android.widget.FrameLayout(context) {
    private var picture: PlayerView? = null
    private var generation = -1

    fun bind(player: ExoPlayer, filled: Boolean, nextGeneration: Int) {
        if (generation != nextGeneration) {
            disconnect()
            generation = nextGeneration
        }
        val surface = picture ?: newPicture().also {
            picture = it
            addView(it)
            // A new SurfaceView waits for a window pre-draw. A static, fullscreen
            // Compose tree can already be measured and have no other draw pending.
            if (nextGeneration > 0) it.post {
                if (it === picture && isAttachedToWindow) {
                    rootView.requestLayout()
                    rootView.postInvalidateOnAnimation()
                }
            }
        }
        if (surface.player !== player) surface.player = player
        val mode = if (filled) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        if (surface.resizeMode != mode) surface.resizeMode = mode
    }

    private fun newPicture(): PlayerView {
        // Compose owns the controls. Keep the Media3 shutter, subtitles and SurfaceView.
        return LayoutInflater.from(context).inflate(
            com.lovelyreader.R.layout.camp_video_player, this, false
        ) as PlayerView
    }

    fun disconnect() {
        val previous = picture ?: return
        previous.player = null
        removeView(previous)
        picture = null
    }
}

// This must stay non-inline. Only the timeline observes the half-second playback ticks.
@Composable
private fun PlaybackTimeline(modifier: Modifier, content: @Composable () -> Unit) {
    Box(modifier) { content() }
}

// A full-width drag covers at most two minutes. Short clips allow fine control.
internal fun scrubPosition(origin: Long, duration: Long, distance: Float): Long {
    if (duration <= 0L) return 0L
    val start = origin.coerceIn(0L, duration)
    if (!distance.isFinite()) return start
    val span = (duration / 3L).coerceIn(15_000L, 120_000L).coerceAtMost(duration)
    val change = (distance.coerceIn(-1f, 1f).toDouble() * span).roundToLong()
    return start + change.coerceIn(-start, duration - start)
}

internal fun nextPlaybackSpeed(current: Float): Float = when (current) {
    1f -> 1.25f
    1.25f -> 1.5f
    1.5f -> 2f
    2f -> .75f
    else -> 1f
}

// Reserve the widest speed and three 48dp actions even before the player exists.
internal fun playerHeadingSize(widthDp: Int, fontScale: Float): Int {
    val speedWidth = maxOf(64f, 52f * fontScale + 8f)
    return ((widthDp - 32 - 3 * 48 - speedWidth) / (3.2f * fontScale)).toInt().coerceAtMost(22)
}

internal fun playerJump(fraction: Float): Long = when {
    fraction < .33f -> -10_000L
    fraction > .67f -> 10_000L
    else -> 0L
}

internal fun standbyEpisodeLabel(episode: String?, lastWatchedMs: Long): String? {
    val label = episode?.takeIf { it.isNotBlank() }
    if (lastWatchedMs <= 1_500L) return label
    val stamp = "上次看到 " + formatVideoTime(lastWatchedMs)
    return if (label == null) stamp else "$label  ·  $stamp"
}

internal fun formatVideoTime(milliseconds: Long): String {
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
    onAmbiguousMedia: () -> Unit = {},
    hasAlternativeSource: Boolean = false,
    onSwitchSource: () -> Boolean = { false },
    probeForTv: Boolean = false,
    monitor: StreamMonitor? = null,
    allowAutoSwitch: Boolean = false,
    pauseRecovery: Boolean = false,
    contextInfo: DramaPlaybackUiState? = null,
    onPlaying: () -> Unit = {},
    onVisible: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val token = contextInfo?.playbackToken
    var retryKey by remember(episodeUrl, token) { mutableStateOf(0) }
    var requestMode by remember(episodeUrl, token) {
        mutableStateOf(if (contextInfo?.refreshWebPage == true) SiteRequest.Manual else SiteRequest.Initial)
    }
    // A fresh request must not discard a known script decoding fix for this page.
    var retryHost by remember(episodeUrl, token) { mutableStateOf<String?>(null) }
    var recoveryTarget by remember(episodeUrl, token) { mutableStateOf<String?>(null) }
    var lastIncident by remember(episodeUrl, token) { mutableStateOf<SiteIncident?>(null) }
    val currentMedia by rememberUpdatedState(onMediaDiscovered)
    val currentAmbiguous by rememberUpdatedState(onAmbiguousMedia)
    val currentSwitch by rememberUpdatedState(onSwitchSource)
    val currentPlaying by rememberUpdatedState(onPlaying)
    val currentVisible by rememberUpdatedState(onVisible)
    key(episodeUrl, token, retryKey, retryHost) {
        val scripts = remember { retryHost?.let { PlayerScriptRecovery(it) } }
        var playerReady by remember { mutableStateOf(false) }
        var entryPageFinished by remember { mutableStateOf(false) }
        var mainFrameFailed by remember { mutableStateOf(false) }
        var providerFailed by remember { mutableStateOf(false) }
        var siteFailure by remember { mutableStateOf<SitePlayerFailure?>(null) }
        var connection by remember { mutableStateOf<EntryConnection?>(null) }
        var failedEntry by remember { mutableStateOf<String?>(null) }
        var blocked by remember { mutableStateOf(false) }
        var failedHost by remember { mutableStateOf<String?>(null) }
        var loadTimedOut by remember { mutableStateOf(false) }
        var stopped by remember { mutableStateOf(false) }
        fun refresh(mode: SiteRequest) {
            recoveryTarget = if (probeForTv || blocked || playerReady || monitor?.started == true) null
                else siteFailure?.nextEntryTarget(mode, failedEntry, recoveryTarget, connection)
            requestMode = mode
            retryKey++
        }
        fun recordFailure(failure: SitePlayerFailure) {
            if (siteFailure?.kind == SitePlayerFailure.Kind.Certificate || siteFailure == failure) return
            if (siteFailure?.canRefresh() == false && failure.canRefresh()) return
            siteFailure = failure
            monitor?.webFailure(failure)
            if (!probeForTv) {
                val incident = SiteIncident(System.currentTimeMillis(), requestMode, failure, connection = connection)
                lastIncident = incident
                SitePlaybackIncidents.record(context, incident)
            }
        }
        fun frameReady() {
            playerReady = true
            mainFrameFailed = false
            providerFailed = false
            blocked = false
            siteFailure = null
            if (!probeForTv) {
                monitor?.webFrameReady()
                currentVisible()
            }
            lastIncident?.let { SitePlaybackIncidents.frame(context, it, requestMode, connection) }
            lastIncident = null
        }
        val failed = mainFrameFailed || providerFailed || blocked
        val visibility = sitePlayerContentVisibility(entryPageFinished, playerReady, mainFrameFailed, providerFailed || blocked)
        // The Chrome client lives for the entire WebView, across loading and retries.
        val interactive by rememberUpdatedState(sitePlayerInteractive(visibility, playerReady, probeForTv))
        LaunchedEffect(episodeUrl, retryKey, retryHost, monitor) {
            if (!probeForTv) monitor?.clearWebFailure()
        }
        LaunchedEffect(playerReady, failed) {
            if (!playerReady && !failed) {
                delay(15_000)
                loadTimedOut = true
            }
        }
        LaunchedEffect(failedHost, playerReady, failed) {
            val host = failedHost ?: return@LaunchedEffect
            if (scripts != null || playerReady || failed) return@LaunchedEffect
            // Do not restart a working player over a broken secondary asset.
            delay(650)
            if (!playerReady && !failed) retryHost = host
        }
        val active = !pauseRecovery && lifecycleState == Lifecycle.State.RESUMED
        val refreshing = active && !stopped && canRefreshSiteStart(
            siteFailure, requestMode, allowAutoSwitch, playerReady, monitor?.started == true,
            blocked, probeForTv, contextInfo?.initialPositionMs ?: 0L
        )
        LaunchedEffect(refreshing, siteFailure) {
            if (!refreshing) return@LaunchedEffect
            // A late video signal wins over an error callback. Never reload playing web media.
            delay(1_200)
            if (!stopped && !playerReady && !blocked && monitor?.started != true &&
                lifecycle.currentState == Lifecycle.State.RESUMED && siteFailure?.canRefresh() == true
            ) refresh(SiteRequest.Automatic)
        }
        val switching = active && !probeForTv && allowAutoSwitch && monitor?.started != true &&
            blocked && !playerReady && hasAlternativeSource && !stopped
        LaunchedEffect(switching) {
            if (switching) {
                delay(1200)
                if (!stopped && blocked && !playerReady && monitor?.started != true &&
                    lifecycle.currentState == Lifecycle.State.RESUMED && !currentSwitch()) stopped = true
            }
        }
        // A newly attached WebView may clear the whole drawing canvas before
        // the first page paint. Contain it even while the loading cover is up.
        Box(modifier = modifier.clipToBounds()) {
            AndroidView(
                factory = { viewContext ->
                    WebView(viewContext).apply {
                        layoutParams = android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = browserCompatibleSitePlayerUserAgent(settings.userAgentString)
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        // A new WebView can reuse scripts from the previous renderer even with
                        // LOAD_NO_CACHE. Release only the app's in-memory web resources on retry.
                        if (requestMode != SiteRequest.Initial) clearCache(false)
                        settings.cacheMode = if (requestMode == SiteRequest.Initial) WebSettings.LOAD_DEFAULT
                            else WebSettings.LOAD_NO_CACHE
                        settings.mediaPlaybackRequiresUserGesture = probeForTv
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        setBackgroundColor(android.graphics.Color.BLACK)
                        overScrollMode = WebView.OVER_SCROLL_NEVER
                        val client = SitePlayerWebViewClient(
                            episodeUrl = episodeUrl,
                            scripts = scripts,
                            recoveryTarget = recoveryTarget.takeUnless { probeForTv },
                            onFailedEntry = { failedEntry = it },
                            onConnection = { route ->
                                connection = route
                                lastIncident = lastIncident?.let { SitePlaybackIncidents.connected(context, it, route) }
                            },
                            onPlayerReady = ::frameReady,
                            onEntryPageFinished = { entryPageFinished = true },
                            onMainFrameFailed = { failure ->
                                mainFrameFailed = true
                                recordFailure(failure)
                            },
                            onProviderFrameFailed = { failure ->
                                if (!playerReady) {
                                    providerFailed = true
                                    recordFailure(failure)
                                }
                            },
                            onBlocked = { if (!playerReady) blocked = true },
                            onDecodeError = { if (failedHost == null) failedHost = it },
                            probeForTv = probeForTv,
                            onMediaDiscovered = { if (monitor?.started != true) currentMedia(it) },
                            onAmbiguousMedia = { currentAmbiguous() }
                        )
                        webViewClient = client
                        if (!probeForTv) {
                            webChromeClient = SitePlayerWebChromeClient(
                                viewContext, episodeUrl,
                                canShowFullscreen = {
                                    client.active && interactive && isAttachedToWindow && hasWindowFocus()
                                },
                                onInsecureFrame = { client.onInsecureFrame(this) }
                            )
                            observeSiteVideo(episodeUrl) { signal ->
                                if (client.active) {
                                    monitor?.webEvent(signal)
                                    if (signal == "waiting" || signal == "idle") return@observeSiteVideo
                                    client.finishStartup()
                                    frameReady()
                                    if (signal == "playing") currentPlaying()
                                }
                            }
                        }
                        addOnLayoutChangeListener { view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                                client.resize(view as WebView)
                            }
                        }
                        // This keyed AndroidView has a single navigation owner. Recomposition
                        // must not restart a provider that has moved from www to the mobile site.
                        post { if (client.active) client.start(this) }
                    }
                },
                update = { webView ->
                    webView.alpha = if (probeForTv || failed) 0f else 1f
                    webView.isFocusable = interactive
                    webView.isFocusableInTouchMode = interactive
                    webView.importantForAccessibility = if (interactive) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                        else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    webView.setOnTouchListener { _, _ -> !interactive }
                },
                onRelease = { webView ->
                    (webView.webViewClient as? SitePlayerWebViewClient)?.release()
                    (webView.webChromeClient as? SitePlayerWebChromeClient)?.release()
                    webView.webChromeClient = null
                    webView.webViewClient = WebViewClient()
                    webView.stopLoading()
                    webView.onPause()
                    webView.destroy()
                },
                modifier = Modifier.fillMaxSize()
            )
            if (!probeForTv) when (sitePlayerFeedback(playerReady, failed, loadTimedOut)) {
                SitePlayerFeedback.Failed -> Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    if (refreshing) {
                        PlayerProblemPanel(
                            title = "正在重新连接",
                            message = "正在刷新当前片源的播放页面…",
                            onRetry = { stopped = true }, retryLabel = "停止重连", onSwitchSource = null
                        )
                    } else if (switching) {
                        PlayerProblemPanel(
                            title = "这条线路跳到了不安全的页面",
                            message = "正在为你切换同一集的其他片源…",
                            onRetry = { stopped = true }, retryLabel = "停止换源", onSwitchSource = null
                        )
                    } else {
                        PlayerProblemPanel(
                            title = when {
                                !blocked && siteFailure?.stage == SitePlayerFailure.Stage.Entry -> "播放页面连接失败"
                                !blocked -> "播放器连接失败"
                                hasAlternativeSource -> "已拦截不安全的跳转"
                                else -> "这集暂时没有可用线路"
                            },
                            message = if (blocked) "播放页跳转到未加密的网页，已停止加载。可以稍后重试或手动选源。"
                                else siteFailure?.let { "${it.description()}。${it.guidance(requestMode != SiteRequest.Initial)}" }
                                    ?: "当前片源暂时无法连接，请重试或选择其他片源。",
                            onRetry = { refresh(SiteRequest.Manual) },
                            onSwitchSource = if (hasAlternativeSource) ({ currentSwitch(); Unit }) else null
                        )
                    }
                }
                SitePlayerFeedback.Slow -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .90f)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    PlayerProblemPanel(
                        title = if (entryPageFinished) "暂未收到视频" else "播放器加载较慢",
                        message = playerWaitMessage(entryPageFinished, hasAlternativeSource),
                        retryLabel = "重新加载",
                        onRetry = { refresh(SiteRequest.Manual) },
                        onSwitchSource = if (hasAlternativeSource) ({ currentSwitch(); Unit }) else null
                    )
                }
                SitePlayerFeedback.Loading -> Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    if (contextInfo != null) PlayerStandby(contextInfo, when {
                        recoveryTarget != null -> "正在用备用连接打开本集…"
                        requestMode != SiteRequest.Initial -> "正在重新连接当前片源…"
                        scripts != null -> "正在重新加载播放器组件…"
                        else -> "正在连接播放器…"
                    })
                    else PlayerLoadingIndicator("正在加载播放器…")
                }
                SitePlayerFeedback.None -> Unit
            }
        }
    }
}

private class SitePlayerWebViewClient(
    private val episodeUrl: String,
    private val scripts: PlayerScriptRecovery?,
    private val recoveryTarget: String?,
    private val onFailedEntry: (String) -> Unit,
    onConnection: (EntryConnection) -> Unit,
    private val onPlayerReady: () -> Unit,
    private val onEntryPageFinished: () -> Unit,
    private val onMainFrameFailed: (SitePlayerFailure) -> Unit,
    private val onProviderFrameFailed: (SitePlayerFailure) -> Unit,
    private val onBlocked: () -> Unit,
    private val onDecodeError: (String) -> Unit,
    private val probeForTv: Boolean,
    private val onMediaDiscovered: (com.lovelyreader.video.VideoMediaLink) -> Unit,
    private val onAmbiguousMedia: () -> Unit
) : WebViewClient() {
    @Volatile var active = true
        private set
    private var insecureFrame = false
    private var providerRequested = false
    private var pendingMedia: com.lovelyreader.video.VideoMediaLink? = null
    private var mediaLocked = false
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val entry = if (recoveryTarget != null) SiteEntryLoader(episodeUrl, onConnection, onMainFrameFailed) else null

    fun start(view: WebView) {
        if (entry != null && recoveryTarget != null) entry.start(view, recoveryTarget) else view.loadUrl(episodeUrl)
    }

    fun release() {
        active = false
        entry?.close()
        pendingMedia = null
        handler.removeCallbacksAndMessages(null)
        scripts?.close()
    }

    fun finishStartup() { entry?.finishStartup() }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        !isAllowedSitePlayerNavigation(request.url.toString()) || entry?.followAlias(view, request) == true

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): android.webkit.WebResourceResponse? {
        if (!active) return null
        entry?.intercept(request)?.let { return it }
        // Fetch/XHR media is not guaranteed to reach onLoadResource. Observe
        // the same public request for the explicitly requested TV probe only.
        if (active && probeForTv && !request.isForMainFrame && request.method.equals("GET", ignoreCase = true)) {
            val candidate = com.lovelyreader.video.runtimeMediaFromLoadedUrl(request.url.toString())
            if (candidate != null) handler.post { observeMediaCandidate(view, candidate) }
        }
        val recovery = scripts ?: return null
        if (!active) return null
        val url = request.url.toString()
        if (playerAssetHost(url, request.method, request.isForMainFrame, request.requestHeaders) == null ||
            !CookieManager.getInstance().getCookie(url).isNullOrEmpty()) return null
        val result = recovery.load(url, request.method, request.isForMainFrame, request.requestHeaders) ?: return null
        Log.i("LovelyPlayer", "recovered compressed player asset")
        return android.webkit.WebResourceResponse(result.mime, "utf-8", 200, "OK", result.headers, result.bytes.inputStream())
    }

    override fun onPageFinished(view: WebView, url: String) {
        if (!active || !isSitePlayerEntryPage(url, episodeUrl)) return
        onEntryPageFinished()
        probeProviderFrame(view)
        for (delay in listOf(1_000L, 3_000L, 6_000L, 10_000L, 15_000L)) {
            handler.postDelayed({ probeProviderFrame(view) }, delay)
        }
    }

    fun onInsecureFrame(view: WebView) {
        if (!active || !providerRequested || !isSitePlayerEntryPage(view.url.orEmpty(), episodeUrl)) return
        insecureFrame = true
        handler.postDelayed({ probeProviderFrame(view) }, 350)
    }

    override fun onLoadResource(view: WebView, url: String) {
        if (!active) return
        com.lovelyreader.video.runtimeMediaFromLoadedUrl(url)?.let { observeMediaCandidate(view, it) }
        if (isProviderFrameRequest(url, episodeUrl)) {
            providerRequested = true
            isolateProviderPlayer(view)
            handler.postDelayed({ isolateProviderPlayer(view) }, 500)
            handler.postDelayed({ isolateProviderPlayer(view) }, 2_000)
        }
        if (url.contains("quanzhantonglan.js", ignoreCase = true)) {
            for (delay in listOf(250L, 1_000L, 3_000L)) handler.postDelayed({ hideProviderAnnouncement(view) }, delay)
        }
    }

    // All candidate state is confined to the WebView's main thread.
    private fun observeMediaCandidate(view: WebView, candidate: com.lovelyreader.video.VideoMediaLink) {
        if (!active || mediaLocked) return
        if (pendingMedia == null) {
            pendingMedia = candidate
            if (probeForTv) {
                // Do not immediately send the first request: pages may load
                // previews or advertisements alongside the episode.
                handler.postDelayed({ confirmTvMedia(view, candidate) }, 1_000)
            } else {
                handler.postDelayed({ confirmStartingMedia(view, candidate) }, 200)
            }
        } else if (pendingMedia != candidate) {
            // A playlist, preview or a second rendition makes request order ambiguous.
            mediaLocked = true
            pendingMedia = null
            if (probeForTv) onAmbiguousMedia()
        }
    }

    private fun confirmTvMedia(view: WebView, candidate: com.lovelyreader.video.VideoMediaLink) {
        if (!active || mediaLocked || pendingMedia != candidate ||
            !isSitePlayerEntryPage(view.url.orEmpty(), episodeUrl)) return
        mediaLocked = true
        pendingMedia = null
        onMediaDiscovered(candidate)
    }

    private fun confirmStartingMedia(view: WebView, candidate: com.lovelyreader.video.VideoMediaLink) {
        fun eligible() = active && !mediaLocked && pendingMedia == candidate &&
            isSitePlayerEntryPage(view.url.orEmpty(), episodeUrl)
        if (!eligible()) return
        view.evaluateJavascript(STARTING_VIDEO) { result ->
            if (!eligible()) return@evaluateJavascript
            mediaLocked = true
            pendingMedia = null
            val selected = runCatching { org.json.JSONTokener(result).nextValue() as? String }.getOrNull()
            if (selected == candidate.playbackUrl) onMediaDiscovered(candidate)
        }
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
        if (!active) return
        val failure = SitePlayerFailure(SitePlayerFailure.Stage.Entry, SitePlayerFailure.Kind.Network,
            error.errorCode, transport = SitePlayerFailure.Transport.parse(error.description))
        val url = request.url.toString()
        if (request.isForMainFrame) {
            val location = if (request.method == "GET") entryLocation(episodeUrl, url)
                else SitePlayerFailure.Entry.Other
            val document = failure.copy(entry = location)
            if (document.retryEntryConnection()) onFailedEntry(url)
            return onMainFrameFailed(document)
        }
        if (scripts == null && providerRequested && isPlayerDecodingFailure(error.description.toString())) {
            playerAssetHost(url, request.method, false, request.requestHeaders)?.let(onDecodeError)
        }
        if (isFatalSitePlayerRequest(url, episodeUrl)) confirmFailedFrame(view, url,
            failure.copy(stage = SitePlayerFailure.Stage.Provider))
    }

    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: android.webkit.WebResourceResponse) {
        if (!active || errorResponse.statusCode < 400) return
        val failure = SitePlayerFailure(SitePlayerFailure.Stage.Entry, SitePlayerFailure.Kind.Http,
            errorResponse.statusCode, retryAfter = errorResponse.responseHeaders?.keys?.any {
                it.equals("Retry-After", ignoreCase = true)
            } == true)
        if (request.isForMainFrame) return onMainFrameFailed(failure)
        val url = request.url.toString()
        if (isFatalSitePlayerRequest(url, episodeUrl)) confirmFailedFrame(view, url,
            failure.copy(stage = SitePlayerFailure.Stage.Provider))
    }

    override fun onReceivedSslError(view: WebView, handler: android.webkit.SslErrorHandler, error: android.net.http.SslError) {
        handler.cancel()
        if (!active) return
        val url = error.url.orEmpty()
        val failure = SitePlayerFailure(SitePlayerFailure.Stage.Entry, SitePlayerFailure.Kind.Certificate, error.primaryError)
        if (matchesProviderFrameRequest(url, listOf(episodeUrl, view.url.orEmpty()))) {
            onMainFrameFailed(failure)
        } else if (isFatalSitePlayerRequest(url, episodeUrl)) {
            confirmFailedFrame(view, url, failure.copy(stage = SitePlayerFailure.Stage.Provider))
        }
    }

    // Analytics can share the player's host and also carry a `url` parameter.
    // Read only iframe src values from the entry page, then compare in app code.
    private fun confirmFailedFrame(view: WebView, url: String, failure: SitePlayerFailure) {
        if (!isSitePlayerEntryPage(view.url.orEmpty(), episodeUrl)) return
        view.evaluateJavascript(
            """(function(){
                var frames=Array.from(document.querySelectorAll('.MacPlayer iframe[src]'))
                    .filter(function(f){return f.id!=='buffer' && f.src.length<=4096})
                    .slice(0,64).map(function(f){return f.src});
                var cached=null;
                try {
                    var scripts=performance.getEntriesByType('resource').filter(function(r) {
                        return r.initiatorType==='script' && new URL(r.name).origin===location.origin &&
                               r.decodedBodySize>0 && typeof r.transferSize==='number';
                    });
                    if(scripts.length) cached=scripts.some(function(r){return r.transferSize===0});
                } catch(ignore) {}
                return JSON.stringify({frames:frames,cached:cached});
            })()"""
        ) { result ->
            if (!active || !isSitePlayerEntryPage(view.url.orEmpty(), episodeUrl)) return@evaluateJavascript
            val raw = runCatching { org.json.JSONTokener(result).nextValue() as? String }.getOrNull() ?: return@evaluateJavascript
            val status = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return@evaluateJavascript
            val frames = status.optJSONArray("frames") ?: return@evaluateJavascript
            val urls = (0 until minOf(frames.length(), 64)).mapNotNull { i ->
                frames.optString(i).takeIf { it.length <= 4096 }
            }
            if (matchesProviderFrameRequest(url, urls)) {
                onProviderFrameFailed(failure.copy(cachedScript = status.opt("cached") as? Boolean))
            }
        }
    }

    private fun probeProviderFrame(view: WebView) {
        if (!active || !isSitePlayerEntryPage(view.url.orEmpty(), episodeUrl)) return
        isolateProviderPlayer(view)
        view.evaluateJavascript(
            """(function(){
                var p=document.querySelector('.MacPlayer');
                if(!p){return 'waiting';}
                if(Array.from(p.querySelectorAll('video')).some(function(v){
                    return v.readyState>=2 && v.videoWidth>0 && v.videoHeight>0 &&
                        v.clientWidth>0 && v.clientHeight>0;
                })){return 'video';}
                var players=Array.from(p.querySelectorAll('iframe[src]')).filter(function(f){
                    return f.id!=='buffer' && f.clientWidth && f.clientHeight &&
                        /^https?:/.test(f.src) && new URL(f.src).origin!==location.origin;
                });
                // A blocked redirect leaves the original blank document accessible.
                // A live cross-origin frame has no readable contentDocument.
                if(players.length && players.every(function(f){
                    return f.contentDocument && f.contentDocument.URL==='about:blank';
                })){return 'blank';}
                return 'waiting';
            })()""".trimIndent()
        ) { result ->
            if (!active || !isSitePlayerEntryPage(view.url.orEmpty(), episodeUrl)) return@evaluateJavascript
            when (result) {
                "\"video\"" -> { finishStartup(); onPlayerReady() }
                "\"blank\"" -> if (insecureFrame) onBlocked()
            }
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
    fun resize(view: WebView) {
        if (!active || !isSitePlayerEntryPage(view.url.orEmpty(), episodeUrl)) return
        isolateProviderPlayer(view)
        handler.postDelayed({ if (active) isolateProviderPlayer(view) }, 180)
    }

    private fun isolateProviderPlayer(view: WebView) {
        if (!active || view.width <= 0 || view.height <= 0) return
        val pixelRatio = view.resources.displayMetrics.density
        val width = (view.width / pixelRatio).roundToInt()
        val height = (view.height / pixelRatio).roundToInt()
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
                // A WebView inside a scrolling Compose column can report a zero
                // layout viewport for 100vh. Size against the measured view instead.
                function set(node,styles) {
                    if (!node) return;
                    Object.keys(styles).forEach(function(key) {
                        if (node.style.getPropertyValue(key)!==styles[key] ||
                            node.style.getPropertyPriority(key)!=='important') {
                            node.style.setProperty(key,styles[key],'important');
                        }
                    });
                }
                var base={margin:'0px',padding:'0px',width:'100%',height:'100%',overflow:'hidden',background:'black'};
                set(document.documentElement,base);
                set(document.body,base);
                var ancestor=player.parentElement;
                while(ancestor && ancestor!==document.documentElement) {
                    set(ancestor,{transform:'none','max-height':'none','min-height':'0px',overflow:'visible',position:'static'});
                    ancestor=ancestor.parentElement;
                }
                var fill={position:'fixed',top:'0px',left:'0px',width:'${width}px',height:'${height}px',
                    margin:'0px',padding:'0px',border:'0px','z-index':'10000','box-sizing':'border-box',
                    'max-width':'none','max-height':'none',background:'black'};
                set(player,fill);
                set(player.querySelector('#playtop'),{display:'none'});
                var buffer=player.querySelector('iframe#buffer');
                if(buffer && buffer.contentDocument && buffer.contentDocument.URL==='about:blank'){
                    set(buffer,{display:'none'});
                }
                var frame=player.querySelector('#playleft iframe[src]:not(#buffer)');
                if(frame) set(frame,fill);
                else player.querySelectorAll('iframe:not(#buffer),video').forEach(function(media){
                    set(media,{width:'100%',height:'100%'});
                });
                window.scrollTo(0,0);
                return true;
            })()""".trimIndent(),
            null
        )
    }
}

private class SitePlayerWebChromeClient(
    private val context: android.content.Context,
    private val episodeUrl: String,
    private val canShowFullscreen: () -> Boolean,
    private val onInsecureFrame: () -> Unit
) : android.webkit.WebChromeClient() {
    override fun onShowCustomView(
        view: android.view.View,
        callback: android.webkit.WebChromeClient.CustomViewCallback
    ) {
        val host = context.findMainActivity()
        if (host == null || !canShowFullscreen()) {
            callback.onCustomViewHidden()
            return
        }
        host.enterVideoFullscreen(view, callback, owner = this)
    }

    @Suppress("DEPRECATION")
    override fun onShowCustomView(
        view: android.view.View,
        requestedOrientation: Int,
        callback: android.webkit.WebChromeClient.CustomViewCallback
    ) = onShowCustomView(view, callback)

    override fun onHideCustomView() {
        context.findMainActivity()?.exitVideoFullscreen(notifyPage = false, owner = this)
    }

    fun release() {
        context.findMainActivity()?.exitVideoFullscreen(owner = this)
    }

    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
        if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR &&
            blockedPlayerFrame(message.message(), episodeUrl)) onInsecureFrame()
        // Provider diagnostics can include a signed URL or query. Never send them to logcat.
        return true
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
