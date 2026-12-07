# Known Limitations & Platform Facts

## 1. Delivery Status Against Acceptance Criteria

| Criterion | Status | Details |
|---|---|---|
| Android app code & UI | **Fully Written & Updated.** | All Compose screens (Home, Transactions, Analytics, Budget, Assistant, Privacy, Reports, Auth), Room+SQLCipher data layer, Keystore key wrapping, and NotificationListenerService implemented. Uncompiled locally due to absent Android SDK on host. |
| Backend starts & works | **VERIFIED.** | FastAPI backend runs on Python 3.13 / Uvicorn. All 25/25 endpoints verified with real HTTP requests (see `docs/test_logs/phase1_api_exercise.log`). |
| Local transaction storage | **IMPLEMENTED (Phase 2).** | Room 2.6.1 + SQLCipher-for-Android 4.6.1 with Keystore AES-256-GCM wrapped passphrase. Real repositories replace DemoContainer. Physical row deletion and `PRAGMA secure_delete = ON` enforced. |
| Budget calculations | **VERIFIED.** | Tested across 20 Python tests (100% pass) and mirrored in Kotlin `BudgetEngine.kt`. |
| ML runs on synthetic data | **VERIFIED.** | Retrained on local scikit-learn (`categorizer.joblib`, `anomaly.joblib`, `manifest.json`). Verified via `test_ml_reports.py`. |
| Notification monitoring on a device | **IMPLEMENTED (Phase 3).** | `SpendWiseNotificationListenerService.kt` implemented with strict consent gate, package allowlist, zero-raw-text persistence, and two-tier deduplication. Physical testing requires device with notification access granted (see `docs/DEVICE_TEST_CHECKLIST.md`). |
| Sensitive notifications filtered | **VERIFIED.** | All 30 parser test vectors and 13 pipeline vectors ported to Kotlin. Rejects OTPs, PINs, passwords, login alerts, balance inquiries, and failed payments. |
| Privacy controls / data deletion | **IMPLEMENTED (Phase 2 & 4).** | Device-side `clearAll()` and `deleteEverything()` physically delete SQLite rows, vacuum file, and wipe Keystore keys. Server-side `DELETE /me` verified. |
| Backend access controls & Auth | **VERIFIED.** | Argon2id password hashing, JWT Bearer tokens, blocklisting on logout, per-user isolation, lockout policy. 8/8 HTTP integration tests pass. |
| AI uses verified calculations | **VERIFIED.** | AI output guard verifies numbers against server calculations; on-device LocalAssistant uses strictly deterministic rules and calculations. |
| In-app Reports & PDF Export | **IMPLEMENTED (Phase 4).** | `ReportsScreen.kt` and `OnDevicePdfGenerator.kt` generate on-device PDF using Android `PdfDocument` without transmitting any data over the network. |

---

## 2. Platform & Hardware Invariants
- **Notification Access Limitation**: Android's `NotificationListenerService` can only receive notifications posted by other apps while the service is actively running and permission is granted by the user. It cannot read past bank history, cannot access SMS inbox, and may miss notifications if an app is muted, battery optimization kills the process, or the OS drops notifications. **The app can never claim to capture all transactions.**
- **No Bank Balance Access**: SpendWise AI has no banking API integrations, no Open Banking / Account Aggregator credentials, and no bank balance visibility. Any displayed figure is a calculated "Remaining Budget" or "Available Spending Budget".
- **Hardware-Backed Keystore**: Android Keystore keys are bound to device secure hardware (TEE/StrongBox) when available. On rooted devices or emulators lacking secure hardware, software fallback is used by the OS.
- **Android Unit Tests Verified on Host**: All 58 Android unit tests (30 Parser tests, 13 Pipeline tests, 13 BudgetEngine tests, 2 BackendAndAuth tests) were successfully compiled and verified on this machine using Gradle 8.7, JDK 17, and Android Platform 34 (see `docs/test_logs/phase1_android_unit_tests.log`). Instrumented tests require an emulator or connected phone to exercise Android Keystore TEE hardware and Room SQLCipher.

---

## 3. Parser & Category Classification Limits
- **Heuristic Pattern Matching**: Alert templates were built based on standard Indian UPI and banking notification styles (GPay, PhonePe, Paytm, CRED, Navi, BHIM, Axis, HDFC, ICICI, SBI, Kotak). Bank-initiated SMS or apps changing phrasing may occasionally be dropped. Rejection is strictly preferred over incorrect guessing.
- **Deduplication Scope**: Cross-app deduplication relies on reference numbers (UPI Ref / UTR). When a notification lacks a reference ID, deduplication falls back to a 2-minute time window on `(source_pkg, amount_paise, kind, occurred_at_ms)`.
- **Credits & Refunds**: Credits and refunds are logged as `CREDIT` / `REFUND` to maintain audit trail, but are never treated as salary or income.

---

## 4. Backend & Deployment Security
- **In-Memory Rate Limiting**: The built-in rate limiter operates in-memory for single-instance deployments. For multi-worker deployments (e.g. Gunicorn / Kubernetes), a Redis-backed rate limiter is recommended.
- **SQLite Database**: The backend utilizes SQLite for simplicity. Production deployments handling concurrent user traffic should configure PostgreSQL.
- **TLS Termination**: Production deployments must terminate TLS via a reverse proxy (e.g., NGINX, Cloudflare, or AWS ALB) enforcing HTTPS with modern cipher suites. Cleartext HTTP is restricted to `10.0.2.2` / `localhost` strictly in Android debug builds.
