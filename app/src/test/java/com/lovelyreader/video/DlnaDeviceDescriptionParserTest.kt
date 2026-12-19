package com.lovelyreader.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DlnaDeviceDescriptionParserTest {
    @Test
    fun `discovery asks both renderer and root device targets`() {
        assertEquals(
            listOf(
                "urn:schemas-upnp-org:device:MediaRenderer:1",
                "upnp:rootdevice",
                "ssdp:all"
            ),
            dlnaDiscoverySearchTargets()
        )
    }

    @Test
    fun `extracts a renderer description url from SSDP response`() {
        assertEquals(
            "http://192.168.1.22:49152/description.xml",
            dlnaDescriptionUrlFromSsdp(
                "HTTP/1.1 200 OK\r\nST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n" +
                    "LOCATION: http://192.168.1.22:49152/description.xml\r\n\r\n"
            )
        )
    }

    @Test
    fun `finds AVTransport endpoint and resolves relative control url`() {
        val renderer = parseDlnaRendererDescription(
            descriptionUrl = "http://192.168.1.22:49152/description.xml",
            xml = """
                <root><URLBase>http://192.168.1.22:49152/</URLBase><device>
                <friendlyName>客厅海信电视</friendlyName><UDN>uuid:hisense-1</UDN><serviceList><service>
                <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                <controlURL>/upnp/control/AVTransport</controlURL>
                </service></serviceList></device></root>
            """.trimIndent()
        )

        assertEquals("客厅海信电视", renderer?.friendlyName)
        assertEquals("uuid:hisense-1", renderer?.id)
        assertEquals("http://192.168.1.22:49152/upnp/control/AVTransport", renderer?.avTransportControlUrl)
        assertEquals("urn:schemas-upnp-org:service:AVTransport:1", renderer?.avTransportServiceType)
    }

    @Test
    fun `finds AVTransport inside an embedded renderer device`() {
        val renderer = parseDlnaRendererDescription(
            "http://192.168.1.23/desc.xml",
            """
                <root><device><friendlyName>电视主设备</friendlyName><UDN>uuid:root</UDN><deviceList><device>
                <friendlyName>卧室电视播放器</friendlyName><UDN>uuid:renderer</UDN><serviceList><service>
                <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType><controlURL>control</controlURL>
                </service></serviceList></device></deviceList></device></root>
            """.trimIndent()
        )

        assertEquals("uuid:renderer", renderer?.id)
        assertEquals("卧室电视播放器", renderer?.friendlyName)
        assertEquals("http://192.168.1.23/control", renderer?.avTransportControlUrl)
    }

    @Test
    fun `rejects a device description without AVTransport`() {
        assertNull(
            parseDlnaRendererDescription(
                "http://192.168.1.22/desc.xml",
                "<root><device><friendlyName>Not a player</friendlyName></device></root>"
            )
        )
    }

    @Test
    fun `AVTransport request carries the public media uri without escaping it as markup`() {
        val request = dlnaSetTransportUriRequest(
            "https://media.example.com/episode.m3u8?token=a&part=1"
        )

        assertEquals(true, request.contains("<CurrentURI>https://media.example.com/episode.m3u8?token=a&amp;part=1</CurrentURI>"))
        assertEquals(true, request.contains("<InstanceID>0</InstanceID>"))
    }

    @Test
    fun `SOAP action uses the renderer advertised AVTransport version`() {
        assertEquals(
            "\"urn:schemas-upnp-org:service:AVTransport:2#Play\"",
            dlnaSoapAction("urn:schemas-upnp-org:service:AVTransport:2", "Play")
        )
    }

    @Test
    fun `zero responder diagnostic distinguishes blocked discovery from unsupported devices`() {
        assertEquals(
            "没找到电视。请打开电视的投屏功能，确认手机和电视连着同一个 Wi-Fi，并避开访客网络。",
            dlnaDiscoveryMessage(locationCount = 0, rendererCount = 0)
        )
    }

    @Test
    fun `non renderer diagnostic reports that devices responded`() {
        assertEquals(
            "发现 2 台设备，暂时没有可用的 DLNA 播放服务。",
            dlnaDiscoveryMessage(locationCount = 2, rendererCount = 0)
        )
    }

    @Test
    fun `parses renderer transport state and position`() {
        val status = parseDlnaPlaybackStatus(
            transportInfoXml = """
                <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body>
                  <u:GetTransportInfoResponse xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
                    <CurrentTransportState>PLAYING</CurrentTransportState>
                    <CurrentTransportStatus>ERROR_OCCURRED</CurrentTransportStatus>
                  </u:GetTransportInfoResponse>
                </s:Body></s:Envelope>
            """.trimIndent(),
            positionInfoXml = """
                <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body>
                  <u:GetPositionInfoResponse xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
                    <TrackDuration>00:10:00</TrackDuration>
                    <RelTime>00:02:03.500</RelTime>
                    <TrackURI>https://media.example.com/episode.mp4</TrackURI>
                  </u:GetPositionInfoResponse>
                </s:Body></s:Envelope>
            """.trimIndent()
        )

        assertEquals("PLAYING", status.transportState)
        assertEquals("ERROR_OCCURRED", status.transportStatus)
        assertEquals("https://media.example.com/episode.mp4", status.trackUri)
        assertEquals(123_500L, status.relativePositionMs)
        assertEquals(600_000L, status.trackDurationMs)
    }

    @Test
    fun `natural end requires matching uri prior playing and near duration`() {
        val ended = DlnaPlaybackStatus(
            transportState = "STOPPED",
            trackUri = "https://media.example.com/series/../episode.mp4",
            relativePositionMs = 599_000L,
            trackDurationMs = 600_000L
        )

        assertTrue(isVerifiedDlnaNaturalEnd(ended, "https://media.example.com/episode.mp4", hadPlayingState = true))
        assertFalse(isVerifiedDlnaNaturalEnd(ended, "https://media.example.com/other.mp4", hadPlayingState = true))
        assertFalse(isVerifiedDlnaNaturalEnd(ended, "https://media.example.com/episode.mp4", hadPlayingState = false))
        assertFalse(isVerifiedDlnaNaturalEnd(
            ended.copy(transportStatus = "ERROR_OCCURRED"),
            "https://media.example.com/episode.mp4",
            hadPlayingState = true
        ))
    }

    @Test
    fun `natural end can handle a receiver resetting position after a completed play`() {
        val stoppedWithResetPosition = DlnaPlaybackStatus(
            transportState = "STOPPED",
            trackUri = "https://media.example.com/episode.mp4",
            relativePositionMs = 0L,
            trackDurationMs = 600_000L
        )
        val lastPlayingAtEnd = DlnaPlaybackStatus(
            transportState = "PLAYING",
            trackUri = "https://media.example.com/episode.mp4",
            relativePositionMs = 600_000L,
            trackDurationMs = 600_000L
        )
        val lastPlayingNearEnd = lastPlayingAtEnd.copy(relativePositionMs = 599_000L)

        assertTrue(
            isVerifiedDlnaNaturalEnd(
                stoppedWithResetPosition,
                "https://media.example.com/episode.mp4",
                hadPlayingState = true,
                lastPlayingStatus = lastPlayingAtEnd
            )
        )
        assertFalse(
            isVerifiedDlnaNaturalEnd(
                stoppedWithResetPosition,
                "https://media.example.com/episode.mp4",
                hadPlayingState = true,
                lastPlayingStatus = lastPlayingNearEnd
            )
        )
    }

    @Test
    fun `early stop does not trigger automatic next episode`() {
        assertFalse(
            isVerifiedDlnaNaturalEnd(
                DlnaPlaybackStatus(
                    transportState = "STOPPED",
                    trackUri = "https://media.example.com/episode.mp4",
                    relativePositionMs = 90_000L,
                    trackDurationMs = 600_000L
                ),
                "https://media.example.com/episode.mp4",
                hadPlayingState = true
            )
        )
    }

    @Test
    fun `status and stop requests target AVTransport instance`() {
        assertTrue(dlnaGetTransportInfoRequest().contains("<u:GetTransportInfo"))
        assertTrue(dlnaGetPositionInfoRequest().contains("<u:GetPositionInfo"))
        assertTrue(dlnaStopRequest().contains("<u:Stop"))
        assertTrue(dlnaGetTransportInfoRequest().contains("<InstanceID>0</InstanceID>"))
    }
}
