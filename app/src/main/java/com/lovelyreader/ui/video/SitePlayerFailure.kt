package com.lovelyreader.ui.video

import com.lovelyreader.video.EntryConnection
import com.lovelyreader.video.EntryResult
import com.lovelyreader.video.playerEntryUrl
import com.lovelyreader.video.playerMobileAlias

internal fun entryLocation(episode: String, failed: String): SitePlayerFailure.Entry {
    val from = playerEntryUrl(episode) ?: return SitePlayerFailure.Entry.Other
    val to = playerEntryUrl(failed) ?: return SitePlayerFailure.Entry.Other
    return when {
        from == to -> SitePlayerFailure.Entry.Episode
        playerMobileAlias(from, to) -> SitePlayerFailure.Entry.Alias
        else -> SitePlayerFailure.Entry.Other
    }
}

internal fun EntryResult.Failed.asPlayerFailure(): SitePlayerFailure {
    val status = http
    if (status != null) return SitePlayerFailure(SitePlayerFailure.Stage.Entry,
        SitePlayerFailure.Kind.Http, status, retryAfter)
    val code = when (route) {
        EntryConnection.Dns -> -2
        EntryConnection.Timeout -> -8
        EntryConnection.Tls -> -11
        else -> -6
    }
    return SitePlayerFailure(SitePlayerFailure.Stage.Entry, SitePlayerFailure.Kind.Recovery,
        code, entry = SitePlayerFailure.Entry.Episode)
}

