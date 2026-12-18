package com.lovelyreader.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lovelyreader.R
import com.lovelyreader.domain.Book
import com.lovelyreader.ui.video.*
import kotlin.math.*

internal val NightSky = Color(0xFF081322)
internal val Cinema = Color(0xFF110F16)
internal val Gold = Color(0xFFFFDEAF)
internal val Mist = Color(0xFFB8C7DA)
internal val Rice = Color(0xFFFCF8EF)
internal val Pine = Color(0xFF24463E)
internal val Jade = Color(0xFF286754)
internal val Cloud = Color(0xFFFCF6EB)
internal val Brass = Color(0xFFE2BD7C)
internal val BrushFont = FontFamily(Font(R.font.star_brush))
internal val StarBody = FontFamily(Font(R.font.star_print))
internal val CardForm = RoundedCornerShape(17.dp)
internal val LocalStars = staticCompositionLocalOf<StarPreferences> { error("No camp settings") }

@Composable
internal fun Word(value: String, size: Int, color: Color = Cloud, modifier: Modifier = Modifier,
                  lines: Int = 1, brush: Boolean = false, bold: Boolean = false, center: Boolean = false) {
    Text(value, modifier, color = color, fontSize = size.sp, lineHeight = (size * 1.35).sp,
        fontFamily = when { brush -> BrushFont; size >= 17 -> StarBody; else -> FontFamily.Default },
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = if (center) TextAlign.Center else TextAlign.Start, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun Orb(icon: ImageVector, title: String, tint: Color = Cloud, action: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClick = action).padding(3.dp)
        .background(tint.copy(.08f), CircleShape).border(.8.dp, tint.copy(.23f), CircleShape),
        contentAlignment = Alignment.Center) { Icon(icon, title, Modifier.size(20.dp), tint = tint) }
}

@Composable
internal fun Capsule(title: String, accent: Color, ink: Color, icon: ImageVector? = null,
                     modifier: Modifier = Modifier, action: () -> Unit) {
    Row(modifier.heightIn(min = 42.dp).clip(CircleShape).background(accent)
        .border(.7.dp, ink.copy(.16f), CircleShape).clickable(onClick = action)
        .padding(horizontal = 14.dp, vertical = 9.dp), horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(17.dp), tint = ink)
            Spacer(Modifier.width(5.dp))
        }
        Word(title, 14, ink, bold = true)
    }
}

@Composable
internal fun Section(title: String, actionText: String, foreground: Color = Cloud, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Word(title, 20, foreground, Modifier.weight(1f), bold = true)
        Row(Modifier.clip(CircleShape).clickable(onClick = action).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Word(actionText, 13, foreground.copy(.8f))
            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(17.dp), foreground.copy(.8f))
        }
    }
}

private val hues = listOf(0xFF24534D,0xFF233D62,0xFF7B433C,0xFF472E48,0xFF285574,0xFF785536).map { Color(it) }

