package com.lovelyreader.ui.video

import com.lovelyreader.video.VideoEpisode
import com.lovelyreader.video.VideoMediaLink
import com.lovelyreader.video.VideoPlaybackMode
import com.lovelyreader.video.VideoSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class PlaybackStabilityTest {
    @Test fun stillPositionRequiresAMissingPlaybackThreadReply() {
        val watch = PlaybackThreadWatch()
        val pulses = mutableListOf<Runnable>()
        repeat(10) { assertFalse(watch.unresponsive(it * 400L, 2_300) { pulses += it }) }
        assertTrue(watch.unresponsive(4_000, 2_300) { pulses += it })
        pulses.single().run()
        assertFalse(watch.unresponsive(4_100, 2_300) { pulses += it })
        repeat(20) { assertFalse(watch.unresponsive(4_200 + it * 400L, 2_300) { signal -> signal.run() }) }
    }

    @Test fun seekBackgroundAndLateUiSamplesInvalidateTheOldHeartbeat() {
        val watch = PlaybackThreadWatch()
        val probes = mutableListOf<Runnable>()
        fun checkAt(now: Long, position: Long) = watch.unresponsive(now, position) { probes += it }
        repeat(10) { assertFalse(checkAt(it * 400L, 2_300)) }
        assertFalse(checkAt(4_000, 5_000))
        assertFalse(checkAt(6_000, 5_000))
        watch.reset()
        repeat(10) { assertFalse(checkAt(8_000 + it * 400L, 5_000)) }
        probes.first().run()
        assertTrue(checkAt(12_000, 5_000))
        assertFalse(checkAt(12_100, 5_001))
        assertFalse(checkAt(18_000, 5_001))
    }

    @Test fun checkThePlaybackThreadEvenAfterATerminalNetworkError() = runTest {
        val result = surfaceTransfer(4_000, { true }, { true })
        assertEquals(SurfaceTransfer.Reuse, result)
        assertEquals(SurfaceTransfer.Cancel, surfaceTransfer(9_000, { error("stale") }, { false }))
    }

    @Test fun oldPlaybackProgressOrUserPauseCancelsAnAlreadyPreparedSwitch() = runTest {
        var position = 8_595L
        var playing = true
        val check = { playing && position == 8_595L }
        val advanced = surfaceTransfer(6_000, {
            delay(1_350)
            position = 9_088L
            true
        }, check)
        assertEquals(SurfaceTransfer.Cancel, advanced)
        position = 8_595L
        val paused = surfaceTransfer(6_000, {
            playing = false
            awaitCancellation()
        }, check)
        assertEquals(SurfaceTransfer.Cancel, paused)
    }

    @Test fun responsiveWorkerReusesTheSurfaceButUnresponsiveWorkerNeedsANewQueue() = runTest {
        assertEquals(SurfaceTransfer.Reuse, surfaceTransfer(7_000, { delay(1_499); true }, { true }))
        assertEquals(SurfaceTransfer.Replace, surfaceTransfer(7_000, { delay(1_501); true }, { true }))
        assertEquals(SurfaceTransfer.Replace, surfaceTransfer(7_000, { false }, { true }))
        assertEquals(SurfaceTransfer.Replace, surfaceTransfer(500, { delay(250); true }, { true }))
        assertEquals(SurfaceTransfer.Cancel, surfaceTransfer(300, { error("expired") }, { true }))
    }

    @Test fun leavingWhileAwaitingTheOldRendererNeverCommitsOrRetiresIt() = runTest {
        val started = CompletableDeferred<Unit>()
        var decision: SurfaceTransfer? = null
        val job = async {
            decision = surfaceTransfer(9_000, {
                started.complete(Unit)
                awaitCancellation()
            }, { true })
        }
        started.await()
        job.cancelAndJoin()
        assertNull(decision)
    }

    @Test fun stalledReadyRequiresAFailedSegmentFourSecondsAndContinuousSamples() {
        val clock = InterruptedMediaClock()
        repeat(20) { assertNull(clock.sample(it * 400L, 13_812L)) }
        clock.failure(7, 16_000L, java.net.SocketTimeoutException(), false)
        repeat(10) { assertNull(clock.sample(8_000 + it * 400L, 13_812L)) }
        clock.reset(8)
        assertEquals(8_000L, clock.sample(12_000L, 13_812L))
        assertTrue(clock.stoppedAt(13_812L))
        assertFalse(clock.stoppedAt(13_813L))
        assertNull(clock.sample(12_100L, 13_813L))
        assertNull(clock.sample(18_000L, 13_813L))
        assertNull(clock.sample(18_100L, 16_001L))
        assertFalse(clock.armed)
    }

    @Test fun successfulRetryCancellationAndTrustErrorsDisarmThePlaybackClock() {
        val clock = InterruptedMediaClock()
        val timeout = java.net.SocketTimeoutException()
        clock.failure(7, 16_000L, timeout, false)
        assertTrue(clock.armed)
        clock.reset(7)
        assertFalse(clock.armed)
        clock.failure(8, 16_000L, timeout, true)
        assertFalse(clock.armed)
        clock.failure(9, 16_000L, timeout, false)
        clock.failure(9, 16_000L, javax.net.ssl.SSLException(timeout), false)
        assertFalse(clock.armed)
        clock.failure(10, 16_000L, timeout, false)
        clock.reset()
        repeat(20) { assertNull(clock.sample(it * 400L, 13_812L)) }
    }

    @Test fun aRetriedTimeoutKeepsItsBudgetButCancellationAndTrustFailuresDoNot() {
        val timeout = java.net.SocketTimeoutException()
        val nested = java.io.IOException("request", timeout)
        assertTrue(isRetryingTimeout(nested, false))
        assertFalse(isRetryingTimeout(nested, true))
        assertFalse(isRetryingTimeout(java.io.IOException("unrelated"), false))
        val tls = javax.net.ssl.SSLException("certificate").apply { initCause(nested) }
        assertFalse(isRetryingTimeout(tls, false))
    }

    @Test fun aSingleUnfinishedSegmentNeedsBothRealStallAndMissedDownloadBudget() {
        val audio = SegmentDelivery()
        val video = SegmentDelivery()
        audio.started(12L, 2_000L, 100L)
        video.started(13L, 2_000L, 100L)
        video.finished(13L)
        audio.finished(13L)
        assertFalse(audio.stalled(4_099,1f,1_200))
        assertFalse(audio.stalled(4_100,1f,1_199))
        assertTrue(audio.stalled(4_100,1f,1_200))
        assertFalse(video.stalled(4_100,1f,1_200))
        assertFalse(audio.stalled(3_099,2f,2_000))
        assertTrue(audio.stalled(3_100,2f,2_000))
        audio.reset()
        assertFalse(audio.stalled(20_000,1f,5_000))
    }

    @Test fun aReplacementCanFailButShortWaitsNeverCycleThroughSources() {
        val window = RecoveryWindow()
        assertTrue(window.allows(0, 400, false))
        window.record(1_000)
        assertFalse(window.allows(2_000, 400, false))
        assertFalse(window.allows(9_000, 3_999, false))
        assertTrue(window.allows(9_001, 4_000, false))
        assertTrue(window.allows(9_001, 0, true))
        window.record(10_000)
        assertFalse(window.allows(30_999, 9_000, true))
        assertTrue(window.allows(31_000, 0, true))
        assertFalse(window.allows(31_000, 400, false))
        assertTrue(window.allows(40_000, 400, false))
    }

    @Test fun doNotAbandonABufferingRouteWithoutAnotherCandidate() {
        assertFalse(preferNextCandidate(4_000, 0, false))
        assertFalse(preferNextCandidate(1_799, 0, true))
        assertFalse(preferNextCandidate(3_000, 1, true))
        assertTrue(preferNextCandidate(1_800, 0, true))
    }

    @Test fun bufferImplementsMedia3StartupAndDoesNotRequireABackBuffer() {
        val buffer = StreamBuffer()
        val player = androidx.media3.exoplayer.analytics.PlayerId.UNSET
        assertEquals(0L,buffer.getBackBufferDurationUs(player))
        assertFalse(buffer.retainBackBufferFromKeyframe(player))
        assertEquals(50,buffer.goalSeconds)
    }

    @Test fun preparationPauseSeekAndBackgroundAreExcluded() {
        val waits = PlaybackWaits()
        waits.waiting(0)
        assertFalse(waits.canProbe(30_000))
        waits.playing(31_000)
        waits.interrupt(36_000)
        waits.waiting(36_001)
        waits.tick(60_000)
        assertEquals(0, waits.count)
        assertEquals(5_000L, waits.playedMs(60_001))
        waits.playing(61_000)
        waits.waiting(62_000)
        waits.waiting(63_000)
        assertTrue(waits.canProbe(66_000))
        val old = waits.generation
        waits.interrupt(66_050)
        assertFalse(waits.canProbe(99_999))
        assertNotEquals(old, waits.generation)
        assertEquals(4_050L, waits.totalMs(90_000))
    }

    @Test fun onlySustainedOrRepeatedUnderrunsTriggerRecovery() {
        val waits = PlaybackWaits()
        waits.playing(0)
        waits.waiting(300)
        waits.playing(650)
        assertEquals(0, waits.count)
        waits.waiting(1_000)
        waits.tick(1_400)
        assertFalse(waits.canProbe(4_999))
        assertTrue(waits.canProbe(5_000))
        waits.playing(5_100)
        waits.waiting(10_000)
        waits.tick(11_000)
        assertFalse(waits.canProbe(12_499))
        assertTrue(waits.canProbe(12_500))
        waits.playing(12_600)
        assertEquals(2, waits.count)
        assertEquals(6_700L, waits.totalMs(90_000))
        waits.waiting(80_000)
        assertFalse(waits.canProbe(83_000))
    }

    @Test fun historyIsLocalBoundedAndExpiresWithoutMovingTies() {
        var clock = 1000L
        var persisted = ""
        val routes = listOf("A", "B", "C").map { VideoSource(it, "sensitive title", "private-$it") }
        val history = PlaybackHistory({ clock }) { persisted = it }
        history.record(routes.first(), -3)
        history.record(routes.last(), 2)
        assertFalse(persisted.contains("sensitive"))
        assertFalse(persisted.contains("private"))
        val restored = PlaybackHistory({ clock }, "junk\n$persisted")
        assertEquals(listOf("C","B","A"), restored.rank(routes).map { it.id })
        clock += 8L * 86_400_000
        assertEquals(routes, restored.rank(routes))
        repeat(100) { history.record(VideoSource("a","t","new$it"),2) }
        assertEquals(64, persisted.lines().size)
    }

    @Test fun meteredTrafficNeverGetsAnExtraBufferBudget() {
        assertEquals(50, bufferGoalSeconds(true,5,2f))
        assertEquals(50, bufferGoalSeconds(false,0,1f))
        assertEquals(75, bufferGoalSeconds(false,1,1f))
        assertEquals(90, bufferGoalSeconds(false,2,1f))
        assertEquals(90, bufferGoalSeconds(false,1,2f))
    }

    @Test fun accelerateOnlyAfterRepeatedSlowSegmentsAndActualWaiting() {
        val segments = SegmentDelivery()
        val waits = PlaybackWaits()
        waits.playing(100)
        segments.sample(2000,3000,1f)
        assertFalse(segments.fallingBehind)
        segments.sample(2000,1900,1f)
        segments.sample(2000,1700,1.5f)
        assertFalse(segments.fallingBehind)
        segments.sample(2000,1700,1.5f)
        assertTrue(segments.fallingBehind)
        assertFalse(waits.canProbe(5000,segments.fallingBehind))
        waits.waiting(6000)
        assertFalse(waits.canProbe(6399,segments.fallingBehind))
        assertTrue(waits.canProbe(6400,segments.fallingBehind))
        segments.reset()
        assertFalse(waits.canProbe(7500,segments.fallingBehind))
    }

    @Test fun cancelledLookupCanResumeButCompletedAndStaleLookupsCannotConsumeAnotherWait() {
        val waits = PlaybackWaits()
        waits.playing(0)
        waits.waiting(100)
        val first = waits.generation
        assertTrue(waits.canProbe(500, sustainedShortfall = true))
        // An interrupted lookup doesn't complete. The same wait is eligible after dismissal.
        assertTrue(waits.canProbe(2_000, sustainedShortfall = true))
        waits.completeProbe(first)
        assertFalse(waits.canProbe(10_000))
        assertFalse(waits.canProbe(10_000, networkFailure = true))
        waits.playing(10_001)
        waits.waiting(11_000)
        waits.completeProbe(first)
        assertTrue(waits.canProbe(11_000, networkFailure = true))
        waits.interrupt(11_010)
        assertFalse(waits.canProbe(20_000, networkFailure = true))
    }

    @Test fun onlyTheCurrentLateRequestAfterAnotherSlowSegmentCanAccelerate() {
        val delivery = SegmentDelivery()
        delivery.started(1, 2_000, 100)
        assertFalse(delivery.behind(4_000, 1f))
        delivery.finished(1)
        delivery.sample(2_000, 3_900, 1f)
        delivery.started(2, 2_000, 4_000)
        assertFalse(delivery.behind(6_300, 1f))
        assertTrue(delivery.behind(6_301, 1f))
        assertTrue(delivery.behind(5_200, 2f))
        delivery.finished(1)
        assertTrue(delivery.behind(6_301, 1f))
        delivery.finished(2)
        assertFalse(delivery.behind(7_000, 1f))
        delivery.started(3, 0, 7_000)
        assertFalse(delivery.behind(11_000, 1f))
        delivery.started(4, 2_000, 8_000)
        delivery.reset()
        assertFalse(delivery.behind(14_000, 1f))
    }

    @Test fun aTransportFailureNeedsPriorPlaybackAndMustRespectInterruption() {
        val waits = PlaybackWaits()
        waits.waiting(9)
        assertFalse(waits.canProbe(120, networkFailure = true))
        waits.playing(200)
        waits.waiting(500)
        assertTrue(waits.canProbe(501, networkFailure = true))
        assertFalse(waits.canProbe(501))
        waits.interrupt(600)
        assertFalse(waits.canProbe(601, networkFailure = true))
    }

    @Test fun onlyRouteLevelTransportErrorsCanRequestRecovery() {
        val http = androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        for (status in listOf(404, 408, 410, 500, 502, 503, 504)) assertTrue(recoverableTransport(http, status))
        for (status in listOf(null, 401, 403, 407, 429, 451)) assertFalse(recoverableTransport(http, status))
        assertTrue(recoverableTransport(androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT, null))
        assertFalse(recoverableTransport(androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED, null))
    }

    @Test fun requireAnUnambiguousEpisodeAndAvoidSpecials() {
        val current = VideoEpisode("a","x","第07集","",0,"title")
        val good = current.copy(label="EP7")
        val extra = current.copy(label="第7集预告")
        assertEquals(good, recoveryEpisode(current, listOf(extra,good)))
        assertNull(recoveryEpisode(current, listOf(extra)))
        assertNull(recoveryEpisode(current, listOf(good,good.copy(label="07"))))
        assertNull(recoveryEpisode(current, listOf(current.copy(label="第8集"))))
        assertNull(recoveryEpisode(current.copy(label=""), listOf(current.copy(label=""))))
    }

    @Test fun rejectWebEncryptedUnsupportedDuplicateOrNonPublicMedia() {
        val url = "https://media.example/a.m3u8"
        val media = VideoMediaLink("https://media.example/b.m3u8")
        assertTrue(compatibleRecoveryMedia(media, url))
        assertFalse(compatibleRecoveryMedia(media, media.playbackUrl))
        assertFalse(compatibleRecoveryMedia(media.copy(isEncrypted=true),url))
        assertFalse(compatibleRecoveryMedia(media.copy(playbackMode=VideoPlaybackMode.SITE_PLAYER),url))
        assertFalse(compatibleRecoveryMedia(media.copy(playbackUrl="https://127.0.0.1/v.mp4"),url))
        assertFalse(compatibleRecoveryMedia(media.copy(playbackUrl="https://media.example/b.mpd"),url))
    }

    @Test fun recoveryAndReopeningKeepTheSameUnfinishedFinalScene() {
        val point = PlaybackPoint(118_221L,120_500L,true)
        assertEquals(point.position, safeResumePositionMillis(point.position, point.duration))
        assertTrue(point.accepts(point.copy(duration=120_498)))
        assertFalse(point.accepts(point.copy(position=0)))
        assertFalse(point.accepts(point.copy(position=118_220)))
        assertFalse(point.accepts(point.copy(seekableVod=false)))
        assertFalse(point.accepts(point.copy(duration=124_000)))
        assertFalse(point.copy(duration=0L).eligible())
        assertFalse(point.copy(position=0L).eligible())
        assertFalse(point.copy(position=120_000L).eligible())
    }
}
