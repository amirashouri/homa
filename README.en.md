<div align="center">

<img src="assets/readme/logo.png" width="112" alt="Homa logo">

# Homa

**A fully local SMS spam & ad blocker for Persian users.**

[فارسی](README.md) · **English**

</div>

<div align="center">

![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20iOS-0a7980?style=flat-square)
![Core](https://img.shields.io/badge/Core-Rust-dea584?style=flat-square&logo=rust&logoColor=white)
![Privacy](https://img.shields.io/badge/Privacy-100%25%20offline-2ea44f?style=flat-square)
![Telemetry](https://img.shields.io/badge/Telemetry-none-2ea44f?style=flat-square)
![License](https://img.shields.io/badge/License-MIT-3da639?style=flat-square)
![Stars](https://img.shields.io/github/stars/amirashouri/homa?style=flat-square&color=0a7980&label=stars)

<br>

<a href="https://github.com/amirashouri/homa/releases/latest/download/homa.apk">
  <img src="https://img.shields.io/badge/Download-Android%20APK-0a7980?style=for-the-badge&logo=android&logoColor=white" alt="Download the Android APK">
</a>

</div>

Homa is a free, open-source app that separates unwanted advertising and spam SMS from real messages. All processing happens on your device — no message ever leaves your phone.

> Mobile carriers and businesses in Iran send huge volumes of unsolicited advertising SMS, often even after users opt out. Homa exists to fix that: a simple, configurable, completely private filter.

<p align="center">
  <img src="assets/marketing/homa-post-en.png" width="560" alt="Ads out. Messages in. — Homa separates advertising SMS from real messages">
</p>

<p align="center">
  <a href="assets/marketing/homa-demo-en-square.mp4">▶ Watch the 22-second demo</a> (app UI is Persian)
</p>

## Download

- **Android:** [download the APK](https://github.com/amirashouri/homa/releases/latest/download/homa.apk) — that link always serves the newest release. Release notes and the other assets are on the [Releases page](https://github.com/amirashouri/homa/releases); raw build artifacts live in the [Android release workflow](https://github.com/amirashouri/homa/actions/workflows/android-release.yml). Android 8.0+ is required.
- **iOS:** build from source (see below). iOS 16+ is required.

After installing on Android, set Homa as your **default SMS app** so it can receive and filter messages.

## Why Homa?

- **Nothing leaves your device.** No servers, no accounts, no analytics.
- **Works without internet.** The Android app does not even request the `INTERNET` permission.
- **Built for Persian text tricks.** Arabic/Persian lookalike characters (`ي`/`ی`, `ك`/`ک`), Persian and Arabic-Indic digits (`۲۰`/`20`), Tatweel (`تـخـفـیـف`), and ZWNJ are normalized before matching.
- **Important messages are never blocked.** OTPs, verification codes, bank transactions, and messages from your contacts always pass.
- **Your own rules.** Add sender rules or keyword/wildcard patterns (`*`).

## Privacy

Homa collects, stores, and transmits **no** data. Message content stays on the phone, and rules live in a single local file (`homa_rules.json`).

| Item | Status |
| --- | --- |
| Server or API | ❌ None |
| User account | ❌ None |
| Analytics / crash reporting | ❌ None |
| Ads | ❌ None |
| Android `INTERNET` permission | ❌ Not requested |
| SMS processing | ✅ On-device only |

The only permissions requested are what an SMS app needs to function: read/receive/send SMS, read contacts (so messages from people you know are never filtered), and show notifications.

## Features

- **Android:** a full replacement default SMS app — receives, filters, stores, and shows messages in **Inbox** and **Spam** tabs.
- **iOS:** an SMS `Message Filter Extension` that moves messages from unknown senders to Junk. iOS does not allow replacing Messages, so messages are classified rather than deleted.
- **Sender rules:** exact, contains, or starts-with.
- **Content rules:** keyword or wildcard template, e.g. `تخفیف * درصد`.
- **Block all named senders:** e.g. `Snapp`, `Digikala`.
- **Whitelists** for senders and content that must never be blocked.
- **Persian-first, RTL-aware UI** with English support.
- **Filter sandbox** on iOS to test a sample message before enabling the extension.

## How it works

```
Incoming SMS
   │
   ├─ Android: SmsReceiver ──► saved contact? ── yes ──► Allow
   │                              │ no
   │                              ▼
   └─ iOS: Message Filter ──► Rust core (Homa)
                                  │
                    1. Whitelist senders   ──► Allow
                    2. Whitelist content   ──► Allow
                    3. Named-sender block  ──► Junk
                    4. Blacklist senders   ──► Junk
                    5. Blacklist content   ──► Junk
                    6. Fallback            ──► Allow
```

The filtering logic is written once in **Rust** and exposed to Kotlin and Swift through [UniFFI](https://mozilla.github.io/uniffi-rs/), so both platforms behave identically.

## Build from source

Requirements: Rust, Android Studio (JDK 25), and/or Xcode on macOS.

```bash
# 1. Test the filtering core
cd homa_core && cargo test

# 2. Build native libraries + Kotlin bindings (Android)
./scripts/build_android.sh
# jniLibs is not committed; this script generates it before building the app.

# 3. Build native libraries + Swift bindings (iOS)
./scripts/build_ios.sh
```

`HomaCore.xcframework` is not committed. Generate it with the script above, or download it from the **iOS core** release/workflow artifact. CI runs only when a new tag is created: **iOS core** builds the xcframework and **Android release** builds an APK (with `jniLibs`), and both are attached to that tag's GitHub Release. The published APK is attached under the stable name `homa.apk`, so the download link above always resolves. Signing uses the `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD` secrets; without them no APK is published — only a debug-signed APK remains as a workflow artifact.

Then:

- **Android:** open `android/` in Android Studio and run. Set Homa as the **default SMS app** so it can receive and filter messages.
- **iOS:** open `ios/Homa.xcodeproj` in Xcode. After installing, enable the Homa extension under **Settings → Messages → Unknown & Spam**.

See [`AGENTS.md`](AGENTS.md) for a deeper architecture overview and contributor notes.

## Known limitations

- iOS only lets a filter extension inspect messages from senders **not saved in Contacts**, and it can only classify them as Junk/Allow — it cannot delete them.
- Android filtering requires Homa to hold the default SMS role; the system Messages app will not receive SMS while Homa is default.
- The default rules are Persian-oriented and intentionally conservative. Tune them for your own spam.
- MMS is not supported by design: retrieval requires the carrier MMSC, which would break the no-network promise.

## Contributing

Contributions are welcome! Open an issue or pull request if you find a bug or know a good default rule for Persian spam.

- Please do **not** add networking code, trackers, or analytics SDKs.
- Add a test in `homa_core/src/lib.rs` or `normalizer.rs` when changing filter logic.
- Keep the default rules in sync across Rust, iOS, and Android.

## License

Released under the **MIT License**. Free to use, modify, and distribute.
