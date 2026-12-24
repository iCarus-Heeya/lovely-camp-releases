package com.lovelyreader.ui.video.ranking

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

import androidx.compose.ui.platform.testTag
import com.lovelyreader.ui.*
import com.lovelyreader.video.ranking.*
import com.lovelyreader.video.ranking.RankingDataSource

internal fun RankingRequest.withoutFacets() =
    copy(period=null, region=null, year=null, genre=null, language=null, cursor=null)

internal fun rankingPeriodCopy(label: String, year: Int?): String =
    if (label=="年度") if(year==null) "年度榜 · 不限发行年份" else "年度榜" else label

// The initial period already appears in the board subtitle.
internal fun RankingRequest.appliedFilterCount(capabilities: RankingCapabilities): Int {
    val defaultPeriod = capabilities.normalizedPeriods().firstOrNull()?.id
    return listOfNotNull(region, year, genre, language).size +
        if (period != null && period != defaultPeriod) 1 else 0
}

internal fun RankingRequest.facetLabels(capabilities: RankingCapabilities): List<String> =
    listOfNotNull(capabilities.normalizedPeriods().firstOrNull { it.id==period }?.label?.let {
        rankingPeriodCopy(it, year)
    },
        capabilities.normalizedRegions().firstOrNull { it.id==region }?.label,year?.toString(),
        capabilities.normalizedGenres().firstOrNull { it.id==genre }?.label,
        capabilities.normalizedLanguages().firstOrNull { it.id==language }?.label)

@Composable
internal fun RankingControls(
    request: RankingRequest?, capabilities: RankingCapabilities, refreshing: Boolean,
    back:()->Unit, refresh:()->Unit, apply:(RankingRequest)->Unit
) {
    var editing by rememberSaveable { mutableStateOf(rankingFiltersExpandedByDefault) }
    val count = remember(capabilities, request) { request?.appliedFilterCount(capabilities) ?: 0 }
    val sections=remember(capabilities,request?.region) { rankingSections(capabilities,request?.region) }
    val boards=remember(capabilities) { capabilities.normalizedBoards() }
    val media=remember(capabilities) { capabilities.normalizedMediaTypes() }
    val enabled=request!=null && boards.isNotEmpty() && media.isNotEmpty()
    JournalHeader("排行榜",back,Cloud) {
        IconButton(onClick=refresh,enabled=!refreshing) {
            if(refreshing && !LocalStill.current) CircularProgressIndicator(Modifier.size(19.dp).semantics {
                contentDescription="榜单更新中"
            },color=Gold,strokeWidth=2.dp)
            else Icon(Icons.Outlined.Refresh,if(refreshing)"榜单更新中" else "刷新排行榜",tint=Cloud)
        }
        if(enabled && sections.isNotEmpty()) {
            Row(Modifier.heightIn(min=48.dp).testTag("ranking-more-filters").clip(CircleShape)
                .campClick("筛选榜单") { editing=true }
                .padding(vertical=5.dp).background(Gold.copy(.13f),CircleShape)
                .border(.8.dp,Gold.copy(.4f),CircleShape).padding(horizontal=13.dp,vertical=8.dp),
                horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Outlined.Tune,null,Modifier.size(18.dp),Gold)
                Word(if(count>0)"筛选 $count" else "筛选",14,Gold,bold=true)
            }
        }
    }
    if (!enabled || request == null) return
    CampTabs(boards.map { it.label },boards.indexOfFirst { it.id==request.boardId },
        { apply(request.copy(boardId=boards[it].id,cursor=null)) },
        modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp),textSize=16,
        tag={"ranking-board-tab-${boards[it].id}"})
    CampTabs(media.map(::mediaTypeLabel),media.indexOf(request.mediaType),
        { apply(request.copy(mediaType=media[it],cursor=null)) },
        modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp),segmented=true,textSize=14,
        tag={"ranking-media-${media[it].name}"})
    if(editing && sections.isNotEmpty()) RankingFiltersSheet(
        request,sections,close={editing=false}, apply=apply
    )
}

internal data class RankingSection(
    val key:String, val label:String, val options:List<RankingFilterOption>
)

internal fun rankingSections(c:RankingCapabilities, region:String?):List<RankingSection> = listOf(
    RankingSection("period","周期",c.normalizedPeriods()),
    RankingSection("region","地区",prioritizedRegionOptions(c.normalizedRegions(),region)),
    RankingSection("year","年份",c.normalizedYears().map { RankingFilterOption(it.toString(),it.toString()) }),
    RankingSection("genre","类型",c.normalizedGenres()),
    RankingSection("language","语言",c.normalizedLanguages())
).filter { it.options.isNotEmpty() }

