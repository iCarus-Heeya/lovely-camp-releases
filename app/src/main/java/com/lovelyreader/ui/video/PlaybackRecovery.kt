package com.lovelyreader.ui.video

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Only the screen owns decoders. Never retain a player in the ViewModel or across activities. */
internal class StreamHandoff {
    private var pending: Pair<Int, NativeStream>? = null
    val swaps = RecoveryWindow()
    var surfaceGeneration = 0
        private set
    var freshOutputToken: Int? = null
        private set
    private val replacedUrls = mutableSetOf<String>()
    var previousCount = 0
        private set
    var previousMs = 0L
        private set
    var lastTransfer = ""
        private set
    fun take(token: Int): NativeStream? {
        val pair = pending ?: return null
        pending = null
        if (pair.first == token) return pair.second
        pair.second.release()
        return null
    }
    fun release() {
        pending?.second?.release()
        pending = null
    }

    suspend fun tryReplacement(
        context: Context, owner: DramaViewModel, monitor: StreamMonitor, token: Int,
        url: String, stillWaiting: () -> Boolean
    ) {
        val original = monitor.stream ?: return
        val point = original.point()
        if (!point.eligible() || !stillWaiting()) return
        val deadline = SystemClock.elapsedRealtime() + 9_000L
        val success = withTimeoutOrNull(9_000L) {
            val window = this
            val search = owner.newRecoverySearch(window) ?: return@withTimeoutOrNull false
            search.urls.addAll(replacedUrls)
            var reserve: Deferred<RecoveryRoute?>? = null
            try {
                while (stillWaiting()) {
                    val pendingRoute = reserve
                    val route = (if (pendingRoute == null) owner.findRecovery(token, url, search)
                        else pendingRoute.await()) ?: break
                    reserve = null
                    if (!stillWaiting() || original.point() != point) break
                    var candidate: NativeStream? = null
                    try {
                        val incoming = NativeStream.create(context, route.media.playbackUrl, point.position)
                        candidate = incoming
                        if (!stillWaiting() || original.point() != point) break
                        val next = incoming.player
                        next.playWhenReady = false
                        next.setPlaybackSpeed(original.player.playbackParameters.speed)
                        next.prepare()
                        val began = SystemClock.elapsedRealtime()
                        val ready = withTimeoutOrNull(4_500L) waitForBuffer@{
                            while (next.playerError == null && next.playbackState != Player.STATE_ENDED && stillWaiting()) {
                                if (next.playbackState == Player.STATE_READY && next.totalBufferedDuration >= 1_500L) {
                                    return@waitForBuffer next.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO)
                                }
                                val elapsed = SystemClock.elapsedRealtime() - began
                                if (elapsed >= 750 && next.totalBufferedDuration <= 0 && search.hasMore &&
                                    reserve == null && original.point() == point) {
                                    // Resolve only the next URL, never start a third decoder or parallel video.
                                    reserve = window.async { owner.findRecovery(token, url, search) }
                                }
                                val alternative = reserve
                                if (alternative != null && alternative.isCompleted &&
                                    preferNextCandidate(elapsed, next.totalBufferedDuration, alternative.await() != null)
                                ) return@waitForBuffer false
                                delay(100)
                            }
                            false
                        }
                        if (ready != true || !stillWaiting() || original.point() != point) continue
                        val transfer = surfaceTransfer(
                            deadline - SystemClock.elapsedRealtime(), original::awaitPlaybackThread
                        ) {
                            stillWaiting() && original.point() == point && next.playerError == null &&
                                next.playbackState == Player.STATE_READY && next.totalBufferedDuration >= 1_500L
                        }
                        if (transfer == SurfaceTransfer.Cancel) {
                            if (!stillWaiting() || original.point() != point) break
                            continue
                        }
                        val newToken = owner.commitRecovery(route, point, incoming.point()) ?: continue
                        pending = newToken to incoming
                        candidate = null
                        val lastSwap = SystemClock.elapsedRealtime()
                        swaps.record(lastSwap)
                        replacedUrls += url
                        previousCount += monitor.waits.count
                        previousMs += monitor.waits.totalMs(lastSwap)
                        lastTransfer = "上次自动换源 · 从 " + formatVideoTime(point.position) + " 续播"
                        incoming.buffer.goalSeconds = 50
                        monitor.handingOff = true
                        original.player.pause()
                        if (transfer == SurfaceTransfer.Replace) {
                            // A dead renderer would otherwise block PlayerView's synchronous
                            // detach, then block again on release. Retire only after commit.
                            monitor.foreground(false)
                            original.release()
                            // A codec that missed release can still own the old buffer queue.
                            // Reusing that Surface can fail inside MediaCodec.setOutputSurface.
                            surfaceGeneration++
                            freshOutputToken = newToken
                        }
                        return@withTimeoutOrNull true
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: IllegalStateException) {
                        // A second decoder may be unavailable. Preserve the stalled player and its position.
                    } catch (_: IllegalArgumentException) {
                        // Unsupported media must not replace an existing timeline.
                    } finally {
                        candidate?.release()
                    }
                }
            } finally {
                reserve?.cancel()
                search.cancel()
            }
            false
        }
        if (success != true && stillWaiting()) monitor.note = "没有找到能从当前位置续播的片源，已保留原线路。"
    }
}

