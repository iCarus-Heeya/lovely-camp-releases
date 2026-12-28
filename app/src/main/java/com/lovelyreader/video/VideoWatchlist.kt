package com.lovelyreader.video

import java.net.URI
import java.security.MessageDigest
import java.util.Locale

enum class VideoWatchStatus { Unchecked, Checked, Unavailable }

data class VideoWatchItem(
    val id: String,
    val title: VideoTitle,
    val addedAtMillis: Long,
    val latestEpisodeNumber: Int? = null,
    val seenThroughEpisode: Int? = null,
    val trackedSourceId: String? = null,
    val lastCheckedAtMillis: Long = 0L,
    val status: VideoWatchStatus = VideoWatchStatus.Unchecked
) {
    val lastKnownEpisode: String? get() = latestEpisodeNumber?.let { "第 ${it} 集" }
    val hasUpdate: Boolean get() = latestEpisodeNumber != null &&
        seenThroughEpisode != null && latestEpisodeNumber > seenThroughEpisode
}

data class VideoEpisodeCheckpoint(val key: String, val positionMs: Long, val updatedAtMillis: Long)

data class VideoLibraryTransfer(
    val watchlist: List<VideoWatchItem> = emptyList(),
    val recentViewing: List<VideoRecentViewing> = emptyList(),
    val checkpoints: List<VideoEpisodeCheckpoint> = emptyList()
)

internal const val MAX_WATCH_TITLES = 60
internal const val MAX_EPISODE_CHECKPOINTS = 150
internal const val MAX_VIDEO_POSITION_MS = 12L * 60 * 60 * 1000

fun videoWatchTitleKey(title: VideoTitle): String = videoTitleKey(title.id, title.name, title.detailUrl)

internal fun videoTitleKey(id: String, name: String, detailUrl: String): String {
    val normalizedName = name.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)
    val route = videoPageRoute(detailUrl)
    return if (route == null) "id:${id.trim()}|name:$normalizedName" else "path:$route|name:$normalizedName"
}

internal fun videoPageRoute(url: String): String? = runCatching { URI(url.trim()) }.getOrNull()
    ?.takeIf { it.scheme.equals("https", ignoreCase = true) && !it.host.isNullOrBlank() && it.userInfo == null }
    ?.let { uri ->
        val path = uri.rawPath?.takeIf { it.startsWith('/') && !it.startsWith("//") } ?: return@let null
        path + (uri.rawQuery?.let { "?$it" } ?: "")
    }

// The adapter appends a display index to the real playlist target. Only strip it for a
// verified tab URL on this title. Generic sources can legitimately end in "-123".
private val indexedTab = Regex("""(stab[0-9]+)-[0-9]+""")

internal fun VideoSource.playlistTab(): String? {
    val tab = indexedTab.matchEntire(id.substringAfter("#source-", ""))?.groupValues?.get(1) ?: return null
    val page = url ?: return null
    val titlePath = videoPageRoute(titleId) ?: return null
    return tab.takeIf { page.substringAfter('#', "") == tab && videoPageRoute(page) == titlePath &&
        videoPageRoute(id) == titlePath }
}

internal fun VideoSource.matchesSavedTab(savedId: String): Boolean {
    val tab = playlistTab() ?: return false
    return videoPageRoute(savedId) == videoPageRoute(titleId) &&
        indexedTab.matchEntire(savedId.substringAfter("#source-", ""))?.groupValues?.get(1) == tab
}

internal fun videoEpisodeCheckpointKey(
    title: VideoTitle, source: VideoSource, episode: VideoEpisode, legacy: Boolean = false
): String {
    val tab = if (!legacy && videoPageRoute(episode.url) != null) source.playlistTab() else null
    val parts = listOf(
        videoWatchTitleKey(title),
        tab?.let { "playlist:$it" } ?: videoSourceKey(source.id),
        if (tab == null) source.label.trim() else "",
        videoPageRoute(episode.url) ?: episode.id,
        episode.label.trim()
    )
    val identity = parts.joinToString("") { "${it.length}:$it" }
    return MessageDigest.getInstance("SHA-256").digest(identity.toByteArray())
        .joinToString("") { "%02x".format(it) }
}

internal fun videoSourceKey(sourceId: String): String =
    sourceId.substringAfter("#source-", "").takeIf(String::isNotBlank) ?: sourceId

/** A refresh may establish a first baseline, but must never silently switch an existing one. */
internal fun VideoWatchItem.watchSource(sources: List<VideoSource>): VideoSource? {
    val saved = trackedSourceId ?: return sources.firstOrNull()
    // Older exports stored the complete source URL instead of the key with its label.
    if ("#source-" in saved && videoPageRoute(saved) != null) {
        if (videoPageRoute(saved) != videoPageRoute(title.detailUrl)) return null
        return sources.singleOrNull { videoSourceKey(it.id) == videoSourceKey(saved) }
    }
    return sources.singleOrNull { it.watchSourceId() == saved }
}

internal fun VideoSource.watchSourceId(): String = "${videoSourceKey(id)}:${label.trim()}"

private val regularEpisodeNumber = Regex("^(?:(?:第|EP(?:ISODE)?)[ ]*)?(\\d{1,4})(?:[ ]*(?:集|话|期|回))?$", RegexOption.IGNORE_CASE)

/** Recaps, previews, dates and multi-episode labels do not count as released episodes. */
internal fun latestNumberedVideoEpisode(episodes: List<VideoEpisode>): Int? = episodes.asSequence()
    .mapNotNull { regularEpisodeNumber.matchEntire(it.label.trim())?.groupValues?.get(1)?.toIntOrNull() }
    .filter { it > 0 }.maxOrNull()
