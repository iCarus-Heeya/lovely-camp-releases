package com.lovelyreader.video

import android.content.Context
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.cast.framework.SessionManagerListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Owns the Cast session listener and transfers only media accepted by
 * [castMediaTarget]. A failed transfer never stops local playback.
 */
class VideoCastController(
    context: Context,
    private val mediaPreflight: CastMediaPreflight = CastMediaPreflight()
) {
    private val castContext = sharedCastContext(context.applicationContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var registered = false
    private var request: CastRequest? = null
    private var pendingLoadId: String? = null
    /** The last media this controller successfully loaded on the receiver. */
    private var ownedRemotePlayback: OwnedRemotePlayback? = null
    private var requestGeneration = 0
    private var preflightJob: Job? = null
    private var attachedRemoteClient: RemoteMediaClient? = null
    private var completionDelivered = false
    private var failureDelivered = false

    private val _connectionActive = MutableStateFlow(false)

    /** True while a Google Cast session is connected, independent of the current episode. */
    val connectionActive: StateFlow<Boolean> = _connectionActive.asStateFlow()

    val isAvailable: Boolean
        get() = castContext != null

    val isConnected: Boolean
        get() = castContext?.sessionManager?.currentCastSession?.isConnected == true

    private val remoteMediaListener = object : RemoteMediaClient.Listener {
        override fun onStatusUpdated() {
            inspectRemoteStatus()
        }

        override fun onMetadataUpdated() = Unit
        override fun onQueueStatusUpdated() = Unit
        override fun onPreloadStatusUpdated() = Unit
        override fun onSendingRemoteMediaRequest() = Unit
        override fun onAdBreakStatusUpdated() = Unit
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) {
            _connectionActive.value = true
            attachRemoteClient(session.remoteMediaClient)
            request?.onMessage?.invoke("已连接电视，正在检查媒体地址…")
            loadCurrentMedia(session)
        }

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
            _connectionActive.value = true
            attachRemoteClient(session.remoteMediaClient)
            loadCurrentMedia(session)
        }

        override fun onSessionEnded(session: CastSession, error: Int) {
            val hadRemotePlayback = ownedRemotePlayback?.sessionId == session.sessionId
            val currentSession = castContext?.sessionManager?.currentCastSession
            val isCurrentSession = currentSession == null || currentSession.sessionId == session.sessionId
            if (isCurrentSession) {
                _connectionActive.value = false
                if (attachedRemoteClient === session.remoteMediaClient) attachRemoteClient(null)
                ownedRemotePlayback = null
                pendingLoadId = null
            }
            if (hadRemotePlayback && isCurrentSession) {
                request?.onMessage?.invoke("投屏已结束，正在继续使用手机播放。")
            }
        }

        override fun onSessionSuspended(session: CastSession, reason: Int) {
            val hadRemotePlayback = ownedRemotePlayback?.sessionId == session.sessionId
            val currentSession = castContext?.sessionManager?.currentCastSession
            val isCurrentSession = currentSession == null || currentSession.sessionId == session.sessionId
            if (isCurrentSession) {
                _connectionActive.value = false
                if (attachedRemoteClient === session.remoteMediaClient) attachRemoteClient(null)
                ownedRemotePlayback = null
                pendingLoadId = null
            }
            if (hadRemotePlayback && isCurrentSession) {
                request?.onMessage?.invoke("投屏连接已中断，可继续使用手机播放。")
            }
        }

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            _connectionActive.value = false
            request?.onMessage?.invoke("未能连接电视，手机播放不受影响。")
        }

        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            _connectionActive.value = false
            request?.onMessage?.invoke("未能恢复投屏，正在继续使用手机播放。")
        }

        override fun onSessionStarting(session: CastSession) = Unit
        override fun onSessionResuming(session: CastSession, sessionId: String) = Unit
        override fun onSessionEnding(session: CastSession) = Unit
    }

    fun register() {
        val manager = castContext?.sessionManager ?: return
        if (!registered) {
            manager.addSessionManagerListener(sessionListener, CastSession::class.java)
            registered = true
        }
        manager.currentCastSession
            ?.takeIf(CastSession::isConnected)
            ?.let { session ->
                _connectionActive.value = true
                attachRemoteClient(session.remoteMediaClient)
                loadCurrentMedia(session)
            }
    }

    fun unregister() {
        val manager = castContext?.sessionManager ?: return
        if (registered) {
            manager.removeSessionManagerListener(sessionListener, CastSession::class.java)
            registered = false
        }
    }

    fun close() {
        unregister()
        attachRemoteClient(null)
        scope.cancel()
    }

    fun endSession() {
        if (isConnected) castContext?.sessionManager?.endCurrentSession(true)
    }

    fun setMedia(
        media: VideoMediaLink?,
        title: String,
        currentPositionMs: () -> Long,
        onRemotePlaybackStarted: () -> Unit,
        onMessage: (String) -> Unit,
        onRemotePlaybackFinished: () -> Unit = {},
        onRemotePlaybackFailed: () -> Unit = {}
    ) {
        val target = castMediaTarget(media)

        requestGeneration++
        preflightJob?.cancel()
        request = target?.let {
            CastRequest(
                target = it,
                title = title,
                currentPositionMs = currentPositionMs,
                onRemotePlaybackStarted = onRemotePlaybackStarted,
                onMessage = onMessage,
                onRemotePlaybackFinished = onRemotePlaybackFinished,
                onRemotePlaybackFailed = onRemotePlaybackFailed
            )
        }
        pendingLoadId = null
        completionDelivered = false
        failureDelivered = false
        if (target == null) {
            onMessage("当前片源暂不支持投屏，仍可在手机上观看。")
            return
        }
        val generation = requestGeneration
        preflightJob = scope.launch {
            onMessage(CastReadinessCopy.CheckingMedia)
            val current = request ?: return@launch
            val preflightReady = mediaPreflight.check(target) == CastPreflightResult.Ready
            if (generation != requestGeneration) return@launch
            request = current.copy(preflightReady = preflightReady)
            val session = castContext?.sessionManager?.currentCastSession
                ?.takeIf(CastSession::isConnected)
            if (session != null) loadCurrentMedia(session)
            else if (!preflightReady) onMessage(CastReadinessCopy.MediaUnavailable)
        }
    }

    fun clearMedia() {
        requestGeneration++
        preflightJob?.cancel()
        request = null
        pendingLoadId = null
        completionDelivered = false
        failureDelivered = false
    }

    private fun loadCurrentMedia(session: CastSession) {
        val current = request ?: return
        val sessionId = session.sessionId ?: return
        if (current.preflightReady == null || completionDelivered) return
        if (!current.preflightReady) {
            notifyRemoteFailure(current, CastReadinessCopy.MediaUnavailable)
            return
        }
        val remoteClient = session.remoteMediaClient ?: run {
            notifyRemoteFailure(current, "电视端暂未准备好播放，可以重试。")
            return
        }
        attachRemoteClient(remoteClient)
        val generation = requestGeneration
        val alreadyOwned = ownedRemotePlayback?.let { it.sessionId == sessionId && it.generation == generation } == true
        if (alreadyOwned || pendingLoadId != null) return
        val loadId = "lovely-camp-${UUID.randomUUID()}"
        pendingLoadId = loadId
        current.onMessage(CastReadinessCopy.ReceiverPreparing)

        val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_TV_SHOW).apply {
            putString(MediaMetadata.KEY_TITLE, current.title)
        }
        // The receiver sees a fresh content identity even when two episodes or
        // retries share a URL, so its old completion cannot advance the new one.
        val mediaInfo = MediaInfo.Builder(loadId)
            .setContentUrl(current.target.url)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(current.target.contentType)
            .setMetadata(metadata)
            .build()
        val loadRequest = MediaLoadRequestData.Builder()
            .setMediaInfo(mediaInfo)
            .setAutoplay(true)
            .setCurrentTime(current.currentPositionMs().coerceAtLeast(0L))
            .build()

        remoteClient.load(loadRequest).setResultCallback { result ->
            if (generation != requestGeneration || pendingLoadId != loadId ||
                castContext?.sessionManager?.currentCastSession?.sessionId != sessionId) return@setResultCallback
            pendingLoadId = null
            if (result.status.isSuccess) {
                ownedRemotePlayback = OwnedRemotePlayback(sessionId, loadId, generation)
                failureDelivered = false
                current.onRemotePlaybackStarted()
                current.onMessage("电视已接受播放请求。")
                inspectRemoteStatus()
            } else {
                notifyRemoteFailure(current, "电视暂时无法播放这集，可以重试或换源。")
            }
        }
    }

    private fun attachRemoteClient(client: RemoteMediaClient?) {
        if (attachedRemoteClient === client) return
        attachedRemoteClient?.removeListener(remoteMediaListener)
        attachedRemoteClient = client
        client?.addListener(remoteMediaListener)
    }

    private fun inspectRemoteStatus() {
        val client = attachedRemoteClient ?: return
        val session = castContext?.sessionManager?.currentCastSession
            ?.takeIf(CastSession::isConnected)
            ?: return
        val owned = ownedRemotePlayback ?: return
        if (owned.sessionId != session.sessionId || owned.generation != requestGeneration) return
        val current = request ?: return
        val status = client.mediaStatus ?: return
        if (status.mediaInfo?.contentId != owned.contentId) return

        if (status.playerState == MediaStatus.PLAYER_STATE_PLAYING) current.onMessage("已投屏，正在电视上播放")
        if (status.playerState == MediaStatus.PLAYER_STATE_PAUSED) current.onMessage("已投屏，电视播放已暂停")
        if (status.playerState == MediaStatus.PLAYER_STATE_IDLE) {
            when (status.idleReason) {
                MediaStatus.IDLE_REASON_FINISHED -> if (!completionDelivered) {
                    completionDelivered = true
                    current.onRemotePlaybackFinished()
                }
                MediaStatus.IDLE_REASON_ERROR -> notifyRemoteFailure(current, "电视播放遇到问题，可以重试或换源。")
            }
        }
    }

    private fun notifyRemoteFailure(current: CastRequest, message: String) {
        if (failureDelivered) return
        failureDelivered = true
        current.onRemotePlaybackFailed()
        current.onMessage(message)
    }

    private data class CastRequest(
        val target: CastMediaTarget,
        val title: String,
        val currentPositionMs: () -> Long,
        val onRemotePlaybackStarted: () -> Unit,
        val onMessage: (String) -> Unit,
        val onRemotePlaybackFinished: () -> Unit,
        val onRemotePlaybackFailed: () -> Unit,
        val preflightReady: Boolean? = null
    )

    private data class OwnedRemotePlayback(
        val sessionId: String,
        val contentId: String,
        val generation: Int
    )

    companion object {
        fun initialize(context: Context): Boolean = sharedCastContext(context.applicationContext) != null

        private fun sharedCastContext(context: Context): CastContext? =
            runCatching { CastContext.getSharedInstance(context) }.getOrNull()
    }
}