@Composable
internal fun rememberStreamMonitor(
    stream: NativeStream?, token: Int, session: StreamHandoff,
    url: String?, owner: DramaViewModel?, casting: Boolean, allowRecovery: Boolean, helpOpen: Boolean
): StreamMonitor {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val monitor = remember(stream, token, session) { StreamMonitor(stream, session) { owner?.reportRoute(token, it) } }
    var resumed by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(monitor, lifecycle, casting) {
        val listener = LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            monitor.foreground(resumed && !casting)
        }
        lifecycle.addObserver(listener)
        stream?.player?.addListener(monitor)
        stream?.player?.addAnalyticsListener(monitor)
        monitor.foreground(resumed && !casting)
        onDispose {
            monitor.foreground(false)
            stream?.player?.removeAnalyticsListener(monitor)
            stream?.player?.removeListener(monitor)
            lifecycle.removeObserver(listener)
        }
    }
    LaunchedEffect(monitor, resumed, casting, allowRecovery, helpOpen) {
        if (!resumed || casting) return@LaunchedEffect
        val waits = monitor.waits
        var probe: Job? = null
        var probeGeneration = waits.generation
        while (isActive) {
            val now = SystemClock.elapsedRealtime()
            monitor.tick(now)
            val key = waits.generation
            if (key != probeGeneration || monitor.manipulating) {
                probe?.cancel()
                probe = null
                monitor.note = ""
            }
            if (allowRecovery && !helpOpen && stream != null && owner != null && url != null &&
                !monitor.manipulating && probe == null &&
                (monitor.networkStopped || waits.currentMs(now) > 0) &&
                waits.canProbe(now, monitor.shouldAccelerate(now), monitor.networkStopped) &&
                session.swaps.allows(now, waits.currentMs(now), monitor.networkStopped)
            ) {
                probeGeneration = key
                probe = launch {
                    session.tryReplacement(context, owner, monitor, token, url) {
                        isActive && waits.generation == key && resumed && !monitor.manipulating &&
                            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                            monitor.waitingForData(stream.player)
                    }
                    if (isActive) waits.completeProbe(key)
                }
            }
            // A terminal error has no incoming events to end its timer. Do not hide manual retry
            // or count time on the error panel once no verified alternative can take over.
            // A sheet temporarily suspends the check. Apply the user's final choice on dismissal.
            if (!helpOpen && monitor.networkStopped && probe?.isActive != true) monitor.finishFailureCheck()
            delay(if (waits.currentMs(now) > 0 || monitor.networkStopped) 100L else 400L)
        }
    }
    return monitor
}
