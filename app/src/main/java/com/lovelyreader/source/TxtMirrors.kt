package com.lovelyreader.source

import com.lovelyreader.domain.ChapterContent
import com.lovelyreader.domain.DownloadOption
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** The adapter has already checked each host and format. A failed transfer may
 * only fall through to another approved link on that same book's page. */
internal suspend fun readTxtMirrors(
    title: String,
    options: List<DownloadOption>,
    fetch: suspend (String) -> String
): ChapterContent? {
    val seen = hashSetOf<String>()
    for (option in options) {
        if (!option.allowed || option.format != "txt" || !seen.add(option.url)) continue
        currentCoroutineContext().ensureActive()
        val body = try {
            fetch(option.url).trim().removePrefix("\uFEFF").trim()
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            continue
        }
        if (body.startsWith("<!doctype",true) || body.startsWith("<html",true) ||
            !SourceContentGuard.isReadableNovelText(body)) continue
        return ChapterContent(title,option.url,body)
    }
    return null
}
