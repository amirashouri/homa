# Homa — Project Plan

**Homa (هما)** — Persian SMS Spam & Ad Blocker
Root: `/Users/amirreza/Desktop/homa/`
Bundle IDs: `com.homa.sms` (Android + iOS host), `com.homa.sms.filter` (iOS extension)
App Group: `group.com.homa.sms`

**Progress: 105 / 115 checklist items complete** (Phases 1–7 delivered; Phase 8 is an improvement backlog, Phase 9 a performance audit) — last updated 2026-12-03

Mark a task done by changing `- [ ]` to `- [x]` (and keep the in-app task tracker in sync).

---

## Phase 1 — Scaffold the monorepo

- [x] **1.1 Create Desktop directory tree** — `homa_core/src/bin`, `scripts/`, `android/`, `ios/`
- [x] **1.2 Add root `.gitignore`** — Rust `target/`, Gradle `.gradle/` + `build/`, Xcode `DerivedData` + `xcuserdata`, `.DS_Store`; keep sources and required native binaries tracked

## Phase 2 — Rust core `homa_core` (UniFFI 0.28)

> `cargo test` was deferred to task 6.1 at planning time; it runs locally (12/12 passing as of 2026-11-26).

- [x] **2.1 Write `Cargo.toml`** — `homa_core`, `crate-type = ["cdylib", "staticlib", "lib"]`, `uniffi` 0.28 with `cli`, `regex` 1.11, `serde` derive, `serde_json`, `thiserror`, `[[bin]] uniffi-bindgen`
- [x] **2.2 Implement Persian normalizer** — `normalizer.rs`: Arabic Kaf/Yeh/Heh → Persian, Persian + Arabic-Indic digits → ASCII, strip Tatweel `U+0640`, collapse ZWNJ/ZWJ/tabs/newlines/spaces, lowercase Latin, trim; plus `is_alphanumeric_sender`
- [x] **2.3 Define UniFFI data models** — `uniffi::setup_scaffolding!()`, `FilterVerdict`, `SenderMatchType`, `SenderRule`, `ContentRule`, `FilterConfig` with sensible defaults
- [x] **2.4 Implement template-to-regex compiler** — normalize template, split on `*`, `regex::escape` segments, join with `.*`, compile rule lists into `RegexSet` for single-pass matching
- [x] **2.5 Implement `evaluate_sms` + config persistence** — strict priority: whitelist senders → whitelist content → named-sender/blacklist senders → blacklist content → allow; `save_config` / `load_config` via `serde_json`, `FilterError` via `thiserror`
- [x] **2.6 Add bindgen binary and unit tests** — `src/bin/uniffi-bindgen.rs`; tests for character variants, Tatweel (`تـخـفـیـف` → `تخفیف`), wildcards, named senders, OTP whitelist override

## Phase 3 — Cross-platform build scripts

- [x] **3.1 Write `build_android.sh`** — `cargo ndk` for `arm64-v8a`, `armeabi-v7a`, `x86_64` → `android/app/src/main/jniLibs`; generate Kotlin bindings into `app/src/main/java`
- [x] **3.2 Write `build_ios.sh`** — build `aarch64-apple-ios`, `aarch64-apple-ios-sim`, `x86_64-apple-ios`; `lipo` simulator slices; generate Swift bindings, rename `homa_coreFFI.modulemap` → `module.modulemap`; `xcodebuild -create-xcframework`

## Phase 4 — Android Default SMS App (`com.homa.sms`)

> UI follows the AOSP Messages pattern: tabbed avatar/snippet/date list, bubble thread view with bottom composer, and Material 3 settings cards. Debug APK verified with `./gradlew assembleDebug` (2026-11-26). Build stack upgraded 2026-11-26: AGP 9.5.2, Gradle 9.6.0, Java 25 toolchain + bytecode target, AGP built-in Kotlin (KGP removed), KSP 2.3.12 / Room 2.8.5, Compose BOM 2026.11.01, Compose compiler plugin 2.3.21.

