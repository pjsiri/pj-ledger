# PJ's Ledger development roadmap

Phase 1 foundation checkpoint. The Compose shell, navigation, display preferences, amount masking and backup exclusions are in place. The build, three local tests and three API 37 emulator tests passed. Check layout, accessibility and preference persistence on the S26+ before closing Phase 1. Financial screens are placeholders.
All later phases are planned. Follow AGENTS.md for financial rules, privacy, engineering and phase handoffs. Update this file as work progresses.

## 0 · Project inspection

- Verified the single Compose app, Gradle wrapper, SDK settings, Git exclusions and local baseline. Added contributor guidance and this roadmap.
- Initial full build passed. The only local test is a template example. Lint reported 16 warnings including skipped Lifecycle lint checks. Review compatible upgrades, redundant activity label and unused resources in Phase 1.
- The template enables Android backup with placeholder XML. Address cloud backup and device transfer before sensitive storage. Keep real data out of development builds. No app features implemented.

## 1 · Application foundation

- Keep a single activity and app module. Add compatible Navigation Compose, lifecycle and state dependencies via the catalog as needed. Build the theme, system/light/dark options, shared amount and form components, accessible charts and a global masking convention.
- Proposed bottom bar: Overview, Income, Expenses, Net Worth and More. More opens Goals, Debt, Scenarios and Settings. Provide consistent add/edit actions. Verify portrait layouts, insets, keyboard, back behaviour and accessibility on the S26+.
- Review the merged manifest for internet access and restrict automatic backups across supported Android versions before Phase 2.

## 2 · Data foundation

Introduce Room, exported schemas, migration tests, DAOs, repositories, manual wiring and DataStore preferences. Establish reactive state, NZD cents, frequency conversions, rounding, date handling and JUnit tests. Add feature tables as needed.

## 3 · Income

- Preserve dated employment, promotions and pay changes. Capture employer, title, status, start/end months, base salary, optional hourly rate/hours, on-call amount/frequency and taxable extras. Guard against unintended overlaps. Chart base or regular gross only.
- Track dated non-taxable entries with amount, frequency, notes and confirmed/proposed status. Show baseline and potential totals separately.
- Implement versioned NZ payroll estimates for progressive income tax, capped ACC levy, configurable KiwiSaver, student loan thresholds and voluntary payments, taxable allowances and cash-outs. Verify official rules, effective dates and boundaries.
- Track days in lieu by date, reason, approval, taken, cashed out and remaining. Support configurable recurrence, approval-dependent eligibility (default 12 months) and daily valuation (annual base / 260, overridable). Keep estimates separate from spendable pay.

## 4 · Expenses

Create, edit, pause and delete recurring expenses with category, amount, interval, dates and notes. Seed common household, utilities, food, transport, health, shopping and leisure categories and allow custom ones. Show monthly/yearly equivalents, totals and charts. Preserve missing amounts. Reconcile mortgage payments with Debt in Phase 6.

## 5 · Overview

Use one monthly/yearly selector across reactive net income, included non-taxable subtotal, expenses, savings and savings rate. Add employment history line and spending donut charts, cash flow, assumptions, 12-month outlook and unallocated cash. Integrate net worth, goals and scenario previews as those features land. Avoid fabricated balances.

## 6 · Debt

Share student loan balances with payroll. Project payoff and released take-home pay. Track mortgages, cards, personal loans and other debts. Model original and remaining principal, rates, fixed expiry, term, payments, frequency, extras, amortisation, remaining interest and payoff. Flag insufficient payments and handle rate changes. Keep proposed mortgages separate from ownership.

## 7 · Net worth

Track confirmed and estimated balances for cash, savings, investments, KiwiSaver, property, vehicles and other assets. Reuse debt balances. Show totals, equity and allocation breakdowns. Preserve monthly snapshots, changes and a historical line chart. Gate property and associated debt on ownership confirmation. Connect Overview.

## 8 · Goals

Support multiple savings and investment targets with progress, remaining amount, planned contribution and interval, optional date, completion estimate and optional asset link. Test linking, deletion and allocations. Connect Overview.

## 9 · Scenarios

Combine dated changes to compensation, benefits, days in lieu, expenses, debt, rates, contributions, KiwiSaver and home purchase assumptions. Compare baseline and proposed gross, take-home, non-taxable and total net income, expenses, savings, rate, investments, unallocated cash, debt and payoff dates. Show monthly/yearly differences and direction. Test isolation and deduplication. Add dashboard previews.

## 10 · Security and recovery

- Add optional biometric lock, inactivity/background relocking and optional screenshot and recents protection. Verify global masking including charts and accessibility. Recheck backup policies.
- Use the Storage Access Framework for user-selected portable encrypted password backups. Version and validate exports, confirm replacement, restore atomically, show last successful backup and test wrong passwords, corruption, interruption and replacement-device recovery. Offer optional section CSV exports.
- Implement the private import contract in AGENTS.md with a local picker, private password prompt, authenticated encryption, stable keys, field-level review and atomic Room merge. Preserve unresolved rows in the encrypted profile. Test with fictional fixtures including repeat imports, missing values and rollback. Reconcile privately before migrating. Leave the hosted site unchanged.

### Manual recovery workflow once implemented

1. On the phone select the external source privately, preview and confirm reviewed records. Keep the encrypted original profile separate from subsequent Room backups.
2. Export a password-protected backup to a local location using the system picker. Verify recovery on an isolated installation before relying on it. Store the password separately.
3. Transfer only authenticated ciphertext by USB to the computer. Use `personal/initial-data.json.enc` for the initial encrypted profile and `personal/backups/<date>.enc` for subsequent backups. Never rename plaintext to simulate encryption.
4. For an explicitly authorised manual backup, stage only the exact verified file, inspect staged paths, then commit and push manually. No automatic sync. Keep a separate recoverable offline copy.

## 11 · Private release

Polish UX, accessibility and performance. Run regression, migration and recovery tests. Verify debug and signed release builds, stable application ID, increasing version codes, secure signing-key continuity and an in-place update on the Galaxy S26+. Verify offline use. No Play distribution.
