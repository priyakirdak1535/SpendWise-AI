# Security and privacy

## Data inventory
| Data | Where | Sent off-device? |
|---|---|---|
| Raw notification text | nowhere - discarded after parsing; never logged or stored | never |
| Amount, type, merchant, time, source app, hashed txn reference | on-device DB (Part 2: SQLCipher + Keystore) | never |
| Monthly income / fixed / savings, monthly totals, category totals | on device; server copy **only if user consents** | aggregates only, with consent |
| Account email + password hash, consent flags | server | yes (account) |
| Aggregates for AI insight | request to our server; optionally forwarded to an external LLM | only with separate `ai_backend` / `ai_external` consent |

Never collected: OTPs, UPI PINs, passwords, CVVs, login messages, bank credentials, bank balance.
Phone-number style UPI handles are masked to "UPI ID (hidden)". Recipient names of person-to-person transfers may
be stored as the "merchant" - the parser cannot reliably tell people from shops (user-facing warning recommended).

## Controls implemented AND tested here
Allow-listed packages (text not read for others) · sensitive-message rejection · failed/pending rejection · balance
and credit-limit figures stripped · ambiguity => reject · minimal fields · reference stored only as SHA-256 ·
monitoring off by default and un-enable-able without consent · Argon2id (or scrypt fallback) · uniform login error +
dummy hash for unknown users · lockout · short-lived JWT with revocable version · per-user scoping from token only ·
strict body allow-lists · category whitelist · money range checks · consent gates · consent withdrawal deletes synced
aggregates · full account deletion with password confirmation · honest backup notice · integrity-checked model files ·
no code execution from uploaded data (no uploads exist; models load only from a fixed directory by fixed name, checksum-verified) ·
log redaction of emails, tokens, amounts, long numbers · generic client errors · LLM output number-validation with
deterministic fallback · LLM payload limited to aggregates · questions never sent to an LLM.

## Controls written but NOT executed
HTTPS enforcement (must be done by your reverse proxy), CORS allow-list, request-size/rate middleware, security
headers, `/docs` disabled in production, Argon2id, Bedrock provider.

## Android controls written but NEVER compiled or run
`allowBackup=false` + backup/transfer exclusions · FLAG_SECURE in release builds · R8 rule stripping `Log.*` in release ·
no INTERNET permission in the UI build · no third-party analytics/crash SDKs · Privacy & Security screens (consent
explanation before monitoring, on/off toggle with status, data collected / stored / transmitted, three consent switches,
clear history, delete my data, privacy policy draft, security info that reports "Not active" for anything unbuilt).

## Specified but NOT built
SQLCipher + Android Keystore, the notification listener and Kotlin parser, backend client, sign-in/logout, in-app
reports and PDF export. The privacy-policy text is a draft template and needs legal review.

## Deletion semantics
Server: every row for the user is deleted, the file is VACUUMed with `secure_delete` on, tokens die with the user row.
Backups, if you enable them, are outside this code; set `SPENDWISE_BACKUP_RETENTION_DAYS` so the notice stays truthful.
Device: use "Delete my data" (Part 2); server deletion does not touch the phone, and the response says so.

## Anomaly detection wording
Alerts mean "unusual compared with your own history", always include at least one stated reason, and carry the line
"not confirmed fraud". Never present them as fraud detection.
