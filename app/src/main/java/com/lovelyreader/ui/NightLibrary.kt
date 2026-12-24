package com.lovelyreader.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.lovelyreader.R
import com.lovelyreader.domain.Book
import com.lovelyreader.domain.ReadingProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

/** The featured book comes out of the current selection once, regardless of its row layout. */
internal data class ShelfSelection(val feature: Book?, val other: List<Book>)

internal fun shelfSelection(
    books: List<Book>, last: Book?, filter: Int, progress: (String) -> Int
): ShelfSelection {
    val matches = when (filter) {
        1 -> books.filter { progress(it.id) in 1..99 }
        2 -> books.filter { LOCAL_TXT in it.sourceIds }
        3 -> books.filter { progress(it.id) == 100 }
        else -> books
    }
    val first = matches.find { it.id == last?.id } ?: matches.firstOrNull()
    return ShelfSelection(first, matches.filterNot { it.id == first?.id })
}

// A label, never a second source of progress. An imported or reflowed position
// must not inherit the chapter of another page.
internal fun positionKey(page: Int, offset: Int?) = "$page/${offset ?: -1}/"

internal fun shelfPlace(position: ReadingProgress?, saved: String?): String? {
    if (position == null || (position.lastReadIndex <= 0 && position.percent == 0)) return null
    val prefix = positionKey(position.lastReadIndex, position.textOffset)
    return saved?.takeIf { it.startsWith(prefix) }?.drop(prefix.length)?.takeIf { it.isNotBlank() }
        ?: "第 ${position.lastReadIndex.coerceAtLeast(0).toLong() + 1} 页"
}

internal fun coverLight(samples: IntArray, fallback: Color): Color {
    var weight = 0f
    var r = 0f
    var g = 0f
    var b = 0f
    for (pixel in samples) {
        val color = Color(pixel)
        val peak = maxOf(color.red, color.green, color.blue)
        val chroma = peak - minOf(color.red, color.green, color.blue)
        if (color.alpha < .7f || chroma < .08f || peak < .15f) continue
        val w = chroma * chroma
        r += color.red * w
        g += color.green * w
        b += color.blue * w
        weight += w
    }
    return if (weight == 0f) fallback else Color(
        (r / weight).coerceIn(0f,1f), (g / weight).coerceIn(0f,1f), (b / weight).coerceIn(0f,1f)
    )
}

internal class JacketLight(val base: Color) {
    var color by mutableStateOf(base)
        private set

    // The image loader lends us its decoded bitmap. No second request or stored copy.
    val accept: suspend (Bitmap) -> Unit = { image ->
        color = withContext(Dispatchers.Default) {
            if (image.isRecycled || image.config == Bitmap.Config.HARDWARE) base
            else coverLight(IntArray(36) { i ->
                image.getPixel((2*(i%6)+1)*image.width/12, (2*(i/6)+1)*image.height/12)
            }, base)
        }
    }
}

@Composable
internal fun rememberJacketLight(book: Book?): JacketLight {
    val prefs = LocalStars.current
    val revision = prefs.edition
    return remember(book?.id, book?.coverUrl, book?.title, book?.author, revision) {
        val color = if (book == null) Color(0xFF386693)
        else jacketHues[jacketDesign(book.title, book.author, prefs.style(book)).palette]
        JacketLight(color)
    }
}

/** Low contrast behind text, a pool of reflected light just under the book. */
@Composable
internal fun BoxScope.LibraryLake(light: JacketLight, centered: Boolean = false) {
    val glow = animateColorAsState(light.color, tween(if (LocalStill.current) 0 else 410, easing = CampEase),
        label = "封面映光")
    Box(Modifier.matchParentSize().background(NightSky)) {
        SceneryImage(R.drawable.star_camp, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().drawWithCache {
            val w = size.width
            val h = size.height
            val c = Offset(w * if (centered) .50f else .226f, h * if (centered) .48f else .55f)
            val r = minOf(w * if (centered) .64f else .47f, h * .72f)
            val veil = Brush.verticalGradient(0f to NightSky, .36f to NightSky.copy(.3f),
                .67f to NightSky.copy(.48f), 1f to NightSky)
            val shade = Brush.horizontalGradient(listOf(Color.Transparent,NightSky.copy(.58f),NightSky.copy(.68f)))
            val pool = Brush.radialGradient(listOf(Color.White, Color.Transparent), c, r)
            val rings = List(2) { i -> r * (.63f + .11f*i) }
            val lights = List(23) { i ->
                Offset(w * ((i*37+17)%97)/97f, h * (.14f + .70f*((i*23+3)%63)/63f))
            }
            onDrawBehind {
                if (!centered) drawRect(shade)
                drawRect(veil)
                drawCircle(pool, r, c, alpha=.78f, colorFilter=androidx.compose.ui.graphics.ColorFilter.tint(glow.value))
                rings.forEachIndexed { i, radius ->
                    val top = c - Offset(radius,radius)
                    drawArc(Gold.copy(.16f), 110f, 186f, false, top, Size(radius*2,radius*2),
                        style=Stroke(.6.dp.toPx()))
                    val angle = 3.75f + i * .63f
                    drawCircle(Gold.copy(.85f), 1.6.dp.toPx(), c+Offset(cos(angle),sin(angle))*radius)
                }
                lights.forEachIndexed { i, pos ->
                    drawCircle(Cloud.copy(.19f+.1f*(i%4)), (.46f+.16f*(i%3)).dp.toPx(), pos)
                }
            }
        })
    }
}
