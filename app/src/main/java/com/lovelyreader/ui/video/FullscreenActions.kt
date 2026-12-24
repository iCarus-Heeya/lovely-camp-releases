package com.lovelyreader.ui.video

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.lovelyreader.ui.Gold
import com.lovelyreader.ui.NightSky
import com.lovelyreader.ui.Word
import com.lovelyreader.ui.campClick

/** Inset the buttons, not the frame. One explicit escape route in every player. */
@Composable
internal fun FullscreenActions(
    exit: () -> Unit,
    scale: Float = 1f,
    fill: Float? = null,
    resize: (Float) -> Unit = {}
) {
    val zoomed = scale > 1f
    val adjustable = zoomed && scale <= MAX_MANUAL_ZOOM
    BoxWithConstraints(Modifier.fillMaxWidth()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
        .padding(horizontal=12.dp, vertical=7.dp)) {
        val stack = maxWidth < 472.dp
        Column(horizontalAlignment = Alignment.End) {
            Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.SpaceBetween) {
                FullscreenButton("退出全屏", Icons.Outlined.FullscreenExit, true, exit)
                if (!stack && adjustable && fill != null) ZoomSteps(scale, fill, resize)
                when {
                    zoomed -> FullscreenButton("显示完整", Icons.Outlined.AspectRatio, false) { resize(1f) }
                    fill == 1f -> FullscreenButton("放大画面", Icons.Outlined.ZoomIn, false) { resize(1.10f) }
                    fill != null -> FullscreenButton("铺满屏幕", Icons.Outlined.AspectRatio, false) { resize(fill) }
                    else -> Unit
                }
            }
            if (stack && adjustable && fill != null) ZoomSteps(scale, fill, resize)
        }
    }
}

@Composable
private fun ZoomSteps(scale: Float, fill: Float, update: (Float) -> Unit) {
    Row(Modifier.background(NightSky.copy(.84f), CircleShape),
        verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.IconButton(onClick = { update(steppedZoom(scale, fill, false)) }) {
            Icon(Icons.Outlined.Remove, "缩小画面", tint = Color.White)
        }
        Word("${(scale * 100).roundToInt()}%", 14, Gold, bold = true)
        val enabled = scale < MAX_MANUAL_ZOOM
        androidx.compose.material3.IconButton(enabled = enabled, onClick = { update(steppedZoom(scale, fill, true)) }) {
            Icon(Icons.Outlined.Add, "放大画面", tint = Color.White.copy(if (enabled) 1f else .35f))
        }
    }
}

@Composable
private fun FullscreenButton(text: String, icon: ImageVector, primary: Boolean, action: () -> Unit) {
    val ink = if (primary) NightSky else Color.White
    Row(Modifier.heightIn(min=48.dp).clip(CircleShape).semantics(mergeDescendants=true) {}
        .campClick(action=action).padding(vertical=5.dp)
        .background(if (primary) Gold else NightSky.copy(.82f), CircleShape)
        .border(.8.dp, if(primary) Gold else Color.White.copy(.45f), CircleShape)
        .padding(horizontal=13.dp, vertical=8.dp),
        verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Icon(icon,null,Modifier.size(21.dp),tint=ink)
        Word(text,14,ink,bold=true)
    }
}
