package com.lovelyreader.ui

import android.content.pm.ApplicationInfo
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lovelyreader.data.AndroidLibraryPersistence
import com.lovelyreader.data.LibraryRepository
import com.lovelyreader.ui.video.DramaPage
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.safeDrawingPadding
import com.lovelyreader.domain.Book
import com.lovelyreader.sync.ReadingLogSync
import com.lovelyreader.domain.BookDetail
import com.lovelyreader.domain.SearchResult
import com.lovelyreader.source.DiscoveryCatalog
import com.lovelyreader.ui.theme.LovelyReaderTheme
import com.lovelyreader.ui.theme.appColors
import com.lovelyreader.ui.video.DramaDownloadEnqueuer
import com.lovelyreader.ui.video.DramaRootResolver
import com.lovelyreader.ui.video.DramaScreen
import com.lovelyreader.ui.video.DramaViewModel
import com.lovelyreader.ui.video.VideoLibraryDramaStore
import com.lovelyreader.ui.video.ranking.RankingSearchIntent
import com.lovelyreader.ui.video.ranking.RankingViewModel
import com.lovelyreader.video.AndroidDownloadManagerGateway
import com.lovelyreader.video.AndroidVideoPageFetcher
import com.lovelyreader.video.AndroidVideoHostConnectivityProbe
import com.lovelyreader.video.AndroidTrustedVideoDnsFallback
import com.lovelyreader.video.AndroidVideoPersistence
import com.lovelyreader.video.AndroidVideoRootStore
import com.lovelyreader.video.DefaultVideoSiteAdapter
import com.lovelyreader.video.VideoDownloadCoordinator
import com.lovelyreader.video.VideoLibraryRepository
import com.lovelyreader.video.VideoSiteResolver
import com.lovelyreader.video.ranking.RankingRepository
import com.lovelyreader.video.ranking.BundledRankingRepository
import com.lovelyreader.video.ranking.OnlineRankingRepository
import com.lovelyreader.update.AndroidAppUpdater
import com.lovelyreader.update.UpdateDownloadPhase
import com.lovelyreader.update.UpdateDownloadProgress
import com.lovelyreader.update.UpdateHistoryEntry
import com.lovelyreader.update.UpdateCheckResult
import com.lovelyreader.update.formatUpdateFailureMessage
import com.lovelyreader.update.formatUpdateDownloadProgress
import com.lovelyreader.update.isUpdateDownloadActive
import androidx.compose.runtime.collectAsState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.lovelyreader.data.LibraryBackupCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class Screen {
    data object Shelf : Screen()
    data object Search : Screen()
    data class Detail(val result: SearchResult) : Screen()
    data class Reader(val bookId: String) : Screen()
    data object AudioBooks : Screen()
    data object Settings : Screen()
}


