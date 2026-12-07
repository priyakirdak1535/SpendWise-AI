"""Expense categoriser: keyword rules first (high precision), TF-IDF + logistic regression fallback."""
from __future__ import annotations

import math
import re
from typing import Optional, Tuple

from .rules import rule_category

MAX_MERCHANT_LEN = 60
CONFIDENCE_FLOOR = 0.45


def clean_merchant(m) -> str:
    if m is None or not isinstance(m, str):
        raise ValueError("merchant must be a string")
    m = "".join(ch if ch.isprintable() else " " for ch in m)
    m = re.sub(r"\s+", " ", m).strip()[:MAX_MERCHANT_LEN]
    if not m:
        raise ValueError("merchant is empty")
    return m


class ExpenseCategorizer:
    def __init__(self):
        self.pipeline = None

    def fit(self, merchants, labels):
        from sklearn.feature_extraction.text import TfidfVectorizer
        from sklearn.linear_model import LogisticRegression
        from sklearn.pipeline import Pipeline
        # the vectoriser lives INSIDE the pipeline so it is fitted on training rows only (no leakage)
        self.pipeline = Pipeline([
            ("tfidf", TfidfVectorizer(analyzer="char_wb", ngram_range=(2, 4), lowercase=True, sublinear_tf=True)),
            ("clf", LogisticRegression(max_iter=2000, C=8.0)),
        ])
        self.pipeline.fit([clean_merchant(m) for m in merchants], list(labels))
        return self

    def predict(self, merchant: Optional[str], amount: Optional[float] = None) -> Tuple[str, float, str]:
        """Returns (category, confidence, source) where source in rules|model|fallback."""
        if merchant is None:
            return "Others", 0.0, "fallback"
        try:
            m = clean_merchant(merchant)
        except ValueError:
            return "Others", 0.0, "fallback"
        if amount is not None and (not isinstance(amount, (int, float)) or isinstance(amount, bool)
                                   or not math.isfinite(amount) or amount <= 0):
            return "Others", 0.0, "fallback"
        rule = rule_category(m)
        if rule:
            return rule, 0.95, "rules"
        if self.pipeline is None:
            return "Others", 0.0, "fallback"
        proba = self.pipeline.predict_proba([m])[0]
        i = int(proba.argmax())
        if proba[i] < CONFIDENCE_FLOOR:
            return "Others", float(proba[i]), "fallback"
        return str(self.pipeline.classes_[i]), float(proba[i]), "model"
