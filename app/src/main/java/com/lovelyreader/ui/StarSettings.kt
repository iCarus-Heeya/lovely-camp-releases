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
    Scaffold(bottomBar=bottomBar,containerColor=Rice) {padding->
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
                        .background(Brush.linearGradient(listOf(Pine,Jade))).padding(16.dp),
                        verticalArrangement=Arrangement.spacedBy(11.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                            Icon(Icons.Outlined.Inventory2,null,tint=Gold)
                            Word("营地备份",19,Cloud,bold=true)
                        }
                        Word("保存书架、书签、想看清单和阅读、观看进度。",14,Cloud,lines=3)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                            Capsule("导入备份",Cloud.copy(.1f),Cloud,Icons.Outlined.FileOpen,Modifier.weight(1f),onImportBackup)
                            Capsule("导出备份",Gold,Pine,Icons.Outlined.SaveAlt,Modifier.weight(1f),onExportBackup)
                        }
                        if(backupMessage.isNotBlank())Word(backupMessage,14,Gold,lines=6)
                    }
                }
                item {
                    SettingsGroup {
                        Word("阅读外观",18,Pine,bold=true)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            listOf(Triple(AppTheme.Warm,"玫瑰晨曦",0xFFF2DFD3),Triple(AppTheme.PurpleMagenta,"紫红渐变",0xFFEACFEC),
                                Triple(AppTheme.MintCream,"薄荷奶绿",0xFFD7EAD8),Triple(AppTheme.SeaFog,"海雾清晨",0xFFD7E5F2))
                                .forEach { (theme,title,color) ->
                                    val chosen=theme==currentTheme
                                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).semantics{selected=chosen}
                                        .clickable{onThemeChanged(theme)}.padding(vertical=3.dp),
                                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)){
                                        Box(Modifier.size(45.dp).background(Color(color),CircleShape)
                                            .border(if(chosen)2.dp else .7.dp,if(chosen)Jade else Pine.copy(.16f),CircleShape),
                                            contentAlignment=Alignment.Center) {
                                            if(chosen)Icon(Icons.Outlined.Check,"已选择",Modifier.size(20.dp),tint=Jade)
                                            else Word("文",16,Pine)
                                        }
                                        Word(title,12,if(chosen)Jade else Moss,lines=2,center=true,bold=chosen)
                                    }
                                }
                        }
                    }
                }
                item {
                    SettingsGroup {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Word("应用更新",18,Pine,Modifier.weight(1f),bold=true)
                            if(!active) Capsule("检查更新",Jade,Cloud,Icons.Outlined.Refresh,action=onCheckUpdate)
                        }
                        if(updateMessage.isNotBlank()) Word(updateMessage,14,Moss,lines=5)
                        if(updateAvailable!=null) {
                            Word(highFidelityUserUpdateNotes(updateAvailable.notes),14,Pine,lines=12)
                            if(!active) Capsule(highFidelityUpdateActionLabel(updateAvailable.versionName),Pine,Cloud,
                                Icons.Outlined.SystemUpdate,Modifier.fillMaxWidth()){onInstallUpdate(updateAvailable)}
                        }
                        updateDownloadProgress?.let { progress ->
                            Word(formatUpdateDownloadProgress(progress),14,Jade,lines=4)
                            val fraction=progress.fraction
                            if(active && fraction!=null) LinearProgressIndicator(progress={fraction},modifier=Modifier.fillMaxWidth(),color=Jade)
                            else if(active) LinearProgressIndicator(Modifier.fillMaxWidth(),color=Jade)
                        }
                        HorizontalDivider(color=Pine.copy(.1f))
                        SettingsDisclosure("版本记录",Icons.Outlined.History,history) {history=!history}
                        if(history) {
                            if(updateHistoryMessage.isNotBlank())Word(updateHistoryMessage,14,Moss,lines=4)
                            if(updateHistory.isEmpty() && updateHistoryMessage.isBlank()) Word("暂无版本记录",14,Moss)
                            updateHistory.forEach { entry ->
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                    Word("v${entry.versionName}",15,Jade,Modifier.weight(1f),bold=true)
                                    entry.publishedAt?.let{Word(it.take(10),12,Moss)}
                                }
                                Word(highFidelityUserUpdateNotes(entry.notes),14,Pine,lines=Int.MAX_VALUE)
                            }
                        }
                        HorizontalDivider(color=Pine.copy(.1f))
                        SettingsDisclosure("来源管理",Icons.Outlined.Layers,sources) {sources=!sources}
                        if(sources){
                            Word("找书时会自动尝试以下书源，单个站点不可用时仍会显示其他结果。",14,Moss,lines=4)
                            Word(bookSourceNames.values.joinToString("  ·  "),14,Jade,lines=5)
                        }
                    }
                }
                if(notes.isNotEmpty()) item {
                    SettingsGroup {
                        Word("小纸条",20,Jade,brush=true)
                        Word(remember { WarmPhrases.notes.random() },15,Pine,lines=5)
                        notes.take(3).forEach { Word(it,14,Moss,lines=5) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().background(Color.White.copy(.72f),CardForm)
        .border(.8.dp,Pine.copy(.11f),CardForm).padding(15.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
}

@Composable
private fun SettingsDisclosure(title:String,icon:ImageVector,open:Boolean,toggle:()->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=44.dp).clickable(onClick=toggle),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Icon(icon,null,Modifier.size(20.dp),tint=Jade)
        Word(title,15,Pine,Modifier.weight(1f),bold=true)
        Icon(if(open)Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,if(open)"收起" else "展开",tint=Moss)
    }
}
