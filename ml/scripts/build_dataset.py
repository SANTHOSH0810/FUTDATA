"""
Parse cached StatsBomb event files into a shots dataset with model features.
Excludes penalties and penalty-shootout shots (period 5).
"""
import json
import math
from pathlib import Path

import pandas as pd

DATA_DIR = Path(__file__).resolve().parent.parent / "data"
EVENTS_DIR = DATA_DIR / "events"
OUT_PATH = DATA_DIR / "shots.csv"

GOAL_CENTER = (120.0, 40.0)
POST_LEFT = (120.0, 36.0)
POST_RIGHT = (120.0, 44.0)


def distance_to_goal(x, y):
    return math.hypot(GOAL_CENTER[0] - x, GOAL_CENTER[1] - y)


def angle_to_goal(x, y):
    v1 = (POST_LEFT[0] - x, POST_LEFT[1] - y)
    v2 = (POST_RIGHT[0] - x, POST_RIGHT[1] - y)
    dot = v1[0] * v2[0] + v1[1] * v2[1]
    n1 = math.hypot(*v1)
    n2 = math.hypot(*v2)
    if n1 == 0 or n2 == 0:
        return 0.0
    cos_angle = max(-1.0, min(1.0, dot / (n1 * n2)))
    return math.acos(cos_angle)


def extract_shots(events, match_id):
    rows = []
    for e in events:
        if e.get("type", {}).get("name") != "Shot":
            continue
        shot = e.get("shot", {})
        if shot.get("type", {}).get("name") == "Penalty":
            continue
        if e.get("period") == 5:
            continue

        loc = e.get("location")
        if not loc:
            continue
        x, y = loc[0], loc[1]

        body_part = shot.get("body_part", {}).get("name", "Unknown")
        shot_type = shot.get("type", {}).get("name", "Unknown")
        outcome = shot.get("outcome", {}).get("name", "Unknown")

        rows.append(
            {
                "match_id": match_id,
                "shot_id": e.get("id"),
                "x": x,
                "y": y,
                "distance": distance_to_goal(x, y),
                "angle": angle_to_goal(x, y),
                "is_header": 1 if body_part == "Head" else 0,
                "shot_type": shot_type,
                "statsbomb_xg": shot.get("statsbomb_xg"),
                "goal": 1 if outcome == "Goal" else 0,
            }
        )
    return rows


def main():
    all_rows = []
    event_files = sorted(EVENTS_DIR.glob("*.json"))
    print(f"Parsing {len(event_files)} event files...")

    for path in event_files:
        match_id = int(path.stem)
        with open(path, "r", encoding="utf-8") as f:
            events = json.load(f)
        all_rows.extend(extract_shots(events, match_id))

    df = pd.DataFrame(all_rows)
    df = df.dropna(subset=["statsbomb_xg"])
    df.to_csv(OUT_PATH, index=False)

    print(f"Extracted {len(df)} shots from {df['match_id'].nunique()} matches")
    print(f"Goal rate: {df['goal'].mean():.4f}")
    print(f"Shot types: {df['shot_type'].value_counts().to_dict()}")
    print(f"Saved to {OUT_PATH}")


if __name__ == "__main__":
    main()
