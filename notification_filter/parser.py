"""
Notification parser / filter - REFERENCE IMPLEMENTATION (Python).

The Android Kotlin code in android/ mirrors this logic and must pass the same
test vectors (tests/test_parser.py). Design rules (spec section 3A):
  * allow-list of package IDs; nothing else is even read
  * OTP / PIN / password / login / auth messages are rejected
  * failed, pending and declined payments are rejected
  * ambiguous or incomplete notifications are rejected, never guessed
  * raw notification text is NEVER returned or stored - only minimal fields
  * balance figures are stripped so they cannot be mistaken for amounts

Package IDs below are best-known public IDs. They are CONFIGURABLE and MUST be
verified on a real device (apps rename packages). Treat as unverified.
"""
from __future__ import annotations

import hashlib
import re
import unicodedata
from dataclasses import dataclass
from decimal import Decimal, InvalidOperation
from enum import Enum
from typing import Optional

SUPPORTED_PACKAGES = {
    # UPI & Payment Apps
    "com.google.android.apps.nbu.paisa.user": "Google Pay",
    "com.phonepe.app": "PhonePe",
    "net.one97.paytm": "Paytm",
    "in.org.npci.upiapp": "BHIM",
    "com.dreamplug.androidapp": "CRED",
    "in.amazon.mShop.android.shopping": "Amazon Pay",
    "money.super.payments": "super.money",
    "com.naviapp": "Navi",
    "com.fampay.in": "FamPay",
    # Major Indian Bank Apps
    "com.snapwork.hdfc": "HDFC Bank",
    "com.sbi.lotusintouch": "SBI YONO",
    "com.csam.icici.bank.imobile": "ICICI iMobile",
    "com.axis.mobile": "Axis Mobile",
    "com.msf.kbank.mobile": "Kotak Bank",
    "com.bankofbaroda.mconnect": "Bank of Baroda",
    "com.idfcfirstbank.optimus": "IDFC First Bank",
    "com.canarabank.mobility": "Canara ai1",
    "com.Version1": "PNB One",
    # System SMS / Messages Apps
    "com.google.android.apps.messaging": "Messages (Google)",
    "com.samsung.android.messaging": "Messages (Samsung)",
    "com.android.mms": "Messages",
    "com.android.messaging": "Messaging",
    "com.oneplus.mms": "Messages (OnePlus)",
    "com.oplus.mms": "Messages (ColorOS)",
}

MIN_AMOUNT = Decimal("0.01")
MAX_AMOUNT = Decimal("10000000")      # Rs 1 crore sanity cap
MAX_TEXT = 1000
MAX_MERCHANT = 40
MAX_FUTURE_MS = 24 * 3600 * 1000


class Reason(str, Enum):
    OK = "ok"
    UNSUPPORTED_PACKAGE = "unsupported_package"
    EMPTY = "empty"
    SENSITIVE = "sensitive_message"
    FAILED_OR_PENDING = "failed_or_pending"
    NO_AMOUNT = "no_amount"
    INVALID_AMOUNT = "invalid_amount"
    AMBIGUOUS_AMOUNT = "ambiguous_amount"
    NOT_TRANSACTION = "not_a_transaction"
    AMBIGUOUS_TYPE = "ambiguous_type"
    BAD_TIME = "invalid_time"


@dataclass(frozen=True)
class ParsedTxn:
    amount: Decimal
    kind: str                    # debit | credit | refund | reversal
    merchant: Optional[str]
    timestamp_ms: int
    source_pkg: str
    ref_hash: Optional[str]      # SHA-256 of the transaction reference (never the reference itself)

    def __repr__(self) -> str:   # keep financial data out of accidental logs
        return "ParsedTxn(<redacted>)"


@dataclass(frozen=True)
class ParseResult:
    reason: Reason
    txn: Optional[ParsedTxn] = None

    @property
    def ok(self) -> bool:
        return self.reason is Reason.OK


