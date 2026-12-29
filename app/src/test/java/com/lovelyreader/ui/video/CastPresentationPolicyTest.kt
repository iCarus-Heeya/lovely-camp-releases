package com.lovelyreader.ui.video

import com.lovelyreader.video.VideoMediaLink
import com.lovelyreader.video.VideoPlaybackMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CastPresentationPolicyTest {
    @Test
    fun sitePlayerCanChooseAReceiverBeforeItsMediaAddressIsKnown() {
        val site = VideoMediaLink("https://video.example/play/1", playbackMode = VideoPlaybackMode.SITE_PLAYER)
        assertTrue(canSelectCastDevice(site))
        assertFalse(shouldConfigureCast(site, connected = true))
        assertTrue(canSelectCastDevice(VideoMediaLink("https://cdn.example/episode.m3u8")))
        assertFalse(canSelectCastDevice(site.copy(isEncrypted = true)))
        assertFalse(canSelectCastDevice(site.copy(playbackUrl = "file:///private/video")))
        assertFalse(canSelectCastDevice(VideoMediaLink("http://cdn.example/movie.mp4")))
        assertFalse(canSelectCastDevice(null))
    }

    @Test
    fun tvOnlyDiscoveryDoesNotPromoteOrReplaceTheLocalSitePlayer() {
        val site = VideoMediaLink("https://video.example/play/1", playbackMode = VideoPlaybackMode.SITE_PLAYER)
        val observed = VideoMediaLink("https://cdn.example/episode.m3u8")
        val local = playbackMedia(site, null)
        assertEquals(site, local)
        assertEquals(observed, castPlaybackMedia(local, observed))
        assertEquals(site, local)
        assertEquals(site, castPlaybackMedia(local, null))
        assertTrue(shouldConfigureCast(castPlaybackMedia(local, observed), connected = true))
    }

    @Test
    fun `does not configure Cast for a provider-only player`() {
        val provider = VideoMediaLink(
            playbackUrl = "https://example.com/episode",
            playbackMode = VideoPlaybackMode.SITE_PLAYER
        )

        assertFalse(shouldConfigureCast(provider, connected = true))
    }

    @Test
    fun `configures Cast when public direct media is eligible`() {
        assertTrue(shouldConfigureCast(VideoMediaLink("https://cdn.example/episode.m3u8"), connected = true))
    }

    @Test
    fun localPlaybackAndRouteChangesDoNotPreflightMediaUntilTheReceiverConnects() {
        val first = VideoMediaLink("https://cdn.example/episode.m3u8")
        val second = VideoMediaLink("https://cdn.example/spare.mp4")
        assertTrue(canCastMedia(first))
        assertFalse(shouldConfigureCast(first, connected = false))
        assertFalse(shouldConfigureCast(second, connected = false))
        assertTrue(shouldConfigureCast(second, connected = true))
        assertFalse(shouldConfigureCast(null, connected = true))
        assertFalse(shouldConfigureCast(second, connected = false))
    }
}
