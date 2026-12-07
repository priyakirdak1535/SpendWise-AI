# SpendWise AI - Android frontend (Jetpack Compose) - UI PREVIEW BUILD

**Status: source written, NEVER COMPILED OR RUN.** The authoring sandbox had no Kotlin compiler, Gradle or Android SDK.
Expect to fix some compile errors on first build. Versions in the Gradle files are those known at authoring time -
let Android Studio's upgrade assistant move them to current stable.

## Open it
1. Android Studio (Koala or newer), JDK 17. `File > Open` this `android/` folder, let Gradle sync
   (it generates the wrapper jar; only `gradle-wrapper.properties` is included).
2. Run on an emulator or device (API 26+). Unit tests: `./gradlew test`.

## What this build is
A complete UI running on **clearly labelled in-memory sample data**. Storage is behind interfaces
(`data/Repositories.kt`); `DemoRepositories.kt` is the stand-in. Nothing is persisted or encrypted, the manifest has
**no INTERNET permission**, and the app cannot read notifications yet. The Security screen reports exactly this
(it reads `SecurityStatus`, which says "Not active" for everything not built).

## Screens (all in `ui/`)
| Spec item | Where | State |
|---|---|---|
| Dashboard in spec order: income, daily allowance, today's spend, remaining daily budget, recent transactions, insight | `home/HomeScreen.kt` | written; signature dual ring (outer = month used, inner = today vs allowance) |
| Transactions: search, filters (source, category), manual entry, Detected/Manual/Sample badges | `transactions/` | written |
| Analytics: today / 7 days / month, category bars, pace chart, unusual spending with reasons, forecast | `analytics/` | written (on-device statistics only) |
| Budget: income, fixed, savings, fixed/rollover/forecast methods, live preview | `budget/` | written |
| AI assistant | `assistant/` | written, **fully on-device and rule-based**; no LLM, nothing sent anywhere |
| Privacy and security: consent explanation, monitoring toggle + status, data collected/stored/sent, consent switches, clear history, delete my data, policy, security info | `privacy/` | written; lock icon is in the top bar of every main screen |
| Bottom navigation Home / Transactions / Analytics / Budget / Assistant | `SpendWiseApp.kt` | written |

Design: near-black navy, neon green primary, purple secondary, tabular figures for money, sentence-case labels.

## NOT in this build (be aware)
* **Reports screen and PDF export** - the server-side PDF builder exists (`reports/`), but there is no in-app Reports
  screen yet.
* **Real storage**: Room + SQLCipher + Android Keystore. Until then `databaseEncrypted = false` is reported honestly.
* **NotificationListenerService** and the Kotlin port of `notification_filter/parser.py`. Toggling monitoring here only
  records your choice and opens Android's notification-access settings; nothing is read.
* **Backend client, sign-in, logout, server deletion**. The consent switches only record choices.
* Kotlin unit tests (`app/src/test`) mirror the Python budget vectors but have **not been run**.
* No `@Preview` functions, no instrumented/UI tests, no accessibility audit, no tablet layouts.

## Already handled in this source (written, unverified on a device)
`allowBackup=false` plus backup/transfer exclusions; `FLAG_SECURE` in release builds; R8 rule stripping `Log.*` in
release; no third-party analytics or crash reporters; sample data excluded from budget maths unless the user shows it.

## Contract for the next step (data layer)
Implement `TransactionRepository`, `SettingsRepository` and `NotificationAccess` against the encrypted database, port
the parser to Kotlin passing the vectors in `tests/test_parser.py`, add the listener service (off until consent), then
swap `DemoContainer` for the real container in `SpendWiseApplication`. `clearAll()` and `deleteEverything()` must
physically delete rows.