// Spine, foil stamping and mountain contours are drawn from the actual work's identity.
@Composable
internal fun Foil(name: String, by: String = "", variant: Int = -1, poster: Boolean = false,
                  modifier: Modifier = Modifier, title: Boolean = true) {
    val seed = remember(name,by,poster) { (name + "|" + by + "|" + poster).hashCode().and(Int.MAX_VALUE) }
    val pattern = if (variant in 0..5) variant else seed % 6
    val hue = hues[pattern]
    val phase = (seed % 57) / 73f
    BoxWithConstraints(modifier.background(Brush.linearGradient(listOf(hue, hue.copy(alpha = .9f).compositeOver(Brass), Color(0xFF101A2B))))) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val line = Brass.copy(.65f)
            val moon = Offset(w * (.25f + phase * .6f), h * if (poster) .3f else .61f)
            drawCircle(Brush.radialGradient(listOf(Gold.copy(.44f),Color.Transparent), moon,w*.32f),w*.32f,moon)
            drawCircle(Gold, w*.055f,moon)
            repeat(38) { i ->
                val x = (.5f + .48f * sin(seed % 77 + i * 2.541f)) * w
                val y = (.35f + .32f * sin(i * 17.32f + phase)) * h
                drawCircle(Gold.copy(.58f),w*.0027f,Offset(x,y))
            }
            repeat(18) { i ->
                val d = i/17f
                val path = Path()
                for (x in 0..80) {
                    val u = x/80f
                    val base = if (poster) .47f else .7f
                    val y = when(pattern % 3) {
                        0 -> .052f*sin(7f*u+phase+d*2f) + .03f*cos(14f*u+d)
                        1 -> .1f*cos(8f*u+phase) + .024f*sin(16f*u+d*3)
                        else -> -.16f*abs(sin(5f*u+d+phase)) + .013f*cos(21f*u)
                    }
                    val yy = (base + .32f*d + y)*h
                    if(x == 0) path.moveTo(0f,yy) else path.lineTo(u*w,yy)
                }
                drawPath(path, line.copy(.77f-.52f*d), style = Stroke(max(1f,w*.0025f)))
            }
            if (!poster) {
                drawRect(line,Offset(.075f*w,.036f*h),Size(.876f*w,.927f*h),style=Stroke(1.6f))
                drawRect(line.copy(.35f),Offset(.10f*w,.05f*h),Size(.825f*w,.897f*h),style=Stroke(1f))
            }
        }
        val coverWidth = maxWidth
        // Treat the foil lettering as part of the artwork. The accessible book
        // title below the cover still follows the system's font scale.
        val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        if (title) Column(Modifier.fillMaxWidth().align(if(poster) Alignment.BottomCenter else Alignment.TopCenter)
                .padding(horizontal = maxWidth*.12f, vertical = maxWidth*.16f),horizontalAlignment = Alignment.CenterHorizontally) {
            val font = (coverWidth.value * (if(name.length>8) .114f else if(name.length>4) .136f else .153f)).coerceIn(8f,26f) / scale
            Text(name, fontFamily = StarBody, fontSize = font.sp, lineHeight = (font*1.28f).sp,
                color = Cloud, maxLines = if (name.length <= 8) 2 else 3, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
            if (by.isNotBlank() && coverWidth >= 78.dp && name.length <= 8) {
                val authorSize = minOf(11f, coverWidth.value * .1f) / scale
                Text(by, Modifier.padding(top = coverWidth * .035f), color = Gold,
                    fontSize = authorSize.sp, lineHeight = (authorSize * 1.15f).sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun Binding(book: Book, modifier: Modifier, override: Int? = null) {
    val prefs = LocalStars.current
    val style = override ?: prefs.style(book)
    Box(modifier.shadow(8.dp,RoundedCornerShape(4.dp)).clip(RoundedCornerShape(4.dp)).background(Rice)) {
        when {
            style == 6 -> PersonalJacket(book, prefs)
            style < 0 && !book.coverUrl.isNullOrBlank() -> BookCoverImage(book.coverUrl, book.title,book.author,Modifier.fillMaxSize())
            else -> Foil(book.title,book.author,style,modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Color.Black.copy(.3f),
            .035f to Color.White.copy(.22f), .062f to Color.Black.copy(.21f), .1f to Color.Transparent,
            .91f to Color.Transparent, 1f to Color.Black.copy(.14f))))
    }
}

@Composable
internal fun ShowArt(show: StarShow, modifier: Modifier, hero: Boolean = false) {
    Box(modifier.clip(RoundedCornerShape(if (hero) 0.dp else 10.dp))) {
        if (show.art.isNullOrBlank()) Foil(show.name,poster=true,modifier=Modifier.fillMaxSize(),title=!hero)
        else key(show.art,show.name) { DramaPoster(show.art,show.name,Modifier.fillMaxSize()) }
    }
}

@Composable
internal fun NightScene(scene: Int, modifier: Modifier, animated: Boolean = true) {
    val art = listOf(R.drawable.star_whale,R.drawable.star_sun,R.drawable.star_camp)[scene.coerceIn(0,2)]
    val still = LocalStars.current.still || !animated
    Box(modifier) {
        Crossfade(art,modifier=Modifier.fillMaxSize(),animationSpec=tween(if (still) 0 else 640),label="营地昼夜") { image ->
            val whale = animated && image == R.drawable.star_whale
            Image(painterResource(image),null,contentScale=if (whale) ContentScale.FillBounds else ContentScale.Crop,
                modifier=Modifier.fillMaxSize().padding(top=if (whale) 32.dp else 0.dp))
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to NightSky,.14f to NightSky,.28f to NightSky.copy(if(scene==1) .54f else .42f),.48f to Color.Transparent,
            .8f to NightSky.copy(.18f),1f to NightSky)))
        if (!still) {
            val t = rememberInfiniteTransition(label="星光")
            val phase = t.animateFloat(0f,1f,infiniteRepeatable(tween(9200,easing=LinearEasing)),label="星轨")
            Canvas(Modifier.matchParentSize()) {
                val p = phase.value
                val w = size.width
                val h = size.height
                repeat(58) { i ->
                    val x = ((i*127)%61)/61f
                    val y = ((i*83)%71)/71f
                    val light = .5f+.49f*sin((i+p*18.85f))
                    drawCircle(Cloud.copy(light), (.55f+.65f*light).dp.toPx(),Offset(w*x,h*y*.59f))
                }
                if (p < .24f) {
                    val end = Offset(w*(1.12f-3.8f*p),h*(.08f+1.6f*p))
                    val start = end+Offset(w*.22f,-h*.09f)
                    drawLine(Brush.linearGradient(listOf(Color.Transparent,Cloud),start,end),start,end,1.2.dp.toPx())
                }
                if (scene == 0) repeat(22) { i ->
                    val u = (i/22f+p)%1f
                    val c = Offset(w*(.12f+.75f*u),h*(.45f-.135f*u+.034f*sin(u*6.28f)))
                    val radius = 10.dp.toPx()
                    drawCircle(Brush.radialGradient(listOf(Color.Cyan.copy(.25f*abs(cos(i+p*25f))),Color.Transparent),c,radius), radius,c)
                }
            }
        }
    }
}