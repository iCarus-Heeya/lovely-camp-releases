package com.lovelyreader.ui.video

import android.content.Context
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.upstream.DefaultAllocator
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** ExoPlayer calls this on its internal playback thread. Keep its byte limits and start/restart policy. */
internal class StreamBuffer : DefaultLoadControl(
    DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE), 90_000, 90_000,
    DEFAULT_BUFFER_FOR_PLAYBACK_MS, DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
    DEFAULT_TARGET_BUFFER_BYTES, DEFAULT_PRIORITIZE_TIME_OVER_SIZE_THRESHOLDS,
    DEFAULT_BACK_BUFFER_DURATION_MS, DEFAULT_RETAIN_BACK_BUFFER_FROM_KEYFRAME
) {
    @Volatile var goalSeconds = 50

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean =
        parameters.bufferedDurationUs < goalSeconds * 1_000_000L && super.shouldContinueLoading(parameters)
}

internal class NativeStream private constructor(
    context: Context,
    val buffer: StreamBuffer,
    val player: ExoPlayer
) {
    companion object {
        // The builder loads renderer classes and creates the playback thread. Construct off
        // the UI thread, but bind all Player calls (including cancellation cleanup) to main.
        suspend fun create(context: Context, url: String, startAt: Long = 0L): NativeStream {
            check(Looper.myLooper() == Looper.getMainLooper())
            val app = context.applicationContext
            var pending: ExoPlayer? = null
            try {
                val buffer = withContext(Dispatchers.Default) {
                    val buffer = StreamBuffer().apply { if (startAt > 0) goalSeconds = 5 }
                    pending = ExoPlayer.Builder(app)
                        .setLooper(Looper.getMainLooper())
                        .setLoadControl(buffer)
                        // Bound teardown if a codec hangs between the looper check and detach.
                        .setDetachSurfaceTimeoutMs(500L)
                        .setReleaseTimeoutMs(250L)
                        .build()
                    buffer
                }
                val player = checkNotNull(pending)
                val item = MediaItem.fromUri(url)
                if (startAt > 0L) {
                    player.setSeekParameters(SeekParameters.EXACT)
                    player.setMediaItem(item, startAt)
                } else player.setMediaItem(item)
                return NativeStream(app, buffer, player).also { pending = null }
            } finally {
                // withContext can discard a successful result on prompt cancellation.
                pending?.release()
            }
        }
    }

    // A stalled playback looper cannot acknowledge clearVideoSurface(). Let it drain
    // off the UI path before replacing the view's player. A dead looper has a deadline.
    suspend fun awaitPlaybackThread(): Boolean =
        suspendCancellableCoroutine { continuation ->
            val handler = Handler(player.playbackLooper)
            val signal = Runnable { continuation.resume(true) }
            continuation.invokeOnCancellation { handler.removeCallbacks(signal) }
            if (!handler.post(signal)) continuation.resume(false)
        }

    fun release() {
        if (!player.isReleased) player.release()
    }

    private val connectivity = context.applicationContext.getSystemService(ConnectivityManager::class.java)
    private var limitedSince: Long? = null
    private var checkedAt = -1L
    private var metered = true

    fun point() = PlaybackPoint(
        player.currentPosition, player.duration,
        player.isCurrentMediaItemSeekable && !player.isCurrentMediaItemLive &&
            !player.isCurrentMediaItemDynamic && !player.isPlayingAd
    )

    fun bitrates(): List<Int> = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
        .flatMap { group -> (0 until group.length).filter { group.isTrackSupported(it) }
            .map { group.getTrackFormat(it).bitrate }.filter { it > 0 } }.distinct().sorted()

    fun adapt(monitor: StreamMonitor, now: Long) {
        if (player.isCurrentMediaItemLive || !player.playWhenReady || !monitor.started) return
        if (checkedAt == -1L || now - checkedAt >= 10_000) {
            metered = runCatching { connectivity?.isActiveNetworkMetered != false }.getOrDefault(true)
            checkedAt = now
        }
        buffer.goalSeconds = bufferGoalSeconds(metered, monitor.waitCount, player.playbackParameters.speed)
        val waiting = monitor.waits.currentMs(now)
        // Let Media3 handle normal adaptive playback. A sustained stall may need a temporary lower ceiling.
        if (waiting >= 1_200 && limitedSince == null) {
            val current = player.videoFormat?.bitrate ?: return
            val lower = bitrates().filter { it < current }
            if (lower.isEmpty()) return
            val affordable = (monitor.bandwidth * 0.72 / player.playbackParameters.speed).toLong()
            val ceiling = lower.lastOrNull { it <= affordable } ?: lower.first()
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setMaxVideoBitrate(ceiling).build()
            limitedSince = now
        } else if (limitedSince != null) {
            if (waiting > 0) limitedSince = now
            if (now - checkNotNull(limitedSince) >= 30_000 && player.totalBufferedDuration >= 12_000) {
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setMaxVideoBitrate(Int.MAX_VALUE).build()
                limitedSince = null
            }
        }
    }
}

