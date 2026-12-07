"""
Unusual-spending detection with human-readable reasons.

An alert is only raised when at least one statistical REASON can be stated, so every
alert is explainable. IsolationForest contributes a score but cannot raise an alert alone.
These alerts mean "unusual compared with your own history" - NOT confirmed fraud.
"""
from __future__ import annotations

import math
from dataclasses import dataclass, field
from typing import List

import numpy as np

DISCLAIMER = ("Flagged because it differs from your usual pattern. This is not confirmed fraud - "
              "check it against your own records.")
MIN_HISTORY = 30
MIN_CATEGORY_HISTORY = 8
Z_THRESHOLD = 3.5
MAD_FLOOR = 0.2


@dataclass
class AnomalyResult:
    is_unusual: bool
    reasons: List[str] = field(default_factory=list)
    score: float = 0.0
    sufficient_data: bool = True
    method: str = "stats+isolation_forest"
    disclaimer: str = DISCLAIMER


def _check(amount, category, hour, dow):
    if not isinstance(amount, (int, float)) or isinstance(amount, bool) or not math.isfinite(amount) or amount <= 0:
        raise ValueError("invalid amount")
    if not isinstance(category, str) or not category:
        raise ValueError("invalid category")
    if not (0 <= int(hour) <= 23) or not (0 <= int(dow) <= 6):
        raise ValueError("invalid hour/day")


class AnomalyDetector:
    def __init__(self):
        self.stats = {}
        self.global_stats = None
        self.iforest = None
        self.cats = []

    @staticmethod
    def _robust(logs):
        med = float(np.median(logs))
        mad = float(np.median(np.abs(logs - med)))
        return med, max(mad, MAD_FLOOR)

    def fit(self, df):
        """df columns: amount, category, hour, dow (debits only). Fit on history only."""
        from sklearn.ensemble import IsolationForest
        d = df[(df.amount > 0) & np.isfinite(df.amount)].copy()
        if len(d) < MIN_HISTORY:
            raise ValueError("not enough history to fit")
        d["la"] = np.log(d.amount.astype(float))
        self.global_stats = self._robust(d.la.values)
        for cat, g in d.groupby("category"):
            if len(g) >= MIN_CATEGORY_HISTORY:
                hist = np.bincount(g.hour.astype(int), minlength=24) / len(g)
                self.stats[cat] = (*self._robust(g.la.values), hist, len(g))
        self.cats = sorted(d.category.unique())
        X = self._features(d.amount.values, d.category.values, d.hour.values, d.dow.values)
        self.iforest = IsolationForest(n_estimators=100, contamination=0.02, random_state=7).fit(X)
        return self

    def _z(self, amount, category):
        med, mad = (self.stats[category][:2] if category in self.stats else self.global_stats)
        return 0.6745 * (math.log(amount) - med) / mad, math.exp(med)

    def _features(self, amounts, cats, hours, dows):
        rows = []
        for a, c, h, w in zip(amounts, cats, hours, dows):
            z, _ = self._z(float(a), c)
            rows.append([z, math.sin(2 * math.pi * h / 24), math.cos(2 * math.pi * h / 24),
                         math.sin(2 * math.pi * w / 7), math.cos(2 * math.pi * w / 7)])
        return np.array(rows)

    def score(self, amount, category, hour, dow) -> AnomalyResult:
        _check(amount, category, hour, dow)
        if self.global_stats is None:
            return AnomalyResult(False, sufficient_data=False, method="none")
        reasons = []
        z, typical = self._z(float(amount), category)
        if z > Z_THRESHOLD:
            reasons.append(f"Amount Rs {amount:,.0f} is about {amount / typical:.1f}x your usual "
                           f"{category} spend (typical about Rs {typical:,.0f}).")
        st = self.stats.get(category)
        if st is not None and st[3] >= 20 and int(hour) <= 5 and st[2][int(hour)] < 0.02:
            reasons.append(f"{int(hour):02d}:00 is a time you rarely spend on {category}.")
        iso = 0.0
        if self.iforest is not None:
            X = self._features([amount], [category], [hour], [dow])
            iso = float(-self.iforest.score_samples(X)[0])
            iso_flag = bool(self.iforest.predict(X)[0] == -1)
        else:
            iso_flag = False
        unusual = bool(reasons) and (z > Z_THRESHOLD or iso_flag)
        return AnomalyResult(unusual, reasons if unusual else [], round(iso, 4),
                             sufficient_data=category in self.stats)


def stats_only_check(amount, typical, spread_mad=0.35, category="spending"):
    """Fallback used when the model file cannot be loaded."""
    if not isinstance(amount, (int, float)) or not math.isfinite(amount) or amount <= 0 or typical <= 0:
        raise ValueError("invalid input")
    z = 0.6745 * (math.log(amount) - math.log(typical)) / max(spread_mad, MAD_FLOOR)
    if z > Z_THRESHOLD:
        return AnomalyResult(True, [f"Amount Rs {amount:,.0f} is about {amount / typical:.1f}x your usual {category} spend."],
                             method="stats_only")
    return AnomalyResult(False, method="stats_only")


def detect_daily_spikes(daily_totals, z_threshold=3.5):
    """Indices of days whose total is far above the robust norm. Returns list of (index, reason)."""
    a = np.array([float(x) for x in daily_totals if math.isfinite(float(x)) and x >= 0])
    if len(a) < 14:
        return []
    med = float(np.median(a))
    mad = max(float(np.median(np.abs(a - med))), 1.0)
    out = []
    for i, v in enumerate(a):
        z = 0.6745 * (v - med) / mad
        if z > z_threshold and v > 1.5 * med:
            out.append((i, f"Day total Rs {v:,.0f} is about {v / max(med, 1):.1f}x your typical day (about Rs {med:,.0f})."))
    return out
