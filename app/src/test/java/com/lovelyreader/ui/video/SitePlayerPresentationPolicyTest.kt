package com.lovelyreader.ui.video

import org.junit.Assert.assertEquals
import org.junit.Test

class SitePlayerPresentationPolicyTest {
    @Test
    fun `a loading page cannot take focus or fullscreen even after its document is visible`() {
        for (pageFinished in listOf(false, true)) {
            val visibility = sitePlayerContentVisibility(pageFinished, false, false)
            assertEquals(false, sitePlayerInteractive(visibility, playerReady = false, probeForTv = false))
        }
    }

    @Test
    fun `only ready foreground video can take input even if the entry page finishes late`() {
        for (pageFinished in listOf(false, true)) {
            val visibility = sitePlayerContentVisibility(pageFinished, true, false)
            assertEquals(true, sitePlayerInteractive(visibility, playerReady = true, probeForTv = false))
            assertEquals(false, sitePlayerInteractive(visibility, playerReady = true, probeForTv = true))
        }
        val failure = sitePlayerContentVisibility(true, true, mainFrameFailed = true)
        assertEquals(false, sitePlayerInteractive(failure, playerReady = true, probeForTv = false))
    }

    @Test
    fun `entry page can finish while loading feedback remains until the player is ready`() {
        assertEquals(SitePlayerContentVisibility.Visible, sitePlayerContentVisibility(true, false, false))
        assertEquals(SitePlayerFeedback.Loading, sitePlayerFeedback(playerReady = false, failed = false, timedOut = false))
        assertEquals(SitePlayerFeedback.Slow, sitePlayerFeedback(playerReady = false, failed = false, timedOut = true))
        assertEquals(SitePlayerFeedback.None, sitePlayerFeedback(playerReady = true, failed = false, timedOut = true))
        assertEquals(SitePlayerFeedback.Failed, sitePlayerFeedback(playerReady = false, failed = true, timedOut = true))
    }
    @Test
    fun `finished episode page is visible even before provider callback arrives`() {
        assertEquals(
            SitePlayerContentVisibility.Visible,
            sitePlayerContentVisibility(entryPageFinished = true, providerReady = false, mainFrameFailed = false)
        )
    }

    @Test
    fun `main frame failure is reported instead of leaving a transparent player`() {
        assertEquals(
            SitePlayerContentVisibility.Failed,
            sitePlayerContentVisibility(entryPageFinished = false, providerReady = false, mainFrameFailed = true)
        )
    }

    @Test
    fun `provider frame failure is reported instead of leaving a black player`() {
        assertEquals(
            SitePlayerContentVisibility.Failed,
            sitePlayerContentVisibility(entryPageFinished = true, providerReady = false, mainFrameFailed = false, providerFailed = true)
        )
    }
}
