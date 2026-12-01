package com.lovelyreader.data

import com.lovelyreader.domain.Book
import com.lovelyreader.domain.BookStatus
import com.lovelyreader.domain.ReadingProgress
import com.lovelyreader.video.VideoEpisodeCheckpoint
import com.lovelyreader.video.VideoLibraryTransfer
import com.lovelyreader.video.VideoRecentViewing
import com.lovelyreader.video.VideoTitle
import com.lovelyreader.video.VideoWatchItem
import com.lovelyreader.video.videoWatchTitleKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryBackupCodecTest {
    @Test
    fun `new backup restores drama metadata and continues accepting a legacy backup`() {
        val books = LibrarySnapshot(books = emptyList(), progress = emptyList(), bookmarks = emptyList(), notes = emptyList())
        val title = VideoTitle("t", "小营地", "https://site.example/drama/t")
        val watched = VideoRecentViewing(title.id, title.name, "line", "ep1", 32_000L, 3L, title.detailUrl, "第1集")
        val drama = VideoLibraryTransfer(
            listOf(VideoWatchItem(videoWatchTitleKey(title), title, 1L)),
            listOf(watched),
            listOf(VideoEpisodeCheckpoint("a".repeat(64), 32_000L, 3L))
        )
        val encoded = LibraryBackupCodec.encode(books, drama)
        val restored = LibraryBackupCodec.decodeContents(encoded).getOrThrow()
        assertEquals(books, restored.books)
        assertEquals(drama, restored.drama)
        assertTrue(LibraryBackupCodec.decodeContents(encoded.replace("小营地", "另一部")).isFailure)
        assertNull(LibraryBackupCodec.decodeContents(LibraryBackupCodec.encode(books)).getOrThrow().drama)
    }

    @Test
    fun `backup round trip preserves reader data and validates checksum`() {
        val snapshot = LibrarySnapshot(
            books = listOf(Book("b1", "老婆的书", "作者", BookStatus.FINISHED)),
            progress = listOf(ReadingProgress("b1", "https://example.com/p1", 42)),
            bookmarks = emptyList(),
            notes = emptyList(),
            readerFontSize = 22,
            readerLineSpacing = 20,
            readerNightMode = true
        )

        val encoded = LibraryBackupCodec.encode(snapshot)
        val restored = LibraryBackupCodec.decode(encoded).getOrThrow()

        assertEquals(snapshot, restored)
        assertTrue(LibraryBackupCodec.decode(encoded.replace("老婆的书", "被篡改")).isFailure)
    }
}
