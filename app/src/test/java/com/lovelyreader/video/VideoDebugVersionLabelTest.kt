package com.lovelyreader.video

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoDebugVersionLabelTest {
    @Test
    fun `diagnostics label includes name and version code`() {
        assertEquals("版本 v0.7.9 (62)", videoDiagnosticsVersionLabel("0.7.9", 62))
    }
}
