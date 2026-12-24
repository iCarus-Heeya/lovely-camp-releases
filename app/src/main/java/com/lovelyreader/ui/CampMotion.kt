package com.lovelyreader.ui

import android.animation.ValueAnimator
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.abs

internal val LocalStill = compositionLocalOf { false }
internal val CampEase = CubicBezierEasing(.19f, .82f, .25f, 1f)
internal fun motionDisabled(preference: Boolean, system: Boolean) = preference || !system

@Composable
internal fun CampMotion(preferences: StarPreferences, content: @Composable () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    var enabled by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(resolver) {
        val listener = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { enabled = ValueAnimator.areAnimatorsEnabled() }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, listener
        )
        onDispose { resolver.unregisterContentObserver(listener) }
    }
    CompositionLocalProvider(
        LocalStars provides preferences,
        LocalStill provides motionDisabled(preferences.still, enabled),
        LocalOrigins provides remember { ArtOrigins() },
        content = content
    )
}

internal suspend fun PagerState.goTo(index: Int, still: Boolean) {
    if (index !in 0 until pageCount) return
    if (still) scrollToPage(index) else animateScrollToPage(index)
}

// Animate a single destination. The previous player, BackHandler and network
// effects are disposed immediately even when the user reverses direction.
private class SceneHistory(var level: Int, var mounted: Boolean = false)

internal fun Modifier.campScene(
    key: Any, level: Int = 0, enabled: Boolean = true, animateInitial: Boolean = true,
    fullPage: Boolean = false
): Modifier = composed {
    val still = LocalStill.current
    val previous = remember { SceneHistory(level) }
    val direction = remember(key) { level.compareTo(previous.level) }
    // Nested rows are already arriving with their page. Avoid another translucent
    // layer and animation job on each item when it first enters the viewport.
    val animate = remember(key) { enabled && !still && (animateInitial || previous.mounted) }
    SideEffect {
        previous.level = level
        previous.mounted = true
    }
    if (animate && !still && enabled) {
        val progress = remember(key) { Animatable(0f) }
        LaunchedEffect(progress) {
            progress.animateTo(1f, tween(if (direction < 0) 190 else 260, easing = CampEase))
        }
        graphicsLayer {
            val t = 1f - progress.value
            // A translucent full-window layer forces offscreen compositing of
            // the entire page. Keep type crisp while the page slides into place.
            alpha = if (fullPage) 1f else 1f - .32f * t
            translationX = direction * t * (if (fullPage) 18.dp else 24.dp).toPx()
            translationY = if (direction == 0) t * 12.dp.toPx() else 0f
            scaleX = if (fullPage) 1f else 1f - t * .013f
            scaleY = scaleX
        }
    } else this
}

// Foundation creates the indication lazily, on first interaction. Unpressed tiles
// need no layer, two state collectors or animation coroutine when a page opens.
private object CampFeedback : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource) = PressFeedback(interactionSource)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 37
}

private class PressFeedback(private val source: InteractionSource) : DelegatingNode(), DrawModifierNode {
    private val level = Animatable(0f)
    private var focused by mutableStateOf(false)
    private val presses = mutableSetOf<PressInteraction.Press>()
    private val ripple = delegate(androidx.compose.material3.ripple().create(source))

    override fun onAttach() {
        coroutineScope.launch {
            level.snapTo(0f)
            source.interactions.collectLatest { event ->
                when (event) {
                    is FocusInteraction.Focus -> focused = true
                    is FocusInteraction.Unfocus -> focused = false
                    is PressInteraction.Press -> presses += event
                    is PressInteraction.Release -> presses -= event.press
                    is PressInteraction.Cancel -> presses -= event.press
                }
                val down = presses.isNotEmpty()
                level.animateTo(if (down) 1f else 0f, tween(if (down) 72 else 165))
            }
        }
    }

    override fun onDetach() {
        focused = false
        presses.clear()
    }

