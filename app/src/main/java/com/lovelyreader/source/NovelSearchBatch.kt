package com.lovelyreader.source

import com.lovelyreader.domain.SearchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

internal data class NovelBatch(
    val matches: List<SearchResult>, val completed: Set<String>, val failed: Set<String>,
    val reasons: Map<String, String> = emptyMap()
)

/**
 * A blocking socket may still be unwinding after cancellation. Bound the wait on the
 * receiver, cancel its workers, and never let a late callback mutate a subsequent query.
 * The owner must be a lifecycle scope, not a child of the waiting coroutine.
 */
internal suspend fun collectNovelSearch(
    owner: CoroutineScope,
    ids: List<String>,
    deadlineMillis: Long,
    report: (String, List<SearchResult>, String?, Boolean) -> Unit = { _,_,_,_ -> },
    find: suspend (String, (List<SearchResult>) -> Unit) -> List<SearchResult>
): NovelBatch {
    data class Response(val id: String, val items: List<SearchResult>?, val error: String?, val done: Boolean)
    val replies = Channel<Response>(Channel.UNLIMITED)
    val workers = ids.map { id ->
        owner.launch {
            try {
                val items = find(id) { batch -> replies.trySend(Response(id,batch,null,false)) }
                replies.trySend(Response(id,items,null,true))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                replies.trySend(Response(id,null,sourceIssue(e),true))
            }
        }
    }
    val results = mutableMapOf<String, List<SearchResult>>()
    val completed = linkedSetOf<String>()
    val errors = mutableMapOf<String,String>()
    try {
        withTimeoutOrNull(deadlineMillis) {
            var remaining = ids.size
            while (remaining > 0) {
                val r = replies.receive()
                if (r.items != null) results[r.id] = r.items
                if (r.done) {
                    remaining--
                    if (r.error == null) completed += r.id else errors[r.id] = r.error
                }
                report(r.id, results[r.id].orEmpty(), r.error, r.done)
            }
        }
        (ids - completed - errors.keys).forEach {
            errors[it] = "响应超时"
            report(it,results[it].orEmpty(),errors[it],true)
        }
    } finally {
        replies.close()
        workers.forEach { it.cancel() }
    }
    return NovelBatch(SearchResultMerger.merge(ids.flatMap { results[it].orEmpty() }),
        completed, ids.toSet() - completed, errors)
}

/** A policy response or an incomplete index must not trigger a second full crawl. */
internal class SourceRefusal(val reason: String) : Exception(reason)

internal fun inspectInteractivePage(code: Int, body: String) {
    when {
        code == 403 || code == 429 -> throw SourceRefusal("站点限制访问")
        code == 401 || code == 407 -> throw SourceRefusal("站点需要认证")
        code == 404 || code == 410 -> throw SourceRefusal("站点入口已失效")
        code == 408 -> throw java.net.SocketTimeoutException()
        code in 400..499 -> throw SourceRefusal("站点拒绝请求")
        code >= 500 -> throw java.io.IOException("HTTP $code")
        looksLikeDiscoveryVerificationPage(body) -> throw SourceRefusal("站点需要验证")
    }
}

internal class IncompleteIndex(
    val available: List<SearchResult>, val failure: Exception
) : Exception(sourceIssue(failure), failure)

// Background callers need the usable subset. Interactive callers also see missing pages.
internal suspend fun NovelSource.availableMatches(query: String): List<SearchResult> = try {
    searchWithProgress(query) {}
} catch (error: IncompleteIndex) {
    if (error.available.isEmpty()) throw error
    error.available
}

private fun Exception.stopIndex(): Boolean =
    this is SourceRefusal || this is javax.net.ssl.SSLException ||
        this is java.net.UnknownHostException || this is java.net.ConnectException ||
        this is java.net.SocketTimeoutException || this is IllegalArgumentException

internal suspend fun searchInteractive(
    request: suspend () -> List<SearchResult>
): List<SearchResult> = try {
    request()
} catch (error: java.io.IOException) {
    // Only a transient transport error warrants one automatic retry.
    if (error.stopIndex()) throw error
    kotlinx.coroutines.delay(400)
    request()
}

internal fun sourceIssue(e: Exception): String = when (e) {
    is SourceRefusal -> e.reason
    is IncompleteIndex -> "部分页面未读 · " + sourceIssue(e.failure)
    is java.net.SocketTimeoutException -> "连接超时"
    is java.net.UnknownHostException -> "域名未解析"
    is javax.net.ssl.SSLException -> "安全连接失败"
    is java.net.ConnectException -> "无法连接站点"
    is java.net.SocketException -> "连接中断"
    is IllegalArgumentException -> "站点跳转或响应异常"
    else -> when {
        e.message == "HTTP 403" || e.message == "HTTP 429" -> "站点限制访问"
        e.message == "verification" -> "站点需要验证"
        else -> "暂时无法连接"
    }
}

internal suspend fun searchIndexPages(
    query: String,
    pages: List<String>,
    onMatches: (List<SearchResult>) -> Unit,
    fetch: suspend (String) -> List<SearchResult>
): List<SearchResult> {
    fun normalized(value: String) = value.trim().lowercase().replace(" ", "")
    val key = normalized(query)
    if (key.isBlank()) return emptyList()
    val matches = linkedMapOf<String,SearchResult>()
    var readAny = false
    var lastError: Exception? = null
    for (path in pages) {
        currentCoroutineContext().ensureActive()
        val rows = try {
            fetch(path)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            lastError = e
            if (e.stopIndex()) break
            continue
        }
        readAny = true
        val previous = matches.size
        for (row in rows) {
            val title = normalized(row.title)
            if (title.isNotEmpty() && (title.contains(key) || key.contains(title) || normalized(row.author).contains(key))) {
                matches.putIfAbsent(row.bookUrl,row)
            }
        }
        if (previous < matches.size) onMatches(matches.values.toList())
    }
    if (lastError != null) {
        if (!readAny) throw lastError
        throw IncompleteIndex(matches.values.toList(), lastError)
    }
    return matches.values.toList()
}
