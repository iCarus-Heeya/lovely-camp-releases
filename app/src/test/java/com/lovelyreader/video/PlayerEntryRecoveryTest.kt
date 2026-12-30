package com.lovelyreader.video

import java.net.InetAddress
import java.net.UnknownHostException
import kotlinx.coroutines.runBlocking
import okhttp3.Dns
import okhttp3.Headers
import org.junit.Assert.*
import org.junit.Test

class PlayerEntryRecoveryTest {
    private val episode = "https://www.example.test/watch/5?line=b"
    private val html = """<html><div class="MacPlayer"></div></html>""".encodeToByteArray()
    private val headers = Headers.Builder()
        .add("Content-Type", "text/html; charset=UTF-8")
        .add("Content-Security-Policy", "default-src 'self'")
        .add("Referrer-Policy", "no-referrer")
        .add("X-Frame-Options", "SAMEORIGIN")
        .add("Content-Length", html.size.toString()).build()

    @Test fun bindsRecoveryToAnUnambiguousStandardHttpsOrigin() {
        for (bad in listOf("http://www.example.test/watch", "https://user:t@www.example.test/watch",
            "https://www.example.test:4430/watch", "https://www.example.test/watch#fragment",
            "https://localhost/watch", "https://lan.local/watch", "https://[::1]/watch",
            "https://127.0.0.1/watch", "https://www.example.test\\@bad.example/watch",
            "https://www.example.test/" + "x".repeat(4097))) {
            assertNull(bad.take(50), playerEntryUrl(bad))
        }
        assertNotNull(playerEntryUrl(episode))
    }

    @Test fun aDifferentPageQueryPortOrUnrelatedHostIsNeverAnAlias() {
        val from = requireNotNull(playerEntryUrl(episode))
        val target = requireNotNull(playerEntryUrl("https://m.example.test/watch/5?line=b"))
        assertTrue(playerMobileAlias(from, target))
        assertTrue(playerMobileAlias(target, from))
        assertFalse(playerMobileAlias(from, from))
        for (u in listOf("https://m.example.test/watch/6?line=b", "https://m.example.test/watch/5?line=c",
            "https://m.example.test.attacker.test/watch/5?line=b", "https://example.test/watch/5?line=b",
            "https://other.example.test/watch/5?line=b")) {
            assertFalse(playerMobileAlias(from, requireNotNull(playerEntryUrl(u))))
        }
    }

    @Test fun keepsExactBytesAndPoliciesAndRejectsCollapsedHeaders() {
        val d = requireNotNull(decodeEntryDocument(headers, html.inputStream()))
        assertArrayEquals(html, d.bytes)
        for (key in listOf("Content-Security-Policy", "Referrer-Policy", "X-Frame-Options")) {
            assertEquals(headers[key], d.headers[key])
        }
        assertFalse(d.headers.containsKey("Content-Length"))
        val anonymous = headers.newBuilder().add("set-cookie","one=x").add("Set-Cookie","two=y").build()
        val stripped = requireNotNull(decodeEntryDocument(anonymous, html.inputStream()))
        assertEquals(d.headers, stripped.headers)
        assertArrayEquals(html, stripped.bytes)
        val repeated = headers.newBuilder().add("content-security-policy", "default-src 'none'").build()
        assertNull(decodeEntryDocument(repeated, html.inputStream()))
    }

    @Test fun blocksDownloadsBadEncodingsSessionChangesAndPartialOrOversizedDocuments() {
        for ((key, value) in listOf("Content-Disposition" to "attachment", "Content-Range" to "bytes 0-9/10",
            "Content-Type" to "application/javascript", "Content-Type" to "text/html; charset=gbk",
            "Content-Encoding" to "br", "Clear-Site-Data" to "*", "Set-Cookie2" to "a=b",
            "Location" to "/login", "WWW-Authenticate" to "Basic",
            "Refresh" to "0;url=/login", "Retry-After" to "60", "Content-Length" to "11",
            "Content-Length" to "unavailable", "Content-Length" to "1048577")) {
            assertNull(key, decodeEntryDocument(headers.newBuilder().set(key, value).build(), html.inputStream()))
        }
        val chunked = headers.newBuilder().removeAll("Content-Length").build()
        assertNotNull(decodeEntryDocument(chunked, html.inputStream()))
        for (b in listOf(ByteArray(0), html + ByteArray(1024 * 1024), html + byteArrayOf(-1),
            html + byteArrayOf(0), "<body>sign in</body>".toByteArray(), "<html>request blocked MacPlayer</html>".toByteArray())) {
            assertNull(decodeEntryDocument(chunked, b.inputStream()))
        }
    }

    @Test fun acceptsRepeatedUtf8OnlyWhenEveryParameterAgrees() {
        fun page(type: String) = decodeEntryDocument(
            headers.newBuilder().set("Content-Type", type).add("Set-Cookie","one=x")
                .add("set-cookie","two=y").build(), html.inputStream())
        assertNotNull(page("text/html;Charset=utf-8;charset=UTF-8"))
        assertNotNull(page("text/html; charset = \"utf-8\"; charset=UTF-8"))
        assertNull(page("text/html; charset=GBK; charset=UTF-8"))
        assertNull(page("text/html; charset=UTF-8; charset=GBK"))
        assertNull(page("text/html; charset=utf-8;foo=bar"))
    }

    @Test fun acceptsOnlyWholeJavascriptWithoutCookiesForTheEntryRoute() {
        fun script(code: Int, type: String, extra: String = "X-Test") =
            decodeEntryScript(code, Headers.Builder().add("Content-Type", type).add(extra,"value").build(),
                "window.loaded=true;".byteInputStream())
        assertNotNull(script(200,"application/javascript"))
        for (type in listOf("text/html","text/plain","video/mp4","application/x-mpegURL")) assertNull(script(200,type))
        val anonymous = requireNotNull(script(200, "text/javascript", "Set-Cookie"))
        assertFalse(anonymous.headers.keys.any { it.equals("Set-Cookie", true) })
        for (name in listOf("WWW-Authenticate","Clear-Site-Data","Content-Range","Content-Disposition","Content-Encoding"))
            assertNull(script(200,"text/javascript",name))
        for (code in listOf(206,301,403,429)) assertNull(script(code,"text/javascript"))
    }

    @Test fun failedSystemLookupTriesOneIndependentResolutionAndRejectsLocalAnswers() = runBlocking {
        var primary = 0
        var fallback = 0
        val branch = PlayerEntryRecovery(resolveTrusted = { name ->
            assertEquals("www.example.test", name)
            fallback++
            listOf(InetAddress.getByAddress(byteArrayOf(127,0,0,1)))
        }, system = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                primary++
                throw UnknownHostException()
            }
        })
        assertTrue(branch.prepare("http://invalid/", "test") is EntryResult.Browser)
        assertEquals(0, primary + fallback)
        val outcome = branch.prepare(episode, "test")
        assertEquals(EntryConnection.Dns, outcome.route)
        assertEquals(1, primary)
        assertEquals(1, fallback)
    }
}
