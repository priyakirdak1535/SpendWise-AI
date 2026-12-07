-- Local (on-device) schema DESIGN. The Android Room entities (step 2) mirror this.
-- Money is stored as integer paise. No raw notification text column exists by design.
CREATE TABLE IF NOT EXISTS transactions (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    amount_paise   INTEGER NOT NULL CHECK (amount_paise > 0),
    kind           TEXT    NOT NULL CHECK (kind IN ('debit','credit','refund','reversal')),
    merchant       TEXT,
    category       TEXT    NOT NULL,
    occurred_at_ms INTEGER NOT NULL,
    source_pkg     TEXT    NOT NULL,
    origin         TEXT    NOT NULL CHECK (origin IN ('detected','manual','demo')),
    ref_hash       TEXT,
    created_at_ms  INTEGER NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_txn_ref ON transactions(ref_hash) WHERE ref_hash IS NOT NULL;
CREATE INDEX IF NOT EXISTS ix_txn_time ON transactions(occurred_at_ms);
CREATE INDEX IF NOT EXISTS ix_txn_fp ON transactions(source_pkg, amount_paise, kind, occurred_at_ms);
