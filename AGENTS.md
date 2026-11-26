# AGENTS.md

Brief orientation for AI coding agents working in this repository. Read this
before changing code. `PLAN.md` holds the historical task tracker; this file
describes the project as it is today.

## What this project is

**Homa (هما)** is a Persian SMS spam/ad blocker for Iranian mobile users. It is
a monorepo with one shared Rust filtering core and two thin native front ends:

- **Android** (`android/`) — a full replacement default SMS app (`ROLE_SMS`). It
  receives every SMS, filters it, stores it, and shows Inbox/Spam tabs.
- **iOS** (`ios/`) — a SwiftUI host app plus an `ILMessageFilterExtension`. iOS
  does not allow replacing Messages, so the extension classifies messages from
  unknown senders as Junk/Allow.
- **Rust core** (`homa_core/`) — normalization + rule evaluation, exposed to
  Kotlin and Swift through **UniFFI 0.28** proc-macros (no `.udl` file).

Motivation: Iranian carriers and businesses send large volumes of unsolicited
advertising SMS, often using lookalike characters and digit variants to evade
naive filters. Everything must work **fully offline**.

## Hard invariants — do not break these

1. **No network, ever.** No HTTP clients, no analytics, no telemetry, no crash
   reporting SDKs, no `INTERNET` permission on Android. The iOS targets must
   not add networking APIs. This is the product's core promise.
2. **Filtering is local and deterministic.** The Rust core performs no I/O
   except reading/writing the JSON rules file.
3. **Fail open.** If the config is missing, malformed, or evaluation throws,
   the message is **allowed**. Never silently drop a legitimate message (OTP,
   bank transaction, family message).
4. **Contacts always win (Android).** A message from a saved contact is forced
   to `ALLOW` before the Rust engine is called. Contact lookup is only done for
   numeric senders; named senders like `Snapp` skip it.
5. **Do not hand-edit generated bindings.** `android/app/src/main/java/uniffi/`
   and `ios/Homa/homa_core.swift` are produced by `uniffi-bindgen`. Change the
   Rust API and regenerate instead.
6. **Keep defaults in sync.** The Persian default rules exist in three places:
   - `homa_core/src/lib.rs` → `impl Default for FilterConfig`
   - `ios/Shared/ConfigStore.swift` → `defaultConfig()`
   - `android/.../ui/FilterRulesScreen.kt` / rules UI defaults
   If you change one, update the others.
7. **Persian-first UI.** Android supports RTL and ships `values-fa`; iOS uses
   SwiftUI leading/trailing layout. Keep both RTL and LTR readable.

## Repository layout

```
homa_core/                 Rust crate (cdylib + staticlib + lib)
  src/lib.rs               UniFFI models, config I/O, evaluate_sms, tests
  src/normalizer.rs        Persian/Arabic normalization + unit tests
  src/bin/uniffi-bindgen.rs
android/                   Kotlin + Jetpack Compose app (com.homa.sms)
  app/src/main/java/com/homa/sms/
    SmsReceiver.kt         SMS_DELIVER entry point → Rust → Room/Telephony
    MmsReceiver.kt         WAP_PUSH_DELIVER stub
    ComposeSmsActivity.kt  SEND/SENDTO handler
    HeadlessSmsSendService.kt
    data/                  Room entities/DAOs, MessageSync, repositories, ConfigPaths
    ui/                    Conversations, Thread, FilterRules, theme
    util/                  Contacts + notifications
  app/src/main/java/uniffi/homa_core/homa_core.kt   generated, tracked
  app/src/main/jniLibs/<abi>/libhoma_core.so        generated, tracked
ios/                       SwiftUI app (com.homa.sms) + filter extension
  Homa/                    host UI, generated homa_core.swift, xcframework
  HomaFilterExtension/     MessageFilterExtension.swift (com.homa.sms.filter)
  Shared/ConfigStore.swift App Group path + fallback defaults
  HomaCore.xcframework/    generated, tracked
scripts/build_android.sh   cargo-ndk build + Kotlin bindings
scripts/build_ios.sh       Rust iOS targets + lipo + Swift bindings + xcframework
assets/icon-source/        Icon artwork and build_icons.py
PLAN.md                    Historical phase/task tracker
```

## Filtering engine

`evaluate_sms(config_path, sender, body) -> Allow | Junk` applies strict
priority order (first match wins):

1. Whitelist senders (`Exact` / `Contains` / `StartsWith`) → **Allow**
2. Whitelist content (OTP, verification code, transaction) → **Allow**
3. `block_all_named_senders` + alphabetic sender → **Junk**
4. Blacklist senders → **Junk**
5. Blacklist content → **Junk**
6. Fallback → **Allow**