/** Only fixed categories and codes. Never retain URLs, raw error strings, headers or bodies. */
internal data class SitePlayerFailure(
    val stage: Stage,
    val kind: Kind,
    val code: Int,
    val retryAfter: Boolean = false,
    val transport: Transport? = null,
    val cachedScript: Boolean? = null,
    val entry: Entry? = null
) {
    enum class Stage { Entry, Provider }
    enum class Kind { Network, Http, Certificate, Recovery }
    enum class Entry(val label: String) {
        Episode("本集入口"), Alias("同集移动端跳转"), Other("其他主页面")
    }

    // Some WebView builds report multiple unrelated Chromium failures as ERROR_UNKNOWN.
    enum class Transport(val label: String) {
        ERR_CONNECTION_REFUSED("连接被拒绝"),
        ERR_CONNECTION_FAILED("连接建立失败"),
        ERR_ADDRESS_UNREACHABLE("网络地址不可达"),
        ERR_ADDRESS_INVALID("网络地址无效"),
        ERR_TIMED_OUT("请求超时"),
        ERR_PROXY_CONNECTION_FAILED("代理连接失败"),
        ERR_TUNNEL_CONNECTION_FAILED("代理通道连接失败"),
        ERR_CONNECTION_RESET("连接被重置"),
        ERR_CONNECTION_CLOSED("连接被关闭"),
        ERR_CONNECTION_TIMED_OUT("连接超时"),
        ERR_NAME_NOT_RESOLVED("域名解析失败"),
        ERR_NETWORK_CHANGED("网络发生切换"),
        ERR_INTERNET_DISCONNECTED("网络未连接"),
        ERR_CONTENT_DECODING_FAILED("网页解压失败"),
        ERR_BLOCKED_BY_RESPONSE("响应被拦截"),
        ERR_BLOCKED_BY_CLIENT("请求被拦截"),
        ERR_HTTP2_PROTOCOL_ERROR("HTTP/2 传输错误");

        companion object {
            fun parse(description: CharSequence): Transport? {
                val reason = description.toString().trim()
                if (!reason.startsWith("net::")) return null
                return entries.firstOrNull { it.name == reason.removePrefix("net::") }
            }
        }
    }

    fun canRefresh(): Boolean = !retryAfter && when (kind) {
        Kind.Certificate, Kind.Recovery -> false
        Kind.Http -> code in setOf(404, 408, 410, 500, 502, 503, 504)
        Kind.Network -> when (transport) {
            Transport.ERR_BLOCKED_BY_CLIENT, Transport.ERR_BLOCKED_BY_RESPONSE,
            Transport.ERR_INTERNET_DISCONNECTED, Transport.ERR_PROXY_CONNECTION_FAILED,
            Transport.ERR_TUNNEL_CONNECTION_FAILED -> false
            else -> code in setOf(-2, -6, -7, -8) || (code == -1 && transport != null)
        }
    }

    /** Only an actual connection error on the episode document can change the transport. */
    fun retryEntryConnection(): Boolean {
        if (stage != Stage.Entry || entry !in setOf(Entry.Episode, Entry.Alias)) return false
        if (kind == Kind.Recovery) return code in setOf(-2, -6, -8)
        if (kind != Kind.Network || !canRefresh()) return false
        if (code in setOf(-2, -6, -7, -8)) return true
        return code == -1 && transport in setOf(
            Transport.ERR_CONNECTION_REFUSED, Transport.ERR_CONNECTION_FAILED,
            Transport.ERR_CONNECTION_CLOSED, Transport.ERR_CONNECTION_RESET,
            Transport.ERR_ADDRESS_UNREACHABLE, Transport.ERR_ADDRESS_INVALID,
            Transport.ERR_CONNECTION_TIMED_OUT, Transport.ERR_TIMED_OUT, Transport.ERR_NAME_NOT_RESOLVED
        )
    }

    /** A manual retry after a temporary HTTP error can keep the path that reached the server. */
    fun nextEntryTarget(mode: SiteRequest, failed: String?, previous: String?, route: EntryConnection?): String? = when {
        retryEntryConnection() -> failed ?: previous
        mode == SiteRequest.Manual && route == EntryConnection.Http && stage == Stage.Entry &&
            kind == Kind.Http && canRefresh() -> previous
        else -> null
    }

    fun guidance(refreshed: Boolean): String = when {
        kind == Kind.Certificate || (kind in setOf(Kind.Network, Kind.Recovery) && code in setOf(-11, -16)) ->
            "安全检查未通过，已停止连接。"
        kind == Kind.Http && code in setOf(401, 403, 451) -> "服务器拒绝访问，请稍后再试。"
        kind == Kind.Http && code == 429 -> "请求过于频繁，请稍后再试。"
        retryAfter -> "服务器要求稍后再试。"
        refreshed -> "重新请求后仍未恢复，可稍后重试或更换片源。"
        else -> "可重试或更换片源。"
    }

    fun description(): String {
        val stageLabel = if (stage == Stage.Entry) "播放页面" else "内嵌播放器"
        val what = when (kind) {
            Kind.Http -> "HTTP $code"
            Kind.Certificate -> "证书校验失败（$code）"
            Kind.Network, Kind.Recovery -> {
                val label = transport?.label ?: when (code) {
                    -2 -> "域名解析失败"
                    -4 -> "服务器身份验证失败"
                    -5 -> "代理身份验证失败"
                    -6 -> "连接失败"
                    -7 -> "连接读写失败"
                    -8 -> "连接超时"
                    -9 -> "跳转次数过多"
                    -11 -> "安全连接失败"
                    -15 -> "请求次数过多"
                    -16 -> "系统安全检查拦截"
                    else -> "网页加载失败"
                }
                if (kind == Kind.Recovery) "备用连接 · $label" else "$label（$code）"
            }
        }
        return "$stageLabel · $what"
    }
}

internal fun webPlaybackSummary(
    first: String, started: Boolean, elapsed: String, failure: SitePlayerFailure?
): List<String> {
    if (failure != null && !started) {
        val state = if (failure.stage == SitePlayerFailure.Stage.Entry) "播放页加载失败" else "内嵌播放器加载失败"
        return listOf("网页播放 · $state",
            listOfNotNull(failure.description(), failure.entry?.label).joinToString(" · "),
            "本次未收到播放信号，已保留当前线路。")
    }
    return listOfNotNull(
        "网页播放 · $first",
        if (started) elapsed else "尚未收到网页的播放信号",
        failure?.description(),
        "仅统计网页上报的等待。无法核对进度时保留当前线路。"
    )
}

internal enum class SiteRequest(val label: String) {
    Initial("首次加载"), Automatic("自动刷新"), Manual("手动刷新")
}

/** One cache-bypassing request on the current episode only, before any frame or playback. */
internal fun canRefreshSiteStart(
    failure: SitePlayerFailure?,
    request: SiteRequest,
    enabled: Boolean,
    ready: Boolean,
    started: Boolean,
    blocked: Boolean,
    probing: Boolean,
    positionMs: Long
): Boolean = enabled && request == SiteRequest.Initial && !ready && !started && !blocked &&
    !probing && positionMs == 0L && failure?.canRefresh() == true