@Composable
fun LovelyReaderApp(
    splashBitmap: android.graphics.Bitmap? = null,
    onSplashReady: () -> Unit = {}
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val isDebugBuild = appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    val starPrefs = remember(appContext) { StarPreferences(appContext) }
    LaunchedEffect(starPrefs) { warmCamp(appContext, starPrefs.scene) }
    val repository = remember { LibraryRepository() }
    val persistence = remember(appContext) { AndroidLibraryPersistence(appContext) }
    val sync = remember(appContext) { ReadingLogSync(appContext) }
    val bookDownloadScheduler = remember(appContext) { AndroidBookDownloadScheduler(appContext) }
    val viewModel: LibraryViewModel = viewModel {
        LibraryViewModel(repository, persistence, sync, bookDownloadScheduler)
    }
    val videoScope = rememberCoroutineScope()
    val videoPageFetcher = remember(appContext) {
        AndroidVideoPageFetcher(
            connectivityProbe = AndroidVideoHostConnectivityProbe(appContext),
            trustedDnsFallback = AndroidTrustedVideoDnsFallback(appContext)
        )
    }
    val videoRepository = remember(appContext) {
        VideoLibraryRepository(AndroidVideoPersistence(appContext), viewModel.viewModelScope)
    }
    val videoGateway = remember(appContext) { AndroidDownloadManagerGateway(appContext) }
    val videoCoordinator = remember(videoGateway) { VideoDownloadCoordinator(videoGateway) }
    val appUpdater = remember(appContext) { AndroidAppUpdater(appContext) }
    var updateMessage by rememberSaveable { mutableStateOf("") }
    var updateAvailable by remember { mutableStateOf<com.lovelyreader.update.UpdateManifest?>(null) }
    var updateDownloadProgress by remember { mutableStateOf<UpdateDownloadProgress?>(null) }
    var updateHistory by remember { mutableStateOf<List<UpdateHistoryEntry>>(emptyList()) }
    var updateHistoryMessage by rememberSaveable { mutableStateOf("") }
    var showUpdatePrompt by rememberSaveable { mutableStateOf(false) }
    var backupMessage by rememberSaveable { mutableStateOf("") }
    val dramaViewModel: DramaViewModel = viewModel {
        DramaViewModel(
            rootResolver = DramaRootResolver {
                VideoSiteResolver(videoPageFetcher, AndroidVideoRootStore(appContext)).resolve()
            },
            siteAdapter = DefaultVideoSiteAdapter(videoPageFetcher, videoPageFetcher::recordSearchDiagnostic),
            library = VideoLibraryDramaStore(videoRepository),
            downloadEnqueuer = DramaDownloadEnqueuer(videoCoordinator::download),
            inspectDownloads = videoGateway::inspect
        )
    }
    // The bundled catalog is a signed-in-app snapshot generated from public
    // TVmaze/IMDb metadata. It is a real release source, not a debug fixture;
    // the repository boundary remains compatible with a future hosted feed.
    val rankingRepository: RankingRepository = remember(appContext) {
        OnlineRankingRepository(appContext, BundledRankingRepository(appContext))
    }
    val rankingViewModel: RankingViewModel = viewModel {
        RankingViewModel(rankingRepository)
    }
    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        videoScope.launch {
            runCatching {
                val books = viewModel.snapshotForBackup()
                val drama = dramaViewModel.dramaBackup()
                withContext(Dispatchers.IO) {
                    appContext.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(LibraryBackupCodec.encode(books, drama).toByteArray(Charsets.UTF_8))
                    } ?: error("无法写入备份文件")
                }
            }.onSuccess { backupMessage = "备份已导出" }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    backupMessage = "未能导出备份，请检查保存位置和剩余空间"
                }
        }
    }
    var pendingBackup by remember { mutableStateOf<LibraryBackupCodec.Contents?>(null) }
    var backupPlan by remember { mutableStateOf<com.lovelyreader.data.BackupPlan?>(null) }
    var backupBusy by remember { mutableStateOf<String?>(null) }
    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        videoScope.launch {
            backupBusy = "正在检查备份…"
            try {
                val local = viewModel.snapshotForBackup()
                val (contents, plan) = withContext(Dispatchers.IO) {
                    val raw = appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("无法读取备份文件")
                    val contents = LibraryBackupCodec.decodeContents(raw).getOrThrow()
                    contents to com.lovelyreader.data.planBackup(local, contents.books)
                }
                pendingBackup = contents
                backupPlan = plan
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                backupMessage = backupReadFailure(e)
            } finally { backupBusy = null }
        }
    }
    val hubState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    var tab by rememberSaveable { mutableStateOf(StarTab.Camp) }
    var dramaEntry by remember { mutableStateOf<DramaPage?>(null) }
    var requestedMark by remember { mutableStateOf<StarMark?>(null) }
    val screen by viewModel.screen.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val rankingResults by viewModel.rankingResults.collectAsState()
    val randomResults by viewModel.randomResults.collectAsState()
    val searchMessage by viewModel.searchMessage.collectAsState()
    val rankingMessage by viewModel.rankingMessage.collectAsState()
    val randomMessage by viewModel.randomMessage.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val isLoadingRanking by viewModel.isLoadingRanking.collectAsState()
    val isLoadingRandom by viewModel.isLoadingRandom.collectAsState()
    val isRandomExhausted by viewModel.isRandomExhausted.collectAsState()
    val selectedDetail by viewModel.selectedDetail.collectAsState()
    val readerChapter by viewModel.readerChapter.collectAsState()
    val isLoadingChapter by viewModel.isLoadingChapter.collectAsState()
    val chapterLoadAttempted by viewModel.chapterLoadAttempted.collectAsState()
    val downloadingBookIds by viewModel.downloadingBookIds.collectAsState()
    val appTheme by viewModel.appTheme.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val searchSeed by viewModel.searchSeed.collectAsState()

    LaunchedEffect(appUpdater, isDebugBuild) {
        if (isDebugBuild) return@LaunchedEffect
        when (val result = appUpdater.checkAutomatically()) {
            is UpdateCheckResult.Available -> {
                updateAvailable = result.manifest
                updateMessage = "发现新版本 ${result.manifest.versionName}"
                showUpdatePrompt = true
            }
            else -> Unit
        }
    }

    fun startUpdateDownload(manifest: com.lovelyreader.update.UpdateManifest) {
        updateMessage = "正在下载更新包…"
        updateDownloadProgress = UpdateDownloadProgress(
            downloadedBytes = 0L,
            totalBytes = null,
            speedBytesPerSecond = 0L,
            phase = UpdateDownloadPhase.Connecting
        )
        videoScope.launch {
            appUpdater.downloadAndPrepare(manifest) { progress ->
                withContext(Dispatchers.Main.immediate) {
                    updateDownloadProgress = progress
                }
            }.onSuccess { apk ->
                updateMessage = "下载完成，正在准备安装…"
                if (appUpdater.canRequestInstallPackages()) appUpdater.install(apk)
                else {
                    updateMessage = "请先允许本应用安装更新包，然后再次点击安装"
                    appUpdater.openInstallPermissionSettings()
                }
            }.onFailure {
                updateDownloadProgress = null
                updateMessage = formatUpdateFailureMessage(it)
            }
        }
    }

    val readBook: (Book, StarMark?) -> Unit = { book, mark ->
        when {
            book.id in downloadingBookIds -> context.tip("还在下载，请稍等")
            viewModel.isBookReady(book.id) -> {
                starPrefs.rememberBook(book.id)
                requestedMark = mark
                viewModel.navigateToReader(book.id)
            }
            LOCAL_TXT in book.sourceIds -> context.tip("本机正文暂时不可用，请重新导入原文件")
            else -> {
                tab = StarTab.Shelf
                viewModel.retryDownload(book)
            }
        }
    }
    val finderState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    LaunchedEffect(screen) {
        if (screen == Screen.Shelf) finderState.removeState("finder")
    }
    val shelf by viewModel.shelfBooks.collectAsState()
    val transfers by viewModel.downloadStatuses.collectAsState()
    val browseScreen: @Composable () -> Unit = {
        SearchScreen(
            sourceStatus = viewModel.sourceStatus.collectAsState().value,
            retrySource = viewModel::retrySource,
            retryPicks = viewModel::retryPicks,
            catalog = viewModel.catalog.collectAsState().value,
            shelf = shelf,
            transfers = transfers,
            activeTransfers = downloadingBookIds,
            goToShelf = { tab = StarTab.Shelf; viewModel.openShelf() },
            onBook = { readBook(it, null) },
            onClearHistory = viewModel::clearBookSearchHistory,
            inFront = screen == Screen.Search,
            results = searchResults,
            rankingResults = rankingResults,
            randomResults = randomResults,
            categories = DiscoveryCatalog.primaryCategories,
            romanceCategories = DiscoveryCatalog.romanceCategories,
            message = searchMessage,
            isSearching = isSearching,
            isLoadingRanking = isLoadingRanking,
            isLoadingRandom = isLoadingRandom,
            isRandomExhausted = isRandomExhausted,
            rankingMessage = rankingMessage,
            randomMessage = randomMessage,
            searchHistory = searchHistory,
            initialQuery = searchSeed,
            onBack = { viewModel.openShelf() },
            onSearch = { query -> viewModel.performSearch(query) },
            onRankingChanged = { period, category -> viewModel.refreshRanking(period, category) },
            onRandomBrowse = { category -> viewModel.refreshRandomBrowse(category) },
            onRestartRandomBrowse = { category -> viewModel.restartRandomBrowse(category) },
            onSearchModeChanged = { category -> viewModel.refreshRandomBrowse(category) },
            onCancelDiscoveryLoads = { viewModel.cancelDiscoveryLoads() },
            onOpenResult = { result -> viewModel.navigateToDetail(result) },
            onAddResultToShelf = { result -> viewModel.startDownloadToShelf(result, keepBrowsing = true) },
            experienceSwitch = {},
            bottomBar = {}
        )
    }

    RandomSplash(
        splashBitmap = splashBitmap,
        onSplashReady = onSplashReady
    ) {
        if (!LocalPreparingCamp.current) {
            LaunchedEffect(starPrefs) { warmDiscovery(appContext, starPrefs.scene) }
        }
        LovelyReaderTheme(theme = appTheme) {
        CampMotion(starPrefs) {
        if (backupBusy != null || pendingBackup != null) {
            BackupReview(backupBusy, backupPlan, pendingBackup?.drama, cancel = {
                pendingBackup = null
                backupPlan = null
            }) {
                val input = pendingBackup ?: return@BackupReview
                if (backupBusy != null) return@BackupReview
                backupBusy = "正在合并书架与观看记录…"
                videoScope.launch {
                    var booksSaved = false
                    try {
                        viewModel.restoreBackup(input.books)
                        booksSaved = true
                        input.drama?.let(dramaViewModel::restoreDramaBackup)
                        backupMessage = "已合并备份，本机阅读位置已保留"
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        backupMessage = when {
                            booksSaved -> "书架已合并，观看记录合并未完成，请重新导入备份"
                            e.message == "请等书籍下载完成后再合并" -> "请等书籍下载完成后再合并"
                            else -> "书架合并未完成，请检查剩余空间后重试"
                        }
                    } finally {
                        pendingBackup = null
                        backupPlan = null
                        backupBusy = null
                    }
                }
            }
        }
        updateAvailable?.takeIf { showUpdatePrompt && backupBusy == null && pendingBackup == null }?.let { manifest ->
            AlertDialog(
                onDismissRequest = { showUpdatePrompt = false },
                title = { Text("发现新版本 ${manifest.versionName}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(manifest.notes.ifBlank { "包含体验改进，可在设置中随时更新。" })
                        updateDownloadProgress?.let { progress ->
                            Text(
                                formatUpdateDownloadProgress(progress),
                                style = MaterialTheme.typography.bodyMedium,
                                color = appColors().roseDust
                            )
                            if (isUpdateDownloadActive(progress)) {
                                val fraction = progress.fraction?.takeIf { progress.phase != UpdateDownloadPhase.Connecting }
                                if (fraction != null) {
                                    androidx.compose.material3.LinearProgressIndicator(
                                        progress = { fraction }, modifier = Modifier.fillMaxWidth(),
                                        color = appColors().roseDust,
                                        trackColor = appColors().almond.copy(alpha = .65f)
                                    )
                                } else if (!LocalStill.current) {
                                    androidx.compose.material3.LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth(), color = appColors().roseDust,
                                        trackColor = appColors().almond.copy(alpha = .65f)
                                    )
                                }
                            }
                        }
                        updateMessage.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = appColors().cocoa.copy(alpha = .72f))
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        startUpdateDownload(manifest)
                    }, enabled = !isUpdateDownloadActive(updateDownloadProgress)) {
                        Text(if (updateDownloadProgress?.phase == UpdateDownloadPhase.Ready) "再次下载" else "立即更新")
                    }
                },
                dismissButton = {
                    OutlinedButton(onClick = { showUpdatePrompt = false }) { Text("稍后") }
                }
            )
        }
        val surface = when {
            dramaEntry != null || tab == StarTab.Shows && screen == Screen.Shelf -> Cinema
            screen == Screen.Shelf && tab != StarTab.Shelf -> NightSky
            screen is Screen.Reader && viewModel.readerPreferences().second -> Cinema
            else -> Rice
        }
        Column(modifier = Modifier.fillMaxSize().background(surface)) {
        BackHandler(
            enabled = dramaEntry == null &&
                screen !is Screen.Reader &&
                (readerBackDestination(screen) != null || shouldConsumeRootSystemBack(screen))
        ) {
            viewModel.navigateBack()
        }
        val layer = when (screen) {
            Screen.Search, Screen.Settings -> 1
            is Screen.Detail -> 2
            is Screen.Reader -> 3
            else -> 0
        }
        Box((if (shouldShowSharedAppChrome(screen)) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxSize())
            .campScene(dramaEntry ?: screen, layer, enabled = dramaEntry == null && screen !is Screen.Reader, fullPage=true)) {
        if (dramaEntry != null) {
            StarBars(true, Cinema)
            StarTheaterColors {
            DramaScreen(
                startPage = requireNotNull(dramaEntry),
                modifier = Modifier.safeDrawingPadding(),
                viewModel = dramaViewModel,
                rankingViewModel = rankingViewModel,
                onRankingSearch = { intent: RankingSearchIntent ->
                    // The canonical ranking identity never enters the source
                    // detail route; only its user-facing search title is
                    // handed to the existing drama search flow.
                    dramaViewModel.search(intent.displayTitle)
                },
                diagnosticsProvider = videoPageFetcher::diagnostics,
                onHomeBack = { dramaEntry = null }
            )
            }
        } else {
        // Keep this exact call-site for Search and Detail; branch-local calls recreate it.
        if (shouldComposeBrowseSurface(screen)) finderState.SaveableStateProvider("finder") { browseScreen() }
        when (val current = screen) {
        Screen.Shelf, Screen.AudioBooks -> hubState.SaveableStateProvider("library") {
            StarHub(
                tab = tab, select = { tab = it },
                library = viewModel, dramas = dramaViewModel,
                onDrama = { dramaEntry = it }, onRead = readBook
            )
        }

        Screen.Search -> Unit

        is Screen.Detail -> {
            val stored = shelf.firstOrNull { it.id == current.result.shelfKey || it.id == selectedDetail?.book?.id }
            BookDetailScreenWrapper(
            added = stored,
            transfer = stored?.let { transfers[it.id] },
            busy = stored?.id in downloadingBookIds,
            open = { stored?.let { readBook(it, null) } },
            result = current.result,
            detail = selectedDetail,
            onBack = viewModel::navigateBack,
            onAuthorClick = { author -> viewModel.openSearchFor(author) },
            onAddToShelf = {
                viewModel.startDownloadToShelf(current.result, stored ?: selectedDetail?.book, keepBrowsing = true)
            },
            loadDetail = { viewModel.loadDetail(current.result) },
            experienceSwitch = {},
            bottomBar = {}
            )
        }

        is Screen.Reader -> {
            val (initialFontSize, initialNightMode) = viewModel.readerPreferences()
            val initialLineSpacing = viewModel.readerLineSpacing()
            val position = remember(current.bookId) { viewModel.lastReadPositionFor(current.bookId) }
            ReaderScreen(
                requestedMark = requestedMark,
                existingMarks = viewModel.marks(current.bookId),
                onSaveMark = { viewModel.saveMark(current.bookId,it) },
                onRemoveMark = viewModel::removeMark,
                book = viewModel.bookById(current.bookId) ?: emptyBook(),
                chapterContent = readerChapter,
                isLoadingChapter = isLoadingChapter,
                chapterLoadAttempted = chapterLoadAttempted,
                initialFontSize = initialFontSize,
                initialLineSpacing = initialLineSpacing,
                initialNightMode = initialNightMode,
                initialScrollIndex = position?.lastReadIndex ?: 0,
                initialTextOffset = position?.textOffset,
                loadChapter = { viewModel.loadChapter(current.bookId) },
                onBack = viewModel::closeReader,
                onPositionChanged = { percent, index, offset ->
                    viewModel.updateProgress(current.bookId, percent, index, offset)
                },
                onFontSizeChanged = { size -> viewModel.updateReaderFontSize(size) },
                onLineSpacingChanged = { spacing -> viewModel.updateReaderLineSpacing(spacing) },
                onNightModeChanged = { night -> viewModel.updateReaderNightMode(night) },
                bottomBar = {}
            )
        }

        Screen.Settings -> SettingsScreen(
            notes = viewModel.notes(),
            sourceStatus = viewModel.sourceStatus.collectAsState().value,
            openFinder = { tab = StarTab.Shelf; viewModel.openSearch() },
            onBack = { viewModel.openShelf() },
            bottomBar = { StarBar(tab) { tab = it; viewModel.openShelf() } },
            currentTheme = appTheme,
            onThemeChanged = { viewModel.setAppTheme(it) },
            updateMessage = updateMessage,
            updateAvailable = updateAvailable,
            updateDownloadProgress = updateDownloadProgress,
            onCheckUpdate = {
                videoScope.launch {
                    updateAvailable = null
                    updateDownloadProgress = null
                    updateMessage = "正在检查更新…"
                    when (val result = appUpdater.check()) {
                        UpdateCheckResult.FeedNotConfigured -> updateMessage = "更新服务尚未发布，当前版本仍可正常使用"
                        UpdateCheckResult.UpToDate -> updateMessage = "已经是最新版本"
                        is UpdateCheckResult.Available -> {
                            updateAvailable = result.manifest
                            updateMessage = "发现新版本 ${result.manifest.versionName}"
                            showUpdatePrompt = true
                        }
                        is UpdateCheckResult.Failed -> updateMessage = result.message
                    }
                }
            },
            onInstallUpdate = ::startUpdateDownload,
            updateHistory = updateHistory,
            updateHistoryMessage = updateHistoryMessage,
            onExportBackup = { exportBackupLauncher.launch("lovely-camp-backup.json") },
            onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "text/plain")) },
            backupMessage = backupMessage,
            onLoadUpdateHistory = {
                videoScope.launch {
                    updateHistoryMessage = "正在读取版本记录…"
                    appUpdater.history().onSuccess {
                        updateHistory = it
                        updateHistoryMessage = if (it.isEmpty()) "暂时没有可展示的版本记录" else ""
                    }.onFailure {
                        updateHistoryMessage = "版本记录暂不可用"
                    }
                }
            },
        )
        }
        }
        }
        }
        }
        }
    }
}

