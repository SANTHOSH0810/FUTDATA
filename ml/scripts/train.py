"""
Train a logistic regression xG model on StatsBomb shot data, split by match,
and benchmark it against StatsBomb's own xG and a naive baseline.
"""
import json
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np
import pandas as pd
from sklearn.calibration import calibration_curve
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import brier_score_loss, log_loss, roc_auc_score
from sklearn.model_selection import GroupShuffleSplit

DATA_DIR = Path(__file__).resolve().parent.parent / "data"
OUT_DIR = Path(__file__).resolve().parent.parent / "output"
OUT_DIR.mkdir(parents=True, exist_ok=True)

RANDOM_STATE = 42


def build_calibration_curve(y_true, y_pred, n_bins=10):
    """Quantile-binned calibration points: mean predicted prob, observed goal
    rate, and shot count per bin, for the Android app to render with Canvas."""
    edges = np.unique(np.quantile(y_pred, np.linspace(0, 1, n_bins + 1)))
    bin_idx = np.clip(np.digitize(y_pred, edges[1:-1], right=True), 0, len(edges) - 2)

    points = []
    for b in range(len(edges) - 1):
        mask = bin_idx == b
        count = int(mask.sum())
        if count == 0:
            continue
        points.append(
            {
                "mean_predicted": float(y_pred[mask].mean()),
                "observed_rate": float(y_true[mask].mean()),
                "count": count,
            }
        )
    return points


def main():
    df = pd.read_csv(DATA_DIR / "shots.csv")

    # One-hot encode shot_type, keep "Open Play" as the reference category.
    shot_type_dummies = pd.get_dummies(
        df["shot_type"], prefix="shot_type", drop_first=False
    )
    if "shot_type_Open Play" in shot_type_dummies.columns:
        shot_type_dummies = shot_type_dummies.drop(columns=["shot_type_Open Play"])

    feature_cols = ["distance", "angle", "is_header"] + list(
        shot_type_dummies.columns
    )
    X = pd.concat([df[["distance", "angle", "is_header"]], shot_type_dummies], axis=1)
    y = df["goal"].values
    groups = df["match_id"].values

    splitter = GroupShuffleSplit(n_splits=1, test_size=0.2, random_state=RANDOM_STATE)
    train_idx, test_idx = next(splitter.split(X, y, groups))

    X_train, X_test = X.iloc[train_idx], X.iloc[test_idx]
    y_train, y_test = y[train_idx], y[test_idx]
    sb_xg_test = df["statsbomb_xg"].values[test_idx]

    print(f"Train shots: {len(X_train)} ({df['match_id'].iloc[train_idx].nunique()} matches)")
    print(f"Test shots:  {len(X_test)} ({df['match_id'].iloc[test_idx].nunique()} matches)")

    model = LogisticRegression(max_iter=1000)
    model.fit(X_train, y_train)

    our_pred = model.predict_proba(X_test)[:, 1]
    naive_rate = y_train.mean()
    naive_pred = np.full_like(our_pred, naive_rate)

    def eval_preds(y_true, y_pred):
        return {
            "log_loss": log_loss(y_true, y_pred, labels=[0, 1]),
            "brier_score": brier_score_loss(y_true, y_pred),
            "roc_auc": roc_auc_score(y_true, y_pred),
        }

    metrics = {
        "our_model": eval_preds(y_test, our_pred),
        "statsbomb_xg": eval_preds(y_test, sb_xg_test),
        "naive_baseline": eval_preds(y_test, naive_pred),
    }

    calibration_curve_points = build_calibration_curve(y_test, our_pred, n_bins=10)

    # --- Comparison table ---
    print("\nComparison on test set:")
    header = f"{'Model':<16}{'LogLoss':>10}{'Brier':>10}{'ROC AUC':>10}"
    print(header)
    print("-" * len(header))
    for name, m in metrics.items():
        print(
            f"{name:<16}{m['log_loss']:>10.4f}{m['brier_score']:>10.4f}{m['roc_auc']:>10.4f}"
        )

    with open(OUT_DIR / "metrics.json", "w", encoding="utf-8") as f:
        json.dump(
            {
                "metrics": metrics,
                "n_train_shots": int(len(X_train)),
                "n_test_shots": int(len(X_test)),
                "n_train_matches": int(df["match_id"].iloc[train_idx].nunique()),
                "n_test_matches": int(df["match_id"].iloc[test_idx].nunique()),
                "naive_baseline_rate": float(naive_rate),
                "calibration_curve": calibration_curve_points,
            },
            f,
            indent=2,
        )

    coefficients = {
        "feature_names": feature_cols,
        "coefficients": model.coef_[0].tolist(),
        "intercept": float(model.intercept_[0]),
    }
    with open(OUT_DIR / "coefficients.json", "w", encoding="utf-8") as f:
        json.dump(coefficients, f, indent=2)

    # --- Calibration plot ---
    fig, ax = plt.subplots(figsize=(6, 6))
    for name, preds in [("Our model", our_pred), ("StatsBomb xG", sb_xg_test)]:
        frac_pos, mean_pred = calibration_curve(y_test, preds, n_bins=10, strategy="quantile")
        ax.plot(mean_pred, frac_pos, marker="o", label=name)
    ax.plot([0, 1], [0, 1], linestyle="--", color="gray", label="Perfectly calibrated")
    ax.set_xlabel("Mean predicted probability")
    ax.set_ylabel("Observed goal rate")
    ax.set_title("Calibration: our model vs. StatsBomb xG")
    ax.legend()
    fig.tight_layout()
    fig.savefig(OUT_DIR / "calibration.png", dpi=150)

    print(f"\nSaved metrics.json, coefficients.json, calibration.png to {OUT_DIR}")


if __name__ == "__main__":
    main()
