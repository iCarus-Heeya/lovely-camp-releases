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
import com.lovelyreader.ui.InkWashBackground
import com.lovelyreader.ui.HighFidelityRoseMark
import com.lovelyreader.ui.theme.appColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.lovelyreader.ui.video.ranking.RankingScreen
import com.lovelyreader.ui.video.ranking.RankingSearchIntent
import com.lovelyreader.ui.video.ranking.RankingUiState
import com.lovelyreader.ui.video.ranking.RankingViewModel

@Composable
fun DramaScreen(
    viewModel: DramaViewModel,
    rankingViewModel: RankingViewModel? = null,
    onRankingSearch: (RankingSearchIntent) -> Unit = {},
    diagnosticsProvider: () -> List<VideoRequestDiagnostic>,
    experienceSwitch: @Composable () -> Unit = {},
    detailExperienceSwitch: (@Composable () -> Unit)? = null,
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
    val watchlistRefreshing by viewModel.watchlistRefreshing.collectAsState()
    val watchlistMessage by viewModel.watchlistMessage.collectAsState()
    val rankingState = if (rankingViewModel != null) {
        val collected by rankingViewModel.state.collectAsState()
        collected
    } else {
        RankingUiState.Empty()
    }
    var page by remember { mutableStateOf(DramaPage.Home) }
    var detailOrigin by remember { mutableStateOf(DramaPage.Home) }
    var rankingSearchOrigin by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    val homeListState = rememberLazyListState()
    val rankingListState = rememberLazyListState()
    val currentExperienceSwitch: @Composable () -> Unit = if (usesDetailExperienceSwitch(page)) {
        detailExperienceSwitch ?: experienceSwitch
    } else {
        experienceSwitch
    }

    BackHandler(enabled = page != DramaPage.Home) {
        if (page == DramaPage.Player) viewModel.closePlayback()
        page = dramaBackDestination(page, detailOrigin) ?: DramaPage.Home
    }
    // Android Back must not finish the Activity while the user is at the
    // drama root. The shared experience switch is the previous surface, so
    // return there just like Search/Settings return to the bookshelf.
    BackHandler(enabled = shouldHandleDramaHomeSystemBack(page)) {
        val returnPage = dramaHomeBackDestination(page, rankingSearchOrigin)
        if (returnPage != null) {
            rankingSearchOrigin = false
            page = returnPage
        } else {
            onHomeBack()
        }
    }

    LaunchedEffect(page, rankingViewModel) {
        if (page == DramaPage.Rankings && rankingViewModel != null) {
            rankingViewModel.refreshInitial()
        }
    }

    when (page) {
        DramaPage.Home -> DramaHomeStyledScreen(
            rootStatus = rootStatus,
            query = query,
            search = search,
            downloads = downloads,
            recentViewingHistory = recentViewingHistory,
            searchHistory = searchHistory,
            watchlist = watchlist,
            watchlistRefreshing = watchlistRefreshing,
            watchlistMessage = watchlistMessage,
            onClearSearchHistory = viewModel::clearSearchHistory,
            onResumeRecent = { recent ->
                viewModel.resumeViewing(recent)
                page = DramaPage.Player
            },
            onOpenWatchItem = { item ->
                viewModel.openWatchItem(item)
                detailOrigin = DramaPage.Home
                rankingSearchOrigin = false
                page = DramaPage.Detail
            },
            onRemoveWatchItem = viewModel::removeWatchItem,
            onRefreshWatchlist = { viewModel.refreshWatchlist(force = true) },
            onSearch = { queryText ->
                rankingSearchOrigin = false
                viewModel.submitSearch(queryText)
            },
            onRetrySearch = viewModel::retrySearch,
            onOpenTitle = {
                viewModel.openTitle(it)
                detailOrigin = if (rankingSearchOrigin) DramaPage.Rankings else DramaPage.Home
                rankingSearchOrigin = false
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
            experienceSwitch = currentExperienceSwitch,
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
            onBack = { page = detailOrigin },
            onSelectSource = viewModel::selectSource,
            onToggleEpisode = viewModel::toggleEpisode,
            onPlayEpisode = {
                viewModel.openEpisode(it)
                page = DramaPage.Player
            },
            onEnqueueSelected = viewModel::enqueueSelectedEpisodes,
            isWatched = detail.detail?.title?.let(viewModel::isWatchedTitle) == true,
            onToggleWatch = viewModel::toggleWatchTitle,
            experienceSwitch = currentExperienceSwitch,
            modifier = modifier
        )
        DramaPage.Rankings -> RankingScreen(
            state = rankingState,
            onBack = { page = DramaPage.Home },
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
            onBack = { page = DramaPage.Home },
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
@kotlin.OptIn(ExperimentalLayoutApi::class)
internal fun DramaHomeStyledScreen(
    rootStatus: DramaRootUiState,
    query: String,
    search: DramaSearchUiState,
    downloads: List<VideoDownloadTask>,
    recentViewingHistory: List<VideoRecentViewing>,
    searchHistory: List<String>,
    onClearSearchHistory: () -> Unit,
    onResumeRecent: (VideoRecentViewing) -> Unit,
    onSearch: (String) -> Unit,
    onRetrySearch: () -> Unit = {},
    onOpenTitle: (VideoTitle) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenRankings: () -> Unit = {},
    onShowDiagnostics: () -> Unit,
    experienceSwitch: @Composable () -> Unit,
    listState: LazyListState,
    watchlist: List<VideoWatchItem> = emptyList(),
    watchlistRefreshing: Boolean = false,
    watchlistMessage: String = "",
    onOpenWatchItem: (VideoWatchItem) -> Unit = { onOpenTitle(it.title) },
    onRemoveWatchItem: (VideoWatchItem) -> Unit = {},
    onRefreshWatchlist: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = appColors()
    val metrics = com.lovelyreader.ui.highFidelityPhoneMetrics()
    val focusManager = LocalFocusManager.current
    var editableQuery by remember(query) { mutableStateOf(query) }
    var searchFocused by remember { mutableStateOf(false) }
    val submitSearch: (String) -> Unit = { value ->
        val term = value.trim()
        if (term.isNotEmpty() && !search.isLoading) {
            editableQuery = term
            focusManager.clearFocus()
            onSearch(term)
        }
    }
    InkWashBackground(modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().background(Color.Transparent),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = metrics.pageHorizontalPaddingDp.dp, vertical = 0.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Spacer(Modifier.size(48.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    experienceSwitch()
                }
                TextButton(
                    onClick = onShowDiagnostics,
                    modifier = Modifier.size(48.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                ) { Text("诊断", color = colors.softGray, style = MaterialTheme.typography.labelMedium) }
            }
        }
        item {
            Spacer(Modifier.height(25.dp))
            Text("今晚想看点什么", style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp), color = colors.cocoa, fontWeight = FontWeight.SemiBold)
        }
        item {
            androidx.compose.material3.Surface(
                modifier = Modifier.fillMaxWidth().height(40.dp),
                shape = MaterialTheme.shapes.large,
                color = colors.paper,
                border = BorderStroke(1.dp, colors.lineColor)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("⌕", color = colors.softGray, fontSize = 20.sp)
                    BasicTextField(
                        value = editableQuery,
                        onValueChange = { editableQuery = it },
                        modifier = Modifier.weight(1f)
                            .onFocusChanged { searchFocused = it.isFocused }
                            .semantics { contentDescription = "搜索剧名" },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submitSearch(editableQuery) }),
                        textStyle = androidx.compose.ui.text.TextStyle(color = colors.cocoa, fontSize = 14.sp),
                        decorationBox = { innerTextField ->
                            if (editableQuery.isBlank()) Text("搜一搜想看的剧", color = colors.softGray, fontSize = 14.sp)
                            innerTextField()
                        }
                    )
                    Button(
                        onClick = { submitSearch(editableQuery) },
                        enabled = !search.isLoading && editableQuery.isNotBlank(),
                        modifier = Modifier.height(32.dp),
                        shape = MaterialTheme.shapes.large,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.roseBeige, contentColor = Color.White),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp)
                    ) { Text("开始找剧", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                }
            }
        }
        if (searchFocused && searchHistory.isNotEmpty()) {
            item(key = "drama-recent-searches") {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Text("搜索历史", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = colors.cocoa)
                        TextButton(onClick = onClearSearchHistory) { Text("清空", color = colors.cocoa) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        searchHistory.forEach { term ->
                            AssistChip(
                                onClick = { submitSearch(term) },
                                enabled = !search.isLoading,
                                modifier = Modifier.widthIn(max = 158.dp),
                                label = { Text(term, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = AssistChipDefaults.assistChipColors(containerColor = colors.paper, labelColor = colors.cocoa)
                            )
                        }
                    }
                }
            }
        }
        item {
            OutlinedButton(
                onClick = onOpenRankings,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "打开排行榜" },
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, colors.lineColor),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("排行榜", color = colors.cocoa, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(dramaRankingSubtitle(), color = colors.softGray, fontSize = 12.sp)
                    }
                    Text("›", color = colors.roseDust, fontSize = 22.sp)
                }
            }
        }
        recentViewingHistory.firstOrNull()?.let { recent ->
            item {
                Text("继续观看", fontSize = 18.sp, color = colors.cocoa, modifier = Modifier.padding(top = 3.dp))
            }
            item {
                androidx.compose.material3.Surface(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    onClick = { onResumeRecent(recent) },
                    shape = MaterialTheme.shapes.medium,
                    color = colors.paper.copy(alpha = .92f),
                    border = BorderStroke(1.dp, colors.lineColor)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(recent.titleName, fontSize = 18.sp, color = colors.cocoa, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val stamp = recent.positionMillis.takeIf { it >= 1_000 }?.let { " · ${formatVideoTime(it)}" }.orEmpty()
                            Text("回到 ${recentViewingEpisodeLabel(recent)}$stamp", fontSize = 14.sp, color = colors.softGray)
                        }
                        Box(
                            modifier = Modifier.padding(start = 8.dp).size(28.dp),
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            androidx.compose.material3.Surface(modifier = Modifier.fillMaxSize(), shape = androidx.compose.foundation.shape.CircleShape, color = colors.roseBeige) {
                                Box(contentAlignment = androidx.compose.ui.Alignment.Center) { Text("▶", color = Color.White, fontSize = 14.sp) }
                            }
                        }
                    }
                }
            }
        }
        val earlier = recentViewingHistory.drop(1).take(4)
        if (earlier.isNotEmpty()) {
            item(key = "drama-recent-viewings") {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("最近看过", style = MaterialTheme.typography.labelMedium, color = colors.cocoa)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        maxItemsInEachRow = 2,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        earlier.forEach { recent ->
                            androidx.compose.material3.Surface(
                                onClick = { onResumeRecent(recent) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = MaterialTheme.shapes.medium,
                                color = colors.paper.copy(alpha = .9f),
                                border = BorderStroke(1.dp, colors.lineColor)
                            ) {
                                Column(Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
                                    Text(recent.titleName, style = MaterialTheme.typography.bodySmall, color = colors.cocoa, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(recentViewingEpisodeLabel(recent), style = MaterialTheme.typography.labelSmall, color = colors.softGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (watchlist.isNotEmpty()) {
            item(key = "drama-watchlist-header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("想看", style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp), color = colors.cocoa)
                        Text("收藏的剧会在这里检查更新", style = MaterialTheme.typography.labelSmall, color = colors.softGray)
                    }
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        if (watchlistRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.roseBeige
                            )
                            Spacer(Modifier.size(4.dp))
                        }
                        TextButton(
                            onClick = onRefreshWatchlist,
                            enabled = !watchlistRefreshing,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
                        ) { Text("刷新", color = colors.roseBeige) }
                    }
                }
            }
            if (watchlistMessage.isNotBlank()) {
                item(key = "drama-watchlist-message") {
                    Text(
                        watchlistMessage,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.softGray
                    )
                }
            }
            item(key = "drama-watchlist-cards") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(end = 4.dp)
                ) {
                    items(watchlist, key = { "watch-${it.id}" }) { item ->
                        val statusColor = watchItemStatusColor(item, colors)
                        Card(
                            modifier = Modifier.widthIn(min = 198.dp, max = 232.dp).clickable { onOpenWatchItem(item) },
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = colors.paper.copy(alpha = .92f)),
                            border = BorderStroke(1.dp, if (item.hasUpdate) colors.roseBeige else colors.lineColor),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.Top
                            ) {
                                DramaPoster(
                                    url = item.title.posterUrl,
                                    title = item.title.name,
                                    modifier = Modifier.size(48.dp, 68.dp).clip(MaterialTheme.shapes.small)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        item.title.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.cocoa,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        watchItemStatusCopy(item),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    TextButton(
                                        onClick = { onRemoveWatchItem(item) },
                                        modifier = Modifier.height(28.dp),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 0.dp)
                                    ) { Text("移除", style = MaterialTheme.typography.labelSmall, color = colors.softGray) }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (downloads.isNotEmpty()) {
            item {
            Text("下载列表", style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp), color = colors.cocoa)
            }
            items(downloads.take(3), key = { "preview-${it.id}" }) { task ->
                DramaDownloadPreviewCard(task)
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("找到的剧集", style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp), color = colors.cocoa)
                OutlinedButton(onClick = onOpenDownloads, shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, colors.lineColor), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp)) { Text("下载列表") }
            }
        }
        dramaHomeAvailabilityMessage(rootStatus)?.let { message ->
            item { SoftPanel { Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.softGray) } }
        }
        if (search.message.isNotBlank()) item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (search.isLoading) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.roseBeige)
                Text(search.message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.softGray)
                if (search.canRetry) {
                    OutlinedButton(
                        onClick = onRetrySearch,
                        enabled = !search.isLoading,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, colors.lineColor),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)
                    ) { Text("重试", color = colors.roseBeige) }
                }
            }
        }
        if (search.results.isEmpty() && !search.isLoading && search.error == null) item {
            SoftPanel { Text("还没有结果", style = MaterialTheme.typography.titleMedium, color = colors.cocoa); Text("输入剧名试试看，喜欢的剧会在这里出现。", color = colors.softGray, style = MaterialTheme.typography.bodySmall) }
        }
        if (search.results.isEmpty() && !search.isLoading && search.error != null) item {
            SoftPanel {
                Text("暂时没有显示结果", style = MaterialTheme.typography.titleMedium, color = colors.cocoa)
                Text("这是片源连接问题，不代表没有这部剧。点击“重试”再次连接。", color = colors.softGray, style = MaterialTheme.typography.bodySmall)
            }
        }
        items(search.results, key = { it.id }) { title -> DramaTitleCard(title, onClick = { onOpenTitle(title) }) }
    }
    }
}

