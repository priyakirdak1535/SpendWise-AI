"""
Budget engine - deterministic, Decimal-based, no I/O.

Formulas (spec section 3E):
    available_monthly_budget = income - fixed_expenses - savings_target
    remaining_budget         = available_monthly_budget (+ rollover) - total_spending
    recommended_daily        = remaining_budget / remaining_days_in_period

IMPORTANT: every figure here is a CALCULATED budget. It is never a bank balance
and must never be labelled as one. Labels are exported as constants so UI and
backend use identical wording.

Daily allowance note: the literal formula (remaining / remaining_days) shrinks as
you spend during the day, so "remaining daily budget = allowance - today's spend"
would double count today's spending. We therefore expose BOTH:
  * recommended_daily_allowance  = (remaining + today_spent) / days_remaining
        i.e. the literal formula evaluated at the start of today (stable all day)
  * daily_allowance_live         = remaining / days_remaining  (literal formula)
"""
from __future__ import annotations

import calendar
from dataclasses import dataclass, field
from datetime import date
from decimal import Decimal, ROUND_HALF_UP
from typing import Iterable, Optional

LABEL_AVAILABLE = "Available Spending Budget"
LABEL_REMAINING = "Remaining Budget"
LABEL_DAILY = "Recommended Daily Allowance"
BUDGET_DISCLAIMER = (
    "These figures are calculated from the income, fixed expenses and savings "
    "target you entered and the transactions the app detected or you added. "
    "They are not your bank balance and may miss transactions that produced no "
    "notification."
)

METHODS = ("fixed", "rollover", "forecast")
KINDS = ("debit", "credit", "refund", "reversal")
ORIGINS = ("detected", "manual", "demo")
DEFAULT_ORIGINS = ("detected", "manual")      # demo/sample data is excluded by default

_TWO = Decimal("0.01")
MAX_MONEY = Decimal("1000000000")


def D(x) -> Decimal:
    """Strict conversion to a finite Decimal. Rejects bool/None/NaN/inf."""
    if isinstance(x, bool) or x is None:
        raise TypeError("amount must be numeric")
    if isinstance(x, Decimal):
        d = x
    elif isinstance(x, (int, str)):
        d = Decimal(x)
    elif isinstance(x, float):
        d = Decimal(str(x))
    else:
        raise TypeError("amount must be numeric")
    if not d.is_finite():
        raise ValueError("amount must be finite")
    return d


def money(x) -> Decimal:
    return D(x).quantize(_TWO, ROUND_HALF_UP)


@dataclass(frozen=True)
class SpendTxn:
    amount: Decimal
    kind: str
    day: date
    category: str = "Others"
    origin: str = "detected"
    status: str = "completed"

    def __post_init__(self):
        if self.kind not in KINDS:
            raise ValueError("unknown transaction kind")
        if self.origin not in ORIGINS:
            raise ValueError("unknown origin")
        if D(self.amount) <= 0:
            raise ValueError("amount must be positive")


@dataclass(frozen=True)
class BudgetPeriod:
    start: date
    end: date

    @property
    def days(self) -> int:
        return (self.end - self.start).days + 1


def month_period(year: int, month: int) -> BudgetPeriod:
    last = calendar.monthrange(year, month)[1]
    return BudgetPeriod(date(year, month, 1), date(year, month, last))


def signed_spend(t: SpendTxn) -> Decimal:
    """Contribution of one transaction to *spending*. Credits do not count."""
    if t.status != "completed":
        return Decimal(0)               # failed / pending never count
    if t.kind == "debit":
        return D(t.amount)
    if t.kind in ("refund", "reversal"):
        return -D(t.amount)
    return Decimal(0)


def total_spending(txns: Iterable[SpendTxn], period: BudgetPeriod,
                   include_origins=DEFAULT_ORIGINS) -> Decimal:
    total = Decimal(0)
    for t in txns:
        if t.origin in include_origins and period.start <= t.day <= period.end:
            total += signed_spend(t)
    return money(max(total, Decimal(0)))   # refunds can't push spending below zero


def category_totals(txns: Iterable[SpendTxn], period: BudgetPeriod,
                    include_origins=DEFAULT_ORIGINS) -> dict:
    out: dict = {}
    for t in txns:
        if t.origin in include_origins and period.start <= t.day <= period.end:
            out[t.category] = out.get(t.category, Decimal(0)) + signed_spend(t)
    return {k: money(max(v, Decimal(0))) for k, v in out.items() if v != 0}


def available_monthly_budget(income, fixed_expenses, savings_target) -> Decimal:
    inc, fx, sv = money(income), money(fixed_expenses), money(savings_target)
    if inc < 0 or fx < 0 or sv < 0:
        raise ValueError("income, fixed expenses and savings target must be >= 0")
    for v in (inc, fx, sv):
        if v > MAX_MONEY:
            raise ValueError("value out of range")
    return money(inc - fx - sv)          # may be negative -> flagged by compute_budget


