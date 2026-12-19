package com.lovelyreader.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lovelyreader.R
import kotlinx.coroutines.launch
import kotlin.math.*


internal val Moss = Color(0xFF516B62)
internal val Wine = Color(0xFF211D28)
internal val Silk = Color(0xFFF4EFE2)

@Composable
internal fun JournalHeader(
    title: String, back: () -> Unit, ink: Color = Pine,
    modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}
) {
    Row(modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=12.dp),
        verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        IconButton(onClick=back, modifier=Modifier.size(44.dp).background(ink.copy(.09f), CircleShape)) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回", tint=ink, modifier=Modifier.size(22.dp))
        }
        Word(title,24,ink,Modifier.weight(1f),brush=true)
        actions()
    }
}

@Composable
internal fun Horizon(modifier: Modifier, evening: Boolean = false) {
    Box(modifier.clipToBounds()) {
        SceneryImage(if (evening) R.drawable.star_camp else R.drawable.star_sun,
            modifier=Modifier.matchParentSize(),contentScale=ContentScale.Crop,
            alignment=BiasAlignment(0f,if(evening) .03f else .25f))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to NightSky.copy(.64f),.46f to NightSky.copy(.01f),.84f to NightSky.copy(.07f),
            1f to NightSky.copy(.4f))))
    }
}

@Composable
internal fun ExploreField(
    value: String, change: (String) -> Unit, hint: String, submit: () -> Unit, clear: () -> Unit,
    dark: Boolean = false, pending: Boolean = false, leading: (@Composable () -> Unit)? = null,
    focused: (Boolean) -> Unit = {}
) {
    val ink=if(dark) Cloud else Pine
    val accent=if(dark) Gold else Jade
    val manager=LocalFocusManager.current
    val request=remember { FocusRequester() }
    var active by remember { mutableStateOf(false) }
    val go = {
        if (value.isNotBlank() && !pending) {
            manager.clearFocus()
            submit()
        } else if (!pending) request.requestFocus()
        Unit
    }
    val still = LocalStill.current
    val ring = animateFloatAsState(if (active) 1f else 0f, tween(if(still) 0 else 175),label="搜索焦点")
    Row(Modifier.fillMaxWidth().shadow(if(dark) 3.dp else 8.dp, CircleShape)
        .background(if (dark) Color(0xFF292530) else Color(0xFFFFFEF9), CircleShape)
        .drawWithContent {
            drawContent()
            val edge = (.8f + ring.value).dp.toPx()
            val r = size.height / 2f
            drawRoundRect(accent.copy(.24f + .58f*ring.value), Offset(edge/2,edge/2),
                Size(size.width-edge,size.height-edge), CornerRadius(r,r), style=Stroke(edge))
        }
        .padding(start=if (leading==null) 18.dp else 4.dp, end=5.dp, top=5.dp,bottom=5.dp),
        verticalAlignment=Alignment.CenterVertically) {
        leading?.invoke()
        BasicTextField(value, change,
            // Consume both halves before focus moves to the first toolbar button.
            // IME search still uses KeyboardActions below.
            modifier=Modifier.weight(1f).focusRequester(request).onPreviewKeyEvent { event ->
                if (event.key == Key.Enter || event.key == Key.NumPadEnter) {
                    if (event.type == KeyEventType.KeyUp) go()
                    true
                } else false
            }.onFocusChanged {
                active=it.isFocused
                focused(it.isFocused)
            }.semantics {contentDescription=hint},
            singleLine=true, keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
            keyboardActions=KeyboardActions(onSearch={go()}),
            cursorBrush=SolidColor(accent), textStyle=MaterialTheme.typography.bodyLarge.copy(color=ink,fontSize=16.sp),
            decorationBox={ inner ->
                Box(Modifier.fillMaxWidth().heightIn(min=42.dp).padding(horizontal=4.dp),contentAlignment=Alignment.CenterStart) {
                    if(value.isEmpty()) Word(hint,14,ink.copy(.57f))
                    inner()
                }
            })
        if(value.isNotEmpty()) IconButton(onClick=clear,modifier=Modifier.size(44.dp)) {
            Icon(Icons.Outlined.Close,"清空输入",Modifier.size(18.dp),tint=ink.copy(.66f))
        }
        IconButton(onClick=go,enabled=!pending,modifier=Modifier.size(44.dp).background(accent,CircleShape)) {
            if(pending && !still) CircularProgressIndicator(Modifier.size(19.dp).semantics { contentDescription="正在搜索" },strokeWidth=2.dp,color=if(dark) Cinema else Cloud)
            else if(pending) Icon(Icons.Outlined.HourglassTop,"正在搜索",tint=if(dark) Cinema else Cloud)
            else Icon(Icons.Outlined.Search,if(dark)"开始找剧" else "开始搜索",tint=if(dark) Cinema else Cloud)
        }
    }
}

