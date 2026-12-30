# PJ's Ledger development roadmap

Phases 1–10 implemented. Phase 11 is in progress. Continue independently of the former website. Phase 1 app shell verified. The Compose shell, navigation, display preferences, amount masking and backup exclusions are in place. The build, three local tests and four API 37 emulator tests passed. Emulator checks confirmed that dark mode and masking survive a cold start. Verified single-line tabs at 100% and 150% font scale with full accessibility names. On the test phone (API 37), verified portrait bounds and accessibility labels, hidden amount descriptions, navigation and cold-start persistence of dark mode and privacy. Restored system theme and visible amounts. Manual TalkBack listening remains open. Financial screens were placeholders at the end of Phase 1.
All later phases are planned. Follow AGENTS.md for financial rules, privacy, engineering and phase handoffs. Update this file as work progresses.

## Automated recovery · v1.16 (19)

- Added daily WorkManager checks, three verified encrypted local copies, manual backup, optional weekly Wi-Fi Drive backup and review before restore. One additional safety copy protects pre-restore records. The app still works offline. Drive is the only authorised network integration.
- Snapshot format 1 carries schema 12, archive v3, timestamp, theme, accent and career targets. Standalone v1–v3 files remain readable. See [recovery setup](RECOVERY.md).
- More groups Goals, Investments, Debt and Scenarios separately from Backup & Recovery and Settings. Backup & Recovery opens directly from More with separate Local storage and Google Drive details. The latest success includes manual exports. Setup and verified backups have separate indicators.
- Isolated tests cover local storage, Keystore, restore failure, migrations and simulated Drive replacement. The disposable emulator retained scheduled work across reboot. Live Drive recovery on a second installation and Samsung background scheduling remain manual checks.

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
- Full build, nine local tests and six API 37 emulator tests passed, including a continuous Room observer and migration of a fictional record. The Phase 2 build has not been installed on the test phone.

## 3 · Income

Implemented in the Income tab with Room schema 3. The full build, 15 JVM tests and 8 API 37 emulator tests passed, including migration from schemas 1 and 2 and rollback of overlapping pay changes. A fictional employment record and payroll settings survived a cold start. Device verification is pending for this phase.

Use Employment → New compensation to preserve earlier rates. Save payroll assumptions to activate estimates. Only the 2026–27 NZ tax year is configured. These are annual main-job estimates using current rates, without tax credits, secondary jobs or pay-period withholding. Enter gross employer contributions before ESCT. Whole-day grants support one confirmed payment per entry. Split days between records for distinct payments. Recurrence is an annual projection only. Reuse the payroll loan balance in Phase 6. Overview integration remains in Phase 5.

- Preserve dated employment, promotions and pay changes. Capture employer, title, status, start/end months, base salary, optional hourly rate/hours, on-call amount/frequency and taxable extras. Guard against unintended overlaps. Chart base or regular gross only.
- Track dated non-taxable entries with amount, frequency, notes and confirmed/proposed status. Show baseline and potential totals separately.
- Implement versioned NZ payroll estimates for progressive income tax, capped ACC levy, configurable KiwiSaver, student loan thresholds and voluntary payments, taxable allowances and cash-outs. Verify official rules, effective dates and boundaries.
- Track days in lieu by date, reason, approval, taken, cashed out and remaining. Support configurable recurrence, approval-dependent eligibility (default 12 months) and daily valuation (annual base / 260, overridable). Keep estimates separate from spendable pay.

## 4 · Expenses

Implemented recurring expense editing, pause/resume, confirmed deletion, 16 built-in categories, persistent custom categories, monthly and yearly plans, and accessible category bars. Room schema 4 adds expense and category tables. Full build, 20 JVM tests and 10 API 37 emulator tests passed. Physical device verification is pending.

For Overview use the complete active total. Mark incomplete plans with missing payments. Keep savings and investment allocations separate. Mortgage payments are entered manually until Phase 6, when existing entries must be reconciled with Debt to avoid duplication.

## 5 · Overview

Implemented reactive monthly and yearly cash flow, savings rate, employment history, category donut, planning assumptions and 12 monthly snapshots. Room schema 5 stores optional monthly investment and cash targets. Unset amounts default to zero. Phase 8 reconciles these aggregate targets with goal contributions.

