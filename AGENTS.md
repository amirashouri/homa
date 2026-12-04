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

## Commit authorship — never add yourself

Agents must not appear in the project's history or contributor list.
Authorship belongs to the human owner of the repository, and only to them:

- No `Co-Authored-By:` trailers naming an agent, tool, model or vendor.
- No `🤖 Generated with …` or similar attribution footers.
- No agent name, email or bot account in the message body.
- No `--author` / `--committer` overrides, and no `user.name`/`user.email`
  changes in the repository config.

A commit message describes what changed and why. If a tool helped, that is
implicit and does not belong in the history.

## Repository layout

```
homa_core/                 Rust crate (cdylib + staticlib + lib)
  src/lib.rs               UniFFI models, config I/O, evaluate_sms, tests
  src/normalizer.rs        Persian/Arabic normalization + unit tests
  src/bin/uniffi-bindgen.rs
android/                   Kotlin + Jetpack Compose app (com.homa.sms)
  baselineprofile/         Baseline Profile producer (com.android.test, runs on device)
  macrobenchmark/          Startup + inbox-scroll macrobenchmarks (com.android.test, runs on device)
  app/src/release/generated/baselineProfiles/  generated profile rules (tracked)
  app/src/main/java/com/homa/sms/
    SmsReceiver.kt         SMS_DELIVER entry point → Rust → Room/Telephony
    MmsReceiver.kt         WAP_PUSH_DELIVER → "MMS not supported" notice
    SmsStatusReceiver.kt   sent/delivered PendingIntent results
    ScheduledSmsReceiver.kt Alarm target for scheduled sends
    BootReceiver.kt        re-registers scheduled-send alarms after reboot
    SmsScheduler.kt        AlarmManager helpers and scheduled delivery
    ComposeSmsActivity.kt  SEND/SENDTO handler
    HeadlessSmsSendService.kt
    ShareTargetActivity.kt text/plain + direct-share relay into MainActivity
    ShareTargets.kt        publishes recent conversations as direct-share shortcuts
    data/                  Room entities/DAOs, MessageSync, repositories, drafts, ConfigPaths
    ui/
      conversations/       list, archived screen, search, row and action components
      thread/              thread screen, bubbles, search, menus, details, composer, ViewModel
      newmessage/          contact picker + multi-recipient compose screen
      rules/               filter-rule editor and add-rule dialog
      common/              date/Jalali formatting, avatars, day headers
      theme/               Color tokens + Theme (brand palette, opt-in dynamic color)
      HomaApp.kt           navigation host
    util/                  Contacts, SIMs, SMS sender/encoding, notifications
    widget/                UnreadWidgetProvider + Room-only unread count
    NotificationActionReceiver.kt  inline reply / mark-read from notifications
  app/src/main/java/uniffi/homa_core/homa_core.kt   generated, tracked
  app/src/main/jniLibs/<abi>/libhoma_core.so        generated by build_android.sh, git-ignored
ios/                       SwiftUI app (com.homa.sms) + filter extension
  Homa/                    host UI, generated homa_core.swift, xcframework
  HomaFilterExtension/     MessageFilterExtension.swift (com.homa.sms.filter)
  Shared/ConfigStore.swift App Group path + fallback defaults
  HomaCore.xcframework/    generated by scripts/build_ios.sh, git-ignored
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

The core caches the parsed rules and compiled `RegexSet`s per rules file, keyed
by size/mtime; `save_config` drops that entry so an edit applies immediately.
`evaluate_sms_batch` runs the same chain for a list of messages in one FFI call:
the Android provider import classifies thousands of messages, and the JNA
binding makes one call per message more expensive than the filtering itself.

`explain_sms` runs the same chain and returns the deciding step plus the matched
rule, which backs the Android filter sandbox. `export_rules_json` /
`import_rules_json` / `merge_configs` implement the versioned rule backup used
by import/export; imports reject wildcard-only templates and empty sender
patterns because those would match every message.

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
                               # CI: .github/workflows/ios-core.yml builds and
                               # uploads HomaCore.xcframework as an artifact

# Android unit tests (pure JVM helpers: dates, search, avatars)
cd android && ./gradlew testDebugUnitTest   # Java 25 JDK required

# Android app
cd android && ./gradlew assembleDebug     # Java 25 JDK required

# Regenerate the Baseline Profile (needs a connected device; drives the inbox)
cd android && ./gradlew :app:generateBaselineProfile

# Macrobenchmarks (need a connected device; the scroll test needs conversations)
cd android && ./gradlew :macrobenchmark:connectedBenchmarkAndroidTest
cd android && ./gradlew :macrobenchmark:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.homa.sms.macrobenchmark.StartupBenchmark
# On an emulator the benchmark library refuses to run until told to:
#   -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR

# Verify an APK is 16 KB page-size compatible (Android 15+ devices, Play)
./scripts/check_16kb.sh android/app/build/outputs/apk/release/app-release.apk

# iOS app
open ios/Homa.xcodeproj                    # Xcode
```

