package com.lovelyreader.video

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VideoLibraryRepositoryTest {
    @Test
    fun `watchlist alerts only when the same source has more regular episodes`() = runTest {
        val persistence = InMemoryVideoLibraryPersistence()
        val repository = VideoLibraryRepository(persistence, this)
        val title = VideoTitle("title", "追剧", "https://site.example/drama/42")
        assertTrue(repository.toggleWatchTitle(title, 1L))
        val item = repository.watchlist().single()
        repository.observeWatchItem(item, "line-a", 8, 2L)
        assertFalse(repository.watchlist().single().hasUpdate)
        repository.observeWatchItem(item, "line-a", 9, 3L)
        assertTrue(repository.watchlist().single().hasUpdate)
        repository.observeWatchItem(item, null, null, 4L)
        assertEquals(VideoWatchStatus.Unavailable, repository.watchlist().single().status)
        assertEquals(9, repository.watchlist().single().latestEpisodeNumber)
        repository.acknowledgeWatchUpdate(item.id)
        repository.observeWatchItem(item, "line-b", 12, 5L)
        advanceUntilIdle()
        val restored = VideoLibraryRepository(persistence, this).watchlist().single()
        assertFalse(restored.hasUpdate)
        assertEquals(12, restored.latestEpisodeNumber)
    }

    private val series = VideoTitle("title", "追剧", "https://site.example/drama/42")
    private val firstLine = VideoSource("title#source-stab81-0", series.id, "首线")
    private val savedLine = VideoSource("title#source-stab82-1", series.id, "原线")
    private val savedItem = VideoWatchItem(
        videoWatchTitleKey(series), series, 1L,
        latestEpisodeNumber = 16, seenThroughEpisode = 1,
        trackedSourceId = "https://old.example/drama/42#source-stab82-1"
    )

    @Test
    fun refreshBindsSavedLineEvenIfDomainOrOrderChanged() {
        val sources = listOf(firstLine, savedLine)
        assertEquals(savedLine, savedItem.watchSource(sources))
        assertEquals(savedLine, savedItem.copy(trackedSourceId = "stab82-1:原线").watchSource(sources))
        assertEquals(firstLine, savedItem.copy(trackedSourceId = null).watchSource(sources))
        assertEquals("stab81-0:首线", firstLine.watchSourceId())
    }

    @Test
    fun unknownAmbiguousAndRelabeledSourcesCannotResetWatchHistory() {
        assertNull(savedItem.watchSource(listOf(firstLine)))
        assertNull(savedItem.watchSource(listOf(savedLine, savedLine.copy(label = "另一个"))))
        assertNull(savedItem.copy(trackedSourceId = "stab82-1:其他").watchSource(listOf(savedLine)))
        assertNull(savedItem.copy(trackedSourceId = "https://site.example/drama/9#source-stab82-1")
            .watchSource(listOf(savedLine)))
    }

    @Test
    fun missingOrShorterLinePreservesUnacknowledgedEpisodesAfterReload() = runTest {
        val persistence = InMemoryVideoLibraryPersistence()
        val repository = VideoLibraryRepository(persistence, this)
        repository.toggleWatchTitle(series, 1L)
        val original = repository.watchlist().single()
        repository.observeWatchItem(original, savedItem.trackedSourceId, 1, 2L)
        repository.observeWatchItem(original, savedItem.trackedSourceId, 16, 3L)
        repository.observeWatchItem(original, savedItem.trackedSourceId, 15, 4L)
        repository.observeWatchItem(original, null, null, 5L)
        advanceUntilIdle()
        val actual = VideoLibraryRepository(persistence, this).watchlist().single()
        assertEquals(savedItem.copy(lastCheckedAtMillis = 5L, status = VideoWatchStatus.Unavailable), actual)
        assertTrue(actual.hasUpdate)
    }

    @Test
    fun `episode checkpoints persist independently of the most recently viewed entry`() = runTest {
        val persistence = InMemoryVideoLibraryPersistence()
        val repository = VideoLibraryRepository(persistence, this)
        val title = VideoTitle("title", "追剧", "https://site.example/drama/42")
        val source = VideoSource("title#source-a", title.id, "Line")
        val other = source.copy(id = "title#source-b")
        val first = VideoEpisode("first", source.id, "第1集", "https://site.example/episode/1", 1)
        val second = first.copy(id = "second", label = "第2集", url = "https://site.example/episode/2", position = 2)

        repository.recordViewing(title, source, first, 0L, 1L)
        repository.recordViewing(title, source, second, 0L, 2L)
        repository.recordEpisodePosition(title, source, first, 43_000L, 3L)
        advanceUntilIdle()
        val restored = VideoLibraryRepository(persistence, this)
        assertEquals(second.id, restored.recentViewing()?.episodeId)
        assertEquals(0L, restored.recentViewing()?.positionMillis)
        assertEquals(43_000L, restored.episodePosition(title, source, first))
        assertEquals(0L, restored.episodePosition(title, other, first.copy(sourceId = other.id)))
    }

    @Test
    fun `episode checks ignore trailers and combined labels`() {
        val template = VideoEpisode("one", "source", "", "https://site.example/watch", 1)
        val episodes = listOf("第 8 集", "第9集", "99集预告", "第10-11集", "20261130", "加更 99").map {
            template.copy(label = it)
        }
        assertEquals(9, latestNumberedVideoEpisode(episodes))
    }

    @Test
    fun `successful source is preferred over a source with recent failures`() = runTest {
        val repository = VideoLibraryRepository(InMemoryVideoLibraryPersistence(), this)
        repository.recordSourceResult("drama", "slow", success = false)
        repository.recordSourceResult("drama", "slow", success = false)
        repository.recordSourceResult("drama", "steady", success = true)

        assertEquals(listOf("steady", "slow"), repository.orderSources("drama", listOf("slow", "steady")))
    }

    @Test
    fun `selected source and recent viewing survive repository recreation`() = runTest {
        val persistence = InMemoryVideoLibraryPersistence()
        val title = VideoTitle("title-1", "A drama", "https://site.example/title-1")
        val source = VideoSource("source-1", title.id, "Line one")
        val episode = VideoEpisode("episode-1", source.id, "Episode 1", "https://site.example/episode-1", 0)

        VideoLibraryRepository(persistence, this).apply {
            selectSource(title.id, source.id)
            recordViewing(title, source, episode, positionMillis = 42_000L, viewedAtMillis = 99L)
        }
        advanceUntilIdle()

        val restored = VideoLibraryRepository(persistence, this)

        assertEquals(source.id, restored.selectedSourceId(title.id))
        assertEquals(
            VideoRecentViewing(title.id, title.name, source.id, episode.id, 42_000L, 99L, title.detailUrl, episode.label),
            restored.recentViewing()
        )
    }

    @Test
    fun `search history is trimmed deduplicated and survives repository recreation`() = runTest {
        val persistence = InMemoryVideoLibraryPersistence()
        val repository = VideoLibraryRepository(persistence, this)

        repository.recordSearchQuery("  first  ")
        repository.recordSearchQuery("second")
        repository.recordSearchQuery("FIRST")
        assertEquals(listOf("FIRST", "second"), repository.searchHistory())
        (1..MAX_SEARCH_HISTORY).forEach { index -> repository.recordSearchQuery("query-$index") }
        advanceUntilIdle()

        val restored = VideoLibraryRepository(persistence, this)
        assertEquals(MAX_SEARCH_HISTORY, restored.searchHistory().size)
        assertEquals("query-12", restored.searchHistory().first())
        assertEquals(0, restored.searchHistory().count { it.equals("first", ignoreCase = true) })

        restored.clearSearchHistory()
        advanceUntilIdle()
        assertEquals(emptyList<String>(), VideoLibraryRepository(persistence, this).searchHistory())
    }

    @Test
    fun `recent viewing history keeps newest item per rotated title path and a bounded tail`() = runTest {
        val persistence = InMemoryVideoLibraryPersistence()
        val repository = VideoLibraryRepository(persistence, this)

        fun record(id: String, name: String, host: String, viewedAt: Long) {
            val title = VideoTitle(id, name, "https://$host/drama")
            val source = VideoSource("$id-source", title.id, "Source")
            val episode = VideoEpisode("$id-episode-$viewedAt", source.id, "第${viewedAt}集", "https://$host/play/$viewedAt", 0)
            repository.recordViewing(title, source, episode, positionMillis = 0L, viewedAtMillis = viewedAt)
        }

        record("old-title", "Same Drama", "old.example", 100L)
        record("new-title", "Same Drama", "new.example", 200L)
        record("other-title", "Other Drama", "new.example", 300L)
        (1..4).forEach { index ->
            record("tail-$index", "Tail $index", "new.example", 300L + index)
        }
        advanceUntilIdle()

        val restored = VideoLibraryRepository(persistence, this)
        assertEquals(MAX_RECENT_VIEWING_TITLES, restored.recentViewingHistory().size)
        assertEquals(1, restored.recentViewingHistory().count { it.titleName == "Same Drama" })
        assertEquals("第200集", restored.recentViewingHistory().first { it.titleName == "Same Drama" }.episodeLabel)
        assertEquals("tail-4", restored.recentViewing()?.titleId)
    }

    @Test
    fun `legacy single recent viewing snapshot is still exposed as history`() = runTest {
        val title = VideoTitle("legacy", "Legacy", "https://old.example/legacy")
        val source = VideoSource("legacy-source", title.id, "Source")
        val episode = VideoEpisode("legacy-episode", source.id, "Episode 1", "https://old.example/episode", 0)
        val persistence = InMemoryVideoLibraryPersistence().apply {
            snapshot = VideoLibrarySnapshot(
                recentViewing = VideoRecentViewing(title.id, title.name, source.id, episode.id, 0L, 10L, title.detailUrl)
            )
        }

        val restored = VideoLibraryRepository(persistence, this)

        assertEquals(listOf(restored.recentViewing()), restored.recentViewingHistory())
        assertEquals(null, restored.recentViewing()?.episodeLabel)
    }

    @Test
    fun `queue deduplicates repeated direct URL and keeps the original task`() = runTest {
        val repository = VideoLibraryRepository(InMemoryVideoLibraryPersistence(), this)

        val first = repository.enqueueDownload(
            titleId = "title-1",
            sourceId = "source-1",
            episodeId = "episode-1",
            directUrl = "https://cdn.example/episode-1.mp4",
            systemDownloadId = 7L
        )
        val repeated = repository.enqueueDownload(
            titleId = "title-1",
            sourceId = "source-1",
            episodeId = "episode-1",
            directUrl = "https://cdn.example/episode-1.mp4",
            systemDownloadId = 8L
        )
        advanceUntilIdle()

        assertEquals(first, repeated)
        assertEquals(1, repository.downloadQueue().size)
        assertEquals(7L, repository.downloadQueue().single().systemDownloadId)
    }

    @Test
    fun `completion transition persists local URI for its matching queue task`() = runTest {
        val persistence = InMemoryVideoLibraryPersistence()
        val repository = VideoLibraryRepository(persistence, this)
        val queued = repository.enqueueDownload(
            titleId = "title-1",
            sourceId = "source-1",
            episodeId = "episode-1",
            directUrl = "https://cdn.example/episode-1.mp4"
        )
        advanceUntilIdle()

        val completed = repository.markCompleted(queued.directUrlHash, "content://downloads/17")
        advanceUntilIdle()

        val restored = VideoLibraryRepository(persistence, this).downloadQueue().single()

        assertEquals(VideoDownloadStatus.COMPLETED, completed?.status)
        assertEquals("content://downloads/17", completed?.localUri)
        assertEquals(completed, restored)
    }

    @Test
    fun `failure transition only changes the matching queue task`() = runTest {
        val repository = VideoLibraryRepository(InMemoryVideoLibraryPersistence(), this)
        val first = repository.enqueueDownload("title-1", "source-1", "episode-1", "https://cdn.example/episode-1.mp4")
        val second = repository.enqueueDownload("title-1", "source-1", "episode-2", "https://cdn.example/episode-2.mp4")
        advanceUntilIdle()

        val failed = repository.markFailed(second.directUrlHash)
        advanceUntilIdle()

        assertEquals(VideoDownloadStatus.FAILED, failed?.status)
        assertEquals(VideoDownloadStatus.QUEUED, repository.downloadQueue().single { it.id == first.id }.status)
        assertEquals(VideoDownloadStatus.FAILED, repository.downloadQueue().single { it.id == second.id }.status)
        assertNull(repository.markFailed("not-a-task"))
        assertNotNull(repository.downloadQueue().singleOrNull { it.id == second.id })
    }

    private class InMemoryVideoLibraryPersistence : VideoLibraryPersistence {
        var snapshot: VideoLibrarySnapshot? = null

        override fun load(): VideoLibrarySnapshot? = snapshot

        override suspend fun save(snapshot: VideoLibrarySnapshot) {
            this.snapshot = snapshot
        }
    }
}
