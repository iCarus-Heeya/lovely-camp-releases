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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lovelyreader.R
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import kotlin.math.*

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import com.lovelyreader.ui.*
import com.lovelyreader.video.*

// A title can have multiple editions and several sources with identical labels.
// Reuse the same stable title / source boundaries as episode checkpoints.
internal fun resumeHint(
    title: VideoTitle?, source: VideoSource?, episodes: List<VideoEpisode>, history: List<VideoRecentViewing>
): Pair<VideoEpisode,Long>? {
    if(title==null || source==null || episodes.isEmpty()) return null
    val key = videoWatchTitleKey(title)
    val recent = history.firstOrNull {
        it.positionMillis > 0 && videoSourceKey(it.sourceId)==videoSourceKey(source.id) &&
            videoTitleKey(it.titleId,it.titleName,it.titleDetailUrl)==key
    } ?: return null
    val route = videoPageRoute(recent.episodeId.substringAfter("#episode-",""))
    val matching = episodes.singleOrNull {
        it.sourceId==source.id && (it.id==recent.episodeId || route!=null && videoPageRoute(it.url)==route)
    } ?: return null
    return matching to recent.positionMillis
}

// Reorder the display only. Resume, next, and offline selection all keep provider IDs.
internal fun visibleEpisodes(items:List<VideoEpisode>, reverse:Boolean):List<VideoEpisode> =
    if (reverse) items.asReversed() else items

// Some providers give two playable URLs the very same episode number.
// Assign labels in source order before applying display order. These suffixes
// never become part of a provider ID, a checkpoint or a download request.
internal data class EpisodeMark(val chip: String, val label: String)

internal fun episodeMarks(items: List<VideoEpisode>): Map<String, EpisodeMark> {
    val groups = items.groupBy { dramaEpisodeDisplayLabel(it.label) }
    return buildMap {
        groups.forEach { (number, group) ->
            if (group.size > 1) group.forEachIndexed { index, episode ->
                val suffix = if (index < 26) ('A' + index).toString() else "·${index+1}"
                val short = if (number.length < 6) number + suffix else "$suffix · $number"
                put(episode.id, EpisodeMark(short, "${episode.label} $suffix"))
            }
        }
    }
}

internal fun episodeRangeLabel(
    items: List<VideoEpisode>, start: Int, marks: Map<String, EpisodeMark> = emptyMap()
): String {
    fun label(episode: VideoEpisode) = marks[episode.id]?.chip ?: dramaEpisodeDisplayLabel(episode.label)
    val from = label(items[start])
    val end = minOf(start+19, items.lastIndex)
    return if (start == end) from else "$from – ${label(items[end])}"
}

internal fun filmCredits(value: String): String {
    val names = value.split(',', '，', '、').map(String::trim).filter(String::isNotEmpty)
    // Provider teasers can end mid-name. Keep the first three intact in the byline.
    return names.take(3).joinToString("、") + if (names.size > 3) " 等" else ""
}

@Composable
private fun TitleBillboard(title:VideoTitle, episodeCount:Int, resume:Pair<VideoEpisode,Long>?, marks:Map<String, EpisodeMark>) {
    val compact=LocalConfiguration.current.screenWidthDp<350 || LocalDensity.current.fontScale>1.2f
    val cover=RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth().drawWithCache {
        val c=Offset(size.width*.14f,size.height*.44f)
        val r=size.height*.85f
        val beam=Brush.radialGradient(listOf(Gold.copy(.19f),Color.Transparent),c,r)
        onDrawBehind { drawCircle(beam,r,c) }
    }.padding(vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(16.dp),
        verticalAlignment=Alignment.CenterVertically) {
        DramaPoster(title.posterUrl,title.name,Modifier.width(if(compact)92.dp else 110.dp)
            .aspectRatio(.716f).artOrigin("film:"+title.name).artLanding(title.id,"film:"+title.name).shadow(12.dp,cover)
            .border(.8.dp,Gold.copy(.32f),cover))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            val status=title.updateInfo?.takeIf(String::isNotBlank) ?: if(episodeCount>0) "共 $episodeCount 集" else null
            if(status!=null) Row(verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(6.dp).background(Gold,CircleShape))
                Word(status,13,Gold,lines=2,bold=true)
            }
            Word(title.name,if(compact || title.name.length>=8)22 else 26,Cloud,
                Modifier.semantics{heading()},lines=4,brush=true)
            listOfNotNull(title.releaseInfo,title.categoryInfo).filter(String::isNotBlank)
                .joinToString(" · ").takeIf(String::isNotBlank)?.let { Word(it,14,Cloud,lines=3) }
            title.castInfo?.takeIf(String::isNotBlank)?.let { Word(filmCredits(it),13,Mist,lines=3) }
            if(resume!=null) {
                Word("上次看到 ${marks[resume.first.id]?.label ?: resume.first.label}  ·  ${starClock(resume.second)}",13,Gold,lines=2)
            }
        }
    }
}

