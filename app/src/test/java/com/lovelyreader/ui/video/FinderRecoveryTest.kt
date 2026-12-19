package com.lovelyreader.ui.video

import org.junit.Test
import org.junit.Assert.*

class FinderRecoveryTest {
    @Test fun changingOrderPreservesIdsIncludingExtrasWithIdenticalNames() {
        val original=listOf("第01集","花絮","花絮").mapIndexed { i,label ->
            com.lovelyreader.video.VideoEpisode("e$i","source",label,"",i)
        }
        val reversed=visibleEpisodes(original,true)
        assertEquals(listOf("e2","e1","e0"),reversed.map { it.id })
        assertEquals(listOf("e0","e1","e2"),visibleEpisodes(original,false).map { it.id })
        assertSame(original[2],reversed[0])
        assertTrue(visibleEpisodes(emptyList(),true).isEmpty())
        assertEquals("甲、乙、丙",filmCredits("甲, 乙， 丙、"))
    }

    @Test fun failedSearchMustNotOfferUnavailableSourcePicker() {
        for (error in DramaRequestError.entries) {
            val state=DramaSearchUiState(message=dramaRequestErrorCopy(error),error=error,canRetry=true)
            val copy=finderFailureReason(state)
            assertTrue(copy.isNotBlank())
            assertFalse(copy.contains("切换片源"))
            assertFalse(copy.contains("没有找到"))
        }
    }

    @Test fun pageErrorsKeepTheirSpecificExplanation() {
        val reason="搜索结果暂时无法确认，请重试"
        assertEquals(reason,finderFailureReason(DramaSearchUiState(message=reason,error=DramaRequestError.Unavailable)))
    }
}