# ---------------------------------------------------------------- regexes
_AMT = r"(?:\brs\.?|\binr\b|₹)\s*"
_NUM = r"([0-9]{1,3}(?:,[0-9]{2,3})+|[0-9]+)(?:\.([0-9]{1,2}))?"
_AMOUNT_RE = re.compile(_AMT + _NUM, re.I)
_CONTEXT_AMOUNT_RE = re.compile(
    r"\b(?:debited|credited|paid|sent|spent)\s+(?:by|for|of)?\s*([0-9]{1,3}(?:,[0-9]{2,3})+|[0-9]+)(?:\.([0-9]{1,2}))?\b",
    re.I,
)
_BALANCE_RE = re.compile(
    r"\b(?:avl\.?\s*|available\s*|ledger\s*|closing\s*|total\s*)?(?:bal(?:ance)?)\b\.?\s*(?:is|of|:|-)?\s*"
    r"(?:rs\.?\s*|inr\s*|₹\s*)?[0-9][0-9,]*(?:\.[0-9]+)?", re.I)
_LIMIT_RE = re.compile(r"\b(?:avl|available)\.?\s*(?:credit\s*)?limit\b\.?\s*(?:is|of|:|-)?\s*"
                       r"(?:rs\.?\s*|inr\s*|₹\s*)?[0-9][0-9,]*(?:\.[0-9]+)?", re.I)

_ALWAYS_SENSITIVE = re.compile(
    r"\b(log\s?in|logged\s?in|sign\s?in|password|passcode|cvv|cvc|mpin|upi\s?pin|pin|"
    r"authenticat\w*|net\s?banking\s+(?:id|user))\b", re.I)
_OTP_WORDS = re.compile(r"\b(otp|one[\s-]?time|verification\s+code|security\s+code|auth\w*\s+code|"
                        r"verify|passkey)\b", re.I)
_MASKED_ACCT = re.compile(r"(?:[xX*]{1,}\s*\d{3,6}|(?:a/c|acct|account|card)\D{0,12}\d{3,6})", re.I)
_DATE_LIKE = re.compile(r"\d{1,4}[-/.]\d{1,2}[-/.]\d{1,4}|\d{1,2}:\d{2}(?::\d{2})?")
_CODE_LIKE = re.compile(r"(?<![\d.,])\d{4,8}(?![\d.,]*\d)")

_FAILED = re.compile(
    r"\b(fail(?:ed|ure)?|declined|unsuccessful|not\s+(?:successful|processed|completed)|could\s?n[o']?t|"
    r"unable\s+to|insufficient|pending|in\s+process|processing|rejected|timed\s?out|expired|"
    r"will\s+be\s+(?:refunded|reversed|credited\s+back)|reversal\s+initiated|awaiting)\b", re.I)
_PROMO = re.compile(r"\b(offer|win|coupon|voucher|use\s+code|apply\s+code|flat\s+\d+|% off|click|"
                    r"http|www\.|download|limited\s+time)\b", re.I)

# a promo-looking message is only accepted if it also contains a concrete transaction phrase
_TXN_ANCHOR = re.compile(
    r"\b(debited|credited|transferred|withdrawn|(?:paid|sent|spent)\s+(?:(?:rs\.?|inr|₹)\s*[0-9,.]+(?:\s+|$)|[A-Za-z0-9 &'.]{2,30}\s+(?:rs\.?|inr|₹)|(?:[A-Za-z0-9 &'.]{0,30}\s+)?(?:to|at|via)\b))\b",
    re.I,
)

