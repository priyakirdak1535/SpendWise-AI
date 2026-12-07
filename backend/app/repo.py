"""SQLite repository. Every query is parameterised and scoped by user_id (taken from the verified token only)."""
import glob
import json
import os
import sqlite3
import threading
from contextlib import contextmanager
from datetime import datetime, timezone

from .errors import Conflict


def _now():
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


class Repo:
    def __init__(self, path: str, migrations_dir: str):
        self.path = path
        self._lock = threading.Lock()
        self._migrate(migrations_dir)

    @contextmanager
    def tx(self):
        with self._lock:
            con = sqlite3.connect(self.path)
            con.row_factory = sqlite3.Row
            con.execute("PRAGMA foreign_keys=ON")
            con.execute("PRAGMA secure_delete=ON")
            try:
                yield con
                con.commit()
            except Exception:
                con.rollback()
                raise
            finally:
                con.close()

    def _migrate(self, d):
        with self.tx() as c:
            c.execute("CREATE TABLE IF NOT EXISTS schema_version(name TEXT PRIMARY KEY)")
            done = {r[0] for r in c.execute("SELECT name FROM schema_version")}
            for f in sorted(glob.glob(os.path.join(d, "*.sql"))):
                name = os.path.basename(f)
                if name not in done:
                    with open(f, encoding="utf-8") as fh:
                        c.executescript(fh.read())
                    c.execute("INSERT INTO schema_version(name) VALUES (?)", (name,))

    # ---- users
    def create_user(self, uid, email, pw_hash):
        try:
            with self.tx() as c:
                c.execute("INSERT INTO users(id,email,pw_hash,created_at) VALUES (?,?,?,?)",
                          (uid, email, pw_hash, _now()))
        except sqlite3.IntegrityError:
            raise Conflict("Could not create account with those details.")

    def user_by_email(self, email):
        with self.tx() as c:
            return c.execute("SELECT * FROM users WHERE email=?", (email,)).fetchone()

    def user_by_id(self, uid):
        with self.tx() as c:
            return c.execute("SELECT * FROM users WHERE id=?", (uid,)).fetchone()

    def bump_token_version(self, uid):
        with self.tx() as c:
            c.execute("UPDATE users SET token_version=token_version+1 WHERE id=?", (uid,))

    def set_consents(self, uid, sync, ai_backend, ai_external):
        with self.tx() as c:
            c.execute("UPDATE users SET consent_sync=?,consent_ai_backend=?,consent_ai_external=?,"
                      "consent_updated_at=? WHERE id=?",
                      (int(sync), int(ai_backend), int(ai_external and ai_backend), _now(), uid))
            if not sync:      # withdrawing sync consent removes already-synced aggregates
                c.execute("DELETE FROM monthly_summaries WHERE user_id=?", (uid,))

    # ---- profile
    def upsert_profile(self, uid, income_p, fixed_p, savings_p, method):
        with self.tx() as c:
            c.execute("INSERT INTO budget_profiles(user_id,monthly_income_paise,fixed_expenses_paise,"
                      "savings_target_paise,method,updated_at) VALUES (?,?,?,?,?,?) "
                      "ON CONFLICT(user_id) DO UPDATE SET monthly_income_paise=excluded.monthly_income_paise,"
                      "fixed_expenses_paise=excluded.fixed_expenses_paise,savings_target_paise=excluded.savings_target_paise,"
                      "method=excluded.method,updated_at=excluded.updated_at",
                      (uid, income_p, fixed_p, savings_p, method, _now()))

    def get_profile(self, uid):
        with self.tx() as c:
            return c.execute("SELECT * FROM budget_profiles WHERE user_id=?", (uid,)).fetchone()

    # ---- summaries
    def upsert_summary(self, uid, month, total_p, cats_paise: dict, count):
        with self.tx() as c:
            c.execute("INSERT INTO monthly_summaries(user_id,month,total_spent_paise,category_totals_json,txn_count,updated_at) "
                      "VALUES (?,?,?,?,?,?) ON CONFLICT(user_id,month) DO UPDATE SET total_spent_paise=excluded.total_spent_paise,"
                      "category_totals_json=excluded.category_totals_json,txn_count=excluded.txn_count,updated_at=excluded.updated_at",
                      (uid, month, total_p, json.dumps(cats_paise, sort_keys=True), count, _now()))

    def get_summary(self, uid, month):
        with self.tx() as c:
            return c.execute("SELECT * FROM monthly_summaries WHERE user_id=? AND month=?", (uid, month)).fetchone()

    def list_summaries(self, uid):
        with self.tx() as c:
            return c.execute("SELECT * FROM monthly_summaries WHERE user_id=? ORDER BY month", (uid,)).fetchall()

    # ---- deletion
    def delete_user_everything(self, uid) -> dict:
        """Physically deletes every row belonging to the user (explicit deletes, then FK cascade as backstop)."""
        with self.tx() as c:
            counts = {}
            for t in ("monthly_summaries", "budget_profiles"):
                counts[t] = c.execute(f"DELETE FROM {t} WHERE user_id=?", (uid,)).rowcount  # table names are constants
            counts["users"] = c.execute("DELETE FROM users WHERE id=?", (uid,)).rowcount
        with self._lock:
            con = sqlite3.connect(self.path)
            try:
                con.execute("VACUUM")          # rebuild file so freed pages are not left behind
            finally:
                con.close()
        return counts

    def rows_for_user(self, uid) -> dict:
        """Verification helper used by tests/ops."""
        with self.tx() as c:
            return {"users": c.execute("SELECT COUNT(*) FROM users WHERE id=?", (uid,)).fetchone()[0],
                    "budget_profiles": c.execute("SELECT COUNT(*) FROM budget_profiles WHERE user_id=?", (uid,)).fetchone()[0],
                    "monthly_summaries": c.execute("SELECT COUNT(*) FROM monthly_summaries WHERE user_id=?", (uid,)).fetchone()[0]}
