package com.lovelyreader.ui.prototype

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lovelyreader.ui.theme.appColors
import com.lovelyreader.ui.SoftPanel

@Composable
internal fun PrototypeModeSwitch(
    selected: PrototypeMode,
    onSelected: (PrototypeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.height(34.dp),
        shape = RoundedCornerShape(17.dp),
        color = appColors().warmWhite.copy(alpha = .72f),
        border = androidx.compose.foundation.BorderStroke(1.dp, appColors().lineColor)
    ) {
        Row(modifier = Modifier.padding(2.dp)) {
            listOf(PrototypeMode.Bookshelf to "小书架", PrototypeMode.Drama to "追剧").forEach { (mode, label) ->
                val active = mode == selected
                Box(
                    modifier = Modifier
                        .width(66.dp)
                        .fillMaxHeight()
                        .background(
                            if (active) appColors().roseDust else Color.Transparent,
                            RoundedCornerShape(15.dp)
                        )
                        .clickable { onSelected(mode) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = if (active) Color.White else appColors().roseDust,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
internal fun PrototypeBottomBar(
    selected: PrototypeRoute,
    onHome: () -> Unit,
    onSearch: () -> Unit,
    onReader: () -> Unit,
    onUpdate: () -> Unit
) {
    val tabs = listOf(
        Triple("书架", Icons.Outlined.Book, onHome),
        Triple("找书", Icons.Outlined.Search, onSearch),
        Triple("阅读", Icons.Outlined.AutoStories, onReader),
        Triple("更新", Icons.Outlined.Download, onUpdate)
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = appColors().cream.copy(alpha = .97f),
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(68.dp).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { (label, icon, action) ->
                val active = when (label) {
                    "书架" -> selected == PrototypeRoute.Home || selected == PrototypeRoute.DramaHome
                    "找书" -> selected == PrototypeRoute.BookSearch || selected == PrototypeRoute.DramaSearch
                    "阅读" -> selected == PrototypeRoute.Reader || selected == PrototypeRoute.DramaPlayer
                    else -> selected == PrototypeRoute.Update
                }
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight().clickable(onClick = action),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (active) appColors().roseDust else appColors().cocoa.copy(alpha = .55f),
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        label,
                        color = if (active) appColors().roseDust else appColors().cocoa.copy(alpha = .55f),
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
internal fun PrototypePoster(title: String, modifier: Modifier = Modifier, dark: Boolean = false) {
    val colors = appColors()
    val gradient = if (dark) {
        Brush.linearGradient(listOf(Color(0xFF2B2527), Color(0xFF8D4D45)))
    } else {
        Brush.linearGradient(listOf(colors.dawnPink, colors.roseDust))
    }
    Box(
        modifier = modifier
            .background(gradient, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(74.dp)
                .background(Color.White.copy(alpha = .12f), CircleShape)
        )
        Text(
            title,
            color = Color.White.copy(alpha = .94f),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(10.dp),
            maxLines = 3
        )
    }
}

@Composable
internal fun PrototypePill(text: String, modifier: Modifier = Modifier, selected: Boolean = false) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) appColors().roseDust else appColors().porcelain,
        border = androidx.compose.foundation.BorderStroke(1.dp, appColors().lineColor)
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            color = if (selected) Color.White else appColors().cocoa,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
internal fun PrototypeSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp),
        color = appColors().ink,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
internal fun PrototypeStatusChip(text: String, color: Color? = null) {
    val resolvedColor = color ?: appColors().roseDust
    Surface(shape = RoundedCornerShape(10.dp), color = resolvedColor.copy(alpha = .12f)) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            color = resolvedColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
internal fun PrototypeActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    SoftPanel(modifier = Modifier.clickable(onClick = onClick), innerPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = CircleShape, color = appColors().porcelain, modifier = Modifier.size(44.dp)) {
                Icon(icon, contentDescription = null, tint = appColors().roseDust, modifier = Modifier.padding(10.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = appColors().ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(subtitle, color = appColors().cocoa.copy(alpha = .68f), fontSize = 13.sp)
            }
            Text("›", color = appColors().roseDust, fontSize = 26.sp)
        }
    }
}
