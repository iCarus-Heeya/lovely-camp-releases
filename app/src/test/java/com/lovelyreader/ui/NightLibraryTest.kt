package com.lovelyreader.ui

import androidx.compose.ui.graphics.Color
import com.lovelyreader.domain.Book
import com.lovelyreader.domain.ReadingProgress
import com.lovelyreader.ui.video.episodeRangeLabel
import com.lovelyreader.ui.video.episodeMarks
import com.lovelyreader.ui.video.filmCredits
import com.lovelyreader.ui.video.ranking.appliedFilterCount
import com.lovelyreader.video.ranking.*
import com.lovelyreader.ui.video.exactCatalogueResult
import com.lovelyreader.ui.video.visibleEpisodes
import com.lovelyreader.video.VideoEpisode
import com.lovelyreader.video.VideoTitle
import org.junit.Assert.*
import org.junit.Test

class NightLibraryTest {
    private val recent = Book("a", "风", "甲")
    private val other = Book("b", "风", "乙", sourceIds = listOf(LOCAL_TXT))
    private val last = Book("c", "山", "丙", sourceIds = listOf(LOCAL_TXT))
    private val books = listOf(other, recent, last)
    private val percent = mapOf("a" to 15, "b" to 0, "c" to 100)

    @Test fun allAndReadingPreserveTheSameResumeTargetWithoutDuplication() {
        val all = shelfSelection(books, recent, 0, percent::getValue)
        assertEquals(recent, all.feature)
        assertEquals(listOf(other, last), all.other)
        val reading = shelfSelection(books, recent, 1, percent::getValue)
        assertEquals(recent, reading.feature)
        assertTrue(reading.other.isEmpty())
    }

    @Test fun changingGroupNeverPromotesABookOutsideIt() {
        assertEquals(ShelfSelection(other, listOf(last)), shelfSelection(books, recent, 2, percent::getValue))
        assertEquals(ShelfSelection(last, emptyList()), shelfSelection(books, recent, 3, percent::getValue))
        assertEquals(ShelfSelection(null, emptyList()), shelfSelection(listOf(recent), recent, 2, percent::getValue))
        assertEquals(ShelfSelection(null, emptyList()), shelfSelection(emptyList(), recent, 0, percent::getValue))
    }

    @Test fun everyEligibleBookIsReachableEvenWhenSortingAndReplacingTheLead() {
        for (size in listOf(1, 2, 3, 12, 300)) {
            val list=(1..size).map { recent.copy(id=it.toString()) }
            for (lead in listOf(list.first(), list.last(), null, other)) {
                val shelf = shelfSelection(list,lead,0) { 15 }
                val displayed = listOfNotNull(shelf.feature) + shelf.other
                assertEquals(size,displayed.size)
                assertEquals(list.toSet(),displayed.toSet())
            }
        }
    }

    @Test fun chapterLabelBelongsOnlyToTheSavedPageAndOffset() {
        val p=ReadingProgress("a","",4,5,textOffset=647)
        val label=positionKey(5,647)+"第1章 / 风"
        assertEquals("第1章 / 风",shelfPlace(p,label))
        assertEquals("第 6 页",shelfPlace(p.copy(textOffset=null),label))
        assertEquals("第 6 页",shelfPlace(p.copy(textOffset=64),label))
        assertEquals("第 7 页",shelfPlace(p.copy(lastReadIndex=6),label))
        assertEquals("第 6 页",shelfPlace(p,null))
        assertNull(shelfPlace(null,label))
        assertNull(shelfPlace(ReadingProgress("a","",0),label))
    }

    @Test fun achromaticOrTransparentCoverCannotWashOutTheText() {
        val base=Color(0xff885533)
        assertEquals(base,coverLight(intArrayOf(0,0x00ffffff,-1,0xff141414.toInt()),base))
        val glow=coverLight(intArrayOf(-1,0xff2060fb.toInt(),0x00ff0000),base)
        assertTrue(glow.blue>glow.green && glow.green>glow.red)
        assertEquals(1f,glow.alpha,0f)
    }

