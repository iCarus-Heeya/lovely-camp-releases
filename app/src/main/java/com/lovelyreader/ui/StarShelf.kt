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
import androidx.compose.ui.layout.layout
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
        drawLine(Mist.copy(.25f),Offset(r,y),Offset(size.width-r,y),stroke,StrokeCap.Round)
        if (end>r) drawLine(accent,Offset(r,y),Offset(end,y),stroke,StrokeCap.Round)
        for (i in 1..3) {
            val x=r+(size.width-2*r)*i/4
            drawCircle(if(x<end) accent else Mist.copy(.49f),r*.48f,Offset(x,y))
        }
        drawCircle(accent,r,Offset(end,y))
        drawCircle(NightSky,r*.5f,Offset(end,y))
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
    val orders = remember { listOf("加入时间","阅读进度","书名") }
    val activeIds by library.downloadingBookIds.collectAsState()
    val selection = remember(books, lead, filter, statuses) {
        shelfSelection(books, lead, filter, library::progressFor)
    }
    val feature = selection.feature
    val remain = selection.other
    val loneCover = !showList && remain.size == 1
    val columns = if (showList || loneCover) GridCells.Fixed(1) else GridCells.Adaptive(88.dp)
    val accent = Gold
    val light = rememberJacketLight(feature)
    val largeType = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
    LazyVerticalGrid(state=grid,columns=columns,
        contentPadding=PaddingValues(start=18.dp,end=18.dp,bottom=22.dp),
        horizontalArrangement=Arrangement.spacedBy(15.dp), verticalArrangement=Arrangement.spacedBy(10.dp),
        modifier=Modifier.fillMaxSize().background(NightSky)) {
        item(span={ GridItemSpan(maxLineSpan) }) {
            Column {
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.matchParentSize().layout { measurable, constraints ->
                        val edge = 18.dp.roundToPx()
                        val scene = measurable.measure(constraints.offset(horizontal=edge*2))
                        layout(scene.width-edge*2,scene.height) { scene.placeRelative(-edge,0) }
                    }.graphicsLayer {
                        if (!still && grid.firstVisibleItemIndex == 0) {
                            translationY = grid.firstVisibleItemScrollOffset * .16f
                        }
                    }) { LibraryLake(light, centered = feature == null) }
                    Column(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(top=7.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Word("书架",if(largeType)22 else 28,Cloud,Modifier.weight(1f),brush=true)
                            Orb(Icons.Outlined.Search,"找书",action=search)
                            Capsule("导入",Cloud.copy(.10f),Cloud,Icons.Outlined.Add,action=pickText)
                        }
                        val height = if (compact) 201.dp else 216.dp
                        Box(Modifier.fillMaxWidth().heightIn(min=height)
                            .campScene(feature?.id ?: filter, animateInitial=false),
                            contentAlignment=Alignment.Center) {
                            if (feature == null) {
                                val empty = books.isEmpty()
                                Column(Modifier.fillMaxWidth().padding(vertical=18.dp),
                                    horizontalAlignment=Alignment.CenterHorizontally,
                                    verticalArrangement=Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Outlined.AutoStories,null,Modifier.size(32.dp),Gold)
                                    Word(when {
                                        empty -> "第一本，想读什么？"
                                        filter==1 -> "还没有在读的书"
                                        filter==2 -> "还没有本机读本"
                                        else -> "还没有读完的书"
                                    },24,Cloud,lines=2,brush=true,center=true)
                                    if(empty) Capsule("找书与排行榜",Gold,NightSky,Icons.Outlined.Search,action=search)
                                    else if(filter==2) Capsule("导入本机 TXT",Gold,NightSky,Icons.Outlined.Add,action=pickText)
                                    else Capsule("回到全部",Gold,NightSky) { filter=0 }
                                }
                            } else {
                                val position = library.lastReadPositionFor(feature.id)
                                val place = shelfPlace(position, LocalStars.current.lastChapter(feature.id))
                                val state = statuses[feature.id]
                                val active = feature.id in activeIds
                                val percent = position?.percent ?: 0
                                Row(Modifier.fillMaxWidth().combinedClickable(
                                    onClick={open(feature)},onLongClick={manage(feature)},onLongClickLabel="管理与换封面")
                                    .padding(vertical=9.dp),horizontalArrangement=Arrangement.spacedBy(19.dp),
                                    verticalAlignment=Alignment.CenterVertically) {
                                    Box(Modifier.weight(.39f).widthIn(max=143.dp),contentAlignment=Alignment.Center) {
                                        Box(Modifier.widthIn(max=if(compact) 106.dp else 126.dp)
                                            .aspectRatio(.71f).padding(3.dp).graphicsLayer {
                                                val dy = if (still || grid.firstVisibleItemIndex != 0) 0f
                                                    else (grid.firstVisibleItemScrollOffset/size.height.coerceAtLeast(1f)).coerceIn(0f,1f)
                                                rotationZ = -6f+5f*dy
                                                translationY = size.height * dy * .065f
                                            }) {
                                            Binding(feature,Modifier.fillMaxSize().artOrigin("book:"+feature.id),flatShadow=true,onArtwork=light.accept)
                                            Box(Modifier.align(Alignment.TopEnd).padding(end=13.dp)
                                                .size(11.dp,23.dp).silkRibbon())
                                        }
                                    }
                                    Column(Modifier.weight(.61f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment=Alignment.CenterVertically) {
                                            Box(Modifier.size(6.dp).background(Gold,CircleShape))
                                            Spacer(Modifier.width(6.dp))
                                            Word(when {
                                                active -> "正在下载"
                                                state?.state==DownloadState.Failed -> "下载未完成"
                                                percent==100 -> "已读完"
                                                place!=null -> "上次读到"
                                                else -> "未读"
                                            },12,Gold,Modifier.weight(1f),bold=true)
                                            Orb(Icons.Outlined.MoreHoriz,"管理这本书",Gold){manage(feature)}
                                        }
                                        Word(feature.title,if(largeType || feature.title.length>8) 22 else 27,
                                            Cloud,lines=2,brush=true)
                                        Word(place ?: feature.author.ifBlank { "我的藏书" },13,Mist,lines=2)
                                        if (active) {
                                            val fraction=state?.transferFraction()
                                            if(fraction!=null) LinearProgressIndicator(progress={fraction},
                                                Modifier.fillMaxWidth(),color=Gold,trackColor=Cloud.copy(.12f))
                                            else if (!still) LinearProgressIndicator(Modifier.fillMaxWidth(),color=Gold)
                                            Word(state?.transferLabel() ?: "正在连接书源…",13,Cloud,lines=3)
                                        } else {
                                            Row(verticalAlignment=Alignment.CenterVertically,
                                                horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                                ReadingTrail(percent,Gold,Modifier.weight(1f))
                                                Word("$percent%",12,Gold)
                                            }
                                            val label=when(state?.state) {
                                                DownloadState.Failed -> "重试下载"
                                                DownloadState.Downloading,DownloadState.NotStarted -> "继续下载"
                                                else -> if(place!=null) "继续阅读" else "开始阅读"
                                            }
                                            Capsule(label,Gold,NightSky,Icons.Outlined.MenuBook,Modifier.fillMaxWidth()) { open(feature) }
                                            if(state?.state==DownloadState.Failed) Word(state.message,12,CampWarning,lines=2)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (books.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().clip(CardForm).background(Cloud.copy(.065f))
                        .border(.7.dp,Gold.copy(.16f),CardForm),verticalAlignment=Alignment.CenterVertically) {
                        listOf("漫游书架" to Icons.Outlined.AutoStories, "书签与摘录" to Icons.Outlined.Bookmarks).forEachIndexed { i,p ->
                            if(i==1) Box(Modifier.width(1.dp).height(21.dp).background(Cloud.copy(.17f)))
                            Row(Modifier.weight(1f).heightIn(min=48.dp)
                                .campClick(action=if(i==0) roam else marks).padding(vertical=10.dp),
                                horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                                Icon(p.second,null,Modifier.size(18.dp),Gold)
                                Word("  "+p.first,14,Cloud,lines=2)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top=5.dp),verticalAlignment=Alignment.CenterVertically) {
                        CampTabs(labels,filter,{
                            filter=it
                            grid.requestScrollToItem(0)
                        },Modifier.weight(1f),Gold,Mist,textSize=14)
                        Box {
                            Orb(Icons.Outlined.Sort,"排序",Mist){order=true}
                            DropdownMenu(expanded=order,onDismissRequest={order=false},
                                shape=CardForm,containerColor=CampPanel,shadowElevation=9.dp) {
                                orders.forEachIndexed { i,item ->
                                    val selectedOrder=i==sort.ordinal
                                    DropdownMenuItem(text={Word(item,15,if(selectedOrder) Gold else Cloud,bold=selectedOrder)},
                                        modifier=Modifier.semantics { selected=selectedOrder },
                                        trailingIcon={if(selectedOrder) Icon(Icons.Outlined.Check,null,tint=Gold)},
                                        onClick={ library.setShelfSortMode(ShelfSortMode.entries[i]); order=false })
                                }
                            }
                        }
                        Orb(if(list) Icons.Outlined.GridView else Icons.Outlined.ViewList,"切换书架布局",Mist){list=!list}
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
            if(loneCover) Row(card.fillMaxWidth().clip(CardForm).background(CampPanel).padding(12.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(15.dp)) {
                Binding(book,Modifier.size(76.dp,106.dp).artOrigin("book:"+book.id),flatShadow=true)
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Word(book.title,19,Cloud,lines=2,bold=true)
                    if(book.author.isNotBlank()) Word(book.author,13,Mist)
                    Word(info,13,Gold)
                }
                Orb(Icons.Outlined.MoreHoriz,"管理这本书",Mist){manage(book)}
            } else if(showList) Row(card.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                Binding(book,Modifier.size(53.dp,74.dp).artOrigin("book:"+book.id),flatShadow=true)
                Column(Modifier.weight(1f)) {
                    Word(book.title,17,Cloud,lines=2,bold=true)
                    Word(book.author,13,accent)
                    Word(info,12,Mist)
                }
                Orb(Icons.Outlined.MoreHoriz,"管理这本书",Cloud){manage(book)}
            } else Column(card,verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Binding(book,Modifier.fillMaxWidth().aspectRatio(.719f).artOrigin("book:"+book.id),flatShadow=true)
                Word(book.title,15,Cloud,lines=2,bold=true)
                Word(info,12,Mist)
            }
        }
        if (filter==0 && remain.isEmpty() && feature!=null) item(span={ GridItemSpan(maxLineSpan) }) {
            TextButton(onClick=search){ Word("去找本书",15,Gold) }
        }
    }
}

@Composable
internal fun Roam(books:List<Book>,back:()->Unit,open:(Book)->Unit,manage:(Book)->Unit) {
    val pager=rememberPagerState {books.size}
    val focus=books[pager.currentPage.coerceAtMost(books.lastIndex)]
    val scope=rememberCoroutineScope()
    val light = rememberJacketLight(focus)
    BoxWithConstraints(Modifier.fillMaxSize().background(NightSky)) {
    val compact = maxHeight < 600.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
    val coverWidth = (maxHeight * if (compact) .275f else .29f).coerceIn(112.dp,226.dp)
    LibraryLake(light, centered = true)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=12.dp),
        horizontalAlignment=Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
            Orb(Icons.Outlined.Close,"关闭漫游",Cloud,back)
            Word("漫游书架",24,Cloud,Modifier.weight(1f),brush=true,center=true)
            Orb(Icons.Outlined.Palette,"换封面",Cloud){manage(focus)}
        }
        val still = LocalStill.current
        BoxWithConstraints(Modifier.fillMaxWidth().heightIn(max=396.dp)) {
            val pad=maxOf(maxWidth*.21f,(maxWidth-coverWidth)/2f)
            HorizontalPager(pager,contentPadding=PaddingValues(horizontal=pad,vertical=if (compact) 9.dp else 16.dp),pageSpacing=5.dp,
                beyondViewportPageCount=1,key={books[it].id}) { i ->
                Binding(books[i],Modifier.fillMaxWidth().aspectRatio(.72f).artOrigin("book:"+books[i].id).graphicsLayer {
                    val dx=if (still) 0f else (pager.currentPage-i)+pager.currentPageOffsetFraction
                    rotationY=dx*22f
                    cameraDistance=12*density
                    scaleX=1-.21f*abs(dx).coerceAtMost(1f)
                    scaleY=scaleX
                    alpha=1-.55f*abs(dx).coerceAtMost(1f)
                }.campClick(if(i==pager.currentPage) "打开${books[i].title}" else "选中${books[i].title}") { if(i==pager.currentPage) open(books[i]) else scope.launch { pager.goTo(i,still) } },
                    onArtwork=if (i==pager.currentPage) light.accept else null)
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(18.dp)){
            StepOrb(Icons.Outlined.ChevronLeft,"上一本",Cloud,pager.currentPage>0){scope.launch{pager.goTo(pager.currentPage-1,still)}}
            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                PageBeads(pager,Gold,Cloud.copy(.23f))
                Word("${pager.currentPage+1}   /   ${books.size}",13,Cloud)
            }
            StepOrb(Icons.Outlined.ChevronRight,"下一本",Cloud,pager.currentPage<books.lastIndex){scope.launch{pager.goTo(pager.currentPage+1,still)}}
        }
        Word(focus.title,25,Cloud,Modifier.campScene(focus.id,animateInitial=false)
            .campClick("打开这本书"){ open(focus) }.padding(horizontal=22.dp,vertical=7.dp),lines=2,brush=true,center=true)
        Word(focus.author,14,Gold)
        Spacer(Modifier.height(13.dp))
        Capsule("打开这本书",Gold,NightSky,Icons.Outlined.MenuBook){open(focus)}
        val text=remember(focus.id,focus.summary) {
            focus.summary.lineSequence().map { it.trim() }
                .dropWhile { it.isBlank() || it=="作者："+focus.author || it.contains(focus.title) && it.length<focus.title.length+8 }
                .filter { it.isNotBlank() }.joinToString("  ")
        }
        if(text.isNotBlank()) Word(text,14,Mist,Modifier.padding(horizontal=28.dp,vertical=13.dp),lines=if(compact) 2 else 3)
    }
}
}