    override fun ContentDrawScope.draw() {
        val contraction = .032f * level.value
        if (contraction > 0f) scale(1f - contraction) { this@draw.drawContent() } else drawContent()
        if (focused) {
            val r = 16.dp.toPx()
            drawRoundRect(Color(0xFFE19B54), cornerRadius = CornerRadius(r), style = Stroke(3.dp.toPx()))
        }
    }
}

internal fun Modifier.campClick(
    label: String? = null, enabled: Boolean = true, role: Role = Role.Button,
    action: () -> Unit
): Modifier = composed {
    val base = if (enabled) this else alpha(.58f)
    if (LocalStill.current) {
        base.clickable(enabled = enabled, onClickLabel = label, role = role, onClick = action)
    } else base.clickable(interactionSource = null, indication = CampFeedback,
        enabled = enabled, onClickLabel = label, role = role, onClick = action)
}

private class ArtOrigins {
    val entries = mutableMapOf<String, Rect>()
}

private val LocalOrigins = staticCompositionLocalOf<ArtOrigins?> { null }

// Store only the visible geometry. No screenshots or second compositions of
// remote covers are kept. Dispose each entry together with its list item.
internal fun Modifier.artOrigin(key: String): Modifier = composed {
    val registry = LocalOrigins.current
    if (registry == null || LocalStill.current) return@composed this
    val current = remember(key) { arrayOfNulls<Rect>(1) }
    DisposableEffect(key, registry) {
        onDispose {
            if (registry.entries[key] === current[0]) registry.entries.remove(key)
        }
    }
    onGloballyPositioned {
        val bounds = it.boundsInWindow()
        val size = it.size.toSize()
        if (bounds.width >= size.width * .65f && bounds.height >= size.height * .65f) {
            registry.entries[key] = bounds
            current[0] = bounds
        } else if (registry.entries[key] === current[0]) registry.entries.remove(key)
    }
}

@Composable
internal fun rememberArtStart(key: String): Rect? {
    val origins = LocalOrigins.current
    return remember(key, origins) { origins?.entries?.get(key) }
}

internal fun Modifier.artLanding(key: String, alternate: String? = null): Modifier = composed {
    val registry = LocalOrigins.current
    val start = remember(key, alternate) {
        registry?.entries?.get(key) ?: alternate?.let { registry?.entries?.get(it) }
    }
    if (start == null || LocalStill.current) return@composed this
    val progress = remember(key) { Animatable(0f) }
    var end by remember(key) { mutableStateOf<Rect?>(null) }
    LaunchedEffect(progress) { progress.animateTo(1f, tween(355, easing = CampEase)) }
    onGloballyPositioned {
        if (end == null) end = it.boundsInWindow()
    }.graphicsLayer {
        val target = end
        if (target != null && target.width > 0f && target.height > 0f && progress.value < 1f) {
            val t = 1f - progress.value
            translationX = (start.center.x - target.center.x) * t
            translationY = (start.center.y - target.center.y) * t
            scaleX = 1f + ((start.width / target.width).coerceIn(.36f, 1.6f) - 1f) * t
            scaleY = 1f + ((start.height / target.height).coerceIn(.36f, 1.6f) - 1f) * t
            rotationZ = -3f * t * (1f - abs(2f * t - 1f))
        } else if (target == null) alpha = 0f
    }
}

/**
 * Compose controls and the first poster rail on separate frames. Only used for a fresh visit
 * at the top of the list. A restored position always gets its real items immediately.
 */
@Composable
internal fun rememberPosterEntrance(waiting:Boolean, atStart:Boolean):Boolean {
    val still=LocalStill.current
    val ready=remember { mutableStateOf(!atStart || still) }
    if(!ready.value && !waiting) LaunchedEffect(still) {
        // The first callback can run before the current layout is presented.
        if(!still) repeat(2) { androidx.compose.runtime.withFrameNanos { } }
        ready.value=true
    }
    return ready.value || still
}
