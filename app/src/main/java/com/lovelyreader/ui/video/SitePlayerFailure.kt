package com.lovelyreader.ui.video

/** Only fixed categories and codes. Never retain URLs, raw error strings, headers or bodies. */
internal data class SitePlayerFailure(
    val stage: Stage,
    val kind: Kind,
    val code: Int,
    val retryAfter: Boolean = false,
    val transport: Transport? = null,
    val cachedScript: Boolean? = null
) {
    enum class Stage { Entry, Provider }
    enum class Kind { Network, Http, Certificate }

    // Some WebView builds report multiple unrelated Chromium failures as ERROR_UNKNOWN.
    enum class Transport(val label: String) {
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
        Kind.Certificate -> false
        Kind.Http -> code in setOf(404, 408, 410, 500, 502, 503, 504)
        Kind.Network -> when (transport) {
            Transport.ERR_BLOCKED_BY_CLIENT, Transport.ERR_BLOCKED_BY_RESPONSE,
            Transport.ERR_INTERNET_DISCONNECTED -> false
            else -> code in setOf(-2, -6, -7, -8) || (code == -1 && transport != null)
        }
    }

    fun guidance(refreshed: Boolean): String = when {
        kind == Kind.Certificate || (kind == Kind.Network && code in setOf(-11, -16)) ->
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
            Kind.Network -> {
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
                "$label（$code）"
            }
        }
        return "$stageLabel · $what"
    }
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
