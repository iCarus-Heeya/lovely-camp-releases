package com.lovelyreader.ui.video

import java.net.URI

/**
 * A number of embedded player gateways serve a blank shell to Android's
 * `; wv` user agent even though the same URL works in Chrome. Keep the
 * device's browser version and platform details, but remove only the WebView
 * marker and the legacy Version token that identifies the embedded browser.
 */
internal fun browserCompatibleSitePlayerUserAgent(currentUserAgent: String): String = currentUserAgent
    .replace(Regex("\\s*;\\s*wv(?=\\s|$|\\))", RegexOption.IGNORE_CASE), "")
    .replace(Regex("\\s+Version/\\d+(?:\\.\\d+)*", RegexOption.IGNORE_CASE), "")
    .trim()

/** The provider player may open a separate HTTPS/HTTP media host, never local app schemes. */
internal fun isAllowedSitePlayerNavigation(destination: String): Boolean {
    val uri = runCatching { URI(destination) }.getOrNull() ?: return false
    return uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)
}

/** A visible player must be a separate, external HTTP(S) frame, never the catalogue page or an app scheme. */
internal fun visibleProviderPlayerUrl(candidate: String?, episodePageUrl: String): String? {
    val value = candidate?.trim().orEmpty()
    if (!isAllowedSitePlayerNavigation(value)) return null
    val player = runCatching { URI(value) }.getOrNull() ?: return null
    val episode = runCatching { URI(episodePageUrl) }.getOrNull() ?: return null
    val isSameOrigin = player.scheme.equals(episode.scheme, true) &&
        canonicalCatalogueHost(player.host) == canonicalCatalogueHost(episode.host) &&
        player.port == episode.port
    return value.takeUnless { isSameOrigin }
}

/** The catalogue serves the same player from both `www` and `m` hosts. */
private fun canonicalCatalogueHost(host: String?): String = host.orEmpty()
    .lowercase()
    .removePrefix("www.")
    .removePrefix("m.")

internal fun isSitePlayerEntryPage(currentUrl: String, episodePageUrl: String): Boolean {
    val current = runCatching { URI(currentUrl) }.getOrNull() ?: return false
    val episode = runCatching { URI(episodePageUrl) }.getOrNull() ?: return false
    return current.scheme.equals(episode.scheme, true) &&
        canonicalCatalogueHost(current.host) == canonicalCatalogueHost(episode.host) &&
        current.port == episode.port && current.path == episode.path
}

internal fun shouldRevealConfirmedProviderPlayer(currentUrl: String, confirmedPlayerUrl: String?): Boolean =
    confirmedPlayerUrl != null && currentUrl == confirmedPlayerUrl && isAllowedSitePlayerNavigation(currentUrl)

/** A provider frame can redirect itself before the first page-finished callback. */
internal fun shouldRevealConfirmedProviderFrame(
    confirmedPlayerUrl: String?,
    episodePageUrl: String
): Boolean = visibleProviderPlayerUrl(confirmedPlayerUrl, episodePageUrl) != null

/** A same-origin or script-created player still has a safe, visible container on the episode page. */
internal fun shouldRevealProviderPlayerContainer(hasPlayerContainer: Boolean): Boolean = hasPlayerContainer

/** Provider iframe URLs carry an opaque `url` parameter; ordinary CDN assets do not. */
internal fun isProviderFrameRequest(candidate: String, episodePageUrl: String): Boolean {
    val player = visibleProviderPlayerUrl(candidate, episodePageUrl) ?: return false
    return runCatching { URI(player).query.orEmpty().split('&') }
        .getOrDefault(emptyList())
        .any { it.substringBefore('=').equals("url", ignoreCase = true) }
}

/** Provider scripts/media often keep the iframe origin but no longer carry its opaque `url`. */
internal fun isProviderResourceRequest(
    candidate: String,
    episodePageUrl: String,
    confirmedPlayerUrl: String?
): Boolean {
    val provider = visibleProviderPlayerUrl(confirmedPlayerUrl, episodePageUrl)?.let {
        runCatching { URI(it) }.getOrNull()
    } ?: return false
    val resource = runCatching { URI(candidate) }.getOrNull() ?: return false
    return resource.scheme.equals(provider.scheme, ignoreCase = true) &&
        resource.host.equals(provider.host, ignoreCase = true) &&
        resource.port == provider.port
}

/**
 * Only the provider iframe navigation is a fatal WebView error. Optional
 * provider assets (posters, analytics, ads, and media segments) may fail on a
 * mobile network while the embedded player remains usable.
 */
internal fun isFatalSitePlayerRequest(
    candidate: String,
    episodePageUrl: String
): Boolean = isProviderFrameRequest(candidate, episodePageUrl)

/** An optional resource on the same host is not the provider iframe itself. */
internal fun matchesProviderFrameRequest(candidate: String, frames: List<String>): Boolean {
    fun normalized(value: String): URI? {
        val uri = runCatching { URI(value.substringBefore('#')).normalize() }.getOrNull() ?: return null
        return uri.takeIf { it.isAbsolute && !it.host.isNullOrBlank() && isAllowedSitePlayerNavigation(value) }
    }
    val failed = normalized(candidate) ?: return false
    return frames.any { normalized(it) == failed }
}

/**
 * Keep the provider inside the catalogue page's iframe.  Direct top-level
 * navigation drops the opaque provider query/referer and is rejected by
 * several gateways with a 403 response, so it is not a valid fallback.
 */
internal fun shouldNavigateToProviderFrame(): Boolean = false

internal fun isProviderAnnouncementOverlay(visibleText: String): Boolean =
    visibleText.contains("紧急公告") && visibleText.contains("永久地址")

/** Page chrome that belongs to the catalogue site, not to its embedded provider player. */
internal fun providerSiteChromeSelectors(): List<String> = listOf(
    ".header-all",
    ".topone",
    ".download",
    ".channel-hide",
    ".footer",
    ".global_notice_wrapper",
    ".ptitle"
)

/** Keep the catalogue page hidden once it has handed off to a provider player. */
internal fun shouldLoadSitePlayerEntry(
    currentUrl: String?,
    episodePageUrl: String,
    confirmedPlayerUrl: String?
): Boolean = currentUrl != episodePageUrl && confirmedPlayerUrl == null
