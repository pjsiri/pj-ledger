# PJ’s Ledger

A private, single-user, **100% offline** Android personal finance ledger built with Kotlin, Jetpack Compose, Material 3, Room, and DataStore.

Designed for New Zealand personal finance (`NZD`, `en-NZ`, `Pacific/Auckland`, 24-hour time) with zero accounts, zero cloud services, zero analytics, and **no `INTERNET` permission**.

## Screenshots

*All screenshots below use fictional NZD demo data.*

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/overview.png" width="240" alt="Overview screen" /><br /><sub><b>Overview</b> · Cash flow &amp; goals</sub></td>
    <td align="center"><img src="docs/screenshots/income.png" width="240" alt="Income screen" /><br /><sub><b>Income</b> · Take-home &amp; NZ payroll</sub></td>
    <td align="center"><img src="docs/screenshots/career.png" width="240" alt="Career screen" /><br /><sub><b>Career</b> · Compensation timeline</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/expenses.png" width="240" alt="Expenses screen" /><br /><sub><b>Expenses</b> · Bills &amp; categories</sub></td>
    <td align="center"><img src="docs/screenshots/net-worth.png" width="240" alt="Net Worth screen" /><br /><sub><b>Net Worth</b> · Assets &amp; liabilities</sub></td>
    <td align="center"><img src="docs/screenshots/net-worth-history.png" width="240" alt="Net Worth History screen" /><br /><sub><b>History</b> · Monthly snapshots</sub></td>
  </tr>
</table>

## Features

- **Overview:** Monthly and yearly cash flow, savings rate, unallocated cash, allocation targets & goal contributions editor, interactive category spending breakdown, career sparkline, 12-month savings outlook, upcoming bills, and a *Needs attention* checklist.
- **Income & NZ Payroll:** Dated employment history (promotions, gaps, estimated flags), regular gross vs total compensation, optional 1.5× annual overtime, dated non-taxable entries (confirmed vs proposed), days in lieu grants & accrual projections, and versioned NZ payroll estimates for **1 April 2026 – 31 March 2028** (progressive income tax, capped ACC earners’ levy, employee/employer KiwiSaver kept separate, student loan threshold & voluntary repayments).
- **Expenses:** Active, paused, upcoming, and ended recurring bills with flexible intervals (`weekly`, `fortnightly`, `monthly`, `quarterly`, `yearly`, or every *N* periods), category breakdown, missing-amount tracking, and debt-linked expense suppression (original bill preserved).
- **Debt:** Mortgages, credit cards, personal loans, other debts, and shared student loan balance from payroll settings; amortisation & payoff estimates, fixed-rate resets, full repayment schedule modal, and a scrubbable 12-month debt outlook chart (proposed mortgages excluded from current liabilities).
- **Net Worth & Investments:** Current assets and liabilities, outright/mortgage-linked property rules, incomplete-balance labelling, immutable monthly snapshots with trend chart, and a dedicated Investments view sharing balances with Net Worth.
- **Savings Goals:** Cash and investment goals linked to assets (one-to-one) or manual progress, completion estimates, opt-in Auckland deposit schedules, explicit `Add` / `Included` / `Skip` confirmation receipts, and preserved history.
- **Scenarios:** Session-only hypothetical comparisons (pay raises, expense changes, KiwiSaver rate, student loan payoff, mortgage purchase, KiwiSaver withdrawal) with an explicit, atomic, re-verified **Apply** confirmation flow.
- **Appearance & Themes:** System / Light / Dark mode plus a persistent accent colour picker (`Default` violet/lavender, `Wine`, `Emerald`, `Blue`, `Lavender`, `Rose`, `Amber`, `Monochrome`) with instant switching, WCAG AA contrast, reset to default, and invariant semantic colours (income teal, expense/warning amber, error red).
- **Privacy, Security & Recovery:** Global amount-masking mode (including charts and TalkBack semantics), optional biometric / device-credential app lock with 5-minute idle & background relock, screenshot/recents protection with temporary **Super Admin** session approval, full Android backup/device-transfer exclusions, local-only profile name & photo thumbnail, password-protected **Nimbus compact JWE** backup/restore (`v3`, reading `v1–v3`), profile import review, optional CSV export, and guarded data reset.
- **First-Run Setup:** Skippable offline onboarding flow on fresh installs (bypassed on upgrades and resumable from Settings).

## Architecture

