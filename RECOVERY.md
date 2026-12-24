# PJ’s Ledger · local recovery

In More → Settings, enable app lock after setting up an Android screen lock. It uses an AndroidX Biometric prompt with device credential fallback. Returning from the background, cold starts and five minutes of inactivity require another unlock. Screen protection is mandatory with app lock and optional otherwise. The lock gates the UI. Room still uses the Android app sandbox. The portable file password is independent of this lock.

## Schedules and history

Version 1.10 writes archive payload version 3 inside the existing encrypted envelope. Employment records add optional annual overtime hours as a decimal string. Versions 1 and 2 restore with overtime unset. Days in lieu cash-outs continue to use paid leave records. Use version 1.10 or newer to read a version 3 backup.

Version 1.7 introduced archive payload version 2. It includes the first deposit date and decision history. Version 1 restores with unscheduled goals and empty history. Only a full restore can replace deposit history. A profile import cannot post transactions or arm a schedule. Restoring older balances also rolls back later receipts, so check the next due dates before confirming. Keep a current backup before replacing data.

## Back up

1. Show amounts and choose **Create encrypted backup**. Enter and confirm a unique long passphrase. Keep it separately in a trusted password manager. There is no password reset.
2. Choose a new file on local storage. Use a different filename for each generation. Keep the last known good copy. The app checks encryption by decrypting in memory, then reads the saved file back. Check the last successful backup time in Auckland time.
3. Preserve a second encrypted copy offline using USB. Verify a restore on an isolated installation before relying on it. Never uninstall the original app or clear storage as a test.
4. Only after explicit approval, verified encrypted files may go into the private repository under the paths in AGENTS.md. There is no automatic upload. A private repository is no protection for plaintext.

CSV is an optional unencrypted per-section export. Keep it local and out of Git. CSV is not a restore format. Stored money is in cents, rates in basis points and epoch days count from 1970-01-01. Blank cells represent missing values.

## Restore

Choose **Restore or import encrypted file** and enter the file password. Compare all section counts and estimated income before confirming replacement. This replaces all 14 Room tables, including historical snapshots and deposit receipts. Back up the destination first. A stale preview requires reopening the file. Checks and all writes run before commit. Device preferences and authentication remain local. Re-enable lock on a replacement phone.

Files use Nimbus compact JWE with PBES2-HS512+A256KW, 220,000 iterations, a 16-byte salt and A256GCM. The authenticated content type distinguishes application/pj-ledger-v1+json and application/pj-profile-v1+json. The encrypted file limit is 8 MiB. The complete backup payload uses version 3 (reading versions 1–3) with all collections in Archive.kt. Never reinterpret an older file silently.

## Profile corrections and starting over (1.2)

The original encrypted file still works. A corrected copy contains normalized records and the original profile for deferred decisions. The optional local tool supports `--normalize` with the debug mapper classes and serialization runtime on its Java classpath. It validates the recommended selection and all mapped records before encryption. Keep both encrypted copies separate.

In Settings, open the corrected profile. The preview preselects new roles, payroll, current budget rows and non-taxable entries. Proposed entries stay separate. Older expenses, goals and conflicts need individual review. Select all new records only after reviewing the flagged entries. Existing matching rows are skipped. On a repeat import, check the estimated field for older employment. The preview includes monthly expenses and net savings. Save reviewed encrypted copy creates another local file and does not apply changes. Use Review selected changes to merge on this phone.

A wipe is optional. Make a verified backup first. More → Settings → Wipe financial records requires typing WIPE and a second confirmation. It clears all Room financial tables together. Authentication, theme, privacy and external files remain. This is a logical reset, not secure erasure of the device. There is no undo without a backup.

## Original profile migration (1.1)

On the PC the optional tools/SealProfile.java utility uses the same Nimbus library as the app. Select the original instruction text in the local picker, enter a new passphrase privately and keep it separate. The utility extracts the embedded schemaVersion 1 JSON object, encrypts it and verifies a round trip. It keeps the original file unchanged. Only the encrypted copy belongs on the phone in Downloads. No hosted site is needed.

1. If the phone already contains records, make a separate encrypted backup first.
2. In More → Settings, show amounts, choose Restore or import encrypted file and select the encrypted profile. Enter the file passphrase on the device.
3. Before selecting rows, enter the first mortgage payment and earned leave dates if verified. Blank dates defer those entries. Check that any leave is still held. Review the original planning assumptions inside the protected dialog.
4. Review new rows and each conflict. Select linked assets alongside goals. A goal with an unknown contribution requires explicit acceptance of paused contributions. Check old costs for duplicates. The import uses existing annual salaries and on-call intervals. Monthly voluntary loan amounts become annual deductions. Missing balances remain unknown. Hypothetical changes start disabled.
5. Compare the before and after figures. Confirm the merge only if they agree. Reopen the same encrypted file for deferred items. Use the same dates for a consistent preview. Make a fresh backup of the reconciled ledger.

The mapper does not treat estimates, targets, unverified ownership, offers, credit limits or planned spending as actual balances. Retain the encrypted source for unmodelled details. Existing snapshot history is preserved.

## Private profile

Choose **Encrypt a JSON profile** for an existing local JSON object. This preserves the original bytes in an encrypted file without adding records. The original plaintext file remains in place. Keep it outside Git and the project. An arbitrary website export can be preserved this way. Import requires an explicit mapping to the supported contract below. Never paste financial data or passwords into chat.

Open the resulting file via **Restore or import encrypted file**. A supported profile has integer `profileVersion` 1 and any subset of these arrays. Field names follow the corresponding Room entity constructor. Existing records are matched by stable key only. New records need complete required fields and user approval. For existing records each changed field is opt-in. Missing fields retain current values. An explicit null clears a nullable field. Review dates, statuses, notes, recurring intervals and prior goal or budget assumptions. Identical records are skipped. Keep deferred details in the encrypted original.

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
