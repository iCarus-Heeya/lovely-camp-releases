package com.lovelyreader.ui.video

import android.content.Context
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import com.lovelyreader.video.MAX_VIDEO_POSITION_MS
import com.lovelyreader.video.VideoEpisode
import com.lovelyreader.video.VideoMediaLink
import com.lovelyreader.video.VideoSource
import com.lovelyreader.video.castMediaTarget
import java.security.MessageDigest
import kotlinx.coroutines.withTimeoutOrNull

/** On-device only. No page URLs, titles, episode ids, or user identifiers. */
internal class PlaybackHistory(
    private val now: () -> Long = System::currentTimeMillis,
    initial: String = "",
    private val persist: (String) -> Unit = {}
) {
    private data class Sample(val value: Int, val time: Long)
    private val scores = linkedMapOf<String, Sample>()
    private val week = 7L * 24 * 60 * 60 * 1000

    init {
        initial.lineSequence().take(64).forEach { line ->
            val fields = line.split(' ')
            if (fields.size != 3 || !fields[0].matches(Regex("[0-9a-f]{32}"))) return@forEach
            val value = fields[1].toIntOrNull() ?: return@forEach
            val time = fields[2].toLongOrNull() ?: return@forEach
            if (value in -6..6 && now() - time in 0..week) scores[fields[0]] = Sample(value, time)
        }
    }

    private fun key(source: VideoSource): String {
        val label = source.label.trim().lowercase()
        return MessageDigest.getInstance("SHA-256").digest(label.toByteArray()).take(16)
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    }

    private fun value(id: String): Int {
        val sample = scores[id] ?: return 0
        val age = now() - sample.time
        return when {
            age !in 0..week -> 0
            age > week / 2 -> sample.value / 2
            else -> sample.value
        }
    }

    fun rank(sources: List<VideoSource>): List<VideoSource> =
        sources.map { it to value(key(it)) }.sortedByDescending { it.second }.map { it.first }

    fun record(source: VideoSource, delta: Int) {
        if (source.label.isBlank()) return
        val id = key(source)
        val next = (value(id) + delta).coerceIn(-6, 6)
        scores.remove(id)
        scores[id] = Sample(next, now())
        while (scores.size > 64) scores.remove(scores.keys.first())
        persist(scores.entries.joinToString("\n") { (k,v) -> "$k ${v.value} ${v.time}" })
    }

    companion object {
        fun local(context: Context): PlaybackHistory {
            val prefs = context.getSharedPreferences("drama_route_quality", Context.MODE_PRIVATE)
            return PlaybackHistory(initial = prefs.getString("recent", "").orEmpty()) {
                prefs.edit().putString("recent", it).apply()
            }
        }
    }
}

/** One segment of intentional playback. Waiting before play, after a seek or during pause never qualifies. */
internal class PlaybackWaits {
    private var armed = false
    private var since: Long? = null
    private var previousWait: Long? = null
    private var repeated = false
    private var counted = false
    private var accumulated = 0L
    private var playingAt: Long? = null
    private var played = 0L
    var count = 0
        private set
    var generation = 0
        private set

    fun playing(now: Long) {
        finishWait(now)
        if (playingAt == null) playingAt = now
        armed = true
    }

    fun waiting(now: Long) {
        if (!armed || since != null) return
        stopClock(now)
        repeated = previousWait?.let { now - it in 0..60_000 } == true
        since = now
        generation++
    }

    fun interrupt(now: Long) {
        stopClock(now)
        finishWait(now)
        armed = false
        previousWait = null
        generation++
    }

    private fun stopClock(now: Long) {
        playingAt?.let { played += (now - it).coerceAtLeast(0) }
        playingAt = null
    }

    private fun finishWait(now: Long) {
        if (since == null) return
        tick(now)
        if (counted) {
            accumulated += currentMs(now)
            previousWait = now
        }
        since = null
        counted = false
        generation++
    }

    fun tick(now: Long) {
        if (!counted && currentMs(now) >= 400) {
            count++
            counted = true
        }
    }

    fun currentMs(now: Long) = since?.let { (now - it).coerceAtLeast(0) } ?: 0L
    fun totalMs(now: Long) = accumulated + if (counted) currentMs(now) else 0L
    fun playedMs(now: Long) = played + (playingAt?.let { (now - it).coerceAtLeast(0) } ?: 0)
    // Only a completed search consumes a wait. Closing help can resume an interrupted one.
    private var checkedGeneration = -1

    fun completeProbe(key: Int) {
        if (generation == key && since != null) checkedGeneration = key
    }

