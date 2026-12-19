package com.lovelyreader.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.lovelyreader.R
import com.lovelyreader.ui.video.filmPicks
import com.lovelyreader.ui.video.ranking.bundledPoster
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val scenes = listOf(R.drawable.star_whale, R.drawable.star_sun, R.drawable.star_camp)
private val smallHeap = Runtime.getRuntime().maxMemory() < 192L * 1024 * 1024
private val scenery = object : LruCache<Int, Bitmap>((if (smallHeap) 6 else 20) * 1024) {
    override fun sizeOf(key: Int, value: Bitmap) = (value.allocationByteCount / 1024).coerceAtLeast(1)
}
private val decodeLock = Mutex()

internal fun sceneArt(scene: Int) = scenes[scene.coerceIn(scenes.indices)]

private suspend fun loadScene(context: Context, id: Int) = withContext(Dispatchers.IO) {
    decodeLock.withLock {
        scenery.get(id) ?: BitmapFactory.decodeResource(context.resources, id,
            BitmapFactory.Options().apply {
                inScaled = false
                inSampleSize = if (smallHeap) 2 else 1
            })?.also {
                it.prepareToDraw()
                scenery.put(id, it)
            }
    }
}

// Only this scene competes with startup. Other pages can still request their
// image directly, even if the background job has not reached it.
internal suspend fun warmCamp(context: Context, scene: Int) {
    loadScene(context, sceneArt(scene))
}

internal suspend fun warmDiscovery(context: Context, scene: Int) {
    // Wait for the first visible frame before preparing any secondary textures.
    // A frame clock pauses with the activity, including during cold starts.
    repeat(2) { withFrameNanos { } }
    for (image in scenes) {
        if (image == sceneArt(scene)) continue
        loadScene(context, image)
        withFrameNanos { }
    }
    val picks = filmPicks(context)
    val middle = picks.size / 2
    listOf(middle, middle - 1, middle + 1, 0, 1, 2).distinct().forEach { index ->
        picks.getOrNull(index)?.let { bundledPoster(context, it.poster) }
        withFrameNanos { }
    }
}

@Composable
internal fun SceneryImage(
    id: Int, modifier: Modifier, contentScale: ContentScale, alignment: Alignment = Alignment.Center
) {
    val context = LocalContext.current.applicationContext
    key(id) {
        val bitmap = produceState<Bitmap?>(initialValue = scenery.get(id)) {
            if (value == null) value = loadScene(context, id)
        }.value
        if (bitmap == null) Box(modifier.background(NightSky))
        else Image(bitmap.asImageBitmap(), null, modifier, alignment, contentScale)
    }
}