internal val LocalPreparingCamp = androidx.compose.runtime.compositionLocalOf { false }

@Composable
private fun RandomSplash(
    splashBitmap: android.graphics.Bitmap?,
    onSplashReady: () -> Unit,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var prepare by remember { mutableStateOf(false) }
    var imageBitmap by remember(splashBitmap) { mutableStateOf(splashBitmap?.asImageBitmap()) }

    // Use the bitmap pre-decoded on the main thread before setContent when available;
    // fall back to decoding a random asset if the caller did not supply one.
    LaunchedEffect(splashBitmap) {
        if (imageBitmap == null && showSplash) {
            imageBitmap = withContext(Dispatchers.IO) {
                val files = context.assets.list("splash")?.filter {
                    it.endsWith(".png", ignoreCase = true) ||
                        it.endsWith(".jpg", ignoreCase = true) ||
                        it.endsWith(".jpeg", ignoreCase = true)
                } ?: emptyList()
                val path = files.randomOrNull()?.let { "splash/$it" }
                runCatching {
                    path?.let {
                        context.assets.open(it).use { stream ->
                            BitmapFactory.decodeStream(stream)?.asImageBitmap()
                        }
                    }
                }.getOrNull()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!showSplash) {
            onSplashReady()
            return@LaunchedEffect
        }
        val start = android.os.SystemClock.uptimeMillis()
        while (imageBitmap == null && android.os.SystemClock.uptimeMillis() - start < 3000) {
            delay(50)
        }
        // Give the launch image its first frame. Use the existing display interval
        // for layout work, without extending it or waiting for any provider.
        if (imageBitmap != null) {
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
            prepare = true
        }
        val elapsed = android.os.SystemClock.uptimeMillis() - start
        if (elapsed < 400) delay(400 - elapsed)
        showSplash = false
        onSplashReady()
    }

    if (prepare || !showSplash) {
        // The content keeps its identity on reveal. An unplaced subtree has no
        // pointer target, and the cover hides its accessibility nodes as well.
        Box(Modifier.fillMaxSize().layout { measurable, constraints ->
            val page = measurable.measure(constraints)
            layout(page.width, page.height) {
                if (!showSplash) page.placeRelative(0, 0)
            }
        }.then(if (showSplash) Modifier.clearAndSetSemantics {} else Modifier)) {
            CompositionLocalProvider(LocalPreparingCamp provides showSplash) { content() }
        }
    }
    if (showSplash) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
        ) {
            imageBitmap?.let { bitmap ->
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }
    }
}

