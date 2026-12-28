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
internal fun WebView.observeSiteVideo(episode: String, onFrame: (signal: String) -> Unit) {
    val origins = episodeOrigins(episode)
    if (origins.isEmpty() ||
        !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) ||
        !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
    WebViewCompat.addWebMessageListener(this, "CampFrameStatus", origins) { view, message, origin, main, _ ->
        if (!main || message.type != androidx.webkit.WebMessageCompat.TYPE_STRING || origin.toString().trimEnd('/') !in origins ||
            !isSitePlayerEntryPage(view.url.orEmpty(), episode)) return@addWebMessageListener
        when (val signal = message.data) {
            "frame", "playing", "waiting", "idle" -> onFrame(signal)
        }
    }
    WebViewCompat.addDocumentStartJavaScript(this, VIDEO_EVENTS, setOf("*"))
}

internal val VIDEO_EVENTS = """
    (function () {
      if (location.protocol !== 'https:') return;
      const topPage = window === window.top;
      if (!topPage && window.parent !== window.top) return;
      let sent = '';
      function notify(status) {
        if (sent === status || (status === 'frame' && sent)) return;
        if (status === 'waiting' && sent !== 'playing') return;
        if (status === 'idle' && sent !== 'playing' && sent !== 'waiting') return;
        if (topPage) {
          if (!window.CampFrameStatus) return;
          window.CampFrameStatus.postMessage(status);
        } else {
          window.parent.postMessage('camp-video:' + status, '*');
        }
        sent = status;
      }
      if (topPage && window.CampFrameStatus) {
        window.addEventListener('message', function (event) {
          if (!event.isTrusted || !['camp-video:frame','camp-video:playing','camp-video:waiting','camp-video:idle'].includes(event.data)) return;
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
            !video.videoWidth || !video.videoHeight) return;
        if (topPage && !video.closest('.MacPlayer')) return;
        if (video.seeking || ['pause','ended','seeking'].includes(event.type)) {
          notify('idle');
          return;
        }
        if (event.type === 'waiting') {
          if (!video.paused && !video.ended) notify('waiting');
          return;
        }
        if (video.readyState < 2 || video.ended) return;
        notify(!video.paused && (event.type === 'playing' || event.type === 'timeupdate') ? 'playing' : 'frame');
      }
      ['loadeddata','canplay','playing','timeupdate','waiting','seeking','pause','ended'].forEach(function(type) {
        document.addEventListener(type, observe, true);
      });
    })();
""".trimIndent()


// The only address eligible for local promotion is the browser's public media request
// for the sole visible, unplayed video in the catalogue's own player. Never inspect frames.
internal val STARTING_VIDEO = """
    (function () {
      if (window !== window.top || location.protocol !== 'https:') return null;
      const videos = document.querySelectorAll('.MacPlayer video');
      if (videos.length !== 1) return null;
      const video = videos[0];
      if (!video.clientWidth || !video.clientHeight || video.currentTime !== 0 ||
          video.seeking || video.ended || video.mediaKeys || video.srcObject ||
          !video.currentSrc || !video.currentSrc.startsWith('https://')) return null;
      const style = getComputedStyle(video);
      if (style.visibility !== 'visible' || style.opacity === '0') return null;
      return video.currentSrc;
    })();
""".trimIndent()
