package com.lovelyreader.ui.video

import com.lovelyreader.video.VideoMediaLink
import com.lovelyreader.video.VideoPlaybackMode
import com.lovelyreader.video.castMediaTarget

/** Small, deterministic rules shared by the compact episode and playback surfaces. */
/** Five columns match the narrow episode tiles in the 9:16 detail concept. */
internal fun compactEpisodeGridColumns(): Int = 5

/** The compact detail page keeps the batch action disabled until selection exists. */
internal fun batchDownloadEnabled(selectedEpisodeCount: Int): Boolean = selectedEpisodeCount > 0

/** Keep the drama name visible when the player is reached from a resume card or episode grid. */
internal fun dramaPlayerHeaderLabel(titleName: String?, episodeLabel: String?): String =
    listOfNotNull(
        titleName?.takeIf(String::isNotBlank),
        episodeLabel?.takeIf(String::isNotBlank)
    ).joinToString(" · ").ifBlank { "视频播放" }

internal fun canDownloadFromMedia(media: VideoMediaLink?): Boolean =
    media?.playbackMode == VideoPlaybackMode.DIRECT_MEDIA && !media.directMp4Url.isNullOrBlank()

internal fun canCastMedia(media: VideoMediaLink?): Boolean = castMediaTarget(media) != null

/** A site player can try to identify media after the user selects a receiver. */
internal fun canSelectCastDevice(media: VideoMediaLink?): Boolean =
    canCastMedia(media) || (media != null && !media.isEncrypted &&
        media.playbackMode == VideoPlaybackMode.SITE_PLAYER &&
        isAllowedSitePlayerNavigation(media.playbackUrl))

/** A cast-only discovery must not replace an already playing site player. */
internal fun castPlaybackMedia(local: VideoMediaLink?, discoveredForTv: VideoMediaLink?): VideoMediaLink? =
    discoveredForTv ?: local

/** Keep receiver discovery available, but only probe media for an actual Cast session. */
internal fun shouldConfigureCast(media: VideoMediaLink?, connected: Boolean): Boolean =
    connected && canCastMedia(media)
