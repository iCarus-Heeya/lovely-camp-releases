package com.lovelyreader.video

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** SharedPreferences implementation that stores only viewing and download metadata. */
class AndroidVideoPersistence(context: Context) : VideoLibraryPersistence {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override fun load(): VideoLibrarySnapshot? {
        val encoded = preferences.getString(SNAPSHOT_KEY, null) ?: return null
        return runCatching { VideoLibraryJson.decode(JSONObject(encoded)) }.getOrNull()
    }

    override suspend fun save(snapshot: VideoLibrarySnapshot) = withContext(Dispatchers.IO) {
        preferences.edit().putString(SNAPSHOT_KEY, VideoLibraryJson.encode(snapshot).toString()).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "lovely_reader_video_library"
        const val SNAPSHOT_KEY = "snapshot_v1"
    }
}

internal object VideoLibraryJson {
    fun encode(snapshot: VideoLibrarySnapshot): JSONObject = encodeTransfer(
        VideoLibraryTransfer(snapshot.watchlist, snapshot.recentViewingHistory, snapshot.checkpoints)
    ).apply {
        snapshot.recentViewing?.let { recent ->
            put("recent", recent.toJson())
        }
        put("searchHistory", JSONArray().apply {
            snapshot.searchHistory.take(MAX_SEARCH_HISTORY).forEach { query -> put(query) }
        })
        put("selectedSources", JSONObject().apply {
            snapshot.selectedSources.forEach { (titleId, sourceId) -> put(titleId, sourceId) }
        })
        put("downloads", JSONArray().apply {
            snapshot.downloads.forEach { task ->
                put(JSONObject().apply {
                    put("id", task.id)
                    put("titleId", task.titleId)
                    put("sourceId", task.sourceId)
                    put("episodeId", task.episodeId)
                    put("directUrlHash", task.directUrlHash)
                    put("titleName", task.titleName)
                    put("episodeLabel", task.episodeLabel)
                    task.systemDownloadId?.let { put("systemDownloadId", it) }
                    put("status", task.status.name)
                    task.localUri?.let { put("localUri", it) }
                })
            }
        })
    }

    fun decode(root: JSONObject): VideoLibrarySnapshot {
        val selectedSources = root.optJSONObject("selectedSources")?.let { selected ->
            selected.keys().asSequence().associateWith { titleId -> selected.optString(titleId) }
        }.orEmpty()
        val downloads = root.optJSONArray("downloads")?.let { array ->
            (0 until array.length()).mapNotNull { index -> array.optJSONObject(index)?.toTaskOrNull() }
        }.orEmpty()
        val recent = root.optJSONObject("recent")?.toRecentViewingOrNull()
        val transfer = decodeTransfer(root)
        val searchHistory = root.optJSONArray("searchHistory")?.let { array ->
            (0 until array.length()).take(MAX_SEARCH_HISTORY)
                .mapNotNull { index -> array.optString(index).trim().takeIf(String::isNotEmpty) }
        }.orEmpty()
        return VideoLibrarySnapshot(
            recentViewing = recent,
            selectedSources = selectedSources,
            downloads = downloads,
            recentViewingHistory = transfer.recentViewing,
            searchHistory = searchHistory,
            watchlist = transfer.watchlist,
            checkpoints = transfer.checkpoints
        )
    }

    fun encodeTransfer(transfer: VideoLibraryTransfer): JSONObject = JSONObject().apply {
        put("recentViewingHistory", JSONArray().apply {
            transfer.recentViewing.take(MAX_RECENT_VIEWING_TITLES).forEach { put(it.toJson()) }
        })
        put("watchlist", JSONArray().apply {
            transfer.watchlist.take(MAX_WATCH_TITLES).forEach { item ->
                put(JSONObject().apply {
                    put("titleId", item.title.id)
                    put("titleName", item.title.name)
                    put("titleDetailUrl", item.title.detailUrl)
                    item.title.posterUrl?.let { put("posterUrl", it) }
                    put("addedAtMillis", item.addedAtMillis)
                    item.latestEpisodeNumber?.let { put("latestEpisodeNumber", it) }
                    item.seenThroughEpisode?.let { put("seenThroughEpisode", it) }
                    item.trackedSourceId?.let { put("trackedSourceId", it) }
                    put("lastCheckedAtMillis", item.lastCheckedAtMillis)
                    put("status", item.status.name)
                })
            }
        })
        put("checkpoints", JSONArray().apply {
            transfer.checkpoints.take(MAX_EPISODE_CHECKPOINTS).forEach { item ->
                put(JSONObject().put("key", item.key).put("positionMs", item.positionMs).put("updatedAtMillis", item.updatedAtMillis))
            }
        })
    }

