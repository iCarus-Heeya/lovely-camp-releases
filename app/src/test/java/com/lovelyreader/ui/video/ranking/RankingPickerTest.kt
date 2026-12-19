package com.lovelyreader.ui.video.ranking

import com.lovelyreader.video.ranking.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RankingPickerTest {
    private val caps = RankingCapabilities(
        supportedRegions=listOf(RankingFilterOption("CN","中国"),RankingFilterOption("KR","韩国")),
        supportedYears=listOf(2024,0,2026,2024),
        supportedPeriods=listOf(RankingFilterOption("annual","年度")),
        supportedGenres=listOf(RankingFilterOption("comedy","喜剧"))
    )
    private val base = RankingRequest("aggregate","annual",RankingMediaType.MOVIE,"KR",null,null,null,24,"next")
    private val groups = rankingSections(caps,base.region).associateBy { it.key }

    @Test fun useOnlySupportedOptionsAndPinSelectedRegion() {
        assertTrue(rankingSections(RankingCapabilities(),null).isEmpty())
        assertEquals(listOf("period","region","year","genre"),groups.keys.toList())
        assertEquals(listOf("KR","CN"),groups.getValue("region").options.map { it.id })
        assertEquals(listOf("2026","2024"),groups.getValue("year").options.map { it.id })
        assertSame(base,base.chooseFilter(groups.getValue("year"),"2025"))
    }

    @Test fun findByLocalizedNameCodeAndPartialYearWithinOneSection() {
        val countries=groups.getValue("region")
        assertEquals(listOf("CN"),countries.matching(" 中国 ").map { it.id })
        assertEquals(listOf("KR"),countries.matching("kr").map { it.id })
        assertEquals(2,countries.matching("  ").size)
        assertTrue(countries.matching("2024").isEmpty())
        assertEquals(listOf("2026","2024"),groups.getValue("year").matching("202").map { it.id })
    }

    @Test fun selectingAndResettingFacetsKeepsBoardMediaAndPageSize() {
        val edited = base.chooseFilter(groups.getValue("region"),"CN")
            .chooseFilter(groups.getValue("year"),"2024").chooseFilter(groups.getValue("genre"),"comedy")
        assertEquals("KR",base.region)
        assertEquals("next",base.cursor)
        assertEquals(base.copy(region="CN",year=2024,genre="comedy",cursor=null),edited)
        assertEquals("2024",edited.optionId("year"))
        assertEquals(listOf("年度榜","中国","2024","喜剧"),edited.facetLabels(caps))
        val anyYear = edited.chooseFilter(groups.getValue("year"),null)
        assertEquals("年度榜 · 不限发行年份",anyYear.facetLabels(caps).first())
        assertEquals(base.copy(period=null,region=null,cursor=null),edited.withoutFacets())
    }
}