- [x] **4.1 Set up Gradle Android project** — Compose, Room, `net.java.dev.jna:jna:5.14.0@aar`, Kotlin bindings source set
- [x] **4.2 Configure `AndroidManifest.xml`** — `READ_SMS`, `RECEIVE_SMS`, `SEND_SMS`, `READ_CONTACTS`, `POST_NOTIFICATIONS`; all four ROLE_SMS components: `SmsReceiver`, `MmsReceiver`, `ComposeSmsActivity`, `HeadlessSmsSendService`
- [x] **4.3 Implement `SmsReceiver`** — PDU reassembly, contact lookup only for digit-only senders (force Allow), call Rust `evaluateSms`, insert into `Telephony.Sms.Inbox` (mark `READ = 1` for Junk), save Room metadata, notify only on Allow
- [x] **4.4 Implement Room store** — entity/DAO/database for sender, body, timestamp, thread ID, spam flag, whitelist flag; Inbox/Spam queries and updates
- [x] **4.5 Implement remaining SMS components** — `MmsReceiver`, `ComposeSmsActivity`, `HeadlessSmsSendService`, `SmsManager` sender and thread-history reader
- [x] **4.6 Build Compose UI** — default-SMS-app prompt via `RoleManager`; Conversations with Inbox / Spam tabs (unspam + whitelist sender); Thread & Send; Filter Rules with toggles, sender rules (Exact/Contains/StartsWith) and keyword/wildcard rules; Persian defaults `رمز`, `کد تایید`, `تراکنش`, `لغو 11`, `لغو11`, `تخفیف * درصد`
- [x] **4.7 Apply Homa branding and RTL/LTR support** — app name `هما`, resources/theme, seamless RTL Persian + LTR English rendering

## Phase 5 — iOS app + embedded SMS filter extension

> `project.pbxproj` passes `plutil -lint` and Xcode lists both targets. `scripts/build_ios.sh` has been run: real `homa_core.swift` and `HomaCore.xcframework` are now in place.

- [x] **5.1 Configure Xcode targets and entitlements** — host `Homa` (`com.homa.sms`) + embedded `HomaFilterExtension` (`com.homa.sms.filter`, `com.apple.identitylookup.message-filter`), App Group entitlements for both, link `HomaCore.xcframework` + `homa_core.swift` to both targets
- [x] **5.2 Implement SwiftUI host app** — full rule management saving `homa_rules.json` via Rust `saveConfig`, live Test SMS Filter sandbox, onboarding to Settings → Messages → Unknown & Spam
- [x] **5.3 Implement `MessageFilterExtension.swift`** — `ILMessageFilterExtension` + `ILMessageFilterQueryHandling`, read sender/body, resolve App Group config, call `evaluateSms`, return `.junk` / `.allow`, fail open to `.allow`
- [x] **5.4 Verify zero-network App Store readiness** — no network APIs in either target, identical App Group path, correct bundle IDs and extension point, 100% on-device privacy notes

## Phase 6 — Verify and hand off

- [x] **6.1 Run automated checks** — `cargo test` in `homa_core`, `bash -n` on both build scripts, fix failures
- [x] **6.2 Deliver handoff notes** — toolchain prerequisites, build order, run instructions

### Verification results (2026-11-26)

- `cargo test`: **12/12 passed**, 0 failed (one unused-import warning fixed)
- `bash -n` on both build scripts: OK
- `scripts/build_android.sh`: generated `.so` for `arm64-v8a`, `armeabi-v7a`, `x86_64` + `uniffi/homa_core/homa_core.kt`
- `scripts/build_ios.sh`: built 3 Rust targets, combined simulator slices with `lipo`, generated `homa_core.swift` + `module.modulemap`, packaged `HomaCore.xcframework` (device + simulator)
- Generated API names verified against app code on both platforms
- `plutil -lint` + `xcodebuild -list`: both iOS targets and schemes recognized
- Swift sources pass `swiftc -parse`
- Full Xcode build is blocked on this machine by an Xcode 27 Swift-macro plugin-server error (`SwiftUIMacros.StateMacro produced malformed response`), unrelated to project code. Open the project in Xcode to build with a stable toolchain.
- Gradle build initially blocked (no Gradle/JDK). Resolved 2026-11-26: the Gradle 9.6 wrapper (`android/gradlew`, generated from the cached distribution) plus the Android Studio JBR (JDK 25) build `:app:assembleDebug` successfully, including Room/KSP schema validation.
- Android build stack upgraded to AGP 9.5.2 / Gradle 9.6.0 / Java 25 (toolchain and bytecode), with built-in Kotlin, KSP, and current Compose BOM/compiler; compiled successfully on 2026-11-26.
- App icon artwork generated (gold Homa bird on a square emerald tile, no chat-bubble tail): iOS `AppIcon-1024.png`, Android adaptive foreground/background + legacy mipmap densities, and a 512px Play Store icon. Source artwork and `build_icons.py` live under `assets/icon-source/`.

### Generated artifacts

