package com.lovelyreader.ui

import com.lovelyreader.domain.SearchResult
import com.lovelyreader.source.*
import com.lovelyreader.ui.video.scrubPosition
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CampRefreshTest {
    private val match = SearchResult("first", "长夏", "云", "https://example.org/1")

    @Test fun refusedSitesAreNotCrawledAgain() = runTest {
        for ((code, reason) in listOf(401 to "站点需要认证", 403 to "站点限制访问",
            404 to "站点入口已失效", 429 to "站点限制访问", 200 to "站点需要验证")) {
            var calls = 0
            val batch = collectNovelSearch(this, listOf("first"), 3000) { _, publish ->
                searchInteractive {
                    searchIndexPages("长夏", listOf("1","2","3"), publish) {
                        calls++
                        inspectInteractivePage(code, if (code == 200) "安全验证" else "")
                        listOf(match)
                    }
                }
            }
            assertEquals(1, calls)
            assertEquals(reason, batch.reasons["first"])
            assertTrue(batch.matches.isEmpty())
        }
    }

    @Test fun timeoutAndTlsFailureStopFurtherPages() = runTest {
        for (problem in listOf(SocketTimeoutException(), SSLHandshakeException("bad certificate"))) {
            var calls = 0
            val batch = collectNovelSearch(this, listOf("first"), 3000) { _, publish ->
                searchInteractive {
                    searchIndexPages("长夏", listOf("1","2","3"), publish) {
                        calls++
                        throw problem
                    }
                }
            }
            assertEquals(1, calls)
            assertEquals(sourceIssue(problem), batch.reasons["first"])
        }
    }

    @Test fun interruptedIndexRetainsTheFirstPageAndReportsFailure() = runTest {
        val reports = mutableListOf<List<SearchResult>>()
        val batch = collectNovelSearch(this, listOf("first"), 3000,
            report = { _, rows, _, _ -> reports += rows }) { _, publish ->
            searchInteractive {
                searchIndexPages("长夏", listOf("1","2","3"), publish) { page ->
                    if (page == "2") inspectInteractivePage(403, "")
                    check(page == "1")
                    listOf(match)
                }
            }
        }
        assertEquals(listOf(match), batch.matches)
        assertTrue(batch.completed.isEmpty())
        assertEquals(listOf(listOf(match), listOf(match)), reports)
        assertTrue(batch.reasons.getValue("first").contains("站点限制访问"))
    }

    @Test fun incompleteSearchIsNotReportedAsNoMatch() = runTest {
        val batch = collectNovelSearch(this, listOf("first"), 3000) { _, publish ->
            searchIndexPages("春", listOf("1","2"), publish) { page ->
                if (page == "2") throw SocketTimeoutException()
                listOf(match)
            }
        }
        assertEquals(setOf("first"), batch.failed)
        assertTrue(batch.matches.isEmpty())
        assertTrue(batch.reasons.getValue("first").contains("连接超时"))
    }

    @Test fun temporaryServerErrorGetsOneRetry() = runTest {
        var calls = 0
        assertEquals(listOf(match), searchInteractive {
            if (++calls == 1) inspectInteractivePage(503, "")
            listOf(match)
        })
        assertEquals(2, calls)
    }

    @Test fun categoryKeepsRefusalReason() = runTest {
        val result = receiveCategory(this, 500) {
            inspectInteractivePage(429, "")
            CategoryBrowseResult.Unsupported
        }
        assertEquals(CategoryBrowseResult.Failure("站点限制访问"), result)
    }

    @Test fun deadlineDoesNotWaitForBlockedCategoryOrAlterNewResults() = runTest {
        val owner = this
        val first = receiveCategory(owner, 180) {
            withContext(NonCancellable) { delay(3000) }
            CategoryBrowseResult.Success(listOf(match), false)
        }
        assertEquals(180L, testScheduler.currentTime)
        assertEquals(CategoryBrowseResult.Failure("请求超时"), first)
        val second = receiveCategory(owner, 180) { CategoryBrowseResult.Unsupported }
        assertEquals(CategoryBrowseResult.Unsupported, second)
        assertEquals(180L, testScheduler.currentTime)
    }

    @Test fun stopClosesDeliveryEvenWhenOldProviderReturnsLate() = runTest {
        val owner = this
        val replies = mutableListOf<String>()
        val job = launch {
            collectNovelSearch(owner, listOf("first"), 1200,
                report = { _, rows, _, _ -> replies.addAll(rows.map { it.title }) }) { _, emit ->
                emit(listOf(match))
                withContext(NonCancellable) { delay(800); emit(listOf(match.copy(title="过期"))) }
                emptyList()
            }
        }
        delay(50)
        job.cancelAndJoin()
        delay(1000)
        assertEquals(listOf("长夏"), replies)
    }

    @Test fun stoppedStatusDoesNotImplySuccessOrDiscardCount() {
        assertEquals("已停止 · 2 本", stoppedStatus("已找到 2 本"))
        assertEquals("找到 3 本", stoppedStatus("找到 3 本"))
        assertEquals(SiteState.Pending, siteState("已找到 3 本"))
        assertEquals(SiteState.Stopped, siteState(stoppedStatus("查询中")))
        assertEquals(SiteState.Ready, siteState("未匹配"))
        assertEquals(SiteState.Unavailable, siteState("保留 1 本 · 站点限制访问"))
        assertTrue(stoppedMessage(2).contains("2 本"))
    }

    @Test fun stoppedSummaryCountsAvailableBooksSeparately() {
        val sites = listOf(SiteState.Stopped, SiteState.Unavailable)
        assertTrue(sourceCaption(sites, false, 1).contains("保留 1 本"))
        assertFalse(sourceCaption(sites, false, 1).contains("0 个"))
        assertTrue(sourceCaption(sites + SiteState.Pending, true, 1).contains("1 站查询中"))
    }

    @Test fun returnToPassageSurvivesReflowAndChainedJumps() {
        val pages = intArrayOf(0, 80, 190, 340, 480)
        val origin = readingOrigin(null, 2, 4, pages, 280)!!
        assertEquals(2, origin.page(pages))
        val bigger = intArrayOf(0, 60, 120, 184, 246, 325)
        assertEquals(4, origin.page(bigger))
        assertSame(origin, readingOrigin(origin, 5, 1, bigger, null))
        assertNull(readingOrigin(origin, 1, 4, bigger, null))
        assertNull(readingOrigin(null, 2, 2, pages, null))
        assertEquals(0, origin.page(intArrayOf()))
    }

    @Test fun previewSkipsEmptyLinesAndHasABoundedLength() {
        assertEquals("风  月", pageExcerpt(" \n风\n\n月 "))
        assertEquals(132, pageExcerpt("页".repeat(2000)).length)
    }

    @Test fun thumbSeekIsRelativePreciseAndClamped() {
        assertEquals(90_000L, scrubPosition(30_000, 3_600_000, .5f))
        assertEquals(50_000L, scrubPosition(60_000, 120_000, -.25f))
        assertEquals(0L, scrubPosition(5_000, 120_000, -1f))
        assertEquals(9_000L, scrubPosition(6_000, 9_000, .8f))
        assertEquals(0L, scrubPosition(12_000, -1, .8f))
        assertEquals(17_000L, scrubPosition(17_000, 32_000, Float.NaN))
        assertEquals(Long.MAX_VALUE, scrubPosition(Long.MAX_VALUE - 1, Long.MAX_VALUE, 1f))
    }
}