def rollover_amount(prev_available, prev_spent, carry_overspend: bool = True) -> Decimal:
    """Unspent money from the previous month (positive) or overspend (negative)."""
    diff = money(prev_available) - money(prev_spent)
    if diff < 0 and not carry_overspend:
        return Decimal("0.00")
    return money(diff)


@dataclass
class BudgetSummary:
    method: str
    available_budget: Decimal            # LABEL_AVAILABLE (incl. rollover if any)
    base_available_budget: Decimal
    rollover: Decimal
    total_spent: Decimal
    remaining_budget: Decimal            # LABEL_REMAINING
    days_remaining: int
    recommended_daily_allowance: Decimal  # stable through the day
    daily_allowance_live: Decimal        # literal formula
    today_spent: Decimal
    remaining_today: Decimal
    percent_used: Decimal
    projected_total: Optional[Decimal] = None
    projected_overshoot: Optional[Decimal] = None
    required_daily_reduction: Optional[Decimal] = None
    overspent: bool = False
    warnings: list = field(default_factory=list)
    labels: dict = field(default_factory=lambda: {
        "available": LABEL_AVAILABLE, "remaining": LABEL_REMAINING,
        "daily": LABEL_DAILY})
    disclaimer: str = BUDGET_DISCLAIMER


def compute_budget_from_totals(*, income, fixed_expenses, savings_target,
                               total_spent, today_spent, today: date,
                               method: str = "fixed",
                               prev_month_unspent=None,
                               forecast_daily_rate=None) -> BudgetSummary:
    if method not in METHODS:
        raise ValueError("unknown budget method")
    warnings: list = []
    base = available_monthly_budget(income, fixed_expenses, savings_target)
    if base < 0:
        warnings.append("Fixed expenses plus savings target exceed income.")

    rollover = Decimal("0.00")
    if method == "rollover":
        if prev_month_unspent is None:
            warnings.append("No previous-month data; rollover treated as 0.")
        else:
            rollover = money(prev_month_unspent)
    available = money(base + rollover)

    spent = money(total_spent)
    today_sp = money(today_spent)
    if spent < 0 or today_sp < 0:
        raise ValueError("spending cannot be negative")
    if today_sp > spent:
        raise ValueError("today's spending cannot exceed the period total")

    period = month_period(today.year, today.month)
    days_remaining = (period.end - today).days + 1          # includes today (>= 1)
    remaining = money(available - spent)
    overspent = remaining < 0

    live = money(max(remaining, Decimal(0)) / days_remaining)
    start_of_day_remaining = remaining + today_sp
    daily = money(max(start_of_day_remaining, Decimal(0)) / days_remaining)
    remaining_today = money(daily - today_sp)
    pct = (spent / available * 100).quantize(Decimal("0.1"), ROUND_HALF_UP) if available > 0 else Decimal("0.0")

    summary = BudgetSummary(
        method=method, available_budget=available, base_available_budget=base,
        rollover=rollover, total_spent=spent, remaining_budget=remaining,
        days_remaining=days_remaining, recommended_daily_allowance=daily,
        daily_allowance_live=live, today_spent=today_sp,
        remaining_today=remaining_today, percent_used=pct, overspent=overspent,
        warnings=warnings)

    if overspent:
        warnings.append("You have spent more than the available budget for this month.")

    # forecast fields (computed for every method; "forecast" method highlights them)
    completed_days = today.day - 1
    rate = None
    if forecast_daily_rate is not None:
        rate = D(forecast_daily_rate)
    elif completed_days >= 3:
        rate = (spent - today_sp) / completed_days
    if rate is not None and rate >= 0:
        projected = money((spent - today_sp) + rate * (period.days - completed_days))
        summary.projected_total = projected
        summary.projected_overshoot = money(max(projected - available, Decimal(0)))
        if rate > daily and days_remaining > 0:
            summary.required_daily_reduction = money(rate - daily)
    elif method == "forecast":
        warnings.append("Not enough days of data for a forecast yet.")
    return summary


def compute_budget(*, income, fixed_expenses, savings_target, txns: Iterable[SpendTxn],
                   today: date, method: str = "fixed", prev_month_unspent=None,
                   include_origins=DEFAULT_ORIGINS,
                   forecast_daily_rate=None) -> BudgetSummary:
    txns = list(txns)
    period = month_period(today.year, today.month)
    spent = total_spending(txns, period, include_origins)
    today_period = BudgetPeriod(today, today)
    today_spent = min(total_spending(txns, today_period, include_origins), spent)
    return compute_budget_from_totals(
        income=income, fixed_expenses=fixed_expenses, savings_target=savings_target,
        total_spent=spent, today_spent=today_spent, today=today, method=method,
        prev_month_unspent=prev_month_unspent, forecast_daily_rate=forecast_daily_rate)
