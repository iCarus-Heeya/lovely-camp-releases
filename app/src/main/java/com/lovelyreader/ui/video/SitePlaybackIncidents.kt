package com.lovelyreader.ui.video

import android.content.Context
import android.util.AtomicFile
import com.lovelyreader.video.EntryConnection
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A short local record survives a reboot. No values supplied by a page are written as text. */
internal data class SiteIncident(
    val time: Long,
    val request: SiteRequest,
    val failure: SitePlayerFailure,
    val frameAfter: SiteRequest? = null,
    val connection: EntryConnection? = null
) {
    fun summary(): String {
        val clock = SimpleDateFormat("MM-dd HH:mm", Locale.ROOT).format(Date(time))
        val result = when (frameAfter) {
            null -> ""
            request -> " · 随后收到画面"
            else -> " · ${frameAfter.label}后收到画面"
        }
        val reuse = when (failure.cachedScript) {
            true -> " · 观察到脚本缓存"
            false -> " · 未观察到脚本缓存"
            null -> ""
        }
        val location = failure.entry?.let { " · ${it.label}" }.orEmpty()
        val route = connection?.let { " · ${it.label}" }.orEmpty()
        return "$clock ${request.label} · ${failure.description()}" + location + route + reuse +
            (if (failure.retryAfter) " · 服务器要求等待" else "") + result
    }

    fun encode() = listOf(time, request.name, failure.stage.name, failure.kind.name, failure.code,
        failure.retryAfter, failure.transport?.name ?: "-", frameAfter?.name ?: "-",
        failure.cachedScript ?: "-", failure.entry?.name ?: "-", connection?.name ?: "-").joinToString("|")

    companion object {
        private const val HISTORY_MS = 48L * 60 * 60 * 1_000

        fun recent(lines: List<String>, now: Long): List<SiteIncident> =
            lines.takeLast(4).mapNotNull { line ->
                runCatching {
                    val parts = line.split('|')
                    // 0.10.8 recorded the first nine fields only.
                    require(parts.size == 9 || parts.size == 11)
                    val time = parts[0].toLong()
                    require(time > 0 && time <= now && now - time < HISTORY_MS)
                    val failure = SitePlayerFailure(
                        SitePlayerFailure.Stage.valueOf(parts[2]),
                        SitePlayerFailure.Kind.valueOf(parts[3]),
                        parts[4].toInt(), parts[5].toBooleanStrict(),
                        parts[6].takeUnless { it == "-" }?.let(SitePlayerFailure.Transport::valueOf),
                        parts[8].takeUnless { it == "-" }?.toBooleanStrict(),
                        parts.getOrNull(9)?.takeUnless { it == "-" }?.let(SitePlayerFailure.Entry::valueOf)
                    )
                    SiteIncident(time, SiteRequest.valueOf(parts[1]), failure,
                        parts[7].takeUnless { it == "-" }?.let(SiteRequest::valueOf),
                        parts.getOrNull(10)?.takeUnless { it == "-" }?.let(EntryConnection::valueOf))
                }.getOrNull()
            }
    }
}

/** Serialize small writes outside the player and Activity lifetimes. Diagnostics must never block playback. */
internal object SitePlaybackIncidents {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val state = MutableStateFlow<List<SiteIncident>>(emptyList())
    val recent = state.asStateFlow()

    fun load(context: Context) = update(context) { it }
    fun clear(context: Context) = update(context) { emptyList() }
    fun record(context: Context, incident: SiteIncident) = update(context) {
        (it + incident).takeLast(4)
    }

    fun connected(context: Context, incident: SiteIncident, route: EntryConnection): SiteIncident {
        val next = incident.copy(connection = route)
        if (next != incident) update(context) { records -> records.map { if (it == incident) next else it } }
        return next
    }

    fun frame(context: Context, incident: SiteIncident, request: SiteRequest, connection: EntryConnection?) = update(context) { records ->
        // A callback arriving after a clear must never put an old failure back.
        records.map { if (it == incident) it.copy(frameAfter = request, connection = connection ?: it.connection) else it }
    }

    private fun update(context: Context, change: (List<SiteIncident>) -> List<SiteIncident>) {
        val app = context.applicationContext
        scope.launch {
            runCatching {
                val file = AtomicFile(File(app.noBackupFilesDir, "site-player-failures-v1"))
                val raw = if (file.baseFile.exists()) file.readFully().decodeToString().lines() else emptyList()
                val next = change(SiteIncident.recent(raw, System.currentTimeMillis()))
                val lines = next.map(SiteIncident::encode)
                if (raw != lines) {
                    if (lines.isEmpty()) file.delete() else {
                        val stream = file.startWrite()
                        try {
                            stream.write(lines.joinToString("\n").encodeToByteArray())
                            file.finishWrite(stream)
                        } catch (failure: Exception) {
                            file.failWrite(stream)
                            throw failure
                        }
                    }
                }
                state.value = next
            }
        }
    }
}
