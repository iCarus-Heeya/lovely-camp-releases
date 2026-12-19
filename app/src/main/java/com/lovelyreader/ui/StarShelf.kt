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
import androidx.compose.material.icons.outlined.Check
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lovelyreader.domain.Book
import com.lovelyreader.ui.video.*
import kotlin.math.*
import kotlinx.coroutines.launch

internal fun BookDownloadStatus.transferLabel(): String = when {
    downloadedBytes > 0L -> buildString {
        append("已收 " + formatByteCount(downloadedBytes))
        if (totalBytes > 0L) append(" / " + formatByteCount(totalBytes))
        if (speedBytesPerSecond > 0L) append(" · " + formatSpeed(speedBytesPerSecond))
    }
    totalChapters > 1 -> "已收 $downloadedChapters / $totalChapters 章"
    message.contains("缓存") -> message
    else -> "正在连接书源…"
}

private fun Modifier.silkRibbon() = drawWithCache {
    val w = size.width
    val h = size.height
    val tab = Path().apply {
        moveTo(0f,0f)
        lineTo(w,0f)
        lineTo(w,h)
        lineTo(w/2,h*.8f)
        lineTo(0f,h)
        close()
    }
    val silk = Brush.horizontalGradient(listOf(Color(0xFF993632),Color(0xFFD7684D),Color(0xFF9E342B)))
    onDrawBehind {
        drawPath(tab,silk)
        drawLine(Gold.copy(.68f),Offset(w*.15f,h*.09f),Offset(w*.85f,h*.09f),.65.dp.toPx())
        drawCircle(Gold,w*.13f,Offset(w*.5f,h*.63f))
    }
}

