package com.lovelyreader.ui.video

import android.os.SystemClock
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import com.lovelyreader.video.AndroidTrustedVideoDnsFallback
import com.lovelyreader.video.EntryConnection
import com.lovelyreader.video.EntryResult
import com.lovelyreader.video.PlayerEntryRecovery
import com.lovelyreader.video.PlayerScriptRecovery
import com.lovelyreader.video.playerAssetHost
import com.lovelyreader.video.playerEntryUrl
import com.lovelyreader.video.playerMobileAlias
import okhttp3.HttpUrl
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Owned by a single WebView, never shared by episodes, retries or TV probes. */
internal class SiteEntryLoader(
    private val original: String,
    private val report: (EntryConnection) -> Unit,
    private val failed: (SitePlayerFailure) -> Unit
) : AutoCloseable {
    private var job: Job? = null
    private val pending = AtomicReference<EntryResult.Page?>()
    @Volatile private var scripts: PlayerScriptRecovery? = null
    @Volatile private var closed = false

    @Volatile private var delivered: HttpUrl? = null
    @Volatile private var activeUntil = 0L
    @Volatile private var ready = false
    private var followedAlias = false

    fun finishStartup() { ready = true }

    // On mobile the first document can navigate via JavaScript, with no HTTP 3xx.
    // Only the exact same episode, requested by the site itself, may use this second hop.
    fun followAlias(view: WebView, request: WebResourceRequest): Boolean {
        val first = delivered ?: return false
        if (closed || ready || followedAlias || SystemClock.elapsedRealtime() >= activeUntil ||
            !request.isForMainFrame || request.hasGesture() || request.method != "GET") return false
        val next = playerEntryUrl(request.url.toString()) ?: return false
        if (first != playerEntryUrl(original) || !playerMobileAlias(first, next)) return false
        followedAlias = true
        view.post {
            if (!closed && !ready) start(view, next.toString())
        }
        return true
    }

    fun start(view: WebView, episode: String) {
        val resolver = AndroidTrustedVideoDnsFallback(view.context.applicationContext)
        val recovery = PlayerEntryRecovery(resolver::playbackAddresses)
        job = CoroutineScope(Dispatchers.Main.immediate).launch {
            val location = entryLocation(original, episode)
            val result = recovery.prepare(episode, view.settings.userAgentString,
                allowAlias = !followedAlias && location == SitePlayerFailure.Entry.Episode)
            if (closed || ready) return@launch
            report(result.route)
            when (result) {
                is EntryResult.Failed -> failed(result.asPlayerFailure().copy(entry = location))
                is EntryResult.Browser -> view.loadUrl(episode)
                is EntryResult.Page -> {
                    pending.set(result)
                    // Chromium navigates to the actual final URL, not an invented HTML base origin.
                    view.loadUrl(result.url.toString())
                }
            }
        }
    }

    /** Called on WebView's worker. Consume the prepared response once, before any subresource. */
    fun intercept(request: WebResourceRequest): WebResourceResponse? {
        if (closed || ready) return null
        val url = request.url.toString()
        if (request.isForMainFrame) {
            val page = pending.getAndSet(null) ?: return null
            if (request.method != "GET" || playerEntryUrl(url) != page.url ||
                request.requestHeaders.keys.any { it.lowercase() in setOf(
                    "cookie", "authorization", "proxy-authorization", "range", "origin", "referer"
                ) }) return null
            val loader = PlayerScriptRecovery(page.url.host, page.client)
            scripts?.close()
            scripts = loader
            activeUntil = SystemClock.elapsedRealtime() + 15_000
            delivered = page.url
            if (closed) {
                loader.close()
                return null
            }
            return WebResourceResponse("text/html", "utf-8", 200, "OK",
                page.document.headers, page.document.bytes.inputStream())
        }
        if (SystemClock.elapsedRealtime() >= activeUntil) return null
        val loader = scripts ?: return null
        if (playerAssetHost(url, request.method, false, request.requestHeaders) == null) return null
        val result = loader.load(url, request.method, false, request.requestHeaders) ?: return null
        return WebResourceResponse(result.mime, "utf-8", 200, "OK", result.headers, result.bytes.inputStream())
    }

    override fun close() {
        closed = true
        job?.cancel()
        pending.set(null)
        scripts?.close()
    }
}
