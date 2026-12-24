package com.lovelyreader.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lovelyreader.R
import kotlinx.coroutines.launch
import kotlin.math.*

import com.lovelyreader.domain.Book
import com.lovelyreader.domain.BookDetail
import com.lovelyreader.domain.RankingPeriod
import com.lovelyreader.domain.SearchResult
import com.lovelyreader.domain.SourceCapability

private enum class BookLane(val heading: String) {
    Query("找书"), Picks("首页精选"), Roam("随便看看")
}

internal enum class FieldKind(val label:String) { Both("综合"), Title("书名"), Author("作者") }

internal fun matchesBook(title:String, author:String, input:String, field:FieldKind):Boolean {
    val q=input.trim()
    if(q.isEmpty()) return false
    return (field!=FieldKind.Author && title.contains(q,true)) ||
        (field!=FieldKind.Title && author.contains(q,true))
}

internal val bookSourceNames=mapOf("ixdzs" to "爱下电子书", "ijjxs" to "久久小说下载网",
    "qisuwang" to "奇书网","qinkan" to "勤看小说","zxcs" to "知轩藏书")

// Session only. Never add test content, book bodies or direct download links.
internal fun indexCatalog(previous: List<SearchResult>, fresh: List<SearchResult>): List<SearchResult> =
    (fresh + previous).distinctBy { it.sourceId to it.bookUrl }.take(480)

internal fun cachedSuggestions(catalog: List<SearchResult>, current: List<SearchResult>, term: String, field: FieldKind): List<SearchResult> {
    if (term.isBlank()) return emptyList()
    val shown = current.mapTo(hashSetOf()) { it.title to it.author }
    return catalog.asSequence().filter { matchesBook(it.title,it.author,term,field) && shown.add(it.title to it.author) }
        .take(8).toList()
}

