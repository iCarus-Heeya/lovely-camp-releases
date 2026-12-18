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
import androidx.compose.ui.res.painterResource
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
    experienceSwitch:(@Composable ()->Unit)?=null, bottomBar:@Composable ()->Unit={},
    shelf:List<Book> = emptyList(), onBook:(Book)->Unit = {}, onClearHistory:()->Unit={},
    inFront:Boolean=true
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
    if(inFront) StarBars(home)
    Scaffold(bottomBar=bottomBar,containerColor=Rice,contentWindowInsets=WindowInsets(0)) { inset ->
        Column(Modifier.fillMaxSize().background(Rice).padding(inset)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal+WindowInsetsSides.Bottom))) {
            // Keep the input in one composition while the landscape collapses. Focus,
            // the selection and the software keyboard must survive the transition.
            val panorama by animateDpAsState(if(home) 174.dp else 56.dp, tween(320),label="山谷")
            val status=WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val fieldHeight=if(lane==BookLane.Query) 62.dp else 0.dp
            Box(Modifier.fillMaxWidth().heightIn(min=panorama+status+fieldHeight)) {
                if(home || panorama>60.dp) Horizon(Modifier.fillMaxWidth().height(panorama+status+24.dp))
                JournalHeader(lane.heading,::backToBooks,if(home || panorama>60.dp) Cloud else Pine,
                    Modifier.padding(top=status)) {
                    val ink=if(home || panorama>60.dp) Cloud else Pine
                    if(lane==BookLane.Query) {
                        Row(Modifier.height(44.dp).clip(CircleShape).clickable { panel="书源" }.padding(horizontal=11.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Layers,null,Modifier.size(18.dp),tint=ink)
                            Word(" 书源",14,ink,bold=true)
                        }
                    } else {
                        Orb(Icons.Outlined.Refresh,"刷新",ink) {discover(lane,topic,lane==BookLane.Roam && isRandomExhausted)}
                    }
                    experienceSwitch?.invoke()
                }
                if(lane==BookLane.Query) Box(Modifier.fillMaxWidth().padding(start=16.dp,end=16.dp,top=panorama+status,bottom=6.dp)) {
                    ExploreField(value,{ value=it }, "书名或作者",{submit(value)},{
                        value="";submitted="";onCancelDiscoveryLoads();focus.clearFocus();top()
                    }, pending=busy,focused={typing=it},leading={
                        Box {
                            Row(Modifier.heightIn(min=44.dp).clickable {fields=true}
                                .padding(start=13.dp,end=5.dp),verticalAlignment=Alignment.CenterVertically) {
                                Word(field.label,14,Jade,bold=true)
                                Icon(Icons.Outlined.ExpandMore,null,Modifier.size(18.dp),Jade)
                                Spacer(Modifier.width(5.dp))
                                Box(Modifier.size(1.dp,18.dp).background(Jade.copy(.2f)))
                            }
                            DropdownMenu(expanded=fields,onDismissRequest={fields=false}) {
                                FieldKind.entries.forEach { f -> DropdownMenuItem(text={Text(f.label)},
                                    onClick={field=f;fields=false;top()},trailingIcon={if(field==f)Icon(Icons.Outlined.Check,null)}) }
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
                    Orb(Icons.Outlined.Tune,"全部分类",Jade) {panel="分类"}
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
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=scroll,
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
                        Section("按题材找书","全部分类",Pine) {panel="分类"}
                        TopicGrid(categories,pick)
                    }
                } else {
                    if(lane==BookLane.Query && local.isNotEmpty()) {
                        item("local") { Word("我的书架  ·  ${local.size}",18,Pine,Modifier.padding(vertical=12.dp),bold=true) }
                        items(local,key={"local-"+it.id}) {book ->
                            Row(Modifier.fillMaxWidth().clip(CardForm).clickable{onBook(book)}.background(Pine.copy(.045f))
                                .padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Binding(book,Modifier.size(47.dp,66.dp))
                                Column(Modifier.weight(1f)) { Word(book.title,17,Pine,lines=2,bold=true); Word(book.author,13,Moss) }
                                Icon(Icons.Outlined.ChevronRight,"打开",tint=Jade)
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                    if (lane==BookLane.Query && !request) {
                        item {
                            Row(Modifier.fillMaxWidth().heightIn(min=58.dp).clickable {submit(value)},
                                verticalAlignment=Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Search,null,tint=Jade)
                                Word("  搜索「${value.trim()}」",16,Jade,Modifier.weight(1f))
                                Icon(Icons.Outlined.ArrowForward,null,tint=Jade)
                            }
                        }
                    } else if (busy) {
                        item { ExploreNotice(if(lane==BookLane.Query)"正在查找书源" else "正在找书","",busy=true,
                            icon=Icons.Outlined.MenuBook) }
                    } else if (rows.isEmpty()) {
                        item {
                            val narrowed=lane==BookLane.Query && results.isNotEmpty()
                            val heading=when {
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
                                Section("看看其他题材","全部分类",Pine) {panel="分类"}
                                TopicGrid(categories,pick)
                            }
                        }
                    } else {
                        item {
                            Row(Modifier.fillMaxWidth().heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically) {
                                Word(if(lane==BookLane.Query)"书源结果  ·  ${rows.size}" else "$topic  ·  ${rows.size} 本",
                                    18,Pine,Modifier.weight(1f),bold=true)
                                if(lane==BookLane.Roam) TextButton(onClick={discover(lane,topic,isRandomExhausted)}){
                                    Word(if(isRandomExhausted)"重新开始" else "换一批",14,Jade)
                                }
                            }
                            if(report.contains("部分")) Word(report,13,Moss,lines=2)
                        }
                        itemsIndexed(rows,key={index,row->"${row.sourceId}/${row.bookUrl}/$index"}){_,row->
                            BookFindRow(row,{onOpenResult(row)},{onAddResultToShelf(row)})
                        }
                        if(lane==BookLane.Roam) item {
                            Capsule(if(isRandomExhausted)"重新开始" else "换一批",Jade,Cloud,Icons.Outlined.Shuffle,
                                Modifier.fillMaxWidth()) {discover(lane,topic,isRandomExhausted)}
                        }
                    }
                }
            }
        }
    }
    if(panel.isNotEmpty()) ModalBottomSheet(onDismissRequest={panel=""},containerColor=Rice,
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        SheetContrast(darkHeader=home,darkSheet=false)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp)
            .padding(bottom=26.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Word(if(panel=="书源") "书源" else "全部分类",24,Pine,Modifier.weight(1f),bold=true)
                if(panel!="书源") Choice("全部题材",topic=="全部"){ pick("全部") }
            }
            if(panel=="书源") {
                Word("搜索会同时查询以下站点。部分站点超时，其他结果仍会保留。",14,Moss,lines=3)
                bookSourceNames.forEach { (id,name) ->
                    Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                        Icon(Icons.Outlined.MenuBook,null,Modifier.size(21.dp),tint=Jade)
                        Word("  $name",16,Pine,Modifier.weight(1f))
                        Word(if(id in setOf("ixdzs","ijjxs")) "站内搜索" else "列表检索",13,Moss)
                    }
                }
            } else {
                TopicGrid(categories,pick)
                Word("言情分类",18,Pine,bold=true)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    romanceCategories.forEach {name->Choice(name,topic==name){pick(name)}}
                }
            }
        }
    }
}

