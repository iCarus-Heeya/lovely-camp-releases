package com.lovelyreader.video

import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.URI
import javax.xml.parsers.DocumentBuilderFactory

/** A UPnP MediaRenderer that exposes the AVTransport service required for DLNA play control. */
data class DlnaRenderer(
    val id: String,
    val friendlyName: String,
    val avTransportControlUrl: String,
    val avTransportServiceType: String
)

/** Broad SSDP targets cover renderers that do not answer the narrow MediaRenderer query. */
internal fun dlnaDiscoverySearchTargets(): List<String> = listOf(
    "urn:schemas-upnp-org:device:MediaRenderer:1",
    "upnp:rootdevice",
    "ssdp:all"
)

internal fun dlnaDiscoveryMessage(locationCount: Int, rendererCount: Int): String = when {
    rendererCount > 0 -> "已找到 $rendererCount 台可投屏设备"
    locationCount == 0 -> "没找到电视。请打开电视的投屏功能，确认手机和电视连着同一个 Wi-Fi，并避开访客网络。"
    else -> "发现 $locationCount 台设备，暂时没有可用的 DLNA 播放服务。"
}

internal fun dlnaDescriptionUrlFromSsdp(response: String): String? =
    response.lineSequence()
        .firstOrNull { it.substringBefore(':').equals("location", ignoreCase = true) }
        ?.substringAfter(':')
        ?.trim()
        ?.takeIf { runCatching { URI(it).isAbsolute }.getOrDefault(false) }

internal fun parseDlnaRendererDescription(descriptionUrl: String, xml: String): DlnaRenderer? = runCatching {
    val root = parseDlnaXml(xml, namespaceAware = false)
    val base = root.childText("URLBase")?.trim()?.takeIf(String::isNotBlank) ?: descriptionUrl
    root.getElementsByTagName("device").asElementSequence().toList().asReversed()
        .firstNotNullOfOrNull { device -> device.toDlnaRenderer(base) }
}.getOrNull()

private fun Element.childText(name: String): String? =
    getElementsByTagName(name).item(0)?.textContent

private fun Element.directChildText(name: String): String? =
    childNodes.asElementSequence().firstOrNull { it.tagName == name }?.textContent

private fun Element.toDlnaRenderer(base: String): DlnaRenderer? {
    val name = directChildText("friendlyName")?.trim().orEmpty().ifBlank { return null }
    val id = directChildText("UDN")?.trim().orEmpty().ifBlank { return null }
    val service = getElementsByTagName("service").asElementSequence().firstOrNull { candidate ->
        candidate.directChildText("serviceType")?.trim()?.contains(":AVTransport:") == true
    } ?: return null
    val type = service.directChildText("serviceType")?.trim() ?: return null
    val control = service.directChildText("controlURL")?.trim()?.takeIf(String::isNotBlank) ?: return null
    return DlnaRenderer(
        id = id,
        friendlyName = name,
        avTransportControlUrl = URI(base).resolve(control).toString(),
        avTransportServiceType = type
    )
}

private fun org.w3c.dom.NodeList.asElementSequence(): Sequence<Element> = sequence {
    for (index in 0 until length) {
        (item(index) as? Element)?.let { element -> yield(element) }
    }
}

private const val DEFAULT_DLNA_AVTRANSPORT_SERVICE = "urn:schemas-upnp-org:service:AVTransport:1"

internal fun dlnaSetTransportUriRequest(
    mediaUrl: String,
    serviceType: String = DEFAULT_DLNA_AVTRANSPORT_SERVICE
): String = """
    <?xml version="1.0" encoding="utf-8"?>
    <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
      <s:Body>
        <u:SetAVTransportURI xmlns:u="${serviceType.xmlEscape()}">
          <InstanceID>0</InstanceID>
          <CurrentURI>${mediaUrl.xmlEscape()}</CurrentURI>
          <CurrentURIMetaData></CurrentURIMetaData>
        </u:SetAVTransportURI>
      </s:Body>
    </s:Envelope>
""".trimIndent()

