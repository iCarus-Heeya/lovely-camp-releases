package com.lovelyreader.ui

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Theaters
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import com.lovelyreader.domain.Book
import com.lovelyreader.ui.video.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class StarTab(val title: String, val icon: ImageVector) {
    Camp("营地",Icons.Outlined.Landscape), Shelf("书架",Icons.Outlined.MenuBook),
    Shows("追剧",Icons.Outlined.Movie), Trail("足迹",Icons.Outlined.History)
}

@Composable
internal fun StarBar(tab: StarTab, select: (StarTab) -> Unit) {
    val accent = Gold
    val bg = NightSky
    val still = LocalStill.current
    val rail = animateFloatAsState(tab.ordinal.toFloat(), tween(if(still) 0 else 285, easing=CampEase), label="导航位置")
    Row(Modifier.fillMaxWidth().background(bg).navigationBarsPadding().heightIn(min=64.dp)
        .drawBehind {
            drawLine(accent.copy(.15f),Offset.Zero,Offset(size.width,0f),1.dp.toPx())
            val step = size.width / StarTab.entries.size
            val center = step * (rail.value + .5f)
            val x = if (layoutDirection == LayoutDirection.Rtl) size.width-center else center
            val r = 1.6.dp.toPx()
            drawRoundRect(accent, Offset(x-14.dp.toPx(),0f), Size(28.dp.toPx(),r*2), CornerRadius(r,r))
            drawCircle(Brush.radialGradient(listOf(accent.copy(.13f),Color.Transparent),
                center=Offset(x,0f),radius=step*.51f),step*.51f,Offset(x,0f))
        }) {
        StarTab.entries.forEach { item ->
            val active = tab == item
            val color = if(active) accent else Mist
            val lift = animateFloatAsState(if(active) 1f else 0f,tween(if(still) 0 else 215),label="导航选中")
            Column(Modifier.weight(1f).semantics { selected=active }.campClick(role=Role.Tab) {
                select(item)
            }.padding(top=8.dp,bottom=7.dp),
                horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.spacedBy(3.dp)) {
                Icon(item.icon,null,Modifier.size(23.dp).graphicsLayer {
                    scaleX = 1f + .08f * lift.value
                    scaleY = scaleX
                    translationY = -1.dp.toPx() * lift.value
                },color)
                Word(item.title,12,color,bold=active)
            }
        }
    }
}

@Composable
internal fun StarBars(dark: Boolean, barColor: Color = if(dark) NightSky else Rice) {
    val activity = LocalContext.current as? android.app.Activity ?: return
    DisposableEffect(activity,dark,barColor) {
        val w=activity.window
        val controls = WindowCompat.getInsetsController(w,w.decorView)
        val oldStatus = controls.isAppearanceLightStatusBars
        val oldNav = controls.isAppearanceLightNavigationBars
        val color = w.statusBarColor
        val nav = w.navigationBarColor
        controls.isAppearanceLightStatusBars = !dark
        controls.isAppearanceLightNavigationBars = !dark
        w.statusBarColor = barColor.toArgb()
        w.navigationBarColor = w.statusBarColor
        onDispose {
            controls.isAppearanceLightStatusBars=oldStatus
            controls.isAppearanceLightNavigationBars=oldNav
            w.statusBarColor=color
            w.navigationBarColor=nav
        }
    }
}

// Only the local grid can be prepared before its first visit. Never prefetch a
// remote cover, a network-backed screen, or a player. The unplaced grid cannot
// draw or receive a tap. Its state is reused when the user opens the shelf.
@Composable
private fun HubPage(
    shelfVisible: Boolean, prepareShelf: Boolean, keepShelf: Boolean,
    shelf: @Composable () -> Unit, current: @Composable () -> Unit
) {
    val duringLaunch = LocalPreparingCamp.current
    var prepared by remember { mutableStateOf(duringLaunch && prepareShelf) }
    if (prepared && !prepareShelf) SideEffect { prepared = false }
    val preload = (prepareShelf && prepared) || keepShelf
    androidx.compose.ui.layout.Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            if (shelfVisible || preload) {
                Box(if (preload) Modifier.clearAndSetSemantics {} else Modifier) { shelf() }
            }
            if (!shelfVisible) Box { current() }
        }
    ) { children, constraints ->
        val visible = if (shelfVisible) children.first() else children.last()
        val page = visible.measure(constraints)
        if (preload && children.size == 2) children.first().measure(constraints)
        layout(page.width, page.height) { page.placeRelative(0, 0) }
    }
}

