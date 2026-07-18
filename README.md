# ExpenseSnap

A free, open-source, privacy-first expense tracker for Android.

Snap a photo of a paper receipt — or share an email receipt to the app via the
Android share sheet — and ExpenseSnap extracts the vendor, date, amount,
category, and payment method **entirely on your device**. No backend, no
accounts, no ads, no tracking, and no `INTERNET` permission: your financial
data physically cannot leave your phone.

## Features (v1)

- **Single-tap receipt capture** with the camera
- **On-device OCR extraction** (Tesseract) — no cloud APIs
- **Email receipt intake** via the Android share sheet
- **Manual entry** for cash expenses
- **Editable review screen** before anything is saved
- **Dashboard** with week / month / year views and a category pie chart
- **Custom categories** (add, rename, delete)
- **Automatic 30-day data retention** — expenses are purged after 30 days;
  receipt images are discarded immediately after extraction

## Privacy by design

- The app manifest declares **no `INTERNET` permission**, so no network calls
  are possible at the OS level.
- All data lives in a local on-device database and is never transmitted
  anywhere.
- No Google Play Services dependency. Distributed via GitHub Releases and
  F-Droid only.

## Building from source

### Requirements

- JDK 17 or newer
- Android SDK with Platform 36 installed
  (point to it via `ANDROID_HOME` or a `local.properties` file containing
  `sdk.dir=/path/to/android-sdk`)

### Build

```sh
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

### Install on a connected device/emulator

```sh
./gradlew installDebug
```

### Run checks

```sh
./gradlew build
```

## Tech stack

- Kotlin + Jetpack Compose
- Room (SQLite) with a WorkManager-driven 30-day auto-purge job
- CameraX for photo capture
- Tesseract (on-device, open source) for OCR

## License

[MIT](LICENSE)
