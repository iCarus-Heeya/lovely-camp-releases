package com.lovelyreader.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import kotlin.math.sin

/** Page offsets in the index are sorted. Equal offsets use the last heading. */
internal fun readingChapterIndex(chapters: List<ReaderChapter>, page: Int): Int {
    var low = 0
    var high = chapters.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (chapters[mid].startPageIndex <= page) low = mid + 1 else high = mid
    }
    return low - 1
}

internal fun pageFraction(page: Int, count: Int): Float =
    if (count <= 1) 0f else page.coerceIn(0, count - 1).toFloat() / (count - 1)

internal fun chapterMatches(chapters: List<ReaderChapter>, query: String): List<Int> {
    val term = query.trim()
    return chapters.indices.filter { term.isEmpty() || chapters[it].title.contains(term, ignoreCase = true) }
}

// A landscape drawn behind the active chapter. Its paths never change as the thumb moves.
private fun Modifier.readingHills(dark: Boolean, showSun: Boolean) = drawWithCache {
    val w = size.width
    val h = size.height
    val sun = Offset(w * .70f, h * .34f)
    val sky = Brush.horizontalGradient(if (dark) listOf(Color(0xFF242338),Color(0xFF41415E),Color(0xFF26283F))
        else listOf(Color(0xFF123F38),Color(0xFF286351),Color(0xFF134439)))
    val light = Brush.radialGradient(listOf(Gold.copy(.20f), Color.Transparent), sun, h * .72f)
    val ridges = List(3) { i ->
        Path().apply {
            moveTo(0f,h)
            for (j in 0..96) {
                val t=j/96f
                val v=.58f+i*.106f+.077f*sin(15*t+i*1.85f)+.035f*sin(37*t+i*2.8f)+.12f*(1-t)
                lineTo(w*t,h*v)
            }
            lineTo(w,h)
            close()
        }
    }
    val night = if (dark) Color(0xFF141425) else Color(0xFF0A302C)
    onDrawBehind {
        drawRect(sky)
        drawCircle(light,h*.72f,sun)
        if(showSun) {
            drawCircle(Gold.copy(.86f),h*.10f,sun)
            if (dark) drawCircle(Color(0xFF525066),h*.083f,sun - Offset(h*.036f,h*.035f))
        }
        for (i in 0..14) drawCircle(Gold.copy(.42f),(.48f+i%3*.18f).dp.toPx(),
            Offset(w*(.42f+(i*17%41)*.01f), h*(.06f+(i*13%43)*.01f)))
        ridges.forEachIndexed { i, ridge ->
            drawPath(ridge,night.copy(.30f+i*.15f))
            drawPath(ridge,Gold.copy(.28f),style=androidx.compose.ui.graphics.drawscope.Stroke(.55.dp.toPx()))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PageRuler(
    value: Float, target: Int, count: Int, enabled: Boolean,
    preview: (Float) -> Unit
) {
    Slider(value=value, onValueChange=preview, enabled=enabled,
        modifier=Modifier.fillMaxWidth().height(48.dp).semantics {
            contentDescription = "跳转进度"
            stateDescription = if (enabled) "第 ${target+1} 页，共 $count 页" else "第 ${target+1} 页"
        },
        thumb = {
            Box(Modifier.size(18.dp).background(Gold,CircleShape)
                .border(2.dp,Cloud,CircleShape),contentAlignment=Alignment.Center) {
                Box(Modifier.size(5.dp).background(Pine,CircleShape))
            }
        },
        track = { slider ->
            Canvas(Modifier.fillMaxWidth().height(24.dp)) {
                val y = size.height / 2
                val until = size.width * slider.value
                drawLine(Cloud.copy(.29f), Offset(0f,y),Offset(size.width,y),1.5.dp.toPx(),StrokeCap.Round)
                drawLine(Gold,Offset(0f,y),Offset(until,y),2.dp.toPx(),StrokeCap.Round)
                for (n in 0..40) {
                    val x = size.width * (n/40f)
                    val tick = (if (n%5==0) 6.dp else 2.5.dp).toPx()
                    drawLine(if(x<=until)Gold else Cloud.copy(if(n%5==0).61f else .35f),
                        Offset(x,y-tick),Offset(x,y+tick),1.dp.toPx(),StrokeCap.Round)
                }
            }
        })
}

@Composable
private fun DockStep(label:String,value:Int,range:IntRange,ink:Color,accent:Color,change:(Int)->Unit,modifier:Modifier) {
    Column(modifier, horizontalAlignment=Alignment.CenterHorizontally) {
        Word(label,13,ink.copy(.82f))
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.SpaceEvenly) {
            DockIcon(Icons.Outlined.Remove,"减小$label",accent,value>range.first) { change(value-2) }
            Word(value.toString(),19,ink,Modifier.weight(1f).semantics {
                stateDescription = "$label $value"
                liveRegion = LiveRegionMode.Polite
            }.campScene(value,animateInitial=false),bold=true,center=true)
            DockIcon(Icons.Outlined.Add,"增大$label",accent,value<range.last) { change(value+2) }
        }
    }
}

@Composable
private fun DockIcon(icon:ImageVector,label:String,ink:Color,active:Boolean,click:()->Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).campClick(enabled=active,action=click),
        contentAlignment=Alignment.Center) {
        Icon(icon,label,Modifier.size(32.dp).background(ink.copy(.09f),CircleShape).padding(6.dp),ink)
    }
}

