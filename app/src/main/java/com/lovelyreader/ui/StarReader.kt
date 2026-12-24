package com.lovelyreader.ui

import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.lovelyreader.domain.Book
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.flow.first

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.shape.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lovelyreader.ui.video.*
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal fun pageHighlights(text: String, query: String): AnnotatedString {
    if(query.isBlank()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        var start = text.indexOf(query, ignoreCase = true)
        while(start >= 0) {
            val end = start + query.length
            addStyle(SpanStyle(background=Gold,color=Pine),start,end)
            start=text.indexOf(query,end,true)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CampSheet(title:String, dark:Boolean, close:()->Unit, content:@Composable ColumnScope.()->Unit) {
    val ink=if(dark) Cloud else Pine
    val accent=if(dark) Gold else Jade
    ModalBottomSheet(onDismissRequest=close,containerColor=if(dark) CampPanel else Rice,
        contentColor=ink, sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        dragHandle=null) {
        SheetContrast(darkHeader=dark,darkSheet=dark)
        Column(Modifier.fillMaxWidth().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal=20.dp)
            .padding(top=12.dp,bottom=18.dp), verticalArrangement=Arrangement.spacedBy(12.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(3.dp,20.dp).background(accent,CircleShape))
                Word(title,22,ink,Modifier.weight(1f).padding(start=10.dp).semantics { heading() },lines=2,bold=true)
                Orb(Icons.Outlined.Close,"关闭$title",accent,close)
            }
            content()
        }
    }
}

@Composable
internal fun FindPassage(pages:List<String>, active:String, dark:Boolean, dismiss:()->Unit, jump:(Int,String)->Unit) {
    var input by remember {mutableStateOf(active)}
    val ink=if(dark) Cloud else Pine
    val accent=if(dark) Gold else Jade
    val match=input.trim()
    val request = remember { androidx.compose.ui.focus.FocusRequester() }
    val hits by produceState<List<Int>?>(null, match,pages) {
        value=null
        if(match.isNotEmpty()) {
            delay(140)
            value=withContext(Dispatchers.Default) {
                pages.indices.asSequence().filter {pages[it].contains(match,ignoreCase=true)}.take(60).toList()
            }
        }
    }
    CampSheet("查找原文",dark,dismiss) {
        OutlinedTextField(value=input,onValueChange={input=it.take(100)},placeholder={Text("输入正文中的一句话")},
            leadingIcon={Icon(Icons.Outlined.Search,null)},singleLine=true,shape=RoundedCornerShape(18.dp),
            trailingIcon=if (input.isEmpty()) null else { {
                IconButton(onClick={input="";request.requestFocus()}) { Icon(Icons.Outlined.Close,"清空查找内容",tint=ink) }
            } },
            modifier=Modifier.fillMaxWidth().focusRequester(request),colors=OutlinedTextFieldDefaults.colors(focusedTextColor=ink,
                unfocusedTextColor=ink, focusedPlaceholderColor=ink.copy(.7f), unfocusedPlaceholderColor=ink.copy(.7f),
                focusedBorderColor=accent, unfocusedBorderColor=accent.copy(.5f),cursorColor=accent,
                focusedLeadingIconColor=accent,unfocusedLeadingIconColor=accent))
        LaunchedEffect(request) { request.requestFocus() }
        val result=hits
        Word(when {
            match.isEmpty()->"点选段落可跳转，页脚可回到原处"
            result==null->"正在查找…"
            result.isEmpty()->"没有找到这句话"
            result.size==60->"先显示前 60 页匹配结果"
            else->"匹配 ${result.size} 页"
        },14,accent,lines=2)
        Box(Modifier.fillMaxWidth().weight(1f,fill=false).height((LocalConfiguration.current.screenHeightDp*.51f).dp)) {
            if (result!=null && match.isNotEmpty()) key(match) {
                LazyColumn(Modifier.fillMaxSize()){
                    items(result){i->
                        val start=pages[i].indexOf(match,ignoreCase=true)
                        Column(Modifier.fillMaxWidth().campClick{jump(i,match)}.padding(vertical=12.dp)) {
                            Word("第 ${i+1} 页",13,accent)
                            Text(pageHighlights(pages[i].drop((start-14).coerceAtLeast(0)).take(130),match),
                                color=ink,fontSize=15.sp,lineHeight=23.sp,maxLines=3,overflow=TextOverflow.Ellipsis)
                        }
                        HorizontalDivider(color=ink.copy(.12f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun PageTimer(dark:Boolean, dismiss:()->Unit, start:(Int)->Unit) {
    val ink=if(dark) Cloud else Pine
    val accent=if(dark) Gold else Jade
    var selected by remember {mutableIntStateOf(15)}
    CampSheet("自动翻页",dark,dismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(13.dp)){
            val values = listOf(5,10,15,30,60)
            val position=values.indexOf(selected)
            val indicator=animateFloatAsState(position.toFloat()/values.lastIndex,
                tween(if(LocalStill.current)0 else 215,easing=CampEase),label="翻页间隔")
            Box(Modifier.fillMaxWidth().heightIn(min=104.dp),contentAlignment=Alignment.Center) {
                Canvas(Modifier.size(108.dp)) {
                    for(i in 0..36) {
                        val angle=(PI*(.80+1.40*i/36)).toFloat()
                        val line=Offset(cos(angle),sin(angle))
                        drawLine(if(i<=indicator.value*36)accent else ink.copy(.20f),
                            center+line*(size.width*.46f),center+line*(size.width*(if(i%9==0).38f else .42f)),
                            2.dp.toPx(),StrokeCap.Round)
                    }
                }
                Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Word("$selected",25,ink,Modifier.campScene(selected,animateInitial=false),bold=true)
                    Word("秒 / 页",13,accent)
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                values.forEach { n ->
                    val chosen=n==selected
                    Box(Modifier.weight(1f).heightIn(min=48.dp).clip(RoundedCornerShape(15.dp))
                        .background(if(chosen)accent else ink.copy(.06f)).semantics { this.selected=chosen }
                        .campClick("每 $n 秒翻一页",role=Role.RadioButton){selected=n},contentAlignment=Alignment.Center) {
                        Word("${n}秒",14,if(chosen) (if(dark)Cinema else Cloud) else ink,bold=chosen)
                    }
                }
            }
            Word("轻触正文或离开阅读器时自动停止",14,ink.copy(.8f),lines=3)
            Capsule("开始翻页",accent,if(dark) Cinema else Cloud,Icons.Outlined.PlayArrow,
                Modifier.fillMaxWidth()){start(selected)}
        }
    }
}

internal data class ReadingOrigin(val index: Int, val offset: Int?) {
    fun page(starts: IntArray): Int = pageAtOffset(starts, offset, index)
}

internal fun readingOrigin(
    previous: ReadingOrigin?, current: Int, target: Int, starts: IntArray, offset: Int?
): ReadingOrigin? = when {
    target == current -> previous
    previous != null && previous.page(starts) == target -> null
    previous != null -> previous
    else -> ReadingOrigin(current, offset ?: starts.getOrNull(current))
}

internal fun pageExcerpt(content: String) =
    content.lineSequence().map(String::trim).filter(String::isNotEmpty).take(3)
        .joinToString("  ").take(132)

@Composable
internal fun ChapterOpener(title: String, chapter: String, ink: androidx.compose.ui.graphics.Color) {
    Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
        Word(title,14,ink.copy(.68f))
        Spacer(Modifier.height(16.dp))
        HorizontalDivider(Modifier.width(48.dp),color=ink.copy(.34f))
        Word(chapter,29,ink,Modifier.padding(vertical=26.dp),lines=4,brush=true,center=true)
        HorizontalDivider(Modifier.width(48.dp),color=ink.copy(.34f))
        Spacer(Modifier.height(40.dp))
    }
}


@Composable
internal fun ReaderEntry(
    book: Book, message: String, onBack: () -> Unit, readerBackground: androidx.compose.ui.graphics.Color,
    readerTextColor: androidx.compose.ui.graphics.Color, modifier: Modifier, onRetry: (() -> Unit)? = null, reserveJacket: Boolean = false
) {
    BoxWithConstraints(modifier.background(readerBackground).safeDrawingPadding()) {
        val compact = maxHeight < 460.dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=26.dp,vertical=48.dp),
            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
            if (!compact) {
                if (reserveJacket) Spacer(Modifier.width(123.dp).aspectRatio(.72f))
                else Binding(book, Modifier.width(123.dp).aspectRatio(.72f))
                Spacer(Modifier.height(22.dp))
            }
            Word(book.title,23,readerTextColor,lines=3,center=true,bold=true)
            if(book.author.isNotBlank()) Word(book.author,14,readerTextColor.copy(.74f),
                Modifier.padding(vertical=7.dp),lines=2,center=true)
            Spacer(Modifier.height(14.dp))
            if(onRetry==null && !LocalStill.current) {
                LinearProgressIndicator(Modifier.width(110.dp).height(2.dp),color=readerTextColor,
                    trackColor=readerTextColor.copy(.12f))
            }
            Word(message.ifBlank { if(onRetry==null) "正在排版…" else "暂时无法打开正文" },
                14,readerTextColor.copy(.8f),Modifier.padding(vertical=12.dp),lines=4,center=true)
            if(onRetry!=null) Capsule("重新加载", readerTextColor, readerBackground, action=onRetry)
        }
        IconButton(onClick=onBack,modifier=Modifier.padding(8.dp)) {
            Icon(androidx.compose.material.icons.Icons.AutoMirrored.Outlined.ArrowBack,"返回",tint=readerTextColor)
        }
    }
}

/** Carry the selected cover to the page without retaining the previous screen.
 * The pager is live beneath the visual layer, including during a quick back gesture. */
@Composable
internal fun ReaderReveal(book: Book, paper: Color, ready: Boolean, finished: () -> Unit) {
    val start = rememberArtStart("book:"+book.id)
    val arrive = remember(book.id) { Animatable(if (start == null) 1f else 0f) }
    val turn = remember(book.id) { Animatable(0f) }
    val hasText by rememberUpdatedState(ready)
    var center by remember(book.id) { mutableStateOf<Offset?>(null) }
    LaunchedEffect(book.id) {
        if (start != null) arrive.animateTo(1f, tween(190,easing=CampEase))
        snapshotFlow { hasText }.first { it }
        turn.animateTo(1f, tween(295,easing=CampEase))
        finished()
    }
    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics {}
        .onGloballyPositioned { center = it.boundsInWindow().center }
        .drawWithCache {
            onDrawBehind {
                val offset = 1f-turn.value
                if (hasText && offset > 0f) drawRect(paper,alpha=offset)
            }
        }, contentAlignment=Alignment.Center) {
        if(maxHeight>=460.dp) {
            Binding(book, Modifier.width(123.dp).aspectRatio(.72f).graphicsLayer {
                val lift = 1f-arrive.value
                val angle = turn.value
                val anchor = center
                val dx = if(start!=null && anchor!=null) start.center.x-anchor.x else 0f
                val dy = if(start!=null && anchor!=null) start.center.y-anchor.y else 0f
                val from = if(start==null) 1f else (start.width/size.width).coerceIn(.22f,2.1f)
                transformOrigin = TransformOrigin(.5f*(1f-angle),.5f)
                cameraDistance = 14f*density
                rotationY = -86f*angle
                rotationZ = -4f*lift*(1f-lift)
                scaleX = 1f+(from-1f)*lift+.12f*angle
                scaleY = scaleX
                translationX = dx*lift-38.dp.toPx()*angle
                translationY = dy*lift-55.dp.toPx()*arrive.value
                alpha = if (anchor==null) 0f else (1f-angle*1.08f).coerceIn(0f,1f)
            })
        }
    }
}