private fun watchItemStatusCopy(item: VideoWatchItem): String = when (item.status) {
    VideoWatchStatus.Unchecked -> "等待检查更新"
    VideoWatchStatus.Unavailable -> "暂时查不到更新"
    VideoWatchStatus.Checked -> when {
        item.hasUpdate && item.lastKnownEpisode != null -> "有新集 · 更新至 ${item.lastKnownEpisode}"
        item.lastKnownEpisode != null -> "已更新至 ${item.lastKnownEpisode}"
        else -> "已确认暂无更新"
    }
}

private fun watchItemStatusColor(
    item: VideoWatchItem,
    colors: com.lovelyreader.ui.theme.AppColors
): Color = when {
    item.hasUpdate -> colors.roseDust
    item.status == VideoWatchStatus.Unavailable -> colors.softGray
    else -> colors.cocoa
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
private fun DramaTitleCard(title: VideoTitle, onClick: () -> Unit) {
    val colors = appColors()
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick), shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = colors.paper), border = BorderStroke(1.dp, colors.lineColor), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DramaPoster(
                url = title.posterUrl,
                title = title.name,
                modifier = Modifier.size(84.dp, 112.dp).clip(MaterialTheme.shapes.small)
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title.name, style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp), color = colors.cocoa, maxLines = 1, overflow = TextOverflow.Ellipsis)
                title.releaseInfo?.takeIf(String::isNotBlank)?.let { release ->
                    Text("上映：$release", style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = colors.softGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                title.categoryInfo?.takeIf(String::isNotBlank)?.let { category ->
                    Text(category, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = colors.softGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                title.castInfo?.takeIf(String::isNotBlank)?.let { cast ->
                    Text("主演：$cast", style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = colors.softGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                title.updateInfo?.takeIf(String::isNotBlank)?.let { update ->
                    Text(update, style = MaterialTheme.typography.bodySmall, color = colors.roseBeige, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                title.summary?.takeIf(String::isNotBlank)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.softGray, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                Text("查看选集 ›", style = MaterialTheme.typography.labelMedium, color = colors.roseBeige)
            }
        }
    }
}

@Composable
private fun DramaDownloadPreviewCard(task: VideoDownloadTask) {
    val colors = appColors()
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colors.paper.copy(alpha = 0.92f)),
        border = BorderStroke(1.dp, colors.lineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${downloadSourceDisplayLabel(task.sourceId)} · ${recentEpisodeDisplayLabel(task.episodeId)}", style = MaterialTheme.typography.titleMedium, color = colors.cocoa)
                Text(task.status.label(), style = MaterialTheme.typography.bodyMedium, color = colors.softGray)
            }
            Text("›", color = colors.cocoa, style = MaterialTheme.typography.headlineMedium)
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
private fun DramaDetailStyledScreen(
    detailTitle: VideoTitle?, detailMessage: String, isLoading: Boolean, detailCanRetry: Boolean = false, onRetry: (() -> Unit)? = null, sources: List<VideoSource>, selectedSource: VideoSource?, episodes: List<VideoEpisode>, selectedEpisodeIds: Set<String>, onBack: () -> Unit, onSelectSource: (VideoSource) -> Unit, onToggleEpisode: (String) -> Unit, onPlayEpisode: (VideoEpisode) -> Unit, onEnqueueSelected: () -> Unit, modifier: Modifier = Modifier
) {
    val colors = appColors()
    InkWashBackground(modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(compactEpisodeGridColumns()),
        modifier = Modifier.fillMaxSize().background(Color.Transparent),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedButton(onClick = onBack, shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, colors.lineColor), colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.cocoa)) { Text("返回找剧") }
        }
        item {
            SoftPanel {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = androidx.compose.ui.Alignment.Top) {
                    DramaPoster(url = detailTitle?.posterUrl, title = detailTitle?.name ?: "剧集详情", modifier = Modifier.size(76.dp, 108.dp).clip(MaterialTheme.shapes.small))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(detailTitle?.name ?: "剧集详情", style = MaterialTheme.typography.headlineSmall, color = colors.cocoa)
                        Text(if (isLoading) "正在准备选集…" else detailMessage, style = MaterialTheme.typography.bodySmall, color = colors.softGray)
                    }
                }
            }
        }
        if (detailCanRetry && onRetry != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SoftPanel {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(detailMessage, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.softGray)
                        OutlinedButton(onClick = onRetry, enabled = !isLoading, shape = MaterialTheme.shapes.large) { Text("重试") }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { DramaMetadataBlock(detailTitle) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("选择播放源", style = MaterialTheme.typography.titleMedium, color = colors.cocoa)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sources, key = { it.id }) { source ->
                        val selected = selectedSource?.id == source.id
                        OutlinedButton(onClick = { onSelectSource(source) }, shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, if (selected) colors.roseBeige else colors.lineColor), colors = ButtonDefaults.outlinedButtonColors(containerColor = if (selected) colors.blush else colors.paper, contentColor = if (selected) colors.roseDust else colors.cocoa)) { Text(source.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
        item {
            Button(onClick = onEnqueueSelected, enabled = selectedEpisodeIds.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(50.dp), shape = MaterialTheme.shapes.large, colors = ButtonDefaults.buttonColors(containerColor = colors.roseBeige, contentColor = Color.White, disabledContainerColor = colors.almond, disabledContentColor = colors.softGray)) { Text(selectedEpisodeDownloadLabel(selectedEpisodeIds.size)) }
        }
        item { Text("轻点选集即可加入下载；每一集也可以直接播放。", style = MaterialTheme.typography.bodySmall, color = colors.softGray) }
        items(episodes, key = { it.id }) { episode ->
            val selected = episode.id in selectedEpisodeIds
            Card(modifier = Modifier.fillMaxWidth().clickable { onToggleEpisode(episode.id) }, shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = if (selected) colors.blush.copy(alpha = .55f) else colors.paper), border = BorderStroke(1.dp, if (selected) colors.roseBeige else colors.lineColor)) {
                Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (selected) "已选" else "选择", style = MaterialTheme.typography.labelMedium, color = if (selected) colors.roseDust else colors.softGray)
                    Text(episode.label, modifier = Modifier.weight(1f), color = colors.cocoa, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    OutlinedButton(onClick = { onPlayEpisode(episode) }, shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, colors.lineColor), colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.roseBeige)) { Text("播放") }
                }
            }
        }
    }
    }
}

