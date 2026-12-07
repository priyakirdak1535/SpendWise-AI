"""Safe inference facade: every call degrades to a rule/statistics fallback instead of failing."""
from __future__ import annotations

import logging

from .categorizer import ExpenseCategorizer
from .forecast import ForecastResult, forecast_month
from .model_store import ModelIntegrityError, load_model
from .rules import categorize_rules

log = logging.getLogger("spendwise.ml")


class MLService:
    def __init__(self, models_dir=None):
        self.models_dir = models_dir
        self._cat = None
        self._anom = None
        self.degraded = set()

    def _load(self, name):
        try:
            kw = {"models_dir": self.models_dir} if self.models_dir else {}
            return load_model(name, **kw)
        except ModelIntegrityError:
            self.degraded.add(name)
            log.warning("model %s unavailable; using fallback", name)
            return None

    def categorize(self, merchant, amount=None):
        if self._cat is None and "categorizer" not in self.degraded:
            self._cat = self._load("categorizer")
        if self._cat is None:
            return {"category": categorize_rules(merchant), "confidence": None, "source": "rules_fallback"}
        try:
            c, conf, src = self._cat.predict(merchant, amount)
            return {"category": c, "confidence": round(conf, 3), "source": src}
        except Exception:
            return {"category": categorize_rules(merchant), "confidence": None, "source": "rules_fallback"}

    def check_unusual(self, amount, category, hour, dow):
        if self._anom is None and "anomaly" not in self.degraded:
            self._anom = self._load("anomaly")
        if self._anom is None:
            return {"is_unusual": False, "reasons": [], "method": "unavailable",
                    "note": "Unusual-spending model unavailable; no alert raised."}
        try:
            r = self._anom.score(amount, category, hour, dow)
            return {"is_unusual": r.is_unusual, "reasons": r.reasons, "method": r.method,
                    "sufficient_data": r.sufficient_data, "disclaimer": r.disclaimer}
        except ValueError:
            raise
        except Exception:
            return {"is_unusual": False, "reasons": [], "method": "error"}

    @staticmethod
    def forecast(daily_so_far, days_in_month, past_months=()) -> ForecastResult:
        return forecast_month(daily_so_far, days_in_month, past_months)
