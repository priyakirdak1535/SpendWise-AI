"""
AI recommendation guard.

Principles (spec 3D):
  * all numbers come from verified backend arithmetic (budget_engine), never from the LLM;
  * the LLM (optional) only PHRASES an insight from a facts object that contains aggregates -
    no merchants, no raw transactions, no notification text, no free-form user text;
  * the LLM's reply is validated: any number that is not in the facts => reply rejected and the
    deterministic text is used instead; any provider error/timeout => deterministic text;
  * user questions are answered by a deterministic intent router and are NEVER sent to an LLM.
"""
from __future__ import annotations

import json
import re
from dataclasses import dataclass, field
from datetime import date
from decimal import Decimal, ROUND_HALF_UP
from typing import Dict, Optional, Protocol

from budget_engine.engine import BUDGET_DISCLAIMER, LABEL_AVAILABLE, LABEL_REMAINING, compute_budget_from_totals

MAX_LLM_CHARS = 600
FOOTER = "Based only on transactions the app detected or you entered; this is not your bank balance."
_FORBIDDEN = re.compile(r"bank balance|account balance|actual balance|guarantee|fraud|http|www\.|@", re.I)
_NUM = re.compile(r"\d[\d,]*(?:\.\d+)?")

SYSTEM_PROMPT = (
    "You write one short, neutral spending insight (max 3 sentences) for a personal budgeting app. "
    "Use ONLY the numbers present in the JSON facts, copied exactly. Do not calculate new numbers, "
    "do not use numerals for counts or list numbering, do not mention bank balances, do not give "
    "investment, tax or legal advice, and do not claim certainty. If data_sufficient is false, say "
    "there is not enough data yet. Output plain text only."
)


class LLMProvider(Protocol):
    def complete(self, system: str, user: str, timeout_s: float) -> str: ...


class BedrockProvider:  # pragma: no cover - requires AWS credentials + network; NOT executed in the build sandbox
    def __init__(self, model_id: str, region: str):
        import boto3
        from botocore.config import Config
        self._client = boto3.client("bedrock-runtime", region_name=region,
                                    config=Config(read_timeout=8, connect_timeout=3, retries={"max_attempts": 1}))
        self._model = model_id

    def complete(self, system: str, user: str, timeout_s: float = 8.0) -> str:
        r = self._client.converse(modelId=self._model, system=[{"text": system}],
                                  messages=[{"role": "user", "content": [{"text": user}]}],
                                  inferenceConfig={"maxTokens": 220, "temperature": 0.2})
        return r["output"]["message"]["content"][0]["text"]


def q(x) -> Decimal:
    return Decimal(x).quantize(Decimal("0.01"), ROUND_HALF_UP)


def fmt_money(x) -> str:
    return "₹{:,}".format(int(Decimal(x).quantize(Decimal("1"), ROUND_HALF_UP)))


@dataclass
class Facts:
    month: str
    available: Decimal
    spent: Decimal
    remaining: Decimal
    today_spent: Decimal
    daily_allowance: Decimal
    days_remaining: int
    pct_used: Decimal
    overspent: bool
    top_category: Optional[str]
    top_amount: Optional[Decimal]
    top_share_pct: Optional[Decimal]
    projected_total: Optional[Decimal]
    projected_overshoot: Optional[Decimal]
    required_daily_reduction: Optional[Decimal]
    data_sufficient: bool
    category_totals: Dict[str, Decimal] = field(default_factory=dict)

    def public(self) -> dict:
        """JSON-safe view sent to the LLM: aggregates and whitelisted category names only."""
        def s(v):
            return None if v is None else str(v)
        return {"month": self.month, "available_spending_budget": s(self.available), "spent_so_far": s(self.spent),
                "remaining_budget": s(self.remaining), "spent_today": s(self.today_spent),
                "recommended_daily_allowance": s(self.daily_allowance), "days_remaining": self.days_remaining,
                "percent_of_budget_used": s(self.pct_used), "overspent": self.overspent,
                "top_category": self.top_category, "top_category_amount": s(self.top_amount),
                "top_category_share_percent": s(self.top_share_pct),
                "projected_month_total": s(self.projected_total),
                "projected_overshoot": s(self.projected_overshoot),
                "required_daily_reduction": s(self.required_daily_reduction),
                "data_sufficient": self.data_sufficient}


def compute_facts(*, month: str, as_of: date, income, fixed, savings, total_spent, today_spent,
                  category_totals: dict, days_with_data: int) -> Facts:
    s = compute_budget_from_totals(income=income, fixed_expenses=fixed, savings_target=savings,
                                   total_spent=total_spent, today_spent=today_spent, today=as_of)
    top = max(category_totals.items(), key=lambda kv: kv[1]) if category_totals else None
    share = q(Decimal(top[1]) / Decimal(total_spent) * 100) if (top and Decimal(total_spent) > 0) else None
    return Facts(month=month, available=s.available_budget, spent=s.total_spent, remaining=s.remaining_budget,
                 today_spent=s.today_spent, daily_allowance=s.recommended_daily_allowance,
                 days_remaining=s.days_remaining, pct_used=s.percent_used, overspent=s.overspent,
                 top_category=top[0] if top else None, top_amount=q(top[1]) if top else None,
                 top_share_pct=share, projected_total=s.projected_total,
                 projected_overshoot=s.projected_overshoot, required_daily_reduction=s.required_daily_reduction,
                 data_sufficient=days_with_data >= 5 and Decimal(total_spent) > 0,
                 category_totals={k: q(v) for k, v in category_totals.items()})


