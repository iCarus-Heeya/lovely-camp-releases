package com.lovelyreader.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private data class Sky(val zenith: Color, val horizon: Color, val light: Color)

private val skies = listOf(
    Sky(Color(0xFF101D4F), Color(0xFFFF6451), Color(0xFFFFE199)),
    Sky(Color(0xFF130E33), Color(0xFFB867BC), Color(0xFFFFC3D9)),
    Sky(Color(0xFF062D51), Color(0xFF39BEBD), Color(0xFFFFF2CD)),
    Sky(Color(0xFF6A183C), Color(0xFFF89546), Color(0xFFFFEDAB)),
    Sky(Color(0xFF071735), Color(0xFF217490), Color(0xFF7AFFD8)),
    Sky(Color(0xFF180E48), Color(0xFF7573E9), Color(0xFFF9D8FF)),
    Sky(Color(0xFF131942), Color(0xFFED7254), Color(0xFFFFD989)),
    Sky(Color(0xFF071735), Color(0xFF279A76), Color(0xFFFCED9A)),
    Sky(Color(0xFF22385D), Color(0xFFE6A372), Color(0xFFFFF7D4)),
    Sky(Color(0xFF390D34), Color(0xFFCE3650), Color(0xFFFFE5A2))
)

internal fun cinemaSeed(title: String): Int {
    val key = title.trim().hashCode()
    // Mix short titles and adjacent series numbers before taking independent bits.
    val mixed = (key xor (key ushr 16)) * 0x45d9f3b
    return mixed xor (mixed ushr 16)
}

internal fun cinemaScene(seed: Int): Int = (seed ushr 4) and 7

internal fun cinemaPalette(seed: Int): Int = (seed ushr 11) % skies.size

/** Use the same horizon and colours for a title in all routes. A wide hero
 * leaves room on the left for the watch position and continuation controls. */