    @Test fun onlyAnUnambiguousCataloguePickWithMatchingYearCanOpenDetails() {
        val hit=VideoTitle("a","The Camp","https://example.test/a",releaseInfo="2025-08-01")
        assertEquals(hit,exactCatalogueResult(" the camp ",2025,listOf(hit)))
        assertNull(exactCatalogueResult("The Camp",2025,listOf(hit,hit.copy(id="b"))))
        assertNull(exactCatalogueResult("The Camp",2025,listOf(hit.copy(releaseInfo="2024—2025"))))
        assertNull(exactCatalogueResult("The Camp",2025,listOf(hit.copy(releaseInfo=null))))
        assertNull(exactCatalogueResult("The Camp",2024,listOf(hit)))
        assertNull(exactCatalogueResult("The Camp II",2025,listOf(hit)))
        assertNull(exactCatalogueResult("The Camp",2025,listOf(hit.copy(detailUrl=""))))
        assertNull(exactCatalogueResult("The Camp",2025,emptyList()))
    }

    @Test fun episodeShortcutsRespectReversedOrderAndTheLastShortSection() {
        val all=(1..41).map { VideoEpisode("ep$it","s","第${it}集","",it) }
        val reverse=visibleEpisodes(all,true)
        assertEquals("1 – 20",episodeRangeLabel(all,0))
        assertEquals("41 – 22",episodeRangeLabel(reverse,0))
        assertEquals("21 – 2",episodeRangeLabel(reverse,20))
        assertEquals("1",episodeRangeLabel(reverse,40))
        assertEquals("ep1",all.first().id)
    }

    @Test fun duplicateNumbersBelongToProviderIdsInBothDirections() {
        val items = listOf("第6集", "第7集","第7集","第08集","第8集完结","第9集").mapIndexed { i, name ->
            VideoEpisode("link$i","s",name,"",i)
        }
        val marks=episodeMarks(items)
        assertEquals(4,marks.size)
        assertEquals("7A",marks.getValue("link1").chip)
        assertEquals("第7集 B",marks.getValue("link2").label)
        assertEquals("8A",marks.getValue("link3").chip)
        val reversed=visibleEpisodes(items,true)
        assertEquals("8B",marks.getValue(reversed[1].id).chip)
        assertEquals("8B – 7A",episodeRangeLabel(reversed.subList(1,5),0,marks))
        assertEquals("第7集",items[2].label)
        assertTrue(episodeMarks(listOf(items[0],items[1])).isEmpty())
    }

    @Test fun bylineUsesCompleteNamesInsteadOfADanglingLastCharacter() {
        assertEquals("朱智勋、秋英宇、何英 等",filmCredits("朱智勋、 秋英宇,何英、郑在光、尹"))
        assertEquals("独白",filmCredits(" 独白， "))
    }

    @Test fun initialPeriodDoesNotInflateTheFilterBadge() {
        val caps=RankingCapabilities(supportedPeriods=listOf(
            RankingFilterOption("annual","年度"),RankingFilterOption("month","月度")))
        val base=RankingRequest("aggregate","annual",RankingMediaType.MOVIE,null,null,null,null,24)
        assertEquals(0,base.appliedFilterCount(caps))
        assertEquals(1,base.copy(region="KR").appliedFilterCount(caps))
        assertEquals(2,base.copy(region="KR",year=2025).appliedFilterCount(caps))
        assertEquals(1,base.copy(period="month").appliedFilterCount(caps))
    }

    @Test fun seekableLocalFileUsesContentWhenAndroidChangesTheDocumentUri() {
        val file = java.io.File.createTempFile("camp", ".sample")
        try {
            fun key()=file.inputStream().use { clipSignature("本机.mp4",it.channel) }
            assertNull(key())
            file.writeBytes(ByteArray(80_000) { (it % 200).toByte() })
            val first = requireNotNull(key())
            assertEquals(first, key())
            assertEquals(first, clipStorageId("raw",first,false,null,null))
            assertEquals(first, clipStorageId("indexed",first,false,null,null))
            java.io.RandomAccessFile(file,"rw").use { it.seek(40_000); it.writeByte(7) }
            assertNotEquals(first, key())
        } finally {
            file.delete()
        }
    }

    @Test fun existingMovieHistoryDoesNotGetOverwrittenOrMergedOnAnAddressChange() {
        assertEquals("raw",clipStorageId("raw","a",true,null,null))
        assertEquals("raw",clipStorageId("indexed","a",false,null,"raw"))
        assertEquals("indexed",clipStorageId("indexed","a",true,null,"raw"))
        assertEquals("new",clipStorageId("raw","new",true,"old",null))
        assertEquals("cloud",clipStorageId("cloud",null,false,null,null))
    }
}