def allowed_numbers(f: Facts) -> set:
    vals = []
    for v in (f.available, f.spent, f.remaining, f.today_spent, f.daily_allowance, f.pct_used, f.top_amount,
              f.top_share_pct, f.projected_total, f.projected_overshoot, f.required_daily_reduction):
        if v is not None:
            vals += [Decimal(v), abs(Decimal(v))]
    vals.append(Decimal(f.days_remaining))
    out = set()
    for v in vals:
        for places in ("1", "0.1", "0.01"):
            out.add(v.quantize(Decimal(places), ROUND_HALF_UP))
    return out


def validate_llm_output(text: str, f: Facts) -> bool:
    if not isinstance(text, str):
        return False
    t = text.strip()
    if not t or len(t) > MAX_LLM_CHARS or _FORBIDDEN.search(t):
        return False
    allowed = allowed_numbers(f)
    for m in _NUM.findall(t):
        try:
            n = Decimal(m.replace(",", "").rstrip("."))
        except Exception:
            return False
        if n not in allowed:
            return False
    return True


def deterministic_body(f: Facts) -> str:
    """Insight text WITHOUT the footer. Every number in it comes from verified Facts."""
    if not f.data_sufficient:
        return ("There is not enough spending data yet for a reliable insight. "
                "Keep adding or detecting transactions and check back in a few days.")
    parts = [f"You have used {f.pct_used}% of your {LABEL_AVAILABLE} ({fmt_money(f.spent)} of {fmt_money(f.available)})."]
    if f.overspent:
        parts.append(f"You are {fmt_money(-f.remaining)} over budget for this month.")
    else:
        parts.append(f"{LABEL_REMAINING} is {fmt_money(f.remaining)}, about {fmt_money(f.daily_allowance)} a day "
                     f"for the next {f.days_remaining} days.")
    if f.top_category:
        parts.append(f"Your largest category is {f.top_category} at {fmt_money(f.top_amount)} ({f.top_share_pct}% of spending).")
    if f.projected_overshoot and f.projected_overshoot > 0:
        parts.append(f"At your current pace you may finish about {fmt_money(f.projected_overshoot)} over budget.")
    return " ".join(parts)


def deterministic_insight(f: Facts) -> str:
    return deterministic_body(f) + " " + FOOTER


def generate_insight(f: Facts, provider: Optional[LLMProvider], allow_external: bool):
    """Returns (text, source) where source is 'llm' or 'deterministic' (+reason)."""
    fallback = deterministic_insight(f)
    if not (allow_external and provider is not None and f.data_sufficient):
        return fallback, "deterministic"
    try:
        out = provider.complete(SYSTEM_PROMPT, json.dumps(f.public(), sort_keys=True), 8.0)
    except Exception:
        return fallback, "deterministic_provider_error"
    if validate_llm_output(out, f):
        return out.strip() + " " + FOOTER, "llm"
    return fallback, "deterministic_output_rejected"


def tips(f: Facts) -> list:
    if not f.data_sufficient:
        return ["Not enough data yet to suggest specific savings."]
    out = []
    if f.required_daily_reduction and f.required_daily_reduction > 0 and f.projected_overshoot and f.projected_overshoot > 0:
        out.append(f"To stay within budget, aim to spend about {fmt_money(f.required_daily_reduction)} less per day than your recent pace.")
    if f.top_category and f.top_share_pct is not None and f.top_share_pct >= 35:
        out.append(f"{f.top_category} is {f.top_share_pct}% of your spending - the most effective place to look for savings.")
    if f.overspent:
        out.append("Review recent transactions for one-off purchases, or adjust your savings target for this month.")
    return out or ["Spending looks in line with your budget so far."]


_INTENTS = [
    (re.compile(r"balance", re.I), "balance"),
    (re.compile(r"\b(forecast|project|end of (the )?month|will i|going to)\b", re.I), "forecast"),
    (re.compile(r"\b(save|saving|reduce|cut|tips?|advice|overspend)\b", re.I), "tips"),
    (re.compile(r"\b(top|most|biggest|largest|category|categories)\b", re.I), "top"),
    (re.compile(r"\b(daily|today|per day|a day|allowance)\b", re.I), "daily"),
    (re.compile(r"\b(left|remaining|remain|spent|spend|used|budget)\b", re.I), "remaining"),
]


def answer_question(question: str, f: Facts) -> dict:
    intent = next((name for rx, name in _INTENTS if rx.search(question)), "help")
    if intent == "balance":
        return {"answer": "I can't see your bank balance. I can only show the calculated "
                          f"{LABEL_REMAINING} from your budget and the transactions the app knows about.",
                "intent": intent, "verified": True}
    if not f.data_sufficient and intent not in ("help",):
        return {"answer": "There is not enough data yet to answer that reliably. " + FOOTER, "intent": intent, "verified": True}
    if intent == "remaining":
        a = f"You have spent {fmt_money(f.spent)} of your {fmt_money(f.available)} {LABEL_AVAILABLE}; {LABEL_REMAINING}: {fmt_money(f.remaining)}."
    elif intent == "daily":
        a = (f"Recommended daily allowance is {fmt_money(f.daily_allowance)}. You have spent {fmt_money(f.today_spent)} today "
             f"with {f.days_remaining} days left including today.")
    elif intent == "top":
        a = (f"Your largest category is {f.top_category} at {fmt_money(f.top_amount)} ({f.top_share_pct}% of spending)."
             if f.top_category else "No category data yet.")
    elif intent == "forecast":
        a = (f"At your current pace the month may total about {fmt_money(f.projected_total)} (a heuristic estimate)."
             if f.projected_total is not None else "Not enough days of data for a forecast yet.")
    elif intent == "tips":
        a = " ".join(tips(f))
    else:
        a = ("I can answer questions about your remaining budget, daily allowance, top category, month-end forecast, "
             "and ways to save - using only the verified figures in your budget.")
    return {"answer": a + " " + FOOTER, "intent": intent, "verified": True}
