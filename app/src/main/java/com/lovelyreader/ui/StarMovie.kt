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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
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
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun StarTheaterColors(content:@Composable ()->Unit) {
    val palette=com.lovelyreader.ui.theme.appColors().copy(
        cream=Cinema,paper=Color(0xFF142437),porcelain=Color(0xFF203449),almond=Color(0xFF37485B),
        blush=Color(0xFF553844),mistPink=Color(0xFF453641),dawnPink=Brass,roseBeige=Gold,roseDust=Gold,
        cocoa=Cloud,ink=Cloud,sage=Mist,sageSoft=NightSky,warmWhite=Color(0xFF203449),softGray=Mist,lineColor=Gold.copy(.18f))
    CompositionLocalProvider(com.lovelyreader.ui.theme.LocalAppColors provides palette) {
        MaterialTheme(colorScheme=darkColorScheme(primary=Gold,onPrimary=Cinema,
            secondary=Gold,background=Cinema,surface=Color(0xFF142437),onSurface=Cloud)) {
            Box(Modifier.fillMaxSize().background(Cinema)){content()}
        }
    }
}

// DocumentsUI may return raw: at import and msf: after MediaStore indexes
// the same file. Only inspect a user-selected, seekable Android local document.
private val localProviders = setOf(
    "com.android.providers.downloads.documents", "com.android.externalstorage.documents",
    "com.android.providers.media.documents", "media"
)

internal fun clipSignature(name: String, channel: FileChannel): String? {
    val length = channel.size()
    if (name.isBlank() || length <= 0) return null
    val block = minOf(length, 8192L).toInt()
    val buffer = ByteBuffer.allocate(block)
    val hash = MessageDigest.getInstance("SHA-256")
    hash.update("$length/$name/".toByteArray())
    val last = length - block
    for (offset in listOf(0L, last / 2, last).distinct()) {
        buffer.clear()
        channel.position(offset)
        while (buffer.hasRemaining()) if (channel.read(buffer) <= 0) return null
        hash.update(buffer.array())
    }
    return "clip-" + hash.digest().joinToString("") { "%02x".format(it) }
}

// Old progress and bookmarks stay at their original URI key. Bind that key once
// to a known local document. Never merge two already distinct user histories.
internal fun clipStorageId(
    legacy: String, signature: String?, hasLegacy: Boolean, boundTo: String?, alias: String?
): String = when {
    signature == null -> legacy
    hasLegacy && (boundTo == null || boundTo == signature) -> legacy
    else -> alias ?: signature
}

private data class MovieFile(val name: String, val key: String, val signature: String?)

