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

internal fun RankingRequest.facetLabels(capabilities: RankingCapabilities): List<String> =
    listOfNotNull(capabilities.normalizedPeriods().firstOrNull { it.id==period }?.label,
        capabilities.normalizedRegions().firstOrNull { it.id==region }?.label,year?.toString(),
        capabilities.normalizedGenres().firstOrNull { it.id==genre }?.label,
        capabilities.normalizedLanguages().firstOrNull { it.id==language }?.label)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RankingControls(request: RankingRequest?, capabilities: RankingCapabilities,
                              refreshing:Boolean, back:()->Unit, refresh:()->Unit,
                              apply:(RankingRequest)->Unit) {
    var editing by rememberSaveable { mutableStateOf(rankingFiltersExpandedByDefault) }
    val enabled=request!=null && capabilities.canLoadRanking
    val facets=request?.facetLabels(capabilities).orEmpty()
    val filterable=enabled && with(capabilities) {
        normalizedPeriods().isNotEmpty() || normalizedRegions().isNotEmpty() || normalizedYears().isNotEmpty() ||
            normalizedGenres().isNotEmpty() || normalizedLanguages().isNotEmpty()
    }
    JournalHeader("排行榜",back,Cloud) {
        IconButton(onClick=refresh,enabled=!refreshing) {
            if(refreshing) CircularProgressIndicator(Modifier.size(19.dp),color=Gold,strokeWidth=2.dp)
            else Icon(Icons.Outlined.Refresh, "刷新排行榜",tint=Cloud)
        }
        if(filterable) Capsule("筛选"+if(facets.size>1)" · ${facets.size}" else "",Gold,Cinema,Icons.Outlined.Tune,
            Modifier.testTag("ranking-more-filters")) { editing=true }
    }
    if(!enabled || request==null) return
    val boards=capabilities.normalizedBoards()
    LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(22.dp)) {
        items(boards,key={it.id}) { board ->
            val active=board.id==request.boardId
            Column(Modifier.heightIn(min=46.dp).testTag("ranking-board-tab-${board.id}")
                .semantics { selected=active }.clickable {
                    if(!active) apply(request.copy(boardId=board.id,cursor=null))
                },horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Word(board.label,17,if(active) Gold else Mist,bold=active)
                Spacer(Modifier.height(5.dp))
                Box(Modifier.height(3.dp).width(24.dp).background(if(active) Gold else Color.Transparent,CircleShape))
            }
        }
    }
    LazyRow(contentPadding=PaddingValues(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        items(capabilities.normalizedMediaTypes()) { media ->
            Choice(mediaTypeLabel(media),request.mediaType==media,true,Modifier.testTag("ranking-media-${media.name}")) {
                if(request.mediaType!=media) apply(request.copy(mediaType=media,cursor=null))
            }
        }
    }
    if(editing && filterable) {
        ModalBottomSheet(onDismissRequest={editing=false},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
            modifier=Modifier.statusBarsPadding(),containerColor=Wine,contentColor=Cloud,dragHandle=null) {
            SheetContrast(darkHeader=true,darkSheet=true)
            var draft by remember(request) { mutableStateOf(request.copy(cursor=null)) }
            Row(Modifier.fillMaxWidth().padding(start=20.dp,end=10.dp,top=10.dp),verticalAlignment=Alignment.CenterVertically) {
                Word("筛选榜单",22,Cloud,Modifier.weight(1f),bold=true)
                IconButton(onClick={editing=false}) { Icon(Icons.Outlined.Close,"取消筛选",tint=Cloud) }
            }
            Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()).padding(horizontal=18.dp)) {
                Facet("时间范围",capabilities.normalizedPeriods(),draft.period,"period") {draft=draft.copy(period=it)}
                Facet("制作国家 / 地区",prioritizedRegionOptions(capabilities.normalizedRegions(),request.region),draft.region,"region") {draft=draft.copy(region=it)}
                Facet("年份",capabilities.normalizedYears().map {RankingFilterOption(it.toString(),it.toString())},
                    draft.year?.toString(),"year") {draft=draft.copy(year=it?.toIntOrNull())}
                Facet("类型",capabilities.normalizedGenres(),draft.genre,"genre") {draft=draft.copy(genre=it)}
                Facet("语言",capabilities.normalizedLanguages(),draft.language,"language") {draft=draft.copy(language=it)}
            }
            Row(Modifier.fillMaxWidth().padding(16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Capsule("清空条件",Cloud.copy(.09f),Cloud,modifier=Modifier.weight(1f)){draft=draft.withoutFacets()}
                Capsule("查看榜单",Gold,Cinema,modifier=Modifier.weight(1.5f)){
                    editing=false
                    if(draft!=request.copy(cursor=null)) apply(draft)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Facet(label:String,options:List<RankingFilterOption>,selectedId:String?,tag:String,choose:(String?)->Unit) {
    if(options.isEmpty()) return
    var all by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min=42.dp),verticalAlignment=Alignment.CenterVertically) {
        Word(label,16,Cloud,Modifier.weight(1f),bold=true)
        if(options.size>7) TextButton(onClick={all=!all}) { Word(if(all)"收起" else "全部 ${options.size} 项",13,Gold) }
    }
    FlowRow(horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        Choice("全部", selectedId==null,true,Modifier.testTag("ranking-$tag-all")) {choose(null)}
        options.filterIndexed { i,o -> all || i<7 || o.id==selectedId }.forEach { option ->
            Choice(option.label,selectedId==option.id,true,Modifier.testTag("ranking-$tag-${option.id}")) {choose(option.id)}
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
internal fun RankingSnapshotMeta(state:RankingSnapshotUiState) {
    val uri=LocalUriHandler.current
    val snapshot=state.snapshot
    val online=state.source in listOf(RankingDataSource.NETWORK,RankingDataSource.CACHE_FRESH,RankingDataSource.CACHE_STALE)
    val terms=state.request.facetLabels(state.capabilities)
    Column(Modifier.fillMaxWidth().testTag("ranking-snapshot-meta").semantics { liveRegion=LiveRegionMode.Polite }
        .padding(vertical=4.dp)) {
        Word(listOfNotNull(terms.joinToString(" · ").ifBlank { null } ?: "不限时间",
            snapshot.totalCount?.let{"共 $it 部"},rankingDataSourceLabel(state.source),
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

@Composable
internal fun RankingCard(entry:RankingEntry,onSearch:(RankingSearchIntent)->Unit) {
    val title=remember(entry){entry.filmName()}
    val hero=entry.rank==1
    val rank=entry.rank
    val key=remember(entry.canonicalId){canonicalTestKey(entry.canonicalId)}
    val accent=when(rank){1 -> Gold;2 -> Color(0xFFD3E1EF);3 -> Color(0xFFF5B697);else -> Mist}
    val open={onSearch(RankingSearchIntent(entry.canonicalId,title,entry.aliases.toList()))}
    Row(Modifier.fillMaxWidth().testTag("ranking-card-$key").semantics {
        contentDescription=rankingCardContentDescription(entry,title,"原始评分")
    }.clip(CardForm).then(if(hero) Modifier.background(Brush.linearGradient(listOf(Color(0xFF624331),Color(0xFF372734),Wine)))
        .border(1.dp,Gold.copy(.46f),CardForm) else Modifier.background(Cloud.copy(.045f)))
        .clickable(onClickLabel="搜索《$title》",onClick=open).padding(if(hero) 13.dp else 10.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(13.dp)) {
        Box(Modifier.size(if(hero) 108.dp else rankingVisualContract.posterWidthDp.dp,
            if(hero) 158.dp else rankingVisualContract.posterHeightDp.dp)
            .shadow(7.dp,RoundedCornerShape(11.dp)).clip(RoundedCornerShape(11.dp))) {
            RankingPoster(entry.posterUrl,title,Modifier.fillMaxSize(),ContentScale.Crop)
            Box(Modifier.align(Alignment.TopStart).background(accent,RoundedCornerShape(bottomEnd=12.dp))
                .padding(horizontal=9.dp,vertical=3.dp).semantics{ contentDescription=rank?.let{"第 $it 名"}?:"当前榜单" }) {
                Text(rank?.toString()?.padStart(2,'0')?:"—",color=Cinema,fontWeight=FontWeight.Black,fontSize=16.sp)
            }
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            if(hero) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Outlined.EmojiEvents,null,Modifier.size(17.dp),tint=Gold)
                Word("榜首",13,Gold,bold=true)
            }
            Word(title,if(hero) 21 else 17,Cloud,lines=rankingVisualContract.titleMaxLines,bold=true)
            entry.filmDescription().takeIf { it.isNotBlank() }?.let { Word(it,13,Mist,lines=2) }
            if(hero) rankingDisplaySummary(entry.summary)?.takeUnless { it.startsWith("《$title》是") }?.let {
                Word(it,13,Cloud.copy(.82f),lines=2)
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    entry.rankingScore?.let { score ->
                        Row(Modifier.testTag("ranking-score-$key").semantics {contentDescription="评分 ${rankingScoreTag(score)}"},
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                            Icon(Icons.Outlined.Star,null,Modifier.size(16.dp),tint=Gold)
                            Word(rankingScoreTag(score),19,Gold,bold=true)
                            Word("榜单分",12,Gold)
                        }
                    }
                    val actual=entry.aggregateScore
                    if(actual==null) Word("暂无原始评分",12,Mist)
                    else if(entry.rankingScore?.let(::rankingScoreTag)!=rankingScoreTag(actual))
                        Word("原始评分 ${rankingScoreTag(actual)}/10",12,Mist,lines=2)
                }
                IconButton(onClick=open,modifier=Modifier.size(rankingVisualContract.minimumTouchTargetDp.dp)
                    .testTag("ranking-search-$key")) {
                    Icon(Icons.Outlined.Search,"搜索《$title》",Modifier.size(34.dp).background(Cloud.copy(.1f),CircleShape)
                        .padding(7.dp),tint=Gold)
                }
            }
        }
    }
}
