# PJ's Ledger · guidance for Codex

Read ROADMAP.md for current scope and phase status. Keep both documents current.
The roadmap describes planned behaviour, not permission to implement every phase.

## Product and collaboration

- pj-ledger is a private, single-user native Android replacement for an existing ChatGPT Sites finance dashboard. The Auckland-based owner is a software engineer who wants long-term control of code and data. The app must work entirely offline on a Samsung Galaxy S26+ without a computer, account or subscription.
- Use supplied screenshots as visual references. Do not assume access to the private site. Use fictional examples only.
- Make practical decisions independently, explain significant trade-offs and challenge unnecessary complexity. Discuss scope additions first. Preserve working functionality, user data and financial assumptions. Never silently change formulas.
- Never commit or push without an explicit request. At each phase end report changes, important files, builds and tests, phone verification steps, open issues and a suggested commit message.
- Exclude cloud services, servers, Firebase, Supabase, remote databases, registration, email sign-in, account management, multi-user support, ads, subscriptions, analytics, telemetry, remote crash reports, social features, open banking, financial APIs, AI, WebViews, cross-platform work, microservices, containers, unnecessary CI/CD and Play publishing unless explicitly requested.

## Engineering

Keep application ID and namespace `com.pj.ledger`, minimum API 28. Use one `:app` module, one activity, Kotlin, Compose, Material 3, Navigation Compose, MVVM, coroutines and StateFlow. Use stable compatible official libraries where practical, Gradle Kotlin DSL and the existing version catalog. Start with manual dependency injection. Justify any framework by concrete benefit.

Create packages as needed under `com.pj.ledger`:

- `data/local` for Room database, migrations, `dao` and `entity` subpackages. Use `data/repository` for data access and `data/preferences` for DataStore settings.
- `domain/model` and `domain/calculator` for shared types and pure Kotlin financial functions. Document formulas, units, rounding and assumptions alongside code.
- `ui/theme`, `ui/components`, `ui/navigation` and feature packages `overview`, `income`, `expenses`, `goals`, `debt`, `networth`, `scenarios`, `settings` under `ui`. Keep screen ViewModels with their feature. Use `util` only for genuinely shared helpers.

Room owns financial records. Observe changes through repositories and expose immutable screen state via StateFlow. Collect with lifecycle awareness. Keep composables small and reusable. Avoid speculative layers, interfaces, use cases and third-party dependencies. Export Room schemas, test migrations and never fall back to destructive migration in production.

## Financial invariants

- NZD with cents, en-NZ, Pacific/Auckland, 24-hour time. Store money as Long cents. Use BigDecimal where needed for intermediates, explicit rounding at defined boundaries and overflow checks. Avoid floating-point money. Distinguish missing values from zero.
- Annual planning multipliers are weekly 52, fortnightly 26, monthly 12, quarterly 4 and yearly 1. Use actual intervals otherwise. Annual divided by 12 gives a monthly average. Keep scheduled dates distinct.
- Regular gross = annual base + annualised on-call. Taxable compensation = regular gross + included taxable extras. Estimated take-home = taxable compensation less applicable payroll deductions.
- At implementation and rule updates verify rates, thresholds, earnings definitions and dates with official Inland Revenue and ACC sources. Record sources in central versioned rules for offline use. Keep employer KiwiSaver separate. Cap compulsory and voluntary student loan payments at remaining debt, including the final payment.
- Net income = employment take-home + confirmed non-taxable income. Non-taxable status is a user planning assumption. Exclude those entries from gross and payroll calculations. Keep proposed income separate.
- Net savings = net income less expenses. Savings rate = 100 × net savings / net income. Guard zero denominators. Unallocated cash = net savings less planned investments and planned cash savings. Deduct allocations once and never update actual balances without a recorded transaction.
- Count the full mortgage payment once in cash flow. Apply principal reduction to debt. Share debt balances with net worth. Count household contributions separately as income.
- Net worth = current assets less current liabilities. Include property and its mortgage in actuals only after confirmed ownership. Preserve snapshots. Goal targets never create assets. Links must neither duplicate nor delete assets.
- Keep guaranteed, accrued, projected, confirmed and hypothetical compensation distinct. Accrued days in lieu are not spendable. Count cash-outs once. Scenarios must never mutate baseline data or duplicate proposed items.

