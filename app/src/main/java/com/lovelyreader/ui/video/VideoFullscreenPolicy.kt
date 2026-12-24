package com.lovelyreader.ui.video

internal data class VideoFullscreenBehavior(
    val hideSystemBars: Boolean,
    val preferLandscape: Boolean
)

internal fun videoFullscreenBehavior() = VideoFullscreenBehavior(
    hideSystemBars = true,
    preferLandscape = true
)

// Video dimensions include any hard-coded letterbox. For a frame that already
// fits, a Media3 FIT -> ZOOM toggle alone does nothing. Offer manual magnification
// in that case without guessing where the hard-coded subtitles are.
internal fun screenFillScale(
    videoWidth: Int, videoHeight: Int, pixelRatio: Float, width: Int, height: Int
): Float? {
    if (videoWidth <= 0 || videoHeight <= 0 || width <= 0 || height <= 0 ||
        !pixelRatio.isFinite() || pixelRatio <= 0f) return null
    val ratio = (videoWidth.toDouble() * pixelRatio * height) / (videoHeight.toDouble() * width)
    if (kotlin.math.abs(ratio - 1.0) <= .01) return 1f
    return maxOf(ratio, 1.0 / ratio).toFloat().takeIf { it.isFinite() }
}

// Trim only a narrow margin automatically. Wider crops always require a tap.
internal fun fillByDefault(
    videoWidth: Int, videoHeight: Int, pixelRatio: Float, width: Int, height: Int
): Boolean {
    val scale = screenFillScale(videoWidth, videoHeight, pixelRatio, width, height) ?: return false
    if (height >= width || videoWidth * pixelRatio <= videoHeight || scale <= 1f) return false
    val widerThanScreen = videoWidth.toDouble() * pixelRatio * height > videoHeight.toDouble() * width
    return scale <= if (widerThanScreen) 1f / .90f else 1f / .94f
}

internal const val MAX_MANUAL_ZOOM = 1.60f

// Five percent detents, with an extra stop at true edge-to-edge coverage.
internal fun steppedZoom(scale: Float, fill: Float, increase: Boolean): Float {
    val steps = scale * 20f
    val next = if (increase) kotlin.math.floor(steps + .001f) + 1f
               else kotlin.math.ceil(steps - .001f) - 1f
    val bounded = (next / 20f).coerceIn(1f, MAX_MANUAL_ZOOM)
    if (fill > 1f && fill < MAX_MANUAL_ZOOM && (fill - scale) * (fill - bounded) < 0f &&
        kotlin.math.abs(fill - scale) >= .01f) return fill
    return bounded
}
