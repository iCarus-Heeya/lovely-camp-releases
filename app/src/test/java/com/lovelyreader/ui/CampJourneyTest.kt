package com.lovelyreader.ui

import com.lovelyreader.data.*
import com.lovelyreader.domain.Book
import com.lovelyreader.ui.video.DramaPage
import com.lovelyreader.ui.video.resumeHint
import com.lovelyreader.ui.video.playerJump
import com.lovelyreader.ui.video.playerHeadingSize
import com.lovelyreader.ui.video.nextPlaybackSpeed
import com.lovelyreader.ui.video.playerReturnPage
import com.lovelyreader.video.*
import org.junit.Assert.*
import org.junit.Test

class CampJourneyTest {
    @Test fun reducedMotionHonorsEitherSetting() {
        assertFalse(motionDisabled(false, true))
        assertTrue(motionDisabled(true, true))
        assertTrue(motionDisabled(false, false))
        assertTrue(motionDisabled(true, false))
    }

    @Test fun automaticJacketFollowsTheWorkAndNeverOverridesAManualChoice() {
        assertEquals(5, jacketDesign("风吹月光","小营地").pattern)
        assertEquals(4, jacketDesign("小小灯塔","营地").pattern)
        assertEquals(jacketDesign("长路","作者"),jacketDesign("长路","作者"))
        (0..5).forEach {
            val specified=jacketDesign("风吹月光","小营地",it)
            assertEquals(it,specified.pattern)
            assertEquals(it,specified.palette)
        }
        val samples=(1..150).map { jacketDesign("无题$it","作者") }
        assertTrue(samples.all { it.palette in 0..11 && it.pattern in 0..5 })
        assertTrue(samples.map { it.palette }.toSet().size>6)
    }

    @Test fun checkedInputAppliesTheSameContentGuardOnRestoreAndOnWorkerCompletion() {
        val local=Book("txt","本地","作者",sourceIds=listOf(LOCAL_TXT))
        val remote=Book("web","远端","作者",sourceIds=listOf("web"))
        val tiny=OfflineChapter("txt","标题","local://a","正文")
        val invalid=tiny.copy(bookId="web",content="<div> </div>".repeat(200))
        val snapshot=LibrarySnapshot(listOf(local,remote),emptyList(),emptyList(),emptyList(),
            offlineChapters=listOf(tiny,invalid,tiny.copy(bookId="absent")),partialChapters=listOf(invalid))
        val checked=CheckedLibrary(snapshot)
        assertEquals(listOf(tiny),checked.snapshot.offlineChapters)
        assertTrue(checked.snapshot.partialChapters.isEmpty())
        val store=LibraryRepository().apply { restoreChecked(checked) }
        assertEquals("正文",store.offlineChapterFor("txt")?.content)
        assertNull(store.offlineChapterFor("web"))
        val chapter=invalid.copy(content="晚风从山谷吹向海面，灯塔在星空下亮起。".repeat(100))
        store.acceptDownload("web",CheckedLibrary(snapshot.copy(offlineChapters=listOf(chapter))).snapshot)
        assertSame(chapter.content,store.offlineChapterFor("web")?.content)
    }

    @Test fun inlineActionSurvivesTransferAndRestart() {
        assertEquals(BookAction.Add, bookAction(false, false, null))
        assertEquals(BookAction.Receiving, bookAction(false, true, null))
        assertEquals(BookAction.Receiving, bookAction(true, true, DownloadState.Failed))
        assertEquals(BookAction.Open, bookAction(true, false, DownloadState.Ready))
        assertEquals(BookAction.Retry, bookAction(true, false, DownloadState.Failed))
        assertEquals(BookAction.Retry, bookAction(true, false, DownloadState.Downloading))
    }

    @Test fun downloadProgressNeverInventsAPercentage() {
        val s = BookDownloadStatus(totalChapters=1, downloadedChapters=1)
        assertNull(s.transferFraction())
        assertEquals(.25f,s.copy(totalChapters=4).transferFraction())
        assertEquals(.6f,s.copy(totalChapters=4,downloadedBytes=3,totalBytes=5).transferFraction())
        assertEquals(1f,s.copy(downloadedBytes=7,totalBytes=5).transferFraction())
    }

    private fun viewing(id:String) = VideoRecentViewing(id, "同名", "s", "e", 1234, 100,
        "https://example.org/detail/$id.html", "第 1 集")
    private fun watch(id:String, seen:Int?) = VideoTitle(id, "同名","https://example.org/detail/$id.html")
        .let { VideoWatchItem(videoWatchTitleKey(it), it, 1L, 2, seen) }