@Composable
private fun ReadingTrail(value:Int, accent:Color, modifier: Modifier) {
    val fraction=animateFloatAsState(value.coerceIn(0,100)/100f,
        tween(if(LocalStill.current)0 else 260,easing=CampEase),label="书架阅读进度")
    Canvas(modifier.height(14.dp)) {
        val r=minOf(4.dp.toPx(),size.width/2)
        val y=center.y
        val end=r+(size.width-2*r)*fraction.value
        val stroke=2.dp.toPx()
        drawLine(Pine.copy(.14f),Offset(r,y),Offset(size.width-r,y),stroke,StrokeCap.Round)
        if (end>r) drawLine(accent,Offset(r,y),Offset(end,y),stroke,StrokeCap.Round)
        for (i in 1..3) {
            val x=r+(size.width-2*r)*i/4
            drawCircle(if(x<end) accent else Pine.copy(.29f),r*.48f,Offset(x,y))
        }
        drawCircle(accent,r,Offset(end,y))
        drawCircle(Gold,r*.5f,Offset(end,y))
    }
}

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
    val still=LocalStill.current
    val labels = remember { listOf("全部","在读","本机","读完") }
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    // Change the column count, never the span of a book already measured in
    // this grid. Switching rows back to covers otherwise reuses stale spans.
    val showList = list
    val columns = if (showList) GridCells.Fixed(1) else GridCells.Adaptive(88.dp)
    val orders = remember { listOf("加入时间","阅读进度","书名") }
    val remain = books.filter { book -> when(filter) {
        1 -> library.progressFor(book.id) in 1..99
        2 -> LOCAL_TXT in book.sourceIds
        3 -> library.progressFor(book.id) == 100
        else -> book.id != lead?.id
    } }
    val ink=com.lovelyreader.ui.theme.appColors()
    val accent=if (library.appTheme.collectAsState().value==com.lovelyreader.domain.AppTheme.Warm) Jade else ink.roseDust
    LazyVerticalGrid(state=grid,columns=columns,contentPadding=PaddingValues(start=18.dp,end=18.dp,top=9.dp,bottom=22.dp),
        horizontalArrangement=Arrangement.spacedBy(15.dp), verticalArrangement=Arrangement.spacedBy(12.dp),
        modifier=Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ink.cream,Rice,ink.paper)))) {
        item(span={ GridItemSpan(maxLineSpan) }) {
            Column {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Word("我的书架",26,Pine,Modifier.weight(1f),bold=true)
                    Orb(Icons.Outlined.Search,"找书",Pine,search)
                    Capsule("导入",Color.Transparent,Pine,Icons.Outlined.Add,action=pickText)
                }
                // The categories stay under the heading even when the reading hero is filtered out.
                if (lead!=null) {
                    Row(Modifier.fillMaxWidth().padding(top=4.dp),verticalAlignment=Alignment.CenterVertically) {
                        CampTabs(labels,filter,{
                            filter=it
                            grid.requestScrollToItem(0)
                        },Modifier.weight(1f),accent,Pine.copy(.69f),textSize=14)
                        Box {
                            Orb(Icons.Outlined.Sort,"排序",Pine){order=true}
                            DropdownMenu(expanded=order,onDismissRequest={order=false},
                                shape=CardForm,containerColor=ink.paper,shadowElevation=9.dp){
                                orders.forEachIndexed { i,item ->
                                    val selectedOrder=i==sort.ordinal
                                    DropdownMenuItem(text={ Word(item,15,if(selectedOrder) accent else Pine,bold=selectedOrder) },
                                        modifier=Modifier.semantics { selected=selectedOrder },
                                        trailingIcon={if(selectedOrder) Icon(Icons.Outlined.Check,null,tint=accent)},
                                        onClick={library.setShelfSortMode(ShelfSortMode.entries[i]);order=false})
                                }
                            }
                        }
                        Orb(if(list) Icons.Outlined.GridView else Icons.Outlined.ViewList,"切换书架布局",Pine){list=!list}
                    }
                }
                Spacer(Modifier.height(if(compact) 7.dp else 14.dp))
                if (lead==null) Column(Modifier.fillMaxWidth().padding(vertical=24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.AutoStories,null,Modifier.size(55.dp),accent)
                    Word("第一本，想读什么？",22,Pine,Modifier.padding(vertical=14.dp))
                    Capsule("找书与排行榜",accent,Color.White,Icons.Outlined.Search,action=search)
                    TextButton(onClick=pickText){Word("也可以导入本机 TXT",14,accent)}
                } else {
                    if (filter == 0) {
                        val progress=library.progressFor(lead.id)
                        val state=statuses[lead.id]
                        val active = lead.id in library.downloadingBookIds.collectAsState().value
                        val caption = when {
                            active -> "正在下载"
                            state?.state==DownloadState.Failed -> "下载未完成"
                            progress==100 -> "已读完"
                            progress>0 -> "正在读"
                            else -> "未读"
                        }
                        Row(Modifier.fillMaxWidth().campScene(lead.id, animateInitial=false)
                            .combinedClickable(onClick={open(lead)},onLongClick={manage(lead)},onLongClickLabel="管理与换封面")
                            .padding(vertical=if(compact) 4.dp else 10.dp),horizontalArrangement=Arrangement.spacedBy(18.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.weight(if(compact) .38f else .43f).aspectRatio(.72f).padding(5.dp).rotate(-7f)) {
                                Binding(lead,Modifier.fillMaxSize(),flatShadow=true)
                                Box(Modifier.align(Alignment.TopEnd).padding(end=13.dp).size(11.dp,23.dp).silkRibbon())
                            }
                            Column(Modifier.weight(.57f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically) {
                                        Box(Modifier.size(6.dp).background(accent,CircleShape))
                                        Spacer(Modifier.width(6.dp))
                                        Word(caption,12,accent,lines=2,bold=true)
                                    }
                                    Icon(Icons.Outlined.MoreHoriz,"管理这本书",Modifier.size(48.dp).clip(CircleShape).campClick{manage(lead)}.padding(12.dp),accent)
                                }
                                Word(lead.title,24,Pine,lines=2,bold=true)
                                Word(lead.author,13,Pine.copy(.77f))
                                if (active && state != null) {
                                    val fraction = state.transferFraction()
                                    if (fraction != null)
                                        LinearProgressIndicator(progress={fraction},modifier=Modifier.fillMaxWidth(),color=accent,trackColor=accent.copy(.12f))
                                    else if (!LocalStill.current) LinearProgressIndicator(modifier=Modifier.fillMaxWidth(),color=accent,trackColor=accent.copy(.12f))
                                    Word(state.transferLabel(),13,Pine,lines=3)
                                } else Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                    ReadingTrail(progress,accent,Modifier.weight(1f))
                                    Word("$progress%",12,Pine)
                                }
                                val button=when(state?.state) {
                                    DownloadState.Failed->"重试下载"
                                    DownloadState.Downloading-> "继续下载"
                                    DownloadState.NotStarted->"继续下载"
                                    else-> if(progress>0)"继续阅读" else "开始阅读"
                                }
                                if (!active) Capsule(button,accent,Color.White,Icons.Outlined.ArrowForward,action={open(lead)})
                                if(state?.state==DownloadState.Failed) Word(state.message,12,Color(0xFF994E3C),lines=2)
                            }
                        }
                        Spacer(Modifier.height(if(compact) 9.dp else 16.dp))
                    }
                    Row(Modifier.fillMaxWidth().clip(CardForm).background(accent.copy(.068f)),
                        verticalAlignment=Alignment.CenterVertically) {
                        listOf("漫游书架" to Icons.Outlined.AutoStories, "书签与摘录" to Icons.Outlined.Bookmarks).forEachIndexed { i,p ->
                            if(i==1) Box(Modifier.width(1.dp).height(22.dp).background(accent.copy(.2f)))
                            Row(Modifier.weight(1f).heightIn(min=48.dp).campClick(action=if(i==0) roam else marks).padding(vertical=12.dp),
                                horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                                Icon(p.second,null,Modifier.size(18.dp),accent)
                                Word("  "+p.first,14,Pine,lines=2,bold=true)
                            }
                        }
                    }

                }
            }
        }
        items(remain, key = { it.id }, contentType = { if (showList) "list" else "shelf" }) { book ->
            val state=statuses[book.id]
            val percent=library.progressFor(book.id)
            val info=when(state?.state) {
                DownloadState.Downloading -> state.transferLabel()
                DownloadState.Failed -> "点击重试"
                DownloadState.NotStarted -> "继续下载"
                else -> if(percent==0) "未读" else if(percent==100)"读完" else "已读 $percent%"
            }
            val motion=if(still)Modifier else Modifier.animateItem(fadeInSpec=null,
                placementSpec=tween(215,easing=CampEase),fadeOutSpec=null)
            val card=motion.combinedClickable(onClick={open(book)},onLongClick={manage(book)},onLongClickLabel="管理与换封面")
            if(showList) Row(card.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                Binding(book,Modifier.size(53.dp,74.dp),flatShadow=true)
                Column(Modifier.weight(1f)) {
                    Word(book.title,17,Pine,lines=2,bold=true)
                    Word(book.author,13,accent)
                    Word(info,12,Pine.copy(.7f))
                }
                Orb(Icons.Outlined.MoreHoriz,"管理这本书",Pine){manage(book)}
            } else Column(card,verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Binding(book,Modifier.fillMaxWidth().aspectRatio(.719f),flatShadow=true)
                Word(book.title,15,Pine,lines=2,bold=true)
                Word(info,12,Pine.copy(.68f))
            }
        }
        if (remain.isEmpty() && lead!=null) item(span={GridItemSpan(maxLineSpan)}) {
            if (filter==0) TextButton(onClick=search){ Word("去找本书",15,accent) }
            else ExploreNotice(when(filter) {
                1 -> "还没有在读的书"
                2 -> "还没有本机读本"
                else -> "暂时没有读完的书"
            }, if(filter==2) "从设备里选择一份 TXT，导入后就能离线阅读。" else "",
                if(filter==2) "导入 TXT" else "回到全部",icon=Icons.Outlined.AutoStories,
                click=if(filter==2) pickText else { { filter=0 } })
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
        val still = LocalStill.current
        BoxWithConstraints(Modifier.fillMaxWidth().heightIn(max=396.dp)) {
            val pad=(maxWidth*.21f).coerceAtLeast((maxWidth-248.dp)/2f)
            HorizontalPager(pager,contentPadding=PaddingValues(horizontal=pad,vertical=25.dp),pageSpacing=5.dp,
                beyondViewportPageCount=1,key={books[it].id}) { i ->
                Binding(books[i],Modifier.fillMaxWidth().aspectRatio(.72f).graphicsLayer {
                    val dx=if (still) 0f else (pager.currentPage-i)+pager.currentPageOffsetFraction
                    rotationY=dx*22f
                    cameraDistance=12*density
                    scaleX=1-.21f*abs(dx).coerceAtMost(1f)
                    scaleY=scaleX
                    alpha=1-.55f*abs(dx).coerceAtMost(1f)
                }.campClick(if(i==pager.currentPage) "打开${books[i].title}" else "选中${books[i].title}") { if(i==pager.currentPage) open(books[i]) else scope.launch { pager.goTo(i,still) } })
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(18.dp)){
            StepOrb(Icons.Outlined.ChevronLeft,"上一本",Pine,pager.currentPage>0){scope.launch{pager.goTo(pager.currentPage-1,still)}}
            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                PageBeads(pager,Jade,Pine.copy(.23f))
                Word("${pager.currentPage+1}   /   ${books.size}",13,Pine)
            }
            StepOrb(Icons.Outlined.ChevronRight,"下一本",Pine,pager.currentPage<books.lastIndex){scope.launch{pager.goTo(pager.currentPage+1,still)}}
        }
        Word(focus.title,25,Pine,Modifier.campScene(focus.id,animateInitial=false).padding(horizontal=22.dp,vertical=7.dp),lines=2,bold=true,center=true)
        Word(focus.author,14,Jade)
        Word(focus.summary,15,Pine,Modifier.padding(horizontal=28.dp,vertical=16.dp),lines=3)
        Capsule("打开这本书",Jade,Color.White,Icons.Outlined.MenuBook){open(focus)}
    }
}