/** SOAP body for the AVTransport status used by the sender's completion watcher. */
internal fun dlnaGetTransportInfoRequest(
    serviceType: String = DEFAULT_DLNA_AVTRANSPORT_SERVICE
): String = """
    <?xml version="1.0" encoding="utf-8"?>
    <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
      <s:Body><u:GetTransportInfo xmlns:u="${serviceType.xmlEscape()}">
        <InstanceID>0</InstanceID>
      </u:GetTransportInfo></s:Body>
    </s:Envelope>
""".trimIndent()

/** SOAP body for the AVTransport position used to verify a natural end. */
internal fun dlnaGetPositionInfoRequest(
    serviceType: String = DEFAULT_DLNA_AVTRANSPORT_SERVICE
): String = """
    <?xml version="1.0" encoding="utf-8"?>
    <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
      <s:Body><u:GetPositionInfo xmlns:u="${serviceType.xmlEscape()}">
        <InstanceID>0</InstanceID>
      </u:GetPositionInfo></s:Body>
    </s:Envelope>
""".trimIndent()

internal fun dlnaStopRequest(
    serviceType: String = DEFAULT_DLNA_AVTRANSPORT_SERVICE
): String = """
    <?xml version="1.0" encoding="utf-8"?>
    <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
      <s:Body><u:Stop xmlns:u="${serviceType.xmlEscape()}">
        <InstanceID>0</InstanceID>
      </u:Stop></s:Body>
    </s:Envelope>
""".trimIndent()

internal data class DlnaPlaybackStatus(
    val transportState: String?,
    val trackUri: String?,
    val relativePositionMs: Long?,
    val trackDurationMs: Long?,
    val transportStatus: String? = null
)

/** Parse the small, vendor-independent subset of GetTransportInfo/GetPositionInfo responses. */
internal fun parseDlnaPlaybackStatus(
    transportInfoXml: String,
    positionInfoXml: String
): DlnaPlaybackStatus {
    val transport = runCatching { parseDlnaXml(transportInfoXml) }.getOrNull()
    val position = runCatching { parseDlnaXml(positionInfoXml) }.getOrNull()
    return DlnaPlaybackStatus(
        transportState = transport?.dlnaXmlValue("CurrentTransportState")?.uppercase(),
        trackUri = position?.dlnaXmlValue("TrackURI"),
        relativePositionMs = dlnaClockToMillis(position?.dlnaXmlValue("RelTime")),
        trackDurationMs = dlnaClockToMillis(position?.dlnaXmlValue("TrackDuration")),
        transportStatus = transport?.dlnaXmlValue("CurrentTransportStatus")?.uppercase()
    )
}

internal enum class ReceiverStep { Waiting, Started, Finished, Interrupted }

/** The initial timeout no longer applies after confirmed playback. Stop watching
 * if the device loses its state or switches to someone else's media. */
internal class ReceiverProgress(private val target: String) {
    private var lastPlaying: DlnaPlaybackStatus? = null
    val started get() = lastPlaying != null

    fun observe(status: DlnaPlaybackStatus): ReceiverStep {
        val matches = dlnaMediaUrisMatch(status.trackUri, target)
        return when {
            status.transportStatus == "ERROR_OCCURRED" || status.transportState == null ->
                ReceiverStep.Interrupted
            started && !matches -> ReceiverStep.Interrupted
            status.transportState == "PLAYING" && matches -> {
                val first = !started
                lastPlaying = status
                if (first) ReceiverStep.Started else ReceiverStep.Waiting
            }
            status.transportState == "STOPPED" && started ->
                if (isVerifiedDlnaNaturalEnd(status, target, true, lastPlaying)) ReceiverStep.Finished
                else ReceiverStep.Interrupted
            status.transportState == "NO_MEDIA_PRESENT" || status.transportState == "ERROR_OCCURRED" ->
                ReceiverStep.Interrupted
            else -> ReceiverStep.Waiting
        }
    }
}

