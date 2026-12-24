package com.lovelyreader.ui

import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import com.lovelyreader.ui.video.ranking.RankingPoster
import androidx.compose.material.icons.outlined.ArrowForward

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.LocalMovies
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MotionPhotosOff
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lovelyreader.domain.Book
import com.lovelyreader.domain.Bookmark
import com.lovelyreader.ui.video.*
import com.lovelyreader.video.VideoWatchItem
import com.lovelyreader.video.VideoWatchStatus
import kotlin.math.*
import kotlinx.coroutines.launch

internal enum class CinemaGroup(val label: String) { Recent("在看"), Saved("想看"), Updated("有更新") }

internal data class CinemaSelection(val lead: StarShow?, val remaining: List<StarShow>)

internal fun cinemaSelection(shows: List<StarShow>, group: CinemaGroup): CinemaSelection {
    val items = shows.filter {
        when (group) {
            CinemaGroup.Recent -> it.recent != null
            CinemaGroup.Saved -> it.watch != null
            CinemaGroup.Updated -> it.watch?.hasUpdate == true
        }
    }.distinctBy { it.watch?.id ?: it.recent?.let { r ->
        com.lovelyreader.video.videoTitleKey(r.titleId, r.titleName, r.titleDetailUrl)
    } }
    return CinemaSelection(items.firstOrNull(), items.drop(1))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShowPage(
    shows: List<StarShow>, dramas: DramaViewModel, browse: () -> Unit, rankings: () -> Unit,
    downloads: () -> Unit, local: () -> Unit, open: (StarShow) -> Unit, searchFilm: (Pick) -> Unit, details: (StarShow) -> Unit
) {
    val watch by dramas.watchlist.collectAsState()
    val refreshing by dramas.watchlistRefreshing.collectAsState()
    val message by dramas.watchlistMessage.collectAsState()
    val root by dramas.rootStatus.collectAsState()
    var group by rememberSaveable {
        mutableStateOf(if (shows.none { it.recent != null } && shows.any { it.watch != null })
            CinemaGroup.Saved else CinemaGroup.Recent)
    }
    val selected = remember(shows, group) { cinemaSelection(shows, group) }
    val lead = selected.lead
    val updated = watch.count { it.hasUpdate }
    val checking = refreshing || root.isRefreshing
    val still = LocalStill.current
    val compact = LocalDensity.current.fontScale > 1.14f
    val scroll = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var removing by remember { mutableStateOf<VideoWatchItem?>(null) }
    val context = LocalContext.current
    val programme by produceState(cachedPicks().orEmpty(), context) {
        if (value.isEmpty()) value = filmPicks(context.applicationContext)
    }
    val picks = remember(programme, shows) {
        val existing = shows.mapTo(hashSetOf()) { it.name }
        programme.filterNot { it.title in existing }.take(7)
    }
    val postersReady=rememberPosterEntrance(waiting=false,atStart=remember(scroll){scroll.firstVisibleItemIndex==0})
    LazyColumn(Modifier.fillMaxSize(), state=scroll, contentPadding=PaddingValues(bottom=24.dp)) {
        item("billboard") {
            Box(Modifier.fillMaxWidth().clipToBounds()) {
                Box(Modifier.matchParentSize().campScene(lead?.name ?: "empty", animateInitial=false)
                    .graphicsLayer {
                        if (!still && scroll.firstVisibleItemIndex == 0) {
                            translationY = scroll.firstVisibleItemScrollOffset * .23f
                        }
                    }) {
                    if (lead == null) NightScene(2, Modifier.matchParentSize(), false)
                    else ShowArt(lead, Modifier.matchParentSize().artOrigin("film:"+lead.name), hero = true)
                }
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                    0f to Cinema.copy(.94f), .18f to Cinema.copy(.52f), .38f to Cinema.copy(.05f),
                    .60f to Cinema.copy(.61f), .86f to Cinema.copy(.96f), 1f to Cinema)))
                Column(Modifier.fillMaxWidth().padding(horizontal=17.dp)) {
                    Row(Modifier.fillMaxWidth().padding(top=7.dp), verticalAlignment=Alignment.CenterVertically) {
                        Word("追剧", if (compact) 22 else 28, Cloud, Modifier.weight(1f), brush=true)
                        Orb(Icons.Outlined.Search,"搜剧",action=browse)
                        Orb(Icons.Outlined.Leaderboard,"排行榜",action=rankings)
                        Orb(Icons.Outlined.FileDownload,"下载列表",action=downloads)
                        Orb(Icons.Outlined.FolderOpen,"打开本地影片",action=local)
                    }
                    Spacer(Modifier.height(if (compact) 45.dp else 72.dp))
                    Column(Modifier.campScene(group to lead?.name, animateInitial=false), verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        val tracking = lead?.watch
                        val status = when {
                            tracking?.status == VideoWatchStatus.Unavailable -> tracking.lastKnownEpisode?.let { "上次确认至$it" }
                            else -> lead?.latest
                        }
                        val emptyTitle = when (group) {
                            CinemaGroup.Recent -> "今晚想看什么"
                            CinemaGroup.Saved -> "下一部，留给自己"
                            CinemaGroup.Updated -> "暂时没有新集"
                        }
                        val copy = when (group) {
                            CinemaGroup.Recent -> "从下方片单挑一部，或搜索剧名"
                            CinemaGroup.Saved -> "在剧集详情点「加入想看」，下次来这里找"
                            CinemaGroup.Updated -> if (checking) "正在检查更新…" else "想看的剧更新后会出现在这里"
                        }
                        if (lead != null) {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Box(Modifier.size(6.dp).background(Gold, CircleShape))
                                Word(when {
                                    tracking?.hasUpdate == true -> "  新集上线"
                                    lead.recent != null -> "  上次看到"
                                    else -> "  我的片单"
                                }, 12, Gold, bold=true)
                            }
                        }
                        Word(lead?.name ?: emptyTitle, if (compact || (lead?.name?.length ?: 0) > 11) 24 else 30,
                            Cloud, Modifier.fillMaxWidth().semantics { heading() }
                                .then(if(lead==null) Modifier else Modifier.campClick(
                                    if(lead.recent!=null) "继续看" else "查看剧集") { open(lead) }),
                            lines=3, brush=true)
                        val info = if (lead == null) copy else listOfNotNull(lead.seen,status)
                            .joinToString(if(compact) " · " else "   ·   ").ifBlank { "已加入想看" }
                        Word(if(compact) info.replace("  ·  "," · ").replace("第 ","第").replace(" 集","集") else info,
                            if(compact) 13 else 14, Cloud, lines=2)
                        Row(Modifier.fillMaxWidth().padding(top=6.dp),horizontalArrangement=Arrangement.spacedBy(9.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Capsule(when {
                                lead == null -> "找剧"
                                lead.recent != null -> "继续看"
                                else -> "查看剧集"
                            }, Gold, Cinema, if(lead == null) Icons.Outlined.Search else Icons.Outlined.PlayArrow,
                                Modifier.weight(1f)) { if (lead == null) browse() else open(lead) }
                            if (lead?.recent!=null) {
                                Capsule(if(lead.detailTitle==null) "搜剧" else "选集", Cloud.copy(.10f),Cloud,Icons.Outlined.GridView) { details(lead) }
                            }
                            if (tracking != null && group != CinemaGroup.Recent) {
                                Orb(Icons.Outlined.MoreHoriz,"管理想看",Gold) { removing = tracking }
                            }
                        }
                    }
                }
            }
        }
        stickyHeader {
            Row(Modifier.fillMaxWidth().background(Cinema).padding(start=14.dp,end=10.dp,top=8.dp),
                verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                val counts=remember(shows,watch.size,updated) {
                    listOf(shows.count { it.recent!=null },watch.size,updated)
                }
                val toTop:(Int)->Unit={ index ->
                    group=CinemaGroup.entries[index]
                    scope.launch { scroll.scrollToItem(0) }
                }
                CampTabs(CinemaGroup.entries.map { it.label },group.ordinal,toTop,
                    Modifier.weight(1f),textSize=if(compact)13 else 15,counts=counts,onReselect=toTop)
                if(watch.isNotEmpty()) {
                    Box(Modifier.size(48.dp).clip(CircleShape).campClick(enabled=!checking) {
                        if (root.root == null) dramas.refreshRoot() else dramas.refreshWatchlist()
                    },contentAlignment=Alignment.Center) {
                        if(checking && !still) CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp,color=Gold)
                        else Icon(Icons.Outlined.Refresh,if(checking) "正在检查更新" else "检查更新",tint=Gold)
                    }
                }
            }
        }
        if (watch.isNotEmpty() && (checking || message.isNotBlank())) item("feedback") {
            Word(if (checking) "正在检查更新…" else message,12,Mist,
                Modifier.padding(horizontal=18.dp,vertical=5.dp).semantics { liveRegion=LiveRegionMode.Polite },lines=3)
        }
        items(selected.remaining) { item ->
            Row(Modifier.padding(horizontal=14.dp,vertical=5.dp).fillMaxWidth().clip(CardForm)
                .background(CampPanel).campClick(if (item.recent != null) "继续看" else "查看剧集") { open(item) }
                .padding(11.dp), verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(13.dp)) {
                ShowArt(item,Modifier.size(62.dp,83.dp).artOrigin("film:"+item.name))
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Word(item.name,17,Cloud,lines=2,bold=true)
                    Word(item.seen ?: item.latest ?: "查看剧集",13,Mist,lines=2)
                    if (item.watch?.hasUpdate == true) Word(item.latest ?: "有新集",12,Gold)
                    if (item.watch?.status == VideoWatchStatus.Unavailable) Word("暂时无法检查更新",12,Gold)
                }
                if(group != CinemaGroup.Recent && item.watch != null)
                    Orb(Icons.Outlined.MoreHoriz,"管理想看",Gold) { removing = item.watch }
                else if(item.recent!=null && item.detailTitle!=null)
                    Orb(Icons.Outlined.GridView,"选集",Gold) { details(item) }
                else Icon(Icons.Outlined.PlayArrow,null,tint=Gold)
            }
        }
        item("discover") {
            Column(Modifier.padding(horizontal=18.dp)) {
                Section(if(picks.isEmpty()) "发现更多" else "今日片单","排行榜",Gold,rankings)
            }
        }
        if(picks.isNotEmpty()) item("posters") {
            if(!postersReady) Spacer(Modifier.height(174.dp))
            else LazyRow(Modifier.campScene("films",animateInitial=true),contentPadding=PaddingValues(horizontal=18.dp),
                horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                items(picks,key={it.id}) { film ->
                    Column(Modifier.width(106.dp).clip(RoundedCornerShape(10.dp))
                        .campClick("搜索《${film.title}》") { searchFilm(film) },
                        verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        RankingPoster(film.poster,film.title,Modifier.fillMaxWidth().height(149.dp)
                            .clip(RoundedCornerShape(10.dp)),ContentScale.Crop)
                        Word(film.title,14,Cloud,lines=2,bold=true)
                    }
                }
            }
        }
    }
    removing?.let { item ->
        CampSheet("从想看移除", true, {removing=null}) {
            Word("《${item.title.name}》的观看记录和进度都会保留。",16,Cloud,lines=4)
            Capsule("确认移除",Gold,Cinema,modifier=Modifier.fillMaxWidth()) {
                dramas.removeWatchItem(item)
                removing = null
            }
        }
    }
}

