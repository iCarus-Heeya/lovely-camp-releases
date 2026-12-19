package com.lovelyreader.data

/** A restore at startup replaces an empty repository. An import into a live library must not. */
internal data class BackupPlan(
    val merged: LibrarySnapshot, val newBooks: Int, val newMarks: Int,
    val newFiles: Int, val localPositionsKept: Int
)

internal fun planBackup(local: LibrarySnapshot, incoming: LibrarySnapshot): BackupPlan {
    val ids = incoming.books.map { it.id }
    require(ids.size == ids.toSet().size && ids.all {
        it.isNotBlank() && it !in setOf(".", "..") && it.none { c -> c == '/' || c == '\\' || c.isISOControl() }
    }) { "备份中的书籍编号异常" }
    val clean = LibraryRepository().apply { restore(incoming) }.snapshot()
    val books = (local.books + clean.books).distinctBy { it.id }
    val files = (local.offlineChapters + clean.offlineChapters).distinctBy { it.bookId }
    val ready = files.mapTo(hashSetOf()) { it.bookId }
    val knownMarks = local.bookmarks.toHashSet()
    val partialIds = local.partialChapters.mapTo(hashSetOf()) { it.bookId }
    val marks = local.bookmarks + clean.bookmarks.filter { knownMarks.add(it) }
    // Older snapshots have no modification timestamp. A deliberate reread has precedence too.
    val positions = local.progress.associateBy { it.bookId }
    val extra = clean.progress.filterNot { it.bookId in positions }
    val kept = clean.progress.count { incomingProgress ->
        positions[incomingProgress.bookId]?.let { it != incomingProgress } == true
    }
    val merged = (if (local.books.isEmpty()) clean else local).copy(
        books = books, progress = local.progress + extra, bookmarks = marks,
        notes = (local.notes + clean.notes).distinct(),
        seenTitles = (local.seenTitles + clean.seenTitles).distinct(),
        seenBookIdentities = (local.seenBookIdentities + clean.seenBookIdentities).distinct(),
        offlineChapters = files,
        partialChapters = local.partialChapters + clean.partialChapters.filterNot {
            it.bookId in ready || it.bookId in partialIds
        }
    )
    return BackupPlan(merged, books.size - local.books.size, marks.size - local.bookmarks.size,
        files.size - local.offlineChapters.size, kept)
}
