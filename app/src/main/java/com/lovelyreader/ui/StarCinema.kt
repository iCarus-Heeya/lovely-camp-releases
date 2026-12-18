package com.lovelyreader.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.CircleShape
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

@Composable
internal fun ShowPage(shows:List<StarShow>, dramas:DramaViewModel, browse:()->Unit, rankings:()->Unit,
                      downloads:()->Unit, local:()->Unit, open:(StarShow)->Unit) {
    val watch by dramas.watchlist.collectAsState()
    val refreshing by dramas.watchlistRefreshing.collectAsState()
    val message by dramas.watchlistMessage.collectAsState()
    val root by dramas.rootStatus.collectAsState()
    var group by rememberSaveable { mutableIntStateOf(0) }
    var removing by remember { mutableStateOf<VideoWatchItem?>(null) }
    val playing=shows.filter { it.recent!=null }
    val focus=shows.take(8)
    val chosen=when(group) {
        0->playing
        1->watch.map{StarShow(null,it)}
        else->watch.filter{it.hasUpdate}.map{StarShow(null,it)}
    }
    val names=listOf("继续追剧","想看","有更新")
    val pages=rememberPagerState {focus.size.coerceAtLeast(1)}
    val scope=rememberCoroutineScope()
    val scroll = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize(),state=scroll,contentPadding=PaddingValues(bottom=32.dp)) {
        item {
            Box(Modifier.fillMaxWidth()) {
                HorizontalPager(pages, Modifier.fillMaxWidth(),beyondViewportPageCount=1) { index ->
                    val lead=focus.getOrNull(index)
                    Box(Modifier.fillMaxWidth().height(if(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 690) 276.dp else 332.dp)) {
                        if(lead==null) NightScene(2,Modifier.fillMaxSize(),false)
                        else ShowArt(lead,Modifier.fillMaxSize(),hero=true)
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                            0f to Cinema.copy(.88f),.2f to Cinema.copy(.46f),.38f to Color.Transparent,.63f to Cinema.copy(.68f),1f to Cinema)))
                        Column(Modifier.align(Alignment.BottomStart).padding(horizontal=19.dp).padding(bottom=24.dp),
                            verticalArrangement=Arrangement.spacedBy(9.dp)) {
                            Word(lead?.name?:"今晚想看什么",if((lead?.name?.length?:0)>10) 26 else 31,Cloud,lines=2,brush=true)
                            val source=lead?.watch
                            val known=lead?.latest
                            val status=if(source?.status==VideoWatchStatus.Unavailable && known!=null)
                                "上次确认至${source.lastKnownEpisode}" else known
                            Word(listOfNotNull(lead?.seen,status).joinToString("   ·   ").ifBlank { if(lead==null)"从片库选一部，或打开本地影片" else "已加入想看" },13,Cloud)
                            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                Capsule(when {
                                    lead==null->"去找剧"
                                    lead.recent!=null->"继续看"
                                    else->"查看剧集"
                                },Gold,Cinema,Icons.Outlined.PlayArrow,Modifier.weight(1f)) {
                                    if(lead==null) browse() else open(lead)
                                }
                                if(source!=null) Capsule("选集",Color.White.copy(.1f),Cloud,Icons.Outlined.GridView) { open(StarShow(null,source)) }
                                else Capsule("看榜单",Color.White.copy(.10f),Cloud,Icons.Outlined.Leaderboard,action=rankings)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=11.dp),verticalAlignment=Alignment.CenterVertically) {
                    Word("追剧",29,Cloud,Modifier.weight(1f),brush=true)
                    Orb(Icons.Outlined.Search,"搜剧与片源诊断",action=browse)
                    Orb(Icons.Outlined.Leaderboard,"排行榜",action=rankings)
                    Orb(Icons.Outlined.FileDownload,"下载列表",action=downloads)
                    Capsule("本地",Cinema.copy(.42f),Cloud,Icons.Outlined.FolderOpen,action=local)
                }
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom=8.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    if(focus.size>1) repeat(focus.size) {
                        val active=it==pages.currentPage
                        Box(Modifier.size(if(active) 18.dp else 5.dp,5.dp).background(if(active) Gold else Mist.copy(.48f),CircleShape)
                            .clickable{scope.launch{pages.animateScrollToPage(it)}})
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal=18.dp)) {
                Row(Modifier.fillMaxWidth().clip(CardForm).background(Color(0xFF231F27)).border(.65.dp,Gold.copy(.16f),CardForm)
                    .clickable { group=if(watch.any { it.hasUpdate }) 2 else 1 }
                    .padding(start=14.dp,end=6.dp,top=10.dp,bottom=10.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.CalendarMonth,null,Modifier.size(27.dp),Gold)
                    val changed=watch.filter { it.hasUpdate }
                    Column(Modifier.weight(1f)) {
                        Word("追更动态  ·  ${changed.size} 部有更新",14,Cloud,bold=true)
                        Word(when {
                            refreshing->"正在向片源确认"
                            message.isNotBlank()->message
                            watch.isEmpty()->"加入想看后，在这里查新集"
                            changed.isNotEmpty()->changed.joinToString("、"){it.title.name}
                            else->"想看 ${watch.size} 部"
                        },12,Mist,lines=2)
                    }
                    if(watch.isNotEmpty()) Orb(Icons.Outlined.Refresh,"检查更新",Gold){
                        if(root.root==null) dramas.refreshRoot()
                        else if(!refreshing) dramas.refreshWatchlist()
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                    names.forEachIndexed { i,n ->
                        Word(n,if(i==group) 18 else 14,if(i==group) Gold else Mist,
                            Modifier.clickable {group=i}.padding(end=16.dp,top=8.dp,bottom=8.dp),bold=i==group)
                    }
                }
            }
        }
        if(chosen.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(top=8.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Word(listOf("开播后，这里会记住你看到哪一集","在剧集详情点「想看」即可收藏","暂时没有确认的新集")[group],14,Mist)
                TextButton(onClick=browse){Word("搜索剧名",14,Gold)}
            }
        }
        items(chosen.chunked(3)) { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal=18.dp).padding(bottom=18.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                row.forEach { show ->
                    Column(Modifier.weight(1f).clickable {open(show)},verticalArrangement=Arrangement.spacedBy(4.dp)){
                        val item=show.watch
                        Box(Modifier.fillMaxWidth().aspectRatio(.72f)) {
                            ShowArt(show,Modifier.matchParentSize())
                            if(item?.hasUpdate==true) Word("新集",11,Cinema,Modifier.align(Alignment.TopEnd).padding(5.dp)
                                .background(Gold,CircleShape).padding(horizontal=7.dp,vertical=2.dp))
                            if(group!=0 && item!=null) Icon(Icons.Outlined.MoreHoriz,"管理想看",Modifier.align(Alignment.TopStart)
                                .padding(5.dp).size(34.dp).background(Cinema.copy(.69f),CircleShape).clickable {removing=item}.padding(6.dp),Gold)
                        }
                        Word(show.name,15,Cloud,bold=true)
                        Word(show.seen?:item?.lastKnownEpisode?.let { "已确认至$it" }?:"查看剧集",12,Mist,lines=2)
                        if(group!=0 && item?.status==VideoWatchStatus.Unavailable) Word("暂时无法更新",11,Gold)
                    }
                }
                repeat(3-row.size){Spacer(Modifier.weight(1f))}
            }
        }
    }
    removing?.let { item ->
        AlertDialog(onDismissRequest={removing=null},title={Text("从想看移除《${item.title.name}》？")},
            text={Text("观看历史和进度会保留。")},
            confirmButton={TextButton(onClick={dramas.removeWatchItem(item);removing=null}){Text("移除")}},
            dismissButton={TextButton(onClick={removing=null}){Text("取消")}})
    }
}

