package com.lovelyreader.ui.video

import androidx.media3.common.Player
import com.lovelyreader.video.VideoMediaLink
import com.lovelyreader.video.VideoPlaybackMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NativePlaybackControlsPolicyTest {
    @Test
    fun `repeated stalls and recovery keep the same pause action and hide timer key`() {
        val states = listOf(Player.STATE_READY, Player.STATE_BUFFERING, Player.STATE_READY,
            Player.STATE_BUFFERING, Player.STATE_READY)
        val transport = states.map { nativeTransport(playWhenReady = true, playbackState = it) }
        assertEquals(NativeTransport.Waiting, transport[1])
        assertEquals(NativeTransport.Ready, transport.last())
        assertEquals(listOf(true), transport.map { it.wantsPlayback }.distinct())
    }

    @Test
    fun `pausing while stalled is retained when data returns and replay remains available at the end`() {
        assertEquals(NativeTransport.Inactive, nativeTransport(false, Player.STATE_BUFFERING))
        assertEquals(NativeTransport.Inactive, nativeTransport(false, Player.STATE_READY))
        assertEquals(NativeTransport.Inactive, nativeTransport(true, Player.STATE_ENDED))
        assertEquals(NativeTransport.Inactive, nativeTransport(true, Player.STATE_IDLE))
    }

    @Test
    fun `fullscreen keeps gestures during a stall even after a seek to the opening frame`() {
        for (position in listOf(0L, 999L, 1_500L, 40_000L)) {
            assertEquals(NativePlaybackOverlay.None, nativePlaybackOverlay(true, true, position, fullscreen = true))
        }
        assertEquals(NativePlaybackOverlay.Standby, nativePlaybackOverlay(false, true, 0L, fullscreen = true))
    }

    @Test
    fun `preparation keeps its cover through idle and initial buffering even with a saved position`() {
        for (position in listOf(0L, 41_000L)) {
            assertEquals(NativePlaybackOverlay.Standby, nativePlaybackOverlay(false, false, position))
            assertEquals(NativePlaybackOverlay.Standby, nativePlaybackOverlay(false, true, position))
            assertEquals(NativePlaybackOverlay.None, nativePlaybackOverlay(true, false, position))
        }
    }

    @Test
    fun `short opening stalls keep the cover but later rebuffering leaves the picture visible`() {
        assertEquals(NativePlaybackOverlay.Standby, nativePlaybackOverlay(true, true, 1_499L))
        assertEquals(NativePlaybackOverlay.Buffering, nativePlaybackOverlay(true, true, 1_500L))
    }

    @Test
    fun `runtime public media replaces a site player for native playback controls`() {
        val sitePlayer = VideoMediaLink(
            playbackUrl = "https://example.com/episode",
            playbackMode = VideoPlaybackMode.SITE_PLAYER
        )
        val discovered = VideoMediaLink("https://cdn.example.com/episode/master.m3u8")

        assertEquals(discovered, playbackMedia(sitePlayer, discovered))
    }

    @Test
    fun `native player reveals controls on touch then lets them hide during viewing`() {
        val controls = nativePlayerControls()

        assertTrue(controls.hideOnTouch)
        assertEquals(3_000, controls.showTimeoutMs)
        assertTrue(controls.showFullscreen)
    }

    @Test
    fun `site player stays in web view until a public runtime media url is observed`() {
        val sitePlayer = VideoMediaLink(
            playbackUrl = "https://example.com/episode",
            playbackMode = VideoPlaybackMode.SITE_PLAYER
        )

        assertEquals(sitePlayer, playbackMedia(sitePlayer, null))
    }
}
