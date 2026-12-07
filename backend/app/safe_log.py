"""Logging helpers that redact sensitive values even if a developer logs them by mistake."""
import logging
import re

_PATTERNS = [
    (re.compile(r"eyJ[A-Za-z0-9_\-]{8,}\.[A-Za-z0-9_\-]{8,}\.[A-Za-z0-9_\-]*"), "[JWT]"),
    (re.compile(r"(?i)bearer\s+[A-Za-z0-9._\-]+"), "Bearer [TOKEN]"),
    (re.compile(r"(?i)(password|passwd|secret|api[_-]?key|token|authorization)\s*[=:]\s*\S+"), r"\1=[REDACTED]"),
    (re.compile(r"[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}"), "[EMAIL]"),
    (re.compile(r"(?i)(?:rs\.?|inr|₹)\s*[0-9][0-9,]*(?:\.[0-9]+)?"), "[AMOUNT]"),
    (re.compile(r"\b\d{9,}\b"), "[NUMBER]"),
]


def redact(text: str) -> str:
    for rx, rep in _PATTERNS:
        text = rx.sub(rep, text)
    return text


class RedactingFilter(logging.Filter):
    def filter(self, record: logging.LogRecord) -> bool:
        try:
            record.msg = redact(record.getMessage())
            record.args = ()
        except Exception:
            record.msg, record.args = "[unprintable log record]", ()
        return True


def install(logger_name: str = "spendwise", level=logging.INFO) -> logging.Logger:
    lg = logging.getLogger(logger_name)
    lg.setLevel(level)
    if not any(isinstance(f, RedactingFilter) for f in lg.filters):
        lg.addFilter(RedactingFilter())
    return lg
