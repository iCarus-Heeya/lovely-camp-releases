package com.lovelyreader.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderDockTest {
    private val headings = listOf(
        ReaderChapter("第一章  夜航", 3), ReaderChapter("航海日记", 5),
        ReaderChapter("灯塔 Lighthouse", 5), ReaderChapter("尾声", 16)
    )

    @Test fun restoreUsesTheSameTextAcrossDensityAndPageCountChanges() {
        val display = ReaderViewport(576, 1024, 2f, 1f)
        assertTrue(display != display.copy(density = 2.25f))
        assertTrue(display != display.copy(fontScale = 1.3f))
        val original = intArrayOf(0, 117, 237, 358, 477, 598, 723)
        val narrow = intArrayOf(0, 102, 205, 310, 414, 515, 590, 700)
        val start = original[5]
        val reflowed = pageAtOffset(narrow, start, 5)
        assertEquals(6, reflowed)
        assertEquals(5, pageAtOffset(original, start, reflowed))
        assertEquals(5, pageAtOffset(narrow, null, 5))
    }

    @Test fun findChapterUsesLastHeadingOnPageAndHandlesFrontMatter() {
        assertEquals(-1,readingChapterIndex(emptyList(),0))
        assertEquals(-1,readingChapterIndex(headings,2))
        assertEquals(0,readingChapterIndex(headings,3))
        assertEquals(0,readingChapterIndex(headings,4))
        assertEquals(2,readingChapterIndex(headings,5))
        assertEquals(2,readingChapterIndex(headings,15))
        assertEquals(3,readingChapterIndex(headings,16))
        assertEquals(3,readingChapterIndex(headings,999))
    }

    @Test fun chapterSearchReturnsOriginalIndices() {
        assertEquals(listOf(0,1),chapterMatches(headings," 航 "))
        assertEquals(listOf(2),chapterMatches(headings," LIGHT "))
        assertEquals(headings.indices.toList(),chapterMatches(headings,"  "))
        assertTrue(chapterMatches(headings,"番外").isEmpty())
    }

    @Test fun stepAndConfirmRoundTripBothEndpointsAndInteriorPages() {
        for (count in listOf(1,2,122,17353)) {
            for(page in 0 until count) {
                assertEquals(page,readerPageForProgress(pageFraction(page,count),count))
            }
        }
        assertEquals(0f,pageFraction(1,0),0f)
        assertEquals(0f,pageFraction(-1,122),0f)
        assertEquals(1f,pageFraction(122,122),0f)
    }
}
