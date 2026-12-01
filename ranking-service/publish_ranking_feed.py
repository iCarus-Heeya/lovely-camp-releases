#!/usr/bin/env python3
"""Build the independently hosted Android ranking feed.

The Android app ships a verified offline catalog.  This command turns the
same checked-in catalog into a small manifest plus a deterministic gzip JSONL
asset for a dedicated ``ranking-feed`` branch.  It never reads user data and
does not create a GitHub Release, tag, or APK asset.

The source snapshot remains the authority for ``generatedAt``/``dataAsOf``;
the command does not refresh upstream services implicitly.  Run
``build_catalog.py`` first when a new public-source snapshot is authorized and
reviewed, then publish its output with this command.
"""

from __future__ import annotations

import argparse
import copy
import gzip
import hashlib
import json
from datetime import datetime, timedelta, timezone
from pathlib import Path
from urllib.parse import urlparse


SCHEMA_VERSION = 1
MAX_ITEM_BYTES = 200 * 1024 * 1024
ALLOWED_POSTER_HOSTS = {
    "static.tvmaze.com",
    "upload.wikimedia.org",
    "thumb.wikimedia.org",
    "commons.wikimedia.org",
    "m.media-amazon.com",
}


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    here = Path(__file__).resolve()
    default_assets = here.parents[1] / "app" / "src" / "main" / "assets" / "ranking"
    parser.add_argument("--source-index", type=Path, default=default_assets / "catalog-index.json")
    parser.add_argument("--source-items", type=Path, default=default_assets / "items.ndjson")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument(
        "--source-policy",
        choices=("tvmaze-only",),
        default="tvmaze-only",
        help="Publish only the explicitly licensed TVmaze-rated slice (the safe default).",
    )
    return parser.parse_args()


def read_json(path: Path) -> dict:
    value = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(value, dict):
        raise ValueError(f"{path} must contain a JSON object")
    return value


def parse_instant(value: str, field: str) -> datetime:
    try:
        parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError as error:
        raise ValueError(f"invalid {field}: {value!r}") from error
    if parsed.tzinfo is None:
        raise ValueError(f"{field} must include a timezone")
    return parsed.astimezone(timezone.utc)


def normalize_poster(item: dict) -> None:
    """Remove package-only assets; preserve only approved public image URLs."""

    value = item.get("posterUrl")
    if value is None:
        return
    if not isinstance(value, str):
        item["posterUrl"] = None
        return
    if value.startswith("asset://"):
        item["posterUrl"] = None
        return
    parsed = urlparse(value)
    if parsed.scheme.lower() != "https" or parsed.username or parsed.password or parsed.hostname not in ALLOWED_POSTER_HOSTS:
        raise ValueError(f"unapproved poster host in {item.get('canonicalId')}: {value}")


def normalize_tvmaze_item(item: dict) -> dict | None:
    canonical_id = str(item.get("canonicalId", ""))
    if not canonical_id.startswith("tvmaze:"):
        raise ValueError(
            "tvmaze-only feed requires rows created from a TVmaze-only source; "
            f"refusing mixed row {canonical_id!r}"
        )
    ratings = [
        rating for rating in item.get("sourceRatings", [])
        if isinstance(rating, dict) and rating.get("sourceId") == "tvmaze" and rating.get("value") is not None
    ]
    if not ratings:
        return None
    item["sourceRatings"] = ratings
    item["sourceRanks"] = [
        rank for rank in item.get("sourceRanks", [])
        if isinstance(rank, dict) and rank.get("sourceId") == "tvmaze"
    ]
    item["coverage"] = {"sourceCount": 1, "coveredSourceIds": ["tvmaze"], "complete": True}
    # The cross-source aggregate is not licensed into this feed.  The app's
    # bundled catalog remains the source for its aggregate/IMDb boards.
    item["aggregateScore"] = None
    item["rankingScore"] = ratings[0].get("value")
    return item


def normalize_items(source: Path, output_gzip: Path, source_policy: str) -> tuple[int, str, int, list[dict]]:
    digest = hashlib.sha256()
    count = 0
    poster_count = 0
    published_items: list[dict] = []
    output_gzip.parent.mkdir(parents=True, exist_ok=True)
    with source.open("r", encoding="utf-8", newline="") as input_rows:
        with output_gzip.open("wb") as raw_output:
            # mtime=0 keeps publication output reproducible for the same
            # reviewed source bytes; the manifest still carries dataAsOf.
            with gzip.GzipFile(fileobj=raw_output, mode="wb", filename="", mtime=0) as compressed:
                for line_number, raw in enumerate(input_rows, start=1):
                    if not raw.strip():
                        continue
                    item = json.loads(raw)
                    if not isinstance(item, dict):
                        raise ValueError(f"item row {line_number} is not an object")
                    item = copy.deepcopy(item)
                    if source_policy == "tvmaze-only":
                        item = normalize_tvmaze_item(item)
                        if item is None:
                            continue
                    normalize_poster(item)
                    if item.get("posterUrl"):
                        poster_count += 1
                    encoded = json.dumps(item, ensure_ascii=False, separators=(",", ":")).encode("utf-8") + b"\n"
                    compressed.write(encoded)
                    digest.update(encoded)
                    count += 1
                    published_items.append(item)
    return count, digest.hexdigest(), poster_count, published_items


