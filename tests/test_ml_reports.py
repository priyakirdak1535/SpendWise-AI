import os
import shutil
import tempfile
import unittest

import numpy as np
import pandas as pd

from budget_engine.categories import CATEGORIES
from ml import anomaly, forecast, patterns, recommend
from ml.categorizer import ExpenseCategorizer, clean_merchant
from ml.inference import MLService
from ml.model_store import ModelIntegrityError, load_model, save_model
from ml.rules import categorize_rules
from ml.synth import generate

DF = generate()


class SynthTests(unittest.TestCase):
    def test_is_labelled_sample_data_and_reproducible(self):
        self.assertTrue((DF.origin == "demo").all())
        self.assertTrue(DF.txn_id.str.startswith("SYN-").all())
        self.assertTrue(generate().equals(DF))
        self.assertTrue(set(DF.category) <= set(CATEGORIES))
        self.assertTrue((DF.amount > 0).all())

    def test_contains_no_real_identifiers(self):
        blob = DF.to_csv()
        import re
        self.assertIsNone(re.search(r"\b\d{10}\b", blob))          # no phone-number like values
        self.assertNotIn("@", blob)


class CategorizerTests(unittest.TestCase):
    def setUp(self):
        d = DF[DF.kind == "debit"]
        self.cz = ExpenseCategorizer().fit(d.merchant, d.category)

    def test_rules_and_model(self):
        self.assertEqual(self.cz.predict("SWIGGY*ORDER")[0], "Food & Dining")
        self.assertEqual(self.cz.predict("Uber India")[0], "Transport")
        self.assertEqual(categorize_rules("Unknown Shop"), "Others")

    def test_invalid_input_falls_back_safely(self):
        for bad in [None, "", "   ", "\x00\x01"]:
            self.assertEqual(self.cz.predict(bad)[0], "Others")
        self.assertEqual(self.cz.predict("Swiggy", amount=-5)[0], "Others")
        self.assertEqual(self.cz.predict("Swiggy", amount=float("nan"))[0], "Others")
        with self.assertRaises(ValueError):
            clean_merchant(123)

    def test_unfitted_model_still_works_via_rules(self):
        self.assertEqual(ExpenseCategorizer().predict("Netflix")[0], "Entertainment")
        self.assertEqual(ExpenseCategorizer().predict("zzz")[0], "Others")

    def test_no_train_test_row_overlap_in_temporal_split(self):
        cut = pd.Timestamp("2025-08-01")
        d = DF[DF.kind == "debit"]
        tr, te = d[pd.to_datetime(d.timestamp) < cut], d[pd.to_datetime(d.timestamp) >= cut]
        self.assertFalse(set(tr.txn_id) & set(te.txn_id))


class AnomalyTests(unittest.TestCase):
    def setUp(self):
        d = DF[DF.kind == "debit"].copy()
        d["timestamp"] = pd.to_datetime(d.timestamp)
        d["hour"], d["dow"] = d.timestamp.dt.hour, d.timestamp.dt.dayofweek
        clean = d[d.is_injected_anomaly == 0]
        self.det = anomaly.AnomalyDetector().fit(clean[["amount", "category", "hour", "dow"]])

    def test_huge_amount_flagged_with_reason(self):
        r = self.det.score(25000, "Food & Dining", 13, 2)
        self.assertTrue(r.is_unusual)
        self.assertTrue(r.reasons and "usual" in r.reasons[0])
        self.assertIn("not confirmed fraud", r.disclaimer)

    def test_normal_spend_not_flagged(self):
        self.assertFalse(self.det.score(300, "Food & Dining", 13, 2).is_unusual)

    def test_alerts_always_have_reasons(self):
        for amt in (50, 500, 5000, 50000):
            for h in (3, 13, 21):
                r = self.det.score(amt, "Shopping", h, 5)
                self.assertTrue(not r.is_unusual or r.reasons)

    def test_invalid_input(self):
        for args in [(-1, "Food & Dining", 1, 1), (float("nan"), "Food & Dining", 1, 1), (5, "", 1, 1),
                     (5, "Food & Dining", 30, 1), (True, "Food & Dining", 1, 1)]:
            with self.assertRaises(ValueError):
                self.det.score(*args)

    def test_insufficient_history_refuses_to_fit(self):
        with self.assertRaises(ValueError):
            anomaly.AnomalyDetector().fit(pd.DataFrame({"amount": [1.0] * 5, "category": ["a"] * 5, "hour": [1] * 5, "dow": [1] * 5}))

    def test_stats_fallback_and_daily_spikes(self):
        self.assertTrue(anomaly.stats_only_check(9000, 300).is_unusual)
        self.assertFalse(anomaly.stats_only_check(350, 300).is_unusual)
        days = [500.0] * 20 + [9000.0]
        self.assertEqual([i for i, _ in anomaly.detect_daily_spikes(days)], [20])
        self.assertEqual(anomaly.detect_daily_spikes([500.0] * 5), [])