The outlook shows current and next 11 monthly run rates, excluding past leave payouts from future estimates. Payroll is unavailable beyond verified tax years. Loan balances remain fixed until Phase 6. Add net worth, goals and scenario previews in their respective phases. Full build, 25 local tests and 11 API 37 emulator tests passed. Physical device verification remains pending.

## 6 · Debt

- More → Debt now shares the payroll student loan and manages mortgages, credit cards, personal loans and other debts. Room schema 6 adds debts with unique optional expense links. Linking replaces the manual cost in the plan. Unlinking restores it.
- Estimates use equal interest periods with half-even cent rounding, no fees and an optional rate change after expiry. Refresh balances and due dates manually. Schedules stop at payoff, insufficient payments or 100 years. Planned spending continues until updated or cleared.
- Student estimates assume interest-free borrowing and constant regular pay for payoff timing. Overview rolls forward a separate monthly student balance within supported payroll years. No projection updates actual balances.
- Full build, 32 JVM and 13 API 37 emulator tests passed. Physical device checks pending. In Phase 7 reuse current balances, exclude proposed mortgages and preserve snapshots.

## 7 · Net worth

Room schema 7 adds assets and immutable monthly snapshots. Net Worth and Overview share current totals. The Assets and Liabilities tabs include category breakdowns and reuse debt and payroll balances. Estimated asset values are marked. Unknown included values prevent a complete total or snapshot. Link one mortgage per property or explicitly confirm ownership without a mortgage.

Save a monthly snapshot manually in History. The chart appears with two saved months. The full build, 37 local tests and 16 API 37 emulator tests passed. Physical device checks remain open. Reuse asset IDs when adding Goals.

## 8 · Goals

Room schema 8 adds cash and investment goals. More → Goals supports manual or linked progress, target dates, recurring contributions, percentage, remaining amount and estimated completion. Overview previews up to three goals. One current asset can supply one balance. Unlink before deleting an asset. Deleting a goal preserves the asset.

Undated estimates assume a first payment one interval from today. Dated estimates use the next scheduled occurrence on or after today and exclude processed dates. No growth is assumed. Contributions continue in the spending plan until edited. Each allocation uses the larger of the Overview target and summed goal contributions for that category. Existing goal commitments still apply when Overview targets are unset.

## 9 · Scenarios

Room schema 9 saves individual dated changes. More → Scenarios combines session selections and compares monthly or annual income, costs, savings, rates, investments, unallocated cash, balances and payoff dates. Overview previews savings and unallocated cash. Reset or restart the app process to clear selections.

Compare run rates at the chosen date with recorded balances held constant until that date. Simulated pay uses existing verified payroll years. Salary overrides apply to the active role. Expense replacements retain the original cadence. Create proposed benefits in Income and proposed borrowing in Debt first. The hypothetical KiwiSaver deposit reduces the asset and borrowing once and retains the regular payment. Home purchase simulations do not record ownership. Rate overrides replace future resets.

Phases 8 and 9 passed the full build, 43 local tests and 18 API 37 emulator tests including migrations through schema 9. Lint reported 14 dependency version warnings and zero errors. On the test phone, check linked progress, combined scenarios, privacy and editor keyboard handling using fictional records.

## 10 · Security and recovery

- Add optional biometric lock, inactivity/background relocking and optional screenshot and recents protection. Verify global masking including charts and accessibility. Recheck backup policies.
- Use the Storage Access Framework for user-selected portable encrypted password backups. Version and validate exports, confirm replacement, restore atomically, show last successful backup and test wrong passwords, corruption, interruption and replacement-device recovery. Offer optional section CSV exports.
- Implement the private import contract in AGENTS.md with a local picker, private password prompt, authenticated encryption, stable keys, field-level review and atomic Room merge. Preserve unresolved rows in the encrypted profile. Test with fictional fixtures including repeat imports, missing values and rollback. Reconcile privately before migrating. Leave the hosted site unchanged.

### Implementation status

Optional AndroidX Biometric or device-credential gate, idle and background locking, protected windows and local-only document selection are available in Settings. Existing cloud and transfer exclusions remain. Encrypted backups cover all 14 Room tables. Screen and authentication preferences remain on the device. The app checks the written bytes before recording the backup time. CSV is explicitly unencrypted.