```
android/app/src/main/jniLibs/arm64-v8a/libhoma_core.so
android/app/src/main/jniLibs/armeabi-v7a/libhoma_core.so
android/app/src/main/jniLibs/x86_64/libhoma_core.so
android/app/src/main/java/uniffi/homa_core/homa_core.kt
ios/Homa/homa_core.swift
ios/Homa/module.modulemap
ios/HomaCore.xcframework/{ios-arm64,ios-arm64_x86_64-simulator}
```

---

## Phase 7 — Android parity with a native SMS app

> Gap analysis performed 2026-11-26 against AOSP Messages / Google Messages.
> Baseline today: Inbox/Spam tabs, conversation rows (initials avatar, snippet,
> time, unread badge), basic thread bubbles, text send, default-role prompt,
> filter-rule CRUD, contact bypass, and one basic notification.
>
> **Scope constraints:** full MMS retrieval needs the carrier MMSC over the
> network and conflicts with Homa's no-network invariant, so 7.3.11 is an
> explicit product decision. RCS is out of scope (proprietary, network-based).
> Work top-down: 7.1 unblocks the UI work, then 7.2–7.5, then 7.6–7.7.
>
> **7.1 complete (2026-11-26):** `MessageSync` imports and reconciles the
> Telephony provider; Room v2 adds thread metadata, status/SIM/error fields and
> message fingerprints; Paging 3 drives the conversation list and thread; and
> `threadId = 0` falls back to address-based queries.

### 7.1 Data model, import & sync

- [x] **7.1.1 Import existing SMS** — on first run / role grant, read the Telephony provider into Room (or query it directly) so conversations that predate Homa appear instead of an empty inbox
- [x] **7.1.2 Sync with the Telephony provider** — reflect messages sent or received by other apps and external deletions; document whether Room or the provider is the source of truth
- [x] **7.1.3 Add thread metadata** — new `threads` table with `archived`, `pinned`, `muted`, `unreadOverride`, `blocked`; include a Room migration
- [x] **7.1.4 Add message status and SIM fields** — `status` (pending/sent/delivered/failed), `subscriptionId`, `errorCode`; surface them in the thread
- [x] **7.1.5 Add indices and pagination** — index `threadId`, `address`, `timestamp`; load conversations and threads with Paging 3 instead of grouping the full table in memory
- [x] **7.1.6 Fix the `threadId = 0` fallback** — address-based thread loading must never merge unrelated senders when provider writes fail (`observeThread(0)` currently can show the wrong messages)
- [x] **7.1.7 Deduplicate incoming PDUs** — ignore retried broadcasts and multipart duplicates so a message is not stored twice

### 7.2 Conversation list

> **7.2 complete except 7.2.12 (2026-11-26):** conversation grouping now joins
> thread metadata, search matches senders and bodies, and swipe/multi-select
> actions are covered by JVM unit tests for the pure helpers.
>
> **Mute placement:** swipe start→end archives and end→start deletes (with
> undo). Mute lives in the per-row overflow menu and the multi-select toolbar
> rather than a third swipe direction; the toolbar mute action also has undo.

- [x] **7.2.1 Contact photos** — load real contact avatars with initials fallback; verify RTL clipping
- [x] **7.2.2 Read/unread lifecycle** — mark read on thread open, bold unread rows, unread divider, explicit mark read/unread, unread counts on tabs
- [x] **7.2.3 Search** — search conversations and message bodies with recent queries and an empty state (the `search` string resource already exists but is unused)
- [x] **7.2.4 Swipe actions** — swipe to archive/delete and mute, with undo snackbar
- [x] **7.2.5 Multi-select mode** — long-press to select; bulk mark read/unread, archive, delete, move to spam/inbox, block
- [x] **7.2.6 Pin conversations** — pin/unpin to the top with persisted ordering
- [x] **7.2.7 Archive screen** — archived list, unarchive action, auto-unarchive on a new message
- [x] **7.2.8 Spam tab parity** — spam count badge, per-conversation “not spam”, “block sender”, “delete all spam”, and an empty-state CTA
- [x] **7.2.9 Date sections and Jalali dates** — Today/Yesterday/date headers in the list and thread, formatted for Persian (Jalali) locale
- [x] **7.2.10 Pull-to-refresh and provider observer** — ContentObserver plus manual refresh so external SMS changes appear live
- [x] **7.2.11 List overflow menu** — mark all read, delete all conversations, settings shortcut
- [ ] **7.2.12 Optional inbox categories** — Personal / Transactions / OTP / Promotions tabs driven by local rules (Google Messages parity; optional)

### 7.3 Thread view

