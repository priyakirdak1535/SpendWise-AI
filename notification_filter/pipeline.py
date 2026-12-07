"""Notification pipeline: monitoring switch -> parse -> dedupe -> categorise -> store."""
from dataclasses import dataclass
from enum import Enum
from typing import Callable, Optional

from budget_engine.categories import NON_SPEND_CATEGORY
from ml.rules import categorize_rules
from .parser import Reason, parse_notification


class Status(str, Enum):
    SAVED = "saved"
    IGNORED = "ignored"
    DUPLICATE = "duplicate"
    MONITORING_OFF = "monitoring_disabled"


@dataclass
class MonitoringSettings:
    """Monitoring is OFF until the user explicitly enables it after the consent screen."""
    enabled: bool = False
    consent_given: bool = False

    def enable(self, consent_given: bool) -> None:
        if not consent_given:
            raise PermissionError("explicit consent required before monitoring can start")
        self.consent_given = True
        self.enabled = True

    def disable(self) -> None:
        self.enabled = False


@dataclass(frozen=True)
class PipelineResult:
    status: Status
    reason: Reason = Reason.OK


def process_notification(settings: MonitoringSettings, store, package: str, title: Optional[str],
                         text: Optional[str], post_time_ms: int, now_ms: int,
                         categorizer: Callable[[Optional[str]], str] = categorize_rules) -> PipelineResult:
    if not (settings.enabled and settings.consent_given):
        return PipelineResult(Status.MONITORING_OFF)          # text is never read
    res = parse_notification(package, title, text, post_time_ms, now_ms=now_ms)
    if not res.ok:
        return PipelineResult(Status.IGNORED, res.reason)
    t = res.txn
    if store.is_duplicate(t):
        return PipelineResult(Status.DUPLICATE)
    category = categorizer(t.merchant) if t.kind == "debit" else (
        NON_SPEND_CATEGORY if t.kind == "credit" else categorizer(t.merchant))
    store.insert(t, category, "detected", now_ms)
    return PipelineResult(Status.SAVED)
