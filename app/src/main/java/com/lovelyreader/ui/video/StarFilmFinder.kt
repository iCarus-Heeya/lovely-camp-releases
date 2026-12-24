package com.lovelyreader.ui.video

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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lovelyreader.R
import kotlinx.coroutines.launch
import kotlin.math.*

import androidx.compose.ui.zIndex
import com.lovelyreader.ui.*
import com.lovelyreader.ui.video.ranking.*
import com.lovelyreader.video.VideoRecentViewing
import com.lovelyreader.video.VideoTitle
import com.lovelyreader.video.ranking.bundledPosterAssetPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import kotlin.random.Random

internal data class Pick(val id:String,val title:String,val poster:String,val info:String,val year:Int?=null)

private val listingYear = Regex("""(?<![0-9])(?:19|20)[0-9]{2}(?![0-9])""")

internal fun exactCatalogueResult(title: String, year: Int, results: List<VideoTitle>): VideoTitle? {
    val match = results.singleOrNull() ?: return null
    if (title.isBlank() || !match.name.trim().equals(title.trim(),ignoreCase=true)) return null
    if (match.detailUrl.isBlank() || match.id.isBlank()) return null
    val actual = listingYear.findAll(match.releaseInfo.orEmpty()).singleOrNull()?.value?.toIntOrNull()
    return match.takeIf { actual == year }
}

private data class DailyPicks(val day: Long, val items: List<Pick>)
@Volatile private var dailyPicks: DailyPicks? = null
private val catalogueLock = Mutex()
internal fun cachedPicks(): List<Pick>? =
    dailyPicks?.takeIf { it.day == LocalDate.now().toEpochDay() }?.items

/** Preserve real catalogue identity across navigation. Refresh the shuffle on the next local day. */
internal suspend fun filmPicks(context: android.content.Context): List<Pick> = withContext(Dispatchers.IO) {
    catalogueLock.withLock {
        val seed = LocalDate.now().toEpochDay()
        dailyPicks?.takeIf { it.day == seed }?.items ?: readPicks(context, seed).also {
            if (it.isNotEmpty()) dailyPicks = DailyPicks(seed, it)
        }
    }
}

private fun readPicks(context: android.content.Context, seed: Long): List<Pick> =
    runCatching {
        context.assets.open("ranking/showcase.ndjson").bufferedReader().useLines { lines ->
            lines.mapNotNull { line ->
                val item=JSONObject(line)
                val id=item.getString("canonicalId")
                val art=bundledPosterAssetPath(id) ?: return@mapNotNull null
                val names=item.optJSONArray("aliases")
                val title=rankingPreferredDisplayTitle(item.getString("displayTitle"),
                    item.optString("originalTitle").takeUnless { it=="null" },
                    List(names?.length() ?: 0){ names!!.getString(it) } + item.optString("searchTitle"))
                if(title.isBlank() || title.length>26) return@mapNotNull null
                val genres=item.optJSONArray("genres")
                val facts=listOfNotNull(item.optInt("releaseYear").takeIf {it>0}?.toString(),
                    item.optJSONArray("countries")?.optString(0)?.takeIf{it.isNotBlank()}?.let(::rankingRegionLabel),
                    List(minOf(genres?.length() ?: 0,2)) {rankingGenreLabel(genres!!.getString(it))}
                        .joinToString("、").takeIf{it.isNotEmpty()}).joinToString(" · ")
                Pick(id,title,"asset://$art",facts,item.optInt("releaseYear").takeIf { it>0 })
            }.distinctBy { it.title }.toList().shuffled(Random(seed)).take(9)
        }
    }.getOrDefault(emptyList())

