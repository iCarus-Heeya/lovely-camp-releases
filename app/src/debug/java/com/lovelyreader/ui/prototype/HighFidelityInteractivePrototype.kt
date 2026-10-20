package com.lovelyreader.ui.prototype

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lovelyreader.ui.BookCoverImage
import com.lovelyreader.ui.HighFidelityHeader
import com.lovelyreader.ui.HighFidelitySearchEntry
import com.lovelyreader.ui.InkWashBackground
import com.lovelyreader.ui.SoftPanel
import com.lovelyreader.ui.theme.appColors

/**
 * A local, deterministic interaction prototype used by the Debug build.
 * It intentionally shares the production paper shell and typography, while
 * keeping all content and transitions in-memory so visual review never needs
 * a network, a source site, or an installed update service.
 */
@Composable
internal fun HighFidelityInteractivePrototypeScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var state by remember { mutableStateOf(PrototypeUiState()) }
    fun dispatch(event: PrototypeEvent) {
        val next = reducePrototypeState(state, event)
        if (next.exitRequested) onClose() else state = next
    }

    BackHandler { dispatch(PrototypeEvent.Back) }

    when (state.route) {
        PrototypeRoute.Home, PrototypeRoute.DramaHome -> PrototypeHome(
            state = state,
            onEvent = ::dispatch,
            modifier = modifier
        )
        PrototypeRoute.BookSearch -> PrototypeBookSearch(state, ::dispatch, modifier)
        PrototypeRoute.BookDetail -> PrototypeBookDetail(state, ::dispatch, modifier)
        PrototypeRoute.Reader -> PrototypeReader(state, ::dispatch, modifier)
        PrototypeRoute.DramaSearch -> PrototypeDramaSearch(state, ::dispatch, modifier)
        PrototypeRoute.DramaDetail -> PrototypeDramaDetail(state, ::dispatch, modifier)
        PrototypeRoute.DramaPlayer -> PrototypeDramaPlayer(state, ::dispatch, modifier)
        PrototypeRoute.Update -> PrototypeUpdate(state, ::dispatch, modifier)
    }
}

