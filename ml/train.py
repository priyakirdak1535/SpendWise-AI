"""
Train + evaluate on SYNTHETIC data only.   python -m ml.train

Writes: ml/data/synthetic_transactions.csv, ml/models/*.joblib (+manifest.json), ml/models/metrics.json
Models are not committed as trusted artefacts: retrain on your machine so the pickle matches your
scikit-learn version.
"""
import json
import os

import numpy as np
import pandas as pd

from .anomaly import AnomalyDetector
from .categorizer import ExpenseCategorizer
from .forecast import forecast_month
from .model_store import MODELS_DIR, save_model
from .synth import generate

HERE = os.path.dirname(__file__)


def main(models_dir=MODELS_DIR, data_path=os.path.join(HERE, "data", "synthetic_transactions.csv")):
    from sklearn.metrics import accuracy_score, f1_score
    df = generate()
    os.makedirs(os.path.dirname(data_path), exist_ok=True)
    df.to_csv(data_path, index=False)
    df["timestamp"] = pd.to_datetime(df.timestamp)
    metrics = {"data": "SYNTHETIC SAMPLE DATA ONLY", "rows": int(len(df))}

    deb = df[df.kind == "debit"].copy()
    deb["hour"] = deb.timestamp.dt.hour
    deb["dow"] = deb.timestamp.dt.dayofweek

    # ---- categoriser: temporal split (train Apr-Jul, test Aug-Sep) -> no row-level leakage
    cut = pd.Timestamp("2025-08-01")
    tr, te = deb[deb.timestamp < cut], deb[deb.timestamp >= cut]
    cz = ExpenseCategorizer().fit(tr.merchant, tr.category)
    pred = [cz.predict(m, a)[0] for m, a in zip(te.merchant, te.amount)]
    srcs = [cz.predict(m, a)[2] for m, a in zip(te.merchant, te.amount)]
    metrics["categorizer_temporal_split"] = {
        "share_decided_by_rules": round(srcs.count("rules") / len(srcs), 3),
        "share_decided_by_model": round(srcs.count("model") / len(srcs), 3),
        "share_fallback_others": round(srcs.count("fallback") / len(srcs), 3),
        "accuracy": round(accuracy_score(te.category, pred), 4),
        "macro_f1": round(f1_score(te.category, pred, average="macro"), 4),
        "note": "NOT evidence of real-world accuracy: the keyword rules were written against the same merchant list the synthetic generator uses, and merchants recur between train and test. See the unseen-merchant figure for a harder check."}
    # ---- stricter: hold out whole merchants (model-only path, rules disabled)
    bases = sorted(deb.base_merchant.unique())
    rng = np.random.default_rng(0)
    held = set(rng.choice(bases, size=max(1, len(bases) // 5), replace=False))
    tr2, te2 = deb[~deb.base_merchant.isin(held)], deb[deb.base_merchant.isin(held)]
    cz2 = ExpenseCategorizer().fit(tr2.merchant, tr2.category)
    p2 = cz2.pipeline.predict([m for m in te2.merchant])
    metrics["categorizer_unseen_merchants_model_only"] = {
        "accuracy": round(accuracy_score(te2.category, p2), 4),
        "held_out_merchants": sorted(held),
        "note": "Unseen merchant names are genuinely hard for a name-only model; low-confidence cases fall back to 'Others'."}
    cz_final = ExpenseCategorizer().fit(deb.merchant, deb.category)
    save_model(cz_final, "categorizer", models_dir)

    # ---- anomaly detector: fit on Apr-Jul, evaluate on Aug-Sep with injected anomalies
    det = AnomalyDetector().fit(tr[["amount", "category", "hour", "dow"]])
    flags = []
    for r in te.itertuples():
        flags.append(det.score(float(r.amount), r.category, int(r.hour), int(r.dow)).is_unusual)
    flags = np.array(flags)
    truth = te.is_injected_anomaly.values.astype(bool)
    tp = int((flags & truth).sum())
    metrics["anomaly_detector"] = {
        "test_rows": int(len(te)), "injected": int(truth.sum()), "flagged": int(flags.sum()),
        "precision": round(tp / max(flags.sum(), 1), 3), "recall": round(tp / max(truth.sum(), 1), 3),
        "note": "Evaluated on synthetic injected anomalies only; says nothing about real-world fraud detection."}
    save_model(AnomalyDetector().fit(deb[["amount", "category", "hour", "dow"]]), "anomaly", models_dir)

    # ---- forecast backtest: predict Sep total at day 15 using Apr-Aug history
    # forecast VARIABLE spending only: rent/EMI/bills are lumpy and already handled by the budget formula
    d = df[(df.kind == "debit") & (~df.category.isin(["Rent & EMI", "Bills & Utilities"]))].copy()
    d["month"] = d.timestamp.dt.to_period("M")
    mt = d.groupby("month").amount.sum()
    sep = d[d.month == "2025-09"]
    daily = sep.groupby(sep.timestamp.dt.day).amount.sum().reindex(range(1, 31), fill_value=0)
    f = forecast_month(daily.iloc[:15].tolist(), 30, mt.iloc[:5].tolist())
    actual = float(mt.iloc[5])
    metrics["forecast_backtest_sep_day15"] = {
        "projected": f.projected_total, "low": f.low, "high": f.high, "actual": round(actual, 2),
        "abs_pct_error": round(abs(f.projected_total - actual) / actual * 100, 1)}
    with open(os.path.join(models_dir, "metrics.json"), "w") as fh:
        json.dump(metrics, fh, indent=2)
    print(json.dumps(metrics, indent=2))


if __name__ == "__main__":
    main()