@Composable
internal fun StarFilmFinder(
    rootStatus:DramaRootUiState, query:String, search:DramaSearchUiState,
    recent:VideoRecentViewing?, searchHistory:List<String>,
    onClearSearchHistory:()->Unit, onResumeRecent:(VideoRecentViewing)->Unit,
    onSearch:(String)->Unit, onRetrySearch:()->Unit, onOpenTitle:(VideoTitle)->Unit,
    onOpenDownloads:()->Unit,onOpenRankings:()->Unit,onShowDiagnostics:()->Unit,
    onPick:(Pick)->Unit, onEdit:()->Unit,
    onBack:()->Unit, listState:LazyListState, modifier:Modifier=Modifier
) {
    var input by rememberSaveable(query) {mutableStateOf(query)}
    val focus=LocalFocusManager.current
    val scope=rememberCoroutineScope()
    val submitted=query.isNotBlank() && input.trim()==query.trim()
    var focused by remember { mutableStateOf(false) }
    val clear={
        focus.clearFocus()
        input=""
        onSearch("")
        scope.launch { listState.scrollToItem(0) }
        Unit
    }
    val submit:(String)->Unit={ value ->
        val term=value.trim()
        if(term.isNotEmpty()) {
            input=term
            focus.clearFocus()
            onSearch(term)
            scope.launch { listState.scrollToItem(0) }
        }
    }
    val context=LocalContext.current.applicationContext
    var films by remember(context) { mutableStateOf(cachedPicks()) }
    LaunchedEffect(submitted) { if(!submitted && films==null) films=filmPicks(context) }
    TheaterBackdrop(modifier) {
        Column(Modifier.fillMaxSize()) {
            JournalHeader("搜剧",onBack,Cloud) {
                Orb(Icons.Outlined.Troubleshoot,"片源诊断",Mist,onShowDiagnostics)
                Orb(Icons.Outlined.FileDownload,"下载列表",Cloud,onOpenDownloads)
            }
            Box(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=7.dp)) {
                ExploreField(input,{onEdit();input=it},"输入剧名",{submit(input)},clear,dark=true,
                    pending=submitted && search.isLoading, focused={if(it) onEdit();focused=it})
            }
            LazyColumn(state=listState,modifier=Modifier.weight(1f).fillMaxWidth(),
                contentPadding=PaddingValues(bottom=30.dp)) {
                if(!submitted) {
                    if(focused && searchHistory.isNotEmpty()) item {
                        Box(Modifier.padding(horizontal=18.dp)) {RecentTerms(searchHistory,true,submit,onClearSearchHistory)}
                    }
                    item {
                        Row(Modifier.padding(horizontal=18.dp,vertical=6.dp).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Word("今日片单",21,Cloud,Modifier.weight(1f),brush=true)
                            Capsule("排行榜",Gold,Cinema,Icons.Outlined.EmojiEvents,action=onOpenRankings)
                        }
                    }
                    item {
                        val selection=films
                        when {
                            selection==null -> Box(Modifier.fillMaxWidth().height(268.dp),contentAlignment=Alignment.Center) {
                                DiscoveryArt(true)
                            }
                            selection.isEmpty() -> ExploreNotice("浏览电影和剧集","从评分榜选一部喜欢的作品","打开榜单",
                                true,icon=Icons.Outlined.Theaters,click=onOpenRankings)
                            else -> FilmStage(selection) { pick ->
                                input = pick.title
                                focus.clearFocus()
                                onPick(pick)
                                scope.launch { listState.scrollToItem(0) }
                            }
                        }
                    }
                    dramaHomeAvailabilityMessage(rootStatus)?.let { warning ->
                        item { Word(warning,14,Gold,Modifier.fillMaxWidth().padding(16.dp),lines=2,center=true) }
                    }
                    if(!focused && searchHistory.isNotEmpty()) item {
                        Box(Modifier.padding(horizontal=18.dp)) { RecentTerms(searchHistory,true,submit,onClearSearchHistory) }
                    }
                    if(recent!=null) item {
                        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp).clip(CardForm)
                            .background(Cloud.copy(.065f)).campClick{onResumeRecent(recent)}.padding(12.dp),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                            DramaPoster(recent.posterUrl,recent.titleName,Modifier.size(42.dp,58.dp).clip(RoundedCornerShape(6.dp)))
                            Column(Modifier.weight(1f)) {
                                Word(recent.titleName,17,Cloud,bold=true)
                                Word(listOfNotNull("继续观看",recent.episodeLabel).joinToString(" · "),13,Mist)
                            }
                            Icon(Icons.Outlined.PlayCircle,"继续播放",Modifier.size(29.dp),tint=Gold)
                        }
                    }
                } else {
                    item {
                        Row(Modifier.padding(horizontal=18.dp).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Word(if(search.results.isNotEmpty()) "找到 ${search.results.size} 部" else if(search.error!=null) "《$query》" else "搜索结果",18,
                                Cloud,Modifier.weight(1f),bold=true)
                            TextButton(onClick=onOpenRankings){Word("排行榜  ›",14,Gold)}
                        }
                    }
                    if(search.isLoading || search.results.isEmpty()) item {
                        when {
                            search.isLoading -> ExploreNotice("正在找《$query》",if (search.message.contains("连接")) "正在连接片源…" else "",dark=true,busy=true,icon=Icons.Outlined.Movie)
                            search.canRetry || search.error!=null -> SearchRecovery(search,onRetrySearch,onShowDiagnostics,
                                onOpenDownloads,clear)
                            else -> ExploreNotice("没找到《$query》","试试更短的剧名，或从片单里挑一部。","回到片单",true,
                                icon=Icons.Outlined.SearchOff,click=clear)
                        }
                    }
                    val only=search.results.singleOrNull()
                    if(only!=null) item { SoloResult(only){ onOpenTitle(only) } }
                    else items(search.results,key={it.id}) { title -> FilmResult(title){onOpenTitle(title)} }
                }
            }
        }
    }
}

