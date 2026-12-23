# PJ’s Ledger · local recovery

In More → Settings, enable app lock after setting up an Android screen lock. It uses an AndroidX Biometric prompt with device credential fallback. Returning from the background, cold starts and five minutes of inactivity require another unlock. Screen protection is mandatory with app lock and optional otherwise. The lock gates the UI. Room still uses the Android app sandbox. The portable file password is independent of this lock.

## Back up

1. Show amounts and choose **Create encrypted backup**. Enter and confirm a unique long passphrase. Keep it separately in a trusted password manager. There is no password reset.
2. Choose a new file on local storage. Use a different filename for each generation. Keep the last known good copy. The app checks encryption by decrypting in memory, then reads the saved file back. Check the last successful backup time in Auckland time.
3. Preserve a second encrypted copy offline using USB. Verify a restore on an isolated installation before relying on it. Never uninstall the original app or clear storage as a test.
4. Only after explicit approval, verified encrypted files may go into the private repository under the paths in AGENTS.md. There is no automatic upload. A private repository is no protection for plaintext.

CSV is an optional unencrypted per-section export. Keep it local and out of Git. CSV is not a restore format. Stored money is in cents, rates in basis points and epoch days count from 1970-01-01. Blank cells represent missing values.

## Restore

Choose **Restore or import encrypted file** and enter the file password. Compare all section counts and estimated income before confirming replacement. This replaces all 13 Room tables, including historical snapshots. Back up the destination first. A stale preview requires reopening the file. Checks and all writes run before commit. Device preferences and authentication remain local. Re-enable lock on a replacement phone.

Files use Nimbus compact JWE with PBES2-HS512+A256KW, 220,000 iterations, a 16-byte salt and A256GCM. The authenticated content type distinguishes application/pj-ledger-v1+json and application/pj-profile-v1+json. The encrypted file limit is 8 MiB. The complete backup payload has version 1 and all collections in Archive.kt. Never reinterpret an older file silently.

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