### Fake SMS without a radio

Debug builds add an in-app **Homa SMS Lab** (`app/src/debug/`), opened from the
flask icon in the conversation-list and thread top bars. There is no second
launcher entry: `DebugLab.intent` probes for
`com.homa.sms.debug.SmsTestLabActivity`, which does not exist in release builds,
so the icons disappear there.
The lab injects messages through `IncomingSms`, the same contact-override → Rust
classifier → Room/provider → notification path as `SMS_DELIVER`, so filtering,
spam/inbox, notifications, blocking and the similar-sender offer can be tested
without sending or receiving real SMS. The lab can seed rotating `983000…`
senders, an OTP, an ad and a bank message, reset only the demo messages/rules,
and replay the first-import progress banner, which otherwise only appears on a
fresh install. Its "Arm dry-run for the next send" action makes the next send
from Homa skip only the carrier dispatch (`SmsSender.consumeDryRun`), so the
compose page still writes the message row and still hands off to the sent
conversation; that covers the post-send navigation without a real SMS. The dry
run is one-shot, expires after two minutes and is ignored outside debuggable
builds.

```bash
adb shell am start -n com.homa.sms/com.homa.sms.debug.SmsTestLabActivity \
  --es sender 9830001234 --es body "test message" --ez auto true
```

The lab shortcuts PDU parsing. To exercise the real `SMS_DELIVER` receiver and
multipart assembly, use an emulator's Extended Controls → Phone → Send SMS, or:

```bash
adb emu sms send 9830001234 "test message"
```

Both paths are fully local: no network, no carrier charges, and the lab and its
manifest do not exist in release builds.

CI (`.github/workflows/`) runs only on tag creation, not on pushes/PRs:
- `ios-core.yml` (macOS) builds `HomaCore.xcframework` and attaches it to the tag release.
- `android-release.yml` (Ubuntu, JDK 25 + cargo-ndk) builds the native libs, runs
  `scripts/build_android.sh`, then assembles an APK and attaches it to the same
  release. If the repository secrets `ANDROID_KEYSTORE_BASE64`,
  `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`
  are set it builds a signed release APK and attaches it to the release;
  otherwise it builds the debug APK as a workflow artifact only and skips the
  Android release asset, so a debug-signed APK is never published. The iOS
  workflow creates the tag release with the xcframework either way.