/** The source picker only exists after opening a title, never on a failed search. */
internal fun finderFailureReason(state:DramaSearchUiState):String = when(state.error) {
    DramaRequestError.TargetTls -> "无法验证片源的安全连接。试试切换网络后重新搜索，或先看已下载的剧集。"
    DramaRequestError.Network -> "暂时连不上片源。检查网络后，可以用原来的剧名重试。"
    else -> state.message.ifBlank { "片源暂时无法读取，请稍后重试。" }
}

@Composable
private fun SearchRecovery(state:DramaSearchUiState,retry:()->Unit,diagnostics:()->Unit,
                           downloads:()->Unit,showFilms:()->Unit) {
    val large=LocalDensity.current.fontScale>1.25f || LocalConfiguration.current.screenWidthDp<340
    Column(Modifier.fillMaxWidth().campScene(state.error ?: "error").padding(horizontal=16.dp,vertical=6.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Column(Modifier.fillMaxWidth().clip(CardForm)
            .background(Brush.linearGradient(listOf(Color(0xFF392C34),Wine)))
            .border(.8.dp,Gold.copy(.19f),CardForm).padding(16.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.CloudOff,null,Modifier.size(36.dp).background(Gold.copy(.12f),CircleShape)
                    .padding(7.dp),Gold)
                Word("搜索未完成",20,Cloud,Modifier.weight(1f).semantics {liveRegion=LiveRegionMode.Polite},bold=true)
            }
            Word(finderFailureReason(state),15,Cloud.copy(.85f),lines=6)
            if (large) {
                Capsule("重新搜索",Gold,Cinema,Icons.Outlined.Refresh,Modifier.fillMaxWidth(),retry)
                Capsule("片源诊断",Cloud.copy(.08f),Cloud,modifier=Modifier.fillMaxWidth(),action=diagnostics)
            } else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                Capsule("重新搜索",Gold,Cinema,Icons.Outlined.Refresh,Modifier.weight(1.12f),retry)
                Capsule("片源诊断",Cloud.copy(.08f),Cloud,modifier=Modifier.weight(1f),action=diagnostics)
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min=58.dp).clip(CardForm).campClick(action=downloads)
            .padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically) {
            Icon(Icons.Outlined.FileDownload,null,tint=Gold)
            Word("查看下载列表",16,Cloud,Modifier.weight(1f).padding(start=12.dp))
            Icon(Icons.Outlined.ChevronRight,null,tint=Mist)
        }
        HorizontalDivider(color=Cloud.copy(.1f))
        Row(Modifier.fillMaxWidth().heightIn(min=58.dp).clip(CardForm).campClick(action=showFilms)
            .padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically) {
            Icon(Icons.Outlined.Theaters,null,tint=Gold)
            Word("回到今日片单",16,Cloud,Modifier.weight(1f).padding(start=12.dp))
            Icon(Icons.Outlined.ChevronRight,null,tint=Mist)
        }
    }
}