private fun topicIcon(topic:String):ImageVector = when(topic) {
    "言情" -> Icons.Outlined.FavoriteBorder
    "现代都市" -> Icons.Outlined.LocationCity
    "玄幻奇幻" -> Icons.Outlined.AutoAwesome
    "武侠仙侠" -> Icons.Outlined.Landscape
    "历史军事" -> Icons.Outlined.AccountBalance
    "游戏竞技" -> Icons.Outlined.SportsEsports
    "科幻世界" -> Icons.Outlined.RocketLaunch
    "灵异神怪" -> Icons.Outlined.DarkMode
    else -> Icons.Outlined.AutoStories
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    results:List<SearchResult>, rankingResults:List<SearchResult>, randomResults:List<SearchResult>,
    categories:List<String>, romanceCategories:List<String>, message:String, isSearching:Boolean,
    isLoadingRanking:Boolean, isLoadingRandom:Boolean, isRandomExhausted:Boolean,
    rankingMessage:String, randomMessage:String, searchHistory:List<String>, initialQuery:String="",
    onBack:()->Unit, onSearch:(String)->Unit, onRankingChanged:(RankingPeriod,String)->Unit,
    onRandomBrowse:(String)->Unit, onRestartRandomBrowse:(String)->Unit, onOpenResult:(SearchResult)->Unit,
    onAddResultToShelf:(SearchResult)->Unit, onSearchModeChanged:(String)->Unit, onCancelDiscoveryLoads:()->Unit,
    shelf:List<Book> = emptyList(), onBook:(Book)->Unit = {}, onClearHistory:()->Unit={},
    sourceStatus:Map<String,String> = emptyMap(), retrySource:(String)->Unit = {},
    catalog: List<SearchResult> = emptyList(), retryPicks:(String)->Unit = {},
    transfers: Map<String, BookDownloadStatus> = emptyMap(), activeTransfers: Set<String> = emptySet(),
    goToShelf: (() -> Unit)? = null, inFront:Boolean=true
) {
    var value by rememberSaveable(initialQuery) { mutableStateOf(initialQuery) }
    var submitted by rememberSaveable(initialQuery) { mutableStateOf(initialQuery) }
    var lane by rememberSaveable(initialQuery) { mutableStateOf(BookLane.Query) }
    var field by rememberSaveable(initialQuery) { mutableStateOf(if(initialQuery.isBlank())FieldKind.Both else FieldKind.Author) }
    var topic by rememberSaveable { mutableStateOf("全部") }
    var panel by remember { mutableStateOf("") }
    var fields by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    val focus=LocalFocusManager.current
    val scroll=rememberLazyListState()
    val scope=rememberCoroutineScope()
    val still = LocalStill.current
    val byId = remember(shelf) { shelf.associateBy { it.id } }
    val home = lane==BookLane.Query && value.isBlank() && !typing
    val request = submitted.isNotBlank() && submitted==value.trim()
    val local=remember(value,shelf,field) { shelf.filter { matchesBook(it.title,it.author,value,field) } }
    val rows=when(lane) {
        BookLane.Picks -> rankingResults
        BookLane.Roam -> randomResults
        BookLane.Query -> when {
            !request -> emptyList()
            field==FieldKind.Both -> results
            else -> results.filter { matchesBook(it.title,it.author,submitted,field) }
        }
    }
    val cached=remember(lane,catalog,rows,value,field) {
        if (lane==BookLane.Query) cachedSuggestions(catalog,rows,value,field) else emptyList()
    }
    val busy=when(lane){ BookLane.Picks->isLoadingRanking; BookLane.Roam->isLoadingRandom; BookLane.Query->isSearching && request }
    val report=when(lane){BookLane.Picks->rankingMessage;BookLane.Roam->randomMessage;BookLane.Query->message}
    fun top() { scope.launch { scroll.scrollToItem(0) } }
    fun backToBooks(){
        focus.clearFocus()
        if(lane!=BookLane.Query || value.isNotBlank() || typing){
            onCancelDiscoveryLoads()
            lane=BookLane.Query
            submitted=""
            value=""
            typing=false
            top()
        } else onBack()
    }
    fun submit(text:String) {
        val term=text.trim()
        if(term.isEmpty()) return
        focus.clearFocus()
        value=term
        submitted=term
        top()
        onSearch(term)
    }
    fun discover(next:BookLane, category:String, restart:Boolean=false) {
        focus.clearFocus()
        onCancelDiscoveryLoads()
        val changing=next!=lane
        lane=next
        topic=category
        top()
        if(next==BookLane.Picks) onRankingChanged(RankingPeriod.MONTH,category)
        else if(restart) onRestartRandomBrowse(category)
        else if(changing) onSearchModeChanged(category)
        else onRandomBrowse(category)
    }
    val pick: (String)->Unit = {category ->
        panel=""
        discover(if(lane==BookLane.Query) BookLane.Picks else lane,category)
    }

    BackHandler(enabled=inFront && !home && panel.isEmpty()) { backToBooks() }
    if(inFront) StarBars(true)
    Column(Modifier.fillMaxSize().background(NightSky)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal+WindowInsetsSides.Bottom))) {
            // Keep the input in one composition while the landscape collapses. Focus,
            // the selection and the software keyboard must survive the transition.
            val panorama = animateDpAsState(if(home) 174.dp else 56.dp, tween(if (still) 0 else 290, easing=CampEase),label="山谷")
            val status=WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val scenic by remember(home, panorama) { derivedStateOf { home || panorama.value > 60.dp } }
            // Read animation values at measure time. Leave the editor and results composed.
            Box(Modifier.fillMaxWidth().layout { measurable, constraints ->
                val minHeight = (panorama.value + status).roundToPx().coerceIn(constraints.minHeight, constraints.maxHeight)
                val header = measurable.measure(constraints.copy(minHeight = minHeight))
                layout(header.width, header.height) { header.placeRelative(0, 0) }
            }) {
                if (scenic) Horizon(Modifier.fillMaxWidth().layout { measurable, constraints ->
                    val h = (panorama.value + status + 24.dp).roundToPx().coerceIn(constraints.minHeight, constraints.maxHeight)
                    val view = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                    layout(view.width, h) { view.placeRelative(0, 0) }
                })
                JournalHeader(lane.heading,::backToBooks,Cloud,
                    Modifier.padding(top=status)) {
                    val ink=Cloud
                    if(lane==BookLane.Query) {
                        Row(Modifier.heightIn(min=48.dp).clip(CircleShape).campClick { panel="书源" }.padding(horizontal=11.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Layers,null,Modifier.size(18.dp),tint=ink)
                            Word(" 书源",14,ink,bold=true)
                        }
                    } else {
                        Orb(Icons.Outlined.Refresh,"刷新",ink) {discover(lane,topic,lane==BookLane.Roam && isRandomExhausted)}
                    }
                    if (goToShelf != null && !home) {
                        BadgedBox(badge = {
                            if (activeTransfers.isNotEmpty()) Badge(containerColor=Gold,contentColor=NightSky) {
                                Text(activeTransfers.size.toString())
                            }
                        },modifier=Modifier.padding(end=6.dp)) {
                            Orb(Icons.Outlined.MenuBook,"回到书架",ink,goToShelf)
                        }
                    }
                }
                if (lane == BookLane.Query) Box(Modifier.fillMaxWidth().layout { measurable, constraints ->
                    val top = (panorama.value + status).roundToPx().coerceAtMost(constraints.maxHeight)
                    val view = measurable.measure(constraints.offset(vertical = -top))
                    layout(view.width, view.height + top) { view.placeRelative(0, top) }
                }.padding(start=16.dp, end=16.dp, bottom=6.dp)) {
                    ExploreField(value,{ value=it }, "书名或作者",{submit(value)},{
                        value="";submitted="";onCancelDiscoveryLoads();focus.clearFocus();top()
                    }, pending=busy,focused={typing=it},leading={
                        Box {
                            Row(Modifier.heightIn(min=48.dp).clip(CircleShape).campClick("选择搜索范围") {fields=true}
                                .padding(start=13.dp,end=5.dp),verticalAlignment=Alignment.CenterVertically) {
                                Word(field.label,14,Gold,bold=true)
                                Icon(Icons.Outlined.ExpandMore,null,Modifier.size(18.dp),Gold)
                                Spacer(Modifier.width(5.dp))
                                Box(Modifier.size(1.dp,18.dp).background(Gold.copy(.2f)))
                            }
                            DropdownMenu(expanded=fields,onDismissRequest={fields=false},shape=CardForm,containerColor=CampPanel,shadowElevation=9.dp) {
                                FieldKind.entries.forEach { f -> DropdownMenuItem(
                                    modifier=Modifier.semantics {selected=field==f},
                                    text={Word(f.label,15,if(field==f) Gold else Cloud,bold=field==f)},
                                    onClick={field=f;fields=false;top()},trailingIcon={if(field==f)Icon(Icons.Outlined.Check,null,tint=Gold)}) }
                            }
                        }
                    })
                }
            }
            if(lane!=BookLane.Query) {
                Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                    LazyRow(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        items((listOf(topic,"全部")+categories).distinct(),key={it}){ name ->
                            Choice(name,topic==name) {pick(name)}
                        }
                    }
                    Orb(Icons.Outlined.Tune,"全部分类",Gold) {panel="分类"}
                }
                if(topic=="言情" || topic in romanceCategories) {
                    LazyRow(Modifier.fillMaxWidth(),contentPadding=PaddingValues(horizontal=16.dp),
                        horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        items(listOf("全部言情")+romanceCategories){ sub ->
                            val actual=if(sub=="全部言情")"言情" else sub
                            Choice(sub,topic==actual){pick(actual)}
                        }
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth().campScene(lane to topic,lane.ordinal, animateInitial=false),state=scroll,
                contentPadding=PaddingValues(start=18.dp,end=18.dp,bottom=32.dp)) {
                if(lane==BookLane.Query && value.isBlank()) {
                    if(searchHistory.isNotEmpty()) item("history"){
                        RecentTerms(searchHistory,false,{field=FieldKind.Both;submit(it)},onClearHistory)
                    }
                    item("discover"){
                        if(!typing) Spacer(Modifier.height(9.dp))
                        Row(Modifier.fillMaxWidth().padding(top=5.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            ExploreLandscape("首页精选",false,Modifier.weight(1f)) { discover(BookLane.Picks,"全部") }
                            ExploreLandscape("随便看看",true,Modifier.weight(1f)) { discover(BookLane.Roam,"全部") }
                        }
                        Section("按题材找书","全部分类",Cloud) {panel="分类"}
                        TopicGrid(categories,pick)
                    }
                } else {
                    if(lane==BookLane.Query && local.isNotEmpty()) {
                        item("local") { Word("我的书架  ·  ${local.size}",18,Cloud,Modifier.padding(vertical=12.dp),bold=true) }
                        items(local,key={"local-"+it.id}) {book ->
                            Row(Modifier.fillMaxWidth().clip(CardForm).campClick("打开《${book.title}》"){onBook(book)}.background(Cloud.copy(.045f))
                                .padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Binding(book,Modifier.size(47.dp,66.dp))
                                Column(Modifier.weight(1f)) { Word(book.title,17,Cloud,lines=2,bold=true); Word(book.author,13,Mist) }
                                Icon(Icons.Outlined.ChevronRight,"打开",tint=Gold)
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                    if((lane==BookLane.Query && request) || lane==BookLane.Picks) item("source-summary") {
                        SourceSummary(sourceStatus, lane == BookLane.Picks, busy, rows.size,
                            onOpen = { panel = "书源" }, onStop = onCancelDiscoveryLoads)
                    }
                    if(cached.isNotEmpty()) {
                        item("recent-catalog") {
                            Word("本次浏览缓存  ·  ${cached.size}",16,Cloud,Modifier.padding(vertical=12.dp),bold=true)
                        }
                        items(cached,key={"cached-"+it.sourceId+it.bookUrl}) { row ->
                            val stored = byId[row.shelfKey]
                            BookFindRow(row, stored, transfers[row.shelfKey], row.shelfKey in activeTransfers,
                                {onOpenResult(row)}, {onAddResultToShelf(row)}, onBook)
                        }
                    }
                    if (lane==BookLane.Query && !request) {
                        item {
                            Row(Modifier.fillMaxWidth().heightIn(min=58.dp).campClick {submit(value)},
                                verticalAlignment=Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Search,null,tint=Gold)
                                Word("  搜索「${value.trim()}」",16,Gold,Modifier.weight(1f))
                                Icon(Icons.Outlined.ArrowForward,null,tint=Gold)
                            }
                        }
                    } else if (cached.isNotEmpty() && rows.isEmpty()) {
                        if(!busy) item { Word(report,14,Mist,Modifier.padding(vertical=12.dp),lines=4) }
                    } else if (busy && rows.isEmpty()) {
                        item { ExploreNotice(when(lane) {
                            BookLane.Query -> "正在找「${value.trim()}」"
                            BookLane.Roam -> "正在挑选新书"
                            else -> "正在整理精选书单"
                        },"",busy=true) }
                    } else if (rows.isEmpty()) {
                        item {
                            val narrowed=lane==BookLane.Query && results.isNotEmpty()
                            val heading=when {
                                report.startsWith("已停止") -> "已停止等待"
                                narrowed -> "没有符合这一条件的作品"
                                lane==BookLane.Roam && isRandomExhausted -> "这轮已看完"
                                report.contains("超时") || report.contains("暂时") || report.contains("失败") || report.contains("异常") ->
                                    "这次没能连上书源"
                                else -> "暂时没有匹配的作品"
                            }
                            ExploreNotice(heading,if(narrowed)"可以切回综合查看其他结果。" else report,
                                when { narrowed->"查看全部结果";lane==BookLane.Roam && isRandomExhausted -> "重新开始";else -> "再试一次" },
                                icon=Icons.Outlined.AutoStories) {
                                if(narrowed) field=FieldKind.Both
                                else if(lane==BookLane.Query) submit(value)
                                else discover(lane,topic,isRandomExhausted)
                            }
                            if(lane!=BookLane.Query) {
                                Section("看看其他题材","全部分类",Cloud) {panel="分类"}
                                TopicGrid(categories,pick)
                            }
                        }
                    } else {
                        item {
                            Row(Modifier.fillMaxWidth().heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically) {
                                Word(if(lane==BookLane.Query)"书源结果  ·  ${rows.size}" else "$topic  ·  ${rows.size} 本",
                                    18,Cloud,Modifier.weight(1f),bold=true)
                                if(lane==BookLane.Roam) TextButton(onClick={discover(lane,topic,isRandomExhausted)}){
                                    Word(if(isRandomExhausted)"重新开始" else "换一批",14,Gold)
                                }
                            }
                            if (report.contains("部分")) Word(report,13,Mist,lines=2)
                        }
                        itemsIndexed(rows,key={index,row->"${row.sourceId}/${row.bookUrl}/$index"}){_,row->
                            val stored = byId[row.shelfKey]
                            BookFindRow(row, stored, transfers[row.shelfKey], row.shelfKey in activeTransfers,
                                {onOpenResult(row)}, {onAddResultToShelf(row)}, onBook)
                        }
                        if(lane==BookLane.Roam) item {
                            Capsule(if(isRandomExhausted)"重新开始" else "换一批",Gold,NightSky,Icons.Outlined.Shuffle,
                                Modifier.fillMaxWidth()) {discover(lane,topic,isRandomExhausted)}
                        }
                    }
                }
            }
        }
    if(panel.isNotEmpty()) ModalBottomSheet(onDismissRequest={panel=""},containerColor=CampPanel,
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        SheetContrast(darkHeader=true,darkSheet=true)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp)
            .padding(bottom=26.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Word(if(panel=="书源") "书源" else "全部分类",24,Cloud,Modifier.weight(1f),bold=true)
                if(panel!="书源") Choice("全部题材",topic=="全部"){ pick("全部") }
            }
            if(panel=="书源") {
                val canRetry = lane==BookLane.Picks || (lane==BookLane.Query && request)
                if (busy) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Word("已找到的书可以直接打开", 14, Mist, Modifier.weight(1f), lines = 2)
                        TextButton(onClick = onCancelDiscoveryLoads) { Word("停止等待", 14, Gold, bold = true) }
                    }
                } else Word(if (canRetry) "单独重试会保留其他站点的结果。" else "搜索后可以在这里查看各站结果。",14,Mist,lines=4)
                SourceRows(sourceStatus,if(canRetry && !busy) {
                    if (lane==BookLane.Picks) retryPicks else retrySource
                } else null, onlyBrowse=lane==BookLane.Picks)
            } else {
                TopicGrid(categories,pick)
                Word("言情分类",18,Cloud,bold=true)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    romanceCategories.forEach {name->Choice(name,topic==name){pick(name)}}
                }
            }
        }
    }
}

