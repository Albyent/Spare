# Spare

Spare is an offline Android app for spending, account balances, budgets, and loans. Android Room stores your ledger in an on-device SQLite database.

Install [Spare.apk](Spare.apk) on Android 8.0 or newer. Choose a currency and create your first account, or restore a Spare backup.

- **Overview** shows what’s left to spend this month, capped by the total balance in active cash, bank, and e-wallet accounts. Tap the main amount to set or edit the budget. Tap the eye to hide or show the card’s amounts.
- Tap a spending category to review the transactions behind it.
- **Add** records expenses, income, refunds, and transfers. A credit card payment is a transfer from the paying account to the card.
- **Activity** lets you search, filter, and edit transactions. Open **Accounts** from the top bar to manage bank, cash, e-wallet, and card accounts.
- **Stats** ranks spending by category and charts trends for the selected date range. Tap a category to review its transactions.
- **Loans** tracks money you borrow or lend, due dates, and repayments. Choose an account to record the money movement in balances and Activity, or choose **Tracking only** for records you track separately.
- **Settings → Appearance** offers System, Light, and Dark modes plus five theme colors. Settings also contains categories, category limits, full JSON backup and restore, and CSV export for spreadsheets.

## Build

Use JDK 17 or newer and Android SDK Platform 35. Set `ANDROID_HOME` or open the project in Android Studio.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

The development build is at `app/build/outputs/apk/debug/app-debug.apk`. The signed APK uses this workspace’s release key in `~/.local/share/spare/signing`. Reuse that key to sign upgrades that install over the existing app.
