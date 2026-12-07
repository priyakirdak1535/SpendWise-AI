# SpendWise AI - Secure Project (backend + ML + Android UI; Android data layer still to come)

Personal expense monitoring and analysis. **Not** a payment, banking or UPI app; it never touches bank accounts and
**never knows your bank balance** - it shows a *calculated* "Remaining Budget".

## What is in this delivery - and how well it is verified

| Component | Folder | Status |
|---|---|---|
| Budget engine (Decimal maths, rollover/forecast methods) | `budget_engine/` | **Built and tested** (20 tests pass) |
| Notification filter/parser + pipeline (reference, Python) | `notification_filter/` | **Built and tested** (43 tests pass: 30 parser + 13 pipeline) |
| Backend core: auth, authorisation, consent, validation, deletion, AI guard, limiters, safe logging | `backend/app/` (all but `main.py`) | **Built and tested** (44 service-layer tests) |
| FastAPI HTTP wiring | `backend/app/main.py` | **Written, compiled, NEVER RUN** (FastAPI could not be installed in the build sandbox) |
| ML: synthetic data, categoriser, anomaly + reasons, forecast, patterns, recommendations, integrity-checked model store | `ml/` | **Built, trained and tested on synthetic data** (27 tests incl. PDF) |
| PDF reports | `reports/` | **Built and tested** (valid PDF produced; layout not visually reviewed) |
| Android UI (Jetpack Compose, 20 Kotlin files) | `android/` | **Written, never compiled or run** (no Kotlin toolchain in sandbox). Runs on labelled in-memory sample data. See `android/README.md` |
| Android data layer: Room + SQLCipher + Keystore, notification listener, Kotlin parser, backend client, in-app reports/PDF | `android/` | **NOT BUILT yet** (next step) |
| Argon2id hashing path | `backend/app/security.py` | **Not executed** (argon2-cffi missing in sandbox); scrypt fallback is what was tested |
| Bedrock LLM provider | `backend/app/ai_guard.py` | **Not executed** (needs AWS + network) |

Test results: `python -m unittest discover -s tests -t .` -> 142 run, 134 pass, 8 skipped (HTTP tests, need FastAPI), 0 fail.
Raw log: `docs/TEST_RUN_LOG.txt`. Details and every gap: `docs/TESTING.md`. Honest limits: `docs/LIMITATIONS.md`.

**Acceptance criteria are therefore NOT all met yet** - the Android source has never been compiled, it has no real storage
or notification reading yet, and the FastAPI server has never been started. See `docs/LIMITATIONS.md`.

## Quick start (Windows PowerShell - see docs/WINDOWS_SETUP.md for detail)
```powershell
py -3.12 -m venv .venv ; .\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
python -m unittest discover -s tests -t .          # run all tests (HTTP tests now run too)
python -m ml.train                                  # regenerate synthetic data + models (do this on your machine)
copy .env.example .env                              # then set SPENDWISE_JWT_SECRET (see file)
python run_server.py                                # http://127.0.0.1:8000/docs  (development only)
```

## Layout
```
budget_engine/        formulas, labels, categories (single source of truth)
notification_filter/  allow-list, OTP/PIN rejection, parser, dedupe, pipeline, local-store reference
backend/app/          config, security, validation, repo, service, ai_guard, ratelimit, safe_log, errors, main
ml/                   synth, rules, categorizer, anomaly, forecast, patterns, recommend, model_store, inference, train
ml/data/              synthetic_transactions.csv  (SAMPLE DATA, origin="demo")
reports/              PDF report builder
database/             migrations/ (server), android_local_schema.sql (device design)
tests/                unittest suites
docs/                 architecture.png, data_flow.png, API.md, SECURITY_PRIVACY.md, TESTING.md, LIMITATIONS.md, WINDOWS_SETUP.md
android/              Compose UI preview build (uncompiled) - see android/README.md
```

## Key design decisions
* Raw financial data stays on the device. The server only ever receives **aggregates**, and only with explicit consent.
* Three separate consents: sync aggregates / compute insights on our server / forward aggregates to an external AI.
* The LLM can never introduce numbers: all figures come from `budget_engine`; any LLM reply containing a number not in
  the verified facts is discarded and a deterministic insight is used instead. Questions are answered by a rule-based
  router and never sent to an LLM.
* Demo/sample transactions are excluded from budget maths by default (`origin="demo"`).
