package com.lovelyreader.ui.video

import com.lovelyreader.video.VideoEpisode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeNavigationTest {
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

    private fun episode(source: String, position: Int) = VideoEpisode(
        id = "$source-$position",
        sourceId = source,
        label = "第 ${position} 集",
        url = "https://example.invalid/$source/$position",
        position = position
    )
}