    @Test fun eachTitleHasOnePositionButDifferentWorksCanShareAName() {
        val shows=starShows(listOf(viewing("a"),viewing("b"),viewing("a")),listOf(watch("a",1)))
        val rows=cinemaSelection(shows,CinemaGroup.Recent)
        assertEquals("a",rows.lead?.watch?.title?.id)
        assertEquals("b",rows.remaining.single().recent?.titleId)
    }

    @Test fun updatesRequireBothAKnownEpisodeAndAnOlderCheckpoint() {
        val shows=starShows(listOf(viewing("a")),listOf(watch("a",2),watch("b",null),watch("c",1)))
        val updates=cinemaSelection(shows,CinemaGroup.Updated)
        assertEquals("c",updates.lead?.watch?.title?.id)
        assertTrue(updates.remaining.isEmpty())
        assertEquals(2,cinemaSelection(shows,CinemaGroup.Saved).remaining.size)
        assertTrue(cinemaSelection(shows,CinemaGroup.Recent).remaining.isEmpty())
        assertNull(cinemaSelection(emptyList(),CinemaGroup.Updated).lead)
    }

    @Test fun sameTitleOrEpisodeOnAnotherLineCannotStealTheContinueButton() {
        val title=watch("a",null).title
        val source=VideoSource("s",title.id,"A")
        val episode=VideoEpisode("e","s","第 1 集","https://example.org/1.html",1)
        fun match(v:VideoRecentViewing)=resumeHint(title,source,listOf(episode),listOf(v))
        assertEquals(episode to 1234L, match(viewing("a")))
        assertNull(match(viewing("b")))
        assertNull(match(viewing("a").copy(sourceId="another")))
        assertNull(match(viewing("a").copy(episodeId="other")))
        assertNull(match(viewing("a").copy(positionMillis=0L)))
        assertEquals(episode to 1234L,match(viewing("a").copy(episodeId="key#episode-https://mirror.example/1.html")))
    }

    @Test fun speedAndHelpKeepRoomForTheWidestRateWhileLoading() {
        assertEquals(22, playerHeadingSize(360, 1f))
        assertTrue(playerHeadingSize(320, 1.35f) in 14..18)
        assertTrue(playerHeadingSize(320, 2f) < 14)
        assertEquals(listOf(1f, 1.25f, 1.5f, 2f, .75f, 1f), generateSequence(1f, ::nextPlaybackSpeed).take(6).toList())
    }

    @Test fun playerTapRegionsUseRelativeWidths() {
        assertEquals(-10000L,playerJump(.12f))
        assertEquals(10000L,playerJump(.87f))
        assertEquals(0L,playerJump(.33f))
        assertEquals(0L,playerJump(.5f))
        assertEquals(0L,playerJump(.67f))
    }

    @Test fun recentEpisodesCanOpenDirectlyOnlyWithAUsableDetailRoute() {
        assertEquals("a",StarShow(viewing("a"),null).detailTitle?.id)
        assertNull(StarShow(viewing("a").copy(titleDetailUrl=""),null).detailTitle)
        assertNull(StarShow(viewing("a").copy(titleDetailUrl="file:///tmp"),null).detailTitle)
    }

    @Test fun chapterStreamPreservesLegacyBoundariesAndDoesNotDropSingleHeadings() {
        val intro="卷外\n前言"
        val first="第一章 山\n山风"
        val last="第二章 海\n潮汐"
        val all="$intro\n\n$first\n\n$last"
        assertEquals(listOf("" to first),splitIntoChapters(first))
        assertEquals(listOf("第一章 山" to first,"第二章 海" to last),splitIntoChapters(all))
        assertEquals("卷首" to intro,splitIntoChapters(all,true).first())
        val many=(1..1500).joinToString("\n\n") { "第${it}章 灯塔\n新的段落。" }
        assertEquals(1500,splitIntoChapters(many).size)
        assertEquals("第1500章 灯塔",splitIntoChapters(many).last().first)
    }

    @Test fun fallbackColoursVaryEvenWithinTheSameScene() {
        val shades = (1..240).map { cinemaSeed("故事 $it") }
            .groupBy(::cinemaScene).values.map { it.map(::cinemaPalette).distinct().size }
        assertEquals(8, shades.size)
        assertTrue(shades.all { it >= 4 })
        val first = cinemaSeed("轧戏")
        val second = cinemaSeed("八仙！")
        assertNotEquals(cinemaScene(first), cinemaScene(second))
        assertNotEquals(cinemaPalette(first), cinemaPalette(second))
        assertEquals(first, cinemaSeed("  轧戏  "))
    }

    @Test fun leavingAnUnresolvedResumeCannotLandOnAnEmptyDetailPage() {
        assertEquals(DramaPage.Home,playerReturnPage(true,false))
        assertEquals(DramaPage.Detail,playerReturnPage(false,true))
        assertEquals(DramaPage.Detail,playerReturnPage(true,true))
    }
}
