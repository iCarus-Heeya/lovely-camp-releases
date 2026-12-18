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
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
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
        Image(painterResource(if (evening) R.drawable.star_camp else R.drawable.star_sun), null,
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
    Row(Modifier.fillMaxWidth().shadow(if(dark) 3.dp else 8.dp, CircleShape)
        .background(if (dark) Color(0xFF292530) else Color(0xFFFFFEF9), CircleShape)
        .border(if(active) 1.5.dp else .7.dp,accent.copy(if(active) .76f else .22f),CircleShape)
        .padding(start=if (leading==null) 18.dp else 4.dp, end=5.dp, top=5.dp,bottom=5.dp),
        verticalAlignment=Alignment.CenterVertically) {
        leading?.invoke()
        BasicTextField(value, change,
            modifier=Modifier.weight(1f).focusRequester(request).onFocusChanged {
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
        if(value.isNotEmpty()) IconButton(onClick=clear,modifier=Modifier.size(38.dp)) {
            Icon(Icons.Outlined.Close,"清空输入",Modifier.size(18.dp),tint=ink.copy(.66f))
        }
        IconButton(onClick=go,enabled=!pending,modifier=Modifier.size(44.dp).background(accent,CircleShape)) {
            if(pending) CircularProgressIndicator(Modifier.size(19.dp),strokeWidth=2.dp,color=if(dark) Cinema else Cloud)
            else Icon(Icons.Outlined.Search,if(dark)"开始找剧" else "开始搜索",tint=if(dark) Cinema else Cloud)
        }
    }
}

@Composable
internal fun Choice(label: String, selected: Boolean, dark: Boolean = false, modifier: Modifier = Modifier,
                    choose: () -> Unit) {
    val ink = if (dark) Gold else Jade
    val bg = if(selected) ink else if (dark) Cloud.copy(.085f) else Pine.copy(.062f)
    Box(modifier.heightIn(min=44.dp).selectableChoice(selected,choose),contentAlignment=Alignment.Center) {
        Word(label,14, if(selected) (if(dark) Cinema else Cloud) else (if(dark) Cloud else Pine),
            Modifier.background(bg,CircleShape).padding(horizontal=15.dp,vertical=7.dp),bold=selected)
    }
}

private fun Modifier.selectableChoice(isSelected: Boolean, choose: () -> Unit) =
    clip(CircleShape).semantics { selected = isSelected }.clickable(role=Role.RadioButton,onClick=choose)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecentTerms(terms:List<String>,dark:Boolean,submit:(String)->Unit,remove:()->Unit) {
    if(terms.isEmpty()) return
    val ink=if(dark) Cloud else Pine
    Column {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Word("最近搜索",18,ink,Modifier.weight(1f),bold=true)
            IconButton(onClick=remove,modifier=Modifier.size(44.dp)){
                Icon(Icons.Outlined.DeleteOutline,"清空搜索记录",Modifier.size(20.dp),tint=ink.copy(.68f))
            }
        }
        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            terms.take(8).forEach { term ->
                Box(Modifier.heightIn(min=42.dp).clickable {submit(term)},contentAlignment=Alignment.Center) {
                    Word(term,14,ink,Modifier.widthIn(max=186.dp).background(ink.copy(.074f),CircleShape)
                        .padding(horizontal=14.dp,vertical=6.dp))
                }
            }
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
        Box(Modifier.size(68.dp).background(accent.copy(.08f), CircleShape),contentAlignment=Alignment.Center) {
            if(busy) CircularProgressIndicator(Modifier.size(66.dp),color=accent,strokeWidth=2.dp)
            Icon(icon,null,Modifier.size(32.dp),tint=accent)
        }
        Word(heading,19,if(dark) Cloud else Pine,lines=3,bold=true,center=true)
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