@Composable
private fun PrototypeHome(
    state: PrototypeUiState,
    onEvent: (PrototypeEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val drama = state.mode == PrototypeMode.Drama
    PrototypePage(modifier = modifier, bottomBar = {
        PrototypeBottomBar(
            selected = state.route,
            onHome = { onEvent(PrototypeEvent.Navigate(if (drama) PrototypeRoute.DramaHome else PrototypeRoute.Home)) },
            onSearch = { onEvent(PrototypeEvent.Navigate(if (drama) PrototypeRoute.DramaSearch else PrototypeRoute.BookSearch)) },
            onReader = {
                onEvent(PrototypeEvent.Navigate(if (drama) PrototypeRoute.DramaPlayer else PrototypeRoute.Reader))
            },
            onUpdate = { onEvent(PrototypeEvent.Navigate(PrototypeRoute.Update)) }
        )
    }) {
        HighFidelityHeader(
            title = "小营地",
            trailing = {
                PrototypeModeSwitch(
                    selected = state.mode,
                    onSelected = { onEvent(PrototypeEvent.SelectMode(it)) }
                )
            }
        )
        Spacer(Modifier.height(8.dp))
        PrototypeSectionTitle(if (drama) "继续追剧" else "继续阅读")
        Spacer(Modifier.height(10.dp))
        if (drama) {
            val dramaItem = prototypeDramas.first()
            PrototypeDramaCard(dramaItem) { onEvent(PrototypeEvent.SelectDrama(dramaItem.id)) }
        } else {
            val book = prototypeBooks.first()
            PrototypeBookCard(book) { onEvent(PrototypeEvent.SelectBook(book.id)) }
        }
        Spacer(Modifier.height(16.dp))
        HighFidelitySearchEntry(
            onClick = {
                onEvent(PrototypeEvent.Navigate(if (drama) PrototypeRoute.DramaSearch else PrototypeRoute.BookSearch))
            },
            modifier = Modifier.height(56.dp)
        )
        Spacer(Modifier.height(14.dp))
        PrototypeActionCard(
            title = if (drama) "发现更多剧集" else "找一本想读的书",
            subtitle = if (drama) "按片名、地区和类型快速查找" else "搜索书名或作者，找到后即可开始阅读",
            icon = Icons.Outlined.Search,
            onClick = {
                onEvent(PrototypeEvent.Navigate(if (drama) PrototypeRoute.DramaSearch else PrototypeRoute.BookSearch))
            }
        )
        Spacer(Modifier.height(10.dp))
        PrototypeActionCard(
            title = "版本更新",
            subtitle = "查看版本状态与下载进度",
            icon = Icons.Outlined.Download,
            onClick = { onEvent(PrototypeEvent.Navigate(PrototypeRoute.Update)) }
        )
        Spacer(Modifier.height(12.dp))
        SoftPanel(innerPadding = 14.dp) {
            Text("今天也要留一点时间给自己", color = appColors().ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                if (drama) "从一集开始，把喜欢的故事慢慢看完。" else "从一页开始，把喜欢的故事慢慢读完。",
                color = appColors().cocoa.copy(alpha = .7f),
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun PrototypeBookSearch(
    state: PrototypeUiState,
    onEvent: (PrototypeEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    PrototypePage(modifier = modifier, bottomBar = {
        PrototypeBottomBar(
            selected = state.route,
            onHome = { onEvent(PrototypeEvent.Navigate(PrototypeRoute.Home)) },
            onSearch = {},
            onReader = { onEvent(PrototypeEvent.Navigate(PrototypeRoute.Reader)) },
            onUpdate = { onEvent(PrototypeEvent.Navigate(PrototypeRoute.Update)) }
        )
    }) {
        HighFidelityHeader(title = "找书", onBack = { onEvent(PrototypeEvent.Back) })
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            placeholder = { Text("输入书名或作者") },
            shape = RoundedCornerShape(18.dp)
        )
        Spacer(Modifier.height(16.dp))
        PrototypeSectionTitle("找到的书")
        Spacer(Modifier.height(10.dp))
        val filtered = prototypeBooks.filter {
            query.isBlank() || it.title.contains(query, true) || it.author.contains(query, true)
        }
        filtered.forEach { book: PrototypeBook ->
            PrototypeBookCard(book) { onEvent(PrototypeEvent.SelectBook(book.id)) }
            Spacer(Modifier.height(10.dp))
        }
        if (filtered.isEmpty()) {
            SoftPanel {
                Text("没有找到相关书籍", color = appColors().ink, fontWeight = FontWeight.SemiBold)
                Text("换个书名或作者试试。", color = appColors().cocoa.copy(alpha = .68f), fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun PrototypeBookDetail(
    state: PrototypeUiState,
    onEvent: (PrototypeEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val book = prototypeBooks.firstOrNull { it.id == state.selectedBookId } ?: prototypeBooks.first()
    PrototypePage(modifier = modifier) {
        HighFidelityHeader(title = "书籍详情", onBack = { onEvent(PrototypeEvent.Back) })
        SoftPanel(innerPadding = 14.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                BookCoverImage(
                    url = null,
                    title = book.title,
                    author = book.author,
                    modifier = Modifier.size(width = 104.dp, height = 148.dp),
                    showAuthor = false
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(book.title, color = appColors().ink, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                    Text(book.author, color = appColors().roseDust, fontSize = 14.sp)
                    PrototypeStatusChip("连载中")
                    Text("读到 ${book.progress}%", color = appColors().cocoa.copy(alpha = .7f), fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        SoftPanel {
            Text("简介", color = appColors().ink, fontWeight = FontWeight.SemiBold)
            Text(book.summary, color = appColors().cocoa.copy(alpha = .78f), fontSize = 14.sp, lineHeight = 23.sp)
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { onEvent(PrototypeEvent.Navigate(PrototypeRoute.Reader)) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = appColors().roseDust),
            shape = RoundedCornerShape(16.dp)
        ) { Text("继续阅读") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { onEvent(PrototypeEvent.Back) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) { Text("返回找书") }
    }
}

@Composable
private fun PrototypeReader(
    state: PrototypeUiState,
    onEvent: (PrototypeEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val book = prototypeBooks.firstOrNull { it.id == state.selectedBookId } ?: prototypeBooks.first()
    InkWashBackground(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp)) {
            HighFidelityHeader(title = book.title, onBack = { onEvent(PrototypeEvent.Back) })
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(Unit) { detectTapGestures { onEvent(PrototypeEvent.ToggleReaderChrome) } }
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text("第1286章 九龙归一", color = appColors().roseDust, fontSize = 14.sp)
                    Text(
                        "夜色落在窗棂上，远处的山脊像一笔未干的墨。少年抬头望向天际，听见风穿过松林，也听见命运在沉默里缓缓转身。",
                        color = appColors().ink,
                        fontSize = 18.sp,
                        lineHeight = 34.sp
                    )
                    Text(
                        "他没有急着回答，只把掌心的旧玉轻轻收好。前路很长，答案也许藏在下一页，藏在每一次不肯放弃的选择里。",
                        color = appColors().ink,
                        fontSize = 18.sp,
                        lineHeight = 34.sp
                    )
                    Text(
                        "“走吧。”他说。山风应声而起，吹散了檐下的灯影。",
                        color = appColors().ink,
                        fontSize = 18.sp,
                        lineHeight = 34.sp
                    )
                }
            }
            if (state.readerControlsVisible) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = appColors().warmWhite.copy(alpha = .97f),
                    border = BorderStroke(1.dp, appColors().lineColor),
                    shadowElevation = 5.dp
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.AutoStories, contentDescription = null, tint = appColors().roseDust)
                            Spacer(Modifier.width(8.dp))
                            Text("阅读设置", color = appColors().ink, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f))
                            Text("${state.readerProgress}%", color = appColors().roseDust, fontSize = 12.sp)
                        }
                        LinearProgressIndicator(
                            progress = { state.readerProgress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                            color = appColors().roseDust,
                            trackColor = appColors().almond.copy(alpha = .55f)
                        )
                        Text("再次点击正文可收起操作栏", color = appColors().cocoa.copy(alpha = .68f), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PrototypeDramaSearch(
    state: PrototypeUiState,
    onEvent: (PrototypeEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    PrototypePage(modifier = modifier, bottomBar = {
        PrototypeBottomBar(
            selected = state.route,
            onHome = { onEvent(PrototypeEvent.Navigate(PrototypeRoute.DramaHome)) },
            onSearch = {},
            onReader = { onEvent(PrototypeEvent.Navigate(PrototypeRoute.DramaPlayer)) },
            onUpdate = { onEvent(PrototypeEvent.Navigate(PrototypeRoute.Update)) }
        )
    }) {
        HighFidelityHeader(title = "找剧", onBack = { onEvent(PrototypeEvent.Back) })
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            placeholder = { Text("输入剧名") },
            shape = RoundedCornerShape(18.dp)
        )
        Spacer(Modifier.height(16.dp))
        PrototypeSectionTitle("剧集")
        Spacer(Modifier.height(10.dp))
        val filtered = prototypeDramas.filter { query.isBlank() || it.title.contains(query, true) }
        filtered.forEach { drama: PrototypeDrama ->
            PrototypeDramaCard(drama) { onEvent(PrototypeEvent.SelectDrama(drama.id)) }
            Spacer(Modifier.height(10.dp))
        }
        if (filtered.isEmpty()) {
            SoftPanel {
                Text("没有找到相关剧集", color = appColors().ink, fontWeight = FontWeight.SemiBold)
                Text("换个剧名试试。", color = appColors().cocoa.copy(alpha = .68f), fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun PrototypeDramaDetail(
    state: PrototypeUiState,
    onEvent: (PrototypeEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val drama = prototypeDramas.firstOrNull { it.id == state.selectedDramaId } ?: prototypeDramas.first()
    PrototypePage(modifier = modifier) {
        HighFidelityHeader(title = "剧集详情", onBack = { onEvent(PrototypeEvent.Back) })
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            PrototypePoster(drama.title, modifier = Modifier.size(width = 114.dp, height = 160.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(drama.title, color = appColors().ink, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                Text("${drama.year} · ${drama.region}", color = appColors().cocoa.copy(alpha = .7f), fontSize = 13.sp)
                Text(drama.genres, color = appColors().roseDust, fontSize = 13.sp)
                PrototypeStatusChip("共${drama.episodes.size}集")
            }
        }
        Spacer(Modifier.height(14.dp))
        SoftPanel {
            Text("简介", color = appColors().ink, fontWeight = FontWeight.SemiBold)
            Text(drama.summary, color = appColors().cocoa.copy(alpha = .78f), fontSize = 14.sp, lineHeight = 23.sp)
        }
        Spacer(Modifier.height(12.dp))
        PrototypeSectionTitle("选集")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            drama.episodes.take(6).forEach { episode ->
                PrototypePill(
                    episode.number.toString(),
                    selected = state.selectedEpisode == episode.number,
                    modifier = Modifier.clickable { onEvent(PrototypeEvent.SelectEpisode(episode.number)) }
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = { onEvent(PrototypeEvent.Navigate(PrototypeRoute.DramaPlayer)) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = appColors().roseDust),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("播放第${state.selectedEpisode}集")
        }
    }
}

@Composable
private fun PrototypeDramaPlayer(
    state: PrototypeUiState,
    onEvent: (PrototypeEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val drama = prototypeDramas.firstOrNull { it.id == state.selectedDramaId } ?: prototypeDramas.first()
    Column(modifier.fillMaxSize().background(Color(0xFF171516))) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onEvent(PrototypeEvent.Back) }) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = Color.White)
            }
            Text(
                "${drama.title} · 第${state.selectedEpisode}集",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
        }
        Box(
            modifier = Modifier.fillMaxWidth().height(226.dp).background(Color(0xFF252021)),
            contentAlignment = Alignment.Center
        ) {
            when (state.playbackState) {
                PrototypePlaybackState.Loading -> Text("正在准备播放…", color = Color.White.copy(alpha = .78f))
                PrototypePlaybackState.Ready -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        IconButton(onClick = { onEvent(PrototypeEvent.TogglePlayback) }) {
                            Icon(
                                Icons.Outlined.PlayArrow,
                                contentDescription = if (state.isPlaying) "暂停" else "播放",
                                tint = Color.White,
                                modifier = Modifier.size(50.dp)
                            )
                        }
                        Text(if (state.isPlaying) "正在播放" else "点击播放", color = Color.White.copy(alpha = .82f), fontSize = 13.sp)
                    }
                }
                PrototypePlaybackState.Error -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("播放器暂时没有响应", color = Color.White.copy(alpha = .86f))
                    OutlinedButton(onClick = { onEvent(PrototypeEvent.RetryPlayback) }) { Text("重新加载") }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("片源", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text("当前片源 · 手机播放", color = Color.White.copy(alpha = .66f), fontSize = 13.sp)
            Button(
                onClick = { onEvent(PrototypeEvent.FailPlayback) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8E5F5A)),
                shape = RoundedCornerShape(14.dp)
            ) { Text("模拟加载失败") }
            Text("快速换集", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                drama.episodes.take(8).forEach { episode ->
                    PrototypePill(
                        episode.number.toString(),
                        selected = episode.number == state.selectedEpisode,
                        modifier = Modifier.clickable { onEvent(PrototypeEvent.SelectEpisode(episode.number)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PrototypeUpdate(
    state: PrototypeUiState,
    onEvent: (PrototypeEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    PrototypePage(modifier = modifier) {
        HighFidelityHeader(title = "版本更新", onBack = { onEvent(PrototypeEvent.Back) })
        SoftPanel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("当前版本 0.9.40", color = appColors().cocoa.copy(alpha = .68f), fontSize = 13.sp)
                    Text("小营地", color = appColors().ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                }
                PrototypeStatusChip("稳定")
            }
        }
        Spacer(Modifier.height(12.dp))
        SoftPanel {
            Text("新版本 ${prototypeUpdateManifest.versionName}", color = appColors().ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(prototypeUpdateManifest.notes, color = appColors().cocoa.copy(alpha = .72f), fontSize = 14.sp, lineHeight = 22.sp)
            Text("安装包约 ${prototypeUpdateManifest.sizeMb} MB", color = appColors().cocoa.copy(alpha = .62f), fontSize = 13.sp)
            when (state.updateState) {
                PrototypeUpdateState.Idle -> PrototypePrimaryButton("检查更新", Icons.Outlined.Refresh) { onEvent(PrototypeEvent.StartUpdateCheck) }
                PrototypeUpdateState.Checking -> {
                    Text("正在检查…", color = appColors().roseDust, fontSize = 14.sp)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = appColors().roseDust, trackColor = appColors().almond.copy(alpha = .55f))
                    OutlinedButton(onClick = { onEvent(PrototypeEvent.UpdateCheckAvailable) }) { Text("查看新版本") }
                }
                PrototypeUpdateState.Available -> PrototypePrimaryButton("开始下载", Icons.Outlined.Download) { onEvent(PrototypeEvent.StartUpdateDownload) }
                PrototypeUpdateState.Downloading -> {
                    Text("正在下载 ${state.updateProgress}%", color = appColors().roseDust, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    LinearProgressIndicator(
                        progress = { state.updateProgress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = appColors().roseDust,
                        trackColor = appColors().almond.copy(alpha = .55f)
                    )
                    Text("${state.updateSpeedKbps} KB/s", color = appColors().cocoa.copy(alpha = .68f), fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onEvent(PrototypeEvent.UpdateProgress((state.updateProgress + 25).coerceAtMost(100))) }) { Text("继续下载") }
                        OutlinedButton(onClick = { onEvent(PrototypeEvent.UpdateFailed) }) { Text("暂停") }
                    }
                    if (state.updateProgress >= 100) {
                        Button(onClick = { onEvent(PrototypeEvent.CompleteUpdate) }, colors = ButtonDefaults.buttonColors(containerColor = appColors().roseDust)) { Text("完成安装") }
                    }
                }
                PrototypeUpdateState.Installed -> {
                    PrototypeStatusChip("已安装", appColors().sage)
                    Text("应用已更新到 ${prototypeUpdateManifest.versionName}", color = appColors().cocoa.copy(alpha = .72f), fontSize = 13.sp)
                    OutlinedButton(onClick = { onEvent(PrototypeEvent.StartUpdateCheck) }) { Text("重新检查") }
                }
                PrototypeUpdateState.Error -> {
                    Text("更新没有完成，可以稍后重试。", color = appColors().roseDust, fontSize = 13.sp)
                    PrototypePrimaryButton("重试检查", Icons.Outlined.Refresh) { onEvent(PrototypeEvent.RetryUpdate) }
                }
            }
        }
    }
}

@Composable
private fun PrototypePage(
    modifier: Modifier = Modifier,
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    InkWashBackground(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
                content = content
            )
            bottomBar?.invoke()
        }
    }
}

@Composable
private fun PrototypeBookCard(book: PrototypeBook, onClick: () -> Unit) {
    SoftPanel(modifier = Modifier.clickable(onClick = onClick), innerPadding = 10.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            BookCoverImage(
                url = null,
                title = book.title,
                author = book.author,
                modifier = Modifier.size(width = 86.dp, height = 118.dp),
                showAuthor = false
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(book.title, color = appColors().ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(book.author, color = appColors().roseDust, fontSize = 13.sp)
                Text(book.latestChapter, color = appColors().cocoa.copy(alpha = .65f), fontSize = 12.sp)
                LinearProgressIndicator(
                    progress = { book.progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    color = appColors().roseDust,
                    trackColor = appColors().almond.copy(alpha = .52f)
                )
                Text("阅读进度 ${book.progress}%", color = appColors().cocoa.copy(alpha = .65f), fontSize = 12.sp)
            }
            Icon(Icons.Outlined.ArrowForward, contentDescription = null, tint = appColors().roseDust)
        }
    }
}

@Composable
private fun PrototypeDramaCard(drama: PrototypeDrama, onClick: () -> Unit) {
    SoftPanel(modifier = Modifier.clickable(onClick = onClick), innerPadding = 10.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PrototypePoster(drama.title, modifier = Modifier.size(width = 86.dp, height = 118.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(drama.title, color = appColors().ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${drama.year} · ${drama.region}", color = appColors().cocoa.copy(alpha = .7f), fontSize = 13.sp)
                Text(drama.genres, color = appColors().roseDust, fontSize = 13.sp)
                Text("共${drama.episodes.size}集 · 点击查看详情", color = appColors().cocoa.copy(alpha = .65f), fontSize = 12.sp)
            }
            Icon(Icons.Outlined.ArrowForward, contentDescription = null, tint = appColors().roseDust)
        }
    }
}

@Composable
private fun PrototypePrimaryButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = appColors().roseDust),
        shape = RoundedCornerShape(16.dp)
    ) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(7.dp))
        Text(text)
    }
}