_REFUND = re.compile(r"\brefund(?:ed)?\b", re.I)
_REVERSAL = re.compile(r"\brevers(?:ed|al)\b", re.I)
_DEBITED = re.compile(r"\b(?:debited|debit\s+of)\b", re.I)
_STRONG_DEBIT = re.compile(r"\b(paid|sent|spent|purchase[d]?|withdrawn|deducted|charged|transferred(?:\s+to)?|trf\s+to|payment\s+(?:of|to)|money\s+transfer)\b", re.I)
_STRONG_CREDIT = re.compile(r"\b(credited|received|deposited)\b", re.I)
_CREDITED_TO_BENEFICIARY = re.compile(r"\bcredited\s+to\s+(?:vpa\s+|a/c|acct|account|beneficiary|[A-Za-z0-9@._-]+)", re.I)

_TERM = (r"(?=\s+(?:on|via|using|from|through|ref|refno|upi|utr|txn|transaction|vpa|a/c|acct|avl|with|for|at|"
         r"is|has|was|dated|towards|successful|completed)\b|[.,;(]|\s*$)")
_M = r"(?P<m>[A-Za-z0-9@&'*\-_/ ]{2,60}?)"
_AMT_OPT = r"(?:(?:rs\.?|inr|₹)\s*[0-9,]+(?:\.[0-9]+)?\s+)?"
_MERCH_DEBIT = [
    re.compile(r"\b(?:paid|sent|transferred|trf|payment)\s+" + _AMT_OPT + r"to\s+(?:vpa\s+)?" + _M + _TERM, re.I),
    re.compile(r"\b(?:paid|sent)\s+(?P<m>[A-Za-z][A-Za-z0-9 &'.]{1,40}?)\s+(?:rs\.?|inr|₹)\s*[0-9,]", re.I),
    re.compile(r"\b(?:spent|purchase[d]?|transaction|txn)\b.*?\bat\s+" + _M + _TERM, re.I),
    re.compile(r"\bcredited\s+to\s+(?:vpa\s+)?" + _M + _TERM, re.I),
    re.compile(r"\bdebited\b.*?\b(?:to|trf\s+to)\s+(?:vpa\s+)?" + _M + _TERM, re.I),
]
_MERCH_CREDIT = [
    re.compile(r"\b(?:from|by)\s+(?:vpa\s+)?" + _M + _TERM, re.I),
]
_BAD_MERCHANT = re.compile(r"^(your|my|the|a|an)?\s*(a/c|acct|account|bank|card|wallet|upi)\b", re.I)
_REF_RE = re.compile(
    r"(?:upi\s*ref(?:erence)?(?:\s*(?:no|id|number))?|ref(?:erence)?(?:\s*(?:no|id|number))?|"
    r"txn\s*(?:id|no)?|transaction\s*(?:id|no)|utr(?:\s*no)?)\s*[:.#\-]?\s*(?:is\s*)?([A-Za-z0-9]{8,22})", re.I)


def _normalise(s: Optional[str]) -> str:
    s = unicodedata.normalize("NFKC", s or "")
    s = "".join(ch if (ch.isprintable() or ch in "\n\t") else " " for ch in s)
    return re.sub(r"\s+", " ", s).strip()[:MAX_TEXT]


def contains_sensitive(text: str) -> bool:
    """True when the message looks like OTP / PIN / password / login traffic."""
    if _ALWAYS_SENSITIVE.search(text):
        return True
    if _OTP_WORDS.search(text):
        scrub = _AMOUNT_RE.sub(" ", text)
        scrub = _DATE_LIKE.sub(" ", scrub)
        scrub = _MASKED_ACCT.sub(" ", scrub)
        if _CODE_LIKE.search(scrub):
            return True
    return False


def _clean_merchant(raw: str) -> Optional[str]:
    m = re.sub(r"[^\w &'.@*\-/]", "", raw).strip(" .-*/@")
    m = re.sub(r"\s+", " ", m)[:MAX_MERCHANT].strip()
    if len(m) < 2 or _BAD_MERCHANT.match(m):
        return None
    if re.search(r"\d{6,}", m):
        return "UPI ID (hidden)"          # phone-number style handles are personal data
    if "@" in m:
        handle = m.split("@")[0].strip()
        return handle if len(handle) >= 2 else None
    return m


