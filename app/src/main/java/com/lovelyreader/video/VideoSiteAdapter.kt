package com.lovelyreader.video

interface VideoSiteAdapter {
    suspend fun search(root: VideoSiteRoot, query: String): List<VideoTitle>

    suspend fun loadDetail(root: VideoSiteRoot, titleUrl: String): VideoTitleDetail?

    suspend fun loadEpisodes(root: VideoSiteRoot, source: VideoSource): List<VideoEpisode>

    suspend fun loadMedia(root: VideoSiteRoot, episode: VideoEpisode): VideoMediaLink?

    /** A short-lived lookup for one recovery attempt. Never cache signed media across attempts. */
    fun forRecovery(): VideoSiteAdapter = this

    fun isDirectMp4(url: String): Boolean
}
