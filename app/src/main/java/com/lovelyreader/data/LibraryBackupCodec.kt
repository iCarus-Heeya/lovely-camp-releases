package com.lovelyreader.data

import com.lovelyreader.video.VideoLibraryJson
import com.lovelyreader.video.VideoLibraryTransfer
import java.security.MessageDigest
import org.json.JSONObject

object LibraryBackupCodec {
    private const val FORMAT_VERSION = 1
    private const val FORMAT_WITH_DRAMA = 2

    data class Contents(val books: LibrarySnapshot, val drama: VideoLibraryTransfer?)

    fun encode(snapshot: LibrarySnapshot, drama: VideoLibraryTransfer? = null): String {
        val encoded = LibrarySnapshotCodec().encode(snapshot)
        val payload = JSONObject()
            .put("books", encoded.books)
            .put("progress", encoded.progress)
            .put("bookmarks", encoded.bookmarks)
            .put("notes", encoded.notes)
            .put("seenTitles", encoded.seenTitles)
            .put("seenBookIdentities", encoded.seenBookIdentities)
            .put("offlineChapters", encoded.offlineChapters)
            .put("partialChapters", encoded.partialChapters)
            .put("readerFontSize", encoded.readerFontSize)
            .put("readerLineSpacing", encoded.readerLineSpacing)
            .put("readerNightMode", encoded.readerNightMode)
            .put("appTheme", encoded.appTheme)
        if (drama != null) payload.put("drama", VideoLibraryJson.encodeTransfer(drama))
        return JSONObject()
            .put("version", if (drama == null) FORMAT_VERSION else FORMAT_WITH_DRAMA)
            .put("sha256", sha256(payload.toString()))
            .put("payload", payload)
            .toString()
    }

    fun decode(raw: String): Result<LibrarySnapshot> = decodeContents(raw).map(Contents::books)

    fun decodeContents(raw: String): Result<Contents> = runCatching {
        val root = JSONObject(raw)
        val version = root.optInt("version")
        require(version == FORMAT_VERSION || version == FORMAT_WITH_DRAMA) { "备份格式版本不支持" }
        val payload = root.getJSONObject("payload")
        require(root.optString("sha256") == sha256(payload.toString())) { "备份校验失败" }
        val books = LibrarySnapshotCodec().decode(
            EncodedLibrarySnapshot(
                books = payload.optString("books"),
                progress = payload.optString("progress"),
                bookmarks = payload.optString("bookmarks"),
                notes = payload.optString("notes"),
                seenTitles = payload.optString("seenTitles"),
                seenBookIdentities = payload.optString("seenBookIdentities"),
                offlineChapters = payload.optString("offlineChapters"),
                partialChapters = payload.optString("partialChapters"),
                readerFontSize = payload.optString("readerFontSize"),
                readerLineSpacing = payload.optString("readerLineSpacing"),
                readerNightMode = payload.optString("readerNightMode"),
                appTheme = payload.optString("appTheme")
            )
        )
        val drama = if (version == FORMAT_WITH_DRAMA) VideoLibraryJson.decodeTransfer(payload.getJSONObject("drama")) else null
        Contents(books, drama)
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}