Release signing is supplied through `HOMA_KEYSTORE_FILE`, `HOMA_KEYSTORE_PASSWORD`,
`HOMA_KEY_ALIAS` and `HOMA_KEY_PASSWORD` env vars (see `android/app/build.gradle.kts`);
keystores are git-ignored. Release builds fail closed without them: `assembleRelease`
and `bundleRelease` abort with an explanatory error rather than producing an unsigned
or debug-signed artifact. Release builds run R8 minification and resource shrinking;
`android/app/proguard-rules.pro` keeps the UniFFI/JNA bridge intact.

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
| Android receive path | `SmsReceiver.kt`, `data/IncomingSms.kt` |
| MMS unsupported notice | `MmsReceiver.kt`, `util/Notifications.kt` |
| Thread actions / menus | `ui/thread/ThreadScreen.kt`, `ui/thread/ThreadMenus.kt` |
| Spam explanation card | `ui/thread/SpamExplanationCard.kt`, `ui/thread/ThreadViewModel.kt` |
| Thread composer, drafts, scheduling | `ui/thread/ThreadScreen.kt`, `ui/thread/SentBubbleEntrance.kt`, `data/DraftStore.kt`, `SmsScheduler.kt` |
| Contact picker / new message | `ui/newmessage/NewMessageScreen.kt`, `util/ContactPicker.kt` |
| Dual SIM / SMS sending | `util/SimUtils.kt`, `util/SmsSender.kt`, `data/MessageRepository.kt` |
| Delivery reports | `SmsStatusReceiver.kt`, `util/SmsSendResults.kt`, `data/MessageDao.kt` |
| Android notifications | `util/Notifications.kt`, `NotificationActionReceiver.kt`, `ui/thread/NotificationSettingsSheet.kt` |
| Notification permission UI | `ui/conversations/ConversationsScreen.kt` (`NotificationPermissionCard`) |
| Message bubble actions | `ui/thread/MessageBubble.kt`, `ui/thread/MessageActionsSheet.kt` |
| In-thread search and links | `ui/thread/ThreadSearchBar.kt`, `ui/thread/MessageText.kt`, `ui/common/MessageLinks.kt` |
| Android conversation list | `ui/conversations/ConversationsScreen.kt`, `ConversationList.kt`, `ConversationActions.kt`, `SearchPanel.kt`, `SpamDigestCard.kt` |
| Android message composer / underline text fields | `ui/common/TextFieldStyles.kt` (`MessageComposerField`, `UnderlinedTextField`) |
| Android text direction (Persian RTL) | `ui/common/TextFieldStyles.kt`, `ui/thread/MessageBubble.kt`, `util/KeyboardLanguage.kt` |
| Android filter-rules UI | `ui/rules/FilterRulesScreen.kt`, `ui/rules/RuleEditorDialog.kt`, `ui/rules/RuleTarget.kt` |
| Block similar senders / prefix blocks | `util/SenderAddress.kt`, `data/SimilarSenderOffer.kt`, `ui/conversations/BlockSimilarSendersDialog.kt`, `ui/settings/BlockedSendersViewModel.kt` |
| Import device-wide blocked numbers | `data/SystemBlocklist.kt`, `data/SystemBlocklistImport.kt`, `ui/settings/BlockedSendersScreen.kt` |
| Android settings screen | `ui/settings/SettingsScreen.kt`, `data/SettingsStore.kt` |
| Android permission onboarding | `ui/settings/PermissionsScreen.kt`, `util/AppPermissions.kt`, `util/DefaultSms.kt` |
| Android filter sandbox | `ui/settings/FilterSandboxScreen.kt` (Rust `explain_sms`) |
| Android backup, export & retention | `ui/settings/BackupScreen.kt`, `data/MessageExport.kt`, `data/RetentionPolicy.kt` |
| Android share targets / direct share | `ShareTargetActivity.kt`, `ShareTargets.kt`, `res/xml/shortcuts.xml` |
| Android launcher shortcuts / widget | `res/xml/shortcuts.xml`, `MainActivity.kt`, `widget/UnreadWidgetProvider.kt` |
| Android Baseline Profile | `baselineprofile/.../BaselineProfileGenerator.kt`, then regenerate |
| Android theme / design tokens | `ui/theme/Color.kt`, `ui/theme/Theme.kt` |
| Android date formatting | `ui/common/Formatters.kt`, `ui/common/JalaliDate.kt` |
| Android provider import/sync | `data/MessageSync.kt` |
| Android DB schema/migration | `data/HomaDatabase.kt`, `data/MessageEntity.kt`, `data/ThreadEntity.kt` |
| Android storage | `data/MessageDao.kt`, `data/ThreadDao.kt`, `data/MessageRepository.kt` |
| iOS classification | `HomaFilterExtension/MessageFilterExtension.swift` |
| iOS rules UI | `ios/Homa/RuleManagementView.swift`, `RulesStore.swift` |
| App icons | `assets/icon-source/build_icons.py` |

