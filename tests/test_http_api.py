"""
HTTP-level tests for the FastAPI layer.

STATUS: NOT EXECUTED by the author (FastAPI/httpx were unavailable offline in the build sandbox).
They are skipped automatically when FastAPI is missing. Run after `pip install -r requirements.txt`
and report any failures - the wiring in backend/app/main.py has never been run.
"""
import unittest

try:
    from fastapi.testclient import TestClient
    HAVE = True
except Exception:  # pragma: no cover
    HAVE = False

from tests.helpers import PW, make_service


@unittest.skipUnless(HAVE, "fastapi/httpx not installed")
class HttpTests(unittest.TestCase):
    def setUp(self):
        from backend.app.main import create_app
        self.svc, self.s = make_service(max_body_bytes=2048)
        self.c = TestClient(create_app(self.s, self.svc), raise_server_exceptions=False)

    def auth(self, email="a@example.com"):
        self.c.post("/auth/register", json={"email": email, "password": PW})
        t = self.c.post("/auth/login", json={"email": email, "password": PW}).json()["access_token"]
        return {"Authorization": f"Bearer {t}"}

    def test_requires_auth(self):
        for path in ["/consent", "/budget/profile", "/summaries", "/summaries/2025-06"]:
            self.assertEqual(self.c.get(path).status_code, 401)
        self.assertEqual(self.c.get("/consent", headers={"Authorization": "Bearer junk"}).status_code, 401)

    def test_invalid_json_is_422_not_500(self):
        h = self.auth()
        r = self.c.put("/consent", content=b"{not json", headers={**h, "Content-Type": "application/json"})
        self.assertEqual(r.status_code, 422)

    def test_oversized_body_rejected(self):
        r = self.c.post("/auth/login", content=b"x" * 5000, headers={"Content-Type": "application/json"})
        self.assertEqual(r.status_code, 413)

    def test_error_body_has_no_internals(self):
        r = self.c.get("/summaries/2025-13", headers=self.auth())
        self.assertEqual(r.status_code, 422)
        self.assertNotIn("Traceback", r.text)

    def test_security_headers_and_no_docs_in_production(self):
        from backend.app.main import create_app
        _, prod = make_service(env="production")
        app = create_app(prod, self.svc)
        c = TestClient(app, raise_server_exceptions=False)
        self.assertEqual(c.get("/docs").status_code, 404)
        r = c.get("/health")
        self.assertEqual(r.headers.get("x-content-type-options"), "nosniff")

    def test_cross_user_isolation_over_http(self):
        ha, hb = self.auth("alice@example.com"), self.auth("bob@example.com")
        self.c.put("/consent", json={"sync": True, "ai_backend": False, "ai_external": False}, headers=ha)
        self.c.put("/summaries/2025-06", json={"total_spent": 10, "category_totals": {}, "txn_count": 1}, headers=ha)
        self.assertEqual(self.c.get("/summaries/2025-06", headers=ha).status_code, 200)
        self.assertEqual(self.c.get("/summaries/2025-06", headers=hb).status_code, 404)

    def test_delete_me(self):
        h = self.auth()
        r = self.c.request("DELETE", "/me", json={"password": PW}, headers=h)
        self.assertEqual(r.status_code, 200)
        self.assertEqual(self.c.get("/consent", headers=h).status_code, 401)

    def test_rate_limit(self):
        codes = [self.c.get("/health").status_code for _ in range(70)]
        self.assertIn(429, codes)


if __name__ == "__main__":
    unittest.main()
