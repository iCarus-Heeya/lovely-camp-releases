package com.lovelyreader.ui.video

internal enum class SitePlayerContentVisibility { Hidden, Visible, Failed }

/** Avoid a permanently transparent WebView when an external provider is slow or filtered. */
internal fun sitePlayerContentVisibility(
    entryPageFinished: Boolean,
    providerReady: Boolean,
    mainFrameFailed: Boolean,
    providerFailed: Boolean = false
): SitePlayerContentVisibility = when {
    mainFrameFailed || providerFailed -> SitePlayerContentVisibility.Failed
    providerReady || entryPageFinished -> SitePlayerContentVisibility.Visible
    else -> SitePlayerContentVisibility.Hidden
}

/** Loading the entry document may require a visible WebView behind the cover.
 * Only a usable video can take input or ask the Activity to change windows. */
internal fun sitePlayerInteractive(
    visibility: SitePlayerContentVisibility,
    playerReady: Boolean,
    probeForTv: Boolean
): Boolean = !probeForTv && playerReady && visibility == SitePlayerContentVisibility.Visible

/** The entry page finishing is not evidence that its embedded player is ready. */
internal enum class SitePlayerFeedback { Loading, Slow, Failed, None }

internal fun sitePlayerFeedback(playerReady: Boolean, failed: Boolean, timedOut: Boolean): SitePlayerFeedback = when {
    failed -> SitePlayerFeedback.Failed
    !playerReady && timedOut -> SitePlayerFeedback.Slow
    !playerReady -> SitePlayerFeedback.Loading
    else -> SitePlayerFeedback.None
}