    fun decodeTransfer(root: JSONObject): VideoLibraryTransfer = VideoLibraryTransfer(
        watchlist = root.optJSONArray("watchlist").objects(MAX_WATCH_TITLES) { item ->
            val id = item.optString("titleId").trim()
            val name = item.optString("titleName").trim()
            val url = item.optString("titleDetailUrl").trim()
            if (id.isBlank() || name.isBlank() || videoPageRoute(url) == null) return@objects null
            val title = VideoTitle(id, name, url, item.optString("posterUrl").takeIf(String::isNotBlank))
            VideoWatchItem(
                id = videoWatchTitleKey(title),
                title = title,
                addedAtMillis = item.optLong("addedAtMillis").coerceAtLeast(0L),
                latestEpisodeNumber = item.optInt("latestEpisodeNumber").takeIf { it in 1..9999 },
                seenThroughEpisode = item.optInt("seenThroughEpisode").takeIf { it in 1..9999 },
                trackedSourceId = item.optString("trackedSourceId").takeIf(String::isNotBlank),
                lastCheckedAtMillis = item.optLong("lastCheckedAtMillis").coerceAtLeast(0L),
                status = runCatching { VideoWatchStatus.valueOf(item.optString("status")) }.getOrDefault(VideoWatchStatus.Unchecked)
            )
        },
        recentViewing = (root.optJSONArray("recentViewingHistory") ?: root.optJSONArray("recentHistory"))
            .objects(MAX_RECENT_VIEWING_TITLES) { it.toRecentViewingOrNull() },
        checkpoints = root.optJSONArray("checkpoints").objects(MAX_EPISODE_CHECKPOINTS) { item ->
            val key = item.optString("key")
            val position = item.optLong("positionMs", -1L)
            if (!key.matches(Regex("[a-f0-9]{64}")) || position !in 0L..MAX_VIDEO_POSITION_MS) return@objects null
            VideoEpisodeCheckpoint(key, position, item.optLong("updatedAtMillis").coerceAtLeast(0L))
        }
    )

    private inline fun <T : Any> JSONArray?.objects(limit: Int, decode: (JSONObject) -> T?): List<T> =
        if (this == null) emptyList() else (0 until minOf(length(), limit)).mapNotNull { optJSONObject(it)?.let(decode) }

    private fun VideoRecentViewing.toJson(): JSONObject = JSONObject().apply {
        put("titleId", titleId)
        put("titleName", titleName)
        put("sourceId", sourceId)
        put("episodeId", episodeId)
        put("titleDetailUrl", titleDetailUrl)
        episodeLabel?.let { put("episodeLabel", it) }
        posterUrl?.let { put("posterUrl", it) }
        put("positionMillis", positionMillis)
        put("viewedAtMillis", viewedAtMillis)
    }

    private fun JSONObject.toRecentViewingOrNull(): VideoRecentViewing? {
        val titleId = optString("titleId").trim()
        val titleName = optString("titleName").trim()
        val sourceId = optString("sourceId").trim()
        val episodeId = optString("episodeId").trim()
        if (titleId.isEmpty() || titleName.isEmpty() || sourceId.isEmpty() || episodeId.isEmpty()) return null
        return VideoRecentViewing(
            titleId = titleId,
            titleName = titleName,
            sourceId = sourceId,
            episodeId = episodeId,
            titleDetailUrl = optString("titleDetailUrl").trim(),
            episodeLabel = optString("episodeLabel").trim().takeIf(String::isNotEmpty),
            posterUrl = optString("posterUrl").takeIf(String::isNotBlank),
            positionMillis = optLong("positionMillis").coerceAtLeast(0L),
            viewedAtMillis = optLong("viewedAtMillis").coerceAtLeast(0L)
        )
    }

    private fun JSONObject.toTaskOrNull(): VideoDownloadTask? {
        val id = optString("id").trim()
        val titleId = optString("titleId").trim()
        val sourceId = optString("sourceId").trim()
        val episodeId = optString("episodeId").trim()
        val directUrlHash = optString("directUrlHash").trim()
        val status = runCatching { VideoDownloadStatus.valueOf(optString("status")) }.getOrNull()
        if (id.isEmpty() || titleId.isEmpty() || sourceId.isEmpty() || episodeId.isEmpty() || directUrlHash.isEmpty() || status == null) {
            return null
        }
        return VideoDownloadTask(
            id = id,
            titleId = titleId,
            sourceId = sourceId,
            episodeId = episodeId,
            directUrlHash = directUrlHash,
            titleName = optString("titleName"),
            episodeLabel = optString("episodeLabel"),
            systemDownloadId = if (has("systemDownloadId")) optLong("systemDownloadId") else null,
            status = status,
            localUri = optString("localUri").trim().takeIf(String::isNotEmpty)
        )
    }

}
