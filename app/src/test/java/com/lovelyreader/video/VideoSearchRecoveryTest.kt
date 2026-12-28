package com.lovelyreader.video

import java.io.IOException
import javax.net.ssl.SSLHandshakeException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VideoSearchRecoveryTest {
    // Parser jobs and the two network budgets must use the same virtual clock.
    private fun TestScope.adapter(fetcher: VideoPageFetcher, record: (String, String) -> Unit = { _, _ -> }) =
        DefaultVideoSiteAdapter(fetcher, StandardTestDispatcher(testScheduler), record)

    @Test fun productionParserCompletesBothSearchRoutesOnTheRealClock() = runBlocking {
        val primary = Route(getPage = { "<html>unexpected page</html>" })
        val trusted = Route(getPage = { form }, postPage = { _, _ -> title })
        val result = DefaultVideoSiteAdapter(Routes(primary, trusted)).search(root, "drama")
        assertEquals(listOf("剧集"), result.map { it.name })
        assertEquals(1, trusted.posts.size)
    }

    private val root = VideoSiteRoot("https://video.example", 1)
    private val form = """<form action="/find" method="post"><input name="q"></form>"""
    private val title = """<a class="video-title" href="/title/one" data-title="剧集">剧集</a>"""
    private val explicitEmpty = """<p>与<b>某剧</b>相关共<b>0</b>条</p>"""

    @Test
    fun `unrecognised home retries a fresh trusted home and post form`() = runTest {
        val primary = Route(getPage = { "<html>unexpected page</html>" })
        val trusted = Route(getPage = { form }, postPage = { _, _ -> title })
        val events = mutableListOf<String>()
        val result = adapter(Routes(primary, trusted)) { _, event -> events += event }
            .search(root, "private-title")
        assertEquals(listOf("剧集"), result.map { it.name })
        assertEquals(listOf(root.url), trusted.gets)
        assertEquals(listOf("${root.url}/find" to mapOf("q" to "private-title")), trusted.posts)
        assertFalse(events.joinToString().contains("private-title"))
    }

    @Test
    fun `zero cards retries trusted get even when primary says zero`() = runTest {
        val primary = Route(getPage = { form }, postPage = { _, _ -> explicitEmpty })
        val trusted = Route(getPage = { url ->
            if (url == root.url) """<form action="/find" method="get"><input name="q"></form>""" else title
        })
        val result = adapter(Routes(primary, trusted)).search(root, "某剧")
        assertEquals(listOf("剧集"), result.map { it.name })
        assertEquals(listOf(root.url, "${root.url}/find?q=%E6%9F%90%E5%89%A7"), trusted.gets)
    }

    @Test
    fun `only an explicitly empty trusted page is returned as no results`() = runTest {
        val primary = Route(getPage = { form }, postPage = { _, _ -> explicitEmpty })
        val emptyTrusted = Route(getPage = { form }, postPage = { _, _ -> explicitEmpty })
        assertTrue(adapter(Routes(primary, emptyTrusted)).search(root, "某剧").isEmpty())

        val badTrusted = Route(getPage = { form }, postPage = { _, _ -> "<html>unexpected</html>" })
        try {
            adapter(Routes(primary, badTrusted)).search(root, "某剧")
            fail("an unrecognised page must not be called an empty result")
        } catch (_: VideoSearchPageException) { }
    }

    @Test
    fun `an empty marker inside script is not a confirmed empty page`() = runTest {
        val primary = Route(getPage = { "bad home" })
        val trusted = Route(getPage = { form }, postPage = { _, _ -> "<script>const x='共0条'</script>" })
        try {
            adapter(Routes(primary, trusted)).search(root, "某剧")
            fail("script contents must not confirm an empty page")
        } catch (_: VideoSearchPageException) { }
    }

    @Test
    fun `hidden or commented markers do not confirm an empty page`() = runTest {
        val primary = Route(getPage = { "bad home" })
        val trusted = Route(getPage = { form }, postPage = { _, _ ->
            """<!-- 共0条 --><p hidden>共0条</p><div style="display:none">共0条</div>"""
        })
        try {
            adapter(Routes(primary, trusted)).search(root, "某剧")
            fail("hidden text must not confirm an empty page")
        } catch (_: VideoSearchPageException) { }
    }

    @Test
    fun `slow primary cannot consume the trusted route budget even if cancellation is delayed`() = runTest {
        val primary = Route(getPage = { withContext(NonCancellable) { delay(25_000) }; "bad home" })
        val trusted = Route(getPage = { form }, postPage = { _, _ -> title })
        val result = adapter(Routes(primary, trusted)).search(root, "某剧")
        assertEquals(listOf("剧集"), result.map { it.name })
        assertEquals(10_000, testScheduler.currentTime)
        assertEquals(listOf(root.url), trusted.gets)
    }

    @Test
    fun `cancelling the search does not start the trusted route`() = runTest {
        val primary = Route(getPage = { delay(60_000); form })
        val trusted = Route(getPage = { form })
        val task = launch { adapter(Routes(primary, trusted)).search(root, "某剧") }
        runCurrent()
        task.cancel()
        task.join()
        runCurrent()
        assertTrue(trusted.gets.isEmpty())
    }

    @Test
    fun `stalled operations cannot accumulate beyond two attempts`() = runTest {
        val runner = VideoSearchAttemptRunner()
        repeat(2) {
            val outcome = runner.run(10) { withContext(NonCancellable) { delay(100) }; "late" }
            assertEquals(null, outcome)
        }
        try {
            runner.run(10) { "must not run" }
            fail("a third draining operation must be rejected")
        } catch (error: IOException) {
            assertTrue(error.message.orEmpty().contains("尚未结束"))
        }
    }

    @Test
    fun `primary transport failure retries trusted but tls failure is not hidden as zero`() = runTest {
        val primary = Route(getPage = { throw IOException("network") })
        val trusted = Route(getPage = { throw SSLHandshakeException("certificate") })
        try {
            adapter(Routes(primary, trusted)).search(root, "某剧")
            fail("a TLS failure must be visible")
        } catch (error: SSLHandshakeException) {
            assertEquals("certificate", error.message)
        }
        assertEquals(listOf(root.url), trusted.gets)
    }

    @Test
    fun `explicit access restriction does not trigger a trusted retry`() = runTest {
        val primary = Route(getPage = { throw VideoHttpResponseException("HTTP 403", accessRestricted = true) })
        val trusted = Route(getPage = { form })
        try {
            adapter(Routes(primary, trusted)).search(root, "某剧")
            fail("an explicit access restriction must be surfaced")
        } catch (_: VideoHttpResponseException) { }
        assertTrue(trusted.gets.isEmpty())
    }

    @Test
    fun `trusted form cannot submit to another origin`() = runTest {
        val primary = Route(getPage = { "bad home" })
        val trusted = Route(getPage = { """<form action="https://outside.example/find"><input name="q"></form>""" })
        try {
            adapter(Routes(primary, trusted)).search(root, "某剧")
            fail("cross-origin forms must not be accepted")
        } catch (_: VideoSearchPageException) { }
        assertTrue(trusted.posts.isEmpty())
        assertEquals(listOf(root.url), trusted.gets)
    }

    @Test
    fun `a normal successful search does not use the trusted route`() = runTest {
        val primary = Route(getPage = { form }, postPage = { _, _ -> title })
        val trusted = Route(getPage = { throw AssertionError("unexpected trusted route") })
        assertEquals(1, adapter(Routes(primary, trusted)).search(root, "某剧").size)
        assertTrue(trusted.gets.isEmpty())
    }

    private class Routes(private val primary: Route, private val trusted: Route) : VideoPageFetcher {
        override suspend fun get(url: String): String = error("use a search route")
        override fun searchRoutes(): VideoSearchRoutes = VideoSearchRoutes(primary, trusted)
    }

    private class Route(
        private val getPage: suspend (String) -> String,
        private val postPage: suspend (String, Map<String, String>) -> String = { _, _ -> error("unexpected post") }
    ) : VideoPageFetcher {
        val gets = mutableListOf<String>()
        val posts = mutableListOf<Pair<String, Map<String, String>>>()
        override suspend fun get(url: String): String {
            gets += url
            return getPage(url)
        }
        override suspend fun postForm(url: String, fields: Map<String, String>): String {
            posts += url to fields
            return postPage(url, fields)
        }
    }
}