@Composable
internal fun StarTrail(books:List<Book>,shows:List<StarShow>,library:LibraryViewModel,prefs:StarPreferences,
                       settings:()->Unit,read:(Book,StarMark?)->Unit,watch:(StarShow)->Unit,local:()->Unit) {
    var rev by remember { mutableIntStateOf(0) }
    var deleting by remember { mutableStateOf<Bookmark?>(null) }
    val marks=remember(books,rev){books.flatMap { book -> library.marks(book.id).map { book to it } }.reversed()}
    val active=books.filter{library.progressFor(it.id)>0 || it.id==prefs.lastBook}.sortedByDescending{ it.id==prefs.lastBook }
    val recent=shows.filter{it.recent!=null}
    val stars=active.take(3).map { book -> book.title to { read(book,null) } }+
        recent.take(3).map { show -> show.name to { watch(show) } }
    val latest=prefs.prefs.getString("last-clip",null)
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=24.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(265.dp)){
                NightScene(2,Modifier.fillMaxSize(),false)
                Box(Modifier.matchParentSize().background(NightSky.copy(.59f)))
                Row(Modifier.fillMaxWidth().padding(15.dp),verticalAlignment=Alignment.CenterVertically) {
                    Word("故事星图",26,Cloud,Modifier.weight(1f),brush=true)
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
                    Column(Modifier.fillMaxWidth(.31f).align(BiasAlignment((nodes[i].first-.5f)/.345f,(nodes[i].second-.5f)/.408f))
                        .clickable(onClick=entry.second),horizontalAlignment=Alignment.CenterHorizontally) {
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
            Row(Modifier.padding(horizontal=17.dp,vertical=4.dp).fillMaxWidth().background(Color(0xFF152537),CardForm)
                .clickable {read(book,parsed)}.padding(13.dp), verticalAlignment=Alignment.CenterVertically) {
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
        items(recent){ show -> StoryRow("继续观看",show.name,show.seen.orEmpty(),Icons.Outlined.PlayArrow,{watch(show)}){ ShowArt(show,Modifier.fillMaxSize()) } }
        items(active){ book -> StoryRow("已读 ${library.progressFor(book.id)}%",book.title,book.author,Icons.Outlined.MenuBook,{ read(book,null) }){ Binding(book,Modifier.fillMaxSize()) } }
    }
    deleting?.let { mark -> AlertDialog(onDismissRequest={deleting=null},title={Text("移除这条记录？")},
        confirmButton={TextButton(onClick={library.removeMark(mark);rev++;deleting=null}){Text("移除")}},
        dismissButton={TextButton(onClick={deleting=null}){Text("取消")}}) }
}