    fun canProbe(now: Long, sustainedShortfall: Boolean = false, networkFailure: Boolean = false) =
        since != null && generation != checkedGeneration && currentMs(now) >= when {
            networkFailure -> 0L
            sustainedShortfall -> 400L
            repeated -> 2_500L
            else -> 4_000L
        }
}

/** Only transport failures after real playback. Access, trust and renderer errors stay visible. */
internal fun recoverableTransport(code: Int, httpStatus: Int?): Boolean = when (code) {
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
        httpStatus in setOf(404, 408, 410, 500, 502, 503, 504)
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> true
    else -> false
}

internal fun PlaybackException.canRecoverTransport(): Boolean {
    val causes = generateSequence(cause) { it.cause }.take(10).toList()
    if (causes.any { it is javax.net.ssl.SSLException || it is java.security.cert.CertificateException }) return false
    val status = causes.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode
    return recoverableTransport(errorCode, status)
}

/** Media3 retries a timed-out HLS load with the same task ID. Other errors end our timer. */
internal fun isRetryingTimeout(error: java.io.IOException, wasCanceled: Boolean): Boolean {
    if (wasCanceled) return false
    val causes = generateSequence<Throwable>(error) { it.cause }.take(10).toList()
    if (causes.any { it is javax.net.ssl.SSLException || it is java.security.cert.CertificateException ||
            it is HttpDataSource.InvalidResponseCodeException }) return false
    return causes.any { it is java.net.SocketTimeoutException ||
        (it is HttpDataSource.HttpDataSourceException &&
            it.reason == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT) }
}

/** Only a failed media request can arm the READY clock check. A slow UI tick is not a stall. */
internal class InterruptedMediaClock {
    private var task: Long? = null
    private var endMs = 0L
    private var position = -1L
    private var since = 0L
    private var last = 0L
    val armed get() = task != null

    fun failure(id: Long, mediaEndMs: Long, error: java.io.IOException, cancelled: Boolean) {
        val http = error as? HttpDataSource.InvalidResponseCodeException
        val recoverable = isRetryingTimeout(error, cancelled) ||
            (!cancelled && http != null &&
                recoverableTransport(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, http.responseCode))
        if (!recoverable || id != task) reset()
        if (recoverable) {
            task = id
            endMs = mediaEndMs
        }
    }

    fun reset(id: Long? = null) {
        if (id != null && id != task) return
        task = null
        position = -1L
    }

    fun stoppedAt(ms: Long) = armed && position == ms && last - since >= 4_000L

    /** Called only while the foreground player reports active playback. */
    fun sample(now: Long, ms: Long): Long? {
        if (!armed) return null
        if (ms <= 0L || ms > endMs) {
            reset()
            return null
        }
        if (position != ms || now - last !in 0L..1_200L) since = now
        last = now
        position = ms
        return since.takeIf { stoppedAt(ms) }
    }
}

/** Distinguish a sustained shortfall from a single slow segment. */
internal class SegmentDelivery {
    private data class InFlight(val task: Long, val durationMs: Long, val startMs: Long)
    private var active: InFlight? = null
    private var slow = 0
    val fallingBehind get() = slow >= 2

    fun started(task: Long, mediaMs: Long, startMs: Long) {
        active = if (mediaMs in 300..30_000) InFlight(task, mediaMs, startMs) else null
    }

    fun finished(task: Long) {
        if (active?.task == task) active = null
    }

    // No second measurement is possible if a single transfer never completes. Only use
    // this evidence once playback has actually stopped, after a separate grace period.
    fun stalled(now: Long, speed: Float, waitMs: Long): Boolean {
        val loading = active ?: return false
        val elapsed = now - loading.startMs
        return waitMs >= 1_200L && elapsed >= 3_000L && speed > 0 &&
            elapsed * speed >= loading.durationMs * 2L
    }

    // The next segment can already have missed its playback budget before it finishes.
    // An isolated late request is insufficient. The caller also requires an actual stall.
    fun behind(now: Long, speed: Float): Boolean {
        if (fallingBehind) return true
        val loading = active ?: return false
        return slow > 0 && speed > 0 && (now - loading.startMs) * speed > loading.durationMs * 1.15
    }

    fun reset() {
        slow = 0
        active = null
    }
    fun sample(mediaMs: Long, downloadMs: Long, speed: Float) {
        if (mediaMs !in 300..30_000 || downloadMs <= 0 || speed <= 0) return
        slow = if (downloadMs * speed > mediaMs * 1.15) (slow + 1).coerceAtMost(2) else 0
    }
}

