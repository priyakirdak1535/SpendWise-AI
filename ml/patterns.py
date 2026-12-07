"""Spending-pattern analysis over a pandas DataFrame (timestamp, merchant, amount, category, kind)."""
import pandas as pd


def analyse(df: pd.DataFrame) -> dict:
    d = df[df["kind"] == "debit"].copy()
    if len(d) < 10:
        return {"sufficient": False, "note": "Need at least 10 debit transactions."}
    d["timestamp"] = pd.to_datetime(d["timestamp"])
    total = float(d.amount.sum())
    weekend = float(d[d.timestamp.dt.dayofweek >= 5].amount.sum())
    late = float(d[d.timestamp.dt.hour.isin([0, 1, 2, 3, 4, 5])].amount.sum())
    by_cat = d.groupby("category").amount.sum().sort_values(ascending=False)
    by_dow = d.groupby(d.timestamp.dt.day_name()).amount.sum()
    months = d.groupby([d.timestamp.dt.to_period("M"), "merchant"]).size().reset_index(name="n")
    rec = months.groupby("merchant").agg(months=("n", "size"), per=("n", "sum"))
    recurring = sorted(m for m, r in rec.iterrows() if r.months >= 3 and r.per / r.months >= 1 and
                       d[d.merchant == m].amount.std() <= 0.15 * d[d.merchant == m].amount.mean() + 1e-9)
    return {
        "sufficient": True,
        "weekend_share_pct": round(100 * weekend / total, 1),
        "late_night_share_pct": round(100 * late / total, 1),
        "top_categories": [(c, round(float(v), 2), round(100 * float(v) / total, 1)) for c, v in by_cat.head(3).items()],
        "peak_day": str(by_dow.idxmax()),
        "recurring_fixed_amount_merchants": recurring,
    }