@Composable
internal fun DramaDetailCompactScreen(
    detailTitle: VideoTitle?, detailMessage: String, isLoading: Boolean,
    detailCanRetry: Boolean = false, onRetry: (() -> Unit)? = null,
    sources: List<VideoSource>, selectedSource: VideoSource?, episodes: List<VideoEpisode>,
    selectedEpisodeIds: Set<String>, onBack: () -> Unit, onSelectSource: (VideoSource) -> Unit,
    onToggleEpisode: (String) -> Unit, onPlayEpisode: (VideoEpisode) -> Unit,
    onEnqueueSelected: () -> Unit,
    experienceSwitch: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    isWatched: Boolean = false,
    onToggleWatch: () -> Unit = {}
) {
    val colors = appColors()
    InkWashBackground(modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(compactEpisodeGridColumns()),
        modifier = Modifier.fillMaxSize().background(Color.Transparent),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = com.lovelyreader.ui.highFidelityPhoneMetrics().pageHorizontalPaddingDp.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            // Match the concept chrome: experience switch on the left and the
            // return affordance on the right, before the detail title.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("小书架", style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    experienceSwitch()
                }
                OutlinedButton(
                    onClick = onBack,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, colors.lineColor),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp)
                ) { Text("返回找剧", color = colors.cocoa) }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("剧集详情", style = MaterialTheme.typography.headlineLarge, color = colors.cocoa, fontWeight = FontWeight.SemiBold)
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            DramaDetailHero(
                detailTitle = detailTitle,
                detailMessage = detailMessage,
                isLoading = isLoading
            )
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (isWatched) "已加入想看" else "想持续关注这部剧？",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.cocoa
                    )
                    Text(
                        if (isWatched) "有新集时会在首页提醒你" else "加入后可在首页快速继续查看更新",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.softGray
                    )
                }
                OutlinedButton(
                    onClick = onToggleWatch,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, if (isWatched) colors.roseBeige else colors.lineColor),
                    colors = if (isWatched) {
                        ButtonDefaults.buttonColors(containerColor = colors.blush, contentColor = colors.roseDust)
                    } else {
                        ButtonDefaults.outlinedButtonColors(contentColor = colors.cocoa)
                    }
                ) { Text(if (isWatched) "移出想看" else "加入想看") }
            }
        }
        if (detailCanRetry && onRetry != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SoftPanel {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(detailMessage, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.softGray)
                        OutlinedButton(onClick = onRetry, enabled = !isLoading, shape = MaterialTheme.shapes.large) { Text("重试") }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("选择播放源", style = MaterialTheme.typography.titleLarge, color = colors.cocoa)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sources, key = { it.id }) { source ->
                        val chosen = selectedSource?.id == source.id
                        OutlinedButton(
                            onClick = { onSelectSource(source) }, shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, if (chosen) colors.roseBeige else colors.lineColor),
                            colors = if (chosen) {
                                ButtonDefaults.buttonColors(containerColor = colors.roseBeige, contentColor = Color.White)
                            } else {
                                ButtonDefaults.outlinedButtonColors(containerColor = colors.paper, contentColor = colors.cocoa)
                            }
                        ) { Text(source.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            SoftPanel {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.CloudDownload, contentDescription = "下载状态", tint = colors.softGray, modifier = Modifier.size(24.dp))
                    Text("当前片源未公开可下载 MP4", style = MaterialTheme.typography.bodyMedium, color = colors.softGray)
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("点集号播放", style = MaterialTheme.typography.titleLarge, color = colors.cocoa)
        }
        items(episodes, key = { it.id }) { episode ->
            val chosen = episode.id in selectedEpisodeIds
            val compactLabel = dramaEpisodeDisplayLabel(episode.label)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (dramaEpisodeAction(DramaEpisodeTapTarget.Card) == DramaEpisodeAction.SelectForDownload) {
                            onToggleEpisode(episode.id)
                        }
                    },
                shape = MaterialTheme.shapes.small,
                colors = CardDefaults.cardColors(containerColor = if (chosen) colors.blush.copy(alpha = .60f) else colors.paper.copy(alpha = .90f)),
                border = BorderStroke(1.dp, if (chosen) colors.roseBeige else colors.lineColor),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 3.dp, end = 1.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            if (chosen) {
                                Row(
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Outlined.BarChart, contentDescription = "已选集", tint = colors.roseDust, modifier = Modifier.size(18.dp))
                                    Text(
                                        "第 ${compactLabel} 集",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.roseDust,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            } else {
                                Text(
                                    compactLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.cocoa,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = if (dramaEpisodeLabelCanEllipsize(episode.label)) {
                                        TextOverflow.Ellipsis
                                    } else {
                                        TextOverflow.Clip
                                    }
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .semantics { contentDescription = "播放 ${episode.label}" }
                                .clickable {
                                    if (dramaEpisodeAction(DramaEpisodeTapTarget.PlayButton) == DramaEpisodeAction.OpenPlayer) {
                                        onPlayEpisode(episode)
                                    }
                                },
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                tint = if (chosen) colors.roseDust else colors.softGray,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Button(
                onClick = onEnqueueSelected,
                enabled = batchDownloadEnabled(selectedEpisodeIds.size),
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.roseBeige,
                    contentColor = Color.White,
                    disabledContainerColor = colors.almond,
                    disabledContentColor = colors.softGray
                )
            ) { Text(selectedEpisodeDownloadLabel(selectedEpisodeIds.size)) }
        }
    }
    }
}

