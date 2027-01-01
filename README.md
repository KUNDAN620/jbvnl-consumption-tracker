# JBVNL Consumption Tracker (Android App)

An Android (Kotlin + Material 3) automation app that opens the JBVNL Customer Portal (`https://cportal.jbvnl.co.in/cportal/#/user/login`), logs in automatically, navigates to the **Consumption Pattern** page, and records daily graph/table consumption data into a local database with CSV export and daily background scheduling.

## Features
- **Encrypted Credential Storage**: Account number and password are saved on-device using `EncryptedSharedPreferences` (Android Keystore) — never hardcoded in source code.
- **Automated WebView + JS Engine** ([portal_automation.js](app/src/main/assets/portal_automation.js)):
  - Hooks `fetch` and `XMLHttpRequest` to capture JSON consumption API responses directly.
  - Falls back to reading Highcharts, Chart.js, or HTML table data from the page.
  - Safe Angular/React input filling (`input`, `change`, `blur` events).
  - Manual buttons (**Auto Login**, **Open Consumption**, **Capture Graph**) in case portal selectors ever change.
  - Pauses for manual verification if a CAPTCHA ever appears.
- **Daily Auto-Sync (`WorkManager`)**: Scheduled every 24 hours at your chosen hour (default 9:00 AM) with notification summaries.
- **Local History (`Room`) + CSV Export**: View saved readings on the dashboard and share/export them as `.csv`.

## How to Build the APK (Android Studio)
1. Install **Android Studio** (Giraffe / Hedgehog / Koala or newer).
2. Open this folder: `jbvnl-consumption-tracker`.
3. Let Gradle sync (it will download the Android SDK 34 and dependencies automatically).
4. Connect your Android phone (with USB Debugging enabled) or start an emulator, then click **Run ▶** (or go to **Build → Build Bundle(s) / APK(s) → Build APK(s)** to get the `.apk` file).

## First-Time Setup in the App
1. Open the app and tap **Settings**.
2. Enter your JBVNL **Account / Consumer Number** and **Portal Password**.
3. Enable **Automatic Daily Sync** and choose your preferred hour (e.g., `9` for 9:00 AM).
4. Tap **Save Settings**, then tap **Run Auto-Sync Now** to test the live automation browser and verify the first reading is captured.

## Adjusting Selectors (If Needed)
If JBVNL updates its portal HTML/menu labels, edit [portal_automation.js](app/src/main/assets/portal_automation.js):
- `findAccountInput()` / `findPasswordInput()` / `findLoginButton()` for login form selectors.
- `keywords` in `window.jbvnlNavigateToConsumption()` for the Consumption Pattern menu label.
- `CONSUMPTION_URL_HINTS` for API endpoint keywords.
