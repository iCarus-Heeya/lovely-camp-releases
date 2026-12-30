package com.lovelyreader.video

import com.lovelyreader.network.isUnsafeNetworkAddress
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.Proxy
import java.net.ProxySelector
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.Call
import okhttp3.Dns
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import org.brotli.dec.BrotliInputStream

// The provider's anonymous scripts may have no extension. Only retry an origin
// for which WebView itself reported broken content encoding on this episode.
internal fun playerAssetHost(url: String, method: String, mainFrame: Boolean, headers: Map<String, String>): String? {
    if (mainFrame || method != "GET" || url.length > 4096) return null
    if (headers.keys.any { it.lowercase() !in setOf("user-agent", "accept", "accept-language", "referer") }) return null
    if (headers.entries.none { it.key.equals("accept", true) && it.value == "*/*" }) return null
    val target = runCatching { requireTrustedVideoHttpsUrl(url) }.getOrNull() ?: return null
    if (target.ref != null || !isVideoDnsName(target.host)) return null
    val name = target.path.substringAfterLast('/')
    if (name.isBlank() || name.substringAfterLast('.', "").lowercase() !in setOf("", "js", "mjs")) return null
    return target.host.lowercase()
}

internal fun isPlayerDecodingFailure(description: String): Boolean =
    description.trim().equals("net::ERR_CONTENT_DECODING_FAILED", ignoreCase = true)

private const val MAX_WIRE_BYTES = 512 * 1024
private const val MAX_SCRIPT_BYTES = 1536 * 1024
private val SCRIPT_MIMES = setOf("text/javascript", "application/javascript", "text/plain", "application/x-javascript")

internal data class PlayerScript(val mime: String, val headers: Map<String, String>, val bytes: ByteArray)

internal fun decodePlayerScript(code: Int, headers: Headers, body: InputStream): PlayerScript? {
    if (code != 200 || headers["Set-Cookie"] != null || headers["Content-Range"] != null ||
        headers.values("Content-Encoding").singleOrNull()?.trim()?.lowercase() != "br") return null
    val type = headers.values("Content-Type").singleOrNull() ?: return null
    val mime = type.substringBefore(';').trim().lowercase()
    if (mime !in SCRIPT_MIMES) return null
    if (';' in type && !type.substringAfter(';').trim().equals("charset=utf-8", true)) return null
    val length = headers["Content-Length"]?.toLongOrNull() ?: return null
    if (length !in 1L..MAX_WIRE_BYTES.toLong()) return null
    // Preserve response policy headers, including nosniff, CSP, CORP and CORS.
    // Do not concatenate duplicate policy headers or invent a script MIME type.
    val outHeaders = playerResponseHeaders(headers) ?: return null
    val encoded = body.readBounded(length.toInt()) ?: return null
    if (encoded.size.toLong() != length) return null
    val plain = try {
        BrotliInputStream(ByteArrayInputStream(encoded)).use { it.readBounded(MAX_SCRIPT_BYTES) }
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    } ?: return null
    if (plain.isEmpty() || plain.any { it == 0.toByte() }) return null
    return PlayerScript(mime, outHeaders, plain)
}

internal fun playerResponseHeaders(headers: Headers): Map<String, String>? {
    if (headers["Set-Cookie"] != null || headers["Set-Cookie2"] != null || headers["Content-Range"] != null) return null
    val result = linkedMapOf<String, String>()
    for (name in headers.names()) {
        if (name.lowercase() in setOf("content-encoding", "content-length", "transfer-encoding", "connection")) continue
        result[name] = headers.values(name).singleOrNull() ?: return null
    }
    return result
}

internal fun InputStream.readBounded(limit: Int): ByteArray? {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = read(buffer)
        if (count == -1) return output.toByteArray()
        if (count == 0 || count > limit - output.size()) return null
        output.write(buffer, 0, count)
    }
}

internal fun decodeEntryScript(code: Int, received: Headers, body: InputStream): PlayerScript? {
    if (code != 200 || received["Content-Disposition"] != null) return null
    val headers = anonymousEntryHeaders(received) ?: return null
    if (headers["Content-Encoding"] != null) return decodePlayerScript(code, headers, body)
    val type = headers.values("Content-Type").singleOrNull() ?: return null
    val mime = type.substringBefore(';').trim().lowercase()
    if (mime !in SCRIPT_MIMES || mime == "text/plain") return null
    if (!hasOnlyUtf8Parameters(type)) return null
    val policy = playerResponseHeaders(headers) ?: return null
    val bytes = body.readBounded(MAX_SCRIPT_BYTES) ?: return null
    if (bytes.isEmpty() || bytes.any { it == 0.toByte() }) return null
    return PlayerScript(mime, policy, bytes)
}

/** One short-lived WebView retry. Never proxies a document, range, authenticated request or redirect. */
internal class PlayerScriptRecovery(
    private val failedHost: String,
    private val entryClient: OkHttpClient? = null
) : AutoCloseable {
    private val remaining = AtomicInteger(if (entryClient == null) 8 else 16)
    private val calls = mutableSetOf<Call>()
    private var closed = false

    fun load(url: String, method: String, mainFrame: Boolean, headers: Map<String, String>): PlayerScript? {
        if (playerAssetHost(url, method, mainFrame, headers) != failedHost) return null
        if (entryClient != null) {
            val referrer = headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value ?: return null
            if (playerEntryUrl(referrer)?.host != failedHost ||
                playerEntryUrl(url)?.encodedPath?.substringAfterLast('.')?.lowercase() !in setOf("js", "mjs")) return null
        }
        if (remaining.getAndDecrement() <= 0) return null
        return try {
            val request = Request.Builder().url(url).apply {
                headers.forEach { (key, value) -> header(key, value) }
                if (entryClient == null) header("Accept-Encoding", "br, gzip")
            }.build()
            val target = request.url
            if (!target.isHttps || target.host != failedHost || target.port != 443) return null
            if (ProxySelector.getDefault()?.select(target.toUri())?.any { it.type() != Proxy.Type.DIRECT } == true) return null
            val call = (entryClient ?: client).newCall(request)
            if (!register(call)) return null
            try {
                call.execute().use { response ->
                    val body = response.body ?: return null
                    if (entryClient != null) decodeEntryScript(response.code, response.headers, body.byteStream())
                    else decodePlayerScript(response.code, response.headers, body.byteStream())
                }
            } finally {
                unregister(call)
            }
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    @Synchronized
    private fun register(call: Call): Boolean = !closed && calls.size < 3 && calls.add(call)

    @Synchronized
    private fun unregister(call: Call) {
        calls.remove(call)
    }

    @Synchronized
    private fun closeAndSnapshot(): List<Call> {
        closed = true
        return calls.toList()
    }

    override fun close() {
        closeAndSnapshot().forEach { it.cancel() }
    }

    private companion object {
        val client by lazy {
            OkHttpClient.Builder()
                .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                .callTimeout(5, TimeUnit.SECONDS)
                .proxy(Proxy.NO_PROXY)
                .dns(object : Dns {
                    override fun lookup(hostname: String) = Dns.SYSTEM.lookup(hostname)
                        .filterNot(::isUnsafeNetworkAddress)
                        .ifEmpty { throw UnknownHostException("片源脚本地址不可用") }
                })
                .build()
        }
    }
}