@Composable
internal fun StarHub(
    tab: StarTab, select: (StarTab) -> Unit,
    library: LibraryViewModel, dramas: DramaViewModel,
    onDrama: (DramaPage) -> Unit,
    onRead: (Book,StarMark?) -> Unit
) {
    val prefs = LocalStars.current
    val books by library.shelfBooks.collectAsState()
    val sort by library.shelfSortMode.collectAsState()
    val last by library.lastReaderBookId.collectAsState()
    val sorted = remember(books,sort) { library.sortBooks(books,sort) }
    val statuses by library.downloadStatuses.collectAsState()
    val active by library.downloadingBookIds.collectAsState()
    val resumeId = prefs.lastBook
    val lead = remember(sorted, last, resumeId, statuses, active) {
        val ready = sorted.filter { it.id !in active && statuses[it.id]?.state==DownloadState.Ready }
        ready.find { it.id==last } ?: ready.find { it.id==resumeId }
            ?: ready.maxByOrNull { library.progressFor(it.id) } ?: sorted.firstOrNull()
    }
    val recent by dramas.recentViewingHistory.collectAsState()
    val watches by dramas.watchlist.collectAsState()
    val shows = remember(recent,watches) { starShows(recent,watches) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var managing by remember { mutableStateOf<Book?>(null) }
    var showMarks by rememberSaveable { mutableStateOf(false) }
    var roaming by rememberSaveable { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var local by remember { mutableStateOf<android.net.Uri?>(null) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null && file.scheme=="content") local = file
    }
    val chooseVideo = { filePicker.launch(arrayOf("video/*")) }
    val txt = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null && file.scheme=="content") scope.launch {
            importing=true
            try {
                val story=withContext(Dispatchers.IO) {
                    val name=ctx.fileTitle(file,"本机读本")
                    requireNotNull(ctx.contentResolver.openInputStream(file)).use { readPersonalStory(it,name) }
                }
                val saved=library.importLocal(story)
                prefs.rememberBook(saved.id)
                onRead(saved,null)
            } catch(e: Exception) {
                if(e is kotlinx.coroutines.CancellationException) throw e
                ctx.tip(if(e is IllegalArgumentException) "请选择 16 MB 以内的 TXT 文件" else "导入失败，请检查文件编码和剩余空间")
            } finally { importing=false }
        }
    }
    val openShow: (StarShow)->Unit = { item ->
        when {
            item.recent != null -> { dramas.resumeViewing(item.recent); onDrama(DramaPage.Player) }
            item.watch != null -> { dramas.openWatchItem(item.watch); onDrama(DramaPage.Detail) }
        }
    }
    val search: ()->Unit = { select(StarTab.Shelf);library.openSearch() }
    val browse: ()->Unit = { select(StarTab.Shows);dramas.submitSearch("");onDrama(DramaPage.Home) }
    val resume: (Book)->Unit = { onRead(it,null) }
    val movie=local
    if (movie!=null) {
        StarMovie(movie,{local=null},chooseVideo)
        return
    }
    StarBars(true)
    BackHandler {
        when {
            roaming -> roaming=false
            tab!=StarTab.Camp -> select(StarTab.Camp)
            else -> (ctx as? android.app.Activity)?.moveTaskToBack(true)
        }
    }
    if (library.libraryError || !library.libraryReady) {
        Box(Modifier.fillMaxSize().background(NightSky),contentAlignment=Alignment.Center) {
            if(library.libraryError) Capsule("书架读取失败，重新载入", Gold, NightSky, Icons.Outlined.Refresh, action=library::restoreOnStartup)
            else if (LocalStill.current) Word("正在整理书架", 15, Gold) else CircularProgressIndicator(color=Gold)
        }
        return
    }
    Column(Modifier.fillMaxSize().background(NightSky)
        .statusBarsPadding().displayCutoutPadding()) {
        Box(Modifier.weight(1f).clipToBounds().campScene(tab to roaming,tab.ordinal, animateInitial=false, fullPage=true)) {
            val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            val inGallery = tab==StarTab.Shelf && roaming && sorted.isNotEmpty()
            val allowWarmup = remember(sorted) {
                sorted.isNotEmpty() && sorted.all { it.coverUrl.isNullOrBlank() } &&
                    Runtime.getRuntime().maxMemory() >= 192L * 1024 * 1024
            }
            HubPage(
                shelfVisible = tab == StarTab.Shelf && !inGallery,
                prepareShelf = tab == StarTab.Camp && allowWarmup && active.isEmpty(),
                // This grid has already been opened. Keep its layout for the close gesture.
                keepShelf = inGallery && allowWarmup && active.isEmpty(),
                shelf = {
                    holder.SaveableStateProvider(StarTab.Shelf.name) {
                        ShelfPage(sorted, lead, library, resume, search,
                            { if (!importing) txt.launch(arrayOf("text/plain", "application/octet-stream")) },
                            { if (sorted.isEmpty()) search() else roaming = true },
                            { showMarks=true }, { managing = it })
                    }
                }
            ) {
                holder.SaveableStateProvider(if(inGallery) "gallery" else tab.name) {
                    when (tab) {
                        StarTab.Camp -> CampPage(lead,lead?.let { library.progressFor(it.id) } ?: 0,
                            lead?.let { shelfPlace(library.lastReadPositionFor(it.id),prefs.lastChapter(it.id)) },
                            shows.firstOrNull(),
                            library::openNotes,{select(StarTab.Trail)},search,browse,resume,openShow,
                            lead?.let { statuses[it.id] },lead?.id in active,{select(StarTab.Shelf)})
                        StarTab.Shelf -> Roam(sorted,{roaming=false},resume,{ managing=it })
                        StarTab.Shows -> ShowPage(shows,dramas,browse,
                            {onDrama(DramaPage.Rankings)},{dramas.refreshDownloads();onDrama(DramaPage.Downloads)},
                            chooseVideo, openShow, { pick -> dramas.findCatalogueTitle(pick.title,pick.year); onDrama(DramaPage.Home) },
                            details={ item ->
                                val title = item.detailTitle
                                if (title!=null) {
                                    dramas.openTitle(title)
                                    onDrama(DramaPage.Detail)
                                } else {
                                    dramas.search(item.name)
                                    onDrama(DramaPage.Home)
                                }
                            })
                        StarTab.Trail -> StarTrail(sorted,shows,library,prefs,library::openNotes,onRead,openShow,chooseVideo)
                    }
                }
            }
        }
        StarBar(tab) { roaming=false;select(it) }
    }
    if (showMarks) {
        CampSheet("书签与摘录",true,{ showMarks=false }) {
            val entries = remember(sorted) { savedPassages(sorted,library) }
            if(entries.isEmpty()) {
                Word("阅读时点书签，或长按正文留下摘录。",15,Mist,Modifier.padding(bottom=18.dp),lines=3)
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max=460.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    items(entries) { (book,mark) ->
                        val parsed = StarMark.read(mark)
                        Column(Modifier.fillMaxWidth().clip(CardForm).background(Cloud.copy(.065f))
                            .campClick("打开书签") { showMarks=false; onRead(book,parsed) }.padding(14.dp),
                            verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Word(book.title,16,Gold,lines=2,bold=true)
                            Word(parsed?.quote?.ifBlank { "第 ${parsed.page+1} 页" } ?: mark.label,15,Cloud,lines=4)
                        }
                    }
                }
            }
            TextButton(onClick={ showMarks=false; select(StarTab.Trail) }) { Word("前往足迹管理",14,Gold) }
        }
    }
    if(importing) androidx.compose.ui.window.Dialog(onDismissRequest={}) {
        Row(Modifier.fillMaxWidth().clip(CardForm).background(CampPanel).padding(24.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(18.dp)) {
            Icon(Icons.Outlined.MenuBook,null,tint=Gold)
            Word("正在整理章节…",17,Cloud,lines=2)
        }
    }
    managing?.let { book ->
        ManageBook(book,{managing=null}) {
            prefs.forget(book)
            library.deleteBook(book.id)
            managing=null
            if (sorted.size<=1) roaming=false
        }
    }
}