@Composable
private fun RowScope.DockAction(icon:ImageVector,label:String,ink:Color,click:()->Unit) {
    val small = LocalDensity.current.fontScale>1.1f || LocalConfiguration.current.screenWidthDp<354
    val cell = Modifier.weight(1f).heightIn(min=52.dp).clip(CardForm).campClick(action=click)
    if (small) Column(cell.padding(vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Icon(icon,null,Modifier.size(19.dp),ink)
        Word(label,13,ink,center=true,lines=2)
    } else Row(cell,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
        Icon(icon,null,Modifier.size(19.dp),ink)
        Word(label,14,ink,Modifier.padding(start=5.dp),bold=true)
    }
}

/** Dragging edits a separate draft, so even a long scrub never repaginates or writes a bookmark. */
@Composable
internal fun ReaderControls(
    dark: Boolean, title: String, pages:List<String>, chapters:List<ReaderChapter>,
    current:Int, ready:Boolean, percent:Float, draft:Float?, preview:(Float?)->Unit,
    commit:(Int)->Unit, font:Int, line:Int, theme:()->Unit, size:(Int)->Unit,
    spacing:(Int)->Unit, catalog:()->Unit, timer:()->Unit
) {
    val ink=if(dark) Cloud else Pine
    val accent=if(dark) Gold else Jade
    val bg=if(dark) Color(0xFF252020) else Rice
    val configuration = LocalConfiguration.current
    val large = LocalDensity.current.fontScale > 1.23f || configuration.screenWidthDp < 348
    val active=draft!=null && ready && pages.isNotEmpty()
    val target=if (active) readerPageForProgress(draft!!,pages.size) else current
    val chapter=chapters.getOrNull(readingChapterIndex(chapters,target))?.title?.takeIf {it.isNotBlank()} ?: title
    val value=if (active) draft!! else percent.coerceIn(0f,1f)
    val canJump=ready && pages.size>1
    val heading=if (active) "预览  ·  $chapter" else chapter
    val showSun=LocalDensity.current.fontScale<=1.15f && configuration.screenWidthDp>=320
    val pageLabel = if(ready) "第 ${target+1} 页  /  共 ${pages.size} 页" else "第 ${target+1} 页  ·  排版中"
    val progressLabel = if(ready) "${readerPercent(target,pages.size)}%" else "…"
    val height=(configuration.screenHeightDp * if(configuration.screenHeightDp<460) .78f else .63f).dp
    Surface(Modifier.fillMaxWidth().heightIn(max=height),
        shape=RoundedCornerShape(topStart=26.dp,topEnd=26.dp),color=bg,shadowElevation=12.dp) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().readingHills(dark,showSun).padding(top=8.dp)) {
                Row(Modifier.fillMaxWidth().clip(CardForm)
                    .then(if (canJump) Modifier.campClick(if(active) "取消预览" else "预览并跳转到其他页") {
                        if (active) preview(null) else preview(pageFraction(current,pages.size))
                    } else Modifier)
                    .padding(start=21.dp,end=21.dp,top=5.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end=if(showSun)46.dp else 10.dp)) {
                        Word(heading,17,Cloud,bold=true)
                        Word(pageLabel,12,Cloud.copy(.86f),Modifier.padding(top=2.dp))
                    }
                    Word(progressLabel,23,Gold,bold=true)
                }
                Row(Modifier.fillMaxWidth().padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically) {
                    IconButton(enabled=canJump && target>0,onClick={preview(pageFraction(target-1,pages.size))}) {
                        Icon(Icons.Outlined.ChevronLeft,"预览上一页",tint=Cloud.copy(if(canJump && target>0)1f else .32f))
                    }
                    Box(Modifier.weight(1f)) {
                        PageRuler(value,target,pages.size,canJump) { preview(it) }
                    }
                    IconButton(enabled=canJump && target<pages.lastIndex,onClick={preview(pageFraction(target+1,pages.size))}) {
                        Icon(Icons.Outlined.ChevronRight,"预览下一页",tint=Cloud.copy(if(canJump && target<pages.lastIndex)1f else .32f))
                    }
                }
            }
            val slotHeight = if (large) 180.dp else 144.dp
            Box(Modifier.fillMaxWidth().heightIn(min=slotHeight).padding(horizontal=14.dp),contentAlignment=Alignment.Center) {
                if (active) {
                    Column(Modifier.fillMaxWidth().campScene("preview").padding(vertical=8.dp),
                        verticalArrangement=Arrangement.spacedBy(9.dp)) {
                        val excerpt=remember(target,pages) { pageExcerpt(pages[target]) }
                        Word(excerpt.ifBlank {chapter}, 14, ink, Modifier.fillMaxWidth().padding(horizontal=6.dp)
                            .semantics { liveRegion=LiveRegionMode.Polite },lines=3)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.heightIn(min=48.dp).clip(CircleShape).campClick("取消跳转"){ preview(null) }
                                .padding(horizontal=15.dp),contentAlignment=Alignment.Center) { Word("取消",15,accent) }
                            Capsule(if(current==target)"留在当前页" else "前往第 ${target+1} 页",accent,
                                if(dark) Cinema else Cloud,Icons.AutoMirrored.Outlined.ArrowForward,Modifier.weight(1f)) {
                                preview(null)
                                if(current!=target) commit(target)
                            }
                        }
                    }
                } else {
                    Column(Modifier.fillMaxWidth().padding(vertical=8.dp)) {
                        if (large) {
                            @Composable fun LargeStep(label:String,n:Int,range:IntRange,action:(Int)->Unit) {
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                    Word(label,14,ink,Modifier.weight(1f))
                                    DockIcon(Icons.Outlined.Remove,"减小$label",accent,n>range.first) { action(n-2) }
                                    Word(n.toString(),16,ink,Modifier.width(56.dp),bold=true,center=true)
                                    DockIcon(Icons.Outlined.Add,"增大$label",accent,n<range.last) { action(n+2) }
                                }
                            }
                            LargeStep("字号",font,14..24,size)
                            LargeStep("行距",line,12..32,spacing)
                        } else Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            DockStep("字号",font,14..24,ink,accent,size,Modifier.weight(1f).padding(end=8.dp))
                            Spacer(Modifier.size(1.dp,38.dp).background(ink.copy(.12f)))
                            DockStep("行距",line,12..32,ink,accent,spacing,Modifier.weight(1f).padding(start=8.dp))
                        }
                        HorizontalDivider(Modifier.padding(horizontal=6.dp, vertical=4.dp),color=ink.copy(.12f))
                        Row(Modifier.fillMaxWidth()) {
                            DockAction(Icons.AutoMirrored.Outlined.FormatListBulleted,"目录",accent,catalog)
                            DockAction(Icons.Outlined.Timer,"自动翻页",accent,timer)
                            DockAction(if(dark)Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                if(dark)"日间" else "夜间",accent,theme)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReaderCatalogue(
    bookTitle:String, chapters:List<ReaderChapter>, page:Int, ready:Boolean, dark:Boolean,
    close:()->Unit, jump:(Int)->Unit
) {
    val ink=if(dark) Cloud else Pine
    val accent=if(dark) Gold else Jade
    val active=readingChapterIndex(chapters,page)
    var term by remember { mutableStateOf("") }
    val indices=remember(chapters,term) {chapterMatches(chapters,term)}
    val list=rememberLazyListState(initialFirstVisibleItemIndex=(active-1).coerceAtLeast(0))
    val scope=rememberCoroutineScope()
    val focus=LocalFocusManager.current
    val searchable=chapters.size>8
    LaunchedEffect(term) {
        if (indices.isNotEmpty()) list.scrollToItem(if (term.isBlank()) (active-1).coerceAtLeast(0) else 0)
    }
    CampSheet("目录",dark,close) {
        Column(Modifier.fillMaxWidth().weight(1f,fill=false)) {
            if (searchable) OutlinedTextField(
                value=term, onValueChange={ term=it.take(90) },singleLine=true,
                modifier=Modifier.fillMaxWidth(), shape=CardForm,
                placeholder={Word("查找章节名",14,ink.copy(.72f))},
                leadingIcon={ Icon(Icons.Outlined.Search,null,tint=accent) },
                trailingIcon=if(term.isEmpty()) null else {{
                    IconButton(onClick={term=""}){Icon(Icons.Outlined.Close,"清空章节搜索",tint=ink)}
                }},
                colors=OutlinedTextFieldDefaults.colors(focusedTextColor=ink,unfocusedTextColor=ink,
                    focusedBorderColor=accent,unfocusedBorderColor=accent.copy(.32f),cursorColor=accent))
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                Word(when {
                    term.isNotBlank() -> "匹配 ${indices.size} 章"
                    !ready -> "正在补齐后续章节…"
                    else -> "共 ${chapters.size} 章"
                },14,ink.copy(.75f),Modifier.weight(1f))
                if (active>=0 && chapters.size>4) Row(Modifier.heightIn(min=48.dp).clip(CardForm)
                    .campClick("定位当前章节"){
                        focus.clearFocus()
                        if (term.isNotBlank()) term="" else scope.launch { list.scrollToItem((active-1).coerceAtLeast(0)) }
                    }.padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Outlined.MyLocation,null,Modifier.size(17.dp),accent)
                    Word("当前章节",14,accent,Modifier.padding(start=6.dp),bold=true)
                }
            }
            // Keep the field under the finger when a query narrows the list to one or zero.
            val height=(LocalConfiguration.current.screenHeightDp*.57f).dp
            val results=Modifier.fillMaxWidth().then(if(searchable) Modifier.height(height) else Modifier.heightIn(max=height))
            if (indices.isEmpty()) Box(results) {
                Word(if(term.isBlank()) "暂无章节" else "没有找到这个章节",16,ink,
                    Modifier.fillMaxWidth().padding(vertical=28.dp),lines=2,center=true)
            } else LazyColumn(results,
                state=list,verticalArrangement=Arrangement.spacedBy(3.dp)) {
                items(indices,key={it}) { index ->
                    val chapter=chapters[index]
                    val on=index==active
                    Row(Modifier.fillMaxWidth().heightIn(min=52.dp).clip(CardForm)
                        .background(if(on)accent.copy(.11f) else Color.Transparent)
                        .semantics { selected=on }
                        .campClick { close(); jump(chapter.startPageIndex) }
                        .padding(horizontal=12.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically) {
                        if (on) Icon(Icons.Outlined.Bookmark,"正在读",Modifier.size(18.dp),accent)
                        else Box(Modifier.width(18.dp),contentAlignment=Alignment.Center) {
                            Box(Modifier.size(5.dp).background(ink.copy(.3f),CircleShape))
                        }
                        Word(chapter.title.ifBlank {bookTitle},16,if(on)accent else ink,
                            Modifier.weight(1f).padding(horizontal=9.dp),lines=3,bold=on)
                        Word("第 ${chapter.startPageIndex+1} 页",12,if(on)accent else ink.copy(.68f))
                    }
                }
            }
        }
    }
}
