# MyLock

**Lightweight, Privacy-First App Locker for Android.**

[![License: MIT](https://img.shields.io/badge/License-MIT-0D9488.svg)](LICENSE)
[![Platform: Android](https://img.shields.io/badge/Platform-Android%207.0%2B-3DDC84.svg?logo=android&logoColor=white)](https://developer.android.com)
[![Language: Kotlin](https://img.shields.io/badge/Language-Kotlin-7F52FF.svg?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![UI: Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20%2F%20Material%203-4285F4.svg)](https://developer.android.com/compose)

MyLock protects your installed apps behind a fast, encrypted 4-digit PIN screen with zero network requests, zero tracking, and minimal battery impact. Everything stays strictly on your device.

---

## Features

- **App-Level PIN Locking** — Browse launchable apps with icons and names, and toggle protection on or off instantly.
- **Encrypted Local Storage** — Stores the master PIN as a salted `PBKDF2WithHmacSHA256` digest encrypted with an **Android Keystore (AES-256-GCM)** hardware-backed key.
- **Battery-Efficient Monitoring** — Uses an event-driven `AccessibilityService` (`TYPE_WINDOW_STATE_CHANGED`) rather than background polling loops.
- **Smart Safety Guards** — Never locks MyLock itself, Android System UI, active keyboards, permission dialogs, or default Home launchers.
- **Flexible Re-Lock Rules** — Re-lock automatically on app switch or when the screen turns off, plus optional self-locking when opening MyLock.
- **Reboot Resilience** — Includes a `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` receiver to clear stale unlock states and prompt permission verification if needed after restarts.
- **Search & Filter** — Quickly filter between *All*, *Locked*, and *Unlocked* apps with instant search.
- **Modern Material 3 UI** — Supports System, Light, and Dark themes, adaptive Navigation Bar / Navigation Rail layouts, spring animations, haptic feedback, and `FLAG_SECURE` screenshot protection on PIN screens.
- **Zero Data Collection** — Completely offline; no analytics, no ads, and backup rules explicitly exclude encrypted preferences from cloud backup and device transfer.

---

## Screenshots

| App List | PIN Lock Screen | Permission Setup | Settings & About |
| :---: | :---: | :---: | :---: |
| ![App List](docs/screenshots/apps.png) | ![PIN Lock Screen](docs/screenshots/lock_screen.png) | ![Permission Setup](docs/screenshots/setup.png) | ![Settings](docs/screenshots/settings.png) |

---

## Tech Stack & Architecture

- **Package:** `bd.dev.pht.mylock`
- **Language:** Kotlin
- **UI:** Jetpack Compose, Material Design 3
- **Architecture:** MVVM (`ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`)
- **Security:** Android Keystore (`AES/GCM/NoPadding`) + salted `PBKDF2WithHmacSHA256` (zero plaintext storage, zero sensitive logging; compatible with AndroidX Security Crypto ProGuard rules)
- **Background Detection:** `AccessibilityService` (package name only; `canRetrieveWindowContent="false"`)
- **Testing:** JUnit 4 + Robolectric

```text
app/src/main/java/bd/dev/pht/mylock/
├── MyLockApp.kt                          # Application entry point
├── MainActivity.kt                       # Adaptive Material 3 shell & PIN gate
├── data/
│   ├── Models.kt                         # Domain & UI state models
│   ├── SecurityPreferences.kt            # Keystore AES-GCM + PBKDF2 PIN storage
│   ├── AppLockStateHolder.kt             # Thread-safe transient unlock coordinator
│   ├── InstalledAppsRepository.kt        # Scoped PackageManager launcher query & icon cache
│   └── PermissionHelper.kt               # Live status checks & system settings intents
├── receiver/
│   └── BootCompletedReceiver.kt          # Resets unlock state on reboot / package update
├── service/
│   └── AppLockAccessibilityService.kt    # Event-driven app launch interceptor
└── ui/
    ├── LockScreenActivity.kt             # Full-screen FLAG_SECURE PIN intercept activity
    ├── MyLockViewModel.kt                # State management & app filtering
    ├── components/
    │   └── PinPad.kt                     # Animated numeric keypad & masked PIN dots
    ├── screens/
    │   ├── AppsScreen.kt                 # Searchable installed apps list & switches
    │   ├── PermissionsScreen.kt          # Guided permission onboarding screen
    │   ├── PinSetupScreen.kt             # Create, confirm, verify & change PIN flows
    │   └── SettingsScreen.kt             # Security, theme, re-lock & About section
    └── theme/
        ├── Color.kt                      # Light & dark vault color palettes
        ├── Theme.kt                      # Material 3 theme & system bar contrast
        └── Type.kt                       # Space Grotesk & Plus Jakarta Sans typography
```

---

## Installation & Build Instructions

### Prerequisites
- Android Studio (latest stable release)
- JDK 11 or newer
- Android SDK (minSdk 24, targetSdk 37)

### 1. Clone the Repository
```bash
git clone https://github.com/ParvejHusen/MyLock.git
cd MyLock
```

### 2. Open in Android Studio
Open the project root in Android Studio and allow Gradle to sync dependencies.

### 3. Build a Debug APK
```bash
./gradlew assembleDebug
```
The APK will be generated at:
`app/build/outputs/apk/debug/app-debug.apk`

### 4. Build a Release APK (Minified & Shrunk)
Provide your release signing keystore environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) and run:
```bash
./gradlew assembleRelease
```
Release builds enable R8 code shrinking (`isMinifyEnabled = true`) and resource shrinking (`isShrinkResources = true`) using `app/proguard-rules.pro`.

### 5. Run Tests
```bash
./gradlew :app:testDebugUnitTest
```

---

## Permissions Explained

MyLock follows the principle of least privilege. **No data ever leaves your device**, and the app does not request `INTERNET` permission.

| Permission | Requirement | Why It Is Needed |
| :--- | :--- | :--- |
| **Accessibility Service** (`BIND_ACCESSIBILITY_SERVICE`) | Required | Detects when a locked app comes to the foreground via `TYPE_WINDOW_STATE_CHANGED`. Configured with `canRetrieveWindowContent="false"`, so it only checks package names and never reads screen text, inputs, or notifications. |
| **Display Over Other Apps** (`SYSTEM_ALERT_WINDOW`) | Required | Allows MyLock to immediately present the PIN lock screen over a locked app so private content stays hidden. |
| **Usage Access** (`PACKAGE_USAGE_STATS`) | Optional | Offered as a supplemental permission to improve foreground detection reliability on OEM-customized Android builds. |
| **Package Visibility** (`<queries>` intents) | Automatic | Uses scoped `ACTION_MAIN` / `CATEGORY_LAUNCHER` & `CATEGORY_HOME` queries instead of broad `QUERY_ALL_PACKAGES` to list user-launchable apps and exclude the default launcher from locking. |
| **Run at Startup** (`RECEIVE_BOOT_COMPLETED`) | Automatic | Resets any in-memory unlock state and checks protection readiness after a device reboot or app update. |

---

## Contributing

Contributions are welcome!

1. Fork the repository.
2. Create a feature branch (`git checkout -b feature/your-feature`).
3. Keep changes clean, well-scoped, and free of sensitive logging.
4. Add or update unit/Robolectric tests for behavioral changes.
5. Run `./gradlew :app:testDebugUnitTest` to verify everything passes.
6. Open a pull request describing your change.

---

## License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.

---

## Author

- **Name:** Parvej Husen Talukder
- **Website:** [https://pht.dev.bd](https://pht.dev.bd)
