#!/usr/bin/env python3
"""Fetch rated shows with upcoming episodes from the TVmaze public schedule."""

from __future__ import annotations

import argparse
import json
from datetime import datetime, timedelta, timezone
from pathlib import Path
from urllib.request import Request, urlopen

from build_catalog import VARIETY_GENRES, clean_text, genre_label, show_year


SCHEDULE_URL = "https://api.tvmaze.com/schedule/full"
SCOPE_DAYS = 30
MAX_RESPONSE_BYTES = 24 * 1024 * 1024


def upcoming_ratings(schedule: list[dict], now: datetime) -> list[dict]:
    first_date = now.date().isoformat()
    last_date = (now.date() + timedelta(days=SCOPE_DAYS)).isoformat()
    rows: dict[int, dict] = {}
    for episode in schedule:
        air_date = episode.get("airdate") or ""
        if not first_date <= air_date <= last_date:
            continue
        show = (episode.get("_embedded") or {}).get("show") or {}
        show_id = show.get("id")
        name = clean_text(show.get("name"))
        value = (show.get("rating") or {}).get("average")
        if type(show_id) is not int or not name or not isinstance(value, (int, float)) or not 0 < value <= 10:
            continue
        genres = set(show.get("genres") or ())
        media_type = "VARIETY" if genres & VARIETY_GENRES or show.get("type") in VARIETY_GENRES else "SERIES"
        rows[show_id] = {
            "canonicalId": f"tvmaze:{show_id}",
            "displayTitle": name,
            "searchTitle": name,
            "aliases": [],
            "mediaType": media_type,
            "releaseYear": show_year(show),
            # Airing network geography does not identify production country.
            "countries": [],
            "genres": sorted({genre_label(genre) for genre in genres}),
            "sourceRatings": [{"sourceId": "tvmaze", "value": value, "scaleMax": 10, "voteCount": None}],
            "sourceRanks": [],
        }
    return [rows[show_id] for show_id in sorted(rows)]


def fetch_schedule() -> list[dict]:
    request = Request(SCHEDULE_URL, headers={
        "Accept": "application/json",
        "User-Agent": "LovelyCampRanking/1 (TVmaze schedule snapshot)",
    })
    with urlopen(request, timeout=45) as response:
        if response.geturl() != SCHEDULE_URL:
            raise ValueError("TVmaze schedule redirected")
        data = response.read(MAX_RESPONSE_BYTES + 1)
    if len(data) > MAX_RESPONSE_BYTES:
        raise ValueError("TVmaze schedule exceeds the size limit")
    schedule = json.loads(data)
    if not isinstance(schedule, list):
        raise ValueError("TVmaze schedule must be a JSON array")
    return schedule


def write_catalog(output: Path, rows: list[dict], now: datetime) -> None:
    if not rows:
        raise ValueError("TVmaze returned no rated shows within the schedule window")
    media_types = sorted({row["mediaType"] for row in rows})
    genres = sorted({genre for row in rows for genre in row["genres"]})
    index = {
        "catalogVersion": now.strftime("%Y-%m-%d.%H%M"),
        "generatedAt": now.isoformat(timespec="seconds").replace("+00:00", "Z"),
        "methodologyVersion": "tvmaze-upcoming-rated-30-days-v1",
        "identityMapVersion": "tvmaze-id-v1",
        "sourcePolicy": "tvmaze-only",
        "itemCount": len(rows),
        "metadataCoverage": {
            "year": sum(row["releaseYear"] is not None for row in rows),
            "genre": sum(bool(row["genres"]) for row in rows),
        },
        "capabilities": {
            "schemaVersion": 1,
            "mediaTypes": ["ALL", *media_types],
            "periods": [{"id": "year", "label": "年度"}],
            "regions": [],
            "genres": [{"id": genre, "label": genre} for genre in genres],
        },
        "provenance": {
            "tvmaze": "https://www.tvmaze.com/api",
            "schedule": SCHEDULE_URL,
            "scope": "Rated TVmaze shows with an episode scheduled in the next 30 days, using UTC calendar dates.",
            "license": "https://creativecommons.org/licenses/by-sa/4.0/",
        },
    }
    output.mkdir(parents=True, exist_ok=True)
    (output / "catalog-index.json").write_text(json.dumps(index, ensure_ascii=False) + "\n", encoding="utf-8")
    with (output / "items.ndjson").open("w", encoding="utf-8", newline="\n") as items:
        for row in rows:
            items.write(json.dumps(row, ensure_ascii=False, separators=(",", ":")) + "\n")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    schedule = fetch_schedule()
    now = datetime.now(timezone.utc)
    rows = upcoming_ratings(schedule, now)
    write_catalog(args.output, rows, now)
    print(f"TVmaze upcoming rated shows: {len(rows)}")


if __name__ == "__main__":
    main()
