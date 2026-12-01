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

internal fun videoEpisodeCheckpointKey(title: VideoTitle, source: VideoSource, episode: VideoEpisode): String {
    val parts = listOf(
        videoWatchTitleKey(title),
        videoSourceKey(source.id),
        source.label.trim(),
        videoPageRoute(episode.url) ?: episode.id,
        episode.label.trim()
    )
    val identity = parts.joinToString("") { "${it.length}:$it" }
    return MessageDigest.getInstance("SHA-256").digest(identity.toByteArray())
        .joinToString("") { "%02x".format(it) }
}

internal fun videoSourceKey(sourceId: String): String =
    sourceId.substringAfter("#source-", "").takeIf(String::isNotBlank) ?: sourceId

private val regularEpisodeNumber = Regex("^(?:(?:第|EP(?:ISODE)?)[ ]*)?(\\d{1,4})(?:[ ]*(?:集|话|期|回))?$", RegexOption.IGNORE_CASE)

/** Recaps, previews, dates and multi-episode labels do not count as released episodes. */
internal fun latestNumberedVideoEpisode(episodes: List<VideoEpisode>): Int? = episodes.asSequence()
    .mapNotNull { regularEpisodeNumber.matchEntire(it.label.trim())?.groupValues?.get(1)?.toIntOrNull() }
    .filter { it > 0 }.maxOrNull()
