package com.lovelyreader.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lovelyreader.domain.Book
import com.lovelyreader.ui.video.*
import kotlin.math.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfPage(books:List<Book>, lead:Book?, library:LibraryViewModel, open:(Book)->Unit, search:()->Unit,
                       pickText:()->Unit, roam:()->Unit, marks:()->Unit, manage:(Book)->Unit) {
    val statuses by library.downloadStatuses.collectAsState()
    val sort by library.shelfSortMode.collectAsState()
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var list by rememberSaveable { mutableStateOf(false) }
    var order by remember { mutableStateOf(false) }
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 690
    val labels = listOf("全部","在读","本机","读完")
    val orders = listOf("加入时间","阅读进度","书名")
    val remain = books.filter { book -> when(filter) {
        1 -> library.progressFor(book.id) in 1..99
        2 -> LOCAL_TXT in book.sourceIds
        3 -> library.progressFor(book.id) == 100
        else -> book.id != lead?.id
    } }
    val ink=com.lovelyreader.ui.theme.appColors()
    val accent=if (library.appTheme.collectAsState().value==com.lovelyreader.domain.AppTheme.Warm) Jade else ink.roseDust
    LazyVerticalGrid(columns=GridCells.Adaptive(88.dp),contentPadding=PaddingValues(start=18.dp,end=18.dp,top=9.dp,bottom=22.dp),
        horizontalArrangement=Arrangement.spacedBy(15.dp), verticalArrangement=Arrangement.spacedBy(12.dp),
        modifier=Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ink.cream,Rice,ink.paper)))) {
        item(span={ GridItemSpan(maxLineSpan) }) {
            Column {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Word("我的书架",26,Pine,Modifier.weight(1f),bold=true)
                    Orb(Icons.Outlined.Search,"找书",Pine,search)
                    Capsule("导入",Color.Transparent,Pine,Icons.Outlined.Add,action=pickText)
                }
                Spacer(Modifier.height(if(compact) 7.dp else 14.dp))
                if (lead==null) Column(Modifier.fillMaxWidth().padding(vertical=24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.AutoStories,null,Modifier.size(55.dp),accent)
                    Word("第一本，想读什么？",22,Pine,Modifier.padding(vertical=14.dp))
                    Capsule("找书与排行榜",accent,Color.White,Icons.Outlined.Search,action=search)
                    TextButton(onClick=pickText){Word("也可以导入本机 TXT",14,accent)}
                } else {
                    val progress=library.progressFor(lead.id)
                    val state=statuses[lead.id]
                    Row(Modifier.fillMaxWidth().padding(vertical=if(compact) 4.dp else 10.dp),horizontalArrangement=Arrangement.spacedBy(18.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.weight(if(compact) .38f else .43f).aspectRatio(.72f).padding(5.dp).rotate(-7f)
                            .combinedClickable(onClick={open(lead)},onLongClick={manage(lead)})) {
                            Binding(lead,Modifier.fillMaxSize())
                            Box(Modifier.align(Alignment.TopEnd).padding(end=13.dp).size(11.dp,23.dp).background(Color(0xFFA0382F)))
                        }
                        Column(Modifier.weight(.57f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Word(if(progress==100)"已读完" else "正在读",12,accent,Modifier.weight(1f))
                                Icon(Icons.Outlined.MoreHoriz,"管理这本书",Modifier.size(32.dp).clickable{manage(lead)}.padding(4.dp),accent)
                            }
                            Word(lead.title,24,Pine,lines=2,bold=true)
                            Word(lead.author,13,Pine.copy(.77f))
                            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.weight(1f).height(3.dp).background(Pine.copy(.14f),CircleShape)) {
                                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress/100f).background(accent,CircleShape))
                                }
                                Word("$progress%",12,Pine)
                            }
                            val button=when(state?.state) {
                                DownloadState.Failed->"重试下载"
                                DownloadState.Downloading-> "下载中 ${state.percent}%"
                                DownloadState.NotStarted->"继续下载"
                                else-> if(progress>0)"继续阅读" else "开始阅读"
                            }
                            Capsule(button,accent,Color.White,Icons.Outlined.ArrowForward,action={open(lead)})
                            if(state?.state==DownloadState.Failed) Word(state.message,12,Color(0xFF994E3C),lines=2)
                        }
                    }
                    Spacer(Modifier.height(if(compact) 9.dp else 16.dp))
                    Row(Modifier.fillMaxWidth().clip(CardForm).background(ink.paper).border(.8.dp,Pine.copy(.14f),CardForm)) {
                        listOf("漫游书架" to Icons.Outlined.AutoStories, "书签与摘录" to Icons.Outlined.Bookmarks).forEachIndexed { i,p ->
                            Row(Modifier.weight(1f).clickable(onClick=if(i==0) roam else marks).padding(vertical=15.dp),
                                horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                                Icon(p.second,null,Modifier.size(18.dp),accent)
                                Word("  "+p.first,14,Pine)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top=10.dp),verticalAlignment=Alignment.CenterVertically) {
                        labels.forEachIndexed { i,v ->
                            Column(Modifier.weight(1f).clickable{ filter=i }.padding(vertical=9.dp)) {
                                Word(v,if (i==filter)16 else 14, if(i==filter) accent else Pine.copy(.66f),bold=i==filter)
                                Box(Modifier.padding(top=4.dp).size(25.dp,2.dp).background(if(i==filter) accent else Color.Transparent))
                            }
                        }
                        Box {
                            Orb(Icons.Outlined.Sort,"排序",Pine){order=true}
                            DropdownMenu(expanded=order,onDismissRequest={order=false}){
                                orders.forEachIndexed { i,item ->
                                    DropdownMenuItem(text={Text((if(i==sort.ordinal)"✓  " else "")+item)},
                                        onClick={library.setShelfSortMode(ShelfSortMode.entries[i]);order=false})
                                }
                            }
                        }
                        Orb(if(list) Icons.Outlined.GridView else Icons.Outlined.ViewList,"切换书架布局",Pine){list=!list}
                    }
                }
            }
        }
        items(remain,key={it.id}, span={ GridItemSpan(if(list) maxLineSpan else 1) }) { book ->
            val state=statuses[book.id]
            val percent=library.progressFor(book.id)
            val info=when(state?.state) {
                DownloadState.Downloading -> "下载中 ${state.percent}%"
                DownloadState.Failed -> "点击重试"
                DownloadState.NotStarted -> "继续下载"
                else -> if(percent==0) "未读" else if(percent==100)"读完" else "已读 $percent%"
            }
            val card=Modifier.combinedClickable(onClick={open(book)},onLongClick={manage(book)},onLongClickLabel="管理与换封面")
            if(list) Row(card.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                Binding(book,Modifier.size(53.dp,74.dp))
                Column(Modifier.weight(1f)) {
                    Word(book.title,17,Pine,bold=true)
                    Word(book.author,13,accent)
                    Word(info,12,Pine.copy(.7f))
                }
                Orb(Icons.Outlined.MoreHoriz,"管理这本书",Pine){manage(book)}
            } else Column(card,verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Binding(book,Modifier.fillMaxWidth().aspectRatio(.719f))
                Word(book.title,15,Pine,bold=true)
                Word(info,12,Pine.copy(.68f))
            }
        }
        if (remain.isEmpty() && lead!=null) item(span={GridItemSpan(maxLineSpan)}) {
            TextButton(onClick=if(filter==2) pickText else search){ Word(if(filter==2)"导入本地读本" else "去找本书",15,accent) }
        }
    }
}

