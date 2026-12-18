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
import kotlin.math.*

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import com.lovelyreader.ui.*
import com.lovelyreader.video.*

@Composable
internal fun DramaDetailCompactScreen(
    detailTitle: VideoTitle?, detailMessage: String, isLoading: Boolean,
    detailCanRetry: Boolean = false, onRetry: (() -> Unit)? = null,
    sources: List<VideoSource>, selectedSource: VideoSource?, episodes: List<VideoEpisode>,
    selectedEpisodeIds: Set<String>, onBack: () -> Unit, onSelectSource: (VideoSource) -> Unit,
    onToggleEpisode: (String) -> Unit, onPlayEpisode: (VideoEpisode) -> Unit,
    onEnqueueSelected: () -> Unit, modifier: Modifier = Modifier,
    isWatched: Boolean = false, onToggleWatch: () -> Unit = {}
) {
    var batch by rememberSaveable(detailTitle?.id,selectedSource?.id) {mutableStateOf(false)}
    var expanded by rememberSaveable(detailTitle?.id) {mutableStateOf(false)}
    val closeBatch={
        selectedEpisodeIds.toList().forEach(onToggleEpisode)
        batch=false
    }
    BackHandler(enabled=batch) {closeBatch()}
    TheaterBackdrop(modifier) {
        Column(Modifier.fillMaxSize()) {
            JournalHeader(if(batch) "选择下载" else "剧集详情",if(batch) closeBatch else onBack,Cloud) {
                if(detailTitle!=null && !batch) Capsule(if(isWatched)"移出想看" else "加入想看",
                    if(isWatched)Cloud.copy(.1f) else Gold,if(isWatched) Gold else Cinema,
                    if(isWatched) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkAdd,action=onToggleWatch)
            }
            LazyVerticalGrid(columns=GridCells.Fixed(compactEpisodeGridColumns()),modifier=Modifier.weight(1f),
                contentPadding=PaddingValues(start=16.dp,end=16.dp,top=10.dp,bottom=24.dp),
                verticalArrangement=Arrangement.spacedBy(9.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                if(detailTitle!=null && !batch) item(span={GridItemSpan(maxLineSpan)}) {
                    Row(Modifier.fillMaxWidth().clip(CardForm)
                        .background(Brush.linearGradient(listOf(Color(0xFF473243),Wine,Color(0xFF261F2D)))).padding(14.dp),
                        horizontalArrangement=Arrangement.spacedBy(14.dp),verticalAlignment=Alignment.CenterVertically) {
                        DramaPoster(detailTitle.posterUrl,detailTitle.name,Modifier.size(94.dp,137.dp)
                            .shadow(6.dp,RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)))
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(7.dp)){
                            Word(detailTitle.name,20,Cloud,lines=4,bold=true)
                            listOfNotNull(detailTitle.releaseInfo,detailTitle.categoryInfo).filter(String::isNotBlank)
                                .joinToString(" · ").takeIf(String::isNotBlank)?.let { Word(it,13,Mist,lines=3) }
                            detailTitle.castInfo?.takeIf(String::isNotBlank)?.let{ Word(it,13,Mist,lines=2) }
                            detailTitle.updateInfo?.takeIf(String::isNotBlank)?.let{ Word(it,13,Gold,lines=2) }
                        }
                    }
                }
                if(!batch && !detailTitle?.summary.isNullOrBlank()) item(span={GridItemSpan(maxLineSpan)}) {
                    Row(Modifier.fillMaxWidth().animateContentSize().clickable(onClickLabel=if(expanded)"收起简介" else "查看简介"){expanded=!expanded}
                        .padding(vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Word(detailTitle?.summary.orEmpty(),14,Mist,Modifier.weight(1f),lines=if(expanded)Int.MAX_VALUE else 2)
                        Icon(if(expanded)Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,null,tint=Gold)
                    }
                }
                if(isLoading || detailCanRetry || detailMessage.isNotBlank()) item(span={GridItemSpan(maxLineSpan)}) {
                    Row(Modifier.fillMaxWidth().padding(vertical=3.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                        if(isLoading) CircularProgressIndicator(Modifier.size(16.dp),color=Gold,strokeWidth=2.dp)
                        Word(detailMessage.ifBlank{"正在准备选集…"},13,if(detailCanRetry) Gold else Mist,Modifier.weight(1f),lines=4)
                        if(detailCanRetry && onRetry!=null) TextButton(onClick=onRetry,enabled=!isLoading){Word("重试",14,Gold)}
                    }
                }
                if(sources.isNotEmpty() && !batch) item(span={GridItemSpan(maxLineSpan)}) {
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically) {
                        item {Word("片源",15,Mist,Modifier.padding(end=4.dp))}
                        items(sources,key={it.id}) { source ->
                            Choice(source.label,selectedSource?.id==source.id,true) {
                                if(selectedSource?.id!=source.id) onSelectSource(source)
                            }
                        }
                    }
                }
                if(episodes.isNotEmpty()) item(span={GridItemSpan(maxLineSpan)}) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Word(if(batch)"已选 ${selectedEpisodeIds.size} 集" else "选集  ·  ${episodes.size}",
                            19,Cloud,Modifier.weight(1f),bold=true)
                        TextButton(onClick={if(batch)closeBatch() else batch=true}) {
                            Icon(if(batch) Icons.Outlined.Close else Icons.Outlined.Download,null,Modifier.size(19.dp),tint=Gold)
                            Word(if(batch)" 取消" else " 下载",14,Gold)
                        }
                    }
                }
                items(episodes,key={it.id}) { episode ->
                    val chosen=batch && episode.id in selectedEpisodeIds
                    val action=dramaEpisodeAction(if(batch)DramaEpisodeTapTarget.Card else DramaEpisodeTapTarget.PlayButton)
                    Box(Modifier.fillMaxWidth().heightIn(min=48.dp).clip(RoundedCornerShape(13.dp))
                        .background(if(chosen)Gold else Cloud.copy(.083f))
                        .semantics {selected=chosen;contentDescription=(if(batch)"选择 " else "播放 ")+episode.label}
                        .clickable {when(action){
                            DramaEpisodeAction.OpenPlayer -> onPlayEpisode(episode)
                            DramaEpisodeAction.SelectForDownload -> onToggleEpisode(episode.id)
                        }}.padding(4.dp),contentAlignment=Alignment.Center) {
                        Word(dramaEpisodeDisplayLabel(episode.label),15,if(chosen) Cinema else Cloud,lines=2,bold=chosen,center=true)
                    }
                }
            }
            if(batch) Column(Modifier.fillMaxWidth().background(Wine).navigationBarsPadding().padding(14.dp)) {
                Word("仅支持片源提供可下载 MP4 的剧集",13,Mist,Modifier.padding(bottom=8.dp),lines=2)
                Button(enabled=batchDownloadEnabled(selectedEpisodeIds.size),onClick=onEnqueueSelected,
                    modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Cinema,
                        disabledContainerColor=Cloud.copy(.1f),disabledContentColor=Mist)) {
                    Word(selectedEpisodeDownloadLabel(selectedEpisodeIds.size),15,LocalContentColor.current)
                }
            }
        }
    }
}

@Composable
internal fun DownloadQueueStyledScreen(tasks:List<VideoDownloadTask>,onBack:()->Unit,onRefresh:()->Unit,
                                        modifier:Modifier=Modifier) {
    TheaterBackdrop(modifier) {
        Column(Modifier.fillMaxSize()){
            JournalHeader("离线下载",onBack,Cloud){ Orb(Icons.Outlined.Refresh,"刷新下载列表",Gold,onRefresh) }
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
                                    Word(recentEpisodeDisplayLabel(task.episodeId),17,Cloud,lines=2,bold=true)
                                    Word(downloadSourceDisplayLabel(task.sourceId),13,Mist,lines=2)
                                    if(status==VideoDownloadStatus.COMPLETED) task.localUri?.let{
                                        Word(userFacingDownloadLocation(it),13,Gold,lines=3)
                                    }
                                }
                            }
                        }
                    }
            }
        }
    }
}
