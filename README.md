# PJ's Ledger

I'm buying my first home and wanted a clearer picture of where my money goes and how a mortgage would fit into my budget. I built PJ's Ledger to replace the Excel spreadsheets I used to track my finances.

It's a completely offline Android app for personal financial planning in New Zealand. All amounts are in NZD.

## Features

- Estimate take-home pay, track changes in compensation and record days in lieu.
- Plan recurring expenses, savings goals and investment contributions.
- Track assets, debts and net worth using monthly snapshots.
- Compare mortgage scenarios and explore a 12-month savings outlook.
- Hide amounts, lock the app and control screenshots.

[Explore all features →](FEATURES.md)

## Screenshots

These examples use fictional data. Select a screenshot to see it at full size.

| Overview | Income | Expenses | Net worth |
| :---: | :---: | :---: | :---: |
| <a href="docs/screenshots/overview.png"><img src="docs/screenshots/overview.png" width="190" alt="Cash flow and savings goals"></a> | <a href="docs/screenshots/income.png"><img src="docs/screenshots/income.png" width="190" alt="Pay and deductions"></a> | <a href="docs/screenshots/expenses.png"><img src="docs/screenshots/expenses.png" width="190" alt="Bills and spending categories"></a> | <a href="docs/screenshots/net-worth-history.png"><img src="docs/screenshots/net-worth-history.png" width="190" alt="Monthly net worth snapshots"></a> |

## Build and install

Built with Kotlin, Jetpack Compose, Material 3, Room, DataStore and coroutines.

Use Android Studio with Android SDK Platform 37.1 and JDK 25 for the Gradle daemon. The project includes the Gradle wrapper. The first build needs internet access to download dependencies.

Open the project and press **Run** with an Android 9 (API 28) or newer device or emulator selected. You can also build a debug APK from the project root.

```sh
sh gradlew :app:assembleDebug
```

On Windows, run `.\gradlew.bat :app:assembleDebug`. The APK is in `app/build/outputs/apk/debug/`. A debug build cannot update an installation signed with a different key.

## Privacy and backups

Your financial records stay on your device. There are no accounts, subscriptions, ads, analytics, external APIs or backend. The app has no internet permission.

Backups are manual. Export a password-encrypted backup and keep a copy somewhere safe off your phone. You can restore it on another device. You're responsible for keeping backups current and remembering the password. I can't recover either for you.

## Personal project

I built this for my own use. Payroll and mortgage figures are estimates. I may fix bugs or compatibility issues, but I can't guarantee support or regular updates.

## Licence

The original project code is available under the [MIT licence](LICENSE). See [third-party notices](THIRD_PARTY_NOTICES.txt) for dependencies, tooling and artwork.