@Composable
internal fun Choice(label: String, selected: Boolean, dark: Boolean = false, modifier: Modifier = Modifier,
                    choose: () -> Unit) {
    val ink = if (dark) Gold else Jade
    val duration=if(LocalStill.current) 0 else 155
    val bg by animateColorAsState(if(selected) ink else if (dark) Cloud.copy(.085f) else Pine.copy(.062f),tween(duration),label="筛选底色")
    val fg by animateColorAsState(if(selected) (if(dark) Cinema else Cloud) else (if(dark) Cloud else Pine),
        tween(duration),label="筛选文字")
    Box(modifier.heightIn(min=48.dp).selectableChoice(selected,choose),contentAlignment=Alignment.Center) {
        Word(label,14,fg,
            Modifier.background(bg,CircleShape).padding(horizontal=15.dp,vertical=7.dp),bold=selected)
    }
}

private fun Modifier.selectableChoice(isSelected: Boolean, choose: () -> Unit) =
    clip(CircleShape).semantics { selected = isSelected }.campClick(role=Role.RadioButton,action=choose)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecentTerms(terms:List<String>,dark:Boolean,submit:(String)->Unit,remove:()->Unit) {
    if(terms.isEmpty()) return
    var confirming by remember { mutableStateOf(false) }
    val ink=if(dark) Cloud else Pine
    if (confirming) CampSheet("清空搜索记录",dark,{confirming=false}) {
        Word(if (dark) "只清空搜剧记录，想看和观看进度都会保留。" else "只清空找书记录，书架和阅读进度都会保留。",
            15,ink,lines=4)
        Capsule("确认清空",if(dark) Gold else Jade,if(dark) Cinema else Cloud,modifier=Modifier.fillMaxWidth()) {
            confirming=false
            remove()
        }
    }
    Column {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Word("最近搜索",18,ink,Modifier.weight(1f),bold=true)
            IconButton(onClick={confirming=true},modifier=Modifier.size(48.dp)){
                Icon(Icons.Outlined.DeleteOutline,"清空搜索记录",Modifier.size(20.dp),tint=ink.copy(.68f))
            }
        }
        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            terms.take(8).forEach { term ->
                Box(Modifier.heightIn(min=48.dp).campClick {submit(term)},contentAlignment=Alignment.Center) {
                    Word(term,14,ink,Modifier.widthIn(max=186.dp).background(ink.copy(.074f),CircleShape)
                        .padding(horizontal=14.dp,vertical=6.dp))
                }
            }
        }
    }
}

/** Decorative, independent of real results. Network completion controls the lifetime. */
@Composable
internal fun DiscoveryArt(film:Boolean, modifier:Modifier=Modifier, animated:Boolean=true) {
    val still=LocalStill.current || !animated
    val phase=if(still) null else rememberInfiniteTransition(label="发现").animateFloat(0f,1f,
        infiniteRepeatable(tween(2800,easing=LinearEasing)),label="翻页与放映")
    Canvas(modifier.widthIn(max=300.dp).fillMaxWidth().aspectRatio(2.35f)) {
        val unit=size.width/240f
        fun p(x:Float,y:Float)=Offset(x*unit,y*unit)
        val t=phase?.value ?: .37f
        val ink=if(film) Gold else Jade
        val tone=if(film) Wine else Rice
        val haze=if(film) Color(0xFFF3A978) else Color(0xFFEDB365)
        drawCircle(Brush.radialGradient(listOf(haze.copy(.23f),Color.Transparent),center,unit*54),unit*54)
        repeat(18){ i ->
            val x=34f+(i*53%179)
            val y=17f+(i*71%64)
            val flicker=.5f+.4f*sin(t*2*PI.toFloat()+i)
            drawCircle(ink.copy(flicker),unit*(if(i%4==1)1f else .55f),p(x,y))
        }
        drawLine(ink.copy(.28f),p(44f,84f),p(193f,84f),unit*.65f)
        if(film) {
            val beam=Path().apply {
                moveTo(131*unit,51*unit)
                lineTo(203*unit,22*unit)
                lineTo(203*unit,91*unit)
                lineTo(131*unit,65*unit)
                close()
            }
            drawPath(beam,Brush.horizontalGradient(listOf(Gold.copy(.55f),Color.Transparent),130*unit,204*unit))
            drawRoundRect(ink,p(75f,41f),Size(unit*57,unit*35),CornerRadius(5*unit))
            for(x in listOf(85f,121f)) {
                val hub=p(x,29f)
                drawCircle(tone,19*unit,hub)
                drawCircle(ink,17*unit,hub,style=Stroke(unit*2))
                repeat(6) { i ->
                    val a=2*PI.toFloat()*(t+i/6f)
                    drawCircle(ink,3.35f*unit,hub+p(cos(a)*10f,sin(a)*10f))
                }
                drawCircle(ink,2*unit,hub)
                drawLine(ink,p(x,73f),p(x,84f),3*unit)
            }
            drawRoundRect(tone,p(84f,54f),Size(unit*22,unit*13),CornerRadius(2*unit))
            drawCircle(haze,3*unit,p(120f,59f))
            drawRect(ink,p(136f,49f),Size(unit*6,unit*19))
        } else {
            drawCircle(Brush.verticalGradient(listOf(Brass,Gold),15*unit,64*unit),unit*24,p(120f,42f))
            repeat(3){i ->
                val path=Path().apply {
                    moveTo(27*unit,(67+i*5)*unit)
                    cubicTo(65*unit,(35+i*5)*unit,85*unit,(85-i*6)*unit,134*unit,(56+i*4)*unit)
                    cubicTo(174*unit,(30+i*6)*unit,180*unit,(71+i*3)*unit,211*unit,(56+i*5)*unit)
                }
                drawPath(path,ink.copy(.29f),style=Stroke(unit*.65f))
            }
            fun leaf(side:Float, lift:Float, color:Color, lower:Float) {
                val edge=120f+side*49
                val path=Path().apply {
                    moveTo(120*unit,(84+lower)*unit)
                    quadraticTo((120+side*16)*unit,(72+lower-lift)*unit,edge*unit,(76+lower-lift)*unit)
                    lineTo(edge*unit,(42+lower-lift)*unit)
                    quadraticTo((120+side*16)*unit,(37+lower-lift)*unit,120*unit,(50+lower)*unit)
                    close()
                }
                drawPath(path,color)
                drawPath(path,ink,style=Stroke(1.3f*unit))
            }
            for(sign in listOf(-1f,1f)) {
                leaf(sign,0f,ink,4f)
                leaf(sign,0f,tone,0f)
                repeat(3){i -> drawLine(ink.copy(.45f),p(120+sign*10,52+i*6f),p(120+sign*40,48+i*6f),unit) }
            }
            val flip=(t*2f)%1f
            leaf(cos(PI.toFloat()*flip),sin(PI.toFloat()*flip)*26f,Color(0xFFFCF7E8),0f)
        }
    }
}