> **7.3 complete for the offline scope (2026-11-26):** bubbles support
> link/email/phone taps, long-press actions, star and selection; the thread top
> bar has people & options, mute/block/spam, archive, mark unread and delete;
> in-thread search filters with match highlighting and previous/next; an unread
> divider and jump-to-latest FAB are shown; Room v3 adds `starred`.
>
> **MMS decision (7.3.11):** Homa never downloads MMS (no network). The WAP
> push receiver posts a low-importance “MMS not supported” notification instead
> of dropping the message silently. It does not create an in-thread placeholder
> because the WAP push is not persisted. MMS attachment and group-thread
> variants are intentionally absent from this plan because they require MMS
> retrieval; 7.4.1 sends to multiple recipients as separate SMS threads.
>
> **7.3.4 scope:** URLs, email addresses and phone numbers are linkified and
> open with the system handler (map links open in a map app). Street-address
> detection is intentionally not attempted.

- [x] **7.3.1 Day separators and grouped timestamps** — date headers, “today/yesterday”, per-message time only when needed
- [x] **7.3.2 Message status UI** — sending/sent/delivered/failed indicators, tap for details, retry failed sends
- [x] **7.3.3 Long-press message menu** — copy, forward, share, star, delete, details, select
- [x] **7.3.4 Rich text interactions** — clickable links, phone numbers, and addresses; tap to call, map, or email
- [x] **7.3.5 Thread overflow menu** — call, add/edit contact, mute, block, archive, delete thread, mark unread, people & options
- [x] **7.3.6 People & options sheet** — contact card with call, message, add contact, block, mute
- [x] **7.3.7 In-thread search** — query, match highlighting, next/previous navigation
- [x] **7.3.8 Manual spam controls** — move a message/thread to spam, “not spam”, block/unblock sender from the thread
- [x] **7.3.9 Jump-to-latest and unread divider** — FAB when scrolled up, first-unread marker
- [x] **7.3.10 Message selection and bulk actions** — select multiple messages to delete, copy, or forward
- [x] **7.3.11 MMS scope decision and graceful handling** — full MMS needs MMSC/network and conflicts with the no-network rule; notify “MMS not supported” instead of silently dropping

### 7.4 Composer and sending

> **7.4 complete for the offline scope (2026-11-26):** the address dialog was replaced
> by a type-ahead contact picker with removable chips and arbitrary-number
> entry. Multi-recipient sends are individual SMS messages; group MMS thread
> creation is outside the offline scope.
> The thread composer now persists drafts, supports the keyboard send action,
> shows an SMS encoding/segment counter with details, inserts emoji through
> `emoji2-emojipicker`, selects among active SIMs (READ_PHONE_STATE optional),
> and attaches sent/delivery PendingIntents. Scheduled sends live in Room
> (added in v4; notification settings arrive in v5),
> use AlarmManager (exact when permitted, inexact otherwise), survive reboot,
> and can be cancelled or edited (cancel + prefill + reschedule).
>
> **7.4.3 reactions:** SMS has no reaction model, so only emoji insertion is
> provided; swipe/long-press reactions are intentionally absent. Attachments
> are intentionally absent because they require MMS storage/retrieval.
> **7.4.6 scope:** delivery reports update the message row when the carrier
> sends them; silence leaves the message SENT.

- [x] **7.4.1 Contact picker** — type-ahead contact search, multi-recipient chips; replace the manual address dialog
- [x] **7.4.3 Emoji picker and quick reactions** — system emoji picker plus long-press reactions where supported
- [x] **7.4.4 Character counter and encoding** — remaining characters, GSM-7/UCS-2 details, multipart segment count
- [x] **7.4.5 Dual-SIM support** — SIM selector in the composer and per-message SIM label; replace deprecated `SmsManager.getDefault()`
- [x] **7.4.6 Delivery reports** — sent/delivered PendingIntents, failure reasons, retry
- [x] **7.4.7 Draft persistence** — auto-save per conversation, restore on reopen, clear on send
- [x] **7.4.8 IME send action** — keyboard send/done action, keyboard-aware insets, optional Enter-to-send
- [x] **7.4.9 Prefill from shares and links** — `sms:`/`smsto:` `?body=`, `EXTRA_TEXT`, `sms_body`; persist messages sent through `HeadlessSmsSendService`
- [x] **7.4.10 Scheduled messages** — date/time picker, AlarmManager/WorkManager delivery, cancel/edit pending sends

### 7.5 Notifications

