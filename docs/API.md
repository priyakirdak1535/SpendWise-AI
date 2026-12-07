# API reference (FastAPI, JSON). Auth: `Authorization: Bearer <token>`. All errors:
`{"error":{"code","message","request_id"[, "field"]}}` - never stack traces, SQL or paths.
Unknown fields in any request body are rejected (422). Body limit default 64 KB. Rate limit per IP+path.
**HTTP wiring not executed by the author - see tests/test_http_api.py.**

| Method & path | Auth | Consent needed | Purpose |
|---|---|---|---|
| GET /health | no | - | liveness |
| POST /auth/register `{email,password}` | no | - | create account (password 10-128 chars) |
| POST /auth/login `{email,password}` | no | - | returns short-lived token; 5 failures / 15 min lock per email+IP |
| POST /auth/logout | yes | - | revokes ALL tokens for the user |
| GET/PUT /consent `{sync,ai_backend,ai_external}` | yes | - | view/change consents (withdrawing `sync` deletes synced aggregates) |
| GET/PUT /budget/profile `{monthly_income,fixed_expenses,savings_target,method}` | yes | - | budget settings (method: fixed/rollover/forecast) |
| PUT/GET /summaries/{YYYY-MM} `{total_spent,category_totals,txn_count}` | yes | sync | aggregate sync; no merchants/transactions |
| GET /summaries | yes | - | own summaries only |
| POST /ai/insight `{month,as_of,income,fixed_expenses,savings_target,total_spent,today_spent,category_totals,days_with_data}` | yes | ai_backend (LLM only if ai_external) | verified-figures insight + tips |
| POST /ai/ask (same fields + `question`) | yes | ai_backend | rule-based answers; never sent to an LLM |
| POST /analytics/forecast `{daily_totals,days_in_month,past_month_totals}` | yes | ai_backend | month-end projection with range |
| POST /analytics/unusual `{amount,category,hour,weekday}` | yes | ai_backend | unusual-spending check with reasons (not fraud detection) |
| GET /reports/{YYYY-MM}/pdf | yes | sync | PDF from stored aggregates |
| DELETE /me `{password}` | yes | - | deletes every server-side row for the user, invalidates sessions |

Money is sent as numbers/strings with up to 2 decimals and returned as strings. Categories are a fixed whitelist
(`budget_engine/categories.py`).