@Composable
private fun TopicGrid(topics:List<String>,pick:(String)->Unit) {
    val columns = if (LocalDensity.current.fontScale>1.15f || LocalConfiguration.current.screenWidthDp < 345) 2 else 3
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        topics.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                row.forEach {label->
                    Row(Modifier.weight(1f).heightIn(min=52.dp).clip(RoundedCornerShape(13.dp)).background(CampPanel)
                        .border(.8.dp,Cloud.copy(.12f),RoundedCornerShape(13.dp)).campClick{pick(label)}.padding(4.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
                        Icon(topicIcon(label),null,Modifier.size(17.dp),tint=Gold)
                        Word(" $label",13,Cloud,lines=2,center=true)
                    }
                }
                repeat(columns-row.size){Spacer(Modifier.weight(1f))}
            }
        }
    }
}

@Composable
private fun ExploreLandscape(title:String,evening:Boolean,modifier:Modifier,open:()->Unit){
    val sky=if(evening)listOf(Color(0xFF202F51),Color(0xFF504770)) else listOf(Color(0xFF163A52),Color(0xFF376570))
    Box(modifier.height(112.dp).clip(CardForm).background(Brush.linearGradient(sky)).campClick(action=open)) {
        Canvas(Modifier.matchParentSize()) {
            val w=size.width
            val h=size.height
            val c=Offset(w*.775f,h*.58f)
            drawCircle(Brush.radialGradient(listOf(Gold.copy(.33f),Color.Transparent),c,w*.33f),w*.33f,c)
            drawCircle(Gold,h*.135f,c)
            if(evening) drawCircle(Color(0xFF50527C),h*.113f,c-Offset(h*.048f,h*.04f))
            repeat(26){i->drawCircle(Cloud.copy(.68f),if(i%4==0)1.dp.toPx() else .55.dp.toPx(),
                Offset((i*31%89)/93f*w,h*(.38f+(i*137%53)/138f)))}
            repeat(6) { j ->
                val path=Path().apply{
                    moveTo(0f,h)
                    for(i in 0..60){
                        val u=i/60f
                        val y=.7f+.064f*j+.08f*sin(7f*u+j*.84f)+.04f*cos(15*u+j*.4f)
                        lineTo(w*u,h*y)
                    }
                    lineTo(w,h);close()
                }
                drawPath(path,sky.first().copy(.55f))
                drawPath(path,Gold.copy(.66f),style=Stroke(.52.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth().padding(13.dp),verticalAlignment=Alignment.CenterVertically) {
            Word(title,if(LocalDensity.current.fontScale>1.20f) 16 else 19,Cloud,Modifier.weight(1f),bold=true)
            Icon(Icons.Outlined.ArrowOutward,null,Modifier.size(17.dp),tint=Gold)
        }
    }
}

@Composable
private fun BookFindRow(
    row: SearchResult, stored: Book?, status: BookDownloadStatus?, busy: Boolean,
    open: () -> Unit, add: () -> Unit, read: (Book) -> Unit
) {
    val action = bookAction(stored != null, busy, status?.state)
    val still = LocalStill.current
    Row(Modifier.fillMaxWidth().clip(CardForm).campClick("查看《${row.title}》详情",action=open).padding(vertical=12.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(75.dp,106.dp).artOrigin(row.bookUrl).shadow(5.dp,RoundedCornerShape(5.dp))) {
            BookCoverImage(row.coverUrl,row.title,row.author,modifier=Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Word(row.title,18,Cloud,lines=2,bold=true)
            Word(listOf(row.author,bookSourceNames[row.sourceId].orEmpty()).filter(String::isNotBlank).joinToString(" · "),13,Gold)
            if (action != BookAction.Add) {
                val copy = when (action) {
                    BookAction.Receiving -> status?.transferLabel() ?: "正在连接书源…"
                    BookAction.Retry -> "下载未完成，点右侧重试"
                    else -> "已在书架 · 可以阅读"
                }
                Word(copy, 13, if(action==BookAction.Retry) CampWarning else Gold, lines=3)
            } else if(row.summary.isNotBlank()) Word(row.summary,13,Mist,lines=2)
            else if(!row.latestChapter.isNullOrBlank()) Word(row.latestChapter.orEmpty(),13,Mist,lines=2)
            else {
                val format=when {
                    SourceCapability.TXT_IMPORT in row.capabilities -> "TXT"
                    SourceCapability.EPUB_IMPORT in row.capabilities -> "EPUB"
                    SourceCapability.READ_CHAPTER in row.capabilities -> "分章阅读"
                    else -> null
                }
                if(format!=null) Word(format,12,Gold,Modifier.background(Gold.copy(.08f),RoundedCornerShape(5.dp))
                    .padding(horizontal=7.dp,vertical=3.dp))
            }
        }
        Box(Modifier.size(48.dp).campScene(action, animateInitial=false),contentAlignment=Alignment.Center) {
            if (action == BookAction.Receiving) {
                val part = status?.transferFraction()
                val ring = Modifier.size(42.dp).semantics { contentDescription = "正在下载《${row.title}》" }
                if (part != null) CircularProgressIndicator(progress={part},modifier=ring,color=Gold,
                    strokeWidth=2.dp,trackColor=Gold.copy(.13f))
                else if (!still) CircularProgressIndicator(ring,color=Gold,strokeWidth=2.dp)
                Icon(Icons.Outlined.Download,null,Modifier.size(20.dp),tint=Gold)
            } else {
                val ready = action==BookAction.Open
                val label = "${action.label}《${row.title}》"
                val icon = when (action) {
                    BookAction.Retry -> Icons.Outlined.Refresh
                    BookAction.Open -> Icons.Outlined.MenuBook
                    else -> Icons.Outlined.Add
                }
                Box(Modifier.fillMaxSize().clip(CircleShape).background(if(ready) Gold else Gold.copy(.09f))
                    .campClick { if (ready && stored != null) read(stored) else add() },
                    contentAlignment=Alignment.Center) {
                    Icon(icon,label,Modifier.size(21.dp),tint=if(ready) NightSky else Gold)
                }
            }
        }
    }
    HorizontalDivider(color=Cloud.copy(.1f))
}

@Composable
fun BookDetailScreen(result:SearchResult, detail:BookDetail?, onBack:()->Unit, onAddToShelf:()->Unit,
                     onAuthorClick:(String)->Unit={}, experienceSwitch:(@Composable ()->Unit)?=null,
                     bottomBar:@Composable ()->Unit={},added:Book?=null,transfer:BookDownloadStatus?=null,
                     busy:Boolean=false, open:()->Unit={}) {
    val title=detail?.book?.title?.takeIf(String::isNotBlank)?:result.title
    val author=detail?.book?.author?.takeIf(String::isNotBlank)?:result.author
    StarBars(true)
    Column(Modifier.fillMaxSize().background(NightSky).navigationBarsPadding().displayCutoutPadding()) {
        LazyColumn(Modifier.weight(1f)) {
            item {
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(252.dp)) {
                        Horizon(Modifier.matchParentSize(),evening=true)
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                            listOf(Color.Transparent,NightSky))))
                    }
                    Column(Modifier.fillMaxWidth().statusBarsPadding(),horizontalAlignment=Alignment.CenterHorizontally) {
                        JournalHeader("书籍详情",onBack,Cloud){experienceSwitch?.invoke()}
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.size(126.dp,178.dp).artLanding(result.bookUrl).shadow(15.dp,RoundedCornerShape(5.dp))) {
                            BookCoverImage(detail?.book?.coverUrl?:result.coverUrl,title,author,
                                modifier=Modifier.fillMaxSize().artOrigin("book:"+(added?.id ?: result.shelfKey)))
                        }
                        Word(title,26,Cloud,Modifier.padding(horizontal=20.dp).padding(top=16.dp),lines=5,brush=true,center=true)
                        if(author.isNotBlank()) TextButton(onClick={onAuthorClick(normalizedAuthorSearchQuery(author))},
                            modifier=Modifier.semantics{contentDescription="搜索作者 $author"}) {
                            Word(author,15,Gold)
                            Icon(Icons.Outlined.ChevronRight,null,Modifier.size(18.dp),Gold)
                        }
                        Word(listOfNotNull(bookSourceNames[result.sourceId],detail?.category,detail?.wordCountOrSize)
                            .filter(String::isNotBlank).joinToString("   ·   "),13,Mist,lines=2,center=true)
                    }
                }
            }
            item {
                Column(Modifier.padding(22.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color=Cloud.copy(.14f))
                    Word("简介",19,Cloud,bold=true)
                    Text(detail?.book?.summary?.takeIf(String::isNotBlank)?:result.summary.ifBlank {"书源暂未提供简介。"},
                        color=Cloud,lineHeight=26.sp,fontSize=16.sp)
                    (detail?.latestChapter?:result.latestChapter)?.takeIf(String::isNotBlank)?.let {
                        Word("最新章节",18,Cloud,bold=true)
                        Word(it,15,Mist,lines=4)
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(CampPanel).padding(16.dp),
            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
            val capability=detail?.offlineLabel?:when {
                SourceCapability.READ_CHAPTER in result.capabilities -> "支持离线阅读"
                SourceCapability.TXT_IMPORT in result.capabilities -> "可下载 TXT"
                SourceCapability.EPUB_IMPORT in result.capabilities -> "可导入 EPUB"
                else -> ""
            }
            val state = bookAction(added!=null, busy, transfer?.state)
            if (state==BookAction.Add && shouldShowOfflineCapabilityPanel(capability)) Word(capability,13,Mist,lines=2)
            if (state==BookAction.Receiving) {
                val fraction = transfer?.transferFraction()
                Word(transfer?.transferLabel() ?: "正在连接书源…",14,Gold,lines=2)
                if (fraction != null) LinearProgressIndicator(progress={fraction},modifier=Modifier.fillMaxWidth(),color=Gold)
                else if(!LocalStill.current) LinearProgressIndicator(Modifier.fillMaxWidth(),color=Gold)
                TextButton(onClick=onBack) { Word("已加入书架，继续找书",14,Gold) }
            } else {
                if (state==BookAction.Retry) Word(transfer?.message?.ifBlank { "下载未完成" }?:"下载未完成",13,Mist,lines=2)
                val ready=state==BookAction.Open
                Capsule(state.label,Gold,NightSky,when(state) {
                    BookAction.Open->Icons.Outlined.MenuBook
                    BookAction.Retry->Icons.Outlined.Refresh
                    else->Icons.Outlined.BookmarkAdd
                },Modifier.fillMaxWidth().campScene(state, animateInitial=false),if(ready) open else onAddToShelf)
            }
        }
        bottomBar()
    }
}

internal enum class SiteState { Idle, Pending, Ready, Stopped, Unavailable }

internal fun siteState(text: String?) = when {
    text == null || text == "无此分类" -> SiteState.Idle
    text == "查询中" || text.startsWith("已找到 ") -> SiteState.Pending
    text.startsWith("已停止") -> SiteState.Stopped
    text.startsWith("找到 ") || text.startsWith("精选 ·") || text == "未匹配" -> SiteState.Ready
    else -> SiteState.Unavailable
}

internal fun stoppedStatus(text: String) = when {
    text == "查询中" -> "已停止"
    text.startsWith("已找到 ") -> "已停止 · " + text.removePrefix("已找到 ")
    else -> text
}

internal fun stoppedMessage(count: Int) = if (count > 0) "已停止等待，保留 $count 本" else "已停止等待，可单独重试书源。"

private fun visibleSites(onlyBrowse: Boolean) = if (onlyBrowse)
    bookSourceNames.filterKeys { it != "ixdzs" && it != "ijjxs" } else bookSourceNames

private fun SiteState.tint() = when (this) {
    SiteState.Ready -> Gold
    SiteState.Pending -> Brass
    SiteState.Unavailable -> CampWarning
    else -> Mist
}

internal fun sourceCaption(sites: List<SiteState>, busy: Boolean, count: Int): String {
    val pending = sites.count { it == SiteState.Pending }
    val ready = sites.count { it == SiteState.Ready }
    val retry = sites.count { it == SiteState.Unavailable || it == SiteState.Stopped }
    return when {
        busy && pending > 0 && count > 0 -> "已找到 $count 本 · $pending 站查询中"
        busy && pending > 0 -> "$pending 个书源查询中"
        retry > 0 && count > 0 -> "书源  ·  保留 $count 本，$retry 个可重试"
        retry > 0 && ready == 0 -> "书源  ·  $retry 个可重试"
        retry > 0 -> "书源  ·  $ready 个已完成，$retry 个可重试"
        ready == 0 -> "书源  ·  查看详情"
        else -> "书源  ·  $ready 个已完成"
    }
}

@Composable
private fun SourceSummary(
    states: Map<String, String>, onlyBrowse: Boolean, busy: Boolean, count: Int,
    onOpen: () -> Unit, onStop: () -> Unit
) {
    val sites = visibleSites(onlyBrowse).keys.map { siteState(states[it]) }
    val label = sourceCaption(sites, busy, count)
    Row(Modifier.fillMaxWidth().clip(CardForm).background(Gold.copy(.065f)),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 56.dp).clickable(onClickLabel = "查看书源状态", onClick = onOpen)
            .padding(start = 14.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Word(label, 14, Cloud, lines = 2, bold = true)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    sites.forEach { site ->
                        Box(Modifier.width(19.dp).height(3.dp).background(site.tint()
                            .copy(if (site == SiteState.Idle) .24f else .86f), CircleShape))
                    }
                }
            }
            Icon(Icons.Outlined.ChevronRight, "查看书源状态", Modifier.size(20.dp), tint = Gold)
        }
        if (busy) {
            Box(Modifier.width(1.dp).height(22.dp).background(Gold.copy(.18f)))
            TextButton(onClick = onStop, modifier = Modifier.padding(horizontal = 5.dp)) {
                Word("停止等待", 14, Gold, bold = true)
            }
        }
    }
}

