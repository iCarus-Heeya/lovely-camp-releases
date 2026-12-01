package com.lovelyreader.video

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VideoLibraryRepositoryTest {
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