def build_feed(source_index: Path, source_items: Path, output: Path, source_policy: str = "tvmaze-only") -> dict:
    index = read_json(source_index)
    if source_policy == "tvmaze-only" and index.get("sourcePolicy") != "tvmaze-only":
        raise ValueError(
            "refusing to republish the bundled mixed-source catalog; "
            "run the authorized TVmaze snapshot fetcher first"
        )
    source_count = int(index.get("itemCount", 0))
    if source_count < 1:
        raise ValueError("source catalog has no items")
    generated = parse_instant(str(index.get("generatedAt", "")), "generatedAt")
    item_path = "items.ndjson.gz"
    output.mkdir(parents=True, exist_ok=True)
    item_file = output / item_path
    item_count, digest, poster_count, published_items = normalize_items(source_items, item_file, source_policy)
    if source_policy != "tvmaze-only" and item_count != source_count:
        raise ValueError(f"item count mismatch: index={source_count}, rows={item_count}")
    if item_count < 1:
        raise ValueError("source policy selected no rows")
    if item_file.stat().st_size > MAX_ITEM_BYTES:
        raise ValueError(f"compressed feed exceeds Android limit: {item_file.stat().st_size}")

    feed_index = copy.deepcopy(index)
    feed_index["itemAsset"] = item_path
    feed_index["catalogFingerprint"] = digest[:16]
    feed_index["itemCount"] = item_count
    if source_policy == "tvmaze-only":
        feed_index["catalogVersion"] = f"{index.get('catalogVersion', 'unknown')}-tvmaze"
        feed_index["sourceStatuses"] = [{"sourceId": "tvmaze", "status": "AVAILABLE"}]
        feed_index["coverage"] = {"sourceCount": 1, "coveredSourceIds": ["tvmaze"], "complete": True}
        used_media = {item.get("mediaType") for item in published_items}
        used_regions = {region for item in published_items for region in item.get("countries", [])}
        used_years = {item.get("releaseYear") for item in published_items if item.get("releaseYear")}
        used_genres = {genre for item in published_items for genre in item.get("genres", [])}
        old_capabilities = dict(feed_index.get("capabilities") or {})
        feed_index["capabilities"] = {
            **old_capabilities,
            "boards": [{"id": "source-tvmaze", "label": "剧集评分"}],
            "mediaTypes": [value for value in old_capabilities.get("mediaTypes", []) if value == "ALL" or value in used_media],
            "regions": [option for option in old_capabilities.get("regions", []) if option.get("id") in used_regions],
            "years": sorted(used_years, reverse=True),
            "genres": [option for option in old_capabilities.get("genres", []) if option.get("id") in used_genres],
            "languages": [],
        }
        provenance = dict(feed_index.get("provenance") or {})
        provenance.setdefault("scope", "TVmaze public API metadata and ratings only.")
        provenance["license"] = "https://creativecommons.org/licenses/by-sa/4.0/"
        provenance["sourcePolicy"] = "tvmaze-only"
        feed_index["provenance"] = provenance
    coverage = dict(feed_index.get("metadataCoverage") or {})
    coverage["total"] = item_count
    coverage["poster"] = poster_count
    feed_index["metadataCoverage"] = coverage
    (output / "catalog-index.json").write_text(
        json.dumps(feed_index, ensure_ascii=False, separators=(",", ":")) + "\n",
        encoding="utf-8",
    )

    stale_until = generated + timedelta(days=7)
    manifest = {
        "schemaVersion": SCHEMA_VERSION,
        "feedVersion": f"{feed_index.get('catalogVersion', 'unknown')}-{digest[:16]}",
        "generatedAt": generated.isoformat().replace("+00:00", "Z"),
        "dataAsOf": generated.isoformat().replace("+00:00", "Z"),
        "expiresAt": (generated + timedelta(days=1)).isoformat().replace("+00:00", "Z"),
        "staleUntil": stale_until.isoformat().replace("+00:00", "Z"),
        "itemPath": item_path,
        "itemBytes": item_file.stat().st_size,
        "itemSha256": hashlib.sha256(item_file.read_bytes()).hexdigest(),
        "catalogIndex": feed_index,
        "sourcePolicy": source_policy,
        "attribution": {
            "tvmaze": "https://www.tvmaze.com/api",
            "license": "https://creativecommons.org/licenses/by-sa/4.0/",
            "notice": "TVmaze data adapted into an Android ranking snapshot. Credit TVmaze and retain CC BY-SA on redistribution.",
        },
    }
    (output / "manifest.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    (output / "SHA256SUMS.txt").write_text(
        f"{manifest['itemSha256']}  {item_path}\n"
        f"{hashlib.sha256((output / 'catalog-index.json').read_bytes()).hexdigest()}  catalog-index.json\n"
        f"{hashlib.sha256((output / 'manifest.json').read_bytes()).hexdigest()}  manifest.json\n",
        encoding="utf-8",
    )
    (output / "README.md").write_text(
        "# Lovely Camp ranking feed\n\n"
        "Generated by the ranking feed workflow. "
        "This branch is independent of the Android APK Release channel.\n\n"
        f"Feed version: `{manifest['feedVersion']}`\n"
        f"Data as of: `{manifest['dataAsOf']}`\n\n"
        "Data from [TVmaze](https://www.tvmaze.com/api), adapted under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). "
        "The scope is recorded in `manifest.json`.\n",
        encoding="utf-8",
    )
    return manifest


def main() -> int:
    args = parse_args()
    manifest = build_feed(args.source_index, args.source_items, args.output, args.source_policy)
    print(json.dumps({
        "feedVersion": manifest["feedVersion"],
        "dataAsOf": manifest["dataAsOf"],
        "itemBytes": manifest["itemBytes"],
        "itemSha256": manifest["itemSha256"],
        "output": str(args.output),
    }, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
