"""Exercise every FastAPI endpoint with real requests to verify behavior and security."""
import json
import os
import sys

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..")))

import unittest
from fastapi.testclient import TestClient

from backend.app.config import Settings
from backend.app.main import create_app
from backend.app.service import Service
from tests.helpers import PW, make_service

def run_exercise():
    svc, s = make_service(max_body_bytes=2048, rate_limit_per_minute=20)
    app = create_app(s, svc)
    c = TestClient(app, raise_server_exceptions=False)
    results = []

    def record(name, status, expected, details=""):
        passed = (status == expected)
        results.append({"name": name, "status": status, "expected": expected, "passed": passed, "details": details})
        print(f"[{'PASS' if passed else 'FAIL'}] {name}: got {status}, expected {expected} {details}")

    # 1. Health
    r = c.get("/health")
    record("Health check", r.status_code, 200)

    # 2. Unauthenticated access
    r = c.get("/consent")
    record("Unauthenticated /consent", r.status_code, 401, "Error: " + r.json().get("error", {}).get("code", ""))

    # 3. Registration
    email = "testuser@example.com"
    r = c.post("/auth/register", json={"email": email, "password": PW})
    record("Register new user", r.status_code, 201)

    # Duplicate registration
    r = c.post("/auth/register", json={"email": email, "password": PW})
    record("Duplicate register (409 Conflict)", r.status_code, 409)

    # 4. Login
    r = c.post("/auth/login", json={"email": email, "password": PW})
    record("Valid login", r.status_code, 200)
    token = r.json().get("access_token")
    auth_headers = {"Authorization": f"Bearer {token}"}

    # Wrong password login
    r = c.post("/auth/login", json={"email": email, "password": "wrong-password-123"})
    record("Invalid password login", r.status_code, 401)

    # 5. Consent Management
    r = c.get("/consent", headers=auth_headers)
    record("Get default consents", r.status_code, 200, f"Sync: {r.json().get('sync')}")

    r = c.put("/consent", json={"sync": True, "ai_backend": True, "ai_external": False}, headers=auth_headers)
    record("Update consents", r.status_code, 200)

    # 6. Budget Profile
    r = c.get("/budget/profile", headers=auth_headers)
    record("Get empty profile (404)", r.status_code, 404)

    r = c.put("/budget/profile", json={"monthly_income": 60000, "fixed_expenses": 25000, "savings_target": 10000, "method": "rollover"}, headers=auth_headers)
    record("Put budget profile", r.status_code, 200)

    r = c.get("/budget/profile", headers=auth_headers)
    record("Get updated profile", r.status_code, 200, f"Available: {r.json().get('available_budget')}")

    # 7. Summaries
    r = c.put("/summaries/2025-06", json={"total_spent": 12040, "category_totals": {"Food & Dining": 5000, "Transport": 2000}, "txn_count": 8}, headers=auth_headers)
    record("Put monthly summary", r.status_code, 200)

    r = c.get("/summaries/2025-06", headers=auth_headers)
    record("Get monthly summary", r.status_code, 200)

    r = c.get("/summaries", headers=auth_headers)
    record("List monthly summaries", r.status_code, 200)

    # 8. AI Insights & Questions
    from tests.helpers import SUMMARY_BODY
    r = c.post("/ai/insight", json=SUMMARY_BODY, headers=auth_headers)
    record("Post AI insight (with consent)", r.status_code, 200, f"Insight: {r.json().get('insight', '')[:30]}...")

    r = c.post("/ai/ask", json={"question": "Can I spend Rs 500 today?", **SUMMARY_BODY}, headers=auth_headers)
    record("Post AI ask question", r.status_code, 200, f"Answer: {r.json().get('answer', '')[:30]}...")

    # 9. Analytics: Forecast & Unusual
    r = c.post("/analytics/forecast", json={"daily_totals": [500.0] * 15, "days_in_month": 30}, headers=auth_headers)
    record("Post analytics forecast", r.status_code, 200, f"Projected: {r.json().get('projected_total')}")

    r = c.post("/analytics/unusual", json={"amount": 9500, "category": "Food & Dining", "hour": 14, "weekday": 2}, headers=auth_headers)
    record("Post analytics unusual check", r.status_code, 200, f"Is unusual: {r.json().get('is_unusual')}")

    # 10. PDF Report
    r = c.get("/reports/2025-06/pdf", headers=auth_headers)
    record("Get PDF report", r.status_code, 200, f"Content-Type: {r.headers.get('content-type')}")

    # 11. Security Checks: Body limit & 413
    r = c.post("/auth/login", content=b"x" * 4096, headers={"Content-Type": "application/json"})
    record("Payload too large (413)", r.status_code, 413)

    # 12. Security Checks: Bad JSON & 422
    r = c.put("/consent", content=b"{broken json", headers={**auth_headers, "Content-Type": "application/json"})
    record("Malformed JSON (422)", r.status_code, 422)

    # 13. Security Checks: Leakage check
    r = c.get("/summaries/2025-99", headers=auth_headers)
    record("Invalid month format validation (422)", r.status_code, 422)
    has_leak = "Traceback" in r.text or "File \"" in r.text
    record("No internal traceback leakage", 0 if not has_leak else 1, 0)

    # 14. Delete Account
    r = c.request("DELETE", "/me", json={"password": PW}, headers=auth_headers)
    record("Delete account", r.status_code, 200)

    # Verify token revoked after deletion
    r = c.get("/consent", headers=auth_headers)
    record("Token invalidated post-deletion (401)", r.status_code, 401)

    all_passed = all(x["passed"] for x in results)
    print(f"\nFinal API Exercise Summary: {sum(1 for x in results if x['passed'])}/{len(results)} passed.")
    return results, all_passed

if __name__ == "__main__":
    results, ok = run_exercise()
    import sys
    sys.exit(0 if ok else 1)