Rules are templates, not raw regex: `*` is the only wildcard. Each literal
segment is `regex::escape`d and joined with `.*`. Content rules compile into a
`RegexSet` for a single linear pass.

Every sender and body is normalized first (`normalizer.rs`):
Arabic Kaf/Yeh/Heh variants → Persian; Persian and Arabic-Indic digits → ASCII;
Tatweel removed; ZWNJ/ZWJ/whitespace collapsed; Latin lowercased; trimmed.
This is what makes `تـخـفـیـف ۲۰ درصد` match `تخفیف * درصد`.

Config is a single JSON file (`homa_rules.json`):
- Android: `context.filesDir/homa_rules.json`
- iOS: `group.com.homa.sms` App Group container (`ConfigStore.configPath`)
- Schema: `block_all_named_senders`, `whitelist_senders`, `whitelist_content`,
  `blacklist_senders`, `blacklist_content`.

## Build & test

```bash
# Rust core tests (fast, no device needed)
cd homa_core && cargo test

# Regenerate Android native libs + Kotlin bindings
./scripts/build_android.sh     # needs cargo-ndk, Android NDK

# Regenerate iOS static libs + Swift bindings + xcframework
./scripts/build_ios.sh         # needs macOS, Xcode, Rust iOS targets

# Android unit tests (pure JVM helpers: dates, search, avatars)
cd android && ./gradlew testDebugUnitTest   # Java 25 JDK required

# Android app
cd android && ./gradlew assembleDebug     # Java 25 JDK required

# iOS app
open ios/Homa.xcodeproj                    # Xcode
```

Toolchain notes:
- Android: AGP 9.5.2, Gradle 9.6, Java 25, built-in Kotlin (do **not** apply
  `org.jetbrains.kotlin.android`), KSP, Room 2.8.5, Compose BOM 2026.11.01.
- iOS: Rust targets `aarch64-apple-ios`, `aarch64-apple-ios-sim`,
  `x86_64-apple-ios`. `scripts/build_ios.sh` renames the generated
  `homa_coreFFI.modulemap` to `module.modulemap` — keep that step.

## Where to make common changes

| Task | File(s) |
| --- | --- |
| Add/adjust normalization | `homa_core/src/normalizer.rs` (+ tests) |
| Change verdict priority | `homa_core/src/lib.rs` → `evaluate_sms` |
| Change default rules | `FilterConfig::default`, `ConfigStore.defaultConfig`, Android rules UI |
| Add a rule field | Rust model + regenerate bindings + update both UIs |
| Android receive path | `SmsReceiver.kt` |
| Android provider import/sync | `data/MessageSync.kt` |
| Android DB schema/migration | `data/HomaDatabase.kt`, `data/MessageEntity.kt`, `data/ThreadEntity.kt` |
| Android storage | `data/MessageDao.kt`, `data/ThreadDao.kt`, `data/MessageRepository.kt` |
| iOS classification | `HomaFilterExtension/MessageFilterExtension.swift` |
| iOS rules UI | `ios/Homa/RuleManagementView.swift`, `RulesStore.swift` |
| App icons | `assets/icon-source/build_icons.py` |

## Gotchas

- iOS extensions are memory-constrained and time-limited; keep the extension
  path minimal and never add heavy work there.
- The iOS filter extension only sees messages from senders **not in contacts**,
  and it can only classify — it cannot delete or hide messages.
- Android junk SMS is stored, written to `Telephony.Sms.Inbox`, marked
  `READ = 1`, and never notified. Do not change this without a product decision.
- **The Telephony provider is the source of truth for message content and
  thread IDs.** Room is a local mirror plus Homa-only metadata (`isSpam`,
  thread flags). `MessageSync` reconciles on startup and on provider changes;
  do not treat Room as the only copy.
- **Message fingerprints are `in|address|timestamp|body`.** The format is
  duplicated in `HomaDatabase.MIGRATION_1_2`; change both together or sync will
  duplicate history.
- **`threadId = 0` means the provider write failed.** The conversation list and
  thread screen fall back to address-based queries; never load thread `0`.
- **Room is version 2.** Add a migration for every entity or index change; do
  not use destructive migration.
- `android/local.properties`, build outputs, and `.idea/` are git-ignored.
  Generated bindings and `jniLibs` **are** tracked on purpose so the native
  projects compile without running the Rust build.
- `cargo test` covers the Rust core; `android/app/src/test` holds JVM unit
  tests for pure Kotlin helpers (run with `./gradlew testDebugUnitTest`). There
  are no instrumented Android or iOS tests; if you touch native code, build the
  app manually.
- Bundle IDs: `com.homa.sms` (host/Android), `com.homa.sms.filter` (iOS
  extension). App Group: `group.com.homa.sms`. Changing these breaks the
  shared rules file.