@Composable
private fun FilmStage(films:List<Pick>,submit:(Pick)->Unit) {
    val still = LocalStill.current
    val pager=rememberPagerState(initialPage=films.size/2) {films.size}
    val selected=films[pager.currentPage]
    val scope=rememberCoroutineScope()
    val maxPoster=(LocalConfiguration.current.screenHeightDp.dp*.255f).coerceIn(132.dp,192.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w=minOf(maxWidth*.46f,maxPoster)
        val h=w*1.45f
        Canvas(Modifier.fillMaxWidth().height(h+30.dp)){
            val c=Offset(size.width/2,size.height*.7f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFCE8356).copy(.48f),Color.Transparent),
                c,size.width*.52f),size.width*.52f,c)
            val beam=Path().apply {
                moveTo(size.width*.25f,0f);lineTo(size.width*.75f,0f);lineTo(size.width*.99f,size.height)
                lineTo(size.width*.01f,size.height);close()
            }
            drawPath(beam,Brush.verticalGradient(listOf(Color.Transparent,Gold.copy(.07f),Color.Transparent)))
            drawOval(Brush.radialGradient(listOf(Gold.copy(.33f),Color.Transparent),Offset(size.width*.5f,size.height*.95f),size.width*.48f),
                Offset(size.width*.04f,size.height*.91f),Size(size.width*.92f,size.height*.08f))
        }
        HorizontalPager(state=pager,contentPadding=PaddingValues(horizontal=(maxWidth-w)/2),
            modifier=Modifier.fillMaxWidth().height(h+32.dp),pageSpacing=if(still) 10.dp else (-12).dp,key={films[it].id}) { i ->
            val film=films[i]
            Box(Modifier.fillMaxWidth().height(h).zIndex(if(i==pager.currentPage)1f else 0f).graphicsLayer {
                val delta=if (still) 0f else ((i-pager.currentPage)-pager.currentPageOffsetFraction).coerceIn(-1f,1f)
                val amount=abs(delta)
                rotationZ=delta*8
                rotationY=delta*-18
                cameraDistance=14*density
                scaleX=1f-.17f*amount
                scaleY=scaleX
                translationY=amount*size.height*.04f
                alpha=1f-.52f*amount
            }.shadow(12.dp,CardForm).clip(CardForm).background(Wine).border(.9.dp,Gold.copy(.46f),CardForm)
                .campClick(label=if(i==pager.currentPage)"搜这部" else "选中${film.title}") {
                    if(i==pager.currentPage) submit(film) else scope.launch{pager.goTo(i,still)}
                }) { RankingPoster(film.poster,film.title,Modifier.fillMaxSize(),ContentScale.Crop) }
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal=20.dp),horizontalAlignment=Alignment.CenterHorizontally,
        verticalArrangement=Arrangement.spacedBy(7.dp)){
        PageBeads(pager,Gold,Cloud.copy(.29f),Modifier.padding(vertical=1.dp))
        Word(selected.title,25,Cloud,Modifier.campScene(selected.id,animateInitial=false)
            .campClick("搜这部") { submit(selected) },lines=2,brush=true,center=true)
        if(selected.info.isNotBlank())Word(selected.info,13,Mist,lines=2,center=true)
        Capsule("搜这部",Gold,Cinema,Icons.Outlined.Search,Modifier.padding(top=5.dp,bottom=11.dp).width(136.dp)){
            submit(selected)
        }
    }
}

@Composable
private fun FilmResult(title:VideoTitle,open:()->Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=5.dp).clip(CardForm)
        .background(Cloud.copy(.05f)).campClick("查看选集",action=open).padding(12.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(13.dp)){
        DramaPoster(title.posterUrl,title.name,Modifier.size(82.dp,116.dp).artOrigin(title.id).clip(RoundedCornerShape(10.dp)))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Word(title.name,18,Cloud,lines=2,bold=true)
            listOfNotNull(title.releaseInfo,title.categoryInfo).filter { it.isNotBlank() }.joinToString(" · ")
                .takeIf {it.isNotBlank()}?.let { Word(it,13,Mist,lines=2) }
            (title.castInfo?.takeIf{it.isNotBlank()}?.let(::filmCredits) ?: title.summary)?.let { Word(it,13,Mist,lines=2) }
            Word(title.updateInfo?.takeIf { it.isNotBlank() } ?: "查看选集",13,Gold,lines=2)
        }
        Icon(Icons.Outlined.ChevronRight,"选集",Modifier.size(17.dp),tint=Gold)
    }
}

@Composable
private fun SoloResult(title:VideoTitle,open:()->Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp).clip(CardForm)
        .background(Brush.verticalGradient(listOf(Color(0xFF412F36),Wine,Cinema)))
        .border(.7.dp,Gold.copy(.16f),CardForm)) {
        Canvas(Modifier.fillMaxWidth().height(248.dp)){
            val c=Offset(size.width*.5f,size.height*.46f)
            drawCircle(Brush.radialGradient(listOf(Gold.copy(.33f),Color.Transparent),c,size.width*.5f),size.width*.5f,c)
        }
        Column(Modifier.fillMaxWidth().padding(18.dp),horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.spacedBy(8.dp)){
            DramaPoster(title.posterUrl,title.name,Modifier.size(126.dp,178.dp).artOrigin(title.id)
                .shadow(10.dp,RoundedCornerShape(13.dp)).clip(RoundedCornerShape(13.dp))
                .campClick("查看选集",action=open))
            Word(title.name,22,Cloud,Modifier.campClick(action=open),lines=3,bold=true,center=true)
            val info=listOfNotNull(title.releaseInfo,title.categoryInfo,title.updateInfo).filter(String::isNotBlank)
            if(info.isNotEmpty())Word(info.joinToString(" · "),14,Gold,lines=3,center=true)
            title.castInfo?.takeIf(String::isNotBlank)?.let {Word(filmCredits(it),13,Mist,lines=2,center=true)}
            Capsule("查看选集",Gold,Cinema,Icons.Outlined.PlayArrow,Modifier.padding(top=6.dp).fillMaxWidth(),open)
        }
    }
}
