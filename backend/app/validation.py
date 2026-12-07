"""Pure validation helpers (no framework). Every external value passes through here before use."""
import math
import re
from datetime import date
from decimal import Decimal, InvalidOperation, ROUND_HALF_UP
from typing import Any

from budget_engine.categories import CATEGORIES
from .errors import ValidationFailed

_EMAIL = re.compile(r"^[A-Za-z0-9._%+\-]{1,64}@[A-Za-z0-9\-]{1,63}(?:\.[A-Za-z0-9\-]{1,63})+$")
_COMMON = {"password", "password1", "password123", "123456789", "1234567890", "qwertyuiop", "iloveyou123",
           "welcome123", "letmein123", "admin12345", "changeme123", "passw0rd123", "spendwise123"}
MAX_MONEY = Decimal("1000000000")


def email(v: Any) -> str:
    if not isinstance(v, str) or len(v) > 254 or not _EMAIL.match(v.strip()):
        raise ValidationFailed("Enter a valid email address.", "email")
    return v.strip().lower()


def password(v: Any, email_value: str = "") -> str:
    if not isinstance(v, str) or not (10 <= len(v) <= 128):
        raise ValidationFailed("Password must be 10 to 128 characters.", "password")
    low = v.lower()
    if low in _COMMON or (email_value and low == email_value.split("@")[0].lower()):
        raise ValidationFailed("That password is too easy to guess.", "password")
    if len(set(v)) < 5:
        raise ValidationFailed("Password needs more variety.", "password")
    return v


def month(v: Any) -> str:
    if not isinstance(v, str) or not re.fullmatch(r"\d{4}-\d{2}", v):
        raise ValidationFailed("Month must look like 2025-06.", "month")
    y, m = int(v[:4]), int(v[5:])
    if not (2000 <= y <= 2100 and 1 <= m <= 12):
        raise ValidationFailed("Month is out of range.", "month")
    return v


def iso_date(v: Any, field="date") -> date:
    if not isinstance(v, str):
        raise ValidationFailed("Invalid date.", field)
    try:
        return date.fromisoformat(v)
    except ValueError:
        raise ValidationFailed("Invalid date.", field)


def money(v: Any, field: str, allow_zero=True) -> Decimal:
    if isinstance(v, bool) or v is None or isinstance(v, (list, dict)):
        raise ValidationFailed("Amount must be a number.", field)
    try:
        d = Decimal(str(v)) if not isinstance(v, Decimal) else v
    except (InvalidOperation, ValueError):
        raise ValidationFailed("Amount must be a number.", field)
    if not d.is_finite():
        raise ValidationFailed("Amount must be a finite number.", field)
    d = d.quantize(Decimal("0.01"), ROUND_HALF_UP)
    if d < 0 or (d == 0 and not allow_zero) or d > MAX_MONEY:
        raise ValidationFailed("Amount is out of range.", field)
    return d


def paise(d: Decimal) -> int:
    return int(d * 100)


def from_paise(p: int) -> Decimal:
    return (Decimal(p) / 100).quantize(Decimal("0.01"))


def category_totals(v: Any) -> dict:
    if not isinstance(v, dict) or len(v) > len(CATEGORIES):
        raise ValidationFailed("Invalid category totals.", "category_totals")
    out = {}
    for k, val in v.items():
        if k not in CATEGORIES:
            raise ValidationFailed("Unknown category.", "category_totals")
        out[k] = money(val, "category_totals")
    return out


def only_keys(d: Any, allowed: set, field="body") -> dict:
    """Reject unexpected keys (mass-assignment / smuggling)."""
    if not isinstance(d, dict):
        raise ValidationFailed("Invalid request body.", field)
    extra = set(d) - allowed
    if extra:
        raise ValidationFailed("Unexpected field in request.", field)
    return d


def boolean(v: Any, field: str) -> bool:
    if not isinstance(v, bool):
        raise ValidationFailed("Must be true or false.", field)
    return v


def question(v: Any) -> str:
    if not isinstance(v, str):
        raise ValidationFailed("Question must be text.", "question")
    v = "".join(c for c in v if c.isprintable()).strip()
    if not (2 <= len(v) <= 300):
        raise ValidationFailed("Question must be 2 to 300 characters.", "question")
    return v


def number_list(v: Any, field: str, max_len: int) -> list:
    if not isinstance(v, list) or len(v) > max_len:
        raise ValidationFailed("Invalid list.", field)
    out = []
    for x in v:
        if isinstance(x, bool) or not isinstance(x, (int, float)) or not math.isfinite(x) or x < 0 or x > 1e9:
            raise ValidationFailed("List values must be non-negative numbers.", field)
        out.append(float(x))
    return out
