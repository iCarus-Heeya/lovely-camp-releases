package com.lovelyreader.video.ranking

import android.content.Context
import android.util.AtomicFile
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import org.json.JSONObject

/**
 * A checksum-verified, public ranking snapshot published independently of
 * Android Releases.  The feed is intentionally a static GitHub branch: no
 * app user data, cookies or source credentials ever reach the host.
 *
 * The manifest is small and contains the same catalog index used by the
 * bundled repository.  The item rows are downloaded as one bounded gzip file,
 * verified by SHA-256, and then streamed from app-private storage.  A failed
 * update never replaces the last-good file; once that file ages past its
 * stale window, callers receive the bundled repository instead.
 */
class OnlineRankingRepository internal constructor(
    context: Context,
    private val fallback: RankingRepository,
    private val manifestUrl: String = DEFAULT_RANKING_FEED_MANIFEST_URL,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val feedStorage: RankingFeedStorage = AndroidRankingFeedStorage(context.applicationContext),
    private val feedClient: RankingFeedClient = AndroidRankingFeedClient(),
    private val networkCheckIntervalMillis: Long = NETWORK_CHECK_INTERVAL_MILLIS
) : RankingRepository {
    private val lock = Mutex()
    private var localFeed: LocalRankingFeed? = null
    private var lastNetworkCheckMillis: Long? = null

    init {
        approvedRankingFeedUrl(manifestUrl)
        require(networkCheckIntervalMillis >= 0L) { "invalid ranking feed check interval" }
    }

    override suspend fun loadCapabilities(): Result<RankingCapabilities> = fallback.loadCapabilities()

    override suspend fun load(request: RankingRequest, forceRefresh: Boolean): RankingLoadResult =
        withContext(Dispatchers.IO) {
            val validation = validateRankingRequest(request)
            if (validation.isFailure) {
                return@withContext RankingLoadResult(
                    snapshot = null,
                    source = RankingDataSource.EMPTY,
                    error = RankingError(RankingFailureKind.INVALID_REQUEST, "Invalid ranking request")
                )
            }
            if (request.boardId != ONLINE_RANKING_BOARD || request.region != null) {
                return@withContext fallback.load(request, forceRefresh)
            }
            lock.withLock {
                val now = clockMillis().coerceAtLeast(1L)
                if (localFeed == null) localFeed = loadLocalFeed(now)
                val checkedAt = lastNetworkCheckMillis
                val downloaded = (forceRefresh || checkedAt == null || now - checkedAt >= networkCheckIntervalMillis) &&
                    refreshFeedLocked(now)
                val current = localFeed
                if (current != null) {
                    val built = runCatching {
                        current.catalog.snapshot(request, now, current.manifest.freshnessWindow)
                    }.getOrNull()
                    if (built != null && built.items.isNotEmpty() && built.freshness != RankingFreshness.EXPIRED) {
                        val source = when {
                            downloaded -> RankingDataSource.NETWORK
                            built.freshness == RankingFreshness.STALE -> RankingDataSource.CACHE_STALE
                            else -> RankingDataSource.CACHE_FRESH
                        }
                        return@withLock RankingLoadResult(
                            snapshot = built,
                            source = source
                        )
                    }
                }
                fallback.load(request, forceRefresh)
            }
        }

    private suspend fun refreshFeedLocked(now: Long): Boolean {
        lastNetworkCheckMillis = now
        val result = runCatching {
            val manifestRaw = feedClient.fetchText(approvedRankingFeedUrl(manifestUrl))
            val manifest = parseRankingFeedManifest(manifestRaw, now).getOrThrow()
            val current = localFeed
            if (current?.manifest == manifest) return@runCatching false
            require(manifest.freshnessWindow.staleUntilMillis >= now) { "ranking feed has expired" }
            require(current == null || manifest.generatedAtMillis >= current.manifest.generatedAtMillis) { "older ranking feed" }
            val candidate = createCatalog(manifest)
            require(candidate.capabilities.normalizedBoards().any { it.id == ONLINE_RANKING_BOARD })
            val temporary = feedStorage.createTemporaryItemFile()
            try {
                feedClient.download(
                    approvedRankingFeedResourceUrl(manifestUrl, manifest.itemPath),
                    temporary,
                    manifest.itemBytes
                )
                verifySha256(temporary, manifest.itemSha256)
                GZIPInputStream(FileInputStream(temporary)).use { check(it.read() != -1) }
                feedStorage.commit(manifestRaw, manifest, temporary)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                temporary.delete()
            }
            localFeed = LocalRankingFeed(manifest, candidate)
            true
        }.getOrElse { failure ->
            if (failure is CancellationException) throw failure
            false
        }
        return result
    }

    private fun loadLocalFeed(now: Long): LocalRankingFeed? {
        val raw = runCatching { feedStorage.readManifest() }.getOrNull() ?: return null
        val manifest = parseRankingFeedManifest(raw, now).getOrNull() ?: return null
        if (!feedStorage.hasItems(manifest)) return null
        return runCatching {
            val catalog = createCatalog(manifest)
            check(catalog.capabilities.canLoadRanking)
            LocalRankingFeed(manifest, catalog)
        }.getOrNull()
    }

    private fun createCatalog(manifest: RankingFeedManifest) = RankingCatalog(
        indexJson = manifest.catalogIndexJson,
        openRows = { feedStorage.openItems(manifest).reader(Charsets.UTF_8).buffered(32 * 1024) }
    )

    private fun verifySha256(file: File, expected: String) {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val actual = digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        check(actual.equals(expected, ignoreCase = true)) { "ranking feed checksum mismatch" }
    }

    private data class LocalRankingFeed(
        val manifest: RankingFeedManifest,
        val catalog: RankingCatalog
    )

    companion object {
        /**
         * Public branch is intentionally not a GitHub Release asset.  Release
         * assets are reserved for the APK updater's Latest contract.
         */
        const val DEFAULT_RANKING_FEED_MANIFEST_URL =
            "https://raw.githubusercontent.com/iCarus-Heeya/lovely-camp-releases/ranking-feed/v1/manifest.json"
    }
}

