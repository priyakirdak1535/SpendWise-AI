-- Server-side schema. The server stores ONLY: account, consent flags, budget profile and
-- per-month AGGREGATES. It never stores transactions, merchants or notification text.
CREATE TABLE IF NOT EXISTS users (
    id            TEXT PRIMARY KEY,
    email         TEXT NOT NULL UNIQUE,
    pw_hash       TEXT NOT NULL,
    token_version INTEGER NOT NULL DEFAULT 0,
    consent_sync  INTEGER NOT NULL DEFAULT 0 CHECK (consent_sync IN (0,1)),
    consent_ai_backend  INTEGER NOT NULL DEFAULT 0 CHECK (consent_ai_backend IN (0,1)),
    consent_ai_external INTEGER NOT NULL DEFAULT 0 CHECK (consent_ai_external IN (0,1)),
    consent_updated_at TEXT,
    created_at    TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS budget_profiles (
    user_id TEXT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    monthly_income_paise  INTEGER NOT NULL CHECK (monthly_income_paise >= 0),
    fixed_expenses_paise  INTEGER NOT NULL CHECK (fixed_expenses_paise >= 0),
    savings_target_paise  INTEGER NOT NULL CHECK (savings_target_paise >= 0),
    method TEXT NOT NULL CHECK (method IN ('fixed','rollover','forecast')),
    updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS monthly_summaries (
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    month   TEXT NOT NULL CHECK (month GLOB '[0-9][0-9][0-9][0-9]-[0-1][0-9]'),
    total_spent_paise INTEGER NOT NULL CHECK (total_spent_paise >= 0),
    category_totals_json TEXT NOT NULL,
    txn_count INTEGER NOT NULL CHECK (txn_count >= 0),
    updated_at TEXT NOT NULL,
    PRIMARY KEY (user_id, month)
);