/** A receiver has to report the same URI and a near-end position before auto-advance is allowed. */
internal fun isVerifiedDlnaNaturalEnd(
    status: DlnaPlaybackStatus,
    targetUrl: String,
    hadPlayingState: Boolean,
    lastPlayingStatus: DlnaPlaybackStatus? = null
): Boolean {
    if (!hadPlayingState || status.transportState != "STOPPED" || status.transportStatus == "ERROR_OCCURRED") return false
    if (!dlnaMediaUrisMatch(status.trackUri, targetUrl)) return false
    val duration = status.trackDurationMs ?: return false
    val position = status.relativePositionMs ?: return false
    if (duration <= 0L || position < 0L) return false
    val exactPosition = position > 0L && position >= duration - 1_000L
    if (exactPosition) return true

    // A number of televisions reset RelTime to zero as soon as they enter
    // STOPPED. Accept that shape only when the last matching PLAYING sample
    // had already reached the reported duration, which avoids treating a
    // user-initiated stop near the end as an automatic-next signal.
    val last = lastPlayingStatus ?: return false
    val lastDuration = last.trackDurationMs ?: return false
    val lastPosition = last.relativePositionMs ?: return false
    return last.transportState == "PLAYING" &&
        dlnaMediaUrisMatch(last.trackUri, targetUrl) &&
        lastDuration > 0L && lastPosition >= lastDuration
}

internal fun dlnaMediaUrisMatch(first: String?, second: String): Boolean {
    if (first.isNullOrBlank() || second.isBlank()) return false
    val left = runCatching { URI(first.trim()).normalize().toString() }.getOrDefault(first.trim())
    val right = runCatching { URI(second.trim()).normalize().toString() }.getOrDefault(second.trim())
    return left == right
}

private fun parseDlnaXml(xml: String, namespaceAware: Boolean = true): Element {
    // Android's DOM factory does not implement every JAXP feature. Reject DTDs
    // before parsing the already decoded XML so no external entities are loaded.
    require(!xml.contains("<!DOCTYPE"))
    return DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = namespaceAware
    }.newDocumentBuilder().parse(InputSource(StringReader(xml))).documentElement
}

private fun Element.dlnaXmlValue(name: String): String? {
    val nodes = getElementsByTagNameNS("*", name)
    val text = if (nodes.length == 0) getElementsByTagName(name).item(0)?.textContent else nodes.item(0)?.textContent
    return text?.trim()?.takeIf(String::isNotBlank)
}

private fun dlnaClockToMillis(raw: String?): Long? {
    val value = raw?.trim()?.takeIf { it.matches(Regex("\\d{1,3}:\\d{2}:\\d{2}(?:\\.\\d+)?")) } ?: return null
    val pieces = value.split(':')
    val hours = pieces[0].toLongOrNull() ?: return null
    val minutes = pieces[1].toLongOrNull() ?: return null
    val seconds = pieces[2].toDoubleOrNull() ?: return null
    if (minutes !in 0..59 || seconds < 0.0 || seconds >= 60.0) return null
    return ((hours * 3_600L + minutes * 60L) * 1_000L + (seconds * 1_000.0).toLong())
}

internal fun dlnaPlayRequest(
    serviceType: String = DEFAULT_DLNA_AVTRANSPORT_SERVICE
): String = """
    <?xml version="1.0" encoding="utf-8"?>
    <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
      <s:Body><u:Play xmlns:u="${serviceType.xmlEscape()}">
        <InstanceID>0</InstanceID><Speed>1</Speed>
      </u:Play></s:Body>
    </s:Envelope>
""".trimIndent()

internal fun dlnaSoapAction(serviceType: String, action: String): String =
    "\"$serviceType#$action\""

private fun String.xmlEscape(): String =
    replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&apos;")
