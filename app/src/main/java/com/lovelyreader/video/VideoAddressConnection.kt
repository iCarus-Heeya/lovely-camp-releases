package com.lovelyreader.video

import com.lovelyreader.network.isUnsafeNetworkAddress
import com.lovelyreader.source.HttpTextClient
import com.lovelyreader.source.closeHttpConnectionOnCancellation
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.CookieHandler
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.TlsVersion

/** Supply only vetted addresses for this host. HTTPS, SNI and hostname checks use the real URL. */
internal class VideoRouteDns(private val host: String, addresses: List<InetAddress>) : Dns {
    private val safe = addresses.filterNot(::isUnsafeNetworkAddress).distinctBy { it.hostAddress }
    override fun lookup(hostname: String): List<InetAddress> {
        if (!hostname.equals(host, true) || safe.isEmpty()) throw UnknownHostException("片源地址不可用")
        return safe
    }
}

private val videoHttpBase by lazy {
    OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS,
            ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS).tlsVersions(TlsVersion.TLS_1_2).build()))
        .build()
}

/**
 * Bridge for HttpTextClient and the resolver bootstrap. No application-wide proxy,
 * DNS, trust-manager or hostname-verifier changes. Never follow redirects here.
 */
internal class VideoAddressConnection(
    target: URL,
    host: String,
    addresses: List<InetAddress>,
    sockets: SocketFactory,
    private val useCookies: Boolean = false
) : HttpURLConnection(target) {
    private val route = VideoRouteDns(host, addresses)
    private val socketFactory = sockets
    private val output = ByteArrayOutputStream()
    @Volatile private var active: Call? = null
    @Volatile private var result: Response? = null
    @Volatile private var closed = false

    init {
        requireTrustedVideoHttpsUrl(target.toString())
        require(target.host.equals(host, true) && isVideoDnsName(host))
        route.lookup(host)
        instanceFollowRedirects = false
    }

    override fun usingProxy() = false
    override fun disconnect() {
        closed = true
        active?.cancel()
        result?.close()
    }

    override fun getOutputStream() = output
    override fun getResponseCode() = response().code
    override fun getHeaderField(name: String?) = name?.let { response().header(it) }
    override fun getContentType() = response().header("Content-Type")
    override fun getContentLengthLong() = response().body?.contentLength() ?: -1L
    override fun getInputStream(): InputStream = response().body?.byteStream() ?: throw IOException("未收到网页")
    override fun getErrorStream(): InputStream? = if (response().code >= 400) response().body?.byteStream() else null
    private fun response(): Response {
        connect()
        return result ?: throw IOException("连接已关闭")
    }

    @Synchronized
    override fun connect() {
        if (closed) throw IOException("连接已取消")
        if (result != null) return
        val uri = url.toURI()
        val headers = requestProperties
        val request = Request.Builder().url(url)
        for ((key, values) in headers) {
            if (key.equals("Host", true) || key.equals("Cookie", true)) continue
            for (value in values) request.addHeader(key, value)
        }
        val cookies = if (useCookies) CookieHandler.getDefault() else null
        cookies?.get(uri, headers)?.forEach { (name, values) ->
            if (name.equals("Cookie", true)) values.forEach { request.addHeader("Cookie", it) }
        }
        if (requestMethod == "POST") {
            request.post(output.toByteArray().toRequestBody(getRequestProperty("Content-Type")?.toMediaTypeOrNull()))
        } else require(requestMethod == "GET")
        val built = request.build()
        require(built.url.host.equals(url.host, true) && built.url.isHttps && built.url.port == 443)
        // Android's active network supplies the socket. A proxy resolving the host
        // again would bypass the filtered DNS result on this dedicated route.
        val client = videoHttpBase.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .socketFactory(socketFactory)
            .dns(route)
            .connectTimeout(connectTimeout.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(readTimeout.toLong(), TimeUnit.MILLISECONDS)
            .callTimeout(connectTimeout.toLong() * 2L + readTimeout, TimeUnit.MILLISECONDS)
            .build()
        val call = client.newCall(built)
        active = call
        if (closed) call.cancel()
        val received = call.execute()
        result = received
        if (closed) {
            received.close()
            throw IOException("连接已取消")
        }
        connected = true
        cookies?.put(uri, received.headers.toMultimap())
    }
}

internal fun isVideoDnsName(raw: String): Boolean {
    val host = raw.lowercase()
    // Avoid numeric forms that an HTTP stack may interpret without calling Dns.
    return host.length <= 253 && host.substringAfterLast('.', "").any { it in 'a'..'z' } &&
        host.split('.').all { part -> part.length in 1..63 && part.first() != '-' && part.last() != '-' &&
            part.all { it in 'a'..'z' || it in '0'..'9' || it == '-' } } &&
        listOf("localhost","local","internal","home.arpa","localdomain").none {
            host == it || host.endsWith(".$it")
        }
}

sealed interface CatalogueHop {
    data class Page(val html: String) : CatalogueHop
    data class Redirect(val code: Int, val location: String) : CatalogueHop
}

/** Only a public catalogue GET is eligible for cross-host discovery. No cookies or search fields. */
internal suspend fun catalogueRequest(connection: HttpURLConnection): CatalogueHop = withContext(Dispatchers.IO) {
    val registration = closeHttpConnectionOnCancellation(connection, currentCoroutineContext())
    try {
        currentCoroutineContext().ensureActive()
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 3500
        connection.readTimeout = 6000
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36")
        connection.setRequestProperty("Accept", "text/html,application/xhtml+xml")
        val status = connection.responseCode
        if (status in 300..399) {
            return@withContext CatalogueHop.Redirect(status, connection.getHeaderField("Location").orEmpty())
        }
        if (status !in 200..299) inspectVideoHttpResponse(status, "")
        val data = ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                if (data.size() + n > 4 * 1024 * 1024) throw IOException("片源首页过大")
                data.write(buffer, 0, n)
            }
        }
        val text = HttpTextClient.decodeText(connection.contentType, data.toByteArray())
        inspectVideoHttpResponse(status, text)
        CatalogueHop.Page(text)
    } finally {
        registration?.dispose()
        connection.disconnect()
    }
}