internal data class RankingFeedManifest(
    val feedVersion: String,
    val generatedAtMillis: Long,
    val dataAsOfMillis: Long,
    val itemPath: String,
    val itemBytes: Long,
    val itemSha256: String,
    val catalogIndexJson: String,
    val freshnessWindow: RankingFreshnessWindow
)

internal fun parseRankingFeedManifest(raw: String, nowMillis: Long): Result<RankingFeedManifest> = runCatching {
    require(raw.toByteArray(StandardCharsets.UTF_8).size <= MAX_MANIFEST_BYTES) { "manifest is oversized" }
    val root = JSONObject(raw)
    require(root.optInt("schemaVersion", -1) == RANKING_FEED_SCHEMA_VERSION) { "unsupported feed schema" }
    val feedVersion = root.optString("feedVersion").trim()
    require(feedVersion.isNotBlank() && feedVersion.length <= 128 && feedVersion.all { it.isLetterOrDigit() || it in ".-_" }) {
        "invalid feed version"
    }
    val index = root.optJSONObject("catalogIndex") ?: error("missing catalogIndex")
    val itemPath = requiredFeedRelativePath(root.optString("itemPath", index.optString("itemAsset")))
    val itemBytes = root.optLong("itemBytes", -1L)
    require(itemBytes in 1..MAX_FEED_ITEM_BYTES) { "invalid itemBytes" }
    val itemSha256 = root.optString("itemSha256").lowercase()
    require(itemSha256.matches(Regex("[0-9a-f]{64}"))) { "invalid itemSha256" }
    val generatedAtMillis = parseFeedInstant(root.optString("generatedAt"), "generatedAt")
    val dataAsOfMillis = parseFeedInstant(root.optString("dataAsOf", root.optString("generatedAt")), "dataAsOf")
    require(dataAsOfMillis <= generatedAtMillis) { "dataAsOf is after generatedAt" }
    require(generatedAtMillis <= nowMillis) { "generatedAt is in the future" }
    val expiresAtMillis = root.optString("expiresAt").takeIf(String::isNotBlank)?.let { parseFeedInstant(it, "expiresAt") }
        ?: generatedAtMillis + FEED_FRESH_MILLIS
    val staleUntilMillis = root.optString("staleUntil").takeIf(String::isNotBlank)?.let { parseFeedInstant(it, "staleUntil") }
        ?: generatedAtMillis + FEED_STALE_MILLIS
    require(generatedAtMillis <= expiresAtMillis && expiresAtMillis <= staleUntilMillis) { "invalid feed freshness window" }
    val indexCopy = JSONObject(index.toString())
    require(indexCopy.optString("catalogVersion").isNotBlank()) { "catalog index has no version" }
    require(indexCopy.optString("catalogFingerprint").matches(Regex("[0-9a-f]{16}"))) { "invalid catalog fingerprint" }
    require(indexCopy.optInt("itemCount", 0) >= 1) { "catalog index is empty" }
    require(indexCopy.optString("itemAsset") == itemPath || indexCopy.optString("itemAsset").isBlank()) {
        "catalog item path mismatch"
    }
    indexCopy.put("itemAsset", itemPath)
    RankingFeedManifest(
        feedVersion = feedVersion,
        generatedAtMillis = generatedAtMillis,
        dataAsOfMillis = dataAsOfMillis,
        itemPath = itemPath,
        itemBytes = itemBytes,
        itemSha256 = itemSha256,
        catalogIndexJson = indexCopy.toString(),
        freshnessWindow = RankingFreshnessWindow(expiresAtMillis, staleUntilMillis)
    )
}