@Composable
internal fun ExploreNotice(
    heading: String, message: String, action: String = "", dark: Boolean = false, busy: Boolean = false,
    icon: ImageVector = Icons.Outlined.Explore, click: () -> Unit = {}
) {
    val accent = if(dark) Gold else Jade
    Column(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=22.dp),
        horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.spacedBy(8.dp)) {
        if (busy) DiscoveryArt(dark)
        else Box(Modifier.size(68.dp).background(accent.copy(.08f), CircleShape),contentAlignment=Alignment.Center) {
            Icon(icon,null,Modifier.size(32.dp),tint=accent)
        }
        Word(heading,19,if(dark) Cloud else Pine,Modifier.semantics { liveRegion=LiveRegionMode.Polite },lines=3,bold=true,center=true)
        if(message.isNotBlank()) Text(message, color=if(dark) Mist else Moss,fontSize=14.sp,
            lineHeight=22.sp,textAlign=TextAlign.Center)
        if(action.isNotBlank()) Capsule(action,accent,if(dark) Cinema else Cloud,action=click)
    }
}

@Composable
internal fun TheaterBackdrop(modifier:Modifier=Modifier,content:@Composable BoxScope.()->Unit) {
    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF211B27),Cinema,Cinema)))) {
        Canvas(Modifier.fillMaxWidth().height(260.dp)) {
            val c=Offset(size.width*.85f,0f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFF6F4638).copy(.44f), Color.Transparent),c,size.width*.86f),size.width*.86f,c)
            repeat(23){ i->
                val x=(i*73%97)/97f
                val y=(i*137%83)/83f
                drawCircle(Gold.copy(.09f+.11f*x),.9.dp.toPx(),Offset(size.width*x,size.height*y))
            }
        }
        content()
    }
}

/** A Material sheet has a separate window. Match its transparent status area
 * to the surface behind it, independently of the phone's system theme. */
@Composable
internal fun SheetContrast(darkHeader:Boolean,darkSheet:Boolean) {
    val view=LocalView.current
    LaunchedEffect(view,darkHeader,darkSheet) {
        val dialog=(view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        if (android.os.Build.VERSION.SDK_INT>=30) {
            val status=android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            val nav=android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            val flags=(if(darkHeader) 0 else status) or (if(darkSheet) 0 else nav)
            view.windowInsetsController?.setSystemBarsAppearance(flags,status or nav)
        } else if (dialog!=null) {
            val controller=androidx.core.view.WindowCompat.getInsetsController(dialog,dialog.decorView)
            controller.isAppearanceLightStatusBars=!darkHeader
            controller.isAppearanceLightNavigationBars=!darkSheet
        }
    }
}
