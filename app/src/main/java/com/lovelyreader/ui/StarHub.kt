package com.lovelyreader.ui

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
    val paper = tab == StarTab.Shelf
    val accent = if (paper) Jade else Gold
    val bg = when(tab) { StarTab.Shelf->Rice; StarTab.Shows->Cinema; else->NightSky }
    Row(Modifier.fillMaxWidth().background(bg).navigationBarsPadding().heightIn(min=64.dp)
        .drawBehind { drawLine(accent.copy(.17f),Offset.Zero,Offset(size.width,0f),1.dp.toPx()) }) {
        StarTab.entries.forEach { item ->
            val active = tab == item
            val color = if(active) accent else if(paper) Pine.copy(.72f) else Mist
            Column(Modifier.weight(1f).clickable { select(item) }.padding(bottom=6.dp),
                horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.spacedBy(3.dp)) {
                Box(Modifier.size(26.dp,3.dp).background(if(active) accent else Color.Transparent,CircleShape))
                Spacer(Modifier.height(1.dp))
                Icon(item.icon,null,Modifier.size(23.dp),color)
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
    val lead = books.find { it.id == last } ?: books.find { it.id == prefs.lastBook }
        ?: sorted.maxByOrNull { library.progressFor(it.id) }
    val recent by dramas.recentViewingHistory.collectAsState()
    val watches by dramas.watchlist.collectAsState()
    val shows = remember(recent,watches) { starShows(recent,watches) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var managing by remember { mutableStateOf<Book?>(null) }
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
    StarBars(tab!=StarTab.Shelf)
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
            else CircularProgressIndicator(color=Gold)
        }
        return
    }
    Column(Modifier.fillMaxSize().background(if (tab==StarTab.Shelf) Rice else if(tab==StarTab.Shows) Cinema else NightSky)
        .statusBarsPadding().displayCutoutPadding()) {
        Box(Modifier.weight(1f)) {
            val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            holder.SaveableStateProvider(tab.name) {
                when (tab) {
                    StarTab.Camp -> CampPage(lead,lead?.let { library.progressFor(it.id) } ?: 0,shows.firstOrNull(),
                        library::openNotes,{select(StarTab.Trail)},search,browse,resume,openShow)
                    StarTab.Shelf -> if(roaming && sorted.isNotEmpty()) Roam(sorted,{roaming=false},resume,{ managing=it })
                        else ShelfPage(sorted,lead,library,resume,search,
                            { if(!importing) txt.launch(arrayOf("text/plain","application/octet-stream")) },
                            {if(sorted.isEmpty()) search() else roaming=true},
                            {select(StarTab.Trail)}, {managing=it})
                    StarTab.Shows -> ShowPage(shows,dramas,browse,
                        {onDrama(DramaPage.Rankings)},{dramas.refreshDownloads();onDrama(DramaPage.Downloads)},
                        chooseVideo, openShow)
                    StarTab.Trail -> StarTrail(sorted,shows,library,prefs,library::openNotes,onRead,openShow,chooseVideo)
                }
            }
        }
        StarBar(tab) { roaming=false;select(it) }
    }
    if(importing) AlertDialog(onDismissRequest={},confirmButton={},text={Text("正在整理章节…")})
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
private fun CampPage(book:Book?, percent:Int, show: StarShow?, settings:()->Unit, trail:()->Unit,
                     search:()->Unit, browse:()->Unit, read:(Book)->Unit, watch:(StarShow)->Unit) {
    val prefs=LocalStars.current
    var date by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while(true) { delay(60000);date=Date() } }
    val hour=SimpleDateFormat("H",Locale.CHINA).format(date).toInt()
    val hello=when(hour) { in 5..10->"早上好"; in 11..13->"中午好";in 14..17->"下午好";else->"晚上好" }
    val resume = { if (book!=null) read(book) else search() }
    val play = { if (show!=null) watch(show) else browse() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val skyHeight = minOf(maxWidth*1.04f,(maxHeight-256.dp).coerceAtLeast(258.dp),420.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(skyHeight)) {
                NightScene(prefs.scene,Modifier.matchParentSize())
                Column(Modifier.padding(horizontal=19.dp, vertical=10.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Landscape,null,Modifier.size(26.dp),Gold)
                        Word(" 老婆的小营地",18,Cloud,Modifier.weight(1f),bold=true)
                        Orb(if(prefs.scene==1) Icons.Outlined.NightsStay else Icons.Outlined.WbSunny,"切换风景",action=prefs::changeScene)
                        Orb(Icons.Outlined.Settings,"设置与备份",action=settings)
                    }
                    Spacer(Modifier.height(if(skyHeight<300.dp) 4.dp else 14.dp))
                    Word("$hello，老婆 ♡",29,Cloud,brush=true)
                    Word(SimpleDateFormat("M 月 d 日   ·   EEEE",Locale.CHINA).format(date),12,Cloud)
                }
                Row(Modifier.align(Alignment.BottomEnd).padding(end=18.dp,bottom=9.dp).clip(CircleShape)
                    .background(NightSky.copy(.54f)).border(.6.dp,Gold.copy(.32f),CircleShape)
                    .clickable(onClick=prefs::changeScene).padding(horizontal=13.dp,vertical=7.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AutoAwesome,null,Modifier.size(14.dp),Gold)
                    Word("  "+listOf("极光雪夜","山谷晨曦","湖畔星火")[prefs.scene],12)
                }
            }
            Column(Modifier.padding(horizontal=18.dp).padding(bottom=12.dp)) {
                Section("故事继续","全部足迹",action=trail)
                Column(Modifier.clip(CardForm).background(Brush.linearGradient(listOf(Color(0xFF213448),Color(0xFF111C2D))))
                    .border(.7.dp,Gold.copy(.18f),CardForm)) {
                    StoryRow(if(book!=null)"继续阅读" else "我的书架", book?.title?:"去找一本好书",
                        book?.let { "已读 $percent%   ·   "+it.author }?:"搜书、看榜单或导入 TXT",Icons.Outlined.MenuBook,resume) {
                        if(book!=null) Binding(book,Modifier.fillMaxSize()) else Icon(Icons.Outlined.AutoStories,null,Modifier.size(32.dp),Gold)
                    }
                    HorizontalDivider(Modifier.padding(horizontal=14.dp),color=Mist.copy(.15f))
                    StoryRow(if(show?.recent!=null)"继续观看" else "想看",show?.name?:"今晚看点什么",
                        show?.seen?:show?.latest?:"搜剧，或看看热门榜单",Icons.Outlined.PlayArrow,play) {
                        if(show!=null) ShowArt(show,Modifier.fillMaxSize()) else Icon(Icons.Outlined.Theaters,null,Modifier.size(32.dp),Gold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun StoryRow(kind:String,title:String,meta:String,icon:ImageVector,action:()->Unit,cover:@Composable ()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=action).padding(horizontal=13.dp,vertical=10.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(13.dp)) {
        Box(Modifier.size(51.dp,71.dp),contentAlignment=Alignment.Center){cover()}
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Word(kind,12,Gold)
            Word(title,20,bold=true)
            Word(meta,12,Mist)
        }
        Box(Modifier.size(37.dp).background(Gold,CircleShape),contentAlignment=Alignment.Center) {
            Icon(icon,null,Modifier.size(20.dp),NightSky)
        }
    }
}