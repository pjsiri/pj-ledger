# PJ's Ledger — backup and recovery

In More → Settings, enable app lock after setting up an Android screen lock. It uses an AndroidX Biometric prompt with device credential fallback. Returning from the background, cold starts and five minutes of inactivity require another unlock. Screen protection is mandatory with app lock and optional otherwise. The lock gates the UI. Room still uses the Android app sandbox. The portable file password is independent of this lock.

## Automatic backups

The published v1.15 APK supports manual backup and restore. The automatic features below require an updated build. Open **More → Backup & Recovery** with amounts visible.

- **Automatic local backup** starts enabled. WorkManager checks daily and **Back up now** checks immediately. Both keep the latest three changed, verified copies in app-private storage. **Restore backup → Local storage** lists these and any pre-restore safety copy. Android Keystore protects the local key. These files are lost on uninstall, storage clearance or device loss. Keep an independent encrypted export.
- **Google Drive** starts disconnected. It uses one encrypted copy in [Drive's hidden app data folder](https://developers.google.com/workspace/drive/api/guides/appdata). Clearing that folder in Drive can destroy the copy. The app uploads a separate encrypted candidate, downloads and verifies it, then publishes it before cleaning up old files. A failed cleanup can temporarily leave extra files until a successful retry.
- Both schedules skip unchanged content and empty ledgers. Android decides the exact run time and may delay work for battery, connectivity or reboot. Reopen Ledger after force-stopping it. Check the status here or allow quiet failure notifications. There are no routine success notifications.
- Wiping financial records leaves existing backups intact. Pause weekly uploads before starting a new ledger. Use one phone for uploads at a time.

## Connect or recover with Google Drive

1. Use a build registered for Drive and a device with Google Play services. Expand **Google Drive → Connect Google account** and approve the app data permission. Wi-Fi is required by default for Drive file transfers. Turn off **Wi-Fi only** to allow other connections.
2. **On a replacement phone**, skip initial setup, connect the same Google account, then select **Restore from Drive**. Enter the original recovery passphrase. Review the date and counts before confirming. You can restore without enabling uploads. Restore before turning on backups to avoid replacing newer data.
3. For uploads, open **Finish setup** in Google Drive or **Manage recovery key** on the backup screen. Choose a unique 16–256 character passphrase, preferably several randomly generated words, and save it in a password manager accessible without this phone. If a backup exists, verify its original passphrase. Ledger wraps the saved passphrase with Android Keystore. There is no reset or recovery service.
4. Select **Back up to Drive** and verify the result. Enable **Automatic backup** for automatic uploads. If access expires, use **Reconnect**. If another device has uploaded, review its backup and verify the passphrase again.
5. **Manage recovery key → Forget passphrase** stops automatic uploads and removes the saved passphrase here. **Disconnect Google account** also unlinks the account and requests revocation. If offline, check Google account permissions afterwards. Neither action requests deletion of the Drive file. Keep the original passphrase.

## Configure a build for Drive

No Google setup is needed for local use. To register your own builds, use one Google Cloud project for all builds that should share the same backup.

1. Enable **Google Drive API** in [Google Cloud Console](https://console.cloud.google.com/apis/library/drive.googleapis.com).
2. Configure Google Auth Platform branding and [audience](https://support.google.com/cloud/answer/15549945). Personal mode, where offered, limits use to the project creator. For an external test audience add the test account. Drive grants in external testing expire after seven days. Configure an appropriate production audience before depending on weekly backups or distributing a build.
3. Under **Data Access** request only `https://www.googleapis.com/auth/drive.appdata`. Under **Clients** create an [Android OAuth client](https://developers.google.com/workspace/guides/create-credentials) for `com.pj.ledger` and the SHA-1 of the APK signing certificate. Register debug and release certificates separately. Use `.\gradlew.bat :app:signingReport` for debug and Android SDK Build Tools `apksigner verify --print-certs path-to-signed.apk` for the actual release. Keep signing keys private.
4. [Google Identity Services](https://developer.android.com/identity/authorization) uses the package and certificate registration. No web client secret, service account key, API key or downloaded JSON goes in the app.
5. Test with fictional records and a separate Google account where permitted. Verify manual upload, unchanged skip, interrupted transfer, revoked access, reconnect, and restore on a clean second installation. Check the restored records, preferences, safety copy and a scheduled upload before relying on it. Never clear the source phone to test recovery.

## Schedules and history

Version 1.10 writes archive payload version 3 inside the existing encrypted envelope. Employment records add optional annual overtime hours as a decimal string. Versions 1 and 2 restore with overtime unset. Days in lieu cash-outs continue to use paid leave records. Use version 1.10 or newer to read a version 3 backup.

Version 1.7 introduced archive payload version 2. It includes the first deposit date and decision history. Version 1 restores with unscheduled goals and empty history. Only a full restore can replace deposit history. A profile import cannot post transactions or arm a schedule. Restoring older balances also rolls back later receipts, so check the next due dates before confirming. Keep a current backup before replacing data.

## Back up

1. Show amounts and choose **Export encrypted file**. Enter and confirm a unique long passphrase. Keep it separately in a trusted password manager. There is no password reset.
2. Choose a new file on local storage. Use a different filename for each generation. Keep the last known good copy. The app checks encryption by decrypting in memory, then reads the saved file back. Check the last successful backup time in Auckland time.
3. Preserve a second encrypted copy offline using USB. Verify a restore on an isolated installation before relying on it. Never uninstall the original app or clear storage as a test.
4. Never commit personal files or backups to Git, even when encrypted.

CSV is an optional unencrypted per-section export. Keep it local and out of Git. CSV is not a restore format. Stored money is in cents, rates in basis points and epoch days count from 1970-01-01. Blank cells represent missing values.

## Restore

Choose **Import backup file** and enter the file password. Compare all section counts and estimated income before confirming replacement. This replaces all 14 Room tables, including historical snapshots and deposit receipts. Back up the destination first. A stale preview requires reopening the file. Checks and all writes run before commit. The app verifies a local safety copy before replacement. If verification or storage fails, the replacement stops. Financial records change in a single Room transaction. Theme, accent and career targets are stored separately in DataStore. If interrupted between these writes, review the settings or use **Before restore**. Security settings, device profile and credentials stay local. Re-enable lock on a replacement phone.

Files use Nimbus compact JWE with PBES2-HS512+A256KW, 220,000 iterations, a 16-byte salt and A256GCM. The authenticated content type distinguishes application/pj-ledger-v1+json and application/pj-profile-v1+json. The encrypted file limit is 8 MiB. The complete backup payload uses version 3 (reading versions 1–3) with all collections in Archive.kt. Never reinterpret an older file silently.

## Profile corrections and starting over (1.2)

The original encrypted file still works. A corrected copy contains normalized records and the original profile for deferred decisions. The optional local tool supports `--normalize` with the debug mapper classes and serialization runtime on its Java classpath. It validates the recommended selection and all mapped records before encryption. Keep both encrypted copies separate.

In More → Backup & Recovery, open the corrected profile. The preview preselects new roles, payroll, current budget rows and non-taxable entries. Proposed entries stay separate. Older expenses, goals and conflicts need individual review. Select all new records only after reviewing the flagged entries. Existing matching rows are skipped. On a repeat import, check the estimated field for older employment. The preview includes monthly expenses and net savings. Save reviewed encrypted copy creates another local file and does not apply changes. Use Review selected changes to merge on this phone.

A wipe is optional. Make a verified backup first. More → Settings → Wipe financial records requires typing WIPE and a second confirmation. It clears all Room financial tables together. Authentication, theme, privacy and external files remain. This is a logical reset, not secure erasure of the device. There is no undo without a backup.

## Original profile migration (1.1)

On the PC the optional tools/SealProfile.java utility uses the same Nimbus library as the app. Select the original instruction text in the local picker, enter a new passphrase privately and keep it separate. The utility extracts the embedded schemaVersion 1 JSON object, encrypts it and verifies a round trip. It keeps the original file unchanged. Only the encrypted copy belongs on the phone in Downloads. No hosted site is needed.

1. If the phone already contains records, make a separate encrypted backup first.
2. In More → Backup & Recovery, show amounts, choose Import backup file and select the encrypted profile. Enter the file passphrase on the device.
3. Before selecting rows, enter the first mortgage payment and earned leave dates if verified. Blank dates defer those entries. Check that any leave is still held. Review the original planning assumptions inside the protected dialog.
4. Review new rows and each conflict. Select linked assets alongside goals. A goal with an unknown contribution requires explicit acceptance of paused contributions. Check old costs for duplicates. The import uses existing annual salaries and on-call intervals. Monthly voluntary loan amounts become annual deductions. Missing balances remain unknown. Hypothetical changes start disabled.
5. Compare the before and after figures. Confirm the merge only if they agree. Reopen the same encrypted file for deferred items. Use the same dates for a consistent preview. Make a fresh backup of the reconciled ledger.

The mapper does not treat estimates, targets, unverified ownership, offers, credit limits or planned spending as actual balances. Retain the encrypted source for unmodelled details. Existing snapshot history is preserved.

## Private profile

Choose **Encrypt a JSON profile** for an existing local JSON object. This preserves the original bytes in an encrypted file without adding records. The original plaintext file remains in place. Keep it outside Git and the project. An arbitrary website export can be preserved this way. Import requires an explicit mapping to the supported contract below. Never paste financial data or passwords into chat.

Open the resulting file via **Import backup file**. A supported profile has integer `profileVersion` 1 and any subset of these arrays. Field names follow the corresponding Room entity constructor. Existing records are matched by stable key only. New records need complete required fields and user approval. For existing records each changed field is opt-in. Missing fields retain current values. An explicit null clears a nullable field. Review dates, statuses, notes, recurring intervals and prior goal or budget assumptions. Identical records are skipped. Keep deferred details in the encrypted original.

| Array | Entity | Key |
| --- | --- | --- |
| jobs | Employment | id |
| payroll | PayrollSettings | id |
| leave | LeaveGrant | id |
| cadences | LeaveCadence | id |
| income | IncomeEntity | id |
| categories | ExpenseCategory | name |
| expenses | Expense | id |
| allocations | AllocationPlan | id |
| debts | Debt | id |
| assets | Asset | id |
| goals | Goal | id |

Amounts use integer cents, or append `Nzd` to the exact monetary field name for decimal NZD, e.g. `centsNzd` or `salaryNzd`. Use one representation only. Fractional cents are rejected. Frequencies and statuses use the enum identifiers in source. Preserve inclusive employment months, distinguish missing from zero, and never create financial values from targets. Snapshots and scenarios are full-backup only. Unknown sections stay in the encrypted source. Unsupported or invalid selected fields must be resolved before merging.

Fictional example

```json
{"profileVersion":1,"assets":[{"id":"example-buffer","name":"Demo buffer","kind":"SAVINGS","centsNzd":"10.25","estimated":false}]}
```

Check the proposed annual gross, confirmed leave, annual take-home, confirmed and potential non-taxable amounts, and average monthly net before confirming. Verify in Income and Overview after import. Confirm disabling a proposed entry does not change payroll. Keep all real reconciliation off Git.