See [RECOVERY.md](RECOVERY.md) for standard JWE files, profile mapping, opt-in field conflicts and restore checks. Unmapped website exports require conversion to the documented contract. No personal inputs used or uploaded. Before using real records, verify credentials, idle timeout, local picker and recovery on the test phone with fictional data and a separate test installation.

Full build passed with 47 local tests, 20 API 37 emulator tests, zero lint errors and 17 dependency warnings. A fresh in-memory database recovered the encrypted fixture. A forced insert failure rolled back the entire transaction. Verified the secure window flag and backup form on the emulator. Device authentication, real storage providers and physical phone recovery remain to be checked.

### Manual recovery workflow

1. On the phone select the external source privately, preview and confirm reviewed records. Keep the encrypted original profile separate from subsequent Room backups.
2. Export a password-protected backup to a local location using the system picker. Verify recovery on an isolated installation before relying on it. Store the password separately.
3. Keep encrypted profiles and backups outside the repository, including any copies transferred by USB. Never commit or push personal files, even when encrypted.
4. Keep a second recoverable offline copy in a separate location.

## 11 · Private release

### 11.2 · Financial quality of life

Version 1.7 (9) adds opt-in Auckland deposit dates, explicit confirmation and history, upcoming payments, goal projections and an in-app monthly snapshot reminder. Needs attention highlights incomplete records on the device. Room 11 preserves existing goals with no schedule until a date is set. Existing recurring planning amounts remain active without a date. A future first date delays the per-goal allocation until then. Monthly targets remain independent. Bill dates use recorded start dates or debt due dates as planning anchors. Manual progress and linked assets require a known balance before a deposit can be applied.

The 1.7 build passed 54 local tests and 30 API 37 emulator tests across the main and focused runs, including migration from Room 10, encrypted recovery, rollback, privacy and date selection. Private imported values require owner review on the device.

### 11.3 · Reliability and first-run setup

Version 1.8 (10) offers optional offline setup on a fresh install. Enter a local display name, use the regular editors for income, payroll, expenses, debts, balances and goals, or restore an encrypted backup. No account or email is required. Each Save persists immediately. Skip individual steps or finish later and resume under Settings. Review shows gaps and links back to editors. Existing installations bypass the welcome flow. More omits the privacy action. Employment history supports scrubbing along steep segments from a marker.

Version 1.9 (11) handles legacy bullet and dash job labels in the editor. Add employment offers a new role or a compensation change for the current job. Scenario previews compare monthly or yearly net income with savings, unallocated cash and optional detail. Apply requires individual confirmation against current records. Future changes stay hypothetical. Applying salary changes uses the current Auckland month. Prior leave payouts require manual review. A confirmed change removes its scenario in the same transaction.

Version 1.10 (12) repairs legacy employer and title fields on upgrade, including middle dots and misspelled placeholders. Employment history offers Base and Total comp. Optional annual overtime uses time and a half. Paid days in lieu come from dated leave records. Archive v3 retains overtime hours and accepts older backups.

Version 1.11 (13) adds a local profile header on More and a photo picker in Settings. Super Admin requests the device PIN, password or pattern each time. App lock forces screenshots off and disabling the lock leaves protection on until explicitly changed. Employment cards record and edit leave by earned month using the existing Days in lieu records. Debt charts current liabilities through the next 12 months, excluding proposed mortgages. Stale or insufficient repayment schedules require review before displaying a projection.

Version 1.12 (14) adds horizontal debt chart scrubbing and removes the redundant More heading. Super Admin accepts biometrics or the same device credential fallback as app unlock. With app lock enabled, screenshot approval lasts only until backgrounding, manual lock or timeout. The app lock screen, setup and Super Admin stay protected. With app lock disabled the preference is persistent.

Version 1.13 (15) keeps the theme selector visible and groups Settings into Profile & setup, Security, Backup and recovery, and Data tools. Open one section at a time. Reset is separated from ordinary backup and restore.

### 11.7 · Dashboard typography and visual polish

- Overview opens the cumulative outlook from projected savings. Drag horizontally or tap to inspect a month in the outlook or Net Worth history. The outlook lists exclusions inline without a separate planning assumptions row on Overview. The grouped details retain missing-cost and bill-date warnings. Net Worth groups asset rows and labels pending ownership.
- The Pay period applies to net income, employment take-home and confirmed non-taxable income. Fortnightly averages use the same exact annual rate and final HALF_EVEN rounding over 26 periods. Non-taxable proposals stay separate. DIL distinguishes available leave, cash-out eligibility and hypothetical projections.
- The currency axis follows the selected Career measure and period. Role spacing and employment gaps still follow recorded months. Read-only dates use day, abbreviated month and year or month and year for monthly records.

