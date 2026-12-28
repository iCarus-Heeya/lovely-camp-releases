package com.lovelyreader.ui.video

import com.lovelyreader.video.VideoEpisode

internal data class AdjacentEpisodes(val previous: VideoEpisode?, val next: VideoEpisode?)

/** STATE_ENDED saves zero. An interrupted final scene still belongs to this episode. */
internal fun safeResumePositionMillis(savedPositionMs: Long, durationMs: Long): Long {
    return if (savedPositionMs > 0 && savedPositionMs < durationMs) savedPositionMs else 0L
}

internal fun adjacentEpisodes(current: VideoEpisode?, episodes: List<VideoEpisode>): AdjacentEpisodes {
    if (current == null) return AdjacentEpisodes(null, null)
    val ordered = episodes.filter { it.sourceId == current.sourceId }.sortedBy(VideoEpisode::position)
    val index = ordered.indexOfFirst { it.id == current.id }
    if (index < 0) return AdjacentEpisodes(null, null)
    return AdjacentEpisodes(ordered.getOrNull(index - 1), ordered.getOrNull(index + 1))
}