@Composable
internal fun CinemaArtwork(title: String, modifier: Modifier, hero: Boolean) {
    val seed = remember(title) { cinemaSeed(title) }
    BoxWithConstraints(modifier.clipToBounds().drawWithCache {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawWithCache onDrawBehind {}
        val unit = min(w, h)
        val random = Random(seed)
        val scene = cinemaScene(seed)
        val base = skies[cinemaPalette(seed)]
        val tint = skies[(cinemaPalette(seed) + 1 + (seed and 7)) % skies.size]
        val amount = ((seed ushr 20) and 255) / 850f
        val sky = Sky(lerp(base.zenith, tint.zenith, amount), lerp(base.horizon, tint.horizon, amount),
            lerp(base.light, tint.light, amount))
        val night = Color(0xFF070F23)
        val horizon = h * if (hero) .51f else .54f
        val x = w * (if (hero) .69f + random.nextFloat() * .16f else .31f + random.nextFloat() * .38f)
        val y = h * ((if (hero) .355f else .29f) + random.nextFloat() * .045f)
        val sun = Offset(x, y)
        val radius = unit * ((if (hero) .11f else .15f) + random.nextFloat() * .055f)
        val skyFill = Brush.verticalGradient(listOf(sky.zenith, sky.horizon), endY = horizon)
        val halo = Brush.radialGradient(listOf(sky.light.copy(.8f), Color.Transparent), sun, radius * 2.6f)
        val fade = Brush.verticalGradient(.43f to Color.Transparent, .77f to night.copy(.84f), 1f to night)
        val stars = List(70) { Offset(random.nextFloat() * w, random.nextFloat() * horizon * .9f) }
        val sunFill = Brush.verticalGradient(listOf(sky.light, sky.horizon), y - radius, y + radius)
        val line = (unit * .004f).coerceAtLeast(.7f)
        val phase = random.nextFloat() * 6f
        val ridges = List(if (scene == 2) 0 else 6) { layer ->
            Path().apply {
                moveTo(0f, h)
                for (i in 0..64) {
                    val u = i / 64f
                    val slope = .07f * sin(7f * u + phase + layer) +
                        .04f * sin(12f * u - layer) + random.nextFloat() * .033f
                    lineTo(w * u, h * (.41f + layer * .057f + slope))
                }
                lineTo(w, h)
                close()
            }
        }
        // Generate draw commands once per size. Repainting a frame does not advance the seed.
        val skyline = if (scene == 0) List(31) { i ->
            val left = i * w / 30f
            val edge = abs(x - left) / w
            val top = horizon - h * (.02f + random.nextFloat() * (.08f + edge * .31f))
            Offset(left, top)
        } else emptyList()
        val glints = List(if (scene == 2) 96 else 0) {
            val v = random.nextFloat()
            Offset(x + (random.nextFloat() - .5f) * unit * (.25f + v * .56f), horizon + v * h * .26f)
        }
        val sail = Path().apply {
            moveTo(x, horizon - unit * .22f)
            lineTo(x, horizon + line)
            lineTo(x - unit * .119f, horizon + line)
            close()
            moveTo(x + line * 2f, horizon - unit * .165f)
            lineTo(x + line * 2f, horizon + line)
            lineTo(x + unit * .081f, horizon + line)
            close()
        }
        val aurora = Brush.verticalGradient(
            0f to Color.Transparent, .6f to sky.light.copy(.22f), 1f to sky.light, endY = horizon * .76f
        )
        val rings = List(if (scene == 1) 3 else 0) { i ->
            val d = radius * (1.9f + i * .085f)
            Path().apply {
                moveTo(x - d, y + d * .48f)
                quadraticTo(x - d * .36f, y + d * .74f, x + d, y - d * .48f)
                quadraticTo(x + d * .83f, y - d * .5f, x + d * .64f, y - d * .4f)
            }
        }
        val gateRadius = unit * .31f
        val gate = if (scene == 6) Path().apply {
            // The round opening frames the same coloured sky in either aspect ratio.
            val cy = y + .09f * unit
            moveTo(0f, h)
            lineTo(x - gateRadius, h)
            lineTo(x - gateRadius, cy)
            arcTo(androidx.compose.ui.geometry.Rect(Offset(x, cy), gateRadius), 180f, 180f, false)
            lineTo(x + gateRadius, h)
            lineTo(w, h)
            lineTo(w, 0f)
            lineTo(0f, 0f)
            close()
        } else null
        val balloons = if (scene == 5) List(3) { index ->
            val dx = (if (x > w * .5f) -1 else 1) * (index - .13f) * unit * .22f
            val center = Offset(x + dx, y + (if (index == 0) .12f else -.025f * index) * unit)
            val r = unit * (.104f - index * .033f)
            val segments = List(3) { i ->
                val span = r * (1f - i * .31f)
                Path().apply {
                    moveTo(center.x, center.y - r)
                    for (side in listOf(1,-1)) {
                        val edge = center.x + span * 1.44f * side
                        if (side == 1) cubicTo(edge, center.y - r, edge, center.y + .3f * r, center.x, center.y + 1.41f * r)
                        else cubicTo(edge, center.y + .3f * r, edge, center.y - r, center.x, center.y - r)
                    }
                    close()
                }
            }
            segments to (center + Offset(0f, r * 1.48f))
        } else emptyList()
        val meteors = if (scene == 7) List(7) {
            val center = Offset(w * random.nextFloat(), horizon * (.2f + .68f * random.nextFloat()))
            val tail = center + Offset(unit * .33f, -unit * .21f)
            Triple(center, tail, Brush.linearGradient(listOf(sky.light, Color.Transparent), center, tail))
        } else emptyList()
        onDrawBehind {
            drawRect(skyFill)
            drawRect(halo)
            stars.forEachIndexed { i, p ->
                drawCircle(Cloud.copy(if (i % 5 == 0) .85f else .44f), line * (if (i % 5 == 0) 1f else .55f), p)
            }
            if (scene == 4) {
                repeat(160) { i ->
                    val u = i / 160f
                    val end = horizon * (.54f + .16f * sin(u * 7f + phase) + .075f * sin(u * 13f))
                    drawLine(aurora, Offset(u * w + unit * .19f, 0f), Offset(u * w, end), w / 150, alpha = .66f)
                }
            } else {
                drawCircle(sunFill, radius * (if (scene == 1) 1.24f else 1f), sun)
            }
            when (scene) {
                0 -> {
                    // Broken bands of sunlight and a backlit skyline.
                    repeat(7) { i ->
                        val d = (i + 1) * radius / 8
                        val half = kotlin.math.sqrt(radius * radius - d * d)
                        drawLine(sky.horizon, Offset(x - half, y + d), Offset(x + half, y + d), line * (i + 1) * .48f)
                    }
                    skyline.forEachIndexed { i, p ->
                        val paint = lerp(sky.zenith, night, (i % 4) * .27f)
                        drawRect(paint, p, Size(w / 28, h - p.y))
                        if (i % 5 == 0) drawLine(paint, p, p.copy(y = p.y - unit * .06f), line)
                        repeat(6) { j ->
                            if ((j + i) % 3 != 0) {
                                val start = Offset(p.x + w / 110, p.y + (j + 1) * h * .014f)
                                drawLine(sky.light.copy(.78f), start, start + Offset(w / 92, 0f), line)
                            }
                        }
                    }
                }
                1 -> {
                    drawCircle(sky.zenith.copy(.75f), radius * 1.14f, sun + Offset(radius * .22f, radius * .18f))
                    rings.forEachIndexed { i, ring ->
                        drawPath(ring, sky.light.copy(if (i == 1) .4f else .83f), style = Stroke(line * 1.65f))
                    }
                }
                2 -> {
                    drawRect(lerp(sky.horizon, sky.zenith, .35f), Offset(0f, horizon), Size(w, h - horizon))
                    glints.forEachIndexed { i, p ->
                        drawLine(sky.light.copy(.63f), p, p + Offset(unit * (.009f + i % 5 * .013f), 0f), line)
                    }
                    drawPath(sail, night)
                    drawLine(night, Offset(x - unit * .14f, horizon + line * 4), Offset(x + unit * .11f, horizon + line * 4), line * 4)
                }
                3 -> {
                    repeat(5) { i ->
                        val a = Offset(w * (.08f + .075f * i), y + unit * sin(i.toFloat()) * .047f)
                        drawLine(night, a, a + Offset(unit * .025f, unit * .012f), line * 1.35f)
                        drawLine(night, a + Offset(unit * .025f, unit * .012f), a + Offset(unit * .046f, -unit * .005f), line * 1.35f)
                    }
                }
            }
            if (scene != 2) ridges.forEachIndexed { i, ridge ->
                if (scene != 0 || i > 3) drawPath(ridge, lerp(sky.horizon, night, .25f + .15f * i))
            }
            gate?.let {
                drawPath(it, lerp(night, sky.zenith, .5f))
                drawPath(it, sky.light.copy(.66f), style = Stroke(3f * line))
                val top = h * .56f
                repeat(6) { i ->
                    val t = top + unit * i * .038f
                    val half = gateRadius * (1f + i * .16f)
                    drawRect(night, Offset(x - half, t), Size(2 * half, unit * .04f))
                    drawLine(sky.light.copy(.55f), Offset(x - half, t), Offset(x + half, t), line * 2f)
                }
            }
            balloons.forEachIndexed { i, (segments, basket) ->
                segments.forEachIndexed { n, section ->
                    drawPath(section, if (n == 1) sky.light else lerp(night, sky.zenith, .6f))
                }
                val b = unit * (.014f - i * .004f)
                drawRect(night, basket - Offset(b, 0f), Size(b * 2f, b * 1.6f))
            }
            meteors.forEachIndexed { i, (center, tail, brush) ->
                drawLine(brush, center, tail, if (i == 1) line * 2.2f else line)
                drawCircle(sky.light, if (i == 1) line * 3 else line * 1.4f, center)
            }
            drawRect(fade)
        }
    }) {
        if (!hero && maxWidth >= 68.dp) {
            val fontScale = LocalDensity.current.fontScale
            val font = (maxWidth.value * if (title.length > 9) .117f else .145f).coerceIn(10f, 25f) / fontScale
            val label = remember(title) { title.trim().replace(Regex("""\s+(?=第\S{1,5}季$)"""), "\n") }
            Text(label, Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(horizontal = maxWidth * .07f, vertical = maxWidth * .12f),
                fontFamily = StarBody, fontSize = font.sp, fontWeight = FontWeight.Bold,
                color = Cloud, lineHeight = (font * 1.25f).sp, textAlign = TextAlign.Center,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}
