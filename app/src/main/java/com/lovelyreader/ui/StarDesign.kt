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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lovelyreader.R
import com.lovelyreader.domain.Book
import com.lovelyreader.ui.video.*
import kotlin.math.*

internal val NightSky = Color(0xFF081322)
// The four destinations share the sky and the navigation rail. Paper belongs to the reader.
internal val Cinema = NightSky
internal val CampPanel = Color(0xFF142437)
internal val CampRaised = Color(0xFF203449)
internal val CampWarning = Color(0xFFFFB49E)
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
        style = if (brush && lines > 1) LocalTextStyle.current.copy(
            lineBreak = androidx.compose.ui.text.style.LineBreak.Heading
        ) else LocalTextStyle.current,
        fontFamily = when { brush -> BrushFont; size >= 17 -> StarBody; else -> FontFamily.Default },
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = if (center) TextAlign.Center else TextAlign.Start, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun Orb(icon: ImageVector, title: String, tint: Color = Cloud, action: () -> Unit) =
    StepOrb(icon,title,tint,true,action)

@Composable
internal fun StepOrb(icon: ImageVector, title: String, tint: Color, enabled: Boolean, action: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).campClick(enabled=enabled,action = action).padding(6.dp)
        .background(tint.copy(.08f), CircleShape).border(.8.dp, tint.copy(.23f), CircleShape),
        contentAlignment = Alignment.Center) { Icon(icon, title, Modifier.size(20.dp), tint = if(enabled) tint else tint.copy(.38f)) }
}

@Composable
internal fun Capsule(title: String, accent: Color, ink: Color, icon: ImageVector? = null,
                     modifier: Modifier = Modifier, action: () -> Unit) {
    Row(modifier.heightIn(min = 48.dp).clip(CircleShape).background(accent)
        .border(.7.dp, ink.copy(.16f), CircleShape).campClick(action = action)
        .padding(horizontal = 14.dp, vertical = 9.dp), horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(17.dp), tint = ink)
            Spacer(Modifier.width(5.dp))
        }
        Word(title, 14, ink, lines=2, bold = true,center=true)
    }
}

@Composable
internal fun Section(title: String, actionText: String, foreground: Color = Cloud, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Word(title, 20, foreground, Modifier.weight(1f), bold = true)
        Row(Modifier.heightIn(min=48.dp).clip(CircleShape).campClick(action=action).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Word(actionText, 13, foreground.copy(.8f))
            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(17.dp), foreground.copy(.8f))
        }
    }
}

internal val jacketHues = listOf(0xFF174C45,0xFF162D56,0xFF803733,0xFF533859,0xFF1C547A,0xFF674027,
    0xFF214B65,0xFF753D52,0xFF095C61,0xFF473269,0xFF714728,0xFF33492A).map { Color(it) }