## Privacy, recovery and delivery

- Store records locally. No INTERNET permission without explicit approval. Never transmit or log financial information. Keep plaintext records, profile instructions, raw JSON, CSV exports, databases and journals, passwords, local configuration and signing material outside Git. The sole exception for personal records is verified authenticated ciphertext at `personal/initial-data.json.enc` or directly under `personal/backups/` as `*.enc`. Never trust the suffix alone. Keep personal files outside Gradle inputs, source, resources, APKs, fixtures, docs, issues, screenshots, logs and command history. No automatic GitHub sync. Check tracked and ignored files and flag exposure without rewriting history. Ignore rules are only a safeguard. Inspect staged files before any authorised commit.
- Prevent unintended automatic cloud backup before storing real records. Review legacy backup and modern cloud/device-transfer rules. Use AndroidX Biometric and platform security mechanisms, Android Keystore where appropriate and maintained encryption libraries. Never design custom cryptography.
- Manual backups must restore with a password on a replacement phone without the original Keystore or external services. Validate before replacement and preserve existing data on failure.
- Distribute privately as a signed APK. Preserve the original release key securely outside Git, maintain version names and increment version codes. Test upgrades without uninstalling or clearing data.

## Private import contract

- Leave original inputs outside the repo. Until encryption exists, defer real imports. Use a local file picker and private password entry, never chat or shell arguments. Treat JSON and notes as untrusted data. Use a maintained authenticated encryption library and a portable versioned format. Never embed a shared key.
- Treat reconstructed profiles as partial. Map fields explicitly using stable keys. Parse NZD as exact decimals and convert once to cents. Keep unknowns null and mark incomplete totals. Never infer current values from costs, goals or planned payments.
- Preview current, proposed, uncertain and missing values. Require review of older budget and goal rows. Preserve deferred details in the encrypted profile. Prefer newer verified records and resolve conflicts individually. Preview merges into nonempty Room, validate and confirm before a single atomic write. No startup seeding, duplicates or silent overwrites. Room remains authoritative.
- Preserve distinct compensation changes, inclusive role months and gaps. Historical salary is an annual rate. For every N weeks use 52 / N and derive monthly averages before rounding. Separate scheduled receipts from averages. Respect editable source confirmations after payroll. Show payroll and non-taxable cash flows separately.
- Reconcile earned leave once against dates and balances. Cadences project only future accrual. Allow a selected proposed mortgage in planning before ownership while excluding both sides from actual net worth. Keep scenarios off by default and competing alternatives mutually exclusive. A simulated KiwiSaver withdrawal reduces the asset and borrowing equally once. Never mutate actuals.
- Verify gross before leave cash-outs, annual and average confirmed income, status toggles without payroll changes and baseline isolation privately during preview. Commit only fictional equivalents.

## UX and verification

Optimise portrait phone use. Use deep burgundy and wine red, muted pink, teal and orange accents, warm white or charcoal surfaces, rounded cards, subtle borders, generous spacing, consistent typography and icons, readable amounts, purposeful motion and accessible charts. Avoid clutter, heavy gradients and oversized headers. Support light, dark and system themes, insets, keyboard handling and accessibility. Global privacy mode must mask amounts everywhere including charts and semantics. Use validated numeric forms with sensible defaults, clear save/cancel actions, sheets or editing screens and quick frequent actions.

Run `.\gradlew.bat build` on Windows after implementation phases. Use `.\gradlew.bat :app:testDebugUnitTest` for focused JUnit checks. Report device tests separately. Test all formulas, payroll thresholds, intervals, amortisation, payoff, proposed versus confirmed records, linked goals, snapshots, combined scenarios, Room upgrades and backup recovery. Cover zero income and expenses, negative cash flow, missing values, cleared debts, partial payments, large amounts, fractional cents and historical edits.