> **7.5 complete for the offline scope (2026-11-26):** allowed messages use
> `MessagingStyle` with local history and contact photos, inline reply, a
> mark-read action, and a grouped summary. Each conversation gets a channel
> variant for mute, sound, vibration and DND override; the settings live in
> Room v5. A denied notification permission shows an in-app rationale card
> with a deep link to system settings, and the summary's unread number drives
> launcher badges where the launcher supports it. The former MMS-notification
> task was removed with the rest of the network-dependent MMS scope.

- [x] **7.5.1 MessagingStyle notifications** — conversation history, sender avatar, per-thread grouping
- [x] **7.5.2 Inline reply and mark-as-read** — RemoteInput reply, mark-read action, mark read when the notification opens
- [x] **7.5.3 Notification grouping** — per-conversation groups plus summary; per-conversation channels for mute
- [x] **7.5.4 Runtime notification permission** — rationale, denied state, deep link to system settings
- [x] **7.5.5 Per-conversation mute settings** — sound/vibration/DND override persisted per thread
- [x] **7.5.7 Launcher badge** — unread count via shortcut badging where the launcher supports it
- [x] **7.5.8 Dismissal acknowledges instead of reading** — swiping a conversation notification records that its messages were seen up to the newest one shown, and dismissing the group summary acknowledges every conversation (`NotificationAcks`, SharedPreferences). Acknowledged messages drop out of the summary count and lines but stay unread in the inbox and the widget, and a newer message in the conversation brings it back to the summary.

### 7.6 Settings, rules & onboarding

> **7.6 complete (2026-11-28):** `SettingsScreen` exposes theme, font scale,
> list density and a RTL/LTR override backed by `SettingsStore`; the default
> role is re-checked on resume with a distinct role-loss banner; a
> permissions screen explains each group and recovers denied grants; blocked
> senders, rule editing/validation/reordering, versioned rule import/export,
> the on-device sandbox (backed by a new Rust `explain_sms`) and the About,
> backup and retention screens live under `ui/settings/`. Android now reads the
> shipped default rules from the Rust core (`RulesRepository.defaults()`) so
> "reset to defaults" cannot drift from the engine.

- [x] **7.6.1 Settings screen** — theme (system/light/dark), font size, list density, RTL/LTR override
- [x] **7.6.2 Live default-app status** — re-check the role on resume, role-loss banner, re-request flow
- [x] **7.6.3 Permission onboarding** — rationale screens, per-permission denied recovery, “open app settings” action
- [x] **7.6.4 Blocked senders screen** — app-local block list, unblock, block from thread/list; optional system block-list integration where permitted
- [x] **7.6.5 Rule editing and validation** — edit existing rules, duplicate detection, invalid-pattern feedback, reorder priority, reset to defaults
- [x] **7.6.6 Import/export rules** — versioned JSON via SAF with merge/replace choice
- [x] **7.6.7 On-device filter sandbox** — test sender+body against current rules and show which rule matched (parity with iOS `TestFilterView`)
- [x] **7.6.8 About and privacy screen** — version, licenses, open-source link, no-network/no-analytics statement
- [x] **7.6.9 Backup and retention** — local SMS export, optional auto-delete of old messages, storage usage

### 7.7 Platform integration and polish

> **7.7 complete (2026-11-28):** the app now accepts `text/plain` shares and
> publishes recent conversations as Android direct-share targets; launcher
> shortcuts and an optional unread widget read only local Room data. Room v6
> adds the composite indices behind Paging, and Robolectric/JVM tests cover the
> DAOs, receivers, Compose rows/bubbles, rule editor and the `threadId = 0`
> regression.

- [x] **7.7.1 Share target and direct share** — accept `text/plain` shares and prefill the composer; direct-share shortcuts for frequent contacts
- [x] **7.7.2 App shortcuts and widget** — new message, spam, and search shortcuts; optional unread widget
- [x] **7.7.3 Accessibility pass** — content descriptions, 48dp touch targets, TalkBack labels, font scaling, color contrast
- [x] **7.7.4 Material You** — dynamic color on Android 12+, consistent dark theme, branded accent fallback
- [x] **7.7.5 Feedback and undo** — empty/loading/error states, undo snackbars for delete/archive/spam, send-failure banners
- [x] **7.7.6 Performance pass** — Paging 3, indexed queries, off-main-thread grouping, baseline profile
- [x] **7.7.7 Test coverage** — Room DAO tests, receiver tests, Compose UI tests for list/thread/rules, plus a regression test for 7.1.6

---

## Phase 8 — Improvement backlog

> Findings from the 2026-11-30 project audit, ordered by value-to-effort.
> Nothing here is required for the app to work; Phase 7.2.12 (inbox categories)
> is still the only open item from the original parity list, so it is not
> duplicated here. Pick from the top when work resumes.

