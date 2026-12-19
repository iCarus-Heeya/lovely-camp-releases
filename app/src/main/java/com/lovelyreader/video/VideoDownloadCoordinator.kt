package com.lovelyreader.video

import java.net.URI

interface DownloadGateway {
    fun download(url: String): DownloadResult
}

sealed interface DownloadResult {
    data class Accepted(val systemId: Long) : DownloadResult
    data object Rejected : DownloadResult
}

class VideoDownloadCoordinator(
    private val gateway: DownloadGateway
) {
    fun download(url: String): DownloadResult {
        val uri = runCatching { URI(url) }.getOrNull() ?: return DownloadResult.Rejected
        val path = uri.path ?: return DownloadResult.Rejected
        val lowerUrl = url.lowercase()

        if (uri.scheme?.equals("https", ignoreCase = true) != true ||
            !path.endsWith(".mp4", ignoreCase = true) ||
            lowerUrl.contains("blob:") ||
            lowerUrl.contains(".m3u8") ||
            lowerUrl.contains(".mpd") ||
            lowerUrl.contains("encrypted") ||
            lowerUrl.contains("encryption") ||
            lowerUrl.contains("drm")
        ) {
            return DownloadResult.Rejected
        }

        return gateway.download(url)
    }
}

internal fun videoDownloadHash(raw: String): String {
    val url = raw.trim()
    require(url.isNotEmpty())
    val normalized = runCatching { URI(url).normalize().toASCIIString() }.getOrDefault(url)
    return java.security.MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray())
        .joinToString("") { "%02x".format(it) }
}

internal data class DownloadObservation(val id: Long, val hash: String, val status: VideoDownloadStatus,
    val uri: String? = null, val progress: Int? = null)

internal fun reconcileDownloads(tasks: List<VideoDownloadTask>, rows: List<DownloadObservation>): List<VideoDownloadTask> {
    val byHash = rows.groupBy { it.hash }
    return tasks.map { task ->
        val matches = byHash[task.directUrlHash].orEmpty()
        val row = if (task.systemDownloadId != null) matches.firstOrNull { it.id == task.systemDownloadId }
            else matches.maxWithOrNull(compareBy<DownloadObservation> { it.status == VideoDownloadStatus.COMPLETED }.thenBy { it.id })
        val success = row?.status == VideoDownloadStatus.COMPLETED && row.uri?.startsWith("content://") == true
        val state = if (!success && row?.status == VideoDownloadStatus.COMPLETED) VideoDownloadStatus.FAILED
            else row?.status ?: VideoDownloadStatus.FAILED
        task.copy(systemDownloadId=row?.id ?: task.systemDownloadId, status=state,
            localUri=if(success) row?.uri else null, progress=row?.progress)
    }
}

internal fun List<VideoDownloadTask>.hasActiveCopy(title: String, source: String, episode: String, hash: String) =
    any { it.status != VideoDownloadStatus.FAILED && (it.directUrlHash == hash ||
        (it.titleId == title && it.sourceId == source && it.episodeId == episode)) }
