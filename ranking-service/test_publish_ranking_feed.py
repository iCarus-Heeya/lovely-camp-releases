import gzip
import hashlib
import json
import tempfile
import unittest
from pathlib import Path

from publish_ranking_feed import build_feed


class PublishRankingFeedTests(unittest.TestCase):
    def test_builds_versioned_gzip_manifest_without_package_only_posters(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source_index = root / "catalog-index.json"
            source_items = root / "items.ndjson"
            output = root / "feed"
            item = {
                "canonicalId": "tvmaze:1",
                "displayTitle": "测试条目",
                "originalTitle": "Test",
                "aliases": [],
                "mediaType": "MOVIE",
                "releaseYear": 2025,
                "countries": ["CN"],
                "genres": ["剧情"],
                "posterUrl": "asset://ranking/posters/imdb_tt0000001.img",
                "summary": "简介",
                "aggregateScore": 7.5,
                "sourceRatings": [{"sourceId": "tvmaze", "value": 7.5, "scaleMax": 10.0, "voteCount": 12}],
                "sourceRanks": [],
                "coverage": {"sourceCount": 1, "coveredSourceIds": ["imdb"], "complete": True},
                "searchTitle": "Test",
                "rankingScore": 7.4,
            }
            source_items.write_text(json.dumps(item, ensure_ascii=False) + "\n", encoding="utf-8")
            index = {
                "catalogVersion": "2026-12-01.1",
                "sourcePolicy": "tvmaze-only",
                "generatedAt": "2026-12-01T00:00:00Z",
                "itemCount": 1,
                "itemAsset": "ranking/items.ndjson",
                "catalogFingerprint": "0000000000000000",
                "methodologyVersion": "test-v1",
                "identityMapVersion": "test-v1",
                "sourceStatuses": [{"sourceId": "tvmaze", "status": "AVAILABLE"}],
                "coverage": {"sourceCount": 1, "coveredSourceIds": ["tvmaze"], "complete": True},
                "metadataCoverage": {"total": 1, "poster": 1},
                "capabilities": {
                    "schemaVersion": 1,
                    "boards": [{"id": "aggregate", "label": "综合评分"}],
                    "mediaTypes": ["MOVIE"],
                    "periods": [], "regions": [], "years": [2025], "genres": [], "languages": [],
                },
            }
            source_index.write_text(json.dumps(index, ensure_ascii=False), encoding="utf-8")

            manifest = build_feed(source_index, source_items, output)

            self.assertTrue((output / "items.ndjson.gz").is_file())
            with gzip.open(output / "items.ndjson.gz", "rt", encoding="utf-8") as rows:
                published = json.loads(rows.readline())
            self.assertIsNone(published["posterUrl"])
            self.assertEqual(0, json.loads((output / "catalog-index.json").read_text(encoding="utf-8"))["metadataCoverage"]["poster"])
            self.assertEqual(manifest["itemBytes"], (output / "items.ndjson.gz").stat().st_size)
            self.assertEqual(
                manifest["itemSha256"],
                hashlib.sha256((output / "items.ndjson.gz").read_bytes()).hexdigest(),
            )
            self.assertIn("dataAsOf", json.loads((output / "manifest.json").read_text(encoding="utf-8")))

    def test_rejects_unapproved_remote_poster_host(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source_index = root / "catalog-index.json"
            source_items = root / "items.ndjson"
            output = root / "feed"
            index = {
                "catalogVersion": "2026-12-01.1", "sourcePolicy": "tvmaze-only", "generatedAt": "2026-12-01T00:00:00Z", "itemCount": 1,
                "itemAsset": "ranking/items.ndjson", "catalogFingerprint": "0000000000000000",
                "capabilities": {"schemaVersion": 1, "boards": [{"id": "aggregate", "label": "综合评分"}], "mediaTypes": ["MOVIE"], "periods": [], "regions": [], "years": [2025], "genres": [], "languages": []},
            }
            item = {"canonicalId": "tvmaze:1", "posterUrl": "https://evil.example/poster.jpg"}
            source_index.write_text(json.dumps(index), encoding="utf-8")
            source_items.write_text(json.dumps(item) + "\n", encoding="utf-8")
            with self.assertRaises(ValueError):
                build_feed(source_index, source_items, output)


if __name__ == "__main__":
    unittest.main()
