package com.lovelyreader.ui.video

import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.net.URI

internal fun episodeOrigins(episode: String): Set<String> {
    val uri = runCatching { URI(episode) }.getOrNull() ?: return emptySet()
    val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return emptySet()
    if (uri.scheme != "https" || uri.port !in setOf(-1, 443) || uri.userInfo != null) return emptySet()
    return setOf("https://$host", "https://www.$host", "https://m.$host")
}

internal fun blockedPlayerFrame(message: String, episode: String): Boolean {
    if (!message.startsWith("Mixed Content: The page at '") ||
        !message.contains("requested an insecure frame 'http://") ||
        !message.contains("has been blocked")) return false
    return isSitePlayerEntryPage(message.substringAfter('\'').substringBefore('\''), episode)
}

// A standard HTML video event can reveal a cross-origin player without reading
// its DOM, media URL, clock or credentials. The only native endpoint is on
// catalogue origins. Accept status from the visible player, not other frames.
internal fun WebView.observeSiteVideo(episode: String, onFrame: (playing: Boolean) -> Unit) {
    val origins = episodeOrigins(episode)
    if (origins.isEmpty() ||
        !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) ||
        !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
    WebViewCompat.addWebMessageListener(this, "CampFrameStatus", origins) { view, message, origin, main, _ ->
        if (!main || message.type != androidx.webkit.WebMessageCompat.TYPE_STRING || origin.toString().trimEnd('/') !in origins ||
            !isSitePlayerEntryPage(view.url.orEmpty(), episode)) return@addWebMessageListener
        when (message.data) {
            "frame" -> onFrame(false)
            "playing" -> onFrame(true)
        }
    }
    WebViewCompat.addDocumentStartJavaScript(this, VIDEO_EVENTS, setOf("*"))
}

private val VIDEO_EVENTS = """
    (function () {
      if (location.protocol !== 'https:') return;
      const topPage = window === window.top;
      if (!topPage && window.parent !== window.top) return;
      let sent = 0;
      function notify(status) {
        const next = status === 'playing' ? 2 : 1;
        if (sent >= next) return;
        if (topPage) {
          if (!window.CampFrameStatus) return;
          window.CampFrameStatus.postMessage(status);
        } else {
          window.parent.postMessage('camp-video:' + status, '*');
        }
        sent = next;
      }
      if (topPage && window.CampFrameStatus) {
        window.addEventListener('message', function (event) {
          if (!event.isTrusted || (event.data !== 'camp-video:frame' && event.data !== 'camp-video:playing')) return;
          const frames = document.querySelectorAll('.MacPlayer iframe[src]');
          for (const frame of frames) {
            if (frame.contentWindow !== event.source || frame.id === 'buffer' ||
                !frame.clientWidth || !frame.clientHeight || new URL(frame.src).origin !== event.origin) continue;
            notify(event.data.slice(11));
            break;
          }
        });
      }
      function observe(event) {
        const video = event.target;
        if (!event.isTrusted || !(video instanceof HTMLVideoElement) ||
            video.readyState < 2 || !video.videoWidth || !video.videoHeight) return;
        if (topPage && !video.closest('.MacPlayer')) return;
        notify(!video.paused && (event.type === 'playing' || event.type === 'timeupdate') ? 'playing' : 'frame');
      }
      ['loadeddata','canplay','playing','timeupdate'].forEach(function(type) {
        document.addEventListener(type, observe, true);
      });
    })();
""".trimIndent()