- Windows build passed with 66 unit tests and 50 API 37 emulator tests. Lint reported 20 warnings and no errors. Reviewed fictional records in dark mode and checked the main dashboards in light mode with 130% font scaling. Physical device verification remains open.

### 11.6 · Compact dashboards and screenshot controls

- Summary cards open in place. Overview uses a shared goals list, period menu, career sparkline and expandable planning details. Expenses groups recurring payments in expandable rows. Spending charts use the same category order and palette. Pausing, editing, reviewing due deposits and inspecting history remain explicit actions.
- Disabling lock requests fresh authentication. The unlocked navigation host stays in place during the preference write. If Android stops the Activity during authentication, the lock gate preserves navigation state separately from session access. Closing Super Admin immediately reapplies the window policy. Setup, locked and admin screens stay protected.
- API 37 benchmark at 1080 × 2400 and 420 dpi with two goals, three jobs, eight bills and two assets. Maximum scroll in pixels dropped from 5,219 to 497 on Overview, 4,295 to 233 on Expenses and 4,389 to 1,370 on Career. Pay, Net Worth and Debt fitted the viewport with details closed. Checked a smaller 900 × 1700 light layout at 130% font size.
- Windows build passed with 65 JVM tests, 49 API 37 device tests and 20 lint warnings. Emulator checks covered window flags, a simulated credential handoff, background and foreground transitions, Activity recreation and process relaunch with persisted settings.
- Device checks remain for biometric and device credential prompts, cancellation, actual screenshot capture, Recents previews, background relock and five-minute timeout. No release or schema change.

### 11.5 · Premium dashboard refresh

Working branch redesign after 1.15 (18). The design brief calls this v1.1. Release metadata and signing are unchanged.

- Overview groups spending and saving with net income, links to Career and Net Worth, shows goal progress and charts cumulative projections. Income has Pay, Career, Non-taxable and DIL tabs. Pay separates fortnightly, monthly and annual employment take-home from recurring non-taxable cash. Tap or drag along the payroll ring to inspect deductions. Career groups expandable records on one connected timeline. Other benefit types are outside the current record model.
- Career compares annual role totals, including marked estimates. Compound growth uses the elapsed months between effective dates when at least a year separates positive endpoints. Editable annual targets are local DataStore display preferences. A missing key uses the suggested ladder, an empty list disables it. These targets do not enter payroll, Room or portable financial archives.
- Net Worth compares current complete balances with the latest snapshot. Range controls count back from the latest recorded month. No interpolation creates records. Expenses uses active rates and the existing schedule for dated bills. Debt, investments, goals and scenarios share the refreshed styling.
- Windows build passed with 65 debug unit tests, 47 device tests, zero lint errors and 20 warnings. Tested with fictional records on a disposable API 37 emulator, including a debug APK replacement, dark and light layouts and enlarged text. Physical device and release-key upgrade verification remain open.

### 11.4 · Release readiness

After v1.15, Gradle version constraints address nine Dependabot alerts in the Android Gradle plugin, lint and Room compiler dependencies. The app runtime dependency graph and published v1.15 files are unchanged.

Version 1.14 (16) completes the final pre-release polish and readiness checks:

