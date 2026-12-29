package com.lovelyreader.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SitePlayerFailureTest {
    private val unavailable = SitePlayerFailure(SitePlayerFailure.Stage.Provider, SitePlayerFailure.Kind.Http, 404)

    @Test
    fun `network and HTTP failures identify the failing stage without a URL`() {
        assertEquals("播放页面 · 域名解析失败（-2）", SitePlayerFailure(SitePlayerFailure.Stage.Entry, SitePlayerFailure.Kind.Network, -2).description())
        assertEquals("内嵌播放器 · 连接超时（-8）", SitePlayerFailure(SitePlayerFailure.Stage.Provider, SitePlayerFailure.Kind.Network, -8).description())
        assertEquals("内嵌播放器 · HTTP 403", SitePlayerFailure(SitePlayerFailure.Stage.Provider, SitePlayerFailure.Kind.Http, 403).description())
        assertEquals("播放页面 · 证书校验失败（3）", SitePlayerFailure(SitePlayerFailure.Stage.Entry, SitePlayerFailure.Kind.Certificate, 3).description())
    }

    @Test fun refreshOnlyOnceBeforeStartupAndWithoutChangingProgress() {
        fun check(request: SiteRequest = SiteRequest.Initial, active: Boolean = true, ready: Boolean = false,
                  started: Boolean = false, blocked: Boolean = false, probe: Boolean = false, position: Long = 0L) =
            canRefreshSiteStart(unavailable, request, active, ready, started, blocked, probe, position)
        assertTrue(check())
        assertFalse(check(request = SiteRequest.Automatic))
        assertFalse(check(request = SiteRequest.Manual))
        assertFalse(check(active = false))
        assertFalse(check(ready = true))
        assertFalse(check(started = true))
        assertFalse(check(blocked = true))
        assertFalse(check(probe = true))
        assertFalse(check(position = 1L))
        assertFalse(canRefreshSiteStart(null, SiteRequest.Initial, true, false, false, false, false, 0))
    }

    @Test fun refusalRateLimitCertificateAndRetryAfterCannotCauseAutomaticRequests() {
        for (status in listOf(404,408,410,500,502,503,504)) assertTrue(unavailable.copy(code = status).canRefresh())
        for (status in listOf(400,401,403,407,429,451,501)) assertFalse(unavailable.copy(code = status).canRefresh())
        assertFalse(unavailable.copy(code = 503, retryAfter = true).canRefresh())
        assertFalse(unavailable.copy(kind = SitePlayerFailure.Kind.Certificate, code = 3).canRefresh())
        val net = unavailable.copy(kind = SitePlayerFailure.Kind.Network)
        for (code in listOf(-2,-6,-7,-8)) assertTrue(net.copy(code = code).canRefresh())
        for (code in listOf(-1,-4,-5,-9,-11,-15,-16)) assertFalse(net.copy(code = code).canRefresh())
    }

    @Test fun chromiumCodesAreAllowListedAndNeverIncludeFreeText() {
        val parsed = SitePlayerFailure.Transport.parse("net::ERR_CONNECTION_RESET")
        assertEquals(SitePlayerFailure.Transport.ERR_CONNECTION_RESET, parsed)
        assertEquals(null, SitePlayerFailure.Transport.parse("net::ERR_CONNECTION_RESET https://secret.test/t?token=t"))
        assertEquals(null, SitePlayerFailure.Transport.parse("net::ERR_PRIVATE_DATA"))
        val failure = unavailable.copy(kind = SitePlayerFailure.Kind.Network, code = -1, transport = parsed)
        assertTrue(failure.canRefresh())
        assertTrue(failure.description().contains("连接被重置"))
        assertFalse(failure.copy(transport = SitePlayerFailure.Transport.ERR_BLOCKED_BY_CLIENT).canRefresh())
        assertFalse(failure.copy(code = -11).canRefresh())
    }

    @Test fun recentFailuresKeepOnlyBoundedTypedDataAndExpire() {
        val now = 500_000_000L
        val item = SiteIncident(now, SiteRequest.Initial, unavailable, SiteRequest.Automatic)
        val lines = (5L downTo 0L).map { item.copy(time = now - it) }
        assertEquals(lines.takeLast(4), SiteIncident.recent(lines.map { it.encode() }, now))
        assertTrue(SiteIncident.recent(listOf(item.encode()), now + 48 * 3_600_000L).isEmpty())
        assertTrue(SiteIncident.recent(listOf(item.encode()), now - 1).isEmpty())
        assertEquals(listOf(item), SiteIncident.recent(listOf("", "malformed", item.encode(),
            item.encode().replace("Initial", "https://secret.invalid")), now))
        assertTrue(item.summary().contains("自动刷新后收到画面"))
        assertFalse(item.summary().contains("已播放"))
    }

    @Test fun cachedScriptObservationsSurviveRestartWithoutGuessingWhenTimingIsUnavailable() {
        val now = 500_000_000L
        val saved = listOf(true, false, null).mapIndexed { index, observed ->
            SiteIncident(now - 3 + index, SiteRequest.Initial, unavailable.copy(cachedScript = observed),
                if (observed == true) SiteRequest.Automatic else null)
        }
        val restored = SiteIncident.recent(saved.map { it.encode() }, now)
        assertEquals(saved, restored)
        assertTrue(restored[0].summary().contains("观察到脚本缓存 · 自动刷新后收到画面"))
        assertTrue(restored[1].summary().contains("未观察到脚本缓存"))
        assertFalse(restored[2].summary().contains("缓存"))
        val invalid = saved.first().encode().substringBeforeLast('|') + "|untrusted"
        assertTrue(SiteIncident.recent(listOf(invalid), now).isEmpty())
    }

    @Test fun recoverableTransportIsPreservedButOfflineAndServerWaitAreFinal() {
        val network = unavailable.copy(kind = SitePlayerFailure.Kind.Network, code = -1,
            transport = SitePlayerFailure.Transport.ERR_CONNECTION_RESET, cachedScript = true)
        val incident = SiteIncident(100L, SiteRequest.Manual, network)
        assertEquals(incident, SiteIncident.recent(listOf(incident.encode()), 101L).single())
        assertFalse(network.copy(code = -2, transport = SitePlayerFailure.Transport.ERR_INTERNET_DISCONNECTED).canRefresh())
        assertFalse(network.copy(code = -6, transport = SitePlayerFailure.Transport.ERR_BLOCKED_BY_RESPONSE).canRefresh())
        val wait = incident.copy(failure = unavailable.copy(code = 503, retryAfter = true))
        val restored = SiteIncident.recent(listOf(wait.encode()), 101L).single()
        assertFalse(restored.failure.canRefresh())
        assertTrue(restored.summary().contains("服务器要求等待"))
    }
}
