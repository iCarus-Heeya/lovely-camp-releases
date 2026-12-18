package com.lovelyreader.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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

@Composable
internal fun FindPassage(pages:List<String>, active:String, dismiss:()->Unit, jump:(Int,String)->Unit) {
    var input by remember {mutableStateOf(active)}
    val match=input.trim()
    val hits by produceState<List<Int>?>(null, match,pages) {
        value=null
        if(match.isNotEmpty()) {
            delay(140)
            value=withContext(Dispatchers.Default) {
                pages.indices.asSequence().filter {pages[it].contains(match,ignoreCase=true)}.take(60).toList()
            }
        }
    }
    AlertDialog(onDismissRequest=dismiss,containerColor=Rice,
        title={Word("查找原文",21,Pine)},confirmButton={TextButton(onClick=dismiss){Text("关闭")}},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                OutlinedTextField(value=input,onValueChange={input=it.take(100)},label={Text("输入正文中的一句话")},singleLine=true)
                if(match.isNotEmpty()) {
                    val result=hits
                    Word(when {
                        result==null->"正在查找…"
                        result.isEmpty()->"没有找到这句话"
                        result.size==60->"先显示前 60 页匹配结果"
                        else->"匹配 ${result.size} 页"
                    },13,Jade)
                    LazyColumn(Modifier.heightIn(max=315.dp)){
                        items(result.orEmpty()){i->
                            val start=pages[i].indexOf(match,ignoreCase=true)
                            Column(Modifier.fillMaxWidth().clickable{jump(i,match)}.padding(vertical=10.dp)) {
                                Word("第 ${i+1} 页",12,Jade)
                                Text(pageHighlights(pages[i].drop((start-14).coerceAtLeast(0)).take(130),match),
                                    fontSize=15.sp,lineHeight=22.sp,color=Pine,maxLines=3,overflow=TextOverflow.Ellipsis)
                            }
                            HorizontalDivider(color=Pine.copy(.12f))
                        }
                    }
                }
            }
        })
}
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