/** Event counters never retain request URLs, server responses or exception messages. */
internal class StreamMonitor(
    val stream: NativeStream?,
    private val session: StreamHandoff,
    private val evidence: (Int) -> Unit
) : Player.Listener, AnalyticsListener {
    val waits = PlaybackWaits()
    val waitCount get() = session.previousCount + waits.count
    private val delivery = SegmentDelivery()
    private val audioDelivery = SegmentDelivery()
    private val interruptedClock = InterruptedMediaClock()
    private val threadWatch = PlaybackThreadWatch()
    var unresponsive by mutableStateOf(false)
        private set
    var clockStalled by mutableStateOf(false)
        private set

    private fun clearClock() {
        threadWatch.reset()
        unresponsive = false
        interruptedClock.reset()
        clockStalled = false
    }

    // Set only after the owner accepts the replacement. A programmatic pause
    // on this outgoing player must not reveal the incoming player's controls.
    var handingOff = false
    var manipulating = false
    private val created = SystemClock.elapsedRealtime()
    var started = false
        private set
    private var firstFrame: Long? = null
    private var drops = 0
    private var segmentRate = 0L
    private var failures = 0
    private var fatal = false
    private var failedRequest by mutableStateOf<PlaybackException?>(null)
    val networkStopped: Boolean get() = failedRequest != null

    fun finishFailureCheck() {
        if (failedRequest == null) return
        failedRequest = null
        waits.interrupt(SystemClock.elapsedRealtime())
    }

    fun manualRetry() {
        clearClock()
        failedRequest = null
        delivery.reset()
        audioDelivery.reset()
        note = ""
        waits.interrupt(SystemClock.elapsedRealtime())
    }
    private var credited = false
    private var penalties = 0
    private var foreground = false
    private var webPlaying = false
    private var webFailure: SitePlayerFailure? = null
    var bandwidth = 0L
        private set
    var note = ""

    fun webFailure(failure: SitePlayerFailure) { webFailure = failure }
    fun clearWebFailure() { webFailure = null }

    // A decoded frame can arrive before the user presses play, or without the JS bridge.
    fun webFrameReady() {
        clearWebFailure()
        if (firstFrame == null) firstFrame = SystemClock.elapsedRealtime() - created
    }

    fun foreground(active: Boolean) {
        foreground = active
        val now = SystemClock.elapsedRealtime()
        if (!active) {
            clearClock()
            failedRequest = null
            delivery.reset()
            audioDelivery.reset()
            waits.interrupt(now)
        }
        else if (stream?.player?.isPlaying == true || webPlaying) playing(now)
    }

    private fun playing(now: Long) {
        started = true
        failedRequest = null
        waits.playing(now)
    }

    fun waitingForData(player: Player): Boolean = foreground && player.playWhenReady &&
        player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
        (player.playbackState == Player.STATE_BUFFERING ||
            (clockStalled && player.isPlaying && interruptedClock.stoppedAt(player.currentPosition)) ||
            (failedRequest != null && player.playerError === failedRequest))

    fun webEvent(signal: String) {
        val now = SystemClock.elapsedRealtime()
        webPlaying = signal == "playing"
        if (!foreground) return
        when (signal) {
            "playing" -> {
                if (firstFrame == null) firstFrame = now - created
                playing(now)
            }
            "waiting" -> waits.waiting(now)
            "idle" -> waits.interrupt(now)
        }
    }

    override fun onEvents(player: Player, events: Player.Events) {
        val now = SystemClock.elapsedRealtime()
        if (!foreground) return
        if (events.contains(Player.EVENT_POSITION_DISCONTINUITY)) {
            clearClock()
            waits.interrupt(now)
            delivery.reset()
            audioDelivery.reset()
            failedRequest = null
        }
        if (player.playerError !== failedRequest || !player.playWhenReady) failedRequest = null
        if (!player.isPlaying || manipulating) clearClock()
        when {
            clockStalled && interruptedClock.stoppedAt(player.currentPosition) -> Unit
            waitingForData(player) -> waits.waiting(now)
            player.isPlaying -> playing(now)
            else -> waits.interrupt(now)
        }
    }

    override fun onRenderedFirstFrame() {
        if (firstFrame == null) firstFrame = SystemClock.elapsedRealtime() - created
    }

    override fun onPlayerError(error: PlaybackException) {
        clearClock()
        if (foreground && !fatal) evidence(-3)
        fatal = true
        failedRequest = error.takeIf {
            foreground && started && !manipulating && stream?.point()?.eligible() == true && it.canRecoverTransport()
        }
        // A terminal callback may precede the state update. Use the same error
        // identity and keep the generation alive until the foreground check.
        if (failedRequest != null) waits.waiting(SystemClock.elapsedRealtime())
    }

    override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
        if (foreground) drops += droppedFrames
    }

    override fun onBandwidthEstimate(
        eventTime: AnalyticsListener.EventTime, totalLoadTimeMs: Int, totalBytesLoaded: Long, bitrateEstimate: Long
    ) {
        if (bitrateEstimate > 0) bandwidth = bitrateEstimate
    }

    private fun behind(now: Long): Boolean {
        val speed = stream?.player?.playbackParameters?.speed ?: return false
        return delivery.behind(now, speed) || audioDelivery.behind(now, speed)
    }

    fun shouldAccelerate(now: Long): Boolean {
        val native = stream ?: return false
        val speed = native.player.playbackParameters.speed
        val waitMs = waits.currentMs(now)
        if (audioDelivery.behind(now, speed) || audioDelivery.stalled(now, speed, waitMs)) return true
        return (delivery.behind(now, speed) || delivery.stalled(now, speed, waitMs)) &&
            native.bitrates().size <= 1
    }

    private fun MediaLoadData.segmentTracker(): SegmentDelivery? {
        if (dataType != C.DATA_TYPE_MEDIA || mediaStartTimeMs < 0 || mediaEndTimeMs <= mediaStartTimeMs) return null
        return when (trackType) {
            C.TRACK_TYPE_AUDIO -> audioDelivery
            C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_UNKNOWN, C.TRACK_TYPE_DEFAULT -> delivery
            else -> null
        }
    }

    private fun finishLoad(task: Long) {
        delivery.finished(task)
        audioDelivery.finished(task)
    }

    override fun onLoadStarted(
        eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo, mediaLoadData: MediaLoadData
    ) {
        if (!foreground) return
        mediaLoadData.segmentTracker()?.started(loadEventInfo.loadTaskId, mediaLoadData.mediaEndTimeMs - mediaLoadData.mediaStartTimeMs,
            loadEventInfo.elapsedRealtimeMs)
    }

    override fun onLoadCanceled(
        eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo, mediaLoadData: MediaLoadData
    ) {
        interruptedClock.reset(loadEventInfo.loadTaskId)
        finishLoad(loadEventInfo.loadTaskId)
    }

    override fun onLoadError(
        eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo,
        mediaLoadData: MediaLoadData, error: IOException, wasCanceled: Boolean
    ) {
        if (foreground && started && !manipulating && stream?.player?.isPlaying == true && mediaLoadData.segmentTracker() != null) {
            interruptedClock.failure(loadEventInfo.loadTaskId, mediaLoadData.mediaEndTimeMs, error, wasCanceled)
        }
        if (!isRetryingTimeout(error, wasCanceled)) finishLoad(loadEventInfo.loadTaskId)
        if (foreground && !wasCanceled) failures++
    }

    override fun onLoadCompleted(
        eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo, mediaLoadData: MediaLoadData
    ) {
        interruptedClock.reset(loadEventInfo.loadTaskId)
        finishLoad(loadEventInfo.loadTaskId)
        if (!foreground || stream == null) return
        val tracker = mediaLoadData.segmentTracker() ?: return
        val mediaMs = mediaLoadData.mediaEndTimeMs - mediaLoadData.mediaStartTimeMs
        if (tracker === delivery && mediaMs in 300..30_000 && loadEventInfo.bytesLoaded > 0L) {
            segmentRate = loadEventInfo.bytesLoaded * 8_000L / mediaMs
        }
        tracker.sample(mediaMs, loadEventInfo.loadDurationMs, stream.player.playbackParameters.speed)
    }

    fun tick(now: Long) {
        if (!foreground) return
        val player = stream?.player
        if (player != null && player.isPlaying && !manipulating && player.playerError == null && !interruptedClock.armed) {
            unresponsive = threadWatch.unresponsive(now, player.currentPosition) { signal ->
                Handler(player.playbackLooper).post(signal)
            }
        } else {
            threadWatch.reset()
            unresponsive = false
        }
        if (player != null && (interruptedClock.armed || clockStalled)) {
            val eligible = player.isPlaying && !manipulating && player.playerError == null
            val stoppedSince = if (eligible) interruptedClock.sample(now, player.currentPosition) else null
            if (!eligible) interruptedClock.reset()
            if (stoppedSince != null && !clockStalled) {
                clockStalled = true
                waits.waiting(stoppedSince)
            } else if (clockStalled && stoppedSince == null) {
                clockStalled = false
                if (eligible) waits.playing(now) else waits.interrupt(now)
            }
        }
        waits.tick(now)
        if (!credited && waits.playedMs(now) >= 20_000 && waits.totalMs(now) < 1_500 && !fatal) {
            credited = true
            evidence(2)
        }
        val penalty = when {
            waits.count >= 3 || waits.totalMs(now) >= 8_000 -> 2
            waits.count >= 2 || waits.totalMs(now) >= 3_000 ||
                (behind(now) && waits.currentMs(now) >= 400) -> 1
            else -> 0
        }
        if (penalty > penalties) {
            evidence(-3)
            penalties = penalty
        }
        stream?.adapt(this, now)
    }

    fun summary(): List<String> {
        val now = SystemClock.elapsedRealtime()
        fun seconds(ms: Long) = String.format(Locale.ROOT, "%.1f 秒", ms / 1000.0)
        fun rate(bps: Long) = if (bps <= 0) "待测" else String.format(Locale.ROOT, "%.2f Mbps", bps / 1_000_000.0)
        val elapsed = "中途等待 $waitCount 次 · 共 ${seconds(session.previousMs + waits.totalMs(now))}"
        val first = firstFrame?.let { "首帧 ${seconds(it)}" } ?: "等待画面"
        val native = stream ?: return listOfNotNull(
            "网页播放 · $first",
            if (started) elapsed else "尚未收到网页的播放信号",
            webFailure?.let { "网页错误：${it.description()}" },
            "仅统计网页上报的等待。无法核对进度时保留当前线路。"
        )
        val player = native.player
        val declaredRate = player.videoFormat?.bitrate?.toLong() ?: 0L
        val bitrate = if (declaredRate > 0L) declaredRate else segmentRate
        val rateLabel = if (declaredRate > 0L || segmentRate == 0L) "视频码率" else "分片约"
        val modes = native.bitrates().size
        val mode = when {
            modes > 1 -> "$modes 档可选"
            player.videoSize.height > 0 -> "${player.videoSize.width} × ${player.videoSize.height}"
            modes == 1 -> "单档画质"
            else -> "画质信息未知"
        }
        val reason = when {
            note.isNotBlank() -> note
            networkStopped -> "当前线路中断，可重试或更换片源。"
            clockStalled -> "分片加载失败，播放进度已停住。可重试或换源。"
            unresponsive -> "播放器未响应，可在当前片源重试。"
            failures > 0 -> "有分片请求失败，可试同集其他片源。"
            audioDelivery.stalled(now, player.playbackParameters.speed, waits.currentMs(now)) -> "音频分片长时间未加载完，可重试或换源。"
            delivery.stalled(now, player.playbackParameters.speed, waits.currentMs(now)) -> "视频分片长时间未加载完，可重试或换源。"
            behind(now) -> "连续两个分片下载偏慢，可降倍速或换源。"
            waits.count > 0 && bandwidth > 0 && bandwidth < bitrate * player.playbackParameters.speed ->
                "估算网速低于当前播放所需，可降倍速或换源。"
            drops >= 12 && waitCount == 0 -> "有画面掉帧，尚未检测到中途缓冲。"
            else -> ""
        }
        return listOf(
            "本机播放 · $mode · $first", elapsed,
            "已缓冲 ${seconds(player.totalBufferedDuration)} · 目标上限 ${native.buffer.goalSeconds} 秒",
            "估算网速 ${rate(bandwidth)} · $rateLabel ${rate(bitrate)}",
            "请求出错 $failures 次 · 掉帧 $drops 帧", session.lastTransfer, reason
        ).filter { it.isNotEmpty() }
    }
}