private fun android.content.Context.movieFile(uri: Uri, download: String?, prefs: android.content.SharedPreferences): MovieFile {
    val legacy = stableKey(uri.toString())
    if (download != null) return MovieFile(download, legacy, null)
    val name = runCatching { fileTitle(uri, "") }.getOrNull().orEmpty()
    val signature = if (name.isNotBlank() && uri.authority in localProviders) runCatching {
        val descriptor = contentResolver.openFileDescriptor(uri, "r") ?: return@runCatching null
        android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { clipSignature(name, it.channel) }
    }.getOrNull() else null
    val alias = signature?.let { prefs.getString("alias-$it", null) }
    val hasLegacy = prefs.contains("pos-$legacy") || prefs.contains("marks-$legacy")
    val key = clipStorageId(legacy, signature, hasLegacy, prefs.getString("bound-$legacy", null), alias)
    if (signature != null && key == legacy) {
        prefs.edit().putString("bound-$legacy", signature).also {
            if (alias == null && !prefs.contains("pos-$signature") && !prefs.contains("marks-$signature")) {
                it.putString("alias-$signature", legacy)
            }
        }.apply()
    }
    return MovieFile(name.ifBlank { "本机影片" }, key, signature)
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun StarMovie(uri:Uri,close:()->Unit,pick:()->Unit,downloadName:String?=null) = key(uri) {
    val ctx=LocalContext.current
    val prefs=LocalStars.current.prefs
    val file by produceState<MovieFile?>(null, uri, downloadName) {
        value = withContext(Dispatchers.IO) { ctx.movieFile(uri, downloadName, prefs) }
    }
    val movie = file
    if (movie == null) {
        BackHandler(onBack = close)
        Box(Modifier.fillMaxSize().background(NightSky).safeDrawingPadding(), contentAlignment=Alignment.Center) {
            Word("正在打开影片…", 16, Mist)
            Box(Modifier.align(Alignment.TopStart).padding(9.dp)) {
                Orb(Icons.AutoMirrored.Outlined.ArrowBack, "返回", Cloud, close)
            }
        }
    } else {
        ReadyMovie(uri, movie, close, pick, downloadName)
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun ReadyMovie(uri: Uri, movie: MovieFile, close: () -> Unit, pick: () -> Unit, downloadName: String?) {
    val ctx = LocalContext.current
    val activity = ctx as? MainActivity
    val owner = LocalLifecycleOwner.current
    val prefs = LocalStars.current.prefs
    val id = movie.key
    val name = movie.name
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
    Column(Modifier.fillMaxSize().background(if(shown) Cinema else Color.Black)
        .then(if(full) Modifier else Modifier.safeDrawingPadding()),verticalArrangement=Arrangement.Center) {
        if(!full) Row(Modifier.fillMaxWidth().padding(9.dp),verticalAlignment=Alignment.CenterVertically) {
            Orb(Icons.AutoMirrored.Outlined.ArrowBack,"返回",action=::back)
            Word(name,17,Cloud,Modifier.weight(1f).padding(horizontal=10.dp))
            Orb(if(dark)Icons.Outlined.LightMode else Icons.Outlined.Lightbulb, if(dark)"开灯" else "熄灯",Gold){dark=!dark}
        }
        MovieLayout(Modifier.weight(1f).fillMaxWidth(), shown, screen = {
            NativePlayerSurface(player, onFullscreen = { full = !full }, onCheckpoint = { checkpoint() },
                modifier = Modifier.fillMaxSize(), immersive = full || dark, fullscreen = full, interactive = ready && !failed)
            if(failed || !ready) Box(Modifier.fillMaxSize().background(Color.Black.copy(.83f)),contentAlignment=Alignment.Center) {
                if(failed) Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Word("这段影片暂时无法播放",16)
                    Capsule(if(downloadName==null)"重新选择" else "返回下载列表",Gold,Cinema,Icons.Outlined.FolderOpen,action=pick)
                } else com.lovelyreader.ui.video.PlayerStandby(
                    com.lovelyreader.ui.video.DramaPlaybackUiState(titleName=name), "正在打开本地影片…", lastWatchedMs = start)
            }
            if (full && (failed || !ready)) FullscreenActions(exit = { full = false })
        }) {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal=16.dp),contentPadding=PaddingValues(bottom=24.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                        val config = LocalConfiguration.current
                        val tight = config.screenWidthDp < 344 ||
                            config.screenWidthDp > config.screenHeightDp ||
                            androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
                        if (!tight) Word("本机放映",20,Gold,Modifier.weight(1f),bold=true)
                        Capsule("${speed}×",Cloud.copy(.08f),Cloud){
                            speed=when(speed){1f->1.25f;1.25f->1.5f;1.5f->2f;2f->.75f;else->1f}
                            player.setPlaybackSpeed(speed)
                        }
                        Spacer(if(tight) Modifier.weight(1f) else Modifier.width(8.dp))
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
    }
    if(clear) AlertDialog(containerColor=Wine,titleContentColor=Cloud,textContentColor=Mist,onDismissRequest={clear=false},title={Text("清除进度和时间标记？")},
        confirmButton={TextButton(onClick={
            forget=true
            val change=prefs.edit().remove("pos-"+id).remove("marks-"+id)
            if(prefs.getString("last-clip",null)==id) change.remove("last-clip").remove("clip-name")
            if (movie.signature != null && prefs.getString("alias-"+movie.signature, null) == id) {
                change.remove("alias-"+movie.signature)
            }
            change.remove("bound-$id")
            change.apply()
            close()
        }){Word("清除",15,Gold)}},dismissButton={TextButton(onClick={clear=false}){Word("取消",15,Cloud)}})
}

// Keep the same player surface across rotation. The tool list must always have
// a viewport, including the transition out of immersive mode on a short screen.
@Composable
private fun MovieLayout(
    modifier: Modifier, toolsVisible: Boolean,
    screen: @Composable BoxScope.() -> Unit, tools: @Composable () -> Unit
) {
    androidx.compose.ui.layout.Layout(modifier = modifier, content = {
        Box(Modifier.fillMaxSize(), content = screen)
        if (toolsVisible) Box(Modifier.fillMaxSize()) { tools() }
    }) { children, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val split = toolsVisible && w >= 590.dp.roundToPx() && w > h
        val videoWidth = if (split) w - maxOf(278.dp.roundToPx(), (w * .43f).roundToInt()) else w
        val videoHeight = if (split || !toolsVisible) h else {
            val room = (h - 105.dp.roundToPx()).coerceAtLeast(h / 2)
            (w * 9 / 16).coerceIn(185.dp.roundToPx(), 320.dp.roundToPx()).coerceAtMost(room)
        }
        val film = children.first().measure(androidx.compose.ui.unit.Constraints.fixed(videoWidth, videoHeight))
        val panel = children.getOrNull(1)?.measure(androidx.compose.ui.unit.Constraints.fixed(
            if (split) w - videoWidth else w, if (split) h else h - videoHeight
        ))
        layout(w,h) {
            film.placeRelative(0,0)
            if (split) panel?.placeRelative(videoWidth,0) else panel?.placeRelative(0,videoHeight)
        }
    }
}