@Composable
private fun TopicGrid(topics:List<String>,pick:(String)->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        topics.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                row.forEach {label->
                    Row(Modifier.weight(1f).heightIn(min=52.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFFFFFEFA))
                        .border(.8.dp,Pine.copy(.12f),RoundedCornerShape(13.dp)).clickable{pick(label)}.padding(4.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
                        Icon(topicIcon(label),null,Modifier.size(17.dp),tint=Jade)
                        Word(" $label",13,Pine,lines=2,center=true)
                    }
                }
                repeat(3-row.size){Spacer(Modifier.weight(1f))}
            }
        }
    }
}

@Composable
private fun ExploreLandscape(title:String,evening:Boolean,modifier:Modifier,open:()->Unit){
    val sky=if(evening)listOf(Color(0xFF203256),Color(0xFF595486)) else listOf(Color(0xFF164B46),Color(0xFF5A9F8A))
    Box(modifier.height(112.dp).clip(CardForm).background(Brush.linearGradient(sky)).clickable(onClick=open)) {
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
            Word(title,19,Cloud,Modifier.weight(1f),bold=true)
            Icon(Icons.Outlined.ArrowOutward,null,Modifier.size(17.dp),tint=Gold)
        }
    }
}

@Composable
private fun BookFindRow(row:SearchResult,open:()->Unit,add:()->Unit) {
    Row(Modifier.fillMaxWidth().clip(CardForm).clickable(onClick=open).padding(vertical=12.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(75.dp,106.dp).shadow(5.dp,RoundedCornerShape(5.dp))) {
            BookCoverImage(row.coverUrl,row.title,row.author,modifier=Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Word(row.title,18,Pine,lines=2,bold=true)
            Word(listOf(row.author,bookSourceNames[row.sourceId].orEmpty()).filter(String::isNotBlank).joinToString(" · "),13,Jade)
            if(row.summary.isNotBlank()) Word(row.summary,13,Moss,lines=2)
            else if(!row.latestChapter.isNullOrBlank()) Word(row.latestChapter.orEmpty(),13,Moss,lines=2)
            else {
                val format=when {
                    SourceCapability.TXT_IMPORT in row.capabilities -> "TXT"
                    SourceCapability.EPUB_IMPORT in row.capabilities -> "EPUB"
                    SourceCapability.READ_CHAPTER in row.capabilities -> "分章阅读"
                    else -> null
                }
                if(format!=null) Word(format,12,Jade,Modifier.background(Jade.copy(.08f),RoundedCornerShape(5.dp))
                    .padding(horizontal=7.dp,vertical=3.dp))
            }
        }
        IconButton(onClick=add,modifier=Modifier.size(44.dp).background(Jade.copy(.09f),CircleShape)){
            Icon(Icons.Outlined.Add,"加入书架 ${row.title}",tint=Jade)
        }
    }
    HorizontalDivider(color=Pine.copy(.1f))
}

@Composable
fun BookDetailScreen(result:SearchResult, detail:BookDetail?, onBack:()->Unit, onAddToShelf:()->Unit,
                     onAuthorClick:(String)->Unit={}, experienceSwitch:(@Composable ()->Unit)?=null,
                     bottomBar:@Composable ()->Unit={}) {
    val title=detail?.book?.title?.takeIf(String::isNotBlank)?:result.title
    val author=detail?.book?.author?.takeIf(String::isNotBlank)?:result.author
    StarBars(true)
    Column(Modifier.fillMaxSize().background(Rice).navigationBarsPadding().displayCutoutPadding()) {
        LazyColumn(Modifier.weight(1f)) {
            item {
                Box(Modifier.fillMaxWidth()) {
                    Horizon(Modifier.fillMaxWidth().height(213.dp))
                    Column(Modifier.fillMaxWidth().statusBarsPadding(),horizontalAlignment=Alignment.CenterHorizontally) {
                        JournalHeader("书籍详情",onBack,Cloud){experienceSwitch?.invoke()}
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.size(126.dp,178.dp).shadow(15.dp,RoundedCornerShape(5.dp))) {
                            BookCoverImage(detail?.book?.coverUrl?:result.coverUrl,title,author,modifier=Modifier.fillMaxSize())
                        }
                        Word(title,24,Pine,Modifier.padding(horizontal=20.dp).padding(top=16.dp),lines=5,bold=true,center=true)
                        if(author.isNotBlank()) TextButton(onClick={onAuthorClick(normalizedAuthorSearchQuery(author))},
                            modifier=Modifier.semantics{contentDescription="搜索作者 $author"}) {
                            Word(author,15,Jade)
                            Icon(Icons.Outlined.ChevronRight,null,Modifier.size(18.dp),Jade)
                        }
                        Word(listOfNotNull(bookSourceNames[result.sourceId],detail?.category,detail?.wordCountOrSize)
                            .filter(String::isNotBlank).joinToString("   ·   "),13,Moss,lines=2,center=true)
                    }
                }
            }
            item {
                Column(Modifier.padding(22.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color=Pine.copy(.14f))
                    Word("简介",19,Pine,bold=true)
                    Text(detail?.book?.summary?.takeIf(String::isNotBlank)?:result.summary.ifBlank {"书源暂未提供简介。"},
                        color=Pine,lineHeight=26.sp,fontSize=16.sp)
                    (detail?.latestChapter?:result.latestChapter)?.takeIf(String::isNotBlank)?.let {
                        Word("最新章节",18,Pine,bold=true)
                        Word(it,15,Moss,lines=4)
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(Color(0xFFFFFDF6)).padding(16.dp),
            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
            val capability=detail?.offlineLabel?:when {
                SourceCapability.READ_CHAPTER in result.capabilities -> "支持离线阅读"
                SourceCapability.TXT_IMPORT in result.capabilities -> "可下载 TXT"
                SourceCapability.EPUB_IMPORT in result.capabilities -> "可导入 EPUB"
                else -> ""
            }
            if(shouldShowOfflineCapabilityPanel(capability)) Word(capability,13,Moss,lines=2)
            Capsule("加入书架",Jade,Cloud,Icons.Outlined.BookmarkAdd,Modifier.fillMaxWidth(),onAddToShelf)
        }
        bottomBar()
    }
}