@Composable
private fun SourceChooser(
    items:List<VideoSource>, current:VideoSource?, choose:(VideoSource)->Unit, close:()->Unit
) {
    CampSheet("切换片源",true,close) {
        val first=items.indexOfFirst {it.id==current?.id}
        val list=rememberLazyListState((first-1).coerceAtLeast(0))
        LazyColumn(Modifier.fillMaxWidth().weight(1f,fill=false),state=list,
            verticalArrangement=Arrangement.spacedBy(5.dp)) {
            items(items.size,key={items[it].id}) { index ->
                val item=items[index]
                val active=item.id==current?.id
                val ink=if(active)Gold else Cloud
                Row(Modifier.fillMaxWidth().heightIn(min=56.dp).clip(RoundedCornerShape(14.dp))
                    .background(if(active)Gold.copy(.13f) else Cloud.copy(.05f))
                    .semantics { selected=active }
                    .campClick(role=Role.RadioButton){
                        close()
                        if(!active) choose(item)
                    }.padding(horizontal=15.dp,vertical=12.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(13.dp)) {
                    Word((index+1).toString().padStart(2,'0'),13,ink.copy(.76f))
                    Word(item.label.ifBlank { "片源 ${index+1}" },16,ink,Modifier.weight(1f),lines=Int.MAX_VALUE,bold=active)
                    if(active) Icon(Icons.Outlined.Check,"当前片源",Modifier.size(20.dp),tint=Gold)
                }
            }
        }
    }
}

@Composable
internal fun DramaDetailCompactScreen(
    detailTitle: VideoTitle?, detailMessage: String, isLoading: Boolean,
    detailCanRetry: Boolean = false, onRetry: (() -> Unit)? = null,
    sources: List<VideoSource>, selectedSource: VideoSource?, episodes: List<VideoEpisode>,
    selectedEpisodeIds: Set<String>, onBack: () -> Unit, onSelectSource: (VideoSource) -> Unit,
    onToggleEpisode: (String) -> Unit, onPlayEpisode: (VideoEpisode) -> Unit,
    onEnqueueSelected: () -> Unit, modifier: Modifier = Modifier,
    submitting: Boolean = false, isWatched: Boolean = false, onToggleWatch: () -> Unit = {},
    confirmed: Boolean = true, history:List<VideoRecentViewing> = emptyList()
) {
    val resume = remember(detailTitle,selectedSource,episodes,history) {
        resumeHint(detailTitle,selectedSource,episodes,history)
    }
    var batch by rememberSaveable(detailTitle?.id,selectedSource?.id) {mutableStateOf(false)}
    var expanded by rememberSaveable(detailTitle?.id) {mutableStateOf(false)}
    var picking by rememberSaveable(detailTitle?.id) { mutableStateOf(false) }
    var reverse by rememberSaveable(detailTitle?.id) { mutableStateOf(false) }
    val marks = remember(episodes) { episodeMarks(episodes) }
    val ordered=remember(episodes,reverse) { visibleEpisodes(episodes,reverse) }
    val grid=androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val scope=rememberCoroutineScope()
    val still=LocalStill.current
    val deep by remember(grid) { derivedStateOf { grid.firstVisibleItemIndex > 8 } }
    val locate:(Int)->Unit = { index ->
        // Count the measured header cells. Reverse and batch modes keep episode IDs stable.
        val target = if (index < 0) 0 else (grid.layoutInfo.totalItemsCount - ordered.size + index).coerceAtLeast(0)
        scope.launch {
            if (still) grid.scrollToItem(target) else grid.animateScrollToItem(target)
        }
        Unit
    }
    val closeBatch={
        selectedEpisodeIds.toList().forEach(onToggleEpisode)
        batch=false
    }
    BackHandler(enabled=batch) {closeBatch()}
    if(picking && !batch && sources.isNotEmpty()) SourceChooser(sources,selectedSource,onSelectSource) {picking=false}
    TheaterBackdrop(modifier) {
        Column(Modifier.fillMaxSize()) {
            JournalHeader(if(batch) "选择下载" else "剧集详情",if(batch) closeBatch else onBack,Cloud) {
                if (deep) Orb(Icons.Outlined.VerticalAlignTop,"回到剧集信息",Gold) { locate(-1) }
                else if(detailTitle!=null && !batch && confirmed) Capsule(if(isWatched)"移出想看" else "加入想看",
                    if(isWatched)Cloud.copy(.1f) else Gold,if(isWatched) Gold else Cinema,
                    if(isWatched) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkAdd,action=onToggleWatch)
            }
            LazyVerticalGrid(state=grid,columns=GridCells.Fixed(compactEpisodeGridColumns()),modifier=Modifier.weight(1f),
                contentPadding=PaddingValues(start=16.dp,end=16.dp,top=10.dp,bottom=24.dp),
                verticalArrangement=Arrangement.spacedBy(9.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                if(detailTitle!=null && !batch) item(span={GridItemSpan(maxLineSpan)}) {
                    TitleBillboard(detailTitle,episodes.size,resume,marks)
                }
                if(episodes.isNotEmpty() && !isLoading && !batch) item(span={GridItemSpan(maxLineSpan)}) {
                    val start=resume?.first ?: episodes.first()
                    val compact=LocalDensity.current.fontScale>1.25f || LocalConfiguration.current.screenWidthDp<340
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        val action=when {
                            resume!=null -> "继续看"
                            compact || episodes.size==1 || start.label.length>7 -> "播放"
                            else -> "播放 " + (marks[start.id]?.label ?: start.label)
                        }
                        Capsule(action,Gold,Cinema,Icons.Outlined.PlayArrow,Modifier.weight(1f)) { onPlayEpisode(start) }
                        Capsule("下载",Cloud.copy(.09f),Cloud,Icons.Outlined.Download) { batch=true }
                    }
                }
                if(!batch && !detailTitle?.summary.isNullOrBlank()) item(span={GridItemSpan(maxLineSpan)}) {
                    Row(Modifier.fillMaxWidth().then(if (LocalStill.current) Modifier else Modifier.animateContentSize()).heightIn(min=48.dp).campClick(if(expanded)"收起简介" else "查看简介"){expanded=!expanded}
                        .padding(vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Word(detailTitle?.summary.orEmpty(),14,Mist,Modifier.weight(1f),lines=if(expanded)Int.MAX_VALUE else 2)
                        Icon(if(expanded)Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,null,tint=Gold)
                    }
                }
                if(isLoading || detailCanRetry || detailMessage.isNotBlank()) item(span={GridItemSpan(maxLineSpan)}) {
                    Row(Modifier.fillMaxWidth().padding(vertical=3.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                        if(isLoading && !LocalStill.current) CircularProgressIndicator(Modifier.size(16.dp),color=Gold,strokeWidth=2.dp)
                        Word(detailMessage.ifBlank{"正在准备选集…"},13,if(detailCanRetry) Gold else Mist,Modifier.weight(1f),lines=4)
                        if(detailCanRetry && onRetry!=null) TextButton(onClick=onRetry,enabled=!isLoading){Word("重试",14,Gold)}
                    }
                }
                if(episodes.isNotEmpty() || sources.isNotEmpty() && !batch) item(span={GridItemSpan(maxLineSpan)}) {
                    Column(Modifier.fillMaxWidth()) {
                        if(batch && detailTitle!=null) {
                            Word(listOfNotNull(detailTitle.name,selectedSource?.label).joinToString("  ·  "),
                                15,Mist,Modifier.padding(bottom=6.dp),lines=2)
                        }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            Word(if(batch)"已选 ${selectedEpisodeIds.size} 集" else "选集",19,Cloud,bold=true)
                            if(!batch && episodes.isNotEmpty()) Word(episodes.size.toString(),14,Mist)
                            Spacer(Modifier.weight(1f))
                            if(sources.isNotEmpty() && !batch) {
                                val canChoose=sources.size>1 || selectedSource==null
                                Row(Modifier.widthIn(max=(LocalConfiguration.current.screenWidthDp*.40f).dp)
                                    .heightIn(min=48.dp).clip(CircleShape)
                                    .then(if(canChoose) Modifier.campClick("切换片源"){picking=true} else Modifier)
                                    .padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Layers,null,Modifier.size(17.dp),tint=Gold)
                                    Word(selectedSource?.label?.takeIf(String::isNotBlank) ?: "选片源",14,Gold,
                                        Modifier.weight(1f,fill=false).padding(start=5.dp),lines=2)
                                    if(canChoose) Icon(Icons.Outlined.ExpandMore,null,Modifier.size(18.dp),tint=Gold)
                                }
                            }
                            if(episodes.size>1) Row(Modifier.heightIn(min=48.dp).clip(CircleShape)
                                .semantics {selected=reverse}
                                .campClick(if(reverse)"恢复原顺序" else "倒序显示剧集"){reverse=!reverse}
                                .padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically) {
                                Icon(Icons.Outlined.SwapVert,null,Modifier.size(17.dp),tint=if(reverse)Gold else Mist)
                                Word(if(reverse)"原序" else "倒序",13,if(reverse)Gold else Mist)
                            }
                        }
                        if (marks.isNotEmpty()) {
                            Word("同号剧集按片源顺序标为 A、B…", 12, Mist, lines=2)
                        }
                    }
                }
                if (ordered.size > 24) item(span={GridItemSpan(maxLineSpan)}) {
                    LazyRow(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        val last = resume?.let { pair -> ordered.indexOfFirst { it.id==pair.first.id } } ?: -1
                        if (last >= 0) item { Choice("上次看到",true){ locate(last) } }
                        items((ordered.size+19)/20) { block ->
                            val index = block*20
                            val label=episodeRangeLabel(ordered,index,marks)
                            Choice(label,false,Modifier.widthIn(max=180.dp)) { locate(index) }
                        }
                    }
                }
                items(ordered,key={it.id}) { episode ->
                    val mark = marks[episode.id]
                    val chosen=batch && episode.id in selectedEpisodeIds
                    val last = !batch && resume?.first?.id==episode.id
                    val action=dramaEpisodeAction(if(batch)DramaEpisodeTapTarget.Card else DramaEpisodeTapTarget.PlayButton)
                    val fill by animateColorAsState(if(chosen) Gold else if(last) Gold.copy(.14f) else Cloud.copy(.083f),
                        tween(if(LocalStill.current) 0 else 155), label="选择剧集")
                    val motion=if(LocalStill.current) Modifier else Modifier.animateItem(
                        fadeInSpec=null,placementSpec=tween(230,easing=CampEase),fadeOutSpec=null)
                    Box(Modifier.fillMaxWidth().then(motion).heightIn(min=48.dp).clip(RoundedCornerShape(13.dp))
                        .background(fill)
                        .then(if (last) Modifier.border(1.dp,Gold,RoundedCornerShape(13.dp)) else Modifier)
                        .semantics {
                            if(batch) toggleableState=androidx.compose.ui.state.ToggleableState(chosen)
                            contentDescription=(if(batch)"选择 " else if(last)"继续播放 " else "播放 ")+(mark?.label ?: episode.label)
                        }
                        .campClick(enabled=!submitting,role=if(batch) Role.Checkbox else Role.Button) {when(action){
                            DramaEpisodeAction.OpenPlayer -> onPlayEpisode(episode)
                            DramaEpisodeAction.SelectForDownload -> onToggleEpisode(episode.id)
                        }}.padding(4.dp),contentAlignment=Alignment.Center) {
                        Word(mark?.chip ?: dramaEpisodeDisplayLabel(episode.label),15,if(chosen) Cinema else if(last) Gold else Cloud,
                            lines=2,bold=chosen || last,center=true)
                        if(chosen) Icon(Icons.Outlined.Check,null,Modifier.align(Alignment.TopEnd).size(12.dp),tint=Cinema)
                    }
                }
            }
            if(batch) Column(Modifier.fillMaxWidth().background(Wine).navigationBarsPadding().padding(14.dp)) {
                Word("仅支持片源提供可下载 MP4 的剧集",13,Mist,Modifier.padding(bottom=8.dp),lines=2)
                if(submitting || detailMessage.startsWith("已提交") || detailMessage.startsWith("所选") || detailMessage.contains("下载"))
                    Word(if(submitting) "正在检查可下载的剧集…" else detailMessage,13,Gold,Modifier.padding(bottom=8.dp),lines=3)
                Button(enabled=!submitting && batchDownloadEnabled(selectedEpisodeIds.size),onClick=onEnqueueSelected,
                    modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Cinema,
                        disabledContainerColor=Cloud.copy(.1f),disabledContentColor=Mist)) {
                    Word(if(selectedEpisodeIds.isEmpty()) "先选择要下载的集数" else selectedEpisodeDownloadLabel(selectedEpisodeIds.size),
                        15,LocalContentColor.current)
                }
            }
        }
    }
}

