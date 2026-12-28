package com.lovelyreader.ui.video

import com.lovelyreader.video.VideoEpisode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeNavigationTest {
    @Test
    fun standbyShowsTheSavedPositionWithoutClaimingPlaybackHasStarted() {
        assertEquals("第01集  ·  上次看到 00:54", standbyEpisodeLabel("第01集", 54_390L))
        assertEquals("上次看到 1:01:03", standbyEpisodeLabel(null, 3_663_000L))
        assertEquals("第02集", standbyEpisodeLabel("第02集", 0L))
        assertNull(standbyEpisodeLabel(" ", 1_500L))
    }

    private val one = episode("main", 1)
    private val two = episode("main", 2)
    private val three = episode("main", 3)
    private val other = episode("alternate", 3)

    @Test
    fun `manual and automatic navigation stay in the current source and use episode order`() {
        val adjacent = adjacentEpisodes(two, listOf(three, other, two, one))
        assertEquals(one, adjacent.previous)
        assertEquals(three, adjacent.next)
    }

    @Test
    fun `last episode and changing sources never wrap to the first episode`() {
        assertNull(adjacentEpisodes(three, listOf(one, two, three)).next)
        assertNull(adjacentEpisodes(one, listOf(one, two, three)).previous)
        assertEquals(AdjacentEpisodes(null, null), adjacentEpisodes(two, listOf(other)))
    }

    @Test
    fun `unfinished scenes keep the exact checkpoint while completed or invalid ones restart`() {
        assertEquals(0L, safeResumePositionMillis(0L, 60_000L))
        assertEquals(915L, safeResumePositionMillis(915L, 60_000L))
        assertEquals(32_000L, safeResumePositionMillis(32_000L, 60_000L))
        assertEquals(59_500L, safeResumePositionMillis(59_500L, 60_000L))
        assertEquals(0L, safeResumePositionMillis(60_000L, 60_000L))
        assertEquals(0L, safeResumePositionMillis(-5L, 60_000L))
        assertEquals(0L, safeResumePositionMillis(90_000L, 60_000L))
        assertEquals(0L, safeResumePositionMillis(32_000L, 0L))
    }

    private fun episode(source: String, position: Int) = VideoEpisode(
        id = "$source-$position",
        sourceId = source,
        label = "第 ${position} 集",
        url = "https://example.invalid/$source/$position",
        position = position
    )
}