class ForecastTests(unittest.TestCase):
    def test_run_rate(self):
        r = forecast.forecast_month([500.0] * 10, 30)
        self.assertTrue(r.sufficient)
        self.assertAlmostEqual(r.projected_total, 15000, delta=1)
        self.assertLessEqual(r.low, r.projected_total)
        self.assertGreaterEqual(r.high, r.projected_total)

    def test_insufficient_data(self):
        self.assertFalse(forecast.forecast_month([100.0, 200.0], 30).sufficient)

    def test_early_month_uses_history(self):
        r = forecast.forecast_month([100.0], 30, [10000, 12000])
        self.assertTrue(r.sufficient)
        self.assertEqual(r.method, "history_mean")

    def test_trend_with_enough_history(self):
        r = forecast.forecast_month([300.0] * 10, 30, [8000, 9000, 10000, 11000])
        self.assertIn("trend", r.method)

    def test_complete_month_and_validation(self):
        self.assertEqual(forecast.forecast_month([10.0] * 30, 30).projected_total, 300.0)
        for bad in [([-1.0], 30), ([float("nan")], 30), ([1.0] * 40, 30), ([1.0], 40)]:
            with self.assertRaises(ValueError):
                forecast.forecast_month(*bad)

    def test_never_projects_below_already_spent(self):
        r = forecast.forecast_month([1000.0] * 3 + [0.0] * 11, 30)
        self.assertGreaterEqual(r.low, sum([1000.0] * 3))


class PatternsAndRecommendTests(unittest.TestCase):
    def test_patterns(self):
        p = patterns.analyse(DF)
        self.assertTrue(p["sufficient"])
        self.assertTrue(0 <= p["weekend_share_pct"] <= 100)
        self.assertFalse(patterns.analyse(DF.head(3))["sufficient"])

    def test_caps_fit_budget_and_keep_essentials(self):
        avg = {"Food & Dining": 8000, "Shopping": 6000, "Entertainment": 2000, "Groceries": 5000, "Transport": 2000,
               "Rent & EMI": 20000}
        r = recommend.recommend_caps(avg, 15000)
        self.assertTrue(r["feasible"])
        self.assertLessEqual(sum(r["caps"].values()), 15000 + 0.05)
        self.assertEqual(r["caps"]["Groceries"], 5000)
        self.assertNotIn("Rent & EMI", r["caps"])

    def test_infeasible_cases(self):
        self.assertFalse(recommend.recommend_caps({"Groceries": 9000}, 5000)["feasible"])
        self.assertFalse(recommend.recommend_caps({"Food & Dining": 1}, -10)["feasible"])
        self.assertTrue(recommend.recommend_caps({"Food & Dining": 100}, 5000)["feasible"])


class ModelStoreTests(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.mkdtemp()
        d = DF[DF.kind == "debit"]
        self.cz = ExpenseCategorizer().fit(d.merchant, d.category)
        save_model(self.cz, "categorizer", self.dir)

    def test_roundtrip(self):
        m = load_model("categorizer", self.dir)
        self.assertEqual(m.predict("Uber")[0], "Transport")

    def test_tampered_file_refused(self):
        with open(os.path.join(self.dir, "categorizer.joblib"), "ab") as f:
            f.write(b"tamper")
        with self.assertRaises(ModelIntegrityError):
            load_model("categorizer", self.dir)

    def test_path_traversal_and_missing_refused(self):
        for name in ["../categorizer", "a/b", "..", "CATEGORIZER", "x;y"]:
            with self.assertRaises(ModelIntegrityError):
                load_model(name, self.dir)
        with self.assertRaises(ModelIntegrityError):
            load_model("anomaly", self.dir)

    def test_ml_service_falls_back_when_models_missing(self):
        svc = MLService(models_dir=tempfile.mkdtemp())
        self.assertEqual(svc.categorize("Swiggy")["source"], "rules_fallback")
        self.assertEqual(svc.categorize("Swiggy")["category"], "Food & Dining")
        r = svc.check_unusual(5000, "Transport", 3, 1)
        self.assertFalse(r["is_unusual"])
        self.assertIn("unavailable", r["method"])

    def test_ml_service_uses_model_when_valid(self):
        svc = MLService(models_dir=self.dir)
        self.assertIn(svc.categorize("Uber")["source"], ("rules", "model"))


class ReportTests(unittest.TestCase):
    def test_pdf_generated(self):
        from reports.pdf_report import build_monthly_pdf
        b = build_monthly_pdf("2025-06", 60000, 25000, 10000, 12000, {"Food & Dining": 5000, "Transport": 2000},
                              {"projected_total": 20000, "low": 18000, "high": 22000})
        self.assertTrue(b.startswith(b"%PDF"))
        self.assertGreater(len(b), 1500)
        b2 = build_monthly_pdf("2025-06", 0, 0, 0, 0, {}, None)
        self.assertTrue(b2.startswith(b"%PDF"))


if __name__ == "__main__":
    unittest.main()
