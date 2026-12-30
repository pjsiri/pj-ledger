# PJ's Ledger

I'm buying my first home and wanted a clearer picture of where my money goes and how a mortgage would fit into my budget. I built PJ's Ledger to replace the Excel spreadsheets I used to track my finances.

PJ's Ledger is an offline-first Android app for personal financial planning in New Zealand. All amounts are in NZD.

## Features

- Estimate take-home pay, review payroll deductions and track days in lieu.
- Explore your employment history, pay growth and compensation milestones.
- See upcoming bills, plan recurring expenses and forecast savings over 12 months.
- Track savings goals, investments, debts and monthly net worth snapshots.
- Compare mortgage scenarios without changing your current plan.
- Hide amounts, lock the app and control screenshots.
- Create encrypted backups and review records before restoring them.

[Explore all features](FEATURES.md)

## Screenshots

These examples use fictional data. Select a screenshot to see it at full size.

| Overview | Income | Expenses | Net worth |
| :---: | :---: | :---: | :---: |
| <a href="docs/screenshots/overview.png"><img src="docs/screenshots/overview.png" width="190" alt="Cash flow and savings goals"></a> | <a href="docs/screenshots/income.png"><img src="docs/screenshots/income.png" width="190" alt="Pay and deductions"></a> | <a href="docs/screenshots/expenses.png"><img src="docs/screenshots/expenses.png" width="190" alt="Bills and spending categories"></a> | <a href="docs/screenshots/net-worth-history.png"><img src="docs/screenshots/net-worth-history.png" width="190" alt="Monthly net worth snapshots"></a> |

## Build and install

Built with Kotlin, Jetpack Compose, Material 3, Room, DataStore, WorkManager and coroutines.

Use Android Studio with Android SDK Platform 37.1 and JDK 25 for the Gradle daemon. The project includes the Gradle wrapper. The first build needs internet access to download dependencies.

Open the project and press **Run** with an Android 9 (API 28) or newer device or emulator selected. You can also build a debug APK from the project root.

```sh
sh gradlew :app:assembleDebug
```

On Windows, run `.\gradlew.bat :app:assembleDebug`. The APK is in `app/build/outputs/apk/debug/`. A debug build cannot update an installation signed with a different key.

## Privacy and backups

Ledger stores your records on your phone and works without an account. There are no ads, subscriptions, analytics or Ledger servers.

The [v1.15 release](https://github.com/pjsiri/pj-ledger/releases/tag/v1.15) supports manual encrypted exports and restores. **Builds from the main branch** also include automatic backups under **More → Settings → Backup and recovery**.

- **Local storage** checks daily for changes and keeps the latest three verified, encrypted copies. You can also back up immediately.
- **Google Drive** is optional. Once configured, it can check weekly for changes and keep one encrypted copy. Transfers use Wi-Fi by default. Drive requires internet access and [Google account setup](RECOVERY.md#configure-a-build-for-drive).
- **Recovery** lets you review a local copy, Drive backup or exported file before confirming. Ledger saves a separate local safety copy before replacing your records.

Uninstalling Ledger or clearing its storage removes local copies. Keep an encrypted export off your phone and store your passphrase separately. I can't recover a lost file or passphrase.

## Personal project

I built this for my own use. Payroll and mortgage figures are estimates. I may fix bugs or compatibility issues, but I can't guarantee support or regular updates.

## Licence

The original project code is available under the [MIT licence](LICENSE). See [third-party notices](THIRD_PARTY_NOTICES.txt) for dependencies, tooling and artwork.
