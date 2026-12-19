package com.lovelyreader.ui

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.lovelyreader.MainActivity
import com.lovelyreader.ui.video.*
import com.lovelyreader.ui.video.NativePlayerSurface
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun StarTheaterColors(content:@Composable ()->Unit) {
    val palette=com.lovelyreader.ui.theme.appColors().copy(
        cream=Cinema,paper=Color(0xFF211C25),porcelain=Color(0xFF26232D),almond=Color(0xFF493C40),
        blush=Color(0xFF553844),mistPink=Color(0xFF453641),dawnPink=Brass,roseBeige=Gold,roseDust=Gold,
        cocoa=Cloud,ink=Cloud,sage=Mist,sageSoft=NightSky,warmWhite=Color(0xFF292530),softGray=Mist,lineColor=Gold.copy(.18f))
    CompositionLocalProvider(com.lovelyreader.ui.theme.LocalAppColors provides palette) {
        MaterialTheme(colorScheme=darkColorScheme(primary=Gold,onPrimary=Cinema,
            secondary=Gold,background=Cinema,surface=Color(0xFF221F29),onSurface=Cloud)) {
            Box(Modifier.fillMaxSize().background(Cinema)){content()}
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun StarMovie(uri:Uri,close:()->Unit,pick:()->Unit,downloadName:String?=null) = key(uri) {
    val ctx=LocalContext.current
    val activity=ctx as? MainActivity
    val owner=LocalLifecycleOwner.current
    val prefs=LocalStars.current.prefs
    val id=remember(uri) { stableKey(uri.toString()) }
    val name by produceState("本机影片",uri){
        value=downloadName ?: withContext(Dispatchers.IO){runCatching { ctx.fileTitle(uri,"本机影片") }.getOrDefault("本机影片")}
    }
    val start=remember { prefs.getLong("pos-"+id,0).coerceAtLeast(0) }
    var marks by remember {mutableStateOf(prefs.getStringSet("marks-"+id,emptySet()).orEmpty().mapNotNull{it.toLongOrNull()}.sorted())}
    val player=remember { ExoPlayer.Builder(ctx).build() }
    var dark by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }
    var length by remember {mutableLongStateOf(0)}
    var failed by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var speed by remember {mutableFloatStateOf(1f)}
    var again by remember { mutableIntStateOf(0) }
    var clear by remember {mutableStateOf(false)}
    var forget by remember {mutableStateOf(false)}
    fun checkpoint() {
        if (!ready || forget) return
        val at=if(player.playbackState==Player.STATE_ENDED)0L else player.currentPosition.coerceAtLeast(0L)
        prefs.edit().putLong("pos-"+id,at).also {
            if (downloadName == null) it.putString("last-clip",id).putString("clip-name",name)
        }.apply()
    }
    fun save(list:List<Long>) {
        marks=list.distinct().sorted().take(100)
        prefs.edit().putStringSet("marks-"+id,marks.map{it.toString()}.toSet()).apply()
    }
    fun back() {
        when { full->full=false;dark->dark=false;else->close() }
    }
    DisposableEffect(player) {
        val listener=object:Player.Listener {
            override fun onPlaybackStateChanged(state:Int) {
                if(state==Player.STATE_READY) {
                    length=player.duration.coerceAtLeast(0)
                    if (!ready && length > 0L && start >= length) player.seekTo(0)
                    ready=true
                }
                // A shorter replacement at the same document URI can end before
                // the saved position. Restart only during initial preparation.
                if (state == Player.STATE_ENDED && !ready && start > 0 && player.duration in 1..start) {
                    ready = true
                    length = player.duration
                    player.seekTo(0)
                    return
                }
                if(state==Player.STATE_ENDED) checkpoint()
            }
            override fun onPlayerError(error:androidx.media3.common.PlaybackException){ failed=true }
        }
        player.addListener(listener)
        // Give Media3 the saved start before buffering or writing the first checkpoint.
        player.setMediaItem(MediaItem.fromUri(uri), start)
        player.prepare()
        player.playWhenReady=true
        onDispose {
            checkpoint()
            player.removeListener(listener)
            player.release()
        }
    }
    // The lifecycle owner may be replaced on a configuration change. Only the
    // lifetime of this URI's player owns the decoder.
    DisposableEffect(player, owner) {
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_PAUSE) {player.pause();checkpoint()}
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    StarBars(true)
    BackHandler { back() }
    val immersive = full
    DisposableEffect(activity, immersive) {
        if (immersive) activity?.enterVideoImmersive()
        onDispose { if (immersive) activity?.exitVideoImmersive() }
    }
    LaunchedEffect(ready, name) {
        if(ready) while(true) {checkpoint();delay(2500)}
    }
    val frames=remember { mutableStateListOf<ImageBitmap?>(null,null,null,null,null,null) }
    LaunchedEffect(length,again) {
        if(length<=0) return@LaunchedEffect
        repeat(2) { attempt ->
            if (frames.all { it!=null }) return@LaunchedEffect
            if(attempt>0) delay(450)
            withContext(Dispatchers.IO) {
                val retriever=MediaMetadataRetriever()
                try {
                    retriever.setDataSource(ctx,uri)
                    for (i in frames.indices) {
                        if(frames[i]!=null) continue
                        val time=length*(i*10+attempt)/60
                        val bitmap=runCatching { retriever.getScaledFrameAtTime(time*1000,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,240,135)?.asImageBitmap() }.getOrNull()
                        withContext(Dispatchers.Main) { frames[i]=bitmap }
                    }
                } catch(_: Exception) {
                    // Unsupported frame extraction still leaves every time button usable.
                } finally { runCatching { retriever.release() } }
            }
        }
    }
    val shown = !dark && !full
    val width = LocalConfiguration.current.screenWidthDp
    Column(Modifier.fillMaxSize().background(if(shown) Cinema else Color.Black)
        .then(if(full) Modifier else Modifier.safeDrawingPadding()),verticalArrangement=Arrangement.Center) {
        if(!full) Row(Modifier.fillMaxWidth().padding(9.dp),verticalAlignment=Alignment.CenterVertically) {
            Orb(Icons.Outlined.ArrowBack,"返回",action=::back)
            Word(name,17,Cloud,Modifier.weight(1f).padding(horizontal=10.dp))
            Orb(if(dark)Icons.Outlined.LightMode else Icons.Outlined.Lightbulb, if(dark)"开灯" else "熄灯",Gold){dark=!dark}
        }
        Box(if(full) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height((width*9/16).coerceIn(185,320).dp)) {
            NativePlayerSurface(player, onFullscreen = { full = !full }, onCheckpoint = { checkpoint() },
                modifier = Modifier.fillMaxSize(), immersive = full || dark, interactive = ready && !failed)
            if(failed || !ready) Box(Modifier.fillMaxSize().background(Color.Black.copy(.83f)),contentAlignment=Alignment.Center) {
                if(failed) Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Word("这段影片暂时无法播放",16)
                    Capsule(if(downloadName==null)"重新选择" else "返回下载列表",Gold,Cinema,Icons.Outlined.FolderOpen,action=pick)
                } else com.lovelyreader.ui.video.PlayerStandby(
                    com.lovelyreader.ui.video.DramaPlaybackUiState(titleName=name), "正在打开本地影片…", lastWatchedMs = start)
            }
        }
        if(shown) LazyColumn(Modifier.fillMaxWidth().weight(1f).padding(horizontal=16.dp),contentPadding=PaddingValues(bottom=24.dp)) {
            item {
                Row(Modifier.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Word("本机放映",20,Gold,Modifier.weight(1f),bold=true)
                    Capsule("${speed}×",Cloud.copy(.08f),Cloud){
                        speed=when(speed){1f->1.25f;1.25f->1.5f;1.5f->2f;2f->.75f;else->1f}
                        player.setPlaybackSpeed(speed)
                    }
                    Spacer(Modifier.width(8.dp))
                    Capsule("留在这里",Gold,Cinema,Icons.Outlined.BookmarkAdd) {
                        if(ready) {
                            if(marks.size>=100) ctx.tip("这部影片已存 100 个标记")
                            else {save(marks+player.currentPosition.coerceAtLeast(0));checkpoint()}
                        }
                    }
                }
                if(length>0) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        repeat(6){ i ->
                            val pos=length*i/6
                            Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(7.dp))
                                .background(Cloud.copy(.10f)).campClick("跳到 ${starClock(pos)}") {player.seekTo(pos);checkpoint()}) {
                                frames[i]?.let { Image(it,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop) }
                                Word(starClock(pos),10,Cloud,Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(.62f)),center=true)
                            }
                        }
                    }
                    if(frames.any{it==null}) TextButton(onClick={again++}) { Word("重新提取缺失画面",12,Gold) }
                }
                Section("时间标记","换一部",action=pick)
                if(marks.isEmpty()) Word("横拖画面预览时间，松手跳转。双击两侧跳转 10 秒，双击中间暂停或播放。长按临时加速。",14,Mist,lines=4)
            }
            items(marks) { mark ->
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Word(starClock(mark),17,Gold,Modifier.weight(1f).campClick {player.pause();player.seekTo(mark);checkpoint()}.padding(vertical=14.dp))
                    Orb(Icons.Outlined.Close,"删除时间标记"){ save(marks-mark) }
                }
            }
            item { TextButton(onClick={clear=true}){Word("清除这部影片的播放记录",13,Mist)} }
        }
    }
    if(clear) AlertDialog(containerColor=Wine,titleContentColor=Cloud,textContentColor=Mist,onDismissRequest={clear=false},title={Text("清除进度和时间标记？")},
        confirmButton={TextButton(onClick={
            forget=true
            val change=prefs.edit().remove("pos-"+id).remove("marks-"+id)
            if(prefs.getString("last-clip",null)==id) change.remove("last-clip").remove("clip-name")
            change.apply()
            close()
        }){Word("清除",15,Gold)}},dismissButton={TextButton(onClick={clear=false}){Word("取消",15,Cloud)}})
}
