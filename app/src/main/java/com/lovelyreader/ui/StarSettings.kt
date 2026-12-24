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

import com.lovelyreader.domain.AppTheme
import com.lovelyreader.update.*

@Composable
fun SettingsScreen(
    notes:List<String>, onBack:()->Unit, bottomBar:@Composable ()->Unit={},
    sourceStatus:Map<String,String> = emptyMap(), openFinder:(()->Unit)?=null,
    currentTheme:AppTheme=AppTheme.Warm,onThemeChanged:(AppTheme)->Unit={},
    updateMessage:String="", updateAvailable:UpdateManifest?=null, updateDownloadProgress:UpdateDownloadProgress?=null,
    onCheckUpdate:()->Unit={},onInstallUpdate:(UpdateManifest)->Unit={},
    updateHistory:List<UpdateHistoryEntry> = emptyList(),updateHistoryMessage:String="",
    onLoadUpdateHistory:()->Unit={},onExportBackup:()->Unit={},onImportBackup:()->Unit={},backupMessage:String=""
) {
    val context=LocalContext.current
    val version=remember(context){context.packageManager.getPackageInfo(context.packageName,0).versionName.orEmpty()}
    val active=isUpdateDownloadActive(updateDownloadProgress)
    var history by rememberSaveable {mutableStateOf(false)}
    var sources by rememberSaveable {mutableStateOf(false)}
    StarBars(true)
    LaunchedEffect(Unit){onLoadUpdateHistory()}
    Scaffold(bottomBar=bottomBar,containerColor=NightSky) {padding->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Box(Modifier.fillMaxWidth().height(114.dp)) {
                Horizon(Modifier.matchParentSize(),true)
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(NightSky.copy(.63f),Color.Transparent))))
                JournalHeader("营地设置",onBack,Cloud) {
                    Word("v$version",13,Cloud,Modifier.background(NightSky.copy(.65f),CircleShape)
                        .padding(horizontal=12.dp,vertical=6.dp))
                }
            }
            LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(start=16.dp,end=16.dp,top=16.dp,bottom=34.dp),
                verticalArrangement=Arrangement.spacedBy(14.dp)) {
                item {
                    Column(Modifier.fillMaxWidth().clip(CardForm)
                        .background(Brush.linearGradient(listOf(CampRaised,Color(0xFF234455)))).padding(16.dp),
                        verticalArrangement=Arrangement.spacedBy(11.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                            Icon(Icons.Outlined.Inventory2,null,tint=Gold)
                            Word("营地备份",19,Cloud,bold=true)
                        }
                        Word("保存书架、书签、想看和进度。导入前可预览，本机封面和影片标记仅留在此设备。",14,Cloud,lines=6)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                            Capsule("导入备份",Cloud.copy(.1f),Cloud,Icons.Outlined.FileOpen,Modifier.weight(1f),onImportBackup)
                            Capsule("导出备份",Gold,NightSky,Icons.Outlined.SaveAlt,Modifier.weight(1f),onExportBackup)
                        }
                        if(backupMessage.isNotBlank())Word(backupMessage,14,Gold,lines=6)
                    }
                }
                item {
                    SettingsGroup {
                        val preferences = LocalStars.current
                        val systemDisabled = !android.animation.ValueAnimator.areAnimatorsEnabled()
                        Row(Modifier.fillMaxWidth().clip(CardForm).semantics {
                            stateDescription = if (preferences.still) "已开启" else "已关闭"
                        }.campClick(role=Role.Switch,action=preferences::toggleMotion).padding(vertical=6.dp),
                            verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Word("减少动效",17,Cloud,bold=true)
                                Word(if(systemDisabled) "系统动画已关闭" else "减少换景、旋转和页面移动",13,Cloud.copy(.77f),lines=3)
                            }
                            Switch(checked=preferences.still,onCheckedChange=null,
                                colors=SwitchDefaults.colors(checkedTrackColor=Gold,checkedThumbColor=NightSky,
                                    uncheckedTrackColor=Cloud.copy(.1f),uncheckedThumbColor=Mist,uncheckedBorderColor=Cloud.copy(.46f)))
                        }
                        HorizontalDivider(color=Cloud.copy(.11f))
                        Word("阅读外观",18,Cloud,bold=true)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            listOf(Triple(AppTheme.Warm,"玫瑰晨曦",0xFFF2DFD3),Triple(AppTheme.PurpleMagenta,"紫红渐变",0xFFEACFEC),
                                Triple(AppTheme.MintCream,"薄荷奶绿",0xFFD7EAD8),Triple(AppTheme.SeaFog,"海雾清晨",0xFFD7E5F2))
                                .forEach { (theme,title,color) ->
                                    val chosen=theme==currentTheme
                                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).semantics{selected=chosen}
                                        .clickable{onThemeChanged(theme)}.padding(vertical=3.dp),
                                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)){
                                        Box(Modifier.size(45.dp).background(Color(color),CircleShape)
                                            .border(if(chosen)2.dp else .7.dp,if(chosen)Gold else Cloud.copy(.16f),CircleShape),
                                            contentAlignment=Alignment.Center) {
                                            if(chosen)Icon(Icons.Outlined.Check,"已选择",Modifier.size(20.dp),tint=Pine)
                                            else Word("文",16,Pine)
                                        }
                                        Word(title,12,if(chosen)Gold else Mist,lines=2,center=true,bold=chosen)
                                    }
                                }
                        }
                    }
                }
                item {
                    SettingsGroup {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Word("应用更新",18,Cloud,Modifier.weight(1f),bold=true)
                            if(!active) Capsule("检查更新",Gold,NightSky,Icons.Outlined.Refresh,action=onCheckUpdate)
                        }
                        if(updateMessage.isNotBlank()) Word(updateMessage,14,Mist,lines=5)
                        if(updateAvailable!=null) {
                            Word(highFidelityUserUpdateNotes(updateAvailable.notes),14,Cloud,lines=12)
                            if(!active) Capsule(highFidelityUpdateActionLabel(updateAvailable.versionName),Gold,NightSky,
                                Icons.Outlined.SystemUpdate,Modifier.fillMaxWidth()){onInstallUpdate(updateAvailable)}
                        }
                        updateDownloadProgress?.let { progress ->
                            Word(formatUpdateDownloadProgress(progress),14,Gold,lines=4)
                            val fraction=progress.fraction
                            if(active && fraction!=null) LinearProgressIndicator(progress={fraction},modifier=Modifier.fillMaxWidth(),color=Gold)
                            else if(active && !LocalStill.current) LinearProgressIndicator(Modifier.fillMaxWidth(),color=Gold)
                        }
                        HorizontalDivider(color=Cloud.copy(.1f))
                        SettingsDisclosure("版本记录",Icons.Outlined.History,history) {history=!history}
                        if(history) {
                            if(updateHistoryMessage.isNotBlank())Word(updateHistoryMessage,14,Mist,lines=4)
                            if(updateHistory.isEmpty() && updateHistoryMessage.isBlank()) Word("暂无版本记录",14,Mist)
                            updateHistory.forEach { entry ->
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                    Word("v${entry.versionName}",15,Gold,Modifier.weight(1f),bold=true)
                                    entry.publishedAt?.let{Word(it.take(10),12,Mist)}
                                }
                                Word(highFidelityUserUpdateNotes(entry.notes),14,Cloud,lines=Int.MAX_VALUE)
                            }
                        }
                        HorizontalDivider(color=Cloud.copy(.1f))
                        SettingsDisclosure("来源管理",Icons.Outlined.Layers,sources) {sources=!sources}
                        if(sources){
                            Word("找书时会自动尝试以下书源，单个站点不可用时仍会显示其他结果。",14,Mist,lines=4)
                            SourceRows(sourceStatus)
                            if (openFinder != null) Capsule("去找书",Gold,NightSky,Icons.Outlined.Search,Modifier.fillMaxWidth(),openFinder)
                        }
                    }
                }
                if(notes.isNotEmpty()) item {
                    SettingsGroup {
                        Word("小纸条",20,Gold,brush=true)
                        Word(remember { WarmPhrases.notes.random() },15,Cloud,lines=5)
                        notes.take(3).forEach { Word(it,14,Mist,lines=5) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().then(if(LocalStill.current) Modifier else Modifier.animateContentSize(tween(195,easing=CampEase)))
        .background(CampPanel,CardForm)
        .border(.8.dp,Cloud.copy(.11f),CardForm).padding(15.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
}

@Composable
private fun SettingsDisclosure(title:String,icon:ImageVector,open:Boolean,toggle:()->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).campClick(action=toggle),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Icon(icon,null,Modifier.size(20.dp),tint=Gold)
        Word(title,15,Cloud,Modifier.weight(1f),bold=true)
        val spin = animateFloatAsState(if(open) 180f else 0f,tween(if(LocalStill.current) 0 else 170),label="展开设置")
        Icon(Icons.Outlined.ExpandMore,if(open)"收起" else "展开",Modifier.graphicsLayer { rotationZ=spin.value },tint=Mist)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackupReview(busy: String?, plan: com.lovelyreader.data.BackupPlan?,
                         drama: com.lovelyreader.video.VideoLibraryTransfer?,
                         cancel: () -> Unit, confirm: () -> Unit) {
    val latestBusy by rememberUpdatedState(busy)
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || latestBusy == null })
    ModalBottomSheet(onDismissRequest = { if (busy == null) cancel() }, sheetState = sheet,
        containerColor = CampPanel, dragHandle = null) {
        SheetContrast(darkHeader=true,darkSheet=true)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (busy != null) {
                Word(busy, 18, Cloud, lines = 3)
                if (!LocalStill.current) LinearProgressIndicator(Modifier.fillMaxWidth(),color=Gold)
            } else if (plan != null) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Word("合并前确认",24,Cloud,Modifier.weight(1f),bold=true)
                    Orb(Icons.Outlined.Close,"取消合并",Cloud,cancel)
                }
                Row(Modifier.fillMaxWidth().clip(CardForm).background(CampRaised).padding(vertical=19.dp)) {
                    listOf("新书" to plan.newBooks, "新书签" to plan.newMarks, "离线正文" to plan.newFiles).forEach { (label,n) ->
                        Column(Modifier.weight(1f), horizontalAlignment=Alignment.CenterHorizontally) {
                            Word("+$n",23,Gold,bold=true)
                            Word(label,13,Cloud,lines=2)
                        }
                    }
                }
                Word("保留本机所有书籍、书签与正文。${if (plan.localPositionsKept>0) "有 ${plan.localPositionsKept} 处阅读进度不同，将保留本机位置。" else "已有阅读位置保持不变。"}",15,Cloud,lines=8)
                if (drama != null) Word("备份含 ${drama.watchlist.size} 部想看、${drama.recentViewing.size} 条观看记录和 ${drama.checkpoints.size} 个断点。同一集保留较新的记录。",14,Mist,lines=6)
                Capsule("确认合并",Gold,NightSky,Icons.Outlined.Check,Modifier.fillMaxWidth(),confirm)
                TextButton(onClick=cancel,modifier=Modifier.fillMaxWidth()){Word("取消",15,Cloud)}
            }
        }
    }
}
