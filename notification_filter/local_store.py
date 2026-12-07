"""
Reference local store used to TEST pipeline/dedupe/deletion semantics in Python.

WARNING: this is plain SQLite. It does NOT demonstrate SQLCipher/Keystore
encryption - that exists only in the Android project and needs a device to
verify. Never describe this class as encrypted.
"""
import os
import sqlite3
from datetime import datetime, timedelta, timezone
from decimal import Decimal
from typing import List

from budget_engine.engine import SpendTxn

IST = timezone(timedelta(hours=5, minutes=30))
_SCHEMA = os.path.join(os.path.dirname(__file__), "..", "database", "android_local_schema.sql")
DEDUPE_WINDOW_MS = 120_000


class LocalStoreReference:
    def __init__(self, path: str = ":memory:"):
        self.path = path
        self.db = sqlite3.connect(path)
        self.db.execute("PRAGMA secure_delete=ON")
        with open(_SCHEMA, encoding="utf-8") as f:
            self.db.executescript(f.read())

    def is_duplicate(self, t) -> bool:
        if t.ref_hash:
            # a transaction reference is authoritative: same ref => duplicate, different ref => distinct
            return self.db.execute("SELECT 1 FROM transactions WHERE ref_hash=?", (t.ref_hash,)).fetchone() is not None
        paise = int(t.amount * 100)
        # same app, amount, type and merchant within 2 minutes => re-posted notification
        row = self.db.execute(
            "SELECT 1 FROM transactions WHERE source_pkg=? AND amount_paise=? AND kind=? "
            "AND ABS(occurred_at_ms-?)<=? AND COALESCE(merchant,'')=COALESCE(?, '') LIMIT 1",
            (t.source_pkg, paise, t.kind, t.timestamp_ms, DEDUPE_WINDOW_MS, t.merchant)).fetchone()
        return row is not None

    def insert(self, t, category: str, origin: str, now_ms: int) -> None:
        self.db.execute(
            "INSERT INTO transactions(amount_paise,kind,merchant,category,occurred_at_ms,source_pkg,origin,"
            "ref_hash,created_at_ms) VALUES (?,?,?,?,?,?,?,?,?)",
            (int(t.amount * 100), t.kind, t.merchant, category, t.timestamp_ms, t.source_pkg, origin,
             t.ref_hash, now_ms))
        self.db.commit()

    def count(self) -> int:
        return self.db.execute("SELECT COUNT(*) FROM transactions").fetchone()[0]

    def spend_txns(self) -> List[SpendTxn]:
        out = []
        for amt, kind, ms, cat, origin in self.db.execute(
                "SELECT amount_paise,kind,occurred_at_ms,category,origin FROM transactions"):
            day = datetime.fromtimestamp(ms / 1000, IST).date()
            out.append(SpendTxn(Decimal(amt) / 100, kind, day, cat, origin))
        return out

    def delete_all(self) -> int:
        """Physical deletion (not hiding). secure_delete zeroes freed pages; VACUUM rebuilds the file."""
        n = self.count()
        self.db.execute("DELETE FROM transactions")
        self.db.commit()
        self.db.execute("VACUUM")
        return n
