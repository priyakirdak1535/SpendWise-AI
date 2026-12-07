"""
Framework-independent application service. ALL authentication, authorisation, consent and
validation decisions live here so they can be unit-tested without a web server.

Authorisation model: every method that touches user data takes an AuthContext produced by
`authenticate()` from a verified token. User ids are NEVER read from request bodies/paths, so
one user cannot address another user's rows (no IDOR surface). Repo queries are additionally
scoped by user_id.
"""
from __future__ import annotations

import calendar
import json
import logging
import uuid
from dataclasses import dataclass
from datetime import date
from decimal import Decimal
from typing import Optional

from budget_engine.engine import METHODS, compute_budget_from_totals
from . import ai_guard, security, validation as V
from .config import Settings
from .errors import AuthError, ConsentRequired, Forbidden, NotFound, RateLimited, ValidationFailed
from .ratelimit import LoginThrottle
from .repo import Repo
from .safe_log import install

log = install("spendwise")


@dataclass(frozen=True)
class AuthContext:
    user_id: str


class Service:
    def __init__(self, settings: Settings, repo: Optional[Repo] = None, ml=None, llm=None,
                 throttle: Optional[LoginThrottle] = None):
        self.s = settings
        self.repo = repo or Repo(settings.db_path, settings.migrations_dir)
        self.ml = ml
        self.llm = llm
        self.throttle = throttle or LoginThrottle()

    # ------------------------------------------------------------------ accounts
    def register(self, body: dict) -> dict:
        b = V.only_keys(body, {"email", "password"})
        email = V.email(b.get("email"))
        pw = V.password(b.get("password"), email)
        uid = uuid.uuid4().hex
        self.repo.create_user(uid, email, security.hash_password(pw))
        return {"user_id": uid}

    def login(self, body: dict, client_key: str = "-") -> dict:
        b = V.only_keys(body, {"email", "password"})
        email = V.email(b.get("email"))
        pw = b.get("password")
        if not isinstance(pw, str) or not (1 <= len(pw) <= 128):
            raise ValidationFailed("Invalid credentials format.", "password")
        key = f"{email}|{client_key}"
        if self.throttle.blocked(key):
            raise RateLimited("Too many failed sign-in attempts. Try again later.")
        row = self.repo.user_by_email(email)
        if row is None:
            security.dummy_verify(pw)                 # same cost whether or not the account exists
            ok = False
        else:
            ok = security.verify_password(pw, row["pw_hash"])
        if not ok:
            self.throttle.record_failure(key)
            raise AuthError("Incorrect email or password.")    # identical message for both cases
        self.throttle.reset(key)
        token = security.create_token(row["id"], row["token_version"], self.s.jwt_secret, self.s.jwt_ttl_minutes)
        return {"access_token": token, "token_type": "bearer", "expires_in": self.s.jwt_ttl_minutes * 60}

    def authenticate(self, token: str) -> AuthContext:
        claims = security.decode_token(token, self.s.jwt_secret)
        row = self.repo.user_by_id(claims["sub"])
        if row is None or row["token_version"] != claims["ver"]:
            raise AuthError("Invalid or expired session.")
        return AuthContext(row["id"])

    def logout(self, ctx: AuthContext) -> dict:
        self.repo.bump_token_version(ctx.user_id)         # revokes every outstanding token
        return {"logged_out": True}

    # ------------------------------------------------------------------ consent
    def get_consents(self, ctx):
        r = self.repo.user_by_id(ctx.user_id)
        return {"sync": bool(r["consent_sync"]), "ai_backend": bool(r["consent_ai_backend"]),
                "ai_external": bool(r["consent_ai_external"]), "updated_at": r["consent_updated_at"],
                "explanations": CONSENT_TEXT}

    def set_consents(self, ctx, body):
        b = V.only_keys(body, {"sync", "ai_backend", "ai_external"})
        sync = V.boolean(b.get("sync"), "sync")
        ai_b = V.boolean(b.get("ai_backend"), "ai_backend")
        ai_e = V.boolean(b.get("ai_external"), "ai_external")
        self.repo.set_consents(ctx.user_id, sync, ai_b, ai_e)
        return self.get_consents(ctx)

    def _require(self, ctx, flag: str):
        r = self.repo.user_by_id(ctx.user_id)
        if r is None:
            raise AuthError("Invalid or expired session.")
        if not r[flag]:
            raise ConsentRequired()
        return r

    # ------------------------------------------------------------------ budget profile
    def put_profile(self, ctx, body):
        b = V.only_keys(body, {"monthly_income", "fixed_expenses", "savings_target", "method"})
        inc, fx, sv = (V.money(b.get(k), k) for k in ("monthly_income", "fixed_expenses", "savings_target"))
        method = b.get("method", "fixed")
        if method not in METHODS:
            raise ValidationFailed("Unknown budget method.", "method")
        self.repo.upsert_profile(ctx.user_id, V.paise(inc), V.paise(fx), V.paise(sv), method)
        return self.get_profile(ctx)

    def get_profile(self, ctx):
        p = self.repo.get_profile(ctx.user_id)
        if p is None:
            raise NotFound("No budget profile yet.")
        return {"monthly_income": str(V.from_paise(p["monthly_income_paise"])),
                "fixed_expenses": str(V.from_paise(p["fixed_expenses_paise"])),
                "savings_target": str(V.from_paise(p["savings_target_paise"])), "method": p["method"]}

    # ------------------------------------------------------------------ synced aggregates
    def put_summary(self, ctx, month, body):
        self._require(ctx, "consent_sync")
        month = V.month(month)
        b = V.only_keys(body, {"total_spent", "category_totals", "txn_count"})
        total = V.money(b.get("total_spent"), "total_spent")
        cats = V.category_totals(b.get("category_totals", {}))
        count = b.get("txn_count", 0)
        if isinstance(count, bool) or not isinstance(count, int) or not (0 <= count <= 100000):
            raise ValidationFailed("Invalid transaction count.", "txn_count")
        if sum(cats.values(), Decimal(0)) > total + Decimal("1.00"):
            raise ValidationFailed("Category totals exceed the total.", "category_totals")
        self.repo.upsert_summary(ctx.user_id, month, V.paise(total), {k: V.paise(v) for k, v in cats.items()}, count)
        return self.get_summary(ctx, month)

    def get_summary(self, ctx, month):
        month = V.month(month)
        r = self.repo.get_summary(ctx.user_id, month)
        if r is None:
            raise NotFound("No summary for that month.")
        return self._summary_dict(r)

    def list_summaries(self, ctx):
        return [self._summary_dict(r) for r in self.repo.list_summaries(ctx.user_id)]

    @staticmethod
    def _summary_dict(r):
        return {"month": r["month"], "total_spent": str(V.from_paise(r["total_spent_paise"])),
                "category_totals": {k: str(V.from_paise(v)) for k, v in json.loads(r["category_totals_json"]).items()},
                "txn_count": r["txn_count"]}

    # ------------------------------------------------------------------ AI / analytics
    def _facts_from_body(self, body) -> ai_guard.Facts:
        b = V.only_keys(body, {"month", "as_of", "income", "fixed_expenses", "savings_target", "total_spent",
                               "today_spent", "category_totals", "days_with_data"})
        month = V.month(b.get("month"))
        as_of = V.iso_date(b.get("as_of"), "as_of")
        if as_of.strftime("%Y-%m") != month:
            raise ValidationFailed("as_of must fall inside month.", "as_of")
        dwd = b.get("days_with_data")
        if isinstance(dwd, bool) or not isinstance(dwd, int) or not (0 <= dwd <= 31):
            raise ValidationFailed("Invalid days_with_data.", "days_with_data")
        cats = V.category_totals(b.get("category_totals", {}))
        total = V.money(b.get("total_spent"), "total_spent")
        today = V.money(b.get("today_spent"), "today_spent")
        if today > total:
            raise ValidationFailed("today_spent cannot exceed total_spent.", "today_spent")
        if sum(cats.values(), Decimal(0)) > total + Decimal("1.00"):
            raise ValidationFailed("Category totals exceed the total.", "category_totals")
        return ai_guard.compute_facts(
            month=month, as_of=as_of, income=V.money(b.get("income"), "income"),
            fixed=V.money(b.get("fixed_expenses"), "fixed_expenses"),
            savings=V.money(b.get("savings_target"), "savings_target"),
            total_spent=total, today_spent=today, category_totals=cats, days_with_data=dwd)

    def insight(self, ctx, body):
        row = self._require(ctx, "consent_ai_backend")
        facts = self._facts_from_body(body)
        text, source = ai_guard.generate_insight(facts, self.llm, allow_external=bool(row["consent_ai_external"]))
        return {"insight": text, "source": source, "facts": facts.public(), "tips": ai_guard.tips(facts),
                "external_ai_used": source == "llm", "disclaimer": "Recommendations use only the data you provided."}

    def ask(self, ctx, body):
        self._require(ctx, "consent_ai_backend")
        b = dict(body) if isinstance(body, dict) else body
        qtext = V.question(b.pop("question", None) if isinstance(b, dict) else None)
        facts = self._facts_from_body(b)
        return {**ai_guard.answer_question(qtext, facts), "external_ai_used": False}   # questions never go to an LLM

    def forecast(self, ctx, body):
        self._require(ctx, "consent_ai_backend")
        b = V.only_keys(body, {"daily_totals", "days_in_month", "past_month_totals"})
        dim = b.get("days_in_month")
        if isinstance(dim, bool) or not isinstance(dim, int) or not (28 <= dim <= 31):
            raise ValidationFailed("days_in_month must be 28-31.", "days_in_month")
        daily = V.number_list(b.get("daily_totals"), "daily_totals", 31)
        past = V.number_list(b.get("past_month_totals", []), "past_month_totals", 24)
        from ml.forecast import forecast_month
        try:
            r = forecast_month(daily, dim, past)
        except ValueError:
            raise ValidationFailed("Invalid forecast input.")
        return {"sufficient": r.sufficient, "projected_total": r.projected_total, "low": r.low, "high": r.high,
                "method": r.method, "note": r.note}

    def check_unusual(self, ctx, body):
        self._require(ctx, "consent_ai_backend")
        b = V.only_keys(body, {"amount", "category", "hour", "weekday"})
        amount = V.money(b.get("amount"), "amount", allow_zero=False)
        cat = b.get("category")
        from budget_engine.categories import CATEGORIES
        if cat not in CATEGORIES:
            raise ValidationFailed("Unknown category.", "category")
        hour, wd = b.get("hour"), b.get("weekday")
        for name, v, hi in (("hour", hour, 23), ("weekday", wd, 6)):
            if isinstance(v, bool) or not isinstance(v, int) or not (0 <= v <= hi):
                raise ValidationFailed("Out of range.", name)
        if self.ml is None:
            return {"is_unusual": False, "reasons": [], "method": "unavailable",
                    "note": "Unusual-spending check unavailable; no alert raised."}
        return self.ml.check_unusual(float(amount), cat, hour, wd)

    # ------------------------------------------------------------------ reports
    def monthly_pdf(self, ctx, month) -> bytes:
        self._require(ctx, "consent_sync")
        month = V.month(month)
        prof = self.repo.get_profile(ctx.user_id)
        summ = self.repo.get_summary(ctx.user_id, month)
        if prof is None or summ is None:
            raise NotFound("Set a budget profile and sync this month first.")
        from reports.pdf_report import build_monthly_pdf
        cats = {k: V.from_paise(v) for k, v in json.loads(summ["category_totals_json"]).items()}
        return build_monthly_pdf(month, V.from_paise(prof["monthly_income_paise"]), V.from_paise(prof["fixed_expenses_paise"]),
                                 V.from_paise(prof["savings_target_paise"]), V.from_paise(summ["total_spent_paise"]), cats)

    # ------------------------------------------------------------------ deletion
    def delete_account(self, ctx, body):
        b = V.only_keys(body, {"password"})
        row = self.repo.user_by_id(ctx.user_id)
        pw = b.get("password")
        if row is None:
            raise AuthError("Invalid or expired session.")
        if not isinstance(pw, str) or not security.verify_password(pw, row["pw_hash"]):
            raise Forbidden("Password confirmation failed.")
        counts = self.repo.delete_user_everything(ctx.user_id)      # deleting the user row also kills every token
        notice = ("All server-side records for your account were deleted. Data stored on your phone is separate - "
                  "use 'Delete my data' in the app to erase it.")
        if self.s.backup_retention_days:
            notice += f" Encrypted server backups may persist for up to {self.s.backup_retention_days} days."
        return {"deleted": True, "rows_deleted": counts, "notice": notice}


CONSENT_TEXT = {
    "sync": "Store monthly totals and category totals (no merchants, no individual transactions) on our server.",
    "ai_backend": "Send aggregated figures to our server to compute insights, forecasts and unusual-spending checks.",
    "ai_external": "Allow our server to forward aggregated figures (never raw transactions or merchants) to an external "
                   "AI provider to phrase insights. Requires the previous option.",
}
