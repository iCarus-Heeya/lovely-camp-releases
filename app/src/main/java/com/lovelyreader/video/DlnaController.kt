package com.lovelyreader.video

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.util.LinkedHashSet

/**
 * Small UPnP/DLNA control point. It finds MediaRenderers over SSDP and sends only
 * public media accepted by [castMediaTarget] to their AVTransport service.
 */
class DlnaController(
    context: Context,
    private val mediaPreflight: CastMediaPreflight = CastMediaPreflight()
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Serializes SetURI/Play/Stop with status reads so a canceled switch cannot race a command. */
    private val commandMutex = Mutex()
    private var ownedMedia: Pair<DlnaRenderer, CastMediaTarget>? = null

    private companion object {
        const val PLAYBACK_POLL_MILLIS = 1_500L
        const val START_CONFIRM_TIMEOUT_MILLIS = 30_000L
        const val MAX_SOAP_RESPONSE_BYTES = 512 * 1024
    }

    fun discover(onResult: (List<DlnaRenderer>, String) -> Unit): Job = scope.launch {
        val lock = (appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
            ?.createMulticastLock("lovely-reader-dlna")
            ?.apply { setReferenceCounted(false); acquire() }
        try {
            val locations = findRendererDescriptionUrls()
            val renderers = locations.mapNotNull(::fetchRenderer).distinctBy(DlnaRenderer::id)
            val message = dlnaDiscoveryMessage(locations.size, renderers.size)
            withContext(Dispatchers.Main) { onResult(renderers, message) }
        } catch (_: Exception) {
            withContext(Dispatchers.Main) {
                onResult(emptyList(), "搜索电视失败，请检查同一 Wi-Fi 后重试。")
            }
        } finally {
            if (lock?.isHeld == true) lock.release()
        }
    }

    /**
     * Sends a media URI to a renderer and returns once the renderer accepts both
     * SetAVTransportURI and Play. Acceptance is deliberately separate from
     * playback start. Call [watchPlayback] when automatic next-episode behavior
     * is desired.
     */
    suspend fun playOn(
        renderer: DlnaRenderer,
        target: CastMediaTarget,
        onMessage: (String) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        emitMessage(onMessage, CastReadinessCopy.CheckingMedia)
        if (mediaPreflight.check(target) != CastPreflightResult.Ready) {
            emitMessage(onMessage, CastReadinessCopy.MediaUnavailable)
            return@withContext false
        }
        emitMessage(onMessage, "正在向 ${renderer.friendlyName} 发送媒体地址…")
        try {
            commandMutex.withLock {
                currentCoroutineContext().ensureActive()
                postSoap(renderer, "SetAVTransportURI", dlnaSetTransportUriRequest(target.url, renderer.avTransportServiceType))
                ownedMedia = renderer to target
                currentCoroutineContext().ensureActive()
                emitMessage(onMessage, CastReadinessCopy.ReceiverPreparing)
                postSoap(renderer, "Play", dlnaPlayRequest(renderer.avTransportServiceType))
            }
            emitMessage(onMessage, "电视已接受播放请求，请稍候。")
            true
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emitMessage(onMessage, "电视未能播放此媒体地址，请换一个片源或使用系统镜像投屏。")
            false
        }
    }

    /**
     * Stops only the media URI owned by this caller. A stale stop request cannot
     * stop a later episode after the playback coroutine was canceled.
     */
    suspend fun stop(renderer: DlnaRenderer): Boolean = withContext(Dispatchers.IO) {
        try {
            commandMutex.withLock {
                currentCoroutineContext().ensureActive()
                val owned = ownedMedia ?: return@withLock true
                if (owned.first != renderer) return@withLock false
                val status = queryPlaybackStatus(renderer)
                if (!dlnaMediaUrisMatch(status.trackUri, owned.second.url)) {
                    if (status.trackUri == null && status.transportState != "NO_MEDIA_PRESENT") return@withLock false
                    ownedMedia = null
                    return@withLock true
                }
                currentCoroutineContext().ensureActive()
                postSoap(renderer, "Stop", dlnaStopRequest(renderer.avTransportServiceType))
                ownedMedia = null
                true
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Watches one renderer until a verified natural end. It reports the first
     * matching PLAYING state through onPlaying and returns true only after a
     * matching STOPPED state reaches the reported duration. Any unknown URI,
     * initial stop, transport error, or cancellation returns false.
     */
    suspend fun watchPlayback(
        renderer: DlnaRenderer,
        target: CastMediaTarget,
        onPlaying: () -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        var hadPlayingState = false
        var playingCallbackSent = false
        var lastPlayingStatus: DlnaPlaybackStatus? = null
        val startDeadlineNanos = System.nanoTime() + START_CONFIRM_TIMEOUT_MILLIS * 1_000_000L
        try {
            while (currentCoroutineContext().isActive) {
                val status = commandMutex.withLock {
                    currentCoroutineContext().ensureActive()
                    queryPlaybackStatus(renderer)
                }
                currentCoroutineContext().ensureActive()
                val uriMatches = dlnaMediaUrisMatch(status.trackUri, target.url)
                if (status.transportStatus == "ERROR_OCCURRED" ||
                    (hadPlayingState && status.trackUri != null && !uriMatches)) return@withContext false
                when (status.transportState) {
                    "PLAYING" -> if (uriMatches) {
                        hadPlayingState = true
                        lastPlayingStatus = status
                        if (!playingCallbackSent) {
                            playingCallbackSent = true
                            withContext(Dispatchers.Main.immediate) { onPlaying() }
                        }
                    }
                    "STOPPED" -> if (hadPlayingState) {
                        return@withContext isVerifiedDlnaNaturalEnd(
                            status,
                            target.url,
                            hadPlayingState,
                            lastPlayingStatus
                        )
                    }
                    "NO_MEDIA_PRESENT" -> return@withContext false
                    "ERROR_OCCURRED" -> return@withContext false
                }
                if (!hadPlayingState && System.nanoTime() >= startDeadlineNanos) {
                    return@withContext false
                }
                delay(PLAYBACK_POLL_MILLIS)
            }
            false
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    fun close() = scope.cancel()

    private fun findRendererDescriptionUrls(): Set<String> {
        val found = LinkedHashSet<String>()
        DatagramSocket().use { socket ->
            socket.soTimeout = 700
            dlnaDiscoverySearchTargets().forEach { target ->
                val request = ssdpSearchRequest(target).toByteArray(Charsets.UTF_8)
                socket.send(DatagramPacket(request, request.size, InetAddress.getByName("239.255.255.250"), 1900))
            }
            val deadline = System.currentTimeMillis() + 5_000
            val buffer = ByteArray(8_192)
            while (System.currentTimeMillis() < deadline) {
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val response = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                    dlnaDescriptionUrlFromSsdp(response)?.let(found::add)
                } catch (_: SocketTimeoutException) {
                    // Keep listening until the SSDP discovery window closes.
                }
            }
        }
        return found
    }

    private fun fetchRenderer(descriptionUrl: String): DlnaRenderer? = runCatching {
        val connection = (URL(descriptionUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 3_000
            readTimeout = 3_000
            requestMethod = "GET"
        }
        try {
            parseDlnaRendererDescription(descriptionUrl, connection.inputStream.use(::readBoundedUtf8))
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    private fun postSoap(renderer: DlnaRenderer, action: String, body: String): String {
        val connection = (URL(renderer.avTransportControlUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 8_000
            requestMethod = "POST"
            instanceFollowRedirects = false
            doOutput = true
            setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
            setRequestProperty("SOAPACTION", dlnaSoapAction(renderer.avTransportServiceType, action))
        }
        return try {
            connection.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(body) }
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("DLNA $action failed")
            }
            connection.inputStream.use(::readBoundedUtf8)
        } finally {
            connection.disconnect()
        }
    }

    private fun queryPlaybackStatus(renderer: DlnaRenderer): DlnaPlaybackStatus {
        val transport = postSoap(renderer, "GetTransportInfo", dlnaGetTransportInfoRequest(renderer.avTransportServiceType))
        val position = postSoap(renderer, "GetPositionInfo", dlnaGetPositionInfoRequest(renderer.avTransportServiceType))
        return parseDlnaPlaybackStatus(transport, position)
    }

    private suspend fun emitMessage(onMessage: (String) -> Unit, message: String) {
        withContext(Dispatchers.Main.immediate) { onMessage(message) }
    }

    private fun readBoundedUtf8(input: InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > MAX_SOAP_RESPONSE_BYTES) {
                throw IllegalStateException("DLNA 响应过大")
            }
            output.write(buffer, 0, count)
        }
        return String(output.toByteArray(), Charsets.UTF_8)
    }

}

internal fun ssdpSearchRequest(searchTarget: String): String =
    "M-SEARCH * HTTP/1.1\r\n" +
        "HOST: 239.255.255.250:1900\r\n" +
        "MAN: \"ssdp:discover\"\r\n" +
        "MX: 3\r\n" +
        "ST: $searchTarget\r\n\r\n"