internal fun RankingSection.matching(query:String): List<RankingFilterOption> {
    val text=query.trim()
    return if(text.isEmpty()) options else options.filter {
        it.label.contains(text,ignoreCase=true) || it.id.contains(text,ignoreCase=true)
    }
}

internal fun RankingRequest.optionId(section:String):String? = when(section) {
    "period" -> period
    "region" -> region
    "year" -> year?.toString()
    "genre" -> genre
    "language" -> language
    else -> null
}

internal fun RankingRequest.chooseFilter(section:RankingSection,id:String?):RankingRequest {
    if(id!=null && section.options.none { it.id==id }) return this
    return when(section.key) {
        "period" -> copy(period=id,cursor=null)
        "region" -> copy(region=id,cursor=null)
        "year" -> copy(year=id?.toIntOrNull(),cursor=null)
        "genre" -> copy(genre=id,cursor=null)
        "language" -> copy(language=id,cursor=null)
        else -> this
    }
}

private val FilterDraftSaver=androidx.compose.runtime.saveable.listSaver<RankingRequest,String>(
    save={ listOf(it.boardId,it.mediaType.name,it.period.orEmpty(),it.region.orEmpty(),it.year?.toString().orEmpty(),
        it.genre.orEmpty(),it.language.orEmpty(),it.limit.toString()) },
    restore={ RankingRequest(it[0],it[2].ifEmpty {null},RankingMediaType.valueOf(it[1]),
        it[3].ifEmpty{null},it[4].toIntOrNull(),it[5].ifEmpty{null},it[6].ifEmpty{null},it[7].toInt()) }
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RankingFiltersSheet(
    request:RankingRequest,sections:List<RankingSection>,close:()->Unit,apply:(RankingRequest)->Unit
) {
    val base=request.copy(cursor=null)
    var draft by rememberSaveable(base,stateSaver=FilterDraftSaver) { mutableStateOf(base) }
    var activeKey by rememberSaveable { mutableStateOf(sections.firstOrNull { it.key=="region" }?.key ?: sections.first().key) }
    val current=sections.firstOrNull { it.key==activeKey } ?: sections.first()
    val chosen=draft.optionId(current.key)
    val large=LocalDensity.current.fontScale>1.15f || LocalConfiguration.current.screenWidthDp<346
    val small=LocalConfiguration.current.screenHeightDp<490
    var finding by rememberSaveable(current.key) { mutableStateOf(false) }
    var term by rememberSaveable(current.key) { mutableStateOf("") }
    fun stopFinding() { finding=false; term="" }
    val shortLabels = current.options.none { it.label.length>4 }
    val columns = if(large || !shortLabels) 2 else 3
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        modifier=Modifier.statusBarsPadding(),containerColor=Wine,contentColor=Cloud,dragHandle=null) {
        SheetContrast(darkHeader=true,darkSheet=true)
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start=20.dp,end=10.dp,top=if(small)0.dp else 10.dp),
                verticalAlignment=Alignment.CenterVertically) {
                if(finding) {
                    val focus=LocalFocusManager.current
                    val requester=remember { FocusRequester() }
                    val hint=if(current.key=="year") "查找发行年份" else "查找${current.label}"
                    BackHandler { stopFinding() }
                    BasicTextField(term,{term=it.take(32)},singleLine=true,
                        modifier=Modifier.weight(1f).focusRequester(requester).semantics {contentDescription=hint},
                        textStyle=MaterialTheme.typography.bodyLarge.copy(color=Cloud),
                        cursorBrush=SolidColor(Gold),
                        keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done,
                            keyboardType=if(current.key=="year") androidx.compose.ui.text.input.KeyboardType.Number
                            else androidx.compose.ui.text.input.KeyboardType.Text),
                        keyboardActions=KeyboardActions(onDone={focus.clearFocus()}),
                        decorationBox={ inner ->
                            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(vertical=4.dp)
                                .background(Cloud.copy(.08f),CircleShape).padding(horizontal=13.dp,vertical=8.dp),
                                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                                Icon(Icons.Outlined.Search,null,Modifier.size(19.dp),Gold)
                                Box(Modifier.weight(1f)) {
                                    if(term.isEmpty()) Word(hint,15,Mist)
                                    inner()
                                }
                            }
                        })
                    LaunchedEffect(requester) { requester.requestFocus() }
                    TextButton(onClick={stopFinding()}) { Word("取消",15,Gold) }
                } else {
                    Word("筛选榜单",21,Cloud,Modifier.weight(1f),bold=true)
                    if(current.options.size>12) IconButton(onClick={finding=true}) {
                        Icon(Icons.Outlined.Search,"查找${current.label}",tint=Gold)
                    }
                    IconButton(onClick=close) { Icon(Icons.Outlined.Close,"取消筛选",tint=Cloud) }
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(max=(LocalConfiguration.current.screenHeightDp*.56f).dp)
                .weight(1f,fill=false).padding(horizontal=14.dp)) {
                Column(Modifier.width(if(large) 96.dp else 86.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    sections.forEach { group ->
                        val active=group.key==current.key
                        val id=draft.optionId(group.key)
                        val text=group.options.firstOrNull {it.id==id}?.label
                        Column(Modifier.fillMaxWidth().heightIn(min=58.dp).clip(RoundedCornerShape(14.dp))
                            .background(if(active)Gold.copy(.15f) else Color.Transparent)
                            .testTag("ranking-facet-${group.key}").semantics { selected=active }
                            .campClick(role=Role.Tab){stopFinding();activeKey=group.key}
                            .padding(horizontal=10.dp,vertical=8.dp),verticalArrangement=Arrangement.Center) {
                            Word(group.label,15,if(active)Gold else Cloud,bold=active)
                            Word(text ?: "全部",12,if(text!=null)Gold else Mist,lines=2)
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                key(current.key) {
                    val choices=remember(current,term) {
                        if(term.isBlank()) listOf<RankingFilterOption?>(null)+current.options
                        else current.matching(term)
                    }
                    val selectedIndex=choices.indexOfFirst { it?.id==chosen }.coerceAtLeast(0)
                    val rows=remember(choices,columns) { choices.chunked(columns) }
                    val scroll=rememberLazyListState((selectedIndex/columns-1).coerceAtLeast(0))
                    LaunchedEffect(term) {
                        if(term.isNotBlank()) scroll.scrollToItem(0)
                        else if(finding || chosen!=null) scroll.scrollToItem((selectedIndex/columns-1).coerceAtLeast(0))
                    }
                    LazyColumn(Modifier.weight(1f).fillMaxHeight().campScene(current.key),state=scroll,
                        verticalArrangement=Arrangement.spacedBy(7.dp),contentPadding=PaddingValues(vertical=4.dp)) {
                        if (rows.isEmpty()) item {
                            Word("没有匹配的${current.label}，试试其他关键词。",14,Mist,Modifier.padding(10.dp),lines=5)
                        }
                        items(rows) { options ->
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                options.forEach { option ->
                                    val selectedId=option?.id==chosen
                                    Box(Modifier.weight(1f).heightIn(min=48.dp).clip(RoundedCornerShape(13.dp))
                                        .background(if(selectedId)Gold else Cloud.copy(.075f))
                                        .testTag("ranking-${current.key}-${option?.id ?: "all"}")
                                        .semantics { selected=selectedId }
                                        .campClick(role=Role.RadioButton) {
                                            draft=draft.chooseFilter(current,option?.id)
                                            if(finding) stopFinding()
                                        }
                                        .padding(horizontal=4.dp,vertical=7.dp),contentAlignment=Alignment.Center) {
                                        Word(option?.label ?: "全部",14,if(selectedId)Cinema else Cloud,
                                            bold=selectedId,lines=3,center=true)
                                    }
                                }
                                repeat(columns-options.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        if(current.key=="period" && current.options.any { it.id==chosen && it.label=="年度" }) {
                            item { Word("年度榜收录历年作品。只看某年，请选择发行年份。",13,Mist,lines=5) }
                        }
                    }
                }
            }
            HorizontalDivider(color=Cloud.copy(.1f))
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=if(small)5.dp else 12.dp),
                horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Capsule("清空条件",Cloud.copy(.09f),Cloud,modifier=Modifier.weight(1f)){stopFinding();draft=draft.withoutFacets()}
                Capsule("查看榜单",Gold,Cinema,modifier=Modifier.weight(1.5f)){
                    close()
                    if(draft!=base) apply(draft)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RankingSnapshotMeta(state:RankingSnapshotUiState) {
    val uri=LocalUriHandler.current
    val snapshot=state.snapshot
    val online=state.source in listOf(RankingDataSource.NETWORK,RankingDataSource.CACHE_FRESH,RankingDataSource.CACHE_STALE)
    // During a refresh the visible rows may still belong to the previous filters.
    val terms=remember(snapshot.filters,state.capabilities) {
        with(snapshot.filters) {
            RankingRequest(snapshot.boardId,period,mediaType,region,year,genre,language,limit).facetLabels(state.capabilities)
        }
    }
    Column(Modifier.fillMaxWidth().testTag("ranking-snapshot-meta").semantics { liveRegion=LiveRegionMode.Polite }
        .padding(vertical=4.dp)) {
        val scope = terms.joinToString(" · ").ifBlank { "不限时间" }
        val count = snapshot.totalCount?.let { "共 $it 部" }
        FlowRow(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Word(scope,13,Cloud,lines=4)
            if(count!=null) Word(count,13,Gold)
        }
        Word(listOfNotNull(rankingDataSourceLabel(state.source),
            freshnessLabel(snapshot.freshness).takeUnless { snapshot.freshness==RankingFreshness.FRESH },
            rankingDataAsOfLabel(snapshot.dataAsOf.epochMillis)).joinToString("  ·  "),12,Mist,lines=3)
        if(online) TextButton(onClick={runCatching{uri.openUri("https://www.tvmaze.com/api")}}) {
            Word("TVmaze · 近期播出 ↗",13,Gold)
        }
    }
}

internal fun RankingEntry.filmName() = rankingPreferredDisplayTitle(displayTitle,originalTitle,aliases + searchTitle)

internal fun RankingEntry.filmDescription() = listOfNotNull(releaseYear?.toString(),
    countries.take(2).joinToString("、",transform=::rankingRegionLabel).ifBlank { null },
    genres.take(2).joinToString("、",transform=::rankingGenreLabel).ifBlank { null }).joinToString(" · ")

private fun Modifier.premiereFrame() = clip(CardForm).drawWithCache {
    val bronze = Brush.linearGradient(listOf(Color(0xFF674235), Color(0xFF412637), Color(0xFF291F2F)))
    val center = Offset(size.width * 1.08f, -size.height*.16f)
    val edge = size.minDimension
    val glow = Brush.radialGradient(listOf(Gold.copy(.29f), Color.Transparent),center,edge*.88f)
    val pen = Stroke(.6.dp.toPx())
    val rings = List(7) { edge * (.41f + .042f * it) }
    onDrawBehind {
        drawRect(bronze)
        drawRect(glow)
        rings.forEachIndexed { i, radius ->
            drawCircle(Gold.copy(if(i==3).24f else .095f),radius,center,style=pen)
        }
        val dot = center + Offset(-.84f,.54f)*rings[3]
        drawCircle(Gold.copy(.24f),4.dp.toPx(),dot)
        drawCircle(Gold,1.75.dp.toPx(),dot)
    }
}.border(.8.dp,Gold.copy(.39f),CardForm)

@Composable
private fun RankingScores(entry:RankingEntry, key:String, hero:Boolean) {
    val score = entry.rankingScore?.let(::rankingScoreTag)
    val original = entry.aggregateScore?.let(::rankingScoreTag)
    Column {
        if (score!=null) {
            Row(Modifier.testTag("ranking-score-$key").semantics { contentDescription="榜单分 $score" },
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Outlined.Star,null,Modifier.size(if(hero)18.dp else 15.dp),Gold)
                Word(score,if(hero)22 else 18,Gold,bold=true)
                Word("榜单分",12,Gold)
            }
        }
        if (original==null) Word("暂无原始评分",12,Mist,lines=2)
        else if (score!=original) Word("原始评分 $original/10",12,Mist,lines=2)
    }
}

@Composable
internal fun RankingCard(entry:RankingEntry,onSearch:(RankingSearchIntent)->Unit) {
    val title = remember(entry) { entry.filmName() }
    val description = remember(entry) { entry.filmDescription() }
    val rank = entry.rank
    val hero = rank==1
    val key = remember(entry.canonicalId) { canonicalTestKey(entry.canonicalId) }
    val open = { onSearch(RankingSearchIntent(entry.canonicalId,title,entry.aliases.toList(),entry.releaseYear)) }
    val narrow=LocalConfiguration.current.screenWidthDp<350
    val compact=LocalDensity.current.fontScale>1.15f || LocalConfiguration.current.screenWidthDp<320
    val name = "搜索《$title》"
    val poster = RoundedCornerShape(10.dp)
    val card = Modifier.fillMaxWidth().testTag("ranking-card-$key").semantics {
        contentDescription=rankingCardContentDescription(entry,title,"原始评分")
    }.then(if(hero) Modifier.premiereFrame() else Modifier.clip(RoundedCornerShape(10.dp)))
        .campClick(name,action=open)
    val search = @Composable {
        IconButton(onClick=open,modifier=Modifier.size(rankingVisualContract.minimumTouchTargetDp.dp)
            .testTag("ranking-search-$key")) {
            Icon(Icons.Outlined.Search,name,Modifier.size(34.dp)
                .background(if(hero) Gold else Gold.copy(.12f),CircleShape)
                .padding(7.dp),tint=if(hero) Cinema else Gold)
        }
    }
    Row(card.padding(horizontal=if(hero)12.dp else 0.dp,vertical=if(hero)12.dp else 6.dp),
        horizontalArrangement=Arrangement.spacedBy(if(narrow || compact)9.dp else 12.dp),
        verticalAlignment=Alignment.CenterVertically) {
        if (!hero && !compact) {
            val metal=when(rank) { 2->Color(0xFFD3E1EF); 3->Color(0xFFF3AE86); else->Mist }
            val digits = rank?.toString()?.padStart(2,'0') ?: "—"
            Text(digits,Modifier.widthIn(min=25.dp).align(Alignment.Top).padding(top=3.dp),
                color=metal,fontWeight=FontWeight.Black,fontStyle=androidx.compose.ui.text.font.FontStyle.Italic,
                fontSize=when(digits.length){ 2->20.sp; 3->16.sp; else->13.sp })
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            if (!hero && compact && rank!=null) Word("第 $rank 名",13,Gold,bold=true)
            Box(Modifier.size(if(hero && !compact) (if(narrow)94.dp else 108.dp) else rankingVisualContract.posterWidthDp.dp,
                if(hero && !compact) (if(narrow)138.dp else 158.dp) else rankingVisualContract.posterHeightDp.dp)
                .clip(poster).border(.75.dp,if(hero)Gold.copy(.48f) else Cloud.copy(.13f),poster)) {
                RankingPoster(entry.posterUrl,title,Modifier.fillMaxSize(),ContentScale.Crop)
            }
            if(compact) search()
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            if(hero) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Outlined.EmojiEvents,null,Modifier.size(18.dp),tint=Gold)
                Word("榜首",14,Gold,bold=true)
            }
            Word(title,if(hero)22 else 18,Cloud,lines=rankingVisualContract.titleMaxLines,bold=true)
            if(description.isNotBlank()) Word(description,13,Mist,lines=2)
            if(hero) rankingDisplaySummary(entry.summary)?.takeUnless { it.startsWith("《$title》是") }?.let {
                Word(it,13,Cloud.copy(.82f),lines=2)
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { RankingScores(entry,key,hero) }
                if(!compact) search()
            }
        }
    }
    if(!hero) HorizontalDivider(Modifier.padding(top=3.dp),color=Cloud.copy(.1f))
}

/** Reserve the same space for the tabs and first two posters on cold entry. */
@Composable
internal fun RankingLoadingState(includeTabs:Boolean) {
    val pulse = if(LocalStill.current) null else rememberInfiniteTransition(label="榜单载入").animateFloat(
        .07f,.13f,infiniteRepeatable(tween(820),RepeatMode.Reverse),label="海报占位")
    Column(Modifier.fillMaxWidth().testTag("ranking-loading").semantics { liveRegion=LiveRegionMode.Polite }) {
        if(includeTabs) Spacer(Modifier.height(96.dp))
        Box(Modifier.height(50.dp),contentAlignment=Alignment.CenterStart) {
            Word("正在加载排行榜…",14,Mist)
        }
        Canvas(Modifier.fillMaxWidth().height(337.dp)) {
            val tone=Cloud.copy(pulse?.value ?: .1f)
            fun block(left:Float,top:Float,width:Float,height:Float,radius:Float=8f) {
                drawRoundRect(tone,Offset(left.dp.toPx(),top.dp.toPx()),
                    Size(width.dp.toPx(),height.dp.toPx()),CornerRadius(radius.dp.toPx()))
            }
            val total=size.width.toDp().value
            block(0f,0f,total,182f,18f)
            block(12f,12f,108f,158f)
            block(0f,198f,26f,16f)
            block(38f,198f,84f,112f)
            repeat(2) { i ->
                val y=if(i==0)47f else 212f
                val w=(total-148f).coerceAtLeast(0f)
                block(134f,y,w*.85f,19f)
                block(134f,y+35f,w*.65f,11f)
                block(134f,y+65f,w*.54f,13f)
            }
        }
    }
}
