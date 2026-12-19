package com.lovelyreader.video

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ReceiverProgressTest {
    private val uri = "https://example.org/fixture.mp4"
    private fun sample(state: String, seconds: Int, track: String = uri) =
        parseDlnaPlaybackStatus(
            "<Response><CurrentTransportState>$state</CurrentTransportState></Response>",
            "<Response><TrackURI>$track</TrackURI><RelTime>00:01:$seconds</RelTime>" +
                "<TrackDuration>00:01:59</TrackDuration></Response>"
        )

    @Test fun receiverOnlyConfirmsOnceAndAdvancesAtTheEnd() {
        val progress = ReceiverProgress(uri)
        assertEquals(ReceiverStep.Waiting, progress.observe(sample("STOPPED", 59)))
        assertFalse(progress.started)
        assertEquals(ReceiverStep.Started, progress.observe(sample("PLAYING", 14)))
        assertEquals(ReceiverStep.Waiting, progress.observe(sample("PAUSED_PLAYBACK", 24)))
        assertEquals(ReceiverStep.Waiting, progress.observe(sample("PLAYING", 26)))
        assertEquals(ReceiverStep.Finished, progress.observe(sample("STOPPED", 59)))
    }

    @Test fun neverAdvanceOnTrackChangeMissingStatusOrManualStop() {
        for (next in listOf(
            sample("STOPPED", 42),
            sample("PLAYING", 59, "https://example.org/other.mp4"),
            sample("PLAYING", 59).copy(trackUri = null),
            parseDlnaPlaybackStatus("<NoStatus/>", "<Empty/>"),
            sample("PLAYING", 56).copy(transportStatus = "ERROR_OCCURRED")
        )) {
            val progress = ReceiverProgress(uri)
            assertEquals(ReceiverStep.Started, progress.observe(sample("PLAYING", 41)))
            assertEquals(ReceiverStep.Interrupted, progress.observe(next))
        }
    }

    @Test fun cancelledPreflightStaysCancelled() = runTest {
        val target = CastMediaTarget(uri,"video/mp4")
        try {
            CastMediaPreflight { throw CancellationException("user left") }.check(target)
            fail("cancellation swallowed")
        } catch (e: CancellationException) {
            assertEquals("user left", e.message)
        }
    }
}
