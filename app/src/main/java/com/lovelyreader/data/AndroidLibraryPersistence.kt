package com.lovelyreader.data

import android.content.Context
import com.lovelyreader.domain.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AndroidLibraryPersistence(context: Context) : LibraryPersistence {
    private val preferences = context.getSharedPreferences("lovely_reader_library", Context.MODE_PRIVATE)
    private val codec = LibrarySnapshotCodec()
    private val contentPersistence = ChapterContentFilePersistence(context)
    private companion object { val persistenceMutex = Mutex() }

    override suspend fun save(snapshot: LibrarySnapshot) = persistenceMutex.withLock {
        saveInternal(snapshot)
    }

    private suspend fun saveInternal(snapshot: LibrarySnapshot) = withContext(Dispatchers.IO) {
        // 大段章节文本单独写文件，SharedPreferences 只存元数据，避免 OOM。
        contentPersistence.saveOfflineChapters(snapshot.offlineChapters)
        contentPersistence.savePartialChapters(snapshot.partialChapters)

        saveMetadata(snapshot)
    }

    override suspend fun saveReadingState(snapshot: LibrarySnapshot) = persistenceMutex.withLock {
        withContext(Dispatchers.IO) {
            // A page turn cannot modify a concurrent worker's chapter list or files.
            val state = codec.encode(snapshot.copy(books = emptyList(), offlineChapters = emptyList(),
                partialChapters = emptyList()))
            preferences.edit()
                .putString("progress", state.progress)
                .putString("bookmarks", state.bookmarks)
                .putString("seenTitles", state.seenTitles)
                .putString("seenBookIdentities", state.seenBookIdentities)
                .putString("readerFontSize", state.readerFontSize)
                .putString("readerLineSpacing", state.readerLineSpacing)
                .putString("readerNightMode", state.readerNightMode)
                .putString("appTheme", state.appTheme)
                .apply()
        }
    }

    override suspend fun importBooks(local: LibrarySnapshot, incoming: LibrarySnapshot): LibrarySnapshot =
        persistenceMutex.withLock {
            withContext(Dispatchers.IO) {
                val disk = loadInternal()
                val current = if (disk == null) local else planBackup(local, disk).merged
                val merged = planBackup(current, incoming).merged
                val existing = current.offlineChapters.mapTo(hashSetOf()) { it.bookId }
                val partial = current.partialChapters.mapTo(hashSetOf()) { it.bookId }
                // Stage additions only. On failure the existing files and their index stay readable.
                contentPersistence.saveOfflineChapters(merged.offlineChapters.filterNot { it.bookId in existing }, false)
                contentPersistence.savePartialChapters(merged.partialChapters.filterNot { it.bookId in partial }, false)
                saveMetadata(merged, commit = true)
                merged
            }
        }

    private fun saveMetadata(snapshot: LibrarySnapshot, commit: Boolean = false) {
        val encoded = codec.encode(
            snapshot.copy(
                offlineChapters = snapshot.offlineChapters.map { it.copy(content = "") },
                partialChapters = snapshot.partialChapters.map { it.copy(content = "") }
            )
        )
        val edit = preferences.edit()
            .putString("books", encoded.books)
            .putString("progress", encoded.progress)
            .putString("bookmarks", encoded.bookmarks)
            .putString("notes", encoded.notes)
            .putString("seenTitles", encoded.seenTitles)
            .putString("seenBookIdentities", encoded.seenBookIdentities)
            .putString("offlineChapters", encoded.offlineChapters)
            .putString("partialChapters", encoded.partialChapters)
            .putString("readerFontSize", encoded.readerFontSize)
            .putString("readerLineSpacing", encoded.readerLineSpacing)
            .putString("readerNightMode", encoded.readerNightMode)
            .putString("appTheme", encoded.appTheme)
        if (commit) check(edit.commit()) { "无法保存书架，请检查可用空间" } else edit.apply()
    }

    override suspend fun load(): LibrarySnapshot? = persistenceMutex.withLock { loadInternal() }

    override suspend fun loadBook(id: String) = persistenceMutex.withLock { loadInternal(id) }

    private fun metadata(): LibrarySnapshot? {
        if (!preferences.contains("books")) return null
        return codec.decode(
            EncodedLibrarySnapshot(
                books = preferences.getString("books", "").orEmpty(),
                progress = preferences.getString("progress", "").orEmpty(),
                bookmarks = preferences.getString("bookmarks", "").orEmpty(),
                notes = preferences.getString("notes", "").orEmpty(),
                seenTitles = preferences.getString("seenTitles", "").orEmpty(),
                seenBookIdentities = preferences.getString("seenBookIdentities", "").orEmpty(),
                offlineChapters = preferences.getString("offlineChapters", "").orEmpty(),
                partialChapters = preferences.getString("partialChapters", "").orEmpty(),
                readerFontSize = preferences.getString("readerFontSize", null) ?: defaultReaderFontSize.toString(),
                readerLineSpacing = preferences.getString("readerLineSpacing", null) ?: "16",
                readerNightMode = preferences.getString("readerNightMode", null) ?: "false",
                appTheme = preferences.getString("appTheme", null) ?: AppTheme.Warm.name
            )
        )
    }

    private suspend fun loadInternal(id:String? = null): LibrarySnapshot? = withContext(Dispatchers.IO) {
        val meta = metadata() ?: return@withContext null
        meta.copy(
            offlineChapters = contentPersistence.loadOfflineChapters(meta.offlineChapters.filter { id == null || it.bookId == id }),
            partialChapters = contentPersistence.loadPartialChapters(meta.partialChapters.filter { id == null || it.bookId == id })
        )
    }

    // Shelf changes own neither other downloads nor other books' files. Keep any
    // just-completed worker index even when its UI observer has not run yet.
    override suspend fun saveShelfEntry(snapshot: LibrarySnapshot, id: String) = persistenceMutex.withLock {
        withContext(Dispatchers.IO) {
            val disk = metadata()
            if (disk == null) return@withContext saveInternal(snapshot)
            val book = snapshot.books.find { it.id == id }
            val replacingText = book != null && LOCAL_TXT in book.sourceIds
            val keep = book != null && !replacingText
            val additions = if (replacingText) snapshot.offlineChapters.filter { it.bookId == id } else emptyList()
            contentPersistence.saveOfflineChapters(additions, prune=false)
            val saved = disk.books.associateBy { it.id }
            val merged = snapshot.copy(
                books = snapshot.books.map { item ->
                    if (item.id == id) item else saved[item.id] ?: item
                },
                offlineChapters = disk.offlineChapters.filter { keep || it.bookId != id } + additions,
                partialChapters = disk.partialChapters.filter { keep || it.bookId != id }
            )
            saveMetadata(merged, commit=true)
            if (book == null) contentPersistence.removeBook(id,offline=true,partial=true)
        }
    }

    /**
     * Persists only the download-owned state for [bookId] on top of the latest
     * snapshot. This prevents a long-running background worker from replacing
     * newer shelf, reading-position, or settings changes made by the user.
     */
    suspend fun mergeDownloadSnapshot(bookId: String, downloadSnapshot: LibrarySnapshot) {
        withContext(Dispatchers.IO) {
            persistenceMutex.withLock {
                val latest = metadata()
                if (latest == null) {
                    saveInternal(downloadSnapshot)
                    return@withLock
                }
                // A user may delete the book while the worker is still finishing
                // a network request. Do not resurrect a deleted shelf entry.
                if (latest.books.none { it.id == bookId }) return@withLock
                val downloadedBook = downloadSnapshot.books.firstOrNull { it.id == bookId } ?: return@withLock
                val merged = latest.copy(
                    books = latest.books.map { if (it.id == bookId) downloadedBook else it },
                    progress = mergedDownloadPosition(bookId, latest.progress, downloadSnapshot.progress),
                    offlineChapters = latest.offlineChapters.filterNot { it.bookId == bookId } +
                        downloadSnapshot.offlineChapters.filter { it.bookId == bookId },
                    partialChapters = latest.partialChapters.filterNot { it.bookId == bookId } +
                        downloadSnapshot.partialChapters.filter { it.bookId == bookId }
                )
                val ready = merged.offlineChapters.filter { it.bookId == bookId }
                val partial = merged.partialChapters.filter { it.bookId == bookId }
                contentPersistence.saveOfflineChapters(ready, prune=false)
                contentPersistence.savePartialChapters(partial, prune=false)
                saveMetadata(merged, commit=true)
                contentPersistence.removeBook(bookId,offline=ready.isEmpty(),partial=partial.isEmpty())
            }
        }
    }
}

internal fun mergedDownloadPosition(
    bookId: String,
    latest: List<com.lovelyreader.domain.ReadingProgress>,
    download: List<com.lovelyreader.domain.ReadingProgress>
): List<com.lovelyreader.domain.ReadingProgress> {
    val replacement = download.firstOrNull { it.bookId == bookId } ?: return latest
    if (latest.none { it.bookId == bookId }) return latest + replacement
    return latest.map { if (it.bookId == bookId) it.copy(chapterUrl = replacement.chapterUrl) else it }
}
