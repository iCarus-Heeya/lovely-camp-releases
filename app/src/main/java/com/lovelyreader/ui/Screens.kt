package com.lovelyreader.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import com.lovelyreader.domain.AppTheme
import com.lovelyreader.domain.Book
import com.lovelyreader.domain.BookDetail
import com.lovelyreader.domain.ChapterContent
import com.lovelyreader.domain.RankingPeriod
import com.lovelyreader.domain.SearchResult
import com.lovelyreader.domain.SourceCapability
import com.lovelyreader.performance.PerformancePolicy
import com.lovelyreader.ui.reader.ReaderPreferences
import com.lovelyreader.ui.theme.appColors
import com.lovelyreader.ui.theme.bookshelfHeaderGradient
import com.lovelyreader.update.UpdateDownloadPhase
import com.lovelyreader.update.UpdateDownloadProgress
import com.lovelyreader.update.UpdateHistoryEntry
import com.lovelyreader.update.formatUpdateDownloadProgress
import com.lovelyreader.update.isUpdateDownloadActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookshelfScreen(
    books: List<Book>,
    progressFor: (String) -> Int,
    downloadStatuses: Map<String, BookDownloadStatus>,
    sortMode: ShelfSortMode,
    onSortModeChanged: (ShelfSortMode) -> Unit,
    onSearch: () -> Unit,
    onOpenBook: (Book) -> Unit,
    onDeleteBook: (Book) -> Unit,
    onSettings: () -> Unit,
    onPrototype: (() -> Unit)? = null,
    lastReaderBookId: String? = null,
    experienceSwitch: (@Composable () -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {}
) {
    val metrics = highFidelityPhoneMetrics()
    val shelfLayout = highFidelityShelfLayout()
    val currentBook = remember(books, lastReaderBookId) {
        lastReaderBookId?.let { id -> books.firstOrNull { it.id == id } }
            ?: books.maxByOrNull { progressFor(it.id) }
    }

    Scaffold(
        topBar = {},
        bottomBar = bottomBar,
        containerColor = Color.Transparent
    ) { padding ->
        InkWashBackground(Modifier.padding(padding).fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = metrics.pageHorizontalPaddingDp.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)
            ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HighFidelityHeader(
                        title = "书架",
                        onNotes = onSettings,
                        onMore = onPrototype,
                        verticalPadding = 6.dp
                    )
                    Spacer(Modifier.height(16.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(
                            start = metrics.shelfExperienceSwitchStartPaddingDp.dp,
                            bottom = 15.dp
                        ),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        experienceSwitch?.invoke()
                    }
                    HighFidelitySearchEntry(onClick = onSearch, modifier = Modifier.height(56.dp))
                    Spacer(Modifier.height(13.dp))

                    if (books.isEmpty()) {
                        SoftPanel {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "书架还空着",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "去找一本喜欢的故事，把这里慢慢装满。",
                                    color = appColors().cocoa.copy(alpha = 0.68f),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    } else {
                        currentBook?.let { book ->
                            HighFidelitySectionTitle("继续阅读")
                            val status = downloadStatuses[book.id]
                                ?: BookDownloadStatus(
                                    state = if (progressFor(book.id) >= 100) DownloadState.Ready else DownloadState.NotStarted,
                                    percent = progressFor(book.id)
                                )
                            SoftPanel(modifier = Modifier.clickable { onOpenBook(book) }, innerPadding = 10.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    BookCoverImage(
                                        url = book.coverUrl,
                                        title = book.title,
                                        author = book.author,
                                        modifier = Modifier
                                            .width(104.dp)
                                            .height(160.dp)
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            book.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            color = appColors().cocoa
                                        )
                                        Text(
                                            book.author.ifBlank { "未知作者" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = appColors().roseBeige
                                        )
                                        Text(
                                                "${shelfLayout.progressLabel} ${progressFor(book.id)}%",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = appColors().cocoa.copy(alpha = 0.7f)
                                        )
                                        if (status.state == DownloadState.Downloading) {
                                            Text(
                                                downloadStatusDetail(status),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = appColors().roseBeige,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = {
                                                if (status.state == DownloadState.Downloading) {
                                                    status.percent / 100f
                                                } else {
                                                    progressFor(book.id) / 100f
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(3.dp)),
                                            color = appColors().roseBeige,
                                            trackColor = appColors().almond
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Download,
                                                contentDescription = null,
                                                tint = appColors().roseDust,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                when (status.state) {
                                                    DownloadState.Ready -> shelfLayout.readyDownloadLabel
                                                    DownloadState.Downloading -> "正在下载"
                                                    DownloadState.Failed -> "下载失败 · 点击重试"
                                                    DownloadState.NotStarted -> "待下载 · 点击开始"
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = appColors().roseDust,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (books.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${shelfLayout.primarySortLabel}⌄",
                            modifier = Modifier
                                .clickable { onSortModeChanged(ShelfSortMode.Default) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (sortMode == ShelfSortMode.Default) appColors().roseDust else appColors().softGray,
                            fontWeight = if (sortMode == ShelfSortMode.Default) FontWeight.SemiBold else FontWeight.Normal
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(
                                ShelfSortMode.ByProgress to "进度",
                                ShelfSortMode.ByTitle to "书名"
                            ).forEach { (value, label) ->
                                Text(
                                    text = "$label ↕",
                                    modifier = Modifier
                                        .clickable { onSortModeChanged(value) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    color = if (sortMode == value) appColors().roseDust else appColors().softGray,
                                    fontWeight = if (sortMode == value) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            gridItems(books, key = { it.id }) { book ->
                val status = downloadStatuses[book.id]
                    ?: BookDownloadStatus(
                        state = if (progressFor(book.id) >= 100) DownloadState.Ready else DownloadState.NotStarted,
                        percent = progressFor(book.id)
                    )
                HighFidelityBookCard(
                    book = book,
                    progress = progressFor(book.id),
                    downloadStatus = status,
                    onClick = { onOpenBook(book) },
                    onDelete = { onDeleteBook(book) }
                )
            }
            repeat(highFidelityShelfPlaceholderSlots(books.size)) { slot ->
                item(key = "shelf-add-slot-$slot") {
                    HighFidelityEmptyBookSlot(onClick = onSearch)
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun ReaderScreen(
    requestedMark: StarMark? = null,
    existingMarks: List<com.lovelyreader.domain.Bookmark> = emptyList(),
    onSaveMark: (StarMark) -> Unit = {},
    onRemoveMark: (com.lovelyreader.domain.Bookmark) -> Unit = {},
    book: Book,
    chapterContent: ChapterContent?,
    isLoadingChapter: Boolean,
    chapterLoadAttempted: Boolean,
    initialFontSize: Int,
    initialLineSpacing: Int = 16,
    initialNightMode: Boolean,
    initialScrollIndex: Int,
    initialTextOffset: Int?,
    loadChapter: suspend () -> Unit,
    onBack: () -> Unit,
    onPositionChanged: (percent: Int, index: Int, offset: Int) -> Unit,
    onFontSizeChanged: (Int) -> Unit,
    onLineSpacingChanged: (Int) -> Unit = {},
    onNightModeChanged: (Boolean) -> Unit,
    progressLabelOverride: String? = null,
    bottomBar: @Composable () -> Unit = {}
) {
    val normalizedInitialPreferences = remember(book.id) {
        ReaderPreferences(
            fontSize = initialFontSize,
            lineSpacing = initialLineSpacing,
            nightMode = initialNightMode
        ).normalized()
    }
    var fontSize by remember { mutableStateOf(normalizedInitialPreferences.fontSize) }
    var lineSpacing by remember { mutableStateOf(normalizedInitialPreferences.lineSpacing) }
    var nightMode by remember { mutableStateOf(normalizedInitialPreferences.nightMode) }
    val loadingText = remember(book.id) { WarmPhrases.readerLoading.random() }
    val failedText = remember(book.id) { WarmPhrases.readerFailed.random() }
    val pageColor = if (nightMode) {
        Color(0xFF2A2420)
    } else {
        appColors().paper
    }
    // 正文阅读文字固定使用暖棕墨色，避免被主题色影响可读性
    val readerTextColor = if (nightMode) {
        Color(0xFFF5E9DD)
    } else {
        Color(0xFF46342F)
    }
    val readerChrome = if (nightMode) {
        Color(0xFF211C19)
    } else {
        appColors().cream
    }
    StarBars(nightMode,readerChrome)
    val readerScope = rememberCoroutineScope()
    val activityView = LocalView.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var find by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var jumpBack by remember(book.id) { mutableStateOf<ReadingOrigin?>(null) }
    var timer by remember { mutableStateOf(0) }
    var timerPanel by remember { mutableStateOf(false) }
    var markers by remember(book.id) { mutableStateOf(existingMarks) }
    var savedIndex by remember(book.id) { mutableStateOf(initialScrollIndex) }
    val textLayouts = remember(book.id) { mutableMapOf<Int,androidx.compose.ui.text.TextLayoutResult>() }
    DisposableEffect(activityView) {
        val listener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused -> if (!focused) timer=0 }
        activityView.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose { if (activityView.viewTreeObserver.isAlive) activityView.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
    }


    var currentProgress by remember { mutableStateOf(0f) }
    var previewProgress by remember(book.id) { mutableStateOf<Float?>(null) }
    var showReaderChrome by remember { mutableStateOf(true) }
    var showReaderBottomMenu by remember { mutableStateOf(false) }
    var showCatalog by remember { mutableStateOf(false) }

    val quiet = LocalStill.current
    val journal = LocalStars.current
    LaunchedEffect(book.id) {
        loadChapter()
    }
    LaunchedEffect(fontSize, lineSpacing, nightMode) {
        onFontSizeChanged(fontSize)
        onLineSpacingChanged(lineSpacing)
        onNightModeChanged(nightMode)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().background(readerChrome).safeDrawingPadding(),
        topBar = {},
        bottomBar = {},
        containerColor = readerChrome
    ) { contentPadding ->
        Box(
            Modifier
                .fillMaxSize().background(readerChrome)
                // The reader draws its own chrome insets so that paginated
                // text stays below the overlaid toolbar and bottom menu.
                // Consume Scaffold's padding to keep that deliberate layout
                // from triggering the unused-content-padding lint check.
                .consumeWindowInsets(contentPadding)
        ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(if (nightMode) readerChrome else Color.Transparent)
        ) {
            val density = LocalDensity.current
            val compactReader = density.fontScale > 1.12f || maxWidth < 350.dp
            // Keep paginated text out of the overlaid reader chrome. Without
            // these insets the first/last lines bleed through the toolbar and
            // bottom menu, unlike the high-fidelity reader concept.
            val readerLayout = highFidelityBookLayout(BookPage.Reader)
            val startPadding = readerLayout.readerTextStartPaddingDp.dp
            val endPadding = readerLayout.readerTextEndPaddingDp.dp
            val topPadding = readerLayout.readerContentTopInsetDp.dp
            val bottomPadding = readerContentBottomInsetDp(
                baseInsetDp = readerLayout.readerContentBottomInsetDp,
                showBottomMenu = showReaderBottomMenu
            ).dp
            val pageWidthPx = with(density) { (maxWidth - startPadding - endPadding).roundToPx() }
            val pageHeightPx = with(density) { (maxHeight - topPadding - bottomPadding).roundToPx() }
            val textStyle = TextStyle(
                fontSize = fontSize.sp,
                lineHeight = (fontSize + lineSpacing).sp,
                textIndent = TextIndent(firstLine = fontSize.sp)
            )
            val textMeasurer = rememberTextMeasurer()
            val haptic = LocalHapticFeedback.current
            // 未加载时正文区域保持空白，禁止加载/失败文案进入正文分页
            val rawText = chapterContent?.content ?: ""
            // Keep the currently rendered pages while the new font layout is
            // measured. Clearing this state on every font click made the
            // reader flash blank and recreated the pager from its old start
            // index, which looked like the whole book had reloaded.
            val viewport = ReaderViewport(pageWidthPx, pageHeightPx, density.density, density.fontScale)
            var hasRestoredPosition by remember(book.id, viewport) {
                mutableStateOf(false)
            }
            var pages by remember(rawText, viewport) {
                mutableStateOf(listOf<String>())
            }
            var chapters by remember(rawText, viewport) {
                mutableStateOf(listOf<ReaderChapter>())
            }
            var pageLayoutGeneration by remember(book.id) { mutableStateOf(0) }
            var layoutReady by remember(book.id, viewport) { mutableStateOf(false) }
            var starts by remember(rawText, viewport) { mutableStateOf(IntArray(0)) }
            var pendingAnchor by remember(book.id) { mutableStateOf<Int?>(null) }
            var pendingFontProgress by remember(book.id) { mutableStateOf<Float?>(null) }
            // Do not draw the previous page cuts with larger glyphs while measuring.
            var displayStyle by remember(book.id) { mutableStateOf(textStyle) }
            var exactOffset by remember(book.id) { mutableStateOf(initialTextOffset) }
            var partialChars by remember(book.id) { mutableStateOf(0) }
            LaunchedEffect(rawText, fontSize, lineSpacing, viewport) {
                if (rawText.isBlank() || pageWidthPx <= 0 || pageHeightPx <= 0) return@LaunchedEffect
                val cacheKey = PageCacheKey(book.id, rawText.hashCode(), fontSize, lineSpacing, viewport)
                val cached = readerPageCache[cacheKey]
                if (cached != null && cached.pages.isNotEmpty() && rawText.isNotBlank()) {
                    displayStyle = textStyle
                    starts = cached.starts
                    pages = cached.pages
                    chapters = cached.chapters
                    layoutReady = true
                    pageLayoutGeneration++
                    return@LaunchedEffect
                }
                val anchor = pendingAnchor
                val stream = (pages.isEmpty() && requestedMark == null) || anchor != null
                var firstBatch = true
                layoutReady = false
                val result = withContext(Dispatchers.Default) {
                    paginateReaderText(rawText, textStyle, textMeasurer, pageWidthPx, pageHeightPx,
                        includeFrontMatter = LOCAL_TXT in book.sourceIds,
                        previewFrom = if (stream) savedIndex.coerceAtLeast(0) else null,
                        resumeOffset = anchor ?: exactOffset) { partial ->
                        val chars = partial.starts.last() + partial.pages.last().length
                        withContext(Dispatchers.Main.immediate) {
                            displayStyle = textStyle
                            if (firstBatch && anchor != null) pageLayoutGeneration++
                            firstBatch = false
                            starts = partial.starts
                            pages = partial.pages
                            chapters = partial.chapters
                            partialChars = chars
                        }
                    }
                }
                displayStyle = textStyle
                starts = result.starts
                pages = result.pages
                chapters = result.chapters
                layoutReady = true
                if (result.pages.isNotEmpty()) {
                    if (readerPageCache.size >= PerformancePolicy.readerPageCacheLimit) {
                        readerPageCache.remove(readerPageCache.keys.first())
                    }
                    readerPageCache[cacheKey] = result
                    pageLayoutGeneration++
                }
            }
            val pagerState = if (pages.isNotEmpty()) {
                // A saved numeric page from a different viewport must not override the text anchor.
                key(book.id, viewport) {
                    rememberPagerState(
                        initialPage = pageAtOffset(starts,exactOffset,savedIndex),
                        pageCount = { pages.size }
                    )
                }
            } else {
                null
            }

            // Pagination necessarily changes page boundaries when the font
            // changes. Capture the current logical progress before starting
            // that work, then map it to the new page count when the result is
            // ready. This keeps the reader at the same part of the book.
            fun requestFontSize(nextSize: Int) {
                val next = nextSize.coerceIn(14, 24)
                if (next != fontSize) {
                    pendingAnchor = if (pagerState?.currentPage == savedIndex && exactOffset != null) exactOffset
                        else starts.getOrNull(pagerState?.currentPage ?: -1)
                    pendingFontProgress = currentProgress
                    fontSize = next
                }
            }

            fun requestLineSpacing(nextSpacing: Int) {
                val next = nextSpacing.coerceIn(12, 32)
                if (next != lineSpacing) {
                    pendingAnchor = if (pagerState?.currentPage == savedIndex && exactOffset != null) exactOffset
                        else starts.getOrNull(pagerState?.currentPage ?: -1)
                    pendingFontProgress = currentProgress
                    lineSpacing = next
                }
            }

            fun toggleReaderChrome() {
                val nextState = readerChromeStateAfterCenterTap(
                    ReaderChromeState(
                        showChrome = showReaderChrome,
                        showBottomMenu = showReaderBottomMenu
                    )
                )
                previewProgress = null
                showReaderChrome = nextState.showChrome
                showReaderBottomMenu = nextState.showBottomMenu
            }

            fun saveCurrentPosition() {
                if (pages.isEmpty() || pagerState == null || !hasRestoredPosition) return
                val page = pagerState.currentPage.coerceIn(0,pages.lastIndex)
                if (pendingFontProgress != null) return
                val start = starts.getOrNull(page) ?: return
                val position = if (requestedMark == null && page == pageAtOffset(starts,exactOffset,savedIndex))
                    exactOffset ?: start else start
                if (layoutReady) {
                    val label = chapters.getOrNull(readingChapterIndex(chapters, page))?.title
                    journal.rememberChapter(book.id, page, position, label?.takeUnless { it == book.title })
                }
                if (page == savedIndex && position == exactOffset && requestedMark == null &&
                    !(layoutReady && partialChars>0)) return
                savedIndex = page
                exactOffset = position
                val percent = if (layoutReady) readerPercent(page,pages.size)
                    else (100.0 * start / rawText.length.coerceAtLeast(1))
                        .roundToInt().coerceIn(0,99)
                if (layoutReady) partialChars = 0
                onPositionChanged(percent, page, position)
            }

            val navigateBack = {
                saveCurrentPosition()
                onBack()
            }
            BackHandler {
                when {
                    showCatalog -> showCatalog = false
                    previewProgress != null -> previewProgress = null
                    showReaderBottomMenu -> showReaderBottomMenu = false
                    timer > 0 -> timer = 0
                    else -> navigateBack()
                }
            }

            if (pagerState != null) {
                LaunchedEffect(pages.size, book.id, layoutReady) {
                    if (pagerState.currentPage >= pages.size) {
                        pagerState.scrollToPage(pages.size - 1)
                    }
                    snapshotFlow { pagerState.currentPage to pagerState.currentPageOffsetFraction }
                        .collect { (page, offset) ->
                            currentProgress = if (!layoutReady) {
                                (partialChars.toFloat() / rawText.length.coerceAtLeast(1) * page / pages.size).coerceIn(0f,.99f)
                            } else if (pages.size <= 1) {
                                0f
                            } else {
                                (((page + offset).coerceIn(0f, pages.size.toFloat() - 1f)) / (pages.size - 1)).coerceIn(0f, 1f)
                            }
                        }
                }

                LaunchedEffect(pagerState, pages.size, book.id, layoutReady) {
                    snapshotFlow { pagerState.isScrollInProgress }
                        .collectLatest { scrolling ->
                            if (!scrolling) {
                                delay(200)
                                if (previewProgress == null) saveCurrentPosition()
                            }
                        }
                }

                LaunchedEffect(pageLayoutGeneration, book.id) {
                    if (pages.isEmpty()) return@LaunchedEffect
                    val pendingProgress = pendingFontProgress
                    // The first streamed batch already includes the requested location.
                    // Restore it before allowing a settled pager to persist its numeric index.
                    if (pendingProgress != null) {
                        val approximate = readerPageForProgress(pendingProgress, pages.size)
                        val target = pageAtOffset(starts,pendingAnchor,approximate)
                        if (pagerState.currentPage != target) pagerState.scrollToPage(target)
                        exactOffset = pendingAnchor
                        pendingAnchor = null
                        pendingFontProgress = null
                        hasRestoredPosition = true
                        saveCurrentPosition()
                        currentProgress = if (!layoutReady) pendingProgress else if (pages.size <= 1) {
                            0f
                        } else {
                            (target.toFloat() / (pages.size - 1)).coerceIn(0f, 1f)
                        }
                    } else if (!hasRestoredPosition && chapterContent != null) {
                        val target = requestedMark?.let {
                            withContext(Dispatchers.Default) { markDestination(it,pages) }
                        } ?: pageAtOffset(starts,exactOffset,savedIndex)
                        if (pagerState.currentPage != target) {
                            pagerState.scrollToPage(target)
                        }
                        currentProgress = if (pages.size <= 1) {
                            0f
                        } else {
                            (target.toFloat() / (pages.size - 1)).coerceIn(0f, 1f)
                        }
                        hasRestoredPosition = true
                        if (requestedMark != null) saveCurrentPosition()
                    }
                }
            }

            if (pagerState != null) {
                // An automatic animation also changes currentPage and isScrollInProgress.
                // Keying the effect to those two values would cancel its own page turn.
                val endPage by rememberUpdatedState(pages.lastIndex)
                val fullyLoaded by rememberUpdatedState(layoutReady)
                LaunchedEffect(timer, pagerState, quiet) {
                    while (timer > 0) {
                        delay(timer * 1000L)
                        when {
                            !activityView.hasWindowFocus() -> timer = 0
                            pagerState.isScrollInProgress -> continue
                            pagerState.currentPage < endPage ->
                                pagerState.goTo(pagerState.currentPage + 1, quiet)
                            fullyLoaded -> timer = 0
                        }
                    }
                }
                // A separate overlay would steal the pager's horizontal gesture stream.
                val gestures = Modifier.pointerInput(pages,showReaderChrome,showReaderBottomMenu,startPadding,topPadding) {
                        detectTapGestures(onPress = { if (timer>0) timer=0 },
                            onLongPress = { point ->
                                if (showReaderBottomMenu) return@detectTapGestures
                                val current = pagerState.currentPage
                                val text = pages.getOrNull(current) ?: return@detectTapGestures
                                val at = textLayouts[current]?.getOffsetForPosition(
                                    point - androidx.compose.ui.geometry.Offset(startPadding.toPx(),topPadding.toPx())
                                )?.coerceIn(0,text.length) ?: 0
                                val line = text.substring(0,at).substringAfterLast('\n')+text.substring(at).substringBefore('\n')
                                val quote = line.trim().ifBlank { text.trim() }.take(180)
                                val mark = StarMark(current,quote,quote.take(24))
                                if (markers.none { it.label == mark.label() }) {
                                    onSaveMark(mark)
                                    markers = markers + com.lovelyreader.domain.Bookmark(book.id, chapterContent?.url.orEmpty(), mark.label())
                                }
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                ctx.tip("摘录已放入足迹")
                            }) { offset ->
                            val width = size.width
                            when {
                                showReaderBottomMenu -> toggleReaderChrome()
                                offset.x < width * 0.33f -> {
                                    val target = (pagerState.currentPage - 1).coerceAtLeast(0)
                                    if (target != pagerState.currentPage) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        readerScope.launch { pagerState.goTo(target, quiet) }
                                    }
                                }
                                offset.x > width * 0.67f -> {
                                    val target = (pagerState.currentPage + 1).coerceAtMost(pages.size - 1)
                                    if (target != pagerState.currentPage) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        readerScope.launch { pagerState.goTo(target, quiet) }
                                    }
                                }
                                else -> {
                                    toggleReaderChrome()
                                }
                            }
                        }
                    }
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !showReaderBottomMenu,
                    modifier = Modifier.fillMaxSize().then(gestures),
                    beyondViewportPageCount = 1
                ) { page ->
                    Box(modifier = Modifier.fillMaxSize().drawWithContent {
                        drawContent()
                        if (!quiet) {
                            // Only invalidate drawing while dragging. The text remains typeset once.
                            val offset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                .coerceIn(-1f, 1f)
                            val intensity = kotlin.math.sin(offset.absoluteValue * kotlin.math.PI).toFloat().coerceAtLeast(0f)
                            if (intensity > .001f) {
                                val edge = (7.dp.toPx() + size.width * .16f * intensity)
                                // The paper edge catches light at the fold, then relaxes on release.
                                val edgeX = if (offset >= 0) size.width - .5.dp.toPx() else .5.dp.toPx()
                                drawLine((if(offset>=0) Color.White else Color.Black)
                                    .copy((if(nightMode) .12f else .36f)*intensity),
                                    androidx.compose.ui.geometry.Offset(edgeX,0f),androidx.compose.ui.geometry.Offset(edgeX,size.height),1.dp.toPx())
                                val shadow = Color.Black.copy(alpha = .20f * intensity)
                                val glint = Color.White.copy(alpha = (if (nightMode) .035f else .24f) * intensity)
                                if (offset >= 0) drawRect(Brush.horizontalGradient(
                                    0f to Color.Transparent, .72f to shadow, 1f to glint,
                                    startX = size.width-edge, endX=size.width))
                                else drawRect(Brush.horizontalGradient(
                                    0f to shadow, .54f to glint, 1f to Color.Transparent, endX=edge))
                            }
                        }
                    }) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    if (nightMode) pageColor else pageColor.copy(alpha = 0.82f)
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = startPadding, end = endPadding, top = topPadding, bottom = bottomPadding)
                        ) {
                            key(pages.getOrElse(page) { "" }) {
                                DisposableEffect(page) { onDispose { textLayouts.remove(page) } }
                                if (page == 0 && LOCAL_TXT in book.sourceIds && book.title.length <= 22 &&
                                    query.isBlank() && pages[page].lines().filter(String::isNotBlank) == listOf(book.title,"作者：${book.author}")) {
                                    ChapterOpener("作者：${book.author}", book.title, readerTextColor)
                                } else if (query.isBlank() && pages[page].length < 64 && chapters.any { it.startPageIndex == page && it.title == pages[page] }) {
                                    ChapterOpener(book.title,pages[page],readerTextColor)
                                } else Text(
                                    text = pageHighlights(pages[page],query),
                                    onTextLayout = { textLayouts[page]=it },
                                    style = displayStyle.copy(color = readerTextColor)
                                )
                            }
                        }
                    }
                }
            }

            fun visitPage(target: Int) {
                if (pagerState == null || target !in pages.indices) return
                val current = pagerState.currentPage
                jumpBack = readingOrigin(jumpBack, current, target, starts, exactOffset.takeIf { current == savedIndex })
                timer = 0
                previewProgress = null
                showReaderBottomMenu = false
                showReaderChrome = false
                readerScope.launch { pagerState.scrollToPage(target); saveCurrentPosition() }
            }

            if (pagerState != null) {
                if (find) FindPassage(pages,query,nightMode,{find=false}) { target, phrase ->
                    find=false
                    query=phrase
                    visitPage(target)
                }
                if (timerPanel) PageTimer(nightMode,{timerPanel=false}) { seconds ->
                    timerPanel=false
                    timer=seconds
                    showReaderChrome=false
                    showReaderBottomMenu=false
                }
                val page=pagerState.currentPage
                if (!showReaderBottomMenu) Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(readerChrome.copy(.9f))
                        .drawWithContent {
                            drawContent()
                            if (layoutReady) drawLine((if(nightMode) Gold else Jade).copy(.78f), androidx.compose.ui.geometry.Offset.Zero,
                                androidx.compose.ui.geometry.Offset(size.width * currentProgress.coerceIn(0f,1f),0f),1.5.dp.toPx())
                        }.padding(horizontal=18.dp,vertical=3.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Word(chapters.getOrNull(readingChapterIndex(chapters,page))?.title ?: book.title,12,readerTextColor.copy(.68f),Modifier.weight(1f))
                    val origin = jumpBack?.page(starts)
                    if (origin != null) {
                        Word("回到第 ${origin+1} 页", 13, readerTextColor, Modifier.campClick {
                            readerScope.launch { pagerState.scrollToPage(origin.coerceIn(pages.indices)); saveCurrentPosition() }
                            query = ""
                            jumpBack = null
                        }.padding(8.dp))
                        IconButton(onClick = { jumpBack = null; query = "" }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Outlined.Close, "留在此处", modifier = Modifier.size(17.dp), tint = readerTextColor)
                        }
                    }
                    else if(timer>0) Word("停止自动翻页",13,readerTextColor,Modifier.campClick {timer=0}.padding(8.dp))
                    else Word(if (layoutReady) "${page+1} / ${pages.size}" else "第 ${page+1} 页 · 排版中",12,readerTextColor.copy(.67f))
                }
            }

            AnimatedVisibility(
                visible = showReaderChrome,
                modifier = Modifier.align(Alignment.TopCenter),
                enter = if (quiet) androidx.compose.animation.EnterTransition.None else
                    fadeIn(androidx.compose.animation.core.tween(100)) +
                        slideInVertically(androidx.compose.animation.core.tween(240,easing=CampEase)) { -it },
                exit = if (quiet) androidx.compose.animation.ExitTransition.None else
                    fadeOut(androidx.compose.animation.core.tween(135)) +
                        slideOutVertically(androidx.compose.animation.core.tween(165)) { -it }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(readerChrome)
                        .padding(horizontal = 4.dp, vertical = 0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = navigateBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = readerTextColor)
                    }
                    Word(book.title,17,readerTextColor,Modifier.weight(1f),bold=true)
                    if (pagerState!=null) {
                        val page = pagerState.currentPage
                        val existing = markers.firstOrNull {
                            val m = StarMark.read(it)
                            m?.page == page && m.quote.isBlank()
                        }
                        IconButton(enabled=layoutReady,onClick={ find=true }) {
                            Icon(Icons.Outlined.Search,"查找原文",tint=readerTextColor)
                        }
                        if (!showReaderBottomMenu) IconButton(onClick={timerPanel=true}) {
                            Icon(Icons.Outlined.Timer,"自动翻页",tint=readerTextColor)
                        }
                        IconButton(onClick={
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if(existing!=null) { onRemoveMark(existing); markers=markers-existing }
                            else {
                                val mark=StarMark(page,"",pages[page].trim().take(24))
                                onSaveMark(mark)
                                markers=markers+com.lovelyreader.domain.Bookmark(book.id,chapterContent?.url.orEmpty(),mark.label())
                            }
                        }) {
                            Icon(if(existing!=null) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                                if(existing!=null)"移除书签" else "添加书签",Modifier.campScene(existing!=null, animateInitial=false),
                                tint=if(existing!=null) (if(nightMode) Gold else Jade) else readerTextColor)
                        }
                    }
                    if (!showReaderBottomMenu && pagerState!=null) TextButton(enabled=layoutReady, onClick = {
                        showReaderBottomMenu = true
                        previewProgress = pageFraction(pagerState.currentPage,pages.size)
                    },
                        contentPadding=androidx.compose.foundation.layout.PaddingValues(horizontal=4.dp)) {
                        val label = when {
                            !layoutReady -> "排版中"
                            progressLabelOverride!=null -> progressLabelOverride
                            compactReader -> "${readerPercent(pagerState.currentPage,pages.size)}%"
                            else -> String.format(Locale.US, "%.1f%%", currentProgress * 100f)
                        }
                        Text(label,color=readerTextColor,style=MaterialTheme.typography.labelMedium,maxLines=1)
                    }
                }
            }

            AnimatedVisibility(
                visible = showReaderChrome && showReaderBottomMenu,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = if (quiet) androidx.compose.animation.EnterTransition.None else
                    fadeIn(androidx.compose.animation.core.tween(100)) +
                        slideInVertically(androidx.compose.animation.core.tween(240,easing=CampEase)) { it },
                exit = if (quiet) androidx.compose.animation.ExitTransition.None else
                    fadeOut(androidx.compose.animation.core.tween(135)) +
                        slideOutVertically(androidx.compose.animation.core.tween(165)) { it }
            ) {
                if (pagerState != null) ReaderControls(
                    dark = nightMode, title = book.title, pages = pages, chapters = chapters,
                    current = pagerState.currentPage.coerceIn(pages.indices), ready = layoutReady,
                    percent = currentProgress, draft = previewProgress, preview = { previewProgress = it },
                    commit = ::visitPage, font = fontSize, line = lineSpacing, theme = { nightMode = !nightMode },
                    size = ::requestFontSize, spacing = ::requestLineSpacing, catalog = { showCatalog = true },
                    timer = { timerPanel = true }
                )
            }

            if (showCatalog && pagerState!=null) {
                ReaderCatalogue(book.title,chapters,pagerState.currentPage,layoutReady,nightMode,
                    close={showCatalog=false}, jump=::visitPage)
            }

            val failed = pages.isEmpty() && chapterContent == null && chapterLoadAttempted
            var opened by remember(book.id) { mutableStateOf(false) }
            val entering = !quiet && !failed && !opened
            // 分页完成前持续显示加载/失败覆盖层，避免露出空白正文
            if (pages.isEmpty()) {
                if (chapterContent == null && chapterLoadAttempted) {
                    ReaderEntry(
                        book = book,
                        message = failedText,
                        onBack = navigateBack,
                        onRetry = { readerScope.launch { loadChapter() } },
                        readerBackground = pageColor,
                        readerTextColor = readerTextColor,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    ReaderEntry(
                        book = book,
                        message = loadingText, reserveJacket=entering,
                        onBack = navigateBack,
                        readerBackground = pageColor,
                        readerTextColor = readerTextColor,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            if (entering) ReaderReveal(book, pageColor, ready=pages.isNotEmpty()) { opened=true }
        }
        }
    }
}

fun ordinarySettingsSectionLabels(): List<String> = listOf("阅读外观", "应用更新", "来源管理")

@Composable
private fun SyncSettingsPanel(
    configured: Boolean,
    message: String,
    defaultToken: String,
    defaultGistId: String,
    onSaveCredentials: (String, String) -> Unit,
    onClearMessage: () -> Unit,
    onClearAuth: () -> Unit
) {
    var token by remember(defaultToken) { mutableStateOf(defaultToken) }
    var gistId by remember(defaultGistId) { mutableStateOf(defaultGistId) }

    LaunchedEffect(message) {
        if (message.isNotBlank()) {
            kotlinx.coroutines.delay(2500)
            onClearMessage()
        }
    }

    SoftPanel {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("阅读记录同步", fontWeight = FontWeight.SemiBold)
            Text(
                if (configured) "已配置 GitHub Gist，自动记录阅读事件" else "需先填写 GitHub Token 和 Gist ID",
                color = appColors().cocoa.copy(alpha = 0.7f)
            )
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text("GitHub Token") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = MaterialTheme.shapes.large
            )
            OutlinedTextField(
                value = gistId,
                onValueChange = { gistId = it },
                label = { Text("Gist ID") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = MaterialTheme.shapes.large
            )
            Button(
                onClick = { onSaveCredentials(token, gistId) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = appColors().roseBeige),
                shape = MaterialTheme.shapes.large
            ) {
                Text("保存同步凭证")
            }
            if (configured) {
                OutlinedButton(
                    onClick = onClearAuth,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("清除凭证")
                }
            }
            if (message.isNotBlank()) {
                Text(
                    message,
                    color = if (configured) appColors().sage else appColors().roseBeige,
                    fontSize = 13.sp
                )
            }
            Text(
                "自动记录：打开书、阅读进度、搜索、加入书架、删除书、添加书签。不上报 IMEI 或阅读内容。",
                color = appColors().cocoa.copy(alpha = 0.6f),
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun BookCard(
    book: Book,
    progress: Int,
    downloadStatus: BookDownloadStatus,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val statusText = when (downloadStatus.state) {
        DownloadState.NotStarted -> "待下载"
        DownloadState.Downloading -> downloadStatus.message.ifBlank { "下载 ${downloadStatus.percent}%" }
        DownloadState.Ready -> "可阅读"
        DownloadState.Failed -> downloadStatus.message.ifBlank { "点书重试" }
    }
    val statusColor = when (downloadStatus.state) {
        DownloadState.Ready -> appColors().sage
        DownloadState.Failed -> appColors().roseBeige
        else -> appColors().cocoa.copy(alpha = 0.68f)
    }
    val progressFraction = if (downloadStatus.state == DownloadState.Downloading) {
        downloadStatus.percent / 100f
    } else {
        progress / 100f
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = appColors().warmWhite),
        shape = MaterialTheme.shapes.medium,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp, pressedElevation = 8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.62f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable { onClick() }
        ) {
            BookCoverImage(
                url = book.coverUrl,
                title = book.title,
                author = book.author,
                modifier = Modifier.fillMaxSize()
            )

            Surface(
                color = statusColor.copy(alpha = 0.18f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            Surface(
                onClick = onDelete,
                shape = RoundedCornerShape(10.dp),
                color = appColors().almond.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(26.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "删除",
                        tint = appColors().cocoa.copy(alpha = 0.6f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            val colors = appColors()
            val progressGradient = remember(colors.mistPink, colors.roseBeige) {
                Brush.horizontalGradient(listOf(colors.mistPink, colors.roseBeige))
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(appColors().almond)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction)
                        .background(progressGradient)
                )
            }
        }
    }
}

/** Card geometry used by the bookshelf concept: cover first, metadata below. */
@Composable
private fun HighFidelityBookCard(
    book: Book,
    progress: Int,
    downloadStatus: BookDownloadStatus,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val statusText = when (downloadStatus.state) {
        DownloadState.NotStarted -> "待下载"
        DownloadState.Downloading -> "下载 ${downloadStatus.percent}%"
        DownloadState.Ready -> "可阅读"
        DownloadState.Failed -> "需重试"
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = appColors().warmWhite.copy(alpha = .84f)),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, appColors().lineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(.68f)) {
                BookCoverImage(
                    url = book.coverUrl,
                    title = book.title,
                    author = book.author,
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(onClick = onDelete, modifier = Modifier.align(Alignment.TopEnd).size(34.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = "删除", tint = Color.White.copy(alpha = .9f))
                }
            }
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    book.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = highFidelityShelfBookTitleSizeSp().sp,
                        lineHeight = 18.sp
                    ),
                    fontWeight = FontWeight.SemiBold,
                    minLines = highFidelityShelfBookTitleMaxLines(),
                    maxLines = highFidelityShelfBookTitleMaxLines(),
                    overflow = TextOverflow.Ellipsis
                )
                Text("${progress}% · $statusText", style = MaterialTheme.typography.bodySmall, color = if (downloadStatus.state == DownloadState.Ready) appColors().roseDust else appColors().softGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                LinearProgressIndicator(
                    progress = { (if (downloadStatus.state == DownloadState.Downloading) downloadStatus.percent else progress).coerceIn(0, 100) / 100f },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = appColors().roseDust,
                    trackColor = appColors().almond.copy(alpha = .55f)
                )
            }
        }
    }
}

/** Empty add-book cell used to preserve the airy three-column bookshelf rhythm. */
@Composable
private fun HighFidelityEmptyBookSlot(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(.68f)
            .clip(RoundedCornerShape(14.dp))
            .border(
                width = 1.dp,
                color = appColors().almond.copy(alpha = 0.9f),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "+",
            color = appColors().roseBeige,
            fontSize = 48.sp,
            fontWeight = FontWeight.Light
        )
    }
}

private fun downloadStatusDetail(status: BookDownloadStatus): String {
    val progress = "下载 ${status.percent}%"
    val transfer = if (status.totalBytes > 0L) {
        "${formatDownloadBytes(status.downloadedBytes)}/${formatDownloadBytes(status.totalBytes)}"
    } else {
        status.downloadedChapters.takeIf { it > 0 && status.totalChapters > 0 }
            ?.let { "$it/${status.totalChapters} 章" }
    }
    val speed = status.speedBytesPerSecond.takeIf { it > 0L }?.let { "${formatDownloadBytes(it)}/秒" }
    val eta = status.etaSeconds?.takeIf { it >= 0L }?.let { "剩余约 ${it} 秒" }
    return listOf(progress, transfer, speed, eta).filterNotNull().joinToString(" · ")
}

private fun formatDownloadBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    if (bytes < 1024L * 1024L) return "${bytes / 1024L} KB"
    return "${bytes / (1024L * 1024L)} MB"
}

internal fun normalizedAuthorSearchQuery(author: String): String = author.trim()

/** Negative capability copy is informational, not a user action. */
internal fun shouldShowOfflineCapabilityPanel(label: String?): Boolean {
    val value = label?.trim().orEmpty()
    if (value.isBlank()) return false
    return listOf("暂不支持", "暂不可", "不支持", "不可").none(value::contains)
}

private val chapterTitlePattern = Regex(
    """^[\s　]*(?:第\s*[一二三四五六七八九十百千万零\d]+\s*(?:章|节|卷|集|回)[\s　:：]?\s*[^\n]*)$|^\s*(?:Chapter|CHAPTER)\s+\d+[\s　:：]?\s*[^\n]*$|^\s*\d+[\.．、\s][\s　]*[^\n]{0,40}$|^\s*[一二三四五六七八九十百千万零]+[\.．、\s][\s　]*[^\n]{0,40}$""",
    RegexOption.MULTILINE
)

internal fun splitIntoChapters(text: String, includeFrontMatter: Boolean = false): List<Pair<String, String>> =
    chapterSequence(text, includeFrontMatter).toList()

/** Only two headings are needed to prove that the original chapter rule applies.
 * Keep one matcher alive and emit each chapter at its closing boundary, so the
 * first screen can be laid out before scanning the rest of a long novel. */
private fun chapterSequence(text: String, includeFrontMatter: Boolean) = sequence {
    val matcher = chapterTitlePattern.toPattern().matcher(text)
    if (!matcher.find()) {
        yield("" to text)
        return@sequence
    }
    var start = matcher.start()
    var end = matcher.end()
    if (!matcher.find()) {
        yield("" to text)
        return@sequence
    }
    if (includeFrontMatter) {
        val intro = text.substring(0, start).trim()
        if (intro.isNotEmpty()) yield("卷首" to intro)
    }
    do {
        val next = matcher.start()
        val chunk = text.substring(start, next).trim()
        if (chunk.isNotEmpty()) yield(text.substring(start, end).trim() to chunk)
        start = next
        end = matcher.end()
    } while (matcher.find())
    val last = text.substring(start).trim()
    if (last.isNotEmpty()) yield(text.substring(start, end).trim() to last)
}

private val paragraphBreak = Regex("\n{2,}")
private const val readerMeasurementChunkMaxChars = 10_000

private suspend fun paginateParagraphs(
    text: String,
    style: TextStyle,
    textMeasurer: TextMeasurer,
    maxWidth: Int,
    maxHeight: Int,
    onPage: suspend (String) -> Unit
) {
    val normalized = text.replace("\r\n", "\n").replace('\r', '\n').trim()
    if (normalized.isBlank()) return

    val safeMaxHeight = (maxHeight * 0.94f).toInt().coerceAtLeast(1)
    val paragraphs = paragraphBreak.splitToSequence(normalized)
    val current = StringBuilder()

    fun measure(content: String): Int {
        return textMeasurer.measure(
            text = content,
            style = style,
            constraints = Constraints(maxWidth = maxWidth)
        ).size.height.coerceAtLeast(0)
    }

    suspend fun appendPage(page: String) {
        if (page.isBlank()) return
        onPage(page)
    }
    suspend fun flush() {
        val page = current.toString().trim()
        appendPage(page)
        current.clear()
    }

    suspend fun splitLongParagraph(paragraph: String) {
        splitReaderTextIntoCharacterBoundedChunks(paragraph, maxChars = readerMeasurementChunkMaxChars).forEach { measurementChunk ->
            var start = 0
            var estimate = 320
            while (start < measurementChunk.length) {
                currentCoroutineContext().ensureActive()
                var low = start + 1
                var high = minOf(measurementChunk.length,start + estimate)
                // Bound typical layouts by a page, even for a chapter without line breaks.
                while (high < measurementChunk.length && measure(measurementChunk.substring(start,high)) <= safeMaxHeight) {
                    low = high + 1
                    high = minOf(measurementChunk.length, start + (high - start) * 2)
                }
                var bestEnd = maxOf(start + 1,low - 1)
                while (low <= high) {
                    val mid = (low + high) / 2
                    val chunk = measurementChunk.substring(start, mid)
                    if (measure(chunk) <= safeMaxHeight) {
                        bestEnd = mid
                        low = mid + 1
                    } else {
                        high = mid - 1
                    }
                }
                if (bestEnd <= start) bestEnd = (start + 1).coerceAtMost(measurementChunk.length)
                if (bestEnd < measurementChunk.length && measurementChunk[bestEnd].isLowSurrogate() &&
                    measurementChunk[bestEnd-1].isHighSurrogate()) {
                    bestEnd += if (bestEnd - start == 1) 1 else -1
                }
                estimate = ((bestEnd-start)*5/4).coerceAtLeast(32)
                val chunk = measurementChunk.substring(start, bestEnd).trim()
                appendPage(chunk)
                start = bestEnd
            }
        }
    }

    paragraphs.forEach { rawParagraph ->
        val paragraph = rawParagraph.trim()
        if (paragraph.isBlank()) return@forEach
        if (paragraph.length > readerMeasurementChunkMaxChars) {
            if (current.isNotBlank()) flush()
            splitLongParagraph(paragraph)
            return@forEach
        }

        val separator = if (current.isBlank()) "" else "\n\n"
        val candidate = if (current.isBlank()) paragraph else "$current$separator$paragraph"

        if (measure(candidate) <= safeMaxHeight) {
            if (current.isNotBlank()) current.append(separator)
            current.append(paragraph)
        } else {
            if (current.isNotBlank()) {
                flush()
            }
            val fitsSingle = measure(paragraph) <= safeMaxHeight
            if (fitsSingle) {
                current.append(paragraph)
            } else {
                splitLongParagraph(paragraph)
            }
        }
    }

    if (current.isNotBlank()) flush()
}

/**
 * Prevents a single text-layout measurement from receiving an unbounded paragraph.
 * The renderer applies layout-based pagination after this guard has bounded the input.
 */
internal fun splitReaderTextIntoCharacterBoundedChunks(text: String, maxChars: Int): List<String> {
    require(maxChars > 0) { "maxChars must be positive" }
    if (text.isBlank()) return emptyList()

    return buildList {
        var start = 0
        while (start < text.length) {
            var end = (start + minOf(maxChars,text.length-start))
            if (end < text.length && end-start > 1 && text[end].isLowSurrogate() && text[end-1].isHighSurrogate()) end--
            add(text.substring(start, end))
            start = end
        }
    }
}

internal suspend fun paginateReaderText(
    text: String,
    style: TextStyle,
    textMeasurer: TextMeasurer,
    maxWidth: Int,
    maxHeight: Int,
    includeFrontMatter: Boolean = false,
    previewFrom: Int? = null,
    resumeOffset: Int? = null,
    onPreview: suspend (PaginationResult) -> Unit = {}
): PaginationResult {
    val normalized = text.replace("\r\n", "\n").replace('\r', '\n').trim()
    if (normalized.isBlank()) return PaginationResult(pages = emptyList())
    if (maxWidth <= 0 || maxHeight <= 0) return PaginationResult(pages = emptyList())

    val chapters = chapterSequence(normalized, includeFrontMatter)
    val allPages = mutableListOf<String>()
    val chapterInfos = mutableListOf<ReaderChapter>()
    val pageStarts = mutableListOf<Int>()
    var visibleUnits = 0
    var nextPreview = (if (resumeOffset == null) previewFrom ?: 0 else 0).coerceIn(0,Int.MAX_VALUE-8) + 8
    chapters.forEach { (title, content) ->
        currentCoroutineContext().ensureActive()
        val startIndex = allPages.size
        paginateParagraphs(content, style, textMeasurer, maxWidth, maxHeight) { page ->
            currentCoroutineContext().ensureActive()
            if (startIndex == allPages.size) chapterInfos += ReaderChapter(title, startIndex)
            pageStarts.add(visibleUnits)
            visibleUnits += page.count { !it.isWhitespace() }
            allPages += page
            if (previewFrom != null && allPages.size >= nextPreview && visibleUnits > (resumeOffset ?: -1)) {
                onPreview(PaginationResult(allPages.toList(),chapterInfos.toList(),pageStarts.toIntArray()))
                nextPreview = allPages.size + (allPages.size / 2).coerceIn(36,1024)
            }
        }
    }
    // 兜底过滤掉任何 trim 后为空的页面，避免 HorizontalPager 出现空白页
    val finalPages = allPages.map { it.trim() }.filter { it.isNotBlank() }.ifEmpty { listOf(normalized) }
    return PaginationResult(
        pages = finalPages,
        chapters = chapterInfos,
        starts = if (pageStarts.isEmpty()) intArrayOf(0) else pageStarts.toIntArray()
    )
}

data class ReaderChapter(val title: String, val startPageIndex: Int)

data class PaginationResult(
    val pages: List<String> = emptyList(),
    val chapters: List<ReaderChapter> = emptyList(),
    val starts: IntArray = IntArray(0)
)

internal fun pageAtOffset(starts:IntArray,offset:Int?,fallback:Int):Int {
    if (starts.isEmpty()) return 0
    if (offset == null || offset < 0) return fallback.coerceIn(starts.indices)
    val index = starts.binarySearch(offset)
    return if (index >= 0) index else (-index-2).coerceIn(starts.indices)
}

private data class PageCacheKey(
    val bookId: String,
    val textHash: Int,
    val fontSize: Int,
    val lineSpacing: Int,
    val viewport: ReaderViewport
)

internal data class ReaderViewport(
    val widthPx: Int,
    val heightPx: Int,
    val density: Float,
    val fontScale: Float
)

private val readerPageCache = LinkedHashMap<PageCacheKey, PaginationResult>(16, 0.75f, true)

internal fun readerProgress(
    pagesSize: Int,
    index: Int,
    offset: Int,
    itemHeight: Int?
): Float {
    if (pagesSize <= 1) return 0f
    val denominator = (pagesSize - 1).coerceAtLeast(1)
    val safeIndex = index.coerceIn(0, pagesSize - 1)
    val safeOffset = offset.coerceAtLeast(0)
    val height = itemHeight?.takeIf { it > 0 }?.toFloat()
    return if (height != null) {
        ((safeIndex + safeOffset / height) / denominator).coerceIn(0f, 1f)
    } else {
        (safeIndex.toFloat() / denominator).coerceIn(0f, 1f)
    }
}

/**
 * Maps a saved reader progress value to the closest page after repagination.
 * Font changes alter page count, but not the user's logical position in the
 * chapter, so this helper keeps the restore rule deterministic and testable.
 */
internal fun readerPageForProgress(progress: Float, pagesSize: Int): Int {
    if (pagesSize <= 1) return 0
    return (progress.coerceIn(0f, 1f) * (pagesSize - 1))
        .roundToInt()
        .coerceIn(0, pagesSize - 1)
}
