package com.lovelyreader.ui

import com.lovelyreader.data.*
import com.lovelyreader.domain.*
import com.lovelyreader.video.*
import com.lovelyreader.source.collectNovelSearch
import com.lovelyreader.ui.video.ranking.rankingPeriodCopy
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class CampContinuityTest {
    private fun LibraryRepository.add(id: String, percent: Int) {
        addToShelf(Book(id,"书$id","作者",sourceIds=listOf(LOCAL_TXT)))
        cacheOfflineChapter(id,ChapterContent("正篇","local:$id","正文$id"))
        updateProgress(id,"local:$id",percent,percent,0)
    }

    @Test fun postersRemainStableAcrossScreensAndUseAllScenes() {
        val scenes = (1..150).map { i ->
            assertEquals(cinemaSeed(" 第$i 部 "), cinemaSeed("第$i 部"))
            cinemaScene(cinemaSeed("第$i 部"))
        }.toSet()
        assertEquals((0..7).toSet(), scenes)
        assertNotEquals(cinemaScene(cinemaSeed("海边一日")), cinemaScene(cinemaSeed("绝命毒师 第五季")))
    }

    @Test fun windowsLineEndingsSurviveBothOldAndNewSnapshots() {
        val body = "首段\r\n第二段\r第三段\n第四段 | @ \\r \\n\r\n完"
        val collection = LibraryRepository().apply {
            add("A", 15)
            add("B", 26)
            cacheOfflineChapter("A", ChapterContent("正文", "local:A", body))
            addBookmark(Bookmark("A","local:A",body))
        }.snapshot()
        val codec = LibrarySnapshotCodec()
        val encoded = codec.encode(collection)
        assertEquals(2, encoded.offlineChapters.lines().size)
        assertEquals(collection, codec.decode(encoded))
        val backup = LibraryBackupCodec.encode(collection)
        assertEquals(collection, LibraryBackupCodec.decode(backup).getOrThrow())

        // Before 135, only line feeds, pipes and backslashes were escaped.
        val oldField = body.replace("\\", "\\\\").replace("|", "\\p").replace("\n", "\\n")
        val legacy = encoded.copy(
            offlineChapters = "A|正文|local:A|$oldField\nB|正篇|local:B|正文B",
            bookmarks = "A|local:A|$oldField"
        )
        val restored = codec.decode(legacy)
        assertEquals(body, restored.offlineChapters.single { it.bookId == "A" }.content)
        assertEquals(body, restored.bookmarks.single().label)
        assertEquals(2, restored.offlineChapters.size)
    }

    @Test fun corruptBackupsNeverExposeContentOrPaths() {
        val original = LibraryRepository().apply { add("A",15) }.snapshot()
        val encoded = LibraryBackupCodec.encode(original)
        val truncated = encoded.take(encoded.length / 2)
        val tampered = encoded.replace("正文A","正文B")
        assertNotEquals(encoded, tampered)
        val invalid = LibraryBackupCodec.decodeContents(truncated).exceptionOrNull() as Exception
        val checksum = LibraryBackupCodec.decodeContents(tampered).exceptionOrNull() as Exception
        assertTrue(backupReadFailure(invalid).startsWith("未导入"))
        assertTrue(backupReadFailure(checksum).contains("校验失败"))
        assertFalse(backupReadFailure(org.json.JSONException("正文A")).contains("正文A"))
        assertFalse(backupReadFailure(java.io.IOException("private.json")).contains("private.json"))
    }

    @Test fun importOlderDataDoesNotReplaceShelfOrProgress() {
        val repo = LibraryRepository().apply { add("A",15) }
        val backup = LibraryBackupCodec.decode(LibraryBackupCodec.encode(repo.snapshot())).getOrThrow()
        repo.updateProgress("A","local:A",85,10,0)
        repo.add("B",30)
        repo.addBookmark(Bookmark("B","local:B","新书签"))
        val plan=planBackup(repo.snapshot(),backup)
        assertEquals(1,plan.localPositionsKept)
        assertEquals(0,plan.newBooks)
        val reopened=LibraryRepository().also { it.restore(plan.merged) }
        assertEquals(85,reopened.progressFor("A")?.percent)
        assertEquals(1,reopened.bookmarksFor("B").size)
        assertEquals("正文B",reopened.offlineChapterFor("B")?.content)
    }

    @Test fun mergeFillsHolesOnceAndKeepsIntentionalReread() {
        val local = LibraryRepository().apply { add("A",2); updateReaderPreferences(fontSize=22) }.snapshot()
        val incoming = LibraryRepository().apply {
            add("A",98); add("C",55); addBookmark(Bookmark("A","local:A","摘录"))
        }.snapshot()
        val first=planBackup(local,incoming)
        assertEquals(1,first.newBooks)
        assertEquals(1,first.newMarks)
        assertEquals(1,first.newFiles)
        assertEquals(2,first.merged.progress.first { it.bookId=="A" }.percent)
        assertEquals(22,first.merged.readerFontSize)
        assertEquals(first.merged,planBackup(first.merged,incoming).merged)
        assertEquals(local,planBackup(local,LibraryRepository().snapshot()).merged)
    }

    @Test fun invalidBookIdDoesNotReachChapterStorage() {
        val local = LibraryRepository().snapshot()
        for (id in listOf("../outside","bad\\id","..","")) {
            val bad = local.copy(books=listOf(Book(id,"N","A")))
            assertTrue(runCatching { planBackup(local,bad) }.isFailure)
        }
    }

    @Test fun lateWorkerDoesNotRewindOtherBooks() {
        val library = LibraryRepository().apply { add("A",15); add("B",40) }
        val stale = library.snapshot()
        library.updateProgress("B","local:B",99,9,0)
        library.addBookmark(Bookmark("B","local:B","新"))
        library.acceptDownload("A",stale)
        assertEquals(99,library.progressFor("B")!!.percent)
        assertEquals(1,library.bookmarksFor("B").size)
        library.deleteBook("A")
        library.acceptDownload("A",stale)
        assertNull(library.bookById("A"))
    }

    @Test fun quoteAndAnchorRoundTripEvenWithDelimitersAndNewlines() {
        for (word in listOf("reach me at a@b.test","@日落@","@|\\\n@星野","灯光，向左")) {
            val m=StarMark(3,word,word)
            val snap=LibraryRepository().apply {
                add("A",30);addBookmark(Bookmark("A","local:A",m.label()))
            }.snapshot()
            val restored=LibraryBackupCodec.decode(LibraryBackupCodec.encode(snap)).getOrThrow()
            assertEquals(m,StarMark.read(restored.bookmarks.single()))
            assertEquals(m,StarMark.read(Bookmark("A","local:A","星野@3@$word@$word")))
        }
        assertNull(StarMark.read(Bookmark("A","","星野2@3@100@x")))
        assertEquals(StarMark(0,"","a@b"),StarMark.read(Bookmark("A","","星野@0@a@b@")))
    }

    @Test fun firstPageAndReflow() {
        assertEquals(0,markDestination(StarMark(0,"","abc"),listOf("abc","def")))
        assertEquals(1,markDestination(StarMark(3,"","长街尽头"),listOf("风","在长街","尽头见","山")))
        assertEquals(99,readerPercent(999,1001))
        assertEquals(100,readerPercent(1000,1001))
        assertEquals(0,readerPercent(0,1))
    }

    @Test fun resultsArriveBeforeSlowSourceTimesOut() = runTest {
        val result=SearchResult("real","海","云","https://example.org/b")
        val events=mutableListOf<String>()
        val final=collectNovelSearch(this,listOf("real","slow","blocked"),200,report={ id,rows,error,done ->
            events += "$id/${rows.size}/$error/$done"
        }) { id,send ->
            when(id) {
                "real" -> { send(listOf(result));delay(35);listOf(result) }
                "slow" -> { delay(1000);emptyList() }
                else -> throw java.io.IOException("HTTP 403")
            }
        }
        assertEquals("real/1/null/false",events.first())
        assertEquals(listOf(result),final.matches)
        assertEquals("响应超时",final.reasons["slow"])
        assertEquals("站点限制访问",final.reasons["blocked"])
    }

    @Test fun annualPeriodDoesNotPromiseReleaseYear() {
        assertTrue(rankingPeriodCopy("年度",null).contains("不限发行年份"))
        assertFalse(rankingPeriodCopy("年度",2026).contains("不限"))
        assertEquals("本周",rankingPeriodCopy("本周",null))
    }

    @Test fun legacyQishuLinksUseOnlyTheConfirmedMobileSite() {
        val adapter=com.lovelyreader.source.QisuwangSource()
        val link="https://m.9qishu.com/yanqing/txt222.html?test=1"
        assertEquals("https://m.qishu77.cc/yanqing/txt222.html?test=1", adapter.transportUrl(link))
        for (wrong in listOf("http://m.9qishu.com/", "https://other.example/", "https://m.9qishu.com:444/a",
            "https://other.example@m.9qishu.com/a", "https://m.9qishu.com.example/a")) {
            assertTrue(runCatching { adapter.transportUrl(wrong) }.isFailure)
        }
    }

    @Test fun catalogContainsOnlyRealRecentResultsAndHonorsField() {
        fun row(i:Int) = SearchResult("qinkan","测试书$i","营地","https://www.qinkan.net/book/$i")
        val previous=(1..500).map(::row)
        val newest=row(11).copy(summary="new")
        val index=indexCatalog(previous,listOf(newest))
        assertEquals(480,index.size)
        assertEquals(newest,index.first())
        assertEquals(1,index.count{it.bookUrl==newest.bookUrl})
        assertTrue(cachedSuggestions(index,emptyList(),"营地",FieldKind.Title).isEmpty())
        assertEquals(8,cachedSuggestions(index,emptyList(),"营地",FieldKind.Author).size)
        assertTrue(newest !in cachedSuggestions(index,listOf(newest),"测试书11",FieldKind.Both))
    }

    @Test fun textOffsetSurvivesBackupAndLayoutChanges() {
        val repo=LibraryRepository().apply { add("A",4) }
        val old=LibraryBackupCodec.decode(LibraryBackupCodec.encode(repo.snapshot())).getOrThrow()
        assertNull(old.progress.single().textOffset)
        repo.updateProgress("A","local:A",4,5,0,textOffset=550)
        repo.rebindChapter("A","local:A2")
        val pos=LibraryBackupCodec.decode(LibraryBackupCodec.encode(repo.snapshot())).getOrThrow().progress.single()
        assertEquals(550,pos.textOffset)
        assertEquals(5,pageAtOffset(IntArray(10) { it*110 },pos.textOffset,0))
        assertEquals(9,pageAtOffset(IntArray(20) { it*60 },pos.textOffset,0))
        assertEquals(5,pageAtOffset(IntArray(20) { it*60 },null,5))
        assertEquals(0,pageAtOffset(IntArray(0),550,2))
        assertEquals(0,pageAtOffset(IntArray(5) { it*50 },0,4))
    }

    @Test fun measurementWindowsRespectUnicodePairs() {
        val raw="春天🌱刚刚好 🌜"
        val chunks=splitReaderTextIntoCharacterBoundedChunks(raw,3)
        assertEquals(raw,chunks.joinToString(""))
        assertTrue(chunks.none { it.first().isLowSurrogate() || it.last().isHighSurrogate() })
    }
}