## Gotchas

- Android UI uses Material 3 components and color roles directly. Do not add
  wrappers like `HomaButton` or custom palettes outside `ui/theme/Color.kt`.
  The default palette is the Homa turquoise from the launcher icon; Android 12+
  wallpaper (Material You) colors are opt-in via Settings → Appearance.
- Compose resolves an unset `TextStyle.textDirection` to the app's layout
  direction, not to the text's own script. Anything that shows user-written
  Persian must ask for `TextDirection.Content` (or `ContentOrRtl`/`ContentOrLtr`),
  otherwise the text is forced left-to-right and left-aligned. The composer also
  reads the IME language while it is focused and empty so a Persian keyboard
  starts the caret on the right; do not poll it while text is present.
- **The new-message composer floats over the contact list.** The pill uses a
  translucent `containerColor` on purpose, and `NewMessageScreen` overlays it on
  the `LazyColumn` and reserves its measured height as the list's bottom
  `contentPadding` — without that padding the last contact ends up unreachable
  under the composer. A lone control in `trailingContent` (the SIM chip) leaves
  an empty full-width band above the pill that reads as an opaque card, so that
  page passes it as `inlineTrailingContent` instead; the thread composer keeps
  its counter/schedule/SIM row above the pill.
- **The emoji grid is a platform View with its own theme.** The thread docks
  `androidx.emoji2:emoji2-emojipicker`'s `EmojiPickerView` below the composer in
  the keyboard slot, and `EmojiPickerPanel` picks one of the
  `Theme.Homa.EmojiPicker` overlays for it. The activity still runs the light
  `Theme.Homa` platform theme in dark mode, so without that wrapper the grid had
  dark-grey icons and black section titles on a dark panel. The library layout's
  `app:tint` is AppCompat-only and is ignored by the framework `LayoutInflater`;
  the category icons get their selected colour through the stateful
  `android:colorControlNormal` colour list instead, so do not "fix" it by
  dropping the wrapper.
- Swiping a conversation row is touch-only: `ConversationRowItem` mirrors the
  archive/delete actions as TalkBack custom actions and announces unread state,
  so keep those in sync when adding another swipe action. `ContactAvatar` is
  deliberately cleared from semantics — its monogram is decoration next to the
  sender name, not a word to read.
- **Contact names/photos are cached for the process and must be re-resolved.**
  `ContactUtils` holds an LruCache of names (including "not a contact") and
  photos. `HomaApplication` registers a contacts `ContentObserver` that evicts
  both and bumps `ContactUtils.contactChanges`; UI reads labels through
  `rememberContactLabel` (conversation rows, spam digest, thread header) and
  photos through `ContactAvatar`. Do not render a sender label from
  `ContactUtils.displayName`/`cachedDisplayName` directly in a long-lived
  composable, or a contact added while the app is open stays a phone number
  until the next cold start.
- **A `StartsWith` sender rule is a prefix block, not a conversation flag.**
  "Block similar senders" is offered only after an exact block of a 9–11 digit
  numeric shortcode and only when another stored conversation shares the prefix
  (`SenderAddress.similarPrefix`). It writes one blacklist `StartsWith` rule and
  sets the blocked flag on every match; whitelist content still wins, so OTP and
  bank messages stay allowed. Unblocking that rule from Settings must restore
  every matched conversation (`BlockedSendersViewModel`), while unblocking one
  thread adds an exact whitelist rule so the broader prefix rule cannot re-block
  that sender.