@Composable
private fun BookDetailScreenWrapper(
    added: Book?, transfer: BookDownloadStatus?, busy: Boolean, open: () -> Unit,
    result: SearchResult,
    detail: BookDetail?,
    onBack: () -> Unit,
    onAuthorClick: (String) -> Unit,
    onAddToShelf: () -> Unit,
    loadDetail: suspend () -> Unit,
    experienceSwitch: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {}
) {
    LaunchedEffect(result.bookUrl) {
        loadDetail()
    }
    BookDetailScreen(
        added = added, transfer = transfer, busy = busy, open = open,
        result = result,
        detail = detail,
        onBack = onBack,
        onAddToShelf = onAddToShelf,
        onAuthorClick = onAuthorClick,
        experienceSwitch = experienceSwitch,
        bottomBar = bottomBar
    )
}

private fun emptyBook(): Book {
    return Book(
        id = "empty",
        title = "还没有选中的书",
        author = "老公的小书架",
        summary = "先去帮老婆找一本喜欢的故事吧。"
    )
}

// Android JSON exceptions can echo the entire private backup in their message.
internal fun backupReadFailure(cause: Exception): String = when {
    cause is java.io.IOException || cause is SecurityException ->
        "无法读取备份，请重新选择本机上的文件"
    cause.message == "备份格式版本不支持" -> "此版本无法读取这份备份，请检查应用版本"
    cause.message == "备份校验失败" -> "备份校验失败，请选择未经修改的原文件"
    cause.message == "备份中的书籍编号异常" -> "备份中的书籍编号异常，已取消导入"
    else -> "未导入，文件不完整或格式有误，请重新选择营地备份"
}