- [x] **8.1 Explain why a conversation is in Spam** — Android spam threads now show the deciding step and matched rule from `explain_sms`, with edit/delete rule and not-spam actions (`SpamExplanationCard`, `ThreadViewModel`, `RuleMatches`, shared `ruleMatchKindLabel`). Contacts are special-cased, and the copy says “latest message” instead of claiming a historical reason.
- [x] **8.2 Block similar senders** — after an exact block of a 9–11 digit numeric shortcode, the app offers a `StartsWith` rule for the shared prefix when another stored conversation matches it, previewing the count and up to three senders (`SenderAddress.similarPrefix`, `MessageDao.addressesWithPrefix`, `BlockSimilarSendersDialog`). Confirming marks every matching conversation blocked and writes one prefix rule; whitelist content rules still win for OTP and bank messages. The per-message actions sheet and the single-selection "Block" path share the flow, while multi-select stays exact. Unblocking the prefix rule in Settings restores every conversation it matched, and unblocking one thread adds an exact whitelist rule so the broader prefix rule cannot re-block it.
- [x] **8.3 Spam digest and blocked statistics** — the Spam tab header now shows received spam blocked in the last 7 days, the stored total and the top five senders from `MessageDao` aggregates on existing columns (no schema change). Sender rows open the conversation on tap and write a blacklist rule on long press (`SpamDigestCard`, `ConversationsViewModel`). Outgoing replies are excluded from the counts.
- [ ] **8.4 Separate spam retention** — add `spamRetentionDays` to `SettingsStore` and a spam-only prune in `BackupScreen`/`MessageRepository`: delete provider rows by id first, then Room, and keep inbox retention independent.
- [ ] **8.5 iOS Persian localization** — `project.pbxproj` already lists `fa` in `knownRegions`, but there are no `.strings`/`.xcstrings` files, so the host UI is English-only. Add a String Catalog and localize the hardcoded SwiftUI strings, and optionally the display name.
- [ ] **8.6 iOS sandbox and rule portability** — show `FilterExplanation` in `TestFilterView`, and add rules export/import/merge and reset using the existing `exportRulesJson` / `importRulesJson` / `mergeConfigs` bindings.
- [ ] **8.7 Notification summary: mark all read** — add a summary action that marks inbox messages read and refreshes the grouped notification and widget (`Notifications.refreshSummary`, `NotificationActionReceiver`).
- [x] **8.8 Search across spam** — an “Include spam” switch appears under the tabs while an Inbox search has text. It widens the pager to `isSpam = null` (`conversationSpamScope`), so false positives are findable without leaving the Inbox, and those rows carry a Spam label (`ConversationRowItem.spamLabel`) so a result does not read as an inbox message. The Spam tab and the archive never widen, and an unfiltered Inbox still lists only inbox conversations.
- [ ] **8.9 Saved-contact block/spam consistency** — `SmsClassifier` forces contacts to `ALLOW`, so “Block” and “Move to spam” on a saved contact do not stick across a rescore. Either hide/disable those actions with an explanation or persist an explicit manual override; do not break the contacts-always-win invariant.
- [x] **8.10 OTP quick-copy** — `OtpCode` extracts a 4–8 digit code only when an OTP keyword (`رمز`, `کد`, `code`, `OTP` …) sits next to it, after normalizing Persian/Arabic-Indic digits, Arabic Kaf/Yeh and ZWNJ; tracking/reference numbers, discount codes, phone numbers and dates are rejected. The bubble action sheet gains “Copy code” only when a code is found, an allowed OTP notification gains a first-position copy action (`ACTION_COPY_CODE`), and both copy through `SensitiveClipboard` so the clip stays off the Android 13+ clipboard preview and history. `OtpCodeTest` covers the Persian, English, discount and false-positive cases.
- [ ] **8.11 CI on push and pull requests** — the current workflows only run on tags. Add a `ci.yml` with `cargo fmt --check`, `cargo clippy`, `cargo test`, `bash -n scripts` and `./gradlew testDebugUnitTest` (JDK 25), with Gradle and Rust caching.
- [x] **8.12 Rust integration tests** — `homa_core/tests/` drives the public UniFFI surface: import/export/merge round-trips (including untouched on-disk files and idempotent normalized merges), batch-vs-single verdict parity across every decision branch, `explain_sms` vs `evaluate_sms` parity with the deciding rule, and cache invalidation through `save_config`, a newly created rules file and a deleted one. The `save_config` test pins the original size and mtime, so it only passes when the cache entry is really dropped.
- [x] **8.13 Accessibility verification pass** — avatars are now decorative (`clearAndSetSemantics`) so the monogram is no longer read as a stray word; unread rows announce their state instead of relying on the colour dot; swipe-only archive/delete are mirrored as TalkBack custom actions (labelled `Archive`/`Unarchive`/`Delete`, and absent when swiping is disabled); the spam explanation title is a heading. Compose tests assert those labels and the 200% font-scale layout (the row must grow past its minimum height, and every spam-card button must stay displayed), and `./gradlew :app:lintDebug` reports no accessibility-category issues.
- [x] **8.14 Rule change impact preview and undo** — `ruleImpact` evaluates the current rules and a candidate written to a scratch file over every mirrored incoming message (chunked `evaluate_sms_batch`, saved contacts skipped because contacts always win) and counts the flips. Manual edits in the rules screen now go through `RulesViewModel.review`: a change that moves stored messages asks first with the “N to Spam / N to Inbox” breakdown, a harmless one applies immediately, and either way the screen offers an undo that restores the previous rules and re-scores. Reset, import and merge keep their own explicit confirmation dialogs and bypass the preview.
- [x] **8.15 Explain allowed messages** — the message details dialog now shows the filter decision for incoming messages: “Allowed: <step>” or “Blocked: <step>” with the matching rule template, or “Allowed: saved contact” when contact-wins short-circuits the engine. `ThreadViewModel.explainMessage` runs `explain_sms` on IO while the dialog is open and clears the answer when it closes, so a message that was allowed only because no rule matched is distinguishable from one an explicit keyword rule allowed.