@Composable
private fun CampPage(book:Book?, percent:Int, place:String?, show: StarShow?, settings:()->Unit, trail:()->Unit,
                     search:()->Unit, browse:()->Unit, read:(Book)->Unit, watch:(StarShow)->Unit,
                     status:BookDownloadStatus?, downloading:Boolean, shelf:()->Unit) {
    val prefs=LocalStars.current
    var date by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while(true) { delay(60000);date=Date() } }
    val hour=SimpleDateFormat("H",Locale.CHINA).format(date).toInt()
    val hello=when(hour) { in 5..10->"早上好"; in 11..13->"中午好";in 14..17->"下午好";else->"晚上好" }
    val resume = { when { downloading -> shelf(); book!=null -> read(book); else -> search() } }
    val caption = when {
        book == null -> "我的书架"
        downloading -> "查看下载"
        status?.state == DownloadState.Failed -> "重试下载"
        status?.state == DownloadState.NotStarted -> "继续下载"
        percent==0 && place==null -> "开始阅读"
        else -> "继续阅读"
    }
    val play = { if (show!=null) watch(show) else browse() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val skyHeight = minOf(maxWidth*1.04f,(maxHeight-256.dp).coerceAtLeast(258.dp),420.dp)
        val skyScroll=rememberScrollState()
        val still=LocalStill.current
        Column(Modifier.fillMaxSize().verticalScroll(skyScroll)) {
            Box(Modifier.fillMaxWidth().height(skyHeight).clipToBounds()) {
                NightScene(prefs.scene,Modifier.matchParentSize().graphicsLayer {
                    if (!still) translationY = skyScroll.value * .22f
                })
                Column(Modifier.padding(horizontal=19.dp, vertical=10.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Landscape,null,Modifier.size(26.dp),Gold)
                        Word(" 老婆的小营地",21,Cloud,Modifier.weight(1f),brush=true)
                        Orb(if(prefs.scene==1) Icons.Outlined.NightsStay else Icons.Outlined.WbSunny,"切换风景",action=prefs::changeScene)
                        Orb(Icons.Outlined.Settings,"设置与备份",action=settings)
                    }
                    Spacer(Modifier.height(if(skyHeight<300.dp) 4.dp else 14.dp))
                    Word("$hello，老婆 ♡",29,Cloud,brush=true)
                    Word(SimpleDateFormat("M 月 d 日   ·   EEEE",Locale.CHINA).format(date),12,Cloud)
                }
                Row(Modifier.align(Alignment.BottomEnd).padding(end=18.dp,bottom=9.dp).clip(CircleShape)
                    .background(NightSky.copy(.54f)).border(.6.dp,Gold.copy(.32f),CircleShape)
                    .campClick("切换风景",action=prefs::changeScene).padding(horizontal=13.dp,vertical=7.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AutoAwesome,null,Modifier.size(14.dp),Gold)
                    Word("  "+listOf("极光雪夜","山谷晨曦","湖畔星火")[prefs.scene],12)
                }
            }
            Column(Modifier.padding(horizontal=18.dp).padding(bottom=12.dp)) {
                Section("故事继续","全部足迹",action=trail)
                Column(Modifier.clip(CardForm).background(Brush.linearGradient(listOf(Color(0xFF213448),Color(0xFF111C2D))))
                    .border(.7.dp,Gold.copy(.18f),CardForm)) {
                    StoryRow(caption, book?.title?:"去找一本好书",when {
                        book==null -> "搜书、看榜单或导入 TXT"
                        downloading -> status?.transferLabel() ?: "正在下载…"
                        status?.state==DownloadState.Failed -> "下载未完成"
                        else -> listOf("已读 $percent%",place ?: book.author).filter(String::isNotBlank).joinToString("  ·  ")
                    },Icons.Outlined.MenuBook,resume,if (book!=null && !downloading) percent else null) {
                        if(book!=null) Binding(book,Modifier.fillMaxSize().artOrigin("book:"+book.id)) else Icon(Icons.Outlined.AutoStories,null,Modifier.size(32.dp),Gold)
                    }
                    HorizontalDivider(Modifier.padding(horizontal=14.dp),color=Mist.copy(.15f))
                    StoryRow(if(show?.recent!=null)"继续观看" else "想看",show?.name?:"今晚看点什么",
                        show?.seen?:show?.latest?:"搜剧，或看看热门榜单",Icons.Outlined.PlayArrow,play) {
                        if(show!=null) ShowArt(show,Modifier.fillMaxSize().artOrigin("film:"+show.name)) else Icon(Icons.Outlined.Theaters,null,Modifier.size(32.dp),Gold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun StoryRow(kind:String,title:String,meta:String,icon:ImageVector,action:()->Unit,progress:Int?=null,cover:@Composable ()->Unit) {
    Row(Modifier.fillMaxWidth().campClick(action=action).padding(horizontal=13.dp,vertical=10.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(13.dp)) {
        Box(Modifier.size(51.dp,71.dp),contentAlignment=Alignment.Center){cover()}
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            val large = androidx.compose.ui.platform.LocalDensity.current.fontScale>1.18f
            Word(kind,12,Gold)
            Word(title,if (large) 17 else 20,lines=2,bold=true)
            Word(meta,12,Mist,lines=if(large)2 else 1)
            if (progress != null && progress > 0) {
                LinearProgressIndicator(progress={progress.coerceIn(0,100)/100f},
                    modifier=Modifier.fillMaxWidth(.7f).height(2.dp),color=Gold,trackColor=Mist.copy(.18f),
                    drawStopIndicator={})
            }
        }
        Box(Modifier.size(37.dp).background(Gold,CircleShape),contentAlignment=Alignment.Center) {
            Icon(icon,null,Modifier.size(20.dp),NightSky)
        }
    }
}
