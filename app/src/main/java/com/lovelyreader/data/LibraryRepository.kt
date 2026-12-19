package com.lovelyreader.data

import com.lovelyreader.domain.AppTheme
import com.lovelyreader.domain.Book
import com.lovelyreader.domain.Bookmark
import com.lovelyreader.domain.HusbandNote
import com.lovelyreader.domain.ReadingProgress
import com.lovelyreader.domain.ChapterContent
import com.lovelyreader.domain.PartialChapter
import com.lovelyreader.source.SourceContentGuard
import com.lovelyreader.source.NormalizedBookIdentity
import com.lovelyreader.source.normalizedAuthorKey
import com.lovelyreader.source.normalizedTitleKey

internal const val LOCAL_TXT = "camp-local-txt"

const val defaultReaderFontSize = 20

/** Validate immutable chapter input off the UI thread. Applying it to the live
 * repository is still synchronous, so a reader never sees half a restore. */
internal class CheckedLibrary(raw: LibrarySnapshot) {
    val snapshot: LibrarySnapshot
    init {
        val books = raw.books.associateBy { it.id }
        snapshot = raw.copy(
            offlineChapters = raw.offlineChapters.filter { chapter ->
                val book = books[chapter.bookId] ?: return@filter false
                if (LOCAL_TXT in book.sourceIds) chapter.content.isNotBlank()
                else SourceContentGuard.isReadableNovelText(chapter.content)
            },
            partialChapters = raw.partialChapters.filter {
                it.bookId in books && SourceContentGuard.isReadableNovelText(it.content)
            }
        )
    }
}

class LibraryRepository {
    private val books = linkedMapOf<String, Book>()
    private val progress = linkedMapOf<String, ReadingProgress>()
    private val bookmarks = mutableListOf<Bookmark>()
    private val notes = mutableListOf<HusbandNote>()
    private val seenTitles = linkedSetOf<String>()
    private val seenBooks = linkedSetOf<NormalizedBookIdentity>()
    private val offlineChapters = linkedMapOf<String, OfflineChapter>()
    private val partialChapters = linkedMapOf<String, MutableList<OfflineChapter>>()
    private val blockedLegacyBookIds = setOf("demo-glory")

    var readerFontSize: Int = defaultReaderFontSize
        private set
    var readerNightMode: Boolean = false
        private set
    var readerLineSpacing: Int = 16
        private set
    var appTheme: AppTheme = AppTheme.Warm
        private set

    fun addToShelf(book: Book) {
        books[book.id] = book
        markSeenBook(book.title, book.author)
    }

    fun bookshelf(): List<Book> = books.values.toList()

    fun bookById(bookId: String): Book? = books[bookId]

    fun deleteBook(bookId: String) {
        books.remove(bookId)
        progress.remove(bookId)
        bookmarks.removeAll { it.bookId == bookId }
        offlineChapters.remove(bookId)
        partialChapters.remove(bookId)
    }

    fun updateProgress(
        bookId: String,
        chapterUrl: String,
        percent: Int,
        lastReadIndex: Int = 0,
        lastReadOffset: Int = 0,
        textOffset: Int? = null
    ) {
        progress[bookId] = ReadingProgress(
            bookId = bookId,
            chapterUrl = chapterUrl,
            percent = percent.coerceIn(0, 100),
            lastReadIndex = lastReadIndex.coerceAtLeast(0),
            lastReadOffset = lastReadOffset.coerceAtLeast(0),
            textOffset = textOffset?.coerceAtLeast(0)
        )
    }

    fun rebindChapter(id: String, url: String) {
        val p = progressFor(id)
        updateProgress(id, url, p?.percent ?: 0, p?.lastReadIndex ?: 0, p?.lastReadOffset ?: 0, p?.textOffset)
    }

    fun progressFor(bookId: String): ReadingProgress? = progress[bookId]

    fun lastReadPositionFor(bookId: String): Pair<Int, Int> {
        val p = progress[bookId]
        return (p?.lastReadIndex ?: 0) to (p?.lastReadOffset ?: 0)
    }

    fun updateReaderPreferences(
        fontSize: Int? = null,
        lineSpacing: Int? = null,
        nightMode: Boolean? = null,
        theme: AppTheme? = null
    ) {
        fontSize?.let { readerFontSize = it.coerceIn(14, 24) }
        lineSpacing?.let { readerLineSpacing = it.coerceIn(12, 32) }
        nightMode?.let { readerNightMode = it }
        theme?.let { appTheme = it }
    }

    fun readerPreferences(): Pair<Int, Boolean> = readerFontSize to readerNightMode

    fun readerLineSpacing(): Int = readerLineSpacing

    fun cacheOfflineChapter(bookId: String, chapter: ChapterContent) {
        offlineChapters[bookId] = OfflineChapter(
            bookId = bookId,
            title = chapter.title,
            url = chapter.url,
            content = chapter.content
        )
    }

    fun cachePartialChapter(bookId: String, chapter: PartialChapter) {
        if (!SourceContentGuard.isReadableNovelText(chapter.content)) return
        val list = partialChapters.getOrPut(bookId) { mutableListOf() }
        val index = list.indexOfFirst { it.url == chapter.url }
        val offline = OfflineChapter(
            bookId = bookId,
            title = chapter.title,
            url = chapter.url,
            content = chapter.content
        )
        if (index >= 0) {
            list[index] = offline
        } else {
            list += offline
        }
    }

    fun cachePartialChapters(bookId: String, chapters: List<PartialChapter>) {
        chapters.forEach { cachePartialChapter(bookId, it) }
    }

