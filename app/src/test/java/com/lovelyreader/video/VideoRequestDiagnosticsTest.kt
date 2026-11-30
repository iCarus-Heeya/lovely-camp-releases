package com.lovelyreader.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class VideoRequestDiagnosticsTest {
    @Test
    fun `diagnostics redacts query values and retains newest bounded events`() {
        val diagnostics = VideoRequestDiagnostics(capacity = 2)

        diagnostics.record("GET", "https://example.com/search?wd=private-title", "搜索页面")
        diagnostics.record("POST", "https://example.com/search?wd=another-title", "找到搜索表单")
        diagnostics.record("GET", "https://example.com/detail/1?token=secret", "HTTP 请求失败: SocketTimeoutException")

        val events = diagnostics.snapshot()

        assertEquals(2, events.size)
        assertEquals("POST https://example.com - 找到搜索表单", events.first().displayText)
        assertFalse(events.joinToString().contains("private-title"))
        assertFalse(events.joinToString().contains("secret"))
    }

    @Test
    fun `copy includes version and redacted request evidence`() {
        val diagnostics = VideoRequestDiagnostics()
        diagnostics.record("POST", "https://example.com/search/secret?wd=private-title", "搜索结果页识别到 0 条剧集")

        val copied = videoDiagnosticsClipboardText("0.9.41", 128, diagnostics.snapshot())

        assertEquals(
            "版本 v0.9.41 (128)\nPOST https://example.com - 搜索结果页识别到 0 条剧集",
            copied
        )
        assertFalse(copied.contains("secret"))
        assertFalse(copied.contains("private-title"))
    }

    @Test
    fun `copy without requests still identifies the installed version`() {
        assertEquals(
            "版本 v0.9.41 (128)\n尚未记录片源请求。请先搜索一次后再打开此处。",
            videoDiagnosticsClipboardText("0.9.41", 128, emptyList())
        )
    }
}
