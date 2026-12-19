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
    fun label(): String {
        val text = anchor.take(24)
        return "星野2@$page@${text.length}@$text${quote.take(180)}"
    }

    companion object {
        fun read(mark: Bookmark): StarMark? {
            val parts = mark.label.split('@', limit = 4)
            if (parts.size != 4) return null
            val page = parts[1].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            if (parts[0] == "星野2") {
                val n = parts[2].toIntOrNull()?.takeIf { it in 0..minOf(24,parts[3].length) } ?: return null
                return StarMark(page, parts[3].drop(n), parts[3].take(n))
            }
            if (parts[0] != "星野") return null
            // Old extracts duplicated the first 24 characters. Recover embedded separators
            // only if the complete prefix matches. Old page-only marks end in a separator.
            val raw = parts[2] + "@" + parts[3]
            for (n in minOf(24,raw.lastIndex) downTo parts[2].length + 1) {
                if (raw[n] != '@') continue
                val text = raw.drop(n + 1)
                if (text.isNotEmpty() && text.take(24) == raw.take(n)) return StarMark(page,text,raw.take(n))
            }
            if (raw.endsWith("@") && raw.length <= 25) return StarMark(page,"",raw.dropLast(1))
            return StarMark(page, parts[3], parts[2])
        }
    }
}

internal fun readerPercent(page: Int, count: Int): Int = when {
    count <= 1 -> 0
    page >= count - 1 -> 100
    else -> kotlin.math.round(100f * page / (count - 1)).toInt().coerceIn(0,99)
}

internal fun markDestination(mark: StarMark, pages: List<String>): Int {
    val nearest = mark.page.coerceIn(0, pages.lastIndex.coerceAtLeast(0))
    if (mark.anchor.isBlank() || pages.getOrNull(nearest)?.contains(mark.anchor) == true) return nearest
    for (distance in 0..maxOf(nearest, pages.lastIndex-nearest)) {
        for (index in intArrayOf(nearest-distance,nearest+distance)) {
            val page = pages.getOrNull(index) ?: continue
            if (page.contains(mark.anchor)) return index
            // The old line may now run across a page break.
            val suffix = page.takeLast(mark.anchor.length)
            if (index < pages.lastIndex) {
                val across = (suffix + pages[index+1].take(mark.anchor.length)).indexOf(mark.anchor)
                if (across in 0 until suffix.length) return index
            }
        }
    }
    return nearest
}

// Default decoration is deterministic for a work, independent of shelf order.
// Explicit jacket choices always keep their original pattern and colour.
internal data class JacketDesign(val pattern: Int, val palette: Int, val phase: Float)

internal fun jacketDesign(name: String, author: String, variant: Int = -1): JacketDesign {
    val seed = (name + "|" + author).hashCode()
    val mixed = (seed xor (seed ushr 16)) * 0x45d9f3b
    val bits = (mixed xor (mixed ushr 16)) and Int.MAX_VALUE
    val manual = variant in 0..5
    val motif = when {
        manual -> variant
        "灯塔" in name || "航海" in name || "海岸" in name -> 4
        "月" in name -> 5
        name.any { it in "星宙辰宇" } -> 1
        name.any { it in "花林草枝叶树" } -> 0
        name.any { it in "山峰岭雪" } -> 2
        "都市" in name || "城" in name -> 3
        else -> bits % 6
    }
    return JacketDesign(motif, if(manual) variant else (bits ushr 8) % 12, (bits and 255) / 256f)
}

internal data class StarShow(val recent: VideoRecentViewing?, val watch: VideoWatchItem?) {
    val name get() = recent?.titleName ?: requireNotNull(watch).title.name
    val art get() = watch?.title?.posterUrl ?: recent?.posterUrl
    val detailTitle get() = watch?.title ?: recent?.takeIf {
        com.lovelyreader.video.videoPageRoute(it.titleDetailUrl)!=null
    }?.let { com.lovelyreader.video.VideoTitle(it.titleId,it.titleName,it.titleDetailUrl,it.posterUrl) }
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