    fun partialChaptersFor(bookId: String): List<ChapterContent> {
        return partialChapters[bookId].orEmpty().map {
            ChapterContent(title = it.title, url = it.url, content = it.content)
        }
    }

    fun clearPartialChapters(bookId: String) {
        partialChapters.remove(bookId)
    }

    fun offlineChapterFor(bookId: String): ChapterContent? {
        return offlineChapters[bookId]?.let {
            ChapterContent(title = it.title, url = it.url, content = it.content)
        }
    }

    fun addBookmark(bookmark: Bookmark) {
        bookmarks += bookmark
    }

    fun removeBookmark(mark: Bookmark) { bookmarks.remove(mark) }

    fun bookmarksFor(bookId: String): List<Bookmark> = bookmarks.filter { it.bookId == bookId }

    fun saveHusbandNote(message: String) {
        notes += HusbandNote(id = "note-${notes.size + 1}", message = message)
    }

    fun husbandNotes(): List<HusbandNote> = notes.toList()

    fun markSeenTitle(title: String) {
        markSeenBook(title, "")
    }

    fun markSeenBook(title: String, author: String) {
        title.trim().takeIf { it.isNotBlank() }?.let(seenTitles::add)
        val normalizedTitle = normalizedTitleKey(title)
        if (normalizedTitle.isNotBlank()) {
            seenBooks += NormalizedBookIdentity(normalizedTitle, normalizedAuthorKey(author))
        }
    }

    fun seenTitles(): Set<String> = seenTitles.toSet()

    fun seenBookIdentities(): List<NormalizedBookIdentity> = seenBooks.toList()

    fun snapshot(): LibrarySnapshot {
        return LibrarySnapshot(
            books = bookshelf(),
            progress = progress.values.toList(),
            bookmarks = bookmarks.toList(),
            notes = notes.toList(),
            seenTitles = seenTitles.toList(),
            seenBookIdentities = seenBooks.map { "${it.title}\u001F${it.author}" },
            offlineChapters = offlineChapters.values.toList(),
            partialChapters = partialChapters.values.flatten(),
            readerFontSize = readerFontSize,
            readerNightMode = readerNightMode,
            appTheme = appTheme
        )
    }

    internal fun acceptDownload(id: String, snapshot: LibrarySnapshot) {
        if (id !in books) return
        val incoming = snapshot.books.firstOrNull { it.id == id } ?: return
        books[id] = incoming
        snapshot.offlineChapters.firstOrNull { it.bookId == id }?.let { offlineChapters[id] = it }
        snapshot.progress.firstOrNull { it.bookId == id }?.let {
            progress[id] = progress[id]?.copy(chapterUrl = it.chapterUrl) ?: it
        }
        val partial = snapshot.partialChapters.filter { it.bookId == id }
        if (partial.isNotEmpty()) partialChapters[id] = partial.toMutableList()
        else if (id in offlineChapters) partialChapters.remove(id)
    }

    fun restore(snapshot: LibrarySnapshot) = restoreChecked(CheckedLibrary(snapshot))

    internal fun restoreChecked(input: CheckedLibrary) {
        val snapshot = input.snapshot
        books.clear()
        progress.clear()
        bookmarks.clear()
        notes.clear()
        seenTitles.clear()
        seenBooks.clear()
        offlineChapters.clear()
        partialChapters.clear()
        readerFontSize = snapshot.readerFontSize.coerceIn(14, 24)
        readerLineSpacing = snapshot.readerLineSpacing.coerceIn(12, 32)
        readerNightMode = snapshot.readerNightMode
        appTheme = snapshot.appTheme
        val restoredBooks = snapshot.books.filterNot { it.id in blockedLegacyBookIds }
        val restoredBookIds = restoredBooks.mapTo(mutableSetOf()) { it.id }
        restoredBooks.forEach { books[it.id] = it }
        snapshot.progress
            .filter { it.bookId in restoredBookIds }
            .forEach { progress[it.bookId] = it }
        bookmarks += snapshot.bookmarks.filter { it.bookId in restoredBookIds }
        notes += snapshot.notes
        seenTitles += snapshot.seenTitles.filterNot { it == "你是我的荣耀" }
        seenBooks += snapshot.seenBookIdentities.mapNotNull { encoded ->
            val parts = encoded.split('\u001F', limit = 2)
            parts.firstOrNull()?.takeIf { it.isNotBlank() }?.let {
                NormalizedBookIdentity(it, parts.getOrElse(1) { "" })
            }
        }
        if (seenBooks.isEmpty()) {
            seenBooks += seenTitles.map { NormalizedBookIdentity(normalizedTitleKey(it), "") }
        }
        snapshot.offlineChapters
            .filter { it.bookId in restoredBookIds }
            .forEach { offlineChapters[it.bookId] = it }
        snapshot.partialChapters
            .filter { it.bookId in restoredBookIds }
            .groupBy { it.bookId }
            .forEach { (bookId, chapters) ->
                partialChapters[bookId] = chapters.toMutableList()
            }
    }
}

data class OfflineChapter(
    val bookId: String,
    val title: String,
    val url: String,
    val content: String
)

data class LibrarySnapshot(
    val books: List<Book>,
    val progress: List<ReadingProgress>,
    val bookmarks: List<Bookmark>,
    val notes: List<HusbandNote>,
    val seenTitles: List<String> = emptyList(),
    val seenBookIdentities: List<String> = emptyList(),
    val offlineChapters: List<OfflineChapter> = emptyList(),
    val partialChapters: List<OfflineChapter> = emptyList(),
    val readerFontSize: Int = defaultReaderFontSize,
    val readerLineSpacing: Int = 16,
    val readerNightMode: Boolean = false,
    val appTheme: AppTheme = AppTheme.Warm
)
