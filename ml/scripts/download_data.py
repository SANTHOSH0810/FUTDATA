"""
Download StatsBomb open data (competitions, matches, events) for selected
competitions from the raw GitHub files, caching everything under ml/data/.
"""
import json
import time
from pathlib import Path

import requests

RAW_BASE = "https://raw.githubusercontent.com/statsbomb/open-data/master/data"
DATA_DIR = Path(__file__).resolve().parent.parent / "data"

WANTED_COMPETITIONS = {
    ("FIFA World Cup", "2018"),
    ("FIFA World Cup", "2022"),
    ("UEFA Euro", "2020"),
    ("UEFA Euro", "2024"),
}


def fetch_json(url: str, dest: Path):
    if dest.exists():
        with open(dest, "r", encoding="utf-8") as f:
            return json.load(f)
    resp = requests.get(url, timeout=30)
    resp.raise_for_status()
    data = resp.json()
    dest.parent.mkdir(parents=True, exist_ok=True)
    with open(dest, "w", encoding="utf-8") as f:
        json.dump(data, f)
    return data


def main():
    competitions = fetch_json(
        f"{RAW_BASE}/competitions.json", DATA_DIR / "competitions.json"
    )

    selected = [
        c
        for c in competitions
        if (c["competition_name"], str(c["season_name"])) in WANTED_COMPETITIONS
    ]

    print(f"Found {len(selected)} matching competition/season entries:")
    for c in selected:
        print(f"  - {c['competition_name']} {c['season_name']}")

    total_matches = 0
    for c in selected:
        comp_id = c["competition_id"]
        season_id = c["season_id"]
        matches_path = DATA_DIR / "matches" / str(comp_id) / f"{season_id}.json"
        matches_url = f"{RAW_BASE}/matches/{comp_id}/{season_id}.json"
        matches = fetch_json(matches_url, matches_path)
        print(
            f"{c['competition_name']} {c['season_name']}: {len(matches)} matches"
        )
        total_matches += len(matches)

        for m in matches:
            match_id = m["match_id"]
            events_path = DATA_DIR / "events" / f"{match_id}.json"
            events_url = f"{RAW_BASE}/events/{match_id}.json"
            if not events_path.exists():
                fetch_json(events_url, events_path)
                time.sleep(0.05)  # be polite to the CDN

    print(f"Done. {total_matches} matches cached under {DATA_DIR}")


if __name__ == "__main__":
    main()