/** Keep the platform's memory limit and original start thresholds. Grow ahead only on unmetered VOD. */
internal fun bufferGoalSeconds(metered: Boolean, stalls: Int, speed: Float): Int {
    if (metered) return 50
    val goal = when {
        stalls >= 2 -> 90
        stalls == 1 -> 75
        else -> 50
    }
    return (goal * speed.coerceIn(1f, 2f)).toInt().coerceAtMost(90)
}

/** Allow one more rescue if a replacement breaks, without cycling through sources. */
internal class RecoveryWindow {
    private var last: Long? = null
    private var previous: Long? = null

    fun record(now: Long) {
        previous = last
        last = now
    }

    fun allows(now: Long, waitingMs: Long, networkStopped: Boolean): Boolean {
        val latest = last ?: return true
        if (now - latest >= 30_000) return true
        if (previous?.let { now - it < 30_000 } == true) return false
        return networkStopped || waitingMs >= 4_000
    }
}

/** A motionless timeline alone proves nothing. Confirm that a message to the playback
 * looper also went unanswered. A stale callback can only acknowledge its own probe.
 */
internal class PlaybackThreadWatch {
    private class Pulse : Runnable {
        @Volatile var answered = false
        override fun run() { answered = true }
    }
    private var pulse: Pulse? = null
    private var position = -1L
    private var since = 0L
    private var last = -1L

    fun reset() {
        pulse = null
        last = -1L
    }

    fun unresponsive(now: Long, positionMs: Long, post: (Runnable) -> Unit): Boolean {
        if (last < 0 || positionMs != position || now - last !in 0L..1_200L || pulse?.answered == true) {
            pulse = null
            since = now
            position = positionMs
        }
        last = now
        if (now - since < 1_200L) return false
        if (pulse == null) {
            val current = Pulse()
            pulse = current
            post(current)
        }
        return now - since >= 4_000L && pulse?.answered == false
    }
}

internal enum class SurfaceTransfer { Cancel, Reuse, Replace }

/** Await a potentially jammed playback looper without blocking UI or extending the search.
 * If the original recovers or the candidate becomes invalid, no output may be reassigned.
 */
internal suspend fun surfaceTransfer(
    remainingMs: Long,
    awaitResponse: suspend () -> Boolean,
    stillValid: () -> Boolean
): SurfaceTransfer {
    if (!stillValid()) return SurfaceTransfer.Cancel
    // Leave headroom for a final position check and release within the original deadline.
    val available = minOf(1_500L, remainingMs - 300L)
    if (available <= 0L) return SurfaceTransfer.Cancel
    val responded = withTimeoutOrNull(available) { awaitResponse() } == true
    return when {
        !stillValid() -> SurfaceTransfer.Cancel
        responded -> SurfaceTransfer.Reuse
        else -> SurfaceTransfer.Replace
    }
}

/** Keep a slow candidate's full budget until another route has actually been found. */
internal fun preferNextCandidate(elapsedMs: Long, bufferedMs: Long, alternativeFound: Boolean) =
    alternativeFound && elapsedMs >= 1_800L && bufferedMs <= 0L

internal data class RecoveryRoute(
    val token: Int,
    val source: VideoSource,
    val episode: VideoEpisode,
    val episodes: List<VideoEpisode>,
    val media: VideoMediaLink
)

internal fun compatibleRecoveryMedia(candidate: VideoMediaLink, playingUrl: String): Boolean {
    val target = castMediaTarget(candidate) ?: return false
    return target.url != playingUrl && target.contentType != "application/dash+xml"
}

// More conservative than manual source selection. Never equate an extra, recap or trailer with an episode.
private val plainEpisode = Regex("""^(?:第\s*|ep(?:isode)?\s*)?(\d+)\s*(?:集|话|回)?$""", RegexOption.IGNORE_CASE)
internal fun recoveryEpisode(current: VideoEpisode, candidates: List<VideoEpisode>): VideoEpisode? {
    val label = current.label.trim().takeIf { it.isNotEmpty() } ?: return null
    fun number(s: String) = plainEpisode.matchEntire(s.trim())?.groupValues?.get(1)?.toLongOrNull()
    val index = number(label)
    return candidates.singleOrNull {
        if (index == null) it.label.trim().equals(label, ignoreCase = true)
        else number(it.label) == index
    }
}

internal data class PlaybackPoint(val position: Long, val duration: Long, val seekableVod: Boolean) {
    fun eligible(): Boolean = seekableVod && duration in 1..MAX_VIDEO_POSITION_MS &&
        position > 0 && duration - position > 2_000

    fun accepts(candidate: PlaybackPoint): Boolean = eligible() && candidate.eligible() &&
        position == candidate.position &&
        kotlin.math.abs(duration - candidate.duration) <= (duration / 200).coerceIn(100L, 1_000L)
}
