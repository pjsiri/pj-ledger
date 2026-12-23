# PJ's Ledger development roadmap

Phases 1–10 implemented. Personal migration, physical security checks and Phase 11 release work remain open. Phase 1 app shell verified. The Compose shell, navigation, display preferences, amount masking and backup exclusions are in place. The build, three local tests and four API 37 emulator tests passed. Emulator checks confirmed that dark mode and masking survive a cold start. Verified single-line tabs at 100% and 150% font scale with full accessibility names. On the Galaxy S26+ (API 37), verified portrait bounds and accessibility labels, hidden amount descriptions, navigation and cold-start persistence of dark mode and privacy. Restored system theme and visible amounts. Manual TalkBack listening remains open. Financial screens were placeholders at the end of Phase 1.
All later phases are planned. Follow AGENTS.md for financial rules, privacy, engineering and phase handoffs. Update this file as work progresses.

## 0 · Project inspection

- Verified the single Compose app, Gradle wrapper, SDK settings, Git exclusions and local baseline. Added contributor guidance and this roadmap.
- Initial full build passed. The only local test is a template example. Lint reported 16 warnings including skipped Lifecycle lint checks. Review compatible upgrades, redundant activity label and unused resources in Phase 1.
- The template enables Android backup with placeholder XML. Address cloud backup and device transfer before sensitive storage. Keep real data out of development builds. No app features implemented.

## 1 · Application foundation

- Keep a single activity and app module. Add compatible Navigation Compose, lifecycle and state dependencies via the catalog as needed. Build the theme, system/light/dark options, shared amount and form components, accessible charts and a global masking convention.
- The bottom bar shows Overview, Income, Expenses, Net Worth and More. When space is tight, the visible labels shorten to Home, Costs and Worth where needed. More opens Goals, Debt, Scenarios and Settings. Verify keyboard handling and consistent add/edit actions when the first forms arrive.
- Review the merged manifest for internet access and restrict automatic backups across supported Android versions before Phase 2.

## 2 · Data foundation

- LedgerApplication supplies DataStore display preferences and a lazy Room income repository. No startup seeding or private imports. The first table stores recurring non-taxable income. Add other tables alongside their features.
- Room exports schemas under app/schemas. Version 1 is the development baseline. Version 2 adds nullable notes via automatic migration. Both were created during Phase 2.
- Pure Kotlin planning uses exact NZD conversion, fractional annual rates, inclusive Auckland dates and confirmed-only totals by default. Wire these into the UI in Phase 3.
- Full build, nine local tests and six API 37 emulator tests passed, including a continuous Room observer and migration of a fictional record. The Phase 2 build has not been installed on the S26+.

## 3 · Income

Implemented in the Income tab with Room schema 3. The full build, 15 JVM tests and 8 API 37 emulator tests passed, including migration from schemas 1 and 2 and rollback of overlapping pay changes. A fictional employment record and payroll settings survived a cold start. S26+ verification is pending for this phase.

Use Employment → New compensation to preserve earlier rates. Save payroll assumptions to activate estimates. Only the 2026–27 NZ tax year is configured. These are annual main-job estimates using current rates, without tax credits, secondary jobs or pay-period withholding. Enter gross employer contributions before ESCT. Whole-day grants support one confirmed payment per entry. Split days between records for distinct payments. Recurrence is an annual projection only. Reuse the payroll loan balance in Phase 6. Overview integration remains in Phase 5.

- Preserve dated employment, promotions and pay changes. Capture employer, title, status, start/end months, base salary, optional hourly rate/hours, on-call amount/frequency and taxable extras. Guard against unintended overlaps. Chart base or regular gross only.
- Track dated non-taxable entries with amount, frequency, notes and confirmed/proposed status. Show baseline and potential totals separately.
- Implement versioned NZ payroll estimates for progressive income tax, capped ACC levy, configurable KiwiSaver, student loan thresholds and voluntary payments, taxable allowances and cash-outs. Verify official rules, effective dates and boundaries.
- Track days in lieu by date, reason, approval, taken, cashed out and remaining. Support configurable recurrence, approval-dependent eligibility (default 12 months) and daily valuation (annual base / 260, overridable). Keep estimates separate from spendable pay.

## 4 · Expenses

Implemented recurring expense editing, pause/resume, confirmed deletion, 16 built-in categories, persistent custom categories, monthly and yearly plans, and accessible category bars. Room schema 4 adds expense and category tables. Full build, 20 JVM tests and 10 API 37 emulator tests passed. Physical S26+ verification is pending.

For Overview use the complete active total. Mark incomplete plans with missing payments. Keep savings and investment allocations separate. Mortgage payments are entered manually until Phase 6, when existing entries must be reconciled with Debt to avoid duplication.

## 5 · Overview

Implemented reactive monthly and yearly cash flow, savings rate, employment history, category donut, planning assumptions and 12 monthly snapshots. Room schema 5 stores optional monthly investment and cash targets. Both amounts must be set for unallocated cash. Phase 8 reconciles these aggregate targets with goal contributions.

The outlook shows current and next 11 monthly run rates, excluding past leave payouts from future estimates. Payroll is unavailable beyond verified tax years. Loan balances remain fixed until Phase 6. Add net worth, goals and scenario previews in their respective phases. Full build, 25 local tests and 11 API 37 emulator tests passed. Physical S26+ verification remains pending.

## 6 · Debt

