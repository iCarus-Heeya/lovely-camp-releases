package com.lovelyreader.video

import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Dns
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

internal enum class EntryConnection(val label: String) {
    System("应用已取回页面"), Trusted("独立解析已取回页面"),
    Browser("保留网页连接"), Session("保留网页会话"), Proxy("沿用系统代理"),
    Dns("应用解析失败"), Connect("应用连接也失败"), Timeout("应用连接超时"),
    Tls("应用安全校验失败"), Http("应用收到服务器错误")
}

internal fun playerEntryUrl(value: String): HttpUrl? {
    if (value.length !in 1..4096 || '\\' in value || value.any { it <= ' ' }) return null
    val target = runCatching { requireTrustedVideoHttpsUrl(value) }.getOrNull() ?: return null
    val url = value.toHttpUrlOrNull() ?: return null
    return url.takeIf { it.isHttps && it.port == 443 && it.username.isEmpty() && it.password.isEmpty() &&
        it.host.equals(target.host, true) && isVideoDnsName(it.host) && it.fragment == null }
}

/** No inferred domains. Only an explicit HTTPS redirect between the two existing catalogue aliases. */
internal fun playerMobileAlias(original: HttpUrl, target: HttpUrl): Boolean {
    val from = original.host
    val to = target.host
    val alias = (from.startsWith("www.") && to == "m." + from.drop(4)) ||
        (from.startsWith("m.") && to == "www." + from.drop(2))
    return alias && original.newBuilder().host(to).build() == target
}

internal data class EntryDocument(val headers: Map<String, String>, val bytes: ByteArray)

// Some origins append a second charset parameter to a type that already declares UTF-8.
// All parameters must agree, including when one of them is quoted.
internal fun hasOnlyUtf8Parameters(type: String): Boolean = type.split(';').drop(1).all { part ->
    part.substringBefore('=').trim().equals("charset", true) &&
        part.substringAfter('=', "").trim().lowercase() in setOf("utf-8", "\"utf-8\"")
}

// No account state is sent on these public requests. Do not import an independent
// session into the WebView or turn an authentication response into player content.
internal fun anonymousEntryHeaders(headers: Headers): Headers? {
    if (headers["WWW-Authenticate"] != null || headers["Clear-Site-Data"] != null ||
        headers["Location"] != null || headers["Set-Cookie2"] != null) return null
    return headers.newBuilder().removeAll("Set-Cookie").build()
}

internal fun decodeEntryDocument(headers: Headers, body: InputStream): EntryDocument? {
    val type = headers.values("Content-Type").singleOrNull() ?: return null
    if (!type.substringBefore(';').trim().equals("text/html", true)) return null
    if (!hasOnlyUtf8Parameters(type)) return null
    // OkHttp already removes gzip and its length. Never turn a download or an encoded body into HTML.
    if (headers["Content-Disposition"] != null || headers["Content-Encoding"] != null ||
        headers["Refresh"] != null || headers["Retry-After"] != null) return null
    val publicHeaders = anonymousEntryHeaders(headers) ?: return null
    val policy = playerResponseHeaders(publicHeaders) ?: return null
    val limit = 1024 * 1024
    val length = headers["Content-Length"]?.let { it.toIntOrNull() ?: return null }
    if (length != null && length !in 1..limit) return null
    val bytes = body.readBounded(limit) ?: return null
    if (bytes.isEmpty() || (length != null && bytes.size != length) || bytes.any { it == 0.toByte() }) return null
    val html = runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }.getOrNull() ?: return null
    if (shouldRetryVideoHttpResponse(200, html) ||
        !Regex("""(?i)\b(mac_url|macplayer|player|player_[a-z0-9_]+)\b""").containsMatchIn(html)) return null
    return EntryDocument(policy, bytes)
}

internal sealed interface EntryResult {
    val route: EntryConnection
    class Page(val url: HttpUrl, val document: EntryDocument, val client: OkHttpClient,
               override val route: EntryConnection) : EntryResult
    class Browser(override val route: EntryConnection = EntryConnection.Browser) : EntryResult
    class Failed(override val route: EntryConnection, val http: Int? = null,
                 val retryAfter: Boolean = false) : EntryResult
}