// Spine, foil stamping and mountain contours are drawn from the actual work's identity.
@Composable
internal fun Foil(name: String, by: String = "", variant: Int = -1,
                  modifier: Modifier = Modifier, title: Boolean = true) {
    val design = remember(name,by,variant) { jacketDesign(name,by,variant) }
    val pattern = design.pattern
    val hue = jacketHues[design.palette]
    val phase = design.phase
    BoxWithConstraints(modifier.background(Brush.linearGradient(listOf(hue, hue.copy(alpha = .9f).compositeOver(Brass), Color(0xFF101A2B))))) {
        // Cache the cover paths at the displayed size.
        Box(Modifier.matchParentSize().drawWithCache {
            val w = size.width
            val h = size.height
            val unit = min(w,h*.86f)
            val x = w * .50f
            val y = h * .69f
            val ink = Color(0xFF091626)
            val gold = Color(0xFFFAD497)
            val line = max(.8f,unit*.004f)
            val radius = unit * .315f
            fun point(u:Float,v:Float) = Offset(x+u*unit,y+v*unit)
            val wash=Brush.radialGradient(listOf(gold.copy(.27f),Color.Transparent),point(.09f,-.03f),unit*.55f)
            val stars = List(44) { i -> Offset((.5f+.47f*sin(i*11.38f+phase))*w,(.5f+.45f*cos(i*2.44f+phase))*h) }
            val paths=List(when(pattern) { 2 -> 6; 4 -> 9; else -> 0 }) { i ->
                Path().apply {
                    moveTo(0f,h)
                    for (n in 0..64) {
                        val u=n/64f
                        val dy=if (pattern==4) .022f*sin(7*u+phase*4+i*.48f)+.013f*cos(23*u+i*.31f)
                            else .10f*sin(5*u+phase*5+i*.77f)+.038f*cos(15*u+i*.15f)+.012f*sin(37*u)
                        lineTo(w*u,y+unit*(dy-.024f+.045f*i))
                    }
                    lineTo(w,h); close()
                }
            }
            val foliage = List(if(pattern==0)14 else 0) { i ->
                val z=(i%7)/7f
                val side=if (i<7) 1f else -1f
                val u=side*(.025f+z*.125f)
                val v=.33f-z*.57f
                val length=side*(.11f+.13f*sin(z*3))
                Path().apply {
                    moveTo(point(u,v).x,point(u,v).y)
                    val a=point(u+length*.4f,v-.15f)
                    val b=point(u+length,v-.11f+.09f*z)
                    quadraticTo(a.x,a.y,b.x,b.y)
                    val c=point(u+length*.37f,v-.07f+.04f*z)
                    quadraticTo(c.x,c.y,point(u,v).x,point(u,v).y)
                }
            }
            onDrawBehind {
                drawRect(wash)
                stars.forEachIndexed { i,pos -> drawCircle(gold.copy(if(i%3==0).65f else .29f),unit*(.002f+.0007f*(i%4)),pos) }
                val center=point(0f,0f)
                when(pattern) {
                    0 -> {
                        drawCircle(gold.copy(.25f),radius,center,style=Stroke(line))
                        drawCircle(gold.copy(.36f),radius*.91f,center)
                        foliage.forEachIndexed { i,leaf ->
                            drawPath(leaf,if(i<7) hue else ink.copy(.8f))
                            drawPath(leaf,gold.copy(.63f),style=Stroke(line*.64f))
                        }
                        for(s in listOf(-1f,1f)) drawLine(ink,point(s*.022f,.36f),point(s*.156f,-.26f),line*1.3f)
                    }
                    1 -> {
                        for (i in 1..5) drawCircle(gold.copy(.55f),radius*i/5,center,style=Stroke(line*.75f))
                        repeat(48) { i ->
                            val t=i*PI.toFloat()/24
                            val vec=Offset(cos(t),sin(t))
                            drawLine(gold.copy(.73f),center+vec*(radius*1.02f),
                                center+vec*(radius*(if(i%6==0)1.22f else 1.08f)),line)
                        }
                        repeat(4) { i ->
                            val t=phase*4+i*2.4f
                            drawCircle(gold,unit*(.018f+.004f*i),center+Offset(sin(t),cos(t))*(radius*(i+2)/5))
                        }
                        drawCircle(gold,radius*.18f,center)
                        drawLine(gold.copy(.76f),point(-.39f,.17f),point(.39f,-.17f),line)
                    }
                    2 -> {
                        drawCircle(gold,radius*.7f,point(.11f,-.11f))
                        paths.forEachIndexed { i,path ->
                            drawPath(path,lerp(Color(0xFFDE8A61),ink,.19f+i*.155f))
                            drawPath(path,gold.copy(.44f),style=Stroke(line*.7f))
                        }
                    }
                    3 -> {
                        repeat(13) { i ->
                            val off=(i-6)*.044f
                            val ht=.14f+abs(cos(phase*2+i*1.1f))*.28f
                            drawRect(ink.copy(.83f),point(off,.23f-ht),Size(unit*.039f,unit*ht))
                            drawLine(gold,point(off,.23f-ht),point(off,.23f),line)
                            repeat(3) { j ->
                                drawLine(gold.copy(.7f),point(off,.25f-ht+j*.028f),point(off+.028f,.25f-ht+j*.028f),line)
                            }
                        }
                        repeat(4) { i ->
                            val d=.3f+i*.023f
                            drawArc(gold.copy(.76f),180f,180f,false,point(-d,-d),Size(unit*d*2,unit*d*2),style=Stroke(line))
                        }
                        drawLine(gold,point(-.39f,.23f),point(.39f,.23f),line*1.8f)
                    }
                    4 -> {
                        drawCircle(gold,radius*.41f,point(-.12f,-.105f))
                        drawLine(gold,point(.205f,-.2f),point(.205f,.12f),unit*.033f)
                        drawLine(ink,point(.18f,-.196f),point(.23f,-.196f),line*3)
                        drawCircle(gold,unit*.024f,point(.205f,-.234f))
                        repeat(5) { i -> drawLine(gold.copy(.22f),point(.19f,-.23f),point(-.4f,-.23f-.014f*i),line) }
                        paths.forEachIndexed { i,path ->
                            drawPath(path,lerp(Color(0xFF31748A),ink,i*.112f))
                            drawPath(path,Cloud.copy(.7f-i*.058f),style=Stroke(line))
                        }
                    }
                    else -> {
                        repeat(32) { i ->
                            val angle=i*PI.toFloat()/16
                            val dir=Offset(cos(angle),sin(angle))
                            drawLine(gold.copy(.83f),center+dir*(unit*.12f),center+dir*(unit*(if(i%2==0).34f else .24f)),line)
                        }
                        repeat(3) { i ->
                            val v=.21f+.075f*i
                            val p=Path().apply {
                                listOf(point(0f,-v),point(v,0f),point(0f,v),point(-v,0f)).forEachIndexed { k,c ->
                                    if(k==0) moveTo(c.x,c.y) else lineTo(c.x,c.y)
                                }
                                close()
                            }
                            drawPath(p,gold,style=Stroke(line))
                        }
                        drawCircle(gold,unit*.1f,center)
                        drawCircle(hue,unit*.088f,point(.046f,-.028f))
                    }
                }
                drawRect(gold.copy(.64f),Offset(.075f*w,.036f*h),Size(.876f*w,.927f*h),style=Stroke(line))
                drawRect(gold.copy(.28f),Offset(.10f*w,.05f*h),Size(.825f*w,.897f*h),style=Stroke(line*.65f))
            }
        })
        val coverWidth = maxWidth
        // Treat the foil lettering as part of the artwork. The accessible book
        // title below the cover still follows the system's font scale.
        val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        if (title) Column(Modifier.fillMaxWidth().align(Alignment.TopCenter)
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
internal fun Binding(book: Book, modifier: Modifier, override: Int? = null, flatShadow:Boolean=false,
                     onArtwork: (suspend (android.graphics.Bitmap) -> Unit)? = null) {
    val prefs = LocalStars.current
    val style = override ?: prefs.style(book)
    val corners=RoundedCornerShape(4.dp)
    // A soft contact shadow under the book avoids a separate elevated layer for every grid tile.
    val cover=if(flatShadow) modifier.drawWithCache {
        val layers=List(8) { i ->
            val spread=(i+1).dp.toPx()
            val offset=Offset(-spread,3.dp.toPx()-spread*.76f)
            val span=Size(size.width+2*spread,size.height+1.52f*spread)
            val radius=CornerRadius(4.dp.toPx()+spread)
            Triple(offset,span,radius)
        }
        onDrawBehind {
            layers.forEachIndexed { i,(offset,span,radius) ->
                drawRoundRect(Color(0xFF372B1A).copy((8-i)*.006f),offset,span,radius)
            }
        }
    }.clip(corners) else modifier.shadow(8.dp,corners,clip=true)
    Box(cover.background(Rice)) {
        when {
            style == 6 -> PersonalJacket(book, prefs, onArtwork)
            style < 0 && !book.coverUrl.isNullOrBlank() -> BookCoverImage(book.coverUrl, book.title,book.author,Modifier.fillMaxSize(), onArtwork=onArtwork)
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
        key(show.art,show.name) {
            DramaPoster(show.art, show.name, Modifier.fillMaxSize(), hero = hero)
        }
    }
}

@Composable
internal fun NightScene(scene: Int, modifier: Modifier, animated: Boolean = true) {
    val art = sceneArt(scene)
    val still = LocalStill.current || !animated
    Box(modifier) {
        Crossfade(art,modifier=Modifier.fillMaxSize(),animationSpec=tween(if (still) 0 else 540),label="营地昼夜") { image ->
            val whale = animated && image == R.drawable.star_whale
            SceneryImage(image,contentScale=if (whale) ContentScale.FillBounds else ContentScale.Crop,
                modifier=Modifier.fillMaxSize().padding(top=if (whale) 32.dp else 0.dp))
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to NightSky,.14f to NightSky,.28f to NightSky.copy(if(scene==1) .54f else .42f),.48f to Color.Transparent,
            .8f to NightSky.copy(.18f),1f to NightSky)))
        if (!still) {
            val t = rememberInfiniteTransition(label="星光")
            val phase = t.animateFloat(0f,1f,infiniteRepeatable(tween(9200,easing=LinearEasing)),label="星轨")
            // Only redraw this layer. All 22 lights share one shader, even while travelling.
            Box(Modifier.matchParentSize().graphicsLayer {}.drawWithCache {
                val w = size.width
                val h = size.height
                val stars = Array(58) { i -> Offset(w*((i*127)%61)/61f, h*.59f*((i*83)%71)/71f) }
                val radius = 10.dp.toPx()
                val halo = Brush.radialGradient(listOf(Color.Cyan, Color.Transparent), Offset.Zero, radius)
                val tail = Offset(w*.22f,-h*.09f)
                val streak = Brush.linearGradient(listOf(Color.Transparent, Cloud), tail, Offset.Zero)
                onDrawBehind {
                    val p = phase.value
                    stars.forEachIndexed { i, where ->
                        val light = .5f+.49f*sin(i + p*6f*PI.toFloat())
                        drawCircle(Cloud.copy(light), (.55f+.65f*light).dp.toPx(),where)
                    }
                    if (p < .24f) translate(w*(1.12f-3.8f*p), h*(.08f+1.6f*p)) {
                        drawLine(streak, tail, Offset.Zero, 1.2.dp.toPx(), alpha=((.24f-p)*28f).coerceIn(0f,1f))
                    }
                    if (scene == 0) repeat(22) { i ->
                        val u = (i/22f+p)%1f
                        val fade = (minOf(u,1f-u)*11f).coerceIn(0f,1f)
                        translate(w*(.12f+.75f*u),h*(.45f-.135f*u+.034f*sin(u*2f*PI.toFloat()))) {
                            drawCircle(halo, radius, Offset.Zero, alpha=.25f*fade*abs(cos(i+p*8f*PI.toFloat())))
                        }
                    }
                }
            })
        }
    }
}