@Composable
internal fun Roam(books:List<Book>,back:()->Unit,open:(Book)->Unit,manage:(Book)->Unit) {
    val pager=rememberPagerState {books.size}
    val focus=books[pager.currentPage.coerceAtMost(books.lastIndex)]
    val scope=rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=12.dp),
        horizontalAlignment=Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
            Orb(Icons.Outlined.Close,"关闭漫游",Pine,back)
            Word("漫游书架",22,Pine,Modifier.weight(1f),bold=true,center=true)
            Orb(Icons.Outlined.Palette,"换封面",Pine){manage(focus)}
        }
        BoxWithConstraints(Modifier.fillMaxWidth().heightIn(max=396.dp)) {
            val pad=(maxWidth*.21f).coerceAtLeast((maxWidth-248.dp)/2f)
            HorizontalPager(pager,contentPadding=PaddingValues(horizontal=pad,vertical=25.dp),pageSpacing=5.dp,
                beyondViewportPageCount=1,key={books[it].id}) { i ->
                Binding(books[i],Modifier.fillMaxWidth().aspectRatio(.72f).graphicsLayer {
                    val dx=(pager.currentPage-i)+pager.currentPageOffsetFraction
                    rotationY=dx*22f
                    cameraDistance=12*density
                    scaleX=1-.21f*abs(dx).coerceAtMost(1f)
                    scaleY=scaleX
                    alpha=1-.55f*abs(dx).coerceAtMost(1f)
                }.clickable { if(i==pager.currentPage) open(books[i]) else scope.launch { pager.animateScrollToPage(i) } })
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(18.dp)){
            Orb(Icons.Outlined.ChevronLeft,"上一本",Pine){scope.launch{pager.animateScrollToPage((pager.currentPage-1).coerceAtLeast(0))}}
            Word("${pager.currentPage+1}   /   ${books.size}",13,Pine)
            Orb(Icons.Outlined.ChevronRight,"下一本",Pine){scope.launch{pager.animateScrollToPage((pager.currentPage+1).coerceAtMost(books.lastIndex))}}
        }
        Word(focus.title,25,Pine,Modifier.padding(horizontal=22.dp,vertical=7.dp),lines=2,bold=true,center=true)
        Word(focus.author,14,Jade)
        Word(focus.summary,15,Pine,Modifier.padding(horizontal=28.dp,vertical=16.dp),lines=3)
        Capsule("打开这本书",Jade,Color.White,Icons.Outlined.MenuBook){open(focus)}
    }
}