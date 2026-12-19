package com.lovelyreader.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Short, capability-driven lists. Only the indicator is redrawn while sliding. */
@Composable
internal fun CampTabs(
    labels:List<String>, current:Int, select:(Int)->Unit, modifier:Modifier=Modifier,
    accent:Color=Gold, muted:Color=Mist, segmented:Boolean=false,
    textSize:Int=15, tag:(Int)->String={""}, counts:List<Int>?=null,
    onReselect:((Int)->Unit)?=null
) {
    if (labels.isEmpty()) return
    val density=LocalDensity.current
    val still=LocalStill.current
    val indicator=animateFloatAsState(current.toFloat(),tween(if(still)0 else 220,easing=CampEase),label="当前分类")
    val maxText=remember(labels,counts) {
        labels.mapIndexed { index,name ->
            val count=counts?.getOrNull(index) ?: 0
            val extra=if (count>0) .55+count.toString().length*.5 else 0.0
            name.sumOf { if (it.code<128) .57 else 1.0 } + extra
        }.max().toFloat()
    }
    val minimum=(maxText * textSize * density.fontScale + if(segmented) 22f else 11f).coerceAtLeast(48f).dp
    BoxWithConstraints(modifier) {
        val cell=maxOf(minimum, maxWidth/labels.size)
        val width=with(density){cell.toPx()}
        val viewport=with(density){maxWidth.toPx()}
        val overflow=if(width*labels.size>viewport+1f) {
            val scroll=rememberScrollState()
            LaunchedEffect(current,width,viewport,labels.size,still) {
                if (current !in labels.indices) return@LaunchedEffect
                val target=((current+.5f)*width - viewport/2).roundToInt().coerceAtLeast(0)
                if(still) scroll.scrollTo(target) else scroll.animateScrollTo(target,tween(190,easing=CampEase))
            }
            Modifier.horizontalScroll(scroll)
        } else Modifier
        Row(overflow.drawWithCache {
            val round = CornerRadius(22.dp.toPx())
            val gutter = 3.dp.toPx()
            val step=size.width / labels.size
            val segmentHeight = size.height - 6.dp.toPx()
            val rule = 24.dp.toPx()
            onDrawBehind {
                if (segmented) drawRoundRect(Cloud.copy(.075f), Offset(0f,gutter),Size(size.width,segmentHeight),round)
                if (current !in labels.indices) return@onDrawBehind
                val x = (if (layoutDirection==androidx.compose.ui.unit.LayoutDirection.Ltr) indicator.value
                    else labels.lastIndex - indicator.value) * step
                if (segmented) {
                    drawRoundRect(accent.copy(.18f),Offset(x+gutter,gutter*2),
                        Size(step-2*gutter,segmentHeight-2*gutter),round)
                } else {
                    val y = size.height - 6.dp.toPx()
                    val center = x + step/2
                    drawLine(accent,Offset(center-rule/2,y),Offset(center+rule/2,y),
                        2.5.dp.toPx(),StrokeCap.Round)
                }
            }
        }) {
            labels.forEachIndexed { i, name ->
                val active = i==current
                val code = tag(i)
                val count = counts?.getOrNull(i)
                val text = if (active) accent else muted
                Box(Modifier.width(cell).heightIn(min=48.dp).clip(CircleShape)
                    .then(if (code.isEmpty()) Modifier else Modifier.testTag(code))
                    .semantics {
                        selected=active
                        if(count!=null) stateDescription="$count 部"
                    }
                    .campClick(role=Role.Tab) { if(!active) select(i) else onReselect?.invoke(i) }
                    .padding(top=6.dp,bottom=if(segmented)6.dp else 11.dp),
                    contentAlignment=Alignment.Center) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Word(name,textSize,text,bold=active,center=true)
                        if(count!=null && count>0) Word(count.toString(),11,text,Modifier.padding(start=4.dp))
                    }
                }
            }
        }
    }
}

/** The marker follows a drag directly. Drawing reads the offset without recomposing the cards. */
@Composable
internal fun PageBeads(pager:PagerState,accent:Color,muted:Color,modifier:Modifier=Modifier) {
    val still=LocalStill.current
    val count=pager.pageCount
    if(count<2) return
    val steps=count.coerceAtMost(11)
    Canvas(modifier.size(width=(steps*10+8).dp,height=14.dp)) {
        val stride=(size.width-18.dp.toPx())/(steps-1)
        val page=pager.currentPage+(if(still)0f else pager.currentPageOffsetFraction)
        val pos=page.coerceIn(0f,count-1f)/(count-1)
        val fraction=if(layoutDirection==androidx.compose.ui.unit.LayoutDirection.Ltr)pos else 1-pos
        val start=9.dp.toPx()
        if(count<=steps) repeat(steps) { drawCircle(muted,2.dp.toPx(),Offset(start+it*stride,center.y)) }
        else drawLine(muted,Offset(start,center.y),Offset(size.width-start,center.y),2.dp.toPx(),StrokeCap.Round)
        val x=start+fraction*(size.width-start*2)
        val length=5.dp.toPx()
        drawLine(accent,Offset(x-length,center.y),Offset(x+length,center.y),4.dp.toPx(),StrokeCap.Round)
    }
}
