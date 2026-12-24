package com.lovelyreader.video

import java.util.Base64
import okhttp3.Headers
import org.junit.Assert.*
import org.junit.Test

class PlayerScriptRecoveryTest {
    private val encoded = Base64.getDecoder().decode("GxMA+CVlaHayEEM0KUycCh62Mw==")
    private val headers = Headers.Builder()
        .add("content-type", "text/plain; charset=utf-8")
        .add("content-encoding", "br")
        .add("content-length", encoded.size.toString())
        .add("X-Content-Type-Options", "nosniff").build()

    @Test fun decodesBrotliAndPreservesTheServersPolicies() {
        val script = requireNotNull(decodePlayerScript(200, headers, encoded.inputStream()))
        assertEquals("document.title = 42;", script.bytes.decodeToString())
        assertEquals("text/plain", script.mime)
        assertEquals("nosniff", script.headers["X-Content-Type-Options"])
        assertTrue(script.headers.keys.none { it.equals("content-encoding", true) || it.equals("content-length", true) })
    }

    @Test fun declinesRedirectsPartialResponsesCookiesAndUnboundedAssets() {
        for (code in listOf(206, 302, 401, 403, 500)) {
            assertNull(decodePlayerScript(code, headers, encoded.inputStream()))
        }
        val forbidden = listOf("Content-Type" to "video/mp4", "Content-Type" to "text/html",
            "Content-Type" to "application/x-mpegURL", "Content-Length" to "900000",
            "Content-Encoding" to "gzip", "Content-Range" to "bytes 0-9/10",
            "Set-Cookie" to "session=a", "Content-Type" to "text/plain; charset=utf-16")
        for ((name, value) in forbidden) {
            assertNull(decodePlayerScript(200, headers.newBuilder().set(name, value).build(), encoded.inputStream()))
        }
        assertNull(decodePlayerScript(200, headers, encoded.copyOf(5).inputStream()))
        assertNull(decodePlayerScript(200, headers, ByteArray(encoded.size).inputStream()))
        assertNull(decodePlayerScript(200, headers.newBuilder().removeAll("content-length").build(), encoded.inputStream()))
    }

    @Test fun matchesAnonymousScriptRequestsOnly() {
        val url = "https://assets.example.com/static/object?version=1"
        val h = mapOf("Accept" to "*/*", "User-Agent" to "web")
        assertEquals("assets.example.com", playerAssetHost(url, "GET", false, h))
        assertTrue(isPlayerDecodingFailure("net::ERR_CONTENT_DECODING_FAILED"))
        assertFalse(isPlayerDecodingFailure("net::ERR_ABORTED"))
        assertFalse(isPlayerDecodingFailure("net::ERR_CERT_INVALID"))
        for (name in listOf("Range", "Authorization", "Cookie", "Origin", "X-Requested-With")) {
            assertNull(playerAssetHost(url, "GET", false, h + (name to "value")))
        }
        for (invalid in listOf("http://cdn.example/player.js", "https://a:b@cdn.example/player.js",
            "https://127.0.0.1/object", "https://localhost/object", "https://home.local/a.js",
            "https://cdn.example:8443/s", "https://cdn.example/file.m3u8", "https://cdn.example/file.mp4")) {
            assertNull(playerAssetHost(invalid, "GET", false, h))
        }
        assertNull(playerAssetHost(url, "POST", false, h))
        assertNull(playerAssetHost(url, "GET", true, h))
        assertNull(playerAssetHost(url, "GET", false, h + ("Accept" to "text/html")))
        PlayerScriptRecovery("another.example").use { assertNull(it.load(url, "GET", false, h)) }
    }
}
