package com.lovelyreader.ui

import com.lovelyreader.source.collectNovelSearch
import com.lovelyreader.source.searchIndexPages
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.delay
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import com.lovelyreader.data.LibraryBackupCodec
import com.lovelyreader.data.LibraryRepository
import com.lovelyreader.data.LibrarySnapshotCodec
import com.lovelyreader.data.mergedDownloadPosition
import com.lovelyreader.domain.Book
import com.lovelyreader.domain.Bookmark
import com.lovelyreader.domain.ReadingProgress
import com.lovelyreader.video.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class StarUpgradeTest {
    private val before = ReadingProgress("old", "original", 63, 91, 8)
    private val title = VideoTitle("id","夜渡","https://example.org/show/942","https://example.org/p.webp")
    private val history = VideoRecentViewing("id","夜渡","line","ep8",752000L,103L,
        "https://old.example.org/show/942","第8集")
    private val watch = VideoWatchItem(videoWatchTitleKey(title),title,12,10,8,"line",33,VideoWatchStatus.Checked)

    @Test fun chapterRetryChangesOnlyAddress() {
        val repo=LibraryRepository()
        repo.addToShelf(Book("old","晚风","林"))
        repo.updateProgress("old","original",63,91,8)
        repo.rebindChapter("old","next")
        assertEquals(before.copy(chapterUrl="next"),repo.progressFor("old"))
    }

    @Test fun workerMayNotReplaceNewerPosition() {
        val another=before.copy(bookId="new")
        val latest=listOf(another,before)
        val stale=before.copy(chapterUrl="new-url",percent=0,lastReadIndex=0,lastReadOffset=0)
        assertEquals(listOf(another,before.copy(chapterUrl="new-url")),mergedDownloadPosition("old",latest,listOf(stale)))
        assertEquals(latest,mergedDownloadPosition("old",latest,emptyList()))
        assertEquals(listOf(stale),mergedDownloadPosition("old",emptyList(),listOf(stale)))
    }

    @Test fun oldAndNewBookmarksAndOfflineTextSurviveV2() {
        val text="书名：《晚风》\n作者：林\n第一章 一\n她收起伞，月光洒进巷口。"
        val story=readPersonalStory(text.byteInputStream(),"no.txt")
        val repo=LibraryRepository()
        val id=story.book.id
        assertEquals("晚风",story.book.title)
        assertEquals("林",story.book.author)
        repo.addToShelf(story.book)
        repo.cacheOfflineChapter(id,story.chapter)
        repo.updateProgress(id,story.chapter.url,63,9,2)
        repo.addBookmark(Bookmark(id,story.chapter.url,"原书签"))
        val mark=StarMark(9,"她收起伞，@ 月光 | 一\n二","她收起伞")
        repo.addBookmark(Bookmark(id,story.chapter.url,mark.label()))
        val transfer=VideoLibraryTransfer(listOf(watch),listOf(history),listOf(VideoEpisodeCheckpoint("a".repeat(64),752000,103)))
        val backup=LibraryBackupCodec.encode(repo.snapshot(),transfer)
        val restored=LibraryBackupCodec.decodeContents(backup).getOrThrow()
        val after=LibraryRepository().apply {restore(restored.books)}
        assertEquals(repo.bookById(id),after.bookById(id))
        assertEquals(repo.progressFor(id),after.progressFor(id))
        assertEquals(text,after.offlineChapterFor(id)?.content)
        assertEquals("原书签",after.bookmarksFor(id)[0].label)
        assertEquals(mark,StarMark.read(after.bookmarksFor(id)[1]))
        assertEquals(transfer,restored.drama)
    }

    @Test fun legacyHistoryNeedsNoPosterAndKeepsEpisodeTime() {
        val original=VideoLibrarySnapshot(recentViewing=history,recentViewingHistory=listOf(history),
            selectedSources=mapOf("id" to "line"),searchHistory=listOf("夜渡"),watchlist=listOf(watch),
            checkpoints=listOf(VideoEpisodeCheckpoint("3".repeat(64),752000,103)))
        val encoded=VideoLibraryJson.encode(original)
        assertFalse(encoded.getJSONObject("recent").has("posterUrl"))
        val after=VideoLibraryJson.decode(JSONObject(encoded.toString()))
        assertEquals(original,after)
        val merged=starShows(after.recentViewingHistory,after.watchlist)
        assertEquals(1,merged.size)
        assertEquals("第8集  ·  12:32",merged.single().seen)
        assertTrue(merged.single().watch!!.hasUpdate)
        assertEquals("更新至第 10 集",merged.single().latest)
        assertEquals(title.posterUrl,merged.single().art)
    }

    @Test fun noMatchingJustByName() {
        val two=starShows(listOf(history.copy(titleDetailUrl="https://example.org/show/943")),listOf(watch))
        assertEquals(2,two.size)
        assertNull(two.first().watch)
        assertNull(two.last().recent)
        assertEquals(history.positionMillis,two.first().recent?.positionMillis)
    }

    @Test fun posterMetadataRoundTrip() {
        val newer=history.copy(posterUrl=title.posterUrl)
        val snap=VideoLibrarySnapshot(recentViewing=newer,recentViewingHistory=listOf(newer))
        assertEquals(newer,VideoLibraryJson.decode(VideoLibraryJson.encode(snap)).recentViewing)
    }

    @Test fun shortPersonalBookAndDuplicateFileDoNotLoseProgress() {
        val a=readPersonalStory("小短篇\r\n风起。".byteInputStream(),"北.txt")
        val b=readPersonalStory("小短篇\n风起。".byteInputStream(),"南.txt")
        assertEquals(a.book.id,b.book.id)
        val repo=LibraryRepository()
        repo.addToShelf(a.book)
        repo.cacheOfflineChapter(a.book.id,a.chapter)
        repo.updateProgress(a.book.id,a.chapter.url,100,0,0)
        val codec=LibrarySnapshotCodec()
        val restored=LibraryRepository().apply{restore(codec.decode(codec.encode(repo.snapshot())))}
        assertEquals(a.chapter,restored.offlineChapterFor(b.book.id))
        assertEquals(100,restored.progressFor(b.book.id)?.percent)
    }

    @Test fun localPrefaceIsRetainedWithoutRepaginatingLegacyDownloads() {
        val text="给春天的一封信\n序言。\n第1章 湖\n波光。\n第2章 夜\n星空。"
        val legacy=splitIntoChapters(text)
        val personal=splitIntoChapters(text,includeFrontMatter=true)
        assertEquals(2,legacy.size)
        assertEquals(legacy,personal.drop(1))
        assertEquals("给春天的一封信\n序言。",personal.first().second)
    }

    @Test fun plainTitleNeedsAnAuthorLine() {
        val file="export_1.txt"
        assertEquals("港湾里的房间",readPersonalStory("港湾里的房间\n\n作者：沈砚\n第一章".byteInputStream(),file).book.title)
        assertEquals("export_1",readPersonalStory("风起。\n第二行".byteInputStream(),file).book.title)
    }

    @Test fun personalTextDecodingAndBounds() {
        val text="《山的另一边》\n作者：林\n第一章 夏夜"
        listOf(Charsets.UTF_8,Charsets.UTF_16,charset("GB18030")).forEach {
            val book=readPersonalStory(text.toByteArray(it).inputStream(),"test.txt")
            assertEquals(text,book.chapter.content)
            assertEquals("山的另一边",book.book.title)
        }
        assertTrue(runCatching{readPersonalStory("\u0000abc".byteInputStream(),"a")}.isFailure)
        assertTrue(runCatching{readPersonalStory("\n ".byteInputStream(),"b")}.isFailure)
        assertTrue(runCatching{byteArrayOf(1,2,3).inputStream().readBounded(2)}.isFailure)
    }

    @Test fun anchorsHandleRepagination() {
        val mark=StarMark(6,"","长街")
        assertEquals(1,markDestination(mark,listOf("风","在长街上","月")))
        assertEquals(2,markDestination(mark,listOf("风","山","月")))
        assertNull(StarMark.read(Bookmark("1","2","旧版书签")))
        assertEquals("01:01:02",starClock(3662000))
        assertEquals("00:00",starClock(-1))
    }

    @Test fun multiPageSourceKeepsEarlierMatchAndReportsOfflineAsFailure() = runTest {
        val book=com.lovelyreader.domain.SearchResult("a","长夏","江","https://example.org/1")
        val result=collectNovelSearch(this,listOf("a","b"),100) { id, publish ->
            searchIndexPages("长 夏",listOf("first","later"),publish) { page ->
                if (id=="b") throw java.io.IOException()
                if (page=="later") delay(2000)
                listOf(book,book)
            }
        }
        assertEquals(listOf(book),result.matches)
        assertEquals(setOf("a","b"),result.failed)
        assertEquals(100L,testScheduler.currentTime)
    }

    @Test fun slowSourceDoesNotKeepTheSearchOpenOrEraseOtherResults() = runTest {
        val hit=com.lovelyreader.domain.SearchResult("ok","春水","云","https://example.org/book")
        val result=collectNovelSearch(this,listOf("slow","ok","failed"),100) { id, _ ->
            when(id) {
                "slow" -> withContext(NonCancellable) { delay(20000);listOf(hit.copy(title="过期")) }
                "ok" -> listOf(hit)
                else -> throw java.io.IOException("offline")
            }
        }
        assertEquals(100L,testScheduler.currentTime)
        assertEquals(listOf(hit),result.matches)
        assertEquals(setOf("slow","failed"),result.failed)
        assertEquals(setOf("ok"),result.completed)
    }
}
