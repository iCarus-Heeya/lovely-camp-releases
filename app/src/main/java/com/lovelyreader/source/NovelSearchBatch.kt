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
    val matches: List<SearchResult>, val completed: Set<String>, val failed: Set<String>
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
    find: suspend (String, (List<SearchResult>) -> Unit) -> List<SearchResult>
): NovelBatch {
    val replies = Channel<Pair<String, List<SearchResult>?>>(ids.size)
    // Index-based sources scan several pages in order. Preserve already
    // matched pages when a later page is still waiting at the deadline.
    val partial = java.util.concurrent.ConcurrentHashMap<String,List<SearchResult>>()
    val workers = ids.map { id ->
        owner.launch {
            val rows = try { find(id) { batch -> partial[id] = batch } } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) { null }
            replies.trySend(id to rows)
        }
    }
    val results = mutableMapOf<String, List<SearchResult>>()
    try {
        withTimeoutOrNull(deadlineMillis) {
            repeat(ids.size) {
                val (id, rows) = replies.receive()
                if (rows != null) results[id] = rows
            }
        }
    } finally {
        replies.close()
        workers.forEach { it.cancel() }
    }
    val snapshot = partial.toMap() + results
    return NovelBatch(SearchResultMerger.merge(ids.flatMap { snapshot[it].orEmpty() }),
        results.keys.toSet(), ids.toSet() - results.keys)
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
    if (!readAny && lastError != null) throw lastError
    return matches.values.toList()
}