internal fun approvedRankingFeedUrl(raw: String): URI {
    val uri = runCatching { URI(raw) }.getOrElse { throw IllegalArgumentException("invalid ranking feed URL") }
    require(uri.scheme.equals("https", ignoreCase = true)) { "ranking feed must use HTTPS" }
    require(uri.host.equals(RANKING_FEED_HOST, ignoreCase = true)) { "ranking feed host is not approved" }
    require(uri.userInfo == null && uri.query == null && uri.fragment == null) { "ranking feed URL has forbidden components" }
    require(uri.port == -1 || uri.port == 443) { "ranking feed port is not approved" }
    require(uri.rawPath.startsWith(RANKING_FEED_PATH_PREFIX) && !uri.rawPath.contains("..") && !uri.rawPath.contains('\\')) {
        "ranking feed path is not approved"
    }
    return URI("https", null, RANKING_FEED_HOST, -1, uri.rawPath, null, null)
}

internal fun approvedRankingFeedResourceUrl(manifestUrl: String, relativePath: String): URI {
    val base = approvedRankingFeedUrl(manifestUrl)
    val path = requiredFeedRelativePath(relativePath)
    val basePath = base.rawPath.substringBeforeLast('/')
    return approvedRankingFeedUrl(URI(base.scheme, null, base.host, -1, "$basePath/$path", null, null).toString())
}

private fun requiredFeedRelativePath(value: String): String {
    require(value.isNotBlank() && value.length <= 128 && !value.startsWith('/') && !value.contains("..") && !value.contains('\\')) {
        "invalid ranking feed relative path"
    }
    require(value.all { it.isLetterOrDigit() || it in ".-_" }) { "invalid ranking feed relative path" }
    return value
}

private fun parseFeedInstant(value: String, name: String): Long = runCatching { Instant.parse(value).toEpochMilli() }
    .getOrElse { error("invalid $name") }

internal interface RankingFeedClient {
    suspend fun fetchText(url: URI): String
    suspend fun download(url: URI, target: File, expectedBytes: Long)
}

internal interface RankingFeedStorage {
    fun readManifest(): String?
    fun hasItems(manifest: RankingFeedManifest): Boolean
    fun openItems(manifest: RankingFeedManifest): BufferedInputStream
    fun createTemporaryItemFile(): File
    fun commit(manifestRaw: String, manifest: RankingFeedManifest, temporaryItems: File)
}

private class AndroidRankingFeedClient(
    private val connectTimeoutMillis: Int = 8_000,
    private val readTimeoutMillis: Int = 20_000
) : RankingFeedClient {
    override suspend fun fetchText(url: URI): String = withContext(Dispatchers.IO) {
        fetch(url) { connection ->
            val contentType = connection.contentType.orEmpty().substringBefore(';').trim().lowercase()
            require(contentType in setOf("", "application/json", "text/plain", "application/octet-stream")) {
                "ranking manifest is not JSON"
            }
            readBounded(connection, MAX_MANIFEST_BYTES)
        }
    }

    override suspend fun download(url: URI, target: File, expectedBytes: Long) = withContext(Dispatchers.IO) {
        fetch(url) { connection ->
            val contentType = connection.contentType.orEmpty().substringBefore(';').trim().lowercase()
            require(contentType.isBlank() || contentType == "application/gzip" || contentType == "application/octet-stream" || contentType == "binary/octet-stream") {
                "ranking item asset is not a supported binary"
            }
            val declared = connection.contentLengthLong
            require(declared < 0L || declared == expectedBytes) { "ranking item byte count mismatch" }
            val stream = connection.inputStream
            FileOutputStream(target).use { output ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                stream.use { input ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= expectedBytes) { "ranking item asset is oversized" }
                        output.write(buffer, 0, count)
                    }
                }
                require(total == expectedBytes) { "ranking item byte count mismatch" }
            }
        }
    }

    private suspend fun <T> fetch(url: URI, block: suspend (HttpURLConnection) -> T): T = withContext(Dispatchers.IO) {
        approvedRankingFeedUrl(url.toString())
        coroutineContext.ensureActive()
        val connection = (URL(url.toString()).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = connectTimeoutMillis
            readTimeout = readTimeoutMillis
            useCaches = false
            setRequestProperty("Accept", "application/json,application/gzip,application/octet-stream;q=0.8")
            setRequestProperty("User-Agent", RANKING_FEED_USER_AGENT)
        }
        try {
            val status = connection.responseCode
            require(status in 200..299) { "ranking feed HTTP $status" }
            block(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun readBounded(connection: HttpURLConnection, maxBytes: Long): String {
        val declared = connection.contentLengthLong
        require(declared < 0L || declared <= maxBytes) { "ranking manifest is oversized" }
        return connection.inputStream.use { input ->
            val output = java.io.ByteArrayOutputStream(minOf(maxBytes.toInt(), 64 * 1024))
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size().toLong() + count <= maxBytes) { "ranking manifest is oversized" }
                output.write(buffer, 0, count)
            }
            output.toString(StandardCharsets.UTF_8.name())
        }
    }
}