- Single `:app` module, single `MainActivity` (`FragmentActivity` for `BiometricPrompt`), manual dependency injection in `LedgerApplication`.
- Package layout under `com.pj.ledger`:
  - `data/local/` — Room database (schema v12, auto-migrations `1 → 12`, exported JSON schemas under `app/schemas/`), DAOs, and entities.
  - `data/repository/` — Reactive repositories backed by Room and atomic transactions.
  - `data/preferences/` — DataStore settings (theme, accent, privacy, lock, setup state, local profile).
  - `data/backup/` — Portable JWE encryption, archive v1–v3 codec, CSV export, and profile review/merge.
  - `domain/model/` & `domain/calculator/` — Pure Kotlin financial logic using `Long` cents, `BigDecimal`, and explicit `HALF_EVEN` rounding.
  - `ui/` — `theme`, `components`, `navigation`, and feature screens (`overview`, `income`, `expenses`, `goals`, `debt`, `networth`, `scenarios`, `settings`, `setup`) with co-located ViewModels.

## Financial & Privacy Guarantees

- **Money representation:** All monetary values are stored as `Long` cents (fractional-cent input rejected, overflow-checked). Recurring planning combines exact fractional annual rates before rounding.
- **Offline by design:** No `INTERNET` permission in the merged manifest; `android:allowBackup="false"` with explicit exclusions in `backup_rules.xml` and `data_extraction_rules.xml`.
- **Portable encrypted backups:** Nimbus compact JWE (`PBES2-HS512+A256KW`, 220,000 iterations, 16-byte salt, `A256GCM`) that restores on a replacement phone with only the file passphrase — no original Keystore or external service needed.
- **No personal data in Git:** `.gitignore` blocks plaintext records, exports, databases, `local.properties`, and signing material. All tests and docs use fictional examples only.

## Build & Verification

Requires Android Studio (or Gradle wrapper `9.6.0` with SHA-256 verification), a Gradle daemon JDK `25` (configured in `gradle/gradle-daemon-jvm.properties`; launcher tested on JDK `21.0.4`, bytecode target Java `11`), and Android SDK `37` (`compileSdk 37` minor `1`, `minSdk 28`, `targetSdk 37`).

```powershell
# Full build: compiles debug & release, runs lint and JVM unit tests
.\gradlew.bat build

# Focused unit tests only
.\gradlew.bat :app:testDebugUnitTest

# Debug and release lint checks
.\gradlew.bat :app:lintDebug :app:lintVitalRelease

# Build release APK (unsigned unless configured locally outside Git)
.\gradlew.bat :app:assembleRelease
```

The current release configuration targets:
- **Application ID / namespace:** `com.pj.ledger`
- **Version:** `1.15` (`versionCode 18`)
- **Gradle stack:** Gradle `9.6.0`, AGP `9.5.3`, Kotlin `2.5.0`, KSP `2.3.16`, Compose BOM `2026.12.00` (Material 3 `1.5.0`), Activity Compose `1.13.1`, Core KTX `1.20.0`, Lifecycle `2.11.1`, Room `2.8.5`, Navigation Compose `2.10.2`, DataStore `1.3.0`, Biometric `1.4.0`, Fragment `1.9.2`, Nimbus JOSE+JWT `10.11.1`, kotlinx-serialization `1.13.0`.

## Private Release & Signing

This app is distributed privately as a signed APK — not via Google Play:

1. Keep your release keystore and credentials **outside Git** (e.g., passed via local environment variables or an ignored signing properties file).
2. Verify an in-place upgrade over the previous signed build **without uninstalling or clearing data** so Room migrations (`1 → 12`) and DataStore preferences stay intact.
3. Confirm a fictional encrypted backup restores cleanly onto an isolated installation before relying on it.
4. Keep `app/schemas/` checked into Git and never enable destructive migrations in production.

## Android Developer Verification Registration

The private release is registered for Android Developer Verification through the **free-of-charge limited-distribution Android Developer Console account** (December 2026):

- **Registered package:** `com.pj.ledger`
- **Release certificate SHA-256 fingerprint:** `298331841c1149e5d4acaf8fd8f20cbd0d3004b556b958e87200531f5828cef8` (public certificate metadata; the private release key and credentials remain outside Git)
- **Authorised device:** the owner’s Samsung Galaxy S26+ was added and confirmed via QR code. Device identifiers stay only in the console, not in this repository.
- The limited-distribution account allows up to 50 authorised devices. Additional certified devices must be added in Android Developer Console before installing registered packages on them.
- No separate identity verification was required for this limited-distribution setup at registration time.
- Future releases must keep application ID `com.pj.ledger` and the same release signing key/fingerprint unless the Android Developer Console registration is updated first. Normal version updates do not require re-registration.

See [RECOVERY.md](RECOVERY.md) for backup, restore, and profile-import details, [ROADMAP.md](ROADMAP.md) for phase history and release checks, and [AGENTS.md](AGENTS.md) for engineering invariants.

## Note on Payroll Rules

`Payroll.kt` includes rules for **1 April 2026 – 31 March 2028** based on official Inland Revenue and ACC sources linked in code. These are annual main-job planning estimates without tax credits, secondary jobs, or pay-period withholding. Verify and add a new rule set before using estimates beyond 31 March 2028.
