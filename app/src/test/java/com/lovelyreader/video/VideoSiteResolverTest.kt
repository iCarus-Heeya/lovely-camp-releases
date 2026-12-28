package com.lovelyreader.video

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoSiteResolverTest {
    private fun TestScope.resolver(
        fetcher: VideoPageFetcher, store: VideoRootStore, clock: () -> Long = System::currentTimeMillis
    ) = VideoSiteResolver(fetcher, store, StandardTestDispatcher(testScheduler), clock)

    @Test fun productionParserValidatesACatalogueOnTheRealClock() = runBlocking {
        val origin = "https://visible.example/catalogue"
        val fetcher = FakePageFetcher(responses = mapOf(
            ENTRY_URL to "<a href='$origin'>catalogue</a>",
            origin to cataloguePage()
        ))
        val resolution = VideoSiteResolver(fetcher, InMemoryVideoRootStore()).resolve(ENTRY_URL)
        assertEquals(origin, resolution.root?.url)
    }


    @Test
    fun `resolver uses first external HTTPS link in document order`() = runTest {
        val fetcher = FakePageFetcher(
            responses = mapOf(
                ENTRY_URL to """
                    <html><body>
                      <a href="https://rentry.la/another">entry mirror</a>
                      <a href="https://first.example/path">first site</a>
                      <a href="https://second.example">second site</a>
                    </body></html>
                """.trimIndent(),
                "https://first.example/path" to cataloguePage()
            )
        )

        val resolution = resolver(fetcher, InMemoryVideoRootStore()).resolve(ENTRY_URL)

        assertEquals("https://first.example/path", resolution.root?.url)
        assertEquals(VideoRootResolutionStatus.RESOLVED, resolution.status)
    }

    @Test
    fun `resolver rejects rentry self and HTTP links before selecting HTTPS candidate`() = runTest {
        val fetcher = FakePageFetcher(
            responses = mapOf(
                ENTRY_URL to """
                    <a href="https://www.rentry.la/not-allowed">rentry</a>
                    <a href="https://rentry.la/88ys/next">self</a>
                    <a href="http://insecure.example">insecure</a>
                    <a href="https://video.example">candidate</a>
                """.trimIndent(),
                "https://video.example" to cataloguePage()
            )
        )

        val resolution = resolver(fetcher, InMemoryVideoRootStore()).resolve(ENTRY_URL)

        assertEquals("https://video.example", resolution.root?.url)
        assertEquals(listOf(ENTRY_URL, "https://video.example"), fetcher.requestedUrls)
    }

    @Test
    fun `resolver only saves a candidate after its health probe succeeds`() = runTest {
        val store = InMemoryVideoRootStore()
        val fetcher = FakePageFetcher(
            responses = mapOf(
                ENTRY_URL to "<a href=\"https://video.example\">candidate</a>",
                "https://video.example" to ""
            )
        )

        val resolution = resolver(fetcher, store).resolve(ENTRY_URL)

        assertNull(resolution.root)
        assertEquals(VideoRootResolutionStatus.UNAVAILABLE, resolution.status)
        assertNull(store.load())
    }

    @Test
    fun `resolver uses cached root when refresh fails`() = runTest {
        val cached = VideoSiteRoot("https://previous.example", validatedAtMillis = 10)
        val store = InMemoryVideoRootStore(cached)
        val fetcher = FakePageFetcher(failures = setOf(ENTRY_URL))

        val resolution = resolver(fetcher, store).resolve(ENTRY_URL)

        assertEquals(cached, resolution.root)
        assertEquals(VideoRootResolutionStatus.USING_CACHED_ROOT, resolution.status)
    }

    @Test
    fun `resolver ignores anchors in comments script and template blocks`() = runTest {
        val fetcher = FakePageFetcher(
            responses = mapOf(
                ENTRY_URL to """
                    <!-- <a href="https://comment.example">comment</a> -->
                    <script>const html = '<a href="https://script.example">script</a>';</script>
                    <template><a href="https://template.example">template</a></template>
                    <a href="https://visible.example">visible</a>
                """.trimIndent(),
                "https://visible.example" to cataloguePage()
            )
        )

        val resolution = resolver(fetcher, InMemoryVideoRootStore()).resolve(ENTRY_URL)

        assertEquals("https://visible.example", resolution.root?.url)
    }

    @Test
    fun `resolver ignores blank and invisible anchor content`() = runTest {
        val fetcher = FakePageFetcher(
            responses = mapOf(
                ENTRY_URL to """
                    <a href="https://blank.example">   </a>
                    <a href="https://comment-content.example"><!-- hidden text --></a>
                    <a href="https://display-none.example" style="display: none">hidden</a>
                    <a href="https://visibility-hidden.example"><span style="visibility:hidden">hidden</span></a>
                    <a href="https://aria-hidden.example" aria-hidden="true">hidden</a>
                    <a href="https://visible.example">visible</a>
                """.trimIndent(),
                "https://visible.example" to cataloguePage()
            )
        )

        val resolution = resolver(fetcher, InMemoryVideoRootStore()).resolve(ENTRY_URL)

        assertEquals("https://visible.example", resolution.root?.url)
    }

    @Test
    fun `resolver ignores anchors inside hidden ancestors`() = runTest {
        val fetcher = FakePageFetcher(
            responses = mapOf(
                ENTRY_URL to """
                    <section hidden><a href="https://hidden.example">hidden</a></section>
                    <div style="display:none"><a href="https://also-hidden.example">hidden</a></div>
                    <a href="https://visible.example">visible</a>
                """.trimIndent(),
                "https://visible.example" to cataloguePage()
            )
        )

        val resolution = resolver(fetcher, InMemoryVideoRootStore()).resolve(ENTRY_URL)

        assertEquals("https://visible.example", resolution.root?.url)
    }

    @Test
    fun `resolver selects first visible image-only anchor before a later text link`() = runTest {
        val fetcher = FakePageFetcher(
            responses = mapOf(
                ENTRY_URL to """
                    <a href="https://image-first.example"><img src="https://cdn.example/cover.jpg" alt="cover"></a>
                    <a href="https://text-second.example">text link</a>
                """.trimIndent(),
                "https://image-first.example" to cataloguePage()
            )
        )

        val resolution = resolver(fetcher, InMemoryVideoRootStore()).resolve(ENTRY_URL)

        assertEquals("https://image-first.example", resolution.root?.url)
        assertEquals(listOf(ENTRY_URL, "https://image-first.example"), fetcher.requestedUrls)
    }

    @Test
    fun `resolver falls back when candidate health probe fails`() = runTest {
        val cached = VideoSiteRoot("https://previous.example", validatedAtMillis = 10)
        val store = InMemoryVideoRootStore(cached)
        val fetcher = FakePageFetcher(
            responses = mapOf(
                ENTRY_URL to "<a href=\"https://candidate.example\">candidate</a>",
                "https://candidate.example" to ""
            )
        )

        val resolution = resolver(fetcher, store).resolve(ENTRY_URL)

        assertEquals(cached, resolution.root)
        assertEquals(VideoRootResolutionStatus.USING_CACHED_ROOT, resolution.status)
        assertEquals(cached, store.load())
    }

    @Test
    fun `resolver does not probe unrelated later links when the first provider is unreachable`() = runTest {
        val fetcher = FakePageFetcher(
            responses = mapOf(
                ENTRY_URL to """
                    <a href="https://first-provider.example">first provider</a>
                    <a href="https://www.alidns.com/knowledge">DNS instructions</a>
                    <a href="https://dudns.baidu.com/index.html">DNS instructions</a>
                """.trimIndent(),
            ),
            failures = setOf("https://first-provider.example")
        )

        val resolution = resolver(fetcher, InMemoryVideoRootStore()).resolve(ENTRY_URL)

        assertNull(resolution.root)
        assertEquals(VideoRootResolutionStatus.UNAVAILABLE, resolution.status)
        assertEquals(
            listOf(ENTRY_URL, "https://first-provider.example"),
            fetcher.requestedUrls
        )
    }

    @Test
    fun `resolver rejects a reachable app download page when it has no catalogue search form`() = runTest {
        val fetcher = FakePageFetcher(
            responses = mapOf(
                ENTRY_URL to """
                    <a href="https://offline-provider.example">latest provider</a>
                    <a href="https://www.88ys.app">app download</a>
                """.trimIndent(),
                "https://www.88ys.app" to "<html><h1>APP 下载</h1><a href=\"/download\">立即下载</a></html>"
            ),
            failures = setOf("https://offline-provider.example")
        )

        val resolution = resolver(fetcher, InMemoryVideoRootStore()).resolve(ENTRY_URL)

        assertNull(resolution.root)
        assertEquals(VideoRootResolutionStatus.UNAVAILABLE, resolution.status)
    }

    @Test
    fun `resolver accepts a reachable catalogue page with an ordinary search form`() = runTest {
        val fetcher = FakePageFetcher(
            responses = mapOf(
                ENTRY_URL to "<a href=\"https://catalogue.example\">catalogue</a>",
                "https://catalogue.example" to "<form action=\"/search/\" method=\"post\"><input name=\"wd\" type=\"search\"></form>"
            )
        )

        val resolution = resolver(fetcher, InMemoryVideoRootStore()).resolve(ENTRY_URL)

        assertEquals("https://catalogue.example", resolution.root?.url)
    }

    @Test
    fun `resolver replaces an unsafe HTTP cached root with the safe bootstrap when refresh fails`() = runTest {
        val store = InMemoryVideoRootStore(VideoSiteRoot("http://previous.example", validatedAtMillis = 10))
        val resolution = resolver(
            FakePageFetcher(failures = setOf(ENTRY_URL)),
            store
        ).resolve(ENTRY_URL)

        assertEquals("https://www.88ystv.net", resolution.root?.url)
        assertEquals(VideoRootResolutionStatus.USING_BOOTSTRAP_ROOT, resolution.status)
    }

    @Test
    fun `resolver replaces an unsafe rentry cached root with the safe bootstrap when refresh fails`() = runTest {
        val store = InMemoryVideoRootStore(VideoSiteRoot("https://rentry.la/previous", validatedAtMillis = 10))
        val resolution = resolver(
            FakePageFetcher(failures = setOf(ENTRY_URL)),
            store
        ).resolve(ENTRY_URL)

        assertEquals("https://www.88ystv.net", resolution.root?.url)
        assertEquals(VideoRootResolutionStatus.USING_BOOTSTRAP_ROOT, resolution.status)
    }

    @Test
    fun `first install uses the bundled safe root when the mutable entry cannot be reached`() = runTest {
        val store = InMemoryVideoRootStore()
        val resolution = resolver(
            FakePageFetcher(failures = setOf(ENTRY_URL)),
            store
        ).resolve(ENTRY_URL)

        assertEquals("https://www.88ystv.net", resolution.root?.url)
        assertEquals(VideoRootResolutionStatus.USING_BOOTSTRAP_ROOT, resolution.status)
        assertNull(store.load())
    }

    private class MovingCatalogue(
        val start: String, val responses: Map<String, CatalogueHop>, val offline: Boolean = false
    ) : VideoPageFetcher {
        val visited = mutableListOf<String>()
        val verified = mutableListOf<String>()
        override suspend fun get(url: String): String {
            require(url == ENTRY_URL)
            if (offline) throw java.io.IOException("entry offline")
            return "<a href='$start'>provider</a><a href='https://unrelated.example'>guide</a>"
        }
        override suspend fun catalogueHop(url: String): CatalogueHop {
            visited += url
            return responses[url] ?: error("unexpected request")
        }
        override fun acceptCatalogue(url: String, html: String) { verified += url }
    }

    @Test fun `unknown future domains follow multiple verified redirects to a real form`() = runTest {
        val start = "https://portal.example"
        val end = "https://next.example/list/"
        val moving = MovingCatalogue(start, mapOf(
            start to CatalogueHop.Redirect(301, "/forward"),
            "$start/forward" to CatalogueHop.Redirect(302, "//next.example/welcome"),
            "https://next.example/welcome" to CatalogueHop.Redirect(303, "/first"),
            "https://next.example/first" to CatalogueHop.Redirect(307, "/dir/index"),
            "https://next.example/dir/index" to CatalogueHop.Redirect(308, "../list/?ref=old#banner"),
            end to CatalogueHop.Page(cataloguePage())
        ))
        val store = InMemoryVideoRootStore()
        val result = resolver(moving, store) { 77 }.resolve()
        assertEquals(VideoSiteRoot(end, 77), result.root)
        assertEquals(store.load(),result.root)
        assertEquals(6,moving.visited.size)
        assertEquals(listOf(end),moving.verified)
    }

    @Test fun `the old cached entry can migrate again even when the announcement is down`() = runTest {
        val start = "https://previous.example"
        val target = "https://future.example"
        val moving = MovingCatalogue(start,mapOf(
            start to CatalogueHop.Redirect(301,target),
            target to CatalogueHop.Page(cataloguePage())
        ),offline=true)
        val store = InMemoryVideoRootStore(VideoSiteRoot(start, 1))
        val result = resolver(moving,store).resolve()
        assertEquals(VideoRootResolutionStatus.RESOLVED,result.status)
        assertEquals(target,store.load()?.url)
        assertEquals(listOf(start,target),moving.visited)
    }

    @Test fun `unknown redirect targets cannot degrade scheme change port or escape to local addresses`() = runTest {
        val start = "https://portal.example"
        for (location in listOf("http://site.example","https://127.0.0.1","https://2130706433","https://[::1]",
                "https://localhost","https://db.local","https://a:b@site.example/","https://a.example:81/",
                "https://www.88ys.app","https://rentry.la/other","//user@other.example/","javascript:void(0)",
                "///site.example","/\\\\evil", "", "https://a.example/\r\ninjected")) {
            val moving = MovingCatalogue(start,mapOf(start to CatalogueHop.Redirect(302,location)))
            val store = InMemoryVideoRootStore()
            assertNull(resolver(moving,store).resolve().root)
            assertEquals(location,listOf(start),moving.visited)
            assertNull(store.load())
        }
    }

    @Test fun `loops missing location unsupported redirect and a sixth move stop without caching`() = runTest {
        val start = "https://portal.example"
        for (redirect in listOf(CatalogueHop.Redirect(301, ""), CatalogueHop.Redirect(302,"/?ref=again"),CatalogueHop.Redirect(304,"/hidden"),
                CatalogueHop.Redirect(301,"#up"))) {
            val moving = MovingCatalogue(start, mapOf(start to redirect))
            assertNull(resolver(moving,InMemoryVideoRootStore()).resolve().root)
            assertEquals(listOf(start),moving.visited)
        }
        val moving = MovingCatalogue("$start/0",(0..6).associate { "$start/$it" to CatalogueHop.Redirect(307,"/${it+1}") })
        assertNull(resolver(moving,InMemoryVideoRootStore()).resolve().root)
        assertEquals(6,moving.visited.size)
    }

    @Test fun `a moved page with an external form cannot replace a previously verified catalogue`() = runTest {
        val start = "https://portal.example"
        val cached = VideoSiteRoot("https://previous.example",10)
        val current = "https://other.example"
        val moving = MovingCatalogue(start,mapOf(
            start to CatalogueHop.Redirect(302,current),
            current to CatalogueHop.Page("<form action='https://third.example/'><input name='wd'></form>"),
            cached.url to CatalogueHop.Page("maintenance")
        ))
        val store = InMemoryVideoRootStore(cached)
        assertEquals(cached,resolver(moving,store).resolve().root)
        assertEquals(cached,store.load())
        assertEquals(emptyList<String>(),moving.verified)
    }

    @Test
    fun `unrelated hidden or disabled fields cannot validate a redirected catalogue`() = runTest {
        val start = "https://portal.example"
        val next = "https://next.example/"
        for (html in listOf(
            "<form action='/login'><input name='username'></form><input name='wd'>",
            "<form><input name='wd' type='hidden'><input name='quantity'></form>",
            "<form><input name='wd' form='another'></form>",
            "<form><input name='wd' disabled></form>",
            "<form><div hidden><input name='wd'></div></form>",
            "<form><input name='username'></form><form action='https://other.example'><input name='q'></form>",
            "<form><input name='qwe'></form><!-- <input name='wd'> -->"
        )) {
            val moving = MovingCatalogue(start, mapOf(
                start to CatalogueHop.Redirect(302, next),
                next to CatalogueHop.Page(html)
            ))
            val store = InMemoryVideoRootStore()
            assertNull(resolver(moving, store).resolve().root)
            assertNull(store.load())
            assertEquals(emptyList<String>(), moving.verified)
        }
    }

    @Test
    fun `cancellation cannot select a fallback root`() = runTest {
        val cancelled = kotlinx.coroutines.CancellationException("leave")
        val visited = mutableListOf<String>()
        val previous = VideoSiteRoot("https://previous.example", 10)
        val store = InMemoryVideoRootStore(previous)
        val fetcher = object : VideoPageFetcher {
            override suspend fun get(url: String): String {
                visited += url
                throw cancelled
            }
        }
        val failure = runCatching { resolver(fetcher, store).resolve() }.exceptionOrNull()
        // Coroutine stack-trace recovery can wrap the original cancellation.
        assertTrue(failure is kotlinx.coroutines.CancellationException)
        assertTrue(generateSequence(failure) { it.cause }.any { it === cancelled })
        assertEquals(listOf(ENTRY_URL), visited)
        assertEquals(previous, store.load())
    }

    @Test
    fun `a timeout during a move retains the last verified root without probing further`() = runTest {
        val previous = VideoSiteRoot("https://previous.example", 10)
        val store = InMemoryVideoRootStore(previous)
        val visited = mutableListOf<String>()
        val fetcher = object : VideoPageFetcher {
            override suspend fun get(url: String) = "<a href='https://start.example'>provider</a>"
            override suspend fun catalogueHop(url: String): CatalogueHop {
                visited += url
                if (visited.size == 1) return CatalogueHop.Redirect(308, "https://next.example")
                kotlinx.coroutines.delay(30_000)
                return CatalogueHop.Page(cataloguePage())
            }
        }
        val result = resolver(fetcher, store).resolve()
        assertEquals(VideoRootResolutionStatus.USING_CACHED_ROOT, result.status)
        assertEquals(previous, result.root)
        assertEquals(previous, store.load())
        assertEquals(listOf("https://start.example", "https://next.example"), visited)
    }

    private class FakePageFetcher(
        private val responses: Map<String, String> = emptyMap(),
        private val failures: Set<String> = emptySet()
    ) : VideoPageFetcher {
        val requestedUrls = mutableListOf<String>()

        override suspend fun get(url: String): String {
            requestedUrls += url
            if (url in failures) error("Network unavailable for $url")
            return responses[url] ?: error("No response for $url")
        }
    }

    private class InMemoryVideoRootStore(initial: VideoSiteRoot? = null) : VideoRootStore {
        private var root = initial

        override fun load(): VideoSiteRoot? = root

        override fun save(root: VideoSiteRoot) {
            this.root = root
        }
    }

    private companion object {
        const val ENTRY_URL = "https://rentry.la/88ys"
        fun cataloguePage(): String = "<form action=\"/search/\" method=\"post\"><input name=\"wd\" type=\"search\"></form>"
    }
}