@Composable
internal fun SourceRows(states: Map<String,String>, retry: ((String)->Unit)? = null, onlyBrowse:Boolean=false) {
    visibleSites(onlyBrowse).forEach { (id, name) ->
        val mode = when (id) {
            "ijjxs" -> "仅检索"
            "ixdzs" -> "站内搜索"
            else -> "列表检索"
        }
        val text = states[id]
        val state = siteState(text)
        val ink = state.tint()
        Row(Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(34.dp).background(ink.copy(.09f), CircleShape), contentAlignment = Alignment.Center) {
                if (state == SiteState.Pending && !LocalStill.current) {
                    CircularProgressIndicator(Modifier.size(30.dp), color = ink, strokeWidth = 1.5.dp)
                }
                Word(name.take(1), 17, ink, brush = true)
            }
            Column(Modifier.weight(1.12f)) {
                Word(name, 15, Cloud, lines = 2, bold = true)
                Word(mode, 12, Mist)
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Word(text ?: "尚未查询", 13, ink, lines = 4, bold = state == SiteState.Ready)
            }
            if (retry != null) IconButton(onClick = { retry(id) }, modifier = Modifier.size(46.dp)) {
                Icon(Icons.Outlined.Refresh, "重试$name", Modifier.size(21.dp), tint = Gold)
            }
        }
        HorizontalDivider(color = Cloud.copy(.10f))
    }
}

internal enum class BookAction(val label:String) {
    Add("加入书架"), Receiving("正在下载"), Retry("重试下载"), Open("打开阅读")
}

internal fun bookAction(stored:Boolean, busy:Boolean, state:DownloadState?): BookAction = when {
    busy -> BookAction.Receiving
    !stored -> BookAction.Add
    state == DownloadState.Ready -> BookAction.Open
    else -> BookAction.Retry
}

internal fun BookDownloadStatus.transferFraction(): Float? = when {
    totalBytes > 0 -> downloadedBytes.toFloat() / totalBytes
    totalChapters > 1 -> downloadedChapters.toFloat() / totalChapters
    else -> null
}?.coerceIn(0f,1f)
