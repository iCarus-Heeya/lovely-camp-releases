package com.lovelyreader.video

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/**
 * Durable, metadata-only state for the drama experience. Media bytes remain
 * owned by Android's download collection and are never part of this snapshot.
 */
class VideoLibraryRepository(
    private val persistence: VideoLibraryPersistence,
    private val scope: CoroutineScope
) {
    private val persistMutex = Mutex()
    private var recentViewing: VideoRecentViewing? = null
    private val recentViewingItems = mutableListOf<VideoRecentViewing>()
    private val searchHistoryItems = mutableListOf<String>()
    private val watchlistItems = linkedMapOf<String, VideoWatchItem>()
    private val checkpoints = linkedMapOf<String, VideoEpisodeCheckpoint>()
    private val selectedSources = linkedMapOf<String, String>()
    // Opening a title selects today's tab before its episodes are ready. Keep previously
    // saved IDs available for the first legacy checkpoint read, even without recent history.
    private var restoredSourceIds = emptyMap<String, List<String>>()
    private val sourceScores = linkedMapOf<String, Int>()
    private val downloads = linkedMapOf<String, VideoDownloadTask>()

    init {
        restore(persistence.load())
    }

    fun recordViewing(
        title: VideoTitle,
        source: VideoSource,
        episode: VideoEpisode,
        positionMillis: Long,
        viewedAtMillis: Long
    ) {
        require(source.titleId == title.id) { "Source must belong to the title" }
        require(episode.sourceId == source.id) { "Episode must belong to the source" }
        selectSource(title.id, source.id, persist = false)
        val viewing = VideoRecentViewing(
            titleId = title.id,
            titleName = title.name,
            sourceId = source.id,
            episodeId = episode.id,
            positionMillis = positionMillis.coerceAtLeast(0L),
            viewedAtMillis = viewedAtMillis.coerceAtLeast(0L),
            titleDetailUrl = title.detailUrl,
            episodeLabel = episode.label.trim().takeIf(String::isNotEmpty),
            posterUrl = title.posterUrl
        )
        recentViewingItems.removeAll { recentTitleKey(it) == recentTitleKey(viewing) }
        recentViewingItems.add(0, viewing)
        normalizeRecentViewingItemsInPlace()
        // Keep the legacy API's semantics: the item from the latest explicit
        // record call remains `recentViewing`, even when a caller supplies an
        // older timestamp while importing or restoring test data.
        recentViewing = viewing
        persist()
    }

    fun recentViewing(): VideoRecentViewing? = recentViewing

    /** The newest entry for each title, bounded for compact home-screen history. */
    fun recentViewingHistory(): List<VideoRecentViewing> = recentViewingItems.toList()

    fun watchlist(): List<VideoWatchItem> = watchlistItems.values.sortedByDescending(VideoWatchItem::addedAtMillis)

    fun toggleWatchTitle(title: VideoTitle, now: Long): Boolean {
        val key = videoWatchTitleKey(title)
        if (watchlistItems.remove(key) == null) {
            if (watchlistItems.size >= MAX_WATCH_TITLES || videoPageRoute(title.detailUrl) == null) return false
            watchlistItems[key] = VideoWatchItem(key, title, now)
        }
        persist()
        return true
    }

    fun removeWatchItem(id: String) {
        if (watchlistItems.remove(id) != null) persist()
    }

    fun acknowledgeWatchUpdate(id: String) {
        val item = watchlistItems[id] ?: return
        if (!item.hasUpdate) return
        watchlistItems[id] = item.copy(seenThroughEpisode = item.latestEpisodeNumber)
        persist()
    }

    fun observeWatchItem(expected: VideoWatchItem, sourceId: String?, episode: Int?, now: Long) {
        val item = watchlistItems[expected.id]?.takeIf { it.addedAtMillis == expected.addedAtMillis } ?: return
        val sameSource = item.trackedSourceId != null && item.trackedSourceId == sourceId
        watchlistItems[item.id] = if (sourceId == null || episode == null ||
            (sameSource && episode < (item.latestEpisodeNumber ?: 0))) {
            item.copy(lastCheckedAtMillis = now, status = VideoWatchStatus.Unavailable)
        } else {
            item.copy(
                latestEpisodeNumber = episode,
                seenThroughEpisode = item.seenThroughEpisode?.takeIf { sameSource } ?: episode,
                trackedSourceId = sourceId,
                lastCheckedAtMillis = now,
                status = VideoWatchStatus.Checked
            )
        }
        persist()
    }

    fun episodePosition(title: VideoTitle, source: VideoSource, episode: VideoEpisode): Long {
        checkpoints[videoEpisodeCheckpointKey(title, source, episode)]?.let { return it.positionMs }
        if (source.playlistTab() == null || episode.sourceId != source.id) return 0L
        // Old backups used the display label and order. Existing exact checkpoints, including
        // zero on completion, take priority over the history fallback for reordered tabs.
        checkpoints[videoEpisodeCheckpointKey(title, source, episode, legacy = true)]?.let { return it.positionMs }
        val path = videoPageRoute(episode.url) ?: return 0L
        val previous = savedTabCheckpoint(title, source, episode)
        val saved = recentViewingItems.singleOrNull { item ->
            videoTitleKey(item.titleId, item.titleName, item.titleDetailUrl) == videoWatchTitleKey(title) &&
                source.matchesSavedTab(item.sourceId) && item.episodeLabel?.trim() == episode.label.trim() &&
                item.episodeId.startsWith(item.sourceId + "#episode-") &&
                videoPageRoute(item.episodeId.substringAfter("#episode-")) == path
        }
        if (previous != null && (saved == null || previous.updatedAtMillis >= saved.viewedAtMillis)) return previous.positionMs
        return saved?.positionMillis?.coerceIn(0L, MAX_VIDEO_POSITION_MS) ?: 0L
    }

    /** Use only recorded identities, never infer a previous slot from the current display order. */
    private fun savedTabCheckpoint(
        title: VideoTitle, source: VideoSource, episode: VideoEpisode
    ): VideoEpisodeCheckpoint? {
        val tracked = watchlistItems[videoWatchTitleKey(title)]?.trackedSourceId
        val previous = buildSet {
            if (tracked != null && tracked.startsWith("stab") && ':' in tracked) {
                val id = title.id + "#source-" + tracked.substringBefore(':')
                if (source.matchesSavedTab(id)) add(source.copy(id = id, label = tracked.substringAfter(':')))
            }
            val selected = videoPageRoute(source.titleId)?.let { restoredSourceIds[it] }.orEmpty()
                .distinct().singleOrNull { source.matchesSavedTab(it) }
            if (selected != null && selected != source.id) add(source.copy(id = selected))
        }
        return previous.mapNotNull { saved ->
            checkpoints[videoEpisodeCheckpointKey(title, saved, episode, legacy = true)]
        }.maxByOrNull { it.updatedAtMillis }
    }

    fun recordEpisodePosition(title: VideoTitle, source: VideoSource, episode: VideoEpisode, positionMs: Long, now: Long) {
        val key = videoEpisodeCheckpointKey(title, source, episode)
        val position = positionMs.coerceIn(0L, MAX_VIDEO_POSITION_MS)
        if (checkpoints[key]?.positionMs == position) return
        if (position == 0L && key !in checkpoints && episodePosition(title, source, episode) == 0L) return
        checkpoints[key] = VideoEpisodeCheckpoint(key, position, now)
        pruneCheckpoints()
        fun updateIfCurrent(item: VideoRecentViewing): VideoRecentViewing =
            if (item.titleId == title.id && item.sourceId == source.id && item.episodeId == episode.id) {
                item.copy(positionMillis = position)
            } else item
        recentViewing = recentViewing?.let(::updateIfCurrent)
        recentViewingItems.replaceAll(::updateIfCurrent)
        persist()
    }

    fun exportTransfer(): VideoLibraryTransfer = VideoLibraryTransfer(watchlist(), recentViewingHistory(), checkpoints.values.toList())

    fun mergeTransfer(transfer: VideoLibraryTransfer) {
        val merged = normalizeRecentViewingItems(recentViewingItems + transfer.recentViewing)
        recentViewingItems.clear()
        recentViewingItems += merged
        recentViewing = merged.firstOrNull()
        transfer.watchlist.forEach(::mergeWatchItem)
        transfer.checkpoints.forEach(::mergeCheckpoint)
        pruneCheckpoints()
        persist()
    }

    /** Records an intentional, non-blank search query in most-recent-first order. */
    fun recordSearchQuery(query: String) {
        val normalized = query.trim()
        if (normalized.isEmpty()) return
        searchHistoryItems.removeAll { it.equals(normalized, ignoreCase = true) }
        searchHistoryItems.add(0, normalized)
        if (searchHistoryItems.size > MAX_SEARCH_HISTORY) {
            searchHistoryItems.subList(MAX_SEARCH_HISTORY, searchHistoryItems.size).clear()
        }
        persist()
    }

    fun searchHistory(): List<String> = searchHistoryItems.toList()

    fun clearSearchHistory() {
        if (searchHistoryItems.isEmpty()) return
        searchHistoryItems.clear()
        persist()
    }

    fun selectSource(titleId: String, sourceId: String) {
        selectSource(titleId, sourceId, persist = true)
    }

    fun selectedSourceId(titleId: String): String? = selectedSources[titleId]

    /** In-process health memory used only to prefer a working source in the current session. */
    fun recordSourceResult(titleId: String, sourceId: String, success: Boolean) {
        require(titleId.isNotBlank() && sourceId.isNotBlank())
        val key = "$titleId|$sourceId"
        sourceScores[key] = (sourceScores[key] ?: 0) + if (success) 1 else -1
    }

    fun orderSources(titleId: String, sourceIds: List<String>): List<String> =
        sourceIds.withIndex().sortedWith(compareByDescending<IndexedValue<String>> { sourceScores["$titleId|${it.value}"] ?: 0 }
            .thenBy { it.index }).map { it.value }

    /**
     * Adds only one task for a direct URL. The URL itself is intentionally not
     * persisted; its SHA-256 hash is the queue identity.
     */
    fun enqueueDownload(
        titleId: String,
        sourceId: String,
        episodeId: String,
        directUrl: String,
        systemDownloadId: Long? = null
    ): VideoDownloadTask {
        require(titleId.isNotBlank()) { "Title id is required" }
        require(sourceId.isNotBlank()) { "Source id is required" }
        require(episodeId.isNotBlank()) { "Episode id is required" }
        val directUrlHash = stableUrlHash(directUrl)
        downloads[directUrlHash]?.let { return it }

        return VideoDownloadTask(
            id = "video-$directUrlHash",
            titleId = titleId,
            sourceId = sourceId,
            episodeId = episodeId,
            directUrlHash = directUrlHash,
            systemDownloadId = systemDownloadId
        ).also { task ->
            downloads[directUrlHash] = task
            persist()
        }
    }

    fun downloadQueue(): List<VideoDownloadTask> = downloads.values.toList()

    fun markDownloading(directUrlHash: String, systemDownloadId: Long? = null): VideoDownloadTask? =
        transition(directUrlHash) { task ->
            task.copy(
                status = VideoDownloadStatus.DOWNLOADING,
                systemDownloadId = systemDownloadId ?: task.systemDownloadId,
                localUri = null
            )
        }

    fun markCompleted(directUrlHash: String, localUri: String): VideoDownloadTask? {
        require(localUri.isNotBlank()) { "Completed downloads require a local URI" }
        return transition(directUrlHash) { task ->
            task.copy(status = VideoDownloadStatus.COMPLETED, localUri = localUri)
        }
    }

    fun markFailed(directUrlHash: String): VideoDownloadTask? = transition(directUrlHash) { task ->
        task.copy(status = VideoDownloadStatus.FAILED, localUri = null)
    }

    fun stableUrlHash(directUrl: String) = videoDownloadHash(directUrl)

    fun registerDownload(task: VideoDownloadTask, replaceHash: String?) {
        if (replaceHash != null && downloads[replaceHash]?.status == VideoDownloadStatus.FAILED) downloads.remove(replaceHash)
        downloads[task.directUrlHash] = task
        persist()
    }

    fun applyDownloadStates(updated: List<VideoDownloadTask>) {
        var changed = false
        for (row in updated) {
            val prior = downloads[row.directUrlHash] ?: continue
            if (prior.systemDownloadId != null && prior.systemDownloadId != row.systemDownloadId) continue
            val next = row.copy(progress = null)
            if (prior != next) {
                downloads[row.directUrlHash] = next
                changed = true
            }
        }
        if (changed) persist()
    }

    private fun selectSource(titleId: String, sourceId: String, persist: Boolean) {
        require(titleId.isNotBlank()) { "Title id is required" }
        require(sourceId.isNotBlank()) { "Source id is required" }
        selectedSources[titleId] = sourceId
        if (persist) persist()
    }

    private fun transition(
        directUrlHash: String,
        update: (VideoDownloadTask) -> VideoDownloadTask
    ): VideoDownloadTask? {
        val current = downloads[directUrlHash] ?: return null
        return update(current).also { updated ->
            downloads[directUrlHash] = updated
            persist()
        }
    }

    private fun restore(snapshot: VideoLibrarySnapshot?) {
        if (snapshot == null) return
        val restoredViewings = buildList {
            addAll(snapshot.recentViewingHistory)
            snapshot.recentViewing?.let(::add)
        }
        recentViewingItems += normalizeRecentViewingItems(restoredViewings)
        recentViewing = snapshot.recentViewing ?: recentViewingItems.firstOrNull()
        searchHistoryItems += snapshot.searchHistory
            .map(String::trim)
            .filter(String::isNotEmpty)
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(MAX_SEARCH_HISTORY)
        selectedSources.putAll(snapshot.selectedSources.filter { (titleId, sourceId) ->
            titleId.isNotBlank() && sourceId.isNotBlank()
        })
        restoredSourceIds = selectedSources.mapNotNull { (titleId, id) ->
            val path = videoPageRoute(titleId) ?: return@mapNotNull null
            if (videoPageRoute(id) == path && "#source-stab" in id) path to id else null
        }.groupBy({ it.first }, { it.second })
        snapshot.downloads.forEach { task ->
            if (task.directUrlHash.isNotBlank() && task.id.isNotBlank()) {
                downloads.putIfAbsent(task.directUrlHash, task)
            }
        }
        snapshot.watchlist.forEach(::mergeWatchItem)
        snapshot.checkpoints.forEach(::mergeCheckpoint)
        pruneCheckpoints()
    }

    private fun persist() {
        val snapshot = VideoLibrarySnapshot(
            recentViewing = recentViewing,
            selectedSources = selectedSources.toMap(),
            downloads = downloads.values.toList(),
            recentViewingHistory = recentViewingItems.toList(),
            searchHistory = searchHistoryItems.toList(),
            watchlist = watchlist(),
            checkpoints = checkpoints.values.toList()
        )
        scope.launch {
            persistMutex.withLock { persistence.save(snapshot) }
        }
    }

    private fun normalizeRecentViewingItemsInPlace() {
        val normalized = normalizeRecentViewingItems(recentViewingItems)
        recentViewingItems.clear()
        recentViewingItems += normalized
    }

    private fun normalizeRecentViewingItems(items: List<VideoRecentViewing>): List<VideoRecentViewing> {
        val byTitle = linkedMapOf<String, VideoRecentViewing>()
        items.asSequence()
            .filter(::isValidRecentViewing)
            .sortedByDescending(VideoRecentViewing::viewedAtMillis)
            .forEach { item ->
                val key = recentTitleKey(item)
                val current = byTitle[key]
                if (current == null || item.viewedAtMillis > current.viewedAtMillis) {
                    byTitle[key] = item
                }
            }
        return byTitle.values.take(MAX_RECENT_VIEWING_TITLES)
    }

    private fun isValidRecentViewing(item: VideoRecentViewing): Boolean =
        item.titleId.isNotBlank() && item.titleName.isNotBlank() &&
            item.sourceId.isNotBlank() && item.episodeId.isNotBlank()

    private fun mergeWatchItem(incoming: VideoWatchItem) {
        if (videoPageRoute(incoming.title.detailUrl) == null || incoming.title.name.isBlank()) return
        val key = videoWatchTitleKey(incoming.title)
        val existing = watchlistItems[key]
        if (existing == null && watchlistItems.size >= MAX_WATCH_TITLES) return
        if (existing == null || incoming.lastCheckedAtMillis > existing.lastCheckedAtMillis) {
            watchlistItems[key] = incoming.copy(id = key)
        }
    }

    private fun mergeCheckpoint(incoming: VideoEpisodeCheckpoint) {
        if (!incoming.key.matches(Regex("[a-f0-9]{64}")) || incoming.positionMs !in 0L..MAX_VIDEO_POSITION_MS) return
        if (incoming.updatedAtMillis > (checkpoints[incoming.key]?.updatedAtMillis ?: -1L)) {
            checkpoints[incoming.key] = incoming
        }
    }

    private fun pruneCheckpoints() {
        if (checkpoints.size <= MAX_EPISODE_CHECKPOINTS) return
        val evicted = checkpoints.values.sortedBy(VideoEpisodeCheckpoint::updatedAtMillis)
            .take(checkpoints.size - MAX_EPISODE_CHECKPOINTS)
        evicted.forEach { checkpoints.remove(it.key) }
    }

    /**
     * Domains rotate, so the title URL host is deliberately ignored. Combining
     * the path with the normalized display name keeps two unrelated titles that
     * happen to share a path from collapsing into one history entry.
     */
    private fun recentTitleKey(item: VideoRecentViewing): String {
        val titleName = normalizeTitleName(item.titleName)
        val path = runCatching { URI(item.titleDetailUrl.trim()) }.getOrNull()
            ?.rawPath
            ?.trim('/')
            ?.takeIf { it.isNotBlank() }
            ?.lowercase(Locale.ROOT)
        return if (path != null) "path:$path|name:$titleName"
        else "id:${item.titleId.trim().lowercase(Locale.ROOT)}|name:$titleName"
    }

    private fun normalizeTitleName(value: String): String =
        value.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)


}

data class VideoRecentViewing(
    val titleId: String,
    val titleName: String,
    val sourceId: String,
    val episodeId: String,
    val positionMillis: Long,
    val viewedAtMillis: Long,
    val titleDetailUrl: String = "",
    val episodeLabel: String? = null,
    val posterUrl: String? = null
)

data class VideoLibrarySnapshot(
    val recentViewing: VideoRecentViewing? = null,
    val selectedSources: Map<String, String> = emptyMap(),
    val downloads: List<VideoDownloadTask> = emptyList(),
    val recentViewingHistory: List<VideoRecentViewing> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val watchlist: List<VideoWatchItem> = emptyList(),
    val checkpoints: List<VideoEpisodeCheckpoint> = emptyList()
)

internal const val MAX_RECENT_VIEWING_TITLES = 6
internal const val MAX_SEARCH_HISTORY = 12

interface VideoLibraryPersistence {
    fun load(): VideoLibrarySnapshot?

    suspend fun save(snapshot: VideoLibrarySnapshot)
}
