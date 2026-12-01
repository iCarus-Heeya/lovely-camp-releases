package com.lovelyreader.video.ranking

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class RankingFeedPolicyTest {
    @Test
    fun `feed URL only accepts the fixed raw GitHub branch`() {
        val approved = approvedRankingFeedUrl(OnlineRankingRepository.DEFAULT_RANKING_FEED_MANIFEST_URL)
        assertEquals("raw.githubusercontent.com", approved.host)
        assertTrue(approved.rawPath.endsWith("/manifest.json"))
        listOf(
            "http://raw.githubusercontent.com/iCarus-Heeya/lovely-camp-releases/ranking-feed/v1/manifest.json",
            "https://evil.example/iCarus-Heeya/lovely-camp-releases/ranking-feed/v1/manifest.json",
            "https://raw.githubusercontent.com/iCarus-Heeya/lovely-camp-releases/ranking-feed/v1/../main/manifest.json",
            "https://raw.githubusercontent.com/iCarus-Heeya/lovely-camp-releases/ranking-feed/v1/manifest.json?token=secret"
        ).forEach { value ->
            assertThrows(IllegalArgumentException::class.java) { approvedRankingFeedUrl(value) }
        }
    }

    @Test
    fun `relative resource stays inside the dedicated feed path`() {
        val resource = approvedRankingFeedResourceUrl(
            OnlineRankingRepository.DEFAULT_RANKING_FEED_MANIFEST_URL,
            "items.ndjson.gz"
        )
        assertEquals("/iCarus-Heeya/lovely-camp-releases/ranking-feed/v1/items.ndjson.gz", resource.rawPath)
        assertThrows(IllegalArgumentException::class.java) {
            approvedRankingFeedResourceUrl(OnlineRankingRepository.DEFAULT_RANKING_FEED_MANIFEST_URL, "../main.apk")
        }
    }

    @Test
    fun `manifest binds version fingerprint and data date`() {
        val raw = """
            {
              "schemaVersion": 1,
              "feedVersion": "2026-12-01.1-0123456789abcdef",
              "generatedAt": "2026-12-01T00:00:00Z",
              "dataAsOf": "2026-11-30T23:00:00Z",
              "expiresAt": "2026-12-02T00:00:00Z",
              "staleUntil": "2026-12-08T00:00:00Z",
              "itemPath": "items.ndjson.gz",
              "itemBytes": 12,
              "itemSha256": "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
              "catalogIndex": {
                "catalogVersion": "2026-12-01.1",
                "itemCount": 1,
                "itemAsset": "items.ndjson.gz",
                "catalogFingerprint": "0123456789abcdef",
                "capabilities": {
                  "schemaVersion": 1,
                  "boards": [{"id":"aggregate","label":"综合评分"}],
                  "mediaTypes": ["MOVIE"], "periods": [], "regions": [], "years": [2025], "genres": [], "languages": []
                },
                "sourceStatuses": [{"sourceId":"imdb","status":"AVAILABLE"}],
                "coverage": {"sourceCount":1,"coveredSourceIds":["imdb"],"complete":true}
              }
            }
        """.trimIndent()
        val parsed = parseRankingFeedManifest(raw, 1_798_200_000_000L).getOrThrow()
        assertEquals("2026-12-01.1-0123456789abcdef", parsed.feedVersion)
        assertEquals("items.ndjson.gz", parsed.itemPath)
        assertEquals(12L, parsed.itemBytes)
        assertEquals(1_798_200_000_000L > parsed.generatedAtMillis, true)
    }

    @Test
    fun `manifest rejects future and oversized data`() {
        val base = """
            {"schemaVersion":1,"feedVersion":"v1","generatedAt":"2026-12-02T00:00:00Z","dataAsOf":"2026-12-02T00:00:00Z","itemPath":"items.ndjson.gz","itemBytes":12,"itemSha256":"0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef","catalogIndex":{"catalogVersion":"v1","itemCount":1,"itemAsset":"items.ndjson.gz","catalogFingerprint":"0123456789abcdef","capabilities":{"schemaVersion":1,"boards":[{"id":"aggregate","label":"综合评分"}],"mediaTypes":["MOVIE"],"periods":[],"regions":[],"years":[2025],"genres":[],"languages":[]},"sourceStatuses":[{"sourceId":"imdb","status":"AVAILABLE"}],"coverage":{"sourceCount":1,"coveredSourceIds":["imdb"],"complete":true}}}
        """.trimIndent()
        val beforeGeneration = Instant.parse("2026-12-01T23:59:59Z").toEpochMilli()
        val afterGeneration = Instant.parse("2026-12-02T00:00:01Z").toEpochMilli()
        assertFalse(parseRankingFeedManifest(base, beforeGeneration).isSuccess)
        assertTrue(parseRankingFeedManifest(base, afterGeneration).isSuccess)
        assertFalse(parseRankingFeedManifest(base.replace("\"itemBytes\":12", "\"itemBytes\":999999999"), afterGeneration).isSuccess)
    }
}
