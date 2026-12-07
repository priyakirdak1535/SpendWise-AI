import unittest
from datetime import date
from decimal import Decimal as Dm

from budget_engine import engine as E


def tx(amount, day, kind="debit", origin="detected", cat="Others", status="completed"):
    return E.SpendTxn(Dm(str(amount)), kind, day, cat, origin, status)


class BudgetTests(unittest.TestCase):
    def test_available_budget_formula(self):
        self.assertEqual(E.available_monthly_budget(60000, 25000, 10000), Dm("25000.00"))

    def test_negative_inputs_rejected(self):
        for bad in [(-1, 0, 0), (100, -1, 0), (100, 0, -5)]:
            with self.assertRaises(ValueError):
                E.available_monthly_budget(*bad)

    def test_rejects_nan_bool_none(self):
        for bad in [float("nan"), float("inf"), True, None, "abc"]:
            with self.assertRaises((ValueError, TypeError, Exception)):
                E.available_monthly_budget(bad, 0, 0)

    def test_remaining_and_daily(self):
        today = date(2025, 6, 11)                       # 30-day month -> 20 days left incl. today
        txns = [tx(3000, date(2025, 6, 2)), tx(1000, today)]
        s = E.compute_budget(income=60000, fixed_expenses=25000, savings_target=10000,
                             txns=txns, today=today)
        self.assertEqual(s.available_budget, Dm("25000.00"))
        self.assertEqual(s.total_spent, Dm("4000.00"))
        self.assertEqual(s.remaining_budget, Dm("21000.00"))
        self.assertEqual(s.days_remaining, 20)
        self.assertEqual(s.daily_allowance_live, Dm("1050.00"))          # 21000/20
        self.assertEqual(s.recommended_daily_allowance, Dm("1100.00"))   # (21000+1000)/20
        self.assertEqual(s.remaining_today, Dm("100.00"))                # 1100 - 1000

    def test_allowance_stable_during_day(self):
        today = date(2025, 6, 11)
        base = [tx(3000, date(2025, 6, 2))]
        a = E.compute_budget(income=60000, fixed_expenses=25000, savings_target=10000,
                             txns=base, today=today)
        b = E.compute_budget(income=60000, fixed_expenses=25000, savings_target=10000,
                             txns=base + [tx(400, today)], today=today)
        self.assertEqual(a.recommended_daily_allowance, b.recommended_daily_allowance)
        self.assertEqual(b.remaining_today, a.recommended_daily_allowance - Dm("400"))

    def test_last_day_of_month_divides_by_one(self):
        s = E.compute_budget(income=30000, fixed_expenses=0, savings_target=0, txns=[],
                             today=date(2025, 2, 28))
        self.assertEqual(s.days_remaining, 1)

    def test_leap_year_february(self):
        s = E.compute_budget(income=30000, fixed_expenses=0, savings_target=0, txns=[],
                             today=date(2024, 2, 1))
        self.assertEqual(s.days_remaining, 29)

    def test_overspent_flag_and_zero_allowance(self):
        s = E.compute_budget(income=20000, fixed_expenses=10000, savings_target=5000,
                             txns=[tx(7000, date(2025, 6, 3))], today=date(2025, 6, 10))
        self.assertTrue(s.overspent)
        self.assertEqual(s.remaining_budget, Dm("-2000.00"))
        self.assertEqual(s.recommended_daily_allowance, Dm("0.00"))
        self.assertTrue(any("more than" in w for w in s.warnings))

    def test_fixed_plus_savings_exceed_income_warns(self):
        s = E.compute_budget(income=10000, fixed_expenses=9000, savings_target=3000, txns=[],
                             today=date(2025, 6, 1))
        self.assertTrue(any("exceed income" in w for w in s.warnings))

    def test_refund_and_reversal_reduce_spending(self):
        d = date(2025, 6, 5)
        s = E.compute_budget(income=50000, fixed_expenses=0, savings_target=0, today=d,
                             txns=[tx(1000, d), tx(300, d, "refund"), tx(200, d, "reversal")])
        self.assertEqual(s.total_spent, Dm("500.00"))

    def test_refund_cannot_make_spending_negative(self):
        d = date(2025, 6, 5)
        s = E.compute_budget(income=50000, fixed_expenses=0, savings_target=0, today=d,
                             txns=[tx(900, d, "refund")])
        self.assertEqual(s.total_spent, Dm("0.00"))

    def test_credits_and_failed_do_not_count(self):
        d = date(2025, 6, 5)
        s = E.compute_budget(income=50000, fixed_expenses=0, savings_target=0, today=d,
                             txns=[tx(5000, d, "credit"), tx(700, d, status="failed"), tx(100, d)])
        self.assertEqual(s.total_spent, Dm("100.00"))

    def test_demo_data_excluded_by_default(self):
        d = date(2025, 6, 5)
        txns = [tx(1000, d, origin="demo"), tx(200, d, origin="manual"), tx(300, d)]
        s = E.compute_budget(income=50000, fixed_expenses=0, savings_target=0, today=d, txns=txns)
        self.assertEqual(s.total_spent, Dm("500.00"))
        s2 = E.compute_budget(income=50000, fixed_expenses=0, savings_target=0, today=d, txns=txns,
                              include_origins=("demo",))
        self.assertEqual(s2.total_spent, Dm("1000.00"))

    def test_other_month_ignored(self):
        s = E.compute_budget(income=50000, fixed_expenses=0, savings_target=0,
                             today=date(2025, 6, 5), txns=[tx(999, date(2025, 5, 31))])
        self.assertEqual(s.total_spent, Dm("0.00"))

    def test_rollover_method(self):
        prev = E.rollover_amount(25000, 20000)           # 5000 unspent
        s = E.compute_budget(income=60000, fixed_expenses=25000, savings_target=10000, txns=[],
                             today=date(2025, 6, 1), method="rollover", prev_month_unspent=prev)
        self.assertEqual(s.available_budget, Dm("30000.00"))
        self.assertEqual(E.rollover_amount(25000, 27000, carry_overspend=True), Dm("-2000.00"))
        self.assertEqual(E.rollover_amount(25000, 27000, carry_overspend=False), Dm("0.00"))

    def test_forecast_method(self):
        today = date(2025, 6, 11)                        # 10 completed days
        txns = [tx(500, date(2025, 6, d)) for d in range(1, 11)]   # 500/day
        s = E.compute_budget(income=40000, fixed_expenses=10000, savings_target=10000, txns=txns,
                             today=today, method="forecast")        # available 20000
        self.assertEqual(s.projected_total, Dm("15000.00"))         # 500 * 30
        self.assertEqual(s.projected_overshoot, Dm("0.00"))
        txns2 = [tx(1000, date(2025, 6, d)) for d in range(1, 11)]
        s2 = E.compute_budget(income=40000, fixed_expenses=10000, savings_target=10000, txns=txns2,
                              today=today, method="forecast")
        self.assertEqual(s2.projected_total, Dm("30000.00"))
        self.assertEqual(s2.projected_overshoot, Dm("10000.00"))
        self.assertGreater(s2.required_daily_reduction, 0)

    def test_forecast_insufficient_data(self):
        s = E.compute_budget(income=40000, fixed_expenses=0, savings_target=0, txns=[],
                             today=date(2025, 6, 2), method="forecast")
        self.assertIsNone(s.projected_total)
        self.assertTrue(any("forecast" in w for w in s.warnings))

    def test_labels_never_say_bank_balance(self):
        s = E.compute_budget(income=1000, fixed_expenses=0, savings_target=0, txns=[],
                             today=date(2025, 6, 1))
        blob = " ".join(list(s.labels.values())).lower()
        self.assertNotIn("bank balance", blob)
        self.assertNotIn("actual balance", blob)
        self.assertIn("not your bank balance", s.disclaimer.lower())

    def test_unknown_method_rejected(self):
        with self.assertRaises(ValueError):
            E.compute_budget(income=1, fixed_expenses=0, savings_target=0, txns=[],
                             today=date(2025, 6, 1), method="magic")

    def test_money_precision_no_float_drift(self):
        d = date(2025, 6, 5)
        txns = [tx("0.10", d)] * 3
        s = E.compute_budget(income=100, fixed_expenses=0, savings_target=0, today=d, txns=txns)
        self.assertEqual(s.total_spent, Dm("0.30"))


if __name__ == "__main__":
    unittest.main()
