import unittest
from datetime import datetime
from decimal import Decimal as Dm

from budget_engine.engine import compute_budget
from notification_filter.local_store import IST, LocalStoreReference
from notification_filter.parser import Reason
from notification_filter.pipeline import MonitoringSettings, PipelineResult, Status, process_notification

GPAY = "com.google.android.apps.nbu.paisa.user"
PHONEPE = "com.phonepe.app"
NOW = int(datetime(2025, 6, 11, 12, 0, tzinfo=IST).timestamp() * 1000)


def _read(path):
    with open(path, "rb") as f:
        return f.read()


def run(settings, store, text, pkg=GPAY, t=None):
    return process_notification(settings, store, pkg, "", text, t or NOW - 1000, NOW)


def enabled():
    s = MonitoringSettings()
    s.enable(consent_given=True)
    return s


class PipelineTests(unittest.TestCase):
    def setUp(self):
        self.store = LocalStoreReference()

    def test_monitoring_is_off_by_default(self):
        s = MonitoringSettings()
        r = run(s, self.store, "Paid Rs 250 to Swiggy. Ref 412345678901")
        self.assertEqual(r.status, Status.MONITORING_OFF)
        self.assertEqual(self.store.count(), 0)

    def test_cannot_enable_without_consent(self):
        with self.assertRaises(PermissionError):
            MonitoringSettings().enable(consent_given=False)

    def test_disable_stops_processing(self):
        s = enabled()
        self.assertEqual(run(s, self.store, "Paid Rs 250 to Swiggy. Ref 412345678901").status, Status.SAVED)
        s.disable()
        r = run(s, self.store, "Paid Rs 99 to Zomato. Ref 999999999999")
        self.assertEqual(r.status, Status.MONITORING_OFF)
        self.assertEqual(self.store.count(), 1)

    def test_unsupported_and_sensitive_not_stored(self):
        s = enabled()
        self.assertEqual(run(s, self.store, "Paid Rs 250 to Swiggy", pkg="com.whatsapp").reason,
                         Reason.UNSUPPORTED_PACKAGE)
        self.assertEqual(run(s, self.store, "Your OTP for Rs 500 is 482913").reason, Reason.SENSITIVE)
        self.assertEqual(self.store.count(), 0)

    def test_duplicate_same_ref_even_across_apps(self):
        s = enabled()
        a = run(s, self.store, "Paid Rs 250 to Swiggy. UPI Ref 412345678901")
        b = run(s, self.store, "Rs 250 debited to Swiggy. UPI Ref No 412345678901", pkg=PHONEPE)
        self.assertEqual((a.status, b.status), (Status.SAVED, Status.DUPLICATE))
        self.assertEqual(self.store.count(), 1)

    def test_duplicate_without_ref_within_window(self):
        s = enabled()
        a = run(s, self.store, "Paid Rs 80 to Chai Point", t=NOW - 50_000)
        b = run(s, self.store, "Paid Rs 80 to Chai Point", t=NOW - 10_000)
        self.assertEqual((a.status, b.status), (Status.SAVED, Status.DUPLICATE))

    def test_same_amount_far_apart_is_not_duplicate(self):
        s = enabled()
        run(s, self.store, "Paid Rs 80 to Chai Point", t=NOW - 3_600_000)
        b = run(s, self.store, "Paid Rs 80 to Chai Point", t=NOW - 1_000)
        self.assertEqual(b.status, Status.SAVED)

    def test_different_refs_same_amount_both_saved(self):
        s = enabled()
        run(s, self.store, "Paid Rs 80 to Chai Point. Ref 111111111111")
        b = run(s, self.store, "Paid Rs 80 to Chai Point. Ref 222222222222")
        self.assertEqual(b.status, Status.SAVED)

    def test_dashboard_updates_after_valid_transactions(self):
        s = enabled()
        today = datetime.fromtimestamp(NOW / 1000, IST).date()
        before = compute_budget(income=60000, fixed_expenses=25000, savings_target=10000,
                                txns=self.store.spend_txns(), today=today)
        run(s, self.store, "Paid Rs 250 to Swiggy. Ref 412345678901")
        run(s, self.store, "Paid Rs 100 to Uber. Ref 412345678902")
        run(s, self.store, "Received Rs 5,000 from Amit. Ref 412345678903")        # credit: not spending
        run(s, self.store, "Your OTP for Rs 999 is 123456")                        # ignored
        after = compute_budget(income=60000, fixed_expenses=25000, savings_target=10000,
                               txns=self.store.spend_txns(), today=today)
        self.assertEqual(after.total_spent - before.total_spent, Dm("350.00"))
        self.assertEqual(after.today_spent, Dm("350.00"))
        self.assertEqual(self.store.count(), 3)

    def test_categorised_by_rules(self):
        s = enabled()
        run(s, self.store, "Paid Rs 250 to Swiggy. Ref 412345678901")
        cats = [c for (c,) in self.store.db.execute("SELECT category FROM transactions")]
        self.assertEqual(cats, ["Food & Dining"])

    def test_delete_all_physically_removes_rows(self):
        s = enabled()
        run(s, self.store, "Paid Rs 250 to Swiggy. Ref 412345678901")
        run(s, self.store, "Paid Rs 100 to Uber. Ref 412345678902")
        self.assertEqual(self.store.delete_all(), 2)
        self.assertEqual(self.store.count(), 0)
        self.assertEqual(self.store.db.execute("SELECT COUNT(*) FROM transactions").fetchone()[0], 0)

    def test_deletion_leaves_no_bytes_on_disk(self):
        import os, tempfile
        path = os.path.join(tempfile.mkdtemp(), "local.db")
        st = LocalStoreReference(path)
        s = enabled()
        run(s, st, "Paid Rs 777.77 to UniqueMerchantQQ. Ref 412345678999")
        st.db.close()
        self.assertIn(b"UniqueMerchantQQ", _read(path))      # sanity: it was written
        st = LocalStoreReference(path)
        st.delete_all()
        st.db.close()
        self.assertNotIn(b"UniqueMerchantQQ", _read(path))

    def test_offline_operation(self):
        # pipeline imports no network modules and uses no sockets: works with the network unavailable
        import socket
        orig = socket.socket
        socket.socket = lambda *a, **k: (_ for _ in ()).throw(OSError("network disabled"))
        try:
            self.assertEqual(run(enabled(), self.store, "Paid Rs 250 to Swiggy. Ref 412345678901").status,
                             Status.SAVED)
        finally:
            socket.socket = orig


if __name__ == "__main__":
    unittest.main()
