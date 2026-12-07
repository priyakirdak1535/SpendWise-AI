import os
import tempfile
import time

from backend.app.config import Settings
from backend.app.service import Service

PW = "correct-horse-battery"


def make_settings(**kw):
    d = tempfile.mkdtemp()
    base = dict(env="development", jwt_secret=os.urandom(24).hex(), db_path=os.path.join(d, "t.db"))
    base.update(kw)
    return Settings(**base)


def make_service(**kw):
    llm = kw.pop("llm", None)
    ml = kw.pop("ml", None)
    s = make_settings(**kw)
    return Service(s, llm=llm, ml=ml), s


def signup(svc, email="a@example.com", pw=PW):
    svc.register({"email": email, "password": pw})
    tok = svc.login({"email": email, "password": pw})["access_token"]
    return svc.authenticate(tok), tok


SUMMARY_BODY = dict(month="2025-06", as_of="2025-06-15", income=60000, fixed_expenses=25000, savings_target=10000,
                    total_spent=9000, today_spent=500, category_totals={"Food & Dining": 4000, "Transport": 2000},
                    days_with_data=14)