- Added a persistent accent colour picker in Settings → Appearance preserving the original wine/burgundy theme as `Default` plus `Emerald`, `Blue`, `Lavender`, `Rose`, `Amber`, and `Monochrome` presets. Centralised theme tokens in `ui/theme/` with WCAG AA contrast checks, invariant semantic colours (income teal, expense/warning amber, error red), and explicit `primaryContainer`/`onPrimaryContainer`/`surfaceContainerLow` mappings.
- Updated Overview charts so the employment history chart highlights the current role immediately on load and the spending ring supports smooth drag/slide scrubbing with a live centre category label.
- Verified the merged release manifest (no `INTERNET` permission, `allowBackup="false"`, full cloud/device-transfer exclusions, only `MainActivity` exported), R8 optimization rules (`kotlinx.serialization`, Room, and Nimbus preserved with zero stripped backup/crypto classes), Git hygiene (no tracked secrets or personal data), and lint (0 errors, 18 dependency-version notices).
- Added independent worked IRD/ACC payroll verification examples for 2026–27 and 2027–28 plus overtime calculation checks in `PayrollTest.kt`. Updated `RECOVERY.md` (payload v3 reference) and added `README.md`.
- Version `1.14.1` (`17`) fixes an immediate release startup crash (`IllegalAccessError: Class kotlin.sequences.d extended by class gy1 is inaccessible`) caused by AGP 9.5.3 `optimization.packageScope` repackaging Kotlin stdlib's `SequencesKt` hierarchy across packages. Disabled `optimization` for the private release build until full R8 without `packageScope` is verified on device.
- Version `1.15` (`18`) unifies card and row-metric styling via shared `LedgerCard` and `LedgerMetric` components across Overview, Income, Expenses, Debt, Net Worth, Goals, Investments, and Scenarios, and adds subtle `TextHandleMove` haptic ticks when scrubbing the spending ring, employment history chart, and debt outlook bars.

Remaining owner-only steps: sign and install `1.14.1` with the private release key outside Git, rehearse a password-protected restore on an isolated installation using fictional data, and complete the final physical-device lock, screenshot-policy, offline, TalkBack, and 150% font-scale checks. No public release is authorised.

### 11.1 · UI and navigation polish

Version 1.6 (8) gives each destination one collapsing header, keeps the brand on Overview and preserves the privacy action. Short fades, consistent add controls and targeted empty states simplify navigation. Tapping away clears employment and spending selections. Dragging and scrolling remain available. Signed distribution, recovery checks on a separate installation and final device accessibility checks remain open.

### Earlier development builds

Version 1.5 (7) groups contributions with cash flow. Overview edits monthly targets and goal commitments together. Category spending shows the known total for the selected period. Net worth shows a labelled partial figure while snapshots still require full balances. The adaptive launcher, header and lock screen share a PJ monogram.

Version 1.4 (6) separates legacy employment labels, adds drag selection and interactive expense categories, and opens Net Worth from Overview. Goal cards edit manual or linked balances. The shorter dashboard shows provisional rates before missing costs and cumulative monthly savings, investment and cash plans, and the remainder. No deposits are scheduled or posted. Existing records are preserved.

Version 1.3 (5) adds straight employment history segments, interactive expense corrections and goal shortcuts. Everyday buffer stays in Goals only. Investments shares investment and KiwiSaver balances with Net Worth. Available to save shows income less expenses before contributions. Missing expenses have a provisional upper limit and a shortcut to complete them. The outlook explains incomplete months and supports payroll through March 2028.

Version 1.2 (code 4) adds normalized profile support and a current-record selection with separate conflict, goal and older budget review. New profiles preserve pay history, confirmed income statuses and payroll assumptions. The income chart supports tapping chronological points and stepping through roles. Room 10 persists estimate labels. Settings can clear financial records in a guarded transaction, preserving device preferences and exported files. See RECOVERY.md for safe reimport. Full build, 48 local and 24 emulator tests passed, including a failed wipe rollback, encrypted repeat import and chart interaction. Confirm actual balances and pay privately after the merge.

Version 1.1.1 (code 3) fixes the Android file picker crash by explicitly depending on Fragment 1.8.9. The full build, 47 local tests and 22 emulator tests passed. Verified picker launch on API 37 and installed the in-place debug update on the test phone. Confirm the private file selection and merge on the phone.

Version 1.1 (code 2) starts native profile migration. The schemaVersion 1 mapper previews employment, payroll, leave, income, expenses, debt, assets, goals and supported disabled scenarios. Missing dates, unverified balances, older costs, assumptions and competing alternatives require review. Use RECOVERY.md for opt-in import. The real merge and reconciliation require private confirmation on the phone.

Full build passed with 47 local and 21 API 37 emulator tests, including fictional encrypted profile import, repeat import, replacement and rollback. Lint reported zero errors and 17 dependency warnings. Verified an in-place debug update and launch on the test phone. A debug installation is not a signed production release. Back up and verify recovery before any signing transition.


Polish UX, accessibility and performance. Run regression, migration and recovery tests. Verify debug and signed release builds, stable application ID, increasing version codes, secure signing-key continuity and an in-place update on the test phone. Verify offline use. No Play distribution.
