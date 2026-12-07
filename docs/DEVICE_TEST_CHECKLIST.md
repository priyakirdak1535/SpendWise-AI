# SpendWise AI — Device Test Checklist

This checklist documents all manual and hardware-dependent verification steps that require a physical Android device or genuine Android hardware environment.

---

## 1. Notification Access Permission Lifecycle
- [ ] **Initial State**: Fresh install. Navigate to *Privacy and Security*. Verify monitoring toggle is OFF and status shows "Waiting for Android notification access."
- [ ] **Explanation Dialog**: Tap the toggle. Confirm the explanation dialog pops up explaining what is read, what is skipped (OTPs/PINs), and that bank balance is never known.
- [ ] **System Settings Transition**: Tap "Continue to Android settings". Verify the OS opens `Settings > Special app access > Notification access`.
- [ ] **Granting Access**: Enable SpendWise AI in system settings. Return to the app. Verify `ON_RESUME` lifecycle event triggers and status automatically updates to "Active. Reading only supported payment apps."
- [ ] **Revocation Handling**: Return to Android system settings and revoke notification access. Switch back to SpendWise AI. Verify monitoring status immediately transitions to "Waiting for Android notification access."
- [ ] **Listener Rebind**: Reboot the phone or force-stop the app. Send a test notification. Verify `SpendWiseNotificationListenerService` automatically rebinds and resumes processing without user intervention.

---

## 2. Real Payment App Notification Testing
Send real test transactions of ₹1 to ₹10 via supported payment apps:
- [ ] **Google Pay (`com.google.android.apps.nbu.paisa.user`)**:
  - Test: Send ₹10 to a friend or merchant.
  - Expected: Parsed as `DEBIT`, ₹10.00, merchant captured, reference hash extracted.
- [ ] **PhonePe (`com.phonepe.app`)**:
  - Test: Paid ₹5 to merchant via QR code.
  - Expected: Parsed as `DEBIT`, ₹5.00, merchant captured.
- [ ] **Paytm (`net.one97.paytm`)**:
  - Test: Paid ₹20 at local store.
  - Expected: Parsed as `DEBIT`, ₹20.00, merchant captured.
- [ ] **CRED (`com.dreamplug.androidapp`)**:
  - Test: CRED UPI payment notification.
  - Expected: Parsed as `DEBIT`, amount captured.
- [ ] **Bank SMS / In-App Notifications (HDFC, ICICI, SBI, Axis, Kotak)**:
  - Test: Standard debit alert.
  - Expected: Parsed as `DEBIT`, amount captured.

### Strict Negative Filtering on Device
- [ ] **OTP / Verification**: Send or trigger an OTP SMS / app alert ("Your OTP is 482910").
  - Expected: Discarded immediately. Zero entries created in database. Zero logs containing OTP digits.
- [ ] **Non-Payment Notifications**: Trigger a chat message in WhatsApp or a marketing notification in Swiggy.
  - Expected: Discarded immediately before inspecting notification extras or body.
- [ ] **Failed / Declined Payments**: Notification containing "Payment failed" or "Transaction declined".
  - Expected: Discarded immediately.
- [ ] **Balance Inquiries**: Notification stating "Available balance ₹25,400".
  - Expected: Discarded immediately. SpendWise AI never records bank balances.
- [ ] **Duplicate Alerts**: Rapidly trigger duplicate notification (or notification updated in notification shade).
  - Expected: Deduped via `ref_hash` and 2-minute time window fingerprint. Exactly 1 transaction recorded.

---

## 3. Hardware-Backed Android Keystore & SQLCipher Inspection
- [ ] **Hardware Key Generation**:
  - Device: Hardware with TEE (Trusted Execution Environment) or StrongBox Keymaster.
  - Verify key is generated inside AndroidKeyStore with `PURPOSE_ENCRYPT | PURPOSE_DECRYPT`, AES-256-GCM, `BLOCK_MODE_GCM`, `ENCRYPTION_PADDING_NONE`.
- [ ] **Physical Database Inspection via ADB**:
  - Connect device via USB debugging:
    ```bash
    adb shell
    run-as com.spendwise.ai
    cd databases
    ls -la
    # Try opening spendwise_local.db with system sqlite3:
    sqlite3 spendwise_local.db "SELECT * FROM transactions;"
    ```
  - Expected: Fails with `Error: file is not a database` (SQLCipher encrypted header).
- [ ] **Raw Hex / String Extraction Test**:
  - Execute:
    ```bash
    strings spendwise_local.db | grep -i "swiggy"
    ```
  - Expected: Zero results. All text, merchants, and metadata are AES-256 ciphertext.
- [ ] **Passphrase Preservation Across Restarts**:
  - Force quit the app (`adb shell am force-stop com.spendwise.ai`). Re-open app.
  - Expected: App unwraps passphrase via Keystore and opens database seamlessly.

---

## 4. OEM Battery Optimization & Background Execution
- [ ] **Background Execution**:
  - Lock device for 30 minutes with screen off (Doze mode).
  - Send a payment. Turn screen on.
  - Expected: Transaction is recorded upon arrival without needing the user to keep the app open in foreground.
- [ ] **OEM Power Manager Whitelisting**:
  - Check OEM-specific battery management on Xiaomi (MIUI/HyperOS AutoStart), Samsung (Sleeping Apps whitelist), OnePlus (Battery Optimization).
  - Ensure documentation instructs users how to whitelist SpendWise AI if aggressive battery killing drops listener service.

---

## 5. Backup & Cloud Device Transfer Exclusion
- [ ] **ADB Backup Exclusion**:
  - Execute:
    ```bash
    adb backup -f spendwise_backup.ab -apk com.spendwise.ai
    ```
  - Expected: Backup aborts or produces empty backup file because `android:allowBackup="false"` and `android:fullBackupContent="false"` are declared in `AndroidManifest.xml`.
- [ ] **Google Drive Android Backup Exclusion**:
  - Inspect Google Drive Device Backups on phone. Verify SpendWise AI app data is excluded from automated cloud snapshots.

---

## 6. Window Security & Screenshot Blocking (`FLAG_SECURE`)
- [ ] **Screenshot Attempt**:
  - Install release build or build with `FLAG_SECURE` enabled.
  - Attempt to take a screenshot via Volume Down + Power.
  - Expected: Toast appears: *"Can't take screenshot due to security policy."*
- [ ] **Recent Apps Recents Preview**:
  - Swipe up into Android Recent Apps Overview.
  - Expected: App preview is obscured (blank black screen), preventing financial summaries from leaking to spectators or screen recordings.

---

## 7. Account Deletion & Cryptographic Sanitization
- [ ] **Delete All Data Action**:
  - In *Privacy and Security*, tap *Delete my data*.
  - Confirm dialog.
  - Expected:
    1. All rows deleted from Room database.
    2. Database file vacuumed (`VACUUM` executed) and freed pages zeroed (`PRAGMA secure_delete = ON`).
    3. `KeyStoreManager` deletes master wrapped key.
    4. Database file deleted.
    5. Monitoring switch reset to OFF.
    6. Consent flags reset to default (OFF).