internal fun savedPassages(books:List<Book>, library:LibraryViewModel) =
    books.flatMap { book -> library.marks(book.id).map { book to it } }.reversed()

@Composable
internal fun StarTrail(books:List<Book>,shows:List<StarShow>,library:LibraryViewModel,prefs:StarPreferences,
                       settings:()->Unit,read:(Book,StarMark?)->Unit,watch:(StarShow)->Unit,local:()->Unit) {
    var rev by remember { mutableIntStateOf(0) }
    var deleting by remember { mutableStateOf<Bookmark?>(null) }
    val marks=remember(books,rev){savedPassages(books,library)}
    val active=books.filter{library.progressFor(it.id)>0 || it.id==prefs.lastBook}.sortedByDescending{ it.id==prefs.lastBook }
    val recent=shows.filter{it.recent!=null}
    val stars=active.take(3).map { book -> book.title to { read(book,null) } }+
        recent.take(3).map { show -> show.name to { watch(show) } }
    val latest=prefs.prefs.getString("last-clip",null)
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=24.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(265.dp)){
                NightScene(2,Modifier.fillMaxSize(),false)
                Box(Modifier.matchParentSize().background(NightSky.copy(.39f)))
                Row(Modifier.fillMaxWidth().padding(15.dp),verticalAlignment=Alignment.CenterVertically) {
                    Word("故事星图",28,Cloud,Modifier.weight(1f),brush=true)
                    Orb(if(prefs.still)Icons.Outlined.MotionPhotosOff else Icons.Outlined.AutoAwesome,
                        if(prefs.still)"开启动效" else "减少动效") {
                        prefs.toggleMotion()
                    }
                    Orb(Icons.Outlined.Settings,"设置与备份",action=settings)
                }
                val nodes=listOf(.16f to .48f,.47f to .34f,.81f to .46f,.22f to .75f,.54f to .63f,.83f to .79f)
                if(stars.isEmpty()) Word("读过、看过的故事，会在这里亮起",15,Cloud,Modifier.align(Alignment.Center))
                Canvas(Modifier.matchParentSize()){
                    fun pos(i:Int)=Offset(nodes[i].first*size.width,nodes[i].second*size.height-10.dp.toPx())
                    for(i in 1 until stars.size) drawLine(Gold.copy(.56f),pos(if(i==3)0 else i-1),pos(i),1.6f)
                }
                stars.forEachIndexed { i,entry ->
                    Column(Modifier.fillMaxWidth(.31f).heightIn(min=48.dp)
                        .align(BiasAlignment((nodes[i].first-.5f)/.345f,(nodes[i].second-.5f)/.408f))
                        .campScene(entry.first, animateInitial=false).campClick(action=entry.second),horizontalAlignment=Alignment.CenterHorizontally) {
                        Box(Modifier.size(29.dp).background(NightSky,CircleShape).border(1.dp,Gold,CircleShape),contentAlignment=Alignment.Center) {
                            Icon(if(i<active.take(3).size) Icons.Outlined.MenuBook else Icons.Outlined.Movie,null,Modifier.size(16.dp),Gold)
                        }
                        Word(entry.first,12,Cloud)
                    }
                }
            }
        }
        item { Row(Modifier.padding(horizontal=18.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Word("书签与摘录",19,Cloud,Modifier.weight(1f),bold=true)
            Word("${marks.size} 条",13,Mist)
        } }
        if(marks.isEmpty()) item { Word("阅读时点书签，或长按正文留下摘录",14,Mist,Modifier.padding(horizontal=18.dp)) }
        items(marks) { (book,mark) ->
            val parsed=StarMark.read(mark)
            Row(Modifier.padding(horizontal=17.dp,vertical=4.dp).fillMaxWidth().background(CampPanel,CardForm)
                .clip(CardForm).campClick {read(book,parsed)}.padding(13.dp), verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Word(book.title+(parsed?.let{"   ·   第 ${it.page+1} 页"}?:""),13,Gold)
                    Word(parsed?.quote?.ifBlank { "书签" }?:mark.label,15,Cloud,lines=4)
                }
                Orb(Icons.Outlined.Close,"移除书签或摘录",Mist) {deleting=mark}
            }
        }
        if(latest!=null) item {
            Spacer(Modifier.height(16.dp))
            StoryRow("本机影片",prefs.prefs.getString("clip-name",null).orEmpty(),
                "重新选择原文件  ·  "+starClock(prefs.prefs.getLong("pos-"+latest,0)),Icons.Outlined.FolderOpen,local) {
                Icon(Icons.Outlined.LocalMovies,null,Modifier.size(30.dp),Gold)
            }
        }
        item { Word("阅读与观看",19,Cloud,Modifier.padding(start=18.dp,top=22.dp,bottom=6.dp),bold=true) }
        items(recent){ show -> StoryRow("继续观看",show.name,show.seen.orEmpty(),Icons.Outlined.PlayArrow,{watch(show)}){ ShowArt(show,Modifier.fillMaxSize().artOrigin("film:"+show.name)) } }
        items(active){ book -> StoryRow("已读 ${library.progressFor(book.id)}%",book.title,book.author,Icons.Outlined.MenuBook,{ read(book,null) }){ Binding(book,Modifier.fillMaxSize().artOrigin("book:"+book.id)) } }
    }
    deleting?.let { mark ->
        CampSheet("移除书签或摘录",true,{deleting=null}) {
            val entry=StarMark.read(mark)
            Word(entry?.quote?.ifBlank { "第 ${entry.page+1} 页的书签" } ?: mark.label,16,Cloud,lines=5)
            Capsule("确认移除",Gold,Cinema,modifier=Modifier.fillMaxWidth()) {
                library.removeMark(mark)
                rev++
                deleting=null
            }
        }
    }
}
