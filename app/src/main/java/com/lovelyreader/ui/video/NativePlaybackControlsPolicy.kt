package com.lovelyreader.ui.video

import androidx.media3.common.Player
import com.lovelyreader.video.VideoMediaLink

internal data class NativePlayerControls(
    val hideOnTouch: Boolean,
    val showTimeoutMs: Int,
    val showFullscreen: Boolean
)

internal enum class NativePlaybackOverlay { Standby, Buffering, None }

/** Buffering suspends the clock, but preserves the user's request to play. */
internal enum class NativeTransport(val wantsPlayback: Boolean) {
    Inactive(false), Waiting(true), Ready(true)
}

internal fun nativeTransport(playWhenReady: Boolean, playbackState: Int): NativeTransport = when {
    !playWhenReady -> NativeTransport.Inactive
    playbackState == Player.STATE_BUFFERING -> NativeTransport.Waiting
    playbackState == Player.STATE_READY -> NativeTransport.Ready
    else -> NativeTransport.Inactive
}

/** The first composition precedes prepare() and its first BUFFERING callback. */
internal fun nativePlaybackOverlay(
    resumeApplied: Boolean,
    buffering: Boolean,
    positionMs: Long,
    fullscreen: Boolean = false
): NativePlaybackOverlay = when {
    !resumeApplied -> NativePlaybackOverlay.Standby
    // Fullscreen keeps the gesture layer active even when seeking back to zero.
    // The surface owns its small, delayed buffering indicator.
    !buffering || fullscreen -> NativePlaybackOverlay.None
    positionMs < 1_500L -> NativePlaybackOverlay.Standby
    else -> NativePlaybackOverlay.Buffering
}

/** Prefer a runtime-observed public stream so the app owns usable playback controls. */
internal fun playbackMedia(
    declared: VideoMediaLink?,
    discovered: VideoMediaLink?
): VideoMediaLink? = discovered ?: declared

internal fun nativePlayerControls() = NativePlayerControls(
    hideOnTouch = true,
    showTimeoutMs = 3_000,
    showFullscreen = true
)
