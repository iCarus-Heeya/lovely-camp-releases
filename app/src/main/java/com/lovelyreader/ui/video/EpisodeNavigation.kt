package com.lovelyreader.ui.video

import com.lovelyreader.video.VideoEpisode

internal data class AdjacentEpisodes(val previous: VideoEpisode?, val next: VideoEpisode?)

/**
 * Converts a stored Media3 position into a safe position for the next local
 * playback session. A position from the last few seconds is treated as a
 * completed episode so that a finished episode does not reopen on a blank
 * end-frame. Unknown/invalid durations deliberately disable seeking rather
 * than guessing across different source editions.
 */
internal fun safeResumePositionMillis(savedPositionMs: Long, durationMs: Long): Long {
    if (savedPositionMs <= 1_500L || durationMs <= 0L) return 0L
    val clamped = savedPositionMs.coerceIn(0L, durationMs)
    val completionTolerance = minOf(10_000L, (durationMs / 20L).coerceAtLeast(1_000L))
    return if (clamped >= (durationMs - completionTolerance).coerceAtLeast(0L)) 0L else clamped
}

internal fun adjacentEpisodes(current: VideoEpisode?, episodes: List<VideoEpisode>): AdjacentEpisodes {
    if (current == null) return AdjacentEpisodes(null, null)
    val ordered = episodes.filter { it.sourceId == current.sourceId }.sortedBy(VideoEpisode::position)
    val index = ordered.indexOfFirst { it.id == current.id }
    if (index < 0) return AdjacentEpisodes(null, null)
    return AdjacentEpisodes(ordered.getOrNull(index - 1), ordered.getOrNull(index + 1))
}