---

## Phase 9 — Performance audit (2026-12-03)

> Findings from a code-level performance audit of the Android app and the Rust
> core. Ordered by expected cost on a device with a large message history.
> Nothing here changes the product invariants (offline, fail open, contacts
> win). The four high items are the first batch.

### 9.1 High

- [x] **9.1 Reuse the saved-contact index on the receive path** — `ContactUtils.savedNumberKeys()` now caches the digit index for the process (`savedNumbersCache`, invalidated by the contacts observer and the permission refresh), so the per-message `SmsClassifier` only does the in-memory match plus a confirmed lookup for real candidates instead of rescanning `Phone.CONTENT_URI` for every SMS.
- [x] **9.2 Move rules-file I/O off the main thread** — `HomaApplication.ensureDefaultRules()` only blocks the first launch (no rules file yet, where the startup sync must classify against shipped rules) and runs the legacy-default upgrade check on `appScope`; `RulesViewModel` loads on IO in a `loadJob` (import/replace/merge wait for it) and saves on IO behind a mutex; `ConversationsViewModel` batches every spam/block/undo rule rewrite into one `applySenderRuleBatch` read + write on IO; `ThreadViewModel` and `BlockedSendersViewModel` load/save on IO too, and the system block-list read runs there.
- [x] **9.3 Debounce search queries** — `ConversationsViewModel.pager` and the thread pager apply `debounce` before `flatMapLatest` with an immediate path for a blank query (`0 ms`), plus `distinctUntilChanged`, so typing no longer starts a `LIKE '%term%'` scan per keystroke.
- [x] **9.4 Rescore rules edits without re-reading the provider** — `MessageSync.syncLocked` distinguishes the provider fingerprint from the rules fingerprint: when only the rules changed (and this is not a first import) it re-classifies `dao.allMessages()` from the Room mirror without `queryProvider`, and `rescoreMirroredMessages` writes the flips in two `id IN (...)` batched updates (`SPAM_UPDATE_CHUNK = 400`) instead of one statement per row.

### 9.2 Medium