- **Only Android's device-wide blocked-number list can be imported.** Settings →
  Blocked senders offers "Import" when `BlockedNumberContract` is readable,
  which requires Android 7+ and Homa holding `ROLE_SMS`
  (`SystemBlocklist.isAvailable`); `canCurrentUserBlockNumbers` can still be
  false on some OEMs and work profiles, so every call is best effort and the
  card simply stays hidden otherwise. The provider stores numbers in the dialed
  form while SMS senders often arrive as `+98…`, so a number written with `0` or
  `98` is imported as a `Contains` rule on its national significant number
  (`blockedNumberRule`); shortcodes stay exact. Saved contacts are skipped
  because contact-wins would ignore the rule anyway. Messaging apps such as
  Google Messages and Samsung Messages keep private block lists, and Android
  exposes no cross-app mute state — neither can be imported, and notification
  listeners are not an acceptable workaround for this app.
- **The sent-bubble entrance animation is keyed by the inserted row id.**
  `MessageRepository.send` calls `onInserted` right after the Room insert (before
  dispatch), `ThreadViewModel` publishes it as `enteringMessageId`, and
  `SentBubbleEntrance` animates only the item whose id matches. It plays only if
  the item enters composition already flagged as new; if the id arrives a frame
  later the bubble stays as-is and the flag is cleared. Completion is reported
  through `clearEnteringMessage` so a recycled list item cannot replay it.
  `ThreadScreen` waits for paging to publish that row and then calls
  `scrollToItem(0)`: a reverse-layout list anchored to the previous newest item
  would otherwise insert the bubble below the viewport, i.e. behind the open
  keyboard, where its animation cannot be seen.
- iOS extensions are memory-constrained and time-limited; keep the extension
  path minimal and never add heavy work there.
- The iOS filter extension only sees messages from senders **not in contacts**,
  and it can only classify — it cannot delete or hide messages.
- Android junk SMS is stored, written to `Telephony.Sms.Inbox`, marked
  `READ = 1`, and never notified. Do not change this without a product decision.
- **Fake SMS injection is debug-only.** `IncomingSms.handle` is the non-PDU
  receive path; `SmsReceiver` calls it after reassembling PDUs, and the debug
  lab calls it directly. The lab has no launcher entry; `DebugLab.intent` probes
  for the debug activity and the conversation/thread top bars show the flask
  action only when it resolves, so that probe must stay tolerant of the
  component being absent. Do not move the lab or its manifest into `main`; a
  release build must never contain a component that writes fake conversations.
- **MMS is unsupported by design.** Retrieval needs the carrier MMSC, which
  violates the no-network invariant. `MmsReceiver` posts a low-importance
  "MMS not supported" notification instead of silently dropping the WAP push;
  it does not store a placeholder message. Do not add MMS download code.
- **The Telephony provider is the source of truth for message content and
  thread IDs.** Room is a local mirror plus Homa-only metadata (`isSpam`,
  thread flags). `MessageSync` reconciles on startup and on provider changes;
  do not treat Room as the only copy. A sync first compares a cheap provider
  fingerprint (row count + highest `_id`); when it matches and no rescore is
  pending, the full read is skipped, but a full pass still runs at least once
  a day. Keep that fast path consistent with anything that reads the provider.
  The pass that has no recorded `last_full_sync_at` yet is the first import (a
  fresh install mirroring the whole history): it publishes
  `MessageSync.importProgress` every 200 rows and clears it in a `finally`;
  `HomaApp` renders that as `ImportProgressCard` above the navigation graph, so
  the banner shows on every screen, not just the inbox. A fresh install's 9k-message
  import takes several seconds inside one transaction, so the list stays empty
  until it commits — that card is the only feedback.
- **Baseline Profile is generated, not hand-written.** After changing the
  conversation list, thread screen, or startup path, rerun
  `./gradlew :app:generateBaselineProfile` on a device and commit the files in
  `app/src/release/generated/baselineProfiles/`. Release builds package them;
  debug builds do not.
