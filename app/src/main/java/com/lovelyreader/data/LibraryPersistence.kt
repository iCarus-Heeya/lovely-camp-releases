package com.lovelyreader.data

interface LibraryPersistence {
    suspend fun save(snapshot: LibrarySnapshot)
    suspend fun saveShelfEntry(snapshot: LibrarySnapshot, id: String) = save(snapshot)
    suspend fun loadBook(id: String): LibrarySnapshot? = load()
    suspend fun saveReadingState(snapshot: LibrarySnapshot) = save(snapshot)
    suspend fun importBooks(local: LibrarySnapshot, incoming: LibrarySnapshot): LibrarySnapshot =
        planBackup(local, incoming).merged.also { save(it) }
    suspend fun load(): LibrarySnapshot?
}
