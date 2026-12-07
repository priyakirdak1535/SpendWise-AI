"""Monthly expenditure forecast: run-rate blended with history. Heuristic, not a guarantee."""
from __future__ import annotations

import math
from dataclasses import dataclass
from typing import List, Optional

import numpy as np

MIN_DAYS = 5
Z80 = 1.28


@dataclass
class ForecastResult:
    sufficient: bool
    projected_total: Optional[float] = None
    low: Optional[float] = None
    high: Optional[float] = None
    method: str = "none"
    note: str = ""


def _clean(xs):
    out = []
    for x in xs:
        x = float(x)
        if not math.isfinite(x) or x < 0:
            raise ValueError("daily/monthly totals must be finite and >= 0")
        out.append(x)
    return out


def _history_estimate(past_months: List[float]):
    if len(past_months) >= 4:
        from sklearn.linear_model import LinearRegression
        X = np.arange(len(past_months)).reshape(-1, 1)
        est = float(LinearRegression().fit(X, past_months).predict([[len(past_months)]])[0])
        return max(est, 0.0), "trend"
    if past_months:
        return float(np.mean(past_months)), "history_mean"
    return None, None


def forecast_month(daily_totals_so_far, days_in_month: int, past_month_totals=()) -> ForecastResult:
    if not (28 <= days_in_month <= 31):
        raise ValueError("days_in_month must be 28-31")
    daily = _clean(daily_totals_so_far)
    if len(daily) > days_in_month:
        raise ValueError("more daily values than days in the month")
    past = _clean(past_month_totals)
    done = len(daily)
    spent = float(sum(daily))
    hist, hist_kind = _history_estimate(past)

    if done >= days_in_month:
        return ForecastResult(True, spent, spent, spent, "actual", "Month complete.")
    if done < MIN_DAYS:
        if hist is None:
            return ForecastResult(False, note=f"Need at least {MIN_DAYS} days of data (or past months) to forecast.")
        return ForecastResult(True, max(hist, spent), max(hist * 0.8, spent), hist * 1.2, hist_kind,
                              "Early in the month: based on past months only.")
    window = daily[-14:]
    rate = float(np.mean(window))
    run = spent + rate * (days_in_month - done)
    w = done / days_in_month
    est = run if hist is None else w * run + (1 - w) * hist
    sd = float(np.std(window, ddof=1)) if len(window) >= 3 else 0.0
    spread = Z80 * sd * math.sqrt(days_in_month - done)
    method = "run_rate" if hist is None else f"run_rate+{hist_kind}"
    return ForecastResult(True, round(est, 2), round(max(est - spread, spent), 2), round(est + spread, 2), method,
                          "Heuristic range (about 80%); spending can change.")