- [x] **9.5 Bound the notification summary query** — the summary now reads `unreadInboxHeaders()` (id/address/timestamp only) to filter acknowledgements and compute the badge, then loads full rows with `messagesByIds()` for at most `SUMMARY_LINES` messages, instead of deserializing every unread body on each allowed SMS.
- [x] **9.6 Verdict-only Rust path** — `evaluate_sms`/`evaluate_sms_batch` use a new `evaluate_verdict` chain built on `RegexSet::is_match` (early exit, no `Box<[bool]>` allocation) and no `FilterExplanation` cloning; `explain_sms` keeps `evaluate_compiled`, and the parity tests confirm both chains agree.
- [x] **9.7 Precompute normalized sender patterns** — `CompiledRules` stores the normalized whitelist/blacklist sender patterns alongside the parsed config, and `first_sender_match` zips rules with them, so a batch or rescore no longer re-normalizes every sender rule per message.
- [x] **9.8 Move SIM lookups off the main thread** — `ThreadViewModel` exposes `sims` as a `StateFlow` filled on `Dispatchers.IO` in `init`, seeds `selectedSubscriptionId` with `compareAndSet` so a user pick cannot be clobbered, and `ThreadScreen` collects it; the thread frame no longer binds to the phone process.
- [x] **9.9 Keep the composer draft out of the screen scope** — `MessageComposerField` gained a caller-owned `TextFieldState` overload, and `ThreadScreen` passes a `rememberTextFieldState()`; the screen reads the draft only in callbacks and effects, debounces draft writes with `snapshotFlow` + `collectLatest`, and computes the SMS counter inside the composer slot.
- [x] **9.10 Collect state with lifecycle awareness** — `collectAsState()` was replaced with `collectAsStateWithLifecycle()` in the app shell and every screen (`HomaApp`, conversations/archived, thread, new message, rules, settings, backup, blocked senders, main activity), so Room flows and import progress stop delivering while the app is stopped.
- [x] **9.11 Collect the contacts flow once per screen** — `LocalContactsVersion` is provided once by `HomaApp`, and `rememberContactLabel`/`ContactAvatar` read `rememberContactsVersion()` (falling back to a local collection when no shell is present), so one contact edit no longer wakes a collector per row.
- [x] **9.12 Move the new-message draft off the main thread** — `NewMessageViewModel` reads the saved draft on `Dispatchers.IO`, debounces `DraftStore.save` with a cancelled job (`DRAFT_SAVE_DEBOUNCE_MS = 400`), clears the draft inside the send's IO block, and flushes the last edit in `onCleared` unless the message was sent.

### 9.3 Low

- [ ] **9.13 Rust micro-optimizations** — `normalize_persian` always allocates and runs the Unicode lowercase iterator (add an ASCII fast path / borrowed return for already-normalized text); `merge_configs` is O(n·m) with a `String` per comparison (use `HashSet` keys); `import_rules_json` parses twice through `serde_json::Value`; `has_literal` allocates; `load_compiled_rules`/`load_config` do redundant `stat` calls.
- [x] **9.14 UI micro-optimizations** — `AvatarInitials.of` scans characters instead of compiling a `Regex`, and `ContactAvatar` remembers the monogram and fallback colour per label. Conversation lists hoist one clock via `rememberListNow()` (refreshed on each minute boundary) and pass it to `ConversationRowItem`, which remembers its date label, so rows no longer read `System.currentTimeMillis()` each; `Formatters` caches the default `TimeZone` (the JDK clones it on every `getDefault()`) and re-checks its id at most once a minute. The row's TalkBack archive/delete actions are built once per row behind `rememberUpdatedState`, so the fresh lambdas the list allocates on each recomposition no longer rebuild the action list.
- [ ] **9.15 Data micro-optimizations** — `providerStats` issues two provider queries per sync; `deleteOrphans` full-scans messages after every sync; `findThreadIdBlocking` queries the provider per message (cache per address); offset paging over the `GROUP BY` conversation query re-runs the aggregation for every page (consider a keyset/`address`-cursor pager if histories grow).
- [x] **9.16 Macrobenchmark tests** — `:macrobenchmark` (a `com.android.test` module) adds `StartupBenchmark` (`StartupTimingMetric`, cold start), `InboxScrollBenchmark` (`FrameTimingMetric` while flinging the inbox) and `ThreadScrollBenchmark` (the same after opening the first conversation), all run against a new release-like, R8-minified, debug-signed app `benchmark` build type; `profileable` comes from `app/src/benchmark/AndroidManifest.xml`, so release and debug APKs stay non-profileable. They report numbers on a connected device instead of asserting in CI, and the scroll tests need a seeded inbox (the thread one needs a conversation long enough to scroll).

---

## Build order

1. Rust core (`2.1`–`2.6`) → verify with `cargo test`
2. Build scripts (`3.1`–`3.2`) → generate bindings and native libraries
3. Android app (`4.1`–`4.7`) → open `android/` in Android Studio
4. iOS app + extension (`5.1`–`5.4`) → open `ios/` in Xcode
5. Final verification (`6.1`–`6.2`)
6. Android parity (`7.1`–`7.7`) → complete
7. Improvement backlog (`8.1`–`8.15`) → start at `8.4` unless a higher-priority bug appears
8. Performance audit (`9.1`–`9.15`) → `9.13`, `9.15` remain

**Prerequisites:** Rust toolchain + `cargo-ndk`, Android SDK/NDK (macOS), Xcode (macOS) for the iOS targets.
