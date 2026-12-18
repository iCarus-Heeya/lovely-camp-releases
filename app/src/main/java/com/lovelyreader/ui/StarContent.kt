package com.lovelyreader.ui

import com.lovelyreader.domain.Book
import com.lovelyreader.domain.Bookmark
import com.lovelyreader.domain.ChapterContent
import com.lovelyreader.video.VideoRecentViewing
import com.lovelyreader.video.VideoWatchItem
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.security.MessageDigest
import java.util.Locale

internal const val LOCAL_TXT = com.lovelyreader.data.LOCAL_TXT
internal const val LOCAL_LIMIT = 16 * 1024 * 1024
internal data class LocalStory(val book: Book, val chapter: ChapterContent)

internal fun stableKey(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

internal fun readPersonalStory(input: InputStream, filename: String): LocalStory {
    val bytes = input.readBounded(LOCAL_LIMIT)
    val raw = when {
        bytes.size >= 2 && (bytes[0] == 0xff.toByte() && bytes[1] == 0xfe.toByte() ||
            bytes[0] == 0xfe.toByte() && bytes[1] == 0xff.toByte()) -> bytes.toString(Charsets.UTF_16)
        else -> try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            charset("GB18030").newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        }
    }
    val text = raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').trim()
    require(text.isNotBlank() && '\u0000' !in text && text.none { it.code < 9 } && '\uFFFD' !in text) {
        "请选择可阅读的 TXT 文件"
    }
    val head = text.take(2048).lineSequence().map(String::trim).filter(String::isNotEmpty).take(8).toList()
    val title = head.firstNotNullOfOrNull {
        Regex("""^(?:书名\s*[:：]\s*)?《([^》]{1,90})》""").find(it)?.groupValues?.get(1)
            ?: Regex("""^书名\s*[:：]\s*(.{1,90})$""").find(it)?.groupValues?.get(1)
    } ?: head.firstOrNull()?.takeIf {
        it.length <= 60 && head.getOrNull(1)?.matches(Regex("""作\s*者\s*[:：].+""")) == true
    } ?: filename.substringBeforeLast('.').trim().take(100).ifBlank { "本机读本" }
    val author = head.firstNotNullOfOrNull {
        Regex("""作\s*者\s*[:：]\s*(.{1,40})$""").find(it)?.groupValues?.get(1)
    } ?: "本机导入"
    val id = "txt-" + stableKey(text)
    return LocalStory(
        Book(id, title, author, summary = text.take(130), sourceIds = listOf(LOCAL_TXT)),
        ChapterContent(title, "local://text/$id", text)
    )
}

internal fun InputStream.readBounded(limit: Int): ByteArray {
    val result = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(32768)
    while (true) {
        val n = read(buffer)
        if (n < 0) return result.toByteArray()
        require(result.size() + n <= limit) { "文件超过 ${limit / 1024 / 1024} MB" }
        result.write(buffer, 0, n)
    }
}

// Only the existing label field is extended. Old bookmarks keep their chapter URL and label.
internal data class StarMark(val page: Int, val quote: String, val anchor: String = "") {
    fun label() = "星野@$page@${anchor.take(24)}@${quote.take(180)}"
    companion object {
        fun read(mark: Bookmark): StarMark? {
            val parts = mark.label.split('@', limit = 4)
            if (parts.size != 4 || parts[0] != "星野") return null
            val page = parts[1].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            return StarMark(page, parts[3], parts[2])
        }
    }
}

internal fun markDestination(mark: StarMark, pages: List<String>): Int {
    val nearest = mark.page.coerceIn(0, pages.lastIndex.coerceAtLeast(0))
    if (mark.anchor.isBlank() || pages.getOrNull(nearest)?.contains(mark.anchor) == true) return nearest
    return pages.indices.filter { pages[it].contains(mark.anchor) }.minByOrNull { kotlin.math.abs(it - nearest) } ?: nearest
}

internal data class StarShow(val recent: VideoRecentViewing?, val watch: VideoWatchItem?) {
    val name get() = recent?.titleName ?: requireNotNull(watch).title.name
    val art get() = watch?.title?.posterUrl ?: recent?.posterUrl
    val seen get() = recent?.let {
        listOfNotNull(it.episodeLabel?.takeIf(String::isNotBlank) ?: "继续看",
            it.positionMillis.takeIf { time -> time > 0 }?.let(::starClock)).joinToString("  ·  ")
    }
    val latest get() = watch?.lastKnownEpisode?.let { "更新至$it" }
}

internal fun starShows(history: List<VideoRecentViewing>, watches: List<VideoWatchItem>): List<StarShow> {
    val remaining = watches.toMutableList()
    val result = history.map { r ->
        val match = remaining.firstOrNull { w ->
            if (r.titleDetailUrl.isNotBlank() && w.title.detailUrl.isNotBlank())
                com.lovelyreader.video.videoTitleKey(r.titleId,r.titleName,r.titleDetailUrl) == w.id
            else r.titleId.isNotBlank() && w.title.id == r.titleId
        }
        if (match != null) remaining.remove(match)
        StarShow(r, match)
    }
    return result + remaining.map { StarShow(null, it) }
}

internal fun starClock(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    val minutes = String.format(Locale.ROOT, "%02d:%02d", seconds / 60 % 60, seconds % 60)
    return if (seconds >= 3600) String.format(Locale.ROOT, "%02d:%s", seconds / 3600, minutes) else minutes
}