- **Performance is measured by `:macrobenchmark`, not asserted in CI.**
  `StartupBenchmark` reports cold-start `StartupTimingMetric`;
  `InboxScrollBenchmark` reports `FrameTimingMetric` while flinging the inbox,
  and `ThreadScrollBenchmark` the same after tapping the first conversation, so
  both need a seeded device (SMS Lab from a debug build, or
  `adb emu sms send` after granting Homa the SMS role). Two traps: the
    connected test uninstalls the app afterwards, so the scroll setups re-grant
  `ROLE_SMS` from the shell (`cmd role add-role-holder`) plus the notification
  permission — without the role a fresh install cannot read the provider at all,
  and without notifications the conversation screen's permission card pushes the
  rows down. Seeded bodies must be ones the filter *allows* —
  "تخفیف"-style ads land in the Spam tab, leaving the inbox too short to scroll;
  and the thread test needs one conversation with enough messages to overflow
  the screen. `FrameTimingMetric` fails with "Observed no renderthread slices"
  when nothing redraws. Both run against the app's `benchmark` build type: a
  release-like, R8-minified, debug-signed variant created only to be measured,
  which never ships. Note that a connected run *uninstalls* the app when it
  finishes — rules, settings and drafts live in app-private storage, so back
  them up first if the device is a daily driver. `app/src/benchmark/AndroidManifest.xml` adds
  `profileable` to that variant alone, so release and debug APKs stay
  non-profileable. The benchmark test APK itself declares `INTERNET` (from
  `benchmark-macro`'s localhost report server); the app under test still does
  not, and the test module is never packaged into an app.
- **Message fingerprints are `in|address|timestamp|body`.** The format is
  duplicated in `HomaDatabase.MIGRATION_1_2`; change both together or sync will
  duplicate history.
- **`threadId = 0` means the provider write failed.** The conversation list and
  thread screen fall back to address-based queries; never load thread `0`.
- **Room is version 6.** `MIGRATION_2_3` adds `messages.starred`;
  `MIGRATION_3_4` adds `scheduled_messages`; `MIGRATION_4_5` adds per-thread
  notification sound/vibration/DND fields; `MIGRATION_5_6` adds the composite
  indices `(threadId, timestamp)` and `(isSpam, address, timestamp)` used by
  Paging and the grouped conversation list. Add a migration for every entity
  or index change; do not use destructive migration.
- **Notifications use per-conversation channel variants.** Channel IDs encode
  mute/sound/vibration/DND so changing settings selects a new channel; old
  channels remain in system settings. DND bypass only applies when the app has
  notification-policy access. The grouped summary's `number` is the launcher
  badge mechanism; there is no separate shortcut-badge API.
- **Inline notification replies use a mutable PendingIntent** targeting the
  non-exported `NotificationActionReceiver`; mark-read uses an immutable one.
  Reply sends with the default SIM and marks the thread read.
- **Dismissing a notification is not reading it.** The delete intents on the
  conversation and group-summary notifications record an acknowledgement in
  `NotificationAcks` (SharedPreferences): the summary stops counting and
  listing those messages and they are not notified again, while the inbox and
  widget still show them unread. A newer message in that conversation is newer
  than the acknowledgement, so it notifies again. The record is committed
  before the receiver returns, so a swipe is not lost if the process is killed,
  and the summary acknowledges up to the newest message it listed rather than
  the wall clock, so a carrier timestamp ahead of the device clock cannot
  resurrect a dismissed message.
- **Scheduled sends are alarm-backed, not a foreground service.** Exact
  alarms are used when the OS permits them and inexact alarms otherwise, so
  delivery can be delayed by Doze. `BootReceiver` restores pending alarms.
- **Delivery reports arrive asynchronously.** `SmsStatusReceiver` applies them;
  `MessageSync` must keep `DELIVERED` when the provider still reports the SMS as
  `SENT`. Every part of a multipart message (any body over 70 UCS-2 characters,
  which is most Persian text) reports separately through `SmsSendResults`, so
  the row is only marked FAILED when *every* part failed — one bad part used to
  show "Not sent" for a message the recipient had already received. A delivery
  report never fails a message (it exists because the message left the device);
  only `RESULT_OK` upgrades it to `DELIVERED`. The optimistic `markSent` after
  dispatch promotes `PENDING` only, so a result that arrives first is not
  erased.
- **Drafts are SharedPreferences, not Room.** `DraftStore` keys by recipient
  address; sending clears the entry.
- **Appearance and retention settings are SharedPreferences too** (`SettingsStore`).
  Theme is applied in `MainActivity` together with the opt-in wallpaper-colour
  palette, font scale and reading direction in `HomaApp`, list density in the
  conversation lists. Retention pruning deletes provider rows first (provider is
  source of truth) then Room, and runs from `HomaApplication.onCreate`.
- **Rule import never trusts a file.** `import_rules_json` rejects newer bundle
  versions, wildcard-only templates and empty sender patterns; merging dedupes
  after normalization. Rule editing in the app validates before saving.
- **Dual-SIM selection is optional.** `READ_PHONE_STATE` may be denied; then
  the selector hides and `SmsSender` falls back to the default subscription.
- `android/local.properties`, build outputs, and `.idea/` are git-ignored.
  The generated Kotlin bindings are tracked so the Android project compiles
  without running the Rust build, but `jniLibs` and the iOS
  `HomaCore.xcframework` are **not** tracked. Run `scripts/build_android.sh`
  (or `scripts/build_ios.sh`) before building a runnable app; the `iOS core`
  workflow also publishes the xcframework on tag creation.
- **Platform entry points stay thin.** `ShareTargetActivity` only forwards
  `EXTRA_TEXT`/recipient to `MainActivity` and finishes; direct-share targets
  are republished from `ShareTargets.publish` after syncs. Static shortcuts live
  in `res/xml/shortcuts.xml` and are consumed via the `homaShortcut` extra.
  `UnreadWidgetProvider` reads only Room and refreshes from
  `Notifications.refreshSummary`/`clearAll`; it must never touch the provider or
  the Rust core.
- **Navigation Compose drops the arguments of a start destination.**
  `NavGraph.findNode(route)` matches the route but throws away the parsed
  arguments and calls `setGraph(graph, null)`, so `NavHost(startDestination =
  "thread/11")` composed `ThreadScreen` with `threadId = 0` (and a
  `threadByAddress/0912…` start with a blank address): an empty conversation,
  a blank title, and nothing beneath it for the back arrow to pop. `MainActivity`
  therefore keeps a disposable `RouteRequest` and `HomaApp` navigates to it once
  the graph exists; `conversations` is always the start destination, so every
  thread is pushed on top of the inbox and back always works.
- **Undo is deferred, not stored.** Conversation and message deletes wait out
  the snackbar window (4 s) before committing, so Undo just cancels a pending
  job; a spam move applies immediately and Undo applies the inverse action and
  swaps the sender rule. Do not delete first and try to restore afterwards. The
  window must stay in sync with the bar: Material3 defaults `showSnackbar` to
  `SnackbarDuration.Indefinite` whenever an action label is present, so undo
  snackbars go through `ui/common/UndoSnackbar.kt` (`SnackbarDuration.Short`,
  4 s). Otherwise the bar never leaves the screen and keeps offering an Undo
  for a delete that already committed.
- `cargo test` covers the Rust core; `android/app/src/test` holds JVM unit
  tests, including Robolectric DAO/receiver/Compose tests (run with
  `./gradlew testDebugUnitTest`). There are no instrumented Android or iOS
  tests; if you touch native code, build the app manually. Keep JVM tests away
  from the Rust JNI library (`libhoma_core.so` cannot load there).
- Bundle IDs: `com.homa.sms` (host/Android), `com.homa.sms.filter` (iOS
  extension). App Group: `group.com.homa.sms`. Changing these breaks the
  shared rules file.