private class AndroidRankingFeedStorage(context: Context) : RankingFeedStorage {
    private val directory = File(context.filesDir, RANKING_FEED_DIRECTORY)
    private val manifestFile = AtomicFile(File(directory, RANKING_FEED_MANIFEST_FILE))
    private fun itemFile(manifest: RankingFeedManifest) = File(directory, manifest.itemSha256 + ".ndjson.gz")

    override fun readManifest(): String? = runCatching {
        manifestFile.openRead().use { input ->
            if (input.channel.size() in 1..MAX_MANIFEST_BYTES) input.bufferedReader(Charsets.UTF_8).readText() else null
        }
    }.getOrNull()

    override fun hasItems(manifest: RankingFeedManifest): Boolean =
        itemFile(manifest).let { it.isFile && it.length() == manifest.itemBytes }

    override fun openItems(manifest: RankingFeedManifest): BufferedInputStream = BufferedInputStream(
        GZIPInputStream(FileInputStream(itemFile(manifest)), 64 * 1024),
        64 * 1024
    )

    override fun createTemporaryItemFile(): File {
        if (!directory.exists()) check(directory.mkdirs() || directory.isDirectory)
        return File(directory, "$RANKING_FEED_ITEM_FILE.tmp")
    }

    override fun commit(manifestRaw: String, manifest: RankingFeedManifest, temporaryItems: File) {
        require(temporaryItems.isFile && temporaryItems.length() == manifest.itemBytes)
        if (!directory.exists()) check(directory.mkdirs() || directory.isDirectory)
        val committedItems = itemFile(manifest)
        check(temporaryItems.renameTo(committedItems))
        val output = manifestFile.startWrite()
        try {
            output.write(manifestRaw.toByteArray(Charsets.UTF_8))
            manifestFile.finishWrite(output)
        } catch (failure: Throwable) {
            manifestFile.failWrite(output)
            throw failure
        }
        directory.listFiles()?.filter {
            it != committedItems && it.name.matches(Regex("[0-9a-f]{64}\\.ndjson\\.gz"))
        }?.forEach { it.delete() }
    }
}

private const val RANKING_FEED_HOST = "raw.githubusercontent.com"
private const val ONLINE_RANKING_BOARD = "source-tvmaze"
private const val RANKING_FEED_PATH_PREFIX = "/iCarus-Heeya/lovely-camp-releases/ranking-feed/v1/"
private const val RANKING_FEED_SCHEMA_VERSION = 1
private const val MAX_MANIFEST_BYTES = 256L * 1024L
private const val MAX_FEED_ITEM_BYTES = 2L * 1024L * 1024L
private const val FEED_FRESH_MILLIS = 24L * 60L * 60L * 1000L
private const val FEED_STALE_MILLIS = 7L * 24L * 60L * 60L * 1000L
private const val NETWORK_CHECK_INTERVAL_MILLIS = 6L * 60L * 60L * 1000L
private const val RANKING_FEED_DIRECTORY = "ranking-feed"
private const val RANKING_FEED_MANIFEST_FILE = "manifest.json"
private const val RANKING_FEED_ITEM_FILE = "items.ndjson.gz"
private const val RANKING_FEED_USER_AGENT = "LovelyReaderRanking/1"
