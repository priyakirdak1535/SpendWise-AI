"""Deterministic personalised budget recommendations (category caps)."""
from __future__ import annotations

from budget_engine.categories import DISCRETIONARY, ESSENTIAL, FIXED_CATEGORIES


def recommend_caps(avg_monthly_by_category: dict, available_budget: float) -> dict:
    """
    avg_monthly_by_category: average monthly spend per category from the user's own history.
    available_budget: income - fixed expenses - savings (already excludes rent/EMI/bills).
    Fixed categories are excluded from caps. Discretionary categories are trimmed first.
    """
    if available_budget < 0:
        return {"feasible": False, "caps": {}, "notes": ["Fixed expenses plus savings target exceed income."]}
    var = {c: float(v) for c, v in avg_monthly_by_category.items() if c not in FIXED_CATEGORIES and v > 0}
    total = sum(var.values())
    if total <= available_budget:
        return {"feasible": True, "caps": {c: round(v, 2) for c, v in var.items()},
                "notes": [f"Your usual spending (Rs {total:,.0f}) already fits the budget."]}
    ess = {c: v for c, v in var.items() if c in ESSENTIAL}
    disc = {c: v for c, v in var.items() if c not in ESSENTIAL}
    ess_total, disc_total = sum(ess.values()), sum(disc.values())
    if ess_total > available_budget:
        return {"feasible": False, "caps": {c: round(v, 2) for c, v in var.items()},
                "notes": [f"Essentials alone (Rs {ess_total:,.0f}) exceed the budget; consider revisiting income, "
                          "fixed expenses or the savings target."]}
    room = available_budget - ess_total
    scale = room / disc_total if disc_total else 0
    caps = {**{c: round(v, 2) for c, v in ess.items()}, **{c: round(v * scale, 2) for c, v in disc.items()}}
    trimmed = [f"{c}: Rs {var[c]:,.0f} -> Rs {caps[c]:,.0f}" for c in disc if var[c] - caps[c] >= 1]
    return {"feasible": True, "caps": caps,
            "notes": ["Essentials kept at your usual level; discretionary categories trimmed proportionally."] + trimmed}