private val entryClient by lazy {
    OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .proxy(Proxy.NO_PROXY).connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS).callTimeout(6, TimeUnit.SECONDS).build()
}

/** One fresh anonymous navigation. The successful client is scoped to the exact HTTPS host. */
internal class PlayerEntryRecovery(
    private val resolveTrusted: suspend (String) -> List<InetAddress>,
    private val system: Dns = Dns.SYSTEM
) {
    suspend fun prepare(episode: String, userAgent: String, allowAlias: Boolean = true): EntryResult = withContext(Dispatchers.IO) {
        val url = playerEntryUrl(episode) ?: return@withContext EntryResult.Browser()
        try {
            withTimeoutOrNull(10_000L) { fetch(url, userAgent, allowAlias) }
                ?: EntryResult.Failed(EntryConnection.Timeout)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            val route = when {
                e is SSLException || isVideoPeerIdentityFailure(e) -> EntryConnection.Tls
                e is UnknownHostException || e is TrustedDnsResolutionException -> EntryConnection.Dns
                e is java.io.InterruptedIOException -> EntryConnection.Timeout
                else -> EntryConnection.Connect
            }
            EntryResult.Failed(route)
        } catch (_: RuntimeException) {
            EntryResult.Browser()
        }
    }

    private suspend fun fetch(url: HttpUrl, userAgent: String, allowAlias: Boolean): EntryResult {
        if (ProxySelector.getDefault()?.select(url.toUri())?.any { it.type() != Proxy.Type.DIRECT } == true)
            return EntryResult.Browser(EntryConnection.Proxy)
        // loadMedia has already established that this is a public player page. Like
        // that lookup, use an anonymous GET. Never read, copy or set the web cookie jar.
        val request = Request.Builder().url(url).header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml").header("Cache-Control", "no-cache").build()
        val primary = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                if (hostname != url.host) throw UnknownHostException()
                val selected = selectTrustedDnsAddresses(hostname, system.lookup(hostname))
                return VideoRouteDns(url.host, selected.usableAddresses).lookup(hostname)
            }
        }
        val reply = try {
            requestPage(request, primary, EntryConnection.System)
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            if (e is SSLException || isVideoPeerIdentityFailure(e)) throw e
            val addresses = resolveTrusted(url.host)
            currentCoroutineContext().ensureActive()
            requestPage(request, VideoRouteDns(url.host, addresses), EntryConnection.Trusted)
        }
        val next = reply.alias
        if (next != null && allowAlias && playerMobileAlias(url, next)) return fetch(next, userAgent, false)
        return reply.result
    }

    private class Reply(val result: EntryResult, val alias: HttpUrl? = null)

    private suspend fun requestPage(request: Request, dns: Dns, route: EntryConnection): Reply =
        suspendCancellableCoroutine { pending ->
            val client = entryClient.newBuilder().dns(dns).build()
            val call = client.newCall(request)
            pending.invokeOnCancellation { call.cancel() }
            try {
                val reply = call.execute().use { response ->
                    val headers = response.headers
                    when {
                        response.code >= 400 -> Reply(EntryResult.Failed(EntryConnection.Http, response.code,
                            headers["Retry-After"] != null))
                        headers["Set-Cookie2"] != null || (response.code != 200 && headers["Set-Cookie"] != null) ->
                            Reply(EntryResult.Browser(EntryConnection.Session))
                        response.isRedirect && headers["Retry-After"] == null -> {
                            val next = headers.values("Location").singleOrNull()?.let(::playerEntryUrl)
                            Reply(EntryResult.Browser(), next)
                        }
                        response.code != 200 -> Reply(EntryResult.Browser())
                        else -> {
                            val document = response.body?.let { decodeEntryDocument(headers, it.byteStream()) }
                            if (document == null) Reply(EntryResult.Browser())
                            else Reply(EntryResult.Page(request.url, document, client, route))
                        }
                    }
                }
                pending.resume(reply)
            } catch (e: Exception) {
                pending.resumeWithException(e)
            }
        }
}