def _extract_merchant(text: str, kind: str) -> Optional[str]:
    patterns = _MERCH_CREDIT if kind in ("credit", "refund", "reversal") else _MERCH_DEBIT
    for rx in patterns:
        m = rx.search(text)
        if m:
            cleaned = _clean_merchant(m.group("m"))
            if cleaned:
                return cleaned
    return None


def _decide_kind(text: str) -> Optional[str]:
    if _REFUND.search(text):
        return "refund"
    if _REVERSAL.search(text):
        return "reversal"
    if _DEBITED.search(text):
        return "debit"
    d = bool(_STRONG_DEBIT.search(text))
    has_received = bool(re.search(r"\b(?:received|deposited)\b", text, re.I))
    c = bool(_STRONG_CREDIT.search(text)) and not (d and not has_received and _CREDITED_TO_BENEFICIARY.search(text))
    if d and c:
        return "ambiguous"
    if d:
        return "debit"
    if c:
        return "credit"
    return None


def parse_notification(package: str, title: Optional[str], text: Optional[str],
                       post_time_ms: int, now_ms: Optional[int] = None,
                       allowed: Optional[dict] = None) -> ParseResult:
    allowed = SUPPORTED_PACKAGES if allowed is None else allowed
    if package not in allowed:                   # step 1: never even read other apps' text
        return ParseResult(Reason.UNSUPPORTED_PACKAGE)

    body = _normalise(f"{title or ''} {text or ''}")
    if not body:
        return ParseResult(Reason.EMPTY)
    if contains_sensitive(body):
        return ParseResult(Reason.SENSITIVE)
    if _FAILED.search(body):
        return ParseResult(Reason.FAILED_OR_PENDING)

    if not isinstance(post_time_ms, int) or isinstance(post_time_ms, bool) or post_time_ms <= 0:
        return ParseResult(Reason.BAD_TIME)
    if now_ms is not None and post_time_ms > now_ms + MAX_FUTURE_MS:
        return ParseResult(Reason.BAD_TIME)

    stripped = _LIMIT_RE.sub(" ", _BALANCE_RE.sub(" ", body))
    matches = _AMOUNT_RE.findall(stripped)
    if not matches:
        matches = _CONTEXT_AMOUNT_RE.findall(stripped)
    if not matches:
        return ParseResult(Reason.NO_AMOUNT)
    values = set()
    for whole, frac in matches:
        try:
            values.add(Decimal(whole.replace(",", "") + ("." + frac if frac else "")).quantize(Decimal("0.01")))
        except InvalidOperation:
            return ParseResult(Reason.INVALID_AMOUNT)
    if len(values) > 1:
        return ParseResult(Reason.AMBIGUOUS_AMOUNT)
    amount = values.pop()
    if amount < MIN_AMOUNT or amount > MAX_AMOUNT:
        return ParseResult(Reason.INVALID_AMOUNT)

    kind = _decide_kind(stripped)
    if kind is None:
        return ParseResult(Reason.NOT_TRANSACTION)
    if kind == "ambiguous":
        return ParseResult(Reason.AMBIGUOUS_TYPE)
    if _PROMO.search(stripped) and not _TXN_ANCHOR.search(stripped):
        return ParseResult(Reason.NOT_TRANSACTION)

    merchant = _extract_merchant(stripped, kind)
    ref = _REF_RE.search(stripped)
    ref_hash = None
    if ref and re.search(r"\d", ref.group(1)):
        ref_hash = hashlib.sha256(("ref|" + ref.group(1).upper()).encode()).hexdigest()

    return ParseResult(Reason.OK, ParsedTxn(
        amount=amount.quantize(Decimal("0.01")), kind=kind, merchant=merchant,
        timestamp_ms=post_time_ms, source_pkg=package, ref_hash=ref_hash))