@Composable
private fun DramaDetailHero(
    detailTitle: VideoTitle?,
    detailMessage: String,
    isLoading: Boolean
) {
    val colors = appColors()
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = androidx.compose.ui.Alignment.Top
    ) {
            DramaPoster(
                url = detailTitle?.posterUrl,
                title = detailTitle?.name ?: "剧集详情",
                modifier = Modifier
                    .size(
                        com.lovelyreader.ui.highFidelityPhoneMetrics().detailCoverWidthDp.dp,
                        com.lovelyreader.ui.highFidelityPhoneMetrics().dramaDetailPosterHeightDp.dp
                    )
                    .clip(MaterialTheme.shapes.medium)
            )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            detailTitle?.summary?.takeIf(String::isNotBlank)?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
                    color = colors.cocoa,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isLoading) {
                Text("正在准备选集…", style = MaterialTheme.typography.labelMedium, color = colors.roseBeige)
            }
        }
    }
}

@Composable
private fun DramaMetadataBlock(title: VideoTitle?) {
    val colors = appColors()
    val hasMetadata = title?.let {
        listOf(it.summary, it.releaseInfo, it.castInfo, it.categoryInfo, it.updateInfo).any { value -> !value.isNullOrBlank() }
    } == true
    if (!hasMetadata) return
    SoftPanel {
        title?.summary?.takeIf(String::isNotBlank)?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.cocoa, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        title?.releaseInfo?.takeIf(String::isNotBlank)?.let { Text("上映：$it", style = MaterialTheme.typography.bodySmall, color = colors.softGray) }
        title?.categoryInfo?.takeIf(String::isNotBlank)?.let { Text("分类：$it", style = MaterialTheme.typography.bodySmall, color = colors.softGray) }
        title?.castInfo?.takeIf(String::isNotBlank)?.let { Text("主演：$it", style = MaterialTheme.typography.bodySmall, color = colors.softGray, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        title?.updateInfo?.takeIf(String::isNotBlank)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.roseBeige) }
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
    initialPositionMs: Long = 0L,
    /** Opaque ViewModel playback identity used to reject late checkpoints. */
    playbackToken: Int = 0,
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
    var showNativeFullscreen by remember(effectivePlaybackUrl) { mutableStateOf(false) }
    val player = remember(effectivePlaybackUrl, usesSitePlayer, playback.episode?.id) {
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
            .verticalScroll(rememberScrollState())
            .background(if (playerLayout.darkSurface) Color(0xFF111111) else Color.Black),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(Color(0xFF050505))
                .padding(horizontal = 18.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clickable(onClick = closePlayer)
                    .padding(vertical = 8.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("‹", color = Color.White, style = MaterialTheme.typography.headlineMedium)
                Text("返回选集", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
            Text(
                dramaPlayerHeaderLabel(playback.titleName, playback.episode?.label),
                modifier = Modifier.weight(1f).padding(start = 12.dp),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(mediaHeight)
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
        if (!isPosterPreview && playback.episode != null) {
            PlaybackHelpCard(onClick = { showPlaybackHelp = true })
            if (localPlaybackMessage.isNotBlank()) {
                Text(
                    localPlaybackMessage,
                    color = Color(0xFFFFD6C9),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                )
            }
        }
        Column(modifier = Modifier.fillMaxWidth().background(Color(0xFF171717)).padding(horizontal = 16.dp, vertical = 0.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("播放源", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.padding(top = 12.dp))
            if (sources.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sources, key = { it.id }) { item ->
                        val selected = item.id == selectedSource?.id
                        FilterChip(
                            selected = selected,
                            onClick = { if (!selected) selectSource(item) },
                            enabled = playback.episode != null && !stoppingDlna,
                            modifier = Modifier.widthIn(max = 180.dp),
                            leadingIcon = if (selected) ({ Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }) else null,
                            label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color(0xFF292929),
                                labelColor = Color(0xFFEDEDED),
                                selectedContainerColor = Color(0xFFA44A36),
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = Color.White
                            )
                        )
                    }
                }
            } else {
                Text("暂无可选播放源", style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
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
            if (episodes.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { adjacent.previous?.let(selectEpisode) },
                        enabled = adjacent.previous != null && !stoppingDlna && !playback.isLoading,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White, disabledContentColor = Color.Gray)
                    ) { Text("上一集") }
                    OutlinedButton(
                        onClick = { adjacent.next?.let(selectEpisode) },
                        enabled = adjacent.next != null && !stoppingDlna && !playback.isLoading,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White, disabledContentColor = Color.Gray)
                    ) { Text("下一集") }
                }
                Text("快速换集", style = MaterialTheme.typography.titleMedium, color = Color.White)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(episodes, key = { it.id }) { episode ->
                        val current = playback.episode?.id == episode.id
                        Card(
                            modifier = Modifier.size(width = 62.dp, height = 52.dp)
                                .clickable(enabled = !current && !stoppingDlna) { selectEpisode(episode) },
                            shape = MaterialTheme.shapes.small,
                            colors = CardDefaults.cardColors(containerColor = if (current) Color(0xFF9F4533) else Color(0xFF292929)),
                            border = BorderStroke(1.dp, if (current) Color(0xFFE85D43) else Color(0xFF3A3A3A))
                        ) {
                            Box(contentAlignment = androidx.compose.ui.Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Text(episode.label.removePrefix("第").removeSuffix("集"), style = MaterialTheme.typography.labelLarge, color = Color.White)
                            }
                        }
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
        Dialog(
            onDismissRequest = {
                showNativeFullscreen = false
                activity?.exitVideoImmersive()
            },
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
                            activity?.exitVideoImmersive()
                        }
                        activity?.enterVideoImmersive()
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
                        activity?.exitVideoImmersive()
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
private fun PlaybackHelpCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF252525)),
        border = BorderStroke(1.dp, Color(0xFF6C463C))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Color(0xFFFFB5A4), modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("没有画面？", color = Color.White, fontWeight = FontWeight.Bold)
                Text("可重试当前片源，或切换到其他片源", color = Color(0xFFE8D6D1), style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onClick) { Text("自助处理", color = Color(0xFFFFB5A4)) }
        }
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
        colors = CardDefaults.cardColors(containerColor = Color(0xFF30221F)),
        border = BorderStroke(1.dp, Color(0xFFA85C4A))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Color(0xFFFFB5A4), modifier = Modifier.size(23.dp))
                Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(message, color = Color(0xFFFFE7DF), style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (onRetry != null || onSwitchSource != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (onRetry != null) {
                        Button(
                            onClick = onRetry,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB34F3A), contentColor = Color.White)
                        ) { Text(retryLabel, maxLines = 1) }
                    }
                    if (onSwitchSource != null) {
                        OutlinedButton(onClick = onSwitchSource, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, Color(0xFFFFB5A4))) {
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
                            .background(Color(0xFFE45C45))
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
private fun NativePlayerSurface(
    player: ExoPlayer,
    onFullscreen: () -> Unit,
    onCheckpoint: () -> Unit = {},
    modifier: Modifier = Modifier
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

    Box(modifier = modifier.background(Color.Black)) {
                AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )
        Box(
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
                        activeTrackColor = Color(0xFFE45C45),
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
                        } else player.play()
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
internal fun DownloadQueueStyledScreen(
    tasks: List<VideoDownloadTask>, onBack: () -> Unit, onRefresh: () -> Unit, modifier: Modifier = Modifier
) {
    val colors = appColors()
    InkWashBackground(
        modifier = modifier.fillMaxSize(),
        decorationStyle = com.lovelyreader.ui.HighFidelityPaperDecorationStyle.Willow
    ) {
    LazyColumn(modifier = Modifier.fillMaxSize().background(Color.Transparent), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = com.lovelyreader.ui.highFidelityPhoneMetrics().pageHorizontalPaddingDp.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                OutlinedButton(onClick = onBack, shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, colors.lineColor), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp)) { Text("‹  返回", color = colors.cocoa) }
                OutlinedButton(onClick = onRefresh, shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, colors.lineColor), colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.roseBeige), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp)) { Text("↻  刷新状态") }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("下载列表", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 26.sp), color = colors.cocoa, fontWeight = FontWeight.SemiBold)
                    HighFidelityRoseMark()
                }
                Text("已选的视频会在这里显示下载状态。", style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.sp), color = colors.softGray)
            }
        }
        if (tasks.isEmpty()) item { SoftPanel { Text("还没有下载任务", style = MaterialTheme.typography.titleMedium, color = colors.cocoa); Text("在选集页选中喜欢的剧集后，就可以把它们放进这里。", style = MaterialTheme.typography.bodySmall, color = colors.softGray) } }
        items(tasks, key = { it.id }) { task ->
            Card(Modifier.fillMaxWidth().height(96.dp), shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = colors.paper.copy(alpha = .92f)), border = BorderStroke(1.dp, colors.lineColor), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(downloadSourceDisplayLabel(task.sourceId), style = MaterialTheme.typography.titleMedium, color = colors.cocoa)
                            Text(recentEpisodeDisplayLabel(task.episodeId), style = MaterialTheme.typography.bodyLarge, color = colors.cocoa)
                        }
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DownloadStatusChip(task.status)
                            Text("⋮", color = colors.softGray, fontSize = 22.sp, lineHeight = 22.sp)
                        }
                    }
                    if (task.status == VideoDownloadStatus.COMPLETED) {
                        task.localUri?.let { Text(userFacingDownloadLocation(it), style = MaterialTheme.typography.bodySmall, color = colors.softGray, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
    }
    }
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

@Composable
private fun DownloadStatusChip(status: VideoDownloadStatus) {
    val colors = appColors()
    val (background, foreground, icon) = when (status) {
        VideoDownloadStatus.QUEUED -> Triple(colors.almond.copy(alpha = .45f), colors.cocoa, "◷")
        VideoDownloadStatus.DOWNLOADING -> Triple(Color(0xFFE6F0F9), Color(0xFF2C6F9E), "☁")
        VideoDownloadStatus.COMPLETED -> Triple(Color(0xFFE6EBD9), Color(0xFF547044), "✓")
        VideoDownloadStatus.FAILED -> Triple(Color(0xFFF6DDD3), Color(0xFFA6462C), "!")
    }
    androidx.compose.material3.Surface(shape = MaterialTheme.shapes.large, color = background) {
        Text("$icon  ${status.label()}", modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelMedium, color = foreground)
    }
}

internal fun VideoDownloadStatus.label(): String = when (this) {
    VideoDownloadStatus.QUEUED -> "等待下载"
    VideoDownloadStatus.DOWNLOADING -> "正在下载"
    VideoDownloadStatus.COMPLETED -> "已下载完成"
    VideoDownloadStatus.FAILED -> "下载没有完成"
}