- More → Debt now shares the payroll student loan and manages mortgages, credit cards, personal loans and other debts. Room schema 6 adds debts with unique optional expense links. Linking replaces the manual cost in the plan. Unlinking restores it.
- Estimates use equal interest periods with half-even cent rounding, no fees and an optional rate change after expiry. Refresh balances and due dates manually. Schedules stop at payoff, insufficient payments or 100 years. Planned spending continues until updated or cleared.
- Student estimates assume interest-free borrowing and constant regular pay for payoff timing. Overview rolls forward a separate monthly student balance within supported payroll years. No projection updates actual balances.
- Full build, 32 JVM and 13 API 37 emulator tests passed. Physical S26+ checks pending. In Phase 7 reuse current balances, exclude proposed mortgages and preserve snapshots.

## 7 · Net worth

Room schema 7 adds assets and immutable monthly snapshots. Net Worth and Overview share current totals. The Assets and Liabilities tabs include category breakdowns and reuse debt and payroll balances. Estimated asset values are marked. Unknown included values prevent a complete total or snapshot. Link one mortgage per property or explicitly confirm ownership without a mortgage.

Save a monthly snapshot manually in History. The chart appears with two saved months. The full build, 37 local tests and 16 API 37 emulator tests passed. Physical S26+ checks remain open. Reuse asset IDs when adding Goals.

## 8 · Goals

Room schema 8 adds cash and investment goals. More → Goals supports manual or linked progress, target dates, recurring contributions, percentage, remaining amount and estimated completion. Overview previews up to three goals. One current asset can supply one balance. Unlink before deleting an asset. Deleting a goal preserves the asset.

Estimates assume the first payment one interval from today, no growth and a final partial payment. Contributions continue in the spending plan until edited. Each allocation uses the larger of the Overview target and summed goal contributions for that category. Missing Overview targets keep unallocated cash unknown.

## 9 · Scenarios

Room schema 9 saves individual dated changes. More → Scenarios combines session selections and compares monthly or annual income, costs, savings, rates, investments, unallocated cash, balances and payoff dates. Overview previews savings and unallocated cash. Reset or restart the app process to clear selections.

Compare run rates at the chosen date with recorded balances held constant until that date. Simulated pay uses existing verified payroll years. Salary overrides apply to the active role. Expense replacements retain the original cadence. Create proposed benefits in Income and proposed borrowing in Debt first. The hypothetical KiwiSaver deposit reduces the asset and borrowing once and retains the regular payment. Home purchase simulations do not record ownership. Rate overrides replace future resets.

Phases 8 and 9 passed the full build, 43 local tests and 18 API 37 emulator tests including migrations through schema 9. Lint reported 14 dependency version warnings and zero errors. On the Galaxy S26+, check linked progress, combined scenarios, privacy and editor keyboard handling using fictional records.

## 10 · Security and recovery

- Add optional biometric lock, inactivity/background relocking and optional screenshot and recents protection. Verify global masking including charts and accessibility. Recheck backup policies.
- Use the Storage Access Framework for user-selected portable encrypted password backups. Version and validate exports, confirm replacement, restore atomically, show last successful backup and test wrong passwords, corruption, interruption and replacement-device recovery. Offer optional section CSV exports.
- Implement the private import contract in AGENTS.md with a local picker, private password prompt, authenticated encryption, stable keys, field-level review and atomic Room merge. Preserve unresolved rows in the encrypted profile. Test with fictional fixtures including repeat imports, missing values and rollback. Reconcile privately before migrating. Leave the hosted site unchanged.

### Implementation status

Optional AndroidX Biometric or device-credential gate, idle and background locking, protected windows and local-only document selection are available in Settings. Existing cloud and transfer exclusions remain. Encrypted backups cover all 13 Room tables. Screen and authentication preferences remain on the device. The app checks the written bytes before recording the backup time. CSV is explicitly unencrypted.

See [RECOVERY.md](RECOVERY.md) for standard JWE files, profile mapping, opt-in field conflicts and restore checks. Unmapped website exports require conversion to the documented contract. No personal inputs used or uploaded. Before using real records, verify credentials, idle timeout, local picker and recovery on the S26+ with fictional data and a separate test installation.

Full build passed with 47 local tests, 20 API 37 emulator tests, zero lint errors and 17 dependency warnings. A fresh in-memory database recovered the encrypted fixture. A forced insert failure rolled back the entire transaction. Verified the secure window flag and backup form on the emulator. Device authentication, real storage providers and physical phone recovery remain to be checked.

### Manual recovery workflow

1. On the phone select the external source privately, preview and confirm reviewed records. Keep the encrypted original profile separate from subsequent Room backups.
2. Export a password-protected backup to a local location using the system picker. Verify recovery on an isolated installation before relying on it. Store the password separately.
3. Transfer only authenticated ciphertext by USB to the computer. Use `personal/initial-data.json.enc` for the initial encrypted profile and `personal/backups/<date>.enc` for subsequent backups. Never rename plaintext to simulate encryption.
4. For an explicitly authorised manual backup, stage only the exact verified file, inspect staged paths, then commit and push manually. No automatic sync. Keep a separate recoverable offline copy.

## 11 · Private release

Polish UX, accessibility and performance. Run regression, migration and recovery tests. Verify debug and signed release builds, stable application ID, increasing version codes, secure signing-key continuity and an in-place update on the Galaxy S26+. Verify offline use. No Play distribution.
