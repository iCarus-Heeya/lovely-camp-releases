package com.lovelyreader.ui.video

import org.junit.Assert.assertEquals
import org.junit.Test

class SitePlayerPresentationPolicyTest {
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
