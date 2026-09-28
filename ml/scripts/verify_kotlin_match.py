"""
Computes xG for a handful of real StatsBomb shots using the trained
coefficients, to cross-check against the Kotlin XgModel unit test
(app/src/test/java/com/santhosh/futdata/ml/XgModelTest.kt).
"""
import json
import math
from pathlib import Path

from build_dataset import angle_to_goal, distance_to_goal

OUTPUT_DIR = Path(__file__).resolve().parent.parent / "output"

with open(OUTPUT_DIR / "coefficients.json", encoding="utf-8") as f:
    coeffs = json.load(f)

FEATURE_NAMES = coeffs["feature_names"]
COEFS = coeffs["coefficients"]
INTERCEPT = coeffs["intercept"]


def predict(x, y, body_part, shot_type):
    if shot_type == "Penalty":
        return 0.76

    distance = distance_to_goal(x, y)
    angle = angle_to_goal(x, y)
    is_header = 1.0 if body_part == "Head" else 0.0

    z = INTERCEPT
    for name, coef in zip(FEATURE_NAMES, COEFS):
        if name == "distance":
            value = distance
        elif name == "angle":
            value = angle
        elif name == "is_header":
            value = is_header
        else:
            value = 1.0 if shot_type == name.removeprefix("shot_type_") else 0.0
        z += coef * value

    return 1.0 / (1.0 + math.exp(-z))


CASES = [
    ("15946 open-play foot shot (becd7956)", 111.5, 52.9, "Right Foot", "Open Play"),
    ("15946 header (86596ddb)", 109.2, 39.1, "Head", "Open Play"),
    ("15946 free kick (3cd35952)", 96.5, 52.6, "Left Foot", "Free Kick"),
    ("3788742 penalty (922a8677)", 108.1, 40.1, "Right Foot", "Penalty"),
]

if __name__ == "__main__":
    print(f"{'Shot':<38}{'x':>7}{'y':>7}{'body':>12}{'type':>12}{'xG':>12}")
    for desc, x, y, body_part, shot_type in CASES:
        xg = predict(x, y, body_part, shot_type)
        print(f"{desc:<38}{x:>7}{y:>7}{body_part:>12}{shot_type:>12}{xg:>12.6f}")