@Composable
internal fun DownloadQueueStyledScreen(tasks:List<VideoDownloadTask>,onBack:()->Unit,onRefresh:()->Unit,
                                        message:String, submitting:Boolean,retry:(VideoDownloadTask)->Unit,
                                        modifier:Modifier=Modifier) {
    var watching by remember { mutableStateOf<VideoDownloadTask?>(null) }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val active = tasks.any { it.status == VideoDownloadStatus.QUEUED || it.status == VideoDownloadStatus.DOWNLOADING }
    val refresh by rememberUpdatedState(onRefresh)
    LaunchedEffect(owner, active, watching) {
        if (watching==null) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            refresh()
            while (active) { delay(1800); refresh() }
        }
    }
    watching?.let { task ->
        val close = { watching = null }
        StarMovie(android.net.Uri.parse(task.localUri),close,close,
            task.titleName.ifBlank { "离线剧集" } + "  " + task.episodeLabel)
        return
    }
    TheaterBackdrop(modifier.campScene("downloads", fullPage=true)) {
        Column(Modifier.fillMaxSize()){
            JournalHeader("离线下载",onBack,Cloud){ Orb(Icons.Outlined.Refresh,"刷新下载列表",Gold,onRefresh) }
            if(message.isNotEmpty()) Word(message,14,Gold,Modifier.padding(horizontal=18.dp,vertical=9.dp),lines=4)
            if(tasks.isEmpty()) Column(Modifier.verticalScroll(rememberScrollState()).padding(top=48.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Box(Modifier.padding(horizontal=18.dp).fillMaxWidth().height(142.dp).clip(CardForm)) {
                    Horizon(Modifier.matchParentSize(),evening=true)
                    Icon(Icons.Outlined.CloudDownload,null,Modifier.align(Alignment.Center).size(64.dp)
                        .background(NightSky.copy(.7f),CircleShape).padding(14.dp),tint=Gold)
                }
                ExploreNotice("还没有离线剧集","在剧集详情里点「下载」选择集数。\n只有片源提供可下载的 MP4 时才能保存。",
                    "返回选片",true,icon=Icons.Outlined.LocalMovies,click=onBack)
            } else LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                val groups=tasks.groupBy{it.status}
                listOf(VideoDownloadStatus.DOWNLOADING,VideoDownloadStatus.QUEUED,VideoDownloadStatus.FAILED,VideoDownloadStatus.COMPLETED)
                    .forEach { status ->
                        val group=groups[status] ?: return@forEach
                        item { Word("${status.label()}  ·  ${group.size}",18,Cloud,Modifier.padding(vertical=6.dp),bold=true) }
                        items(group,key={it.id}) { task ->
                            Row(Modifier.fillMaxWidth().clip(CardForm).background(Cloud.copy(.06f)).padding(16.dp),
                                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
                                Icon(when(status){
                                    VideoDownloadStatus.COMPLETED -> Icons.Outlined.CheckCircle
                                    VideoDownloadStatus.FAILED -> Icons.Outlined.ErrorOutline
                                    else -> Icons.Outlined.Downloading
                                },null,tint=Gold)
                                Column(Modifier.weight(1f)){
                                    val episode = task.episodeLabel.ifBlank { recentEpisodeDisplayLabel(task.episodeId) }
                                    Word(task.titleName.ifBlank { episode },17,Cloud,lines=2,bold=true)
                                    Word(listOfNotNull(episode.takeIf { task.titleName.isNotBlank() },
                                        downloadSourceDisplayLabel(task.sourceId),task.progress?.let { "$it%" }).joinToString(" · "),13,Mist,lines=3)
                                    if(status==VideoDownloadStatus.DOWNLOADING) {
                                        val bar = Modifier.fillMaxWidth().padding(top=8.dp)
                                        val percent = task.progress
                                        if (percent != null) LinearProgressIndicator(progress={percent/100f},modifier=bar,color=Gold)
                                        else if (!LocalStill.current) LinearProgressIndicator(modifier=bar,color=Gold)
                                    }
                                    if(status==VideoDownloadStatus.FAILED) Word("下载未完成或文件已移除",12,Mist,lines=3)
                                }
                                when (status) {
                                    VideoDownloadStatus.COMPLETED -> if (task.localUri?.startsWith("content://") == true)
                                        Capsule("播放",Gold,Cinema,Icons.Outlined.PlayArrow) { watching=task }
                                    VideoDownloadStatus.FAILED -> TextButton(enabled=!submitting,onClick={ retry(task) }) {
                                        Word("重试",15,if(submitting) Mist else Gold)
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
            }
        }
    }
}


@Composable
internal fun PlayerStandby(
    playback: DramaPlaybackUiState, message: String,
    lastWatchedMs: Long = playback.initialPositionMs
) {
    val name = playback.titleName.orEmpty()
    val episode = standbyEpisodeLabel(playback.episode?.label ?: playback.restoringEpisode, lastWatchedMs)
    val still = LocalStill.current
    BoxWithConstraints(Modifier.fillMaxSize().background(Cinema)) {
        val dense = maxHeight < 156.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
        if(name.isNotEmpty()) {
            key(name, playback.posterUrl) {
                DramaPoster(playback.posterUrl, name, Modifier.matchParentSize().artLanding("film:"+name), hero=true)
            }
        }
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            listOf(Cinema.copy(.95f),Cinema.copy(.81f),Cinema.copy(.52f)))))
        Row(Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(20.dp)
            .semantics(mergeDescendants=true) { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement=Arrangement.spacedBy(18.dp),verticalAlignment=Alignment.CenterVertically) {
            val phase = if (still) null else rememberInfiniteTransition(label="准备放映").animateFloat(
                initialValue=0f,targetValue=6.283185f, animationSpec=infiniteRepeatable(
                    animation=tween(1550,easing=LinearEasing)),label="放映指示")
            Canvas(Modifier.size(38.dp)) {
                val u = size.width / 11f
                repeat(5) { i ->
                    val span = (if (still) 4f - kotlin.math.abs(i-2) else
                        2.8f + 1.65f * kotlin.math.sin((phase?.value ?: 0f)+i*1.25f))*u
                    val x = u * (1.5f + 2*i)
                    drawLine(Gold,Offset(x,center.y-span),Offset(x,center.y+span),
                        1.15f*u,cap=StrokeCap.Round)
                }
            }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                if(name.isNotEmpty()) Word(name,if(dense)16 else 20,Cloud,lines=if(dense)1 else 2,bold=true)
                if(!episode.isNullOrBlank()) Word(episode,13,Gold)
                Word(message.ifBlank{"正在准备放映…"},13,Cloud,lines=2)
            }
        }
    }
}
