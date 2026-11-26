<div dir="rtl">

# هما (Homa)

**فیلتر پیامک‌های تبلیغاتی و اسپم، کاملاً روی گوشی خودتان.**

هما یک اپلیکیشن متن‌باز و رایگان برای کاربران ایرانی است که پیامک‌های تبلیغاتی، مزاحم و اسپم را از پیام‌های واقعی جدا می‌کند. همهٔ پردازش‌ها روی دستگاه شما انجام می‌شود؛ هیچ پیامکی به هیچ سروری فرستاده نمی‌شود.

> اپراتورهای موبایل و کسب‌وکارها در ایران هر روز حجم زیادی پیامک تبلیغاتی ناخواسته ارسال می‌کنند — حتی بعد از لغو اشتراک. هما برای همین ساخته شده است: یک فیلتر ساده، قابل تنظیم و کاملاً خصوصی.

## چرا هما؟

- **هیچ داده‌ای از گوشی خارج نمی‌شود.** نه سرور، نه حساب کاربری، نه آنالیتیکس.
- **بدون اینترنت کار می‌کند.** اپلیکیشن اندروید حتی مجوز دسترسی به اینترنت ندارد.
- **هوشمند در برابر ترفندهای فارسی.** کاراکترهای عربی/فارسی شبیه (`ي`/`ی`، `ك`/`ک`)، اعداد فارسی و عربی (`۲۰`/`20`)، کشیده (`تـخـفـیـف`) و نیم‌فاصله قبل از مقایسه یکسان‌سازی می‌شوند.
- **پیام‌های مهم هرگز مسدود نمی‌شوند.** کد تأیید، رمز یک‌بارمصرف، تراکنش بانکی و پیام‌های مخاطبین شما همیشه مجاز هستند.
- **قوانین دلخواه.** فرستنده یا کلمهٔ کلیدی را با الگوی ساده (`*`) اضافه کنید.

## حریم خصوصی

هما **هیچ** داده‌ای جمع‌آوری، ذخیره یا ارسال نمی‌کند. متن پیام‌ها فقط در حافظهٔ خود گوشی و در یک فایل تنظیمات محلی (`homa_rules.json`) نگه‌داری می‌شود.

| مورد | وضعیت |
| --- | --- |
| سرور یا API | ❌ ندارد |
| حساب کاربری | ❌ ندارد |
| آنالیتیکس / کرش‌ریپورتینگ | ❌ ندارد |
| تبلیغات | ❌ ندارد |
| مجوز اینترنت در اندروید | ❌ درخواست نمی‌شود |
| پردازش پیامک | ✅ فقط روی دستگاه |

تنها مجوزهای درخواستی، همان چیزهایی هستند که یک اپ پیامک برای کارکردن لازم دارد: خواندن/دریافت/ارسال پیامک، خواندن مخاطبین (برای اینکه پیام افراد آشنا هرگز فیلتر نشود) و نمایش اعلان.

## ویژگی‌ها

- **اندروید:** جایگزین کامل اپ پیام پیش‌فرض می‌شود؛ دریافت، فیلتر، ذخیره و نمایش پیام‌ها در دو تب «صندوق ورودی» و «اسپم».
- **iOS:** یک افزونهٔ فیلتر پیامک (`Message Filter Extension`) که پیام‌های فرستنده‌های ناشناس را به پوشهٔ Junk منتقل می‌کند. iOS اجازهٔ جایگزینی اپ پیام را نمی‌دهد، بنابراین پیام‌ها حذف نمی‌شوند؛ فقط دسته‌بندی می‌شوند.
- **قوانین فرستنده:** تطابق دقیق، شامل یا شروع با.
- **قوانین محتوا:** کلمهٔ کلیدی یا الگو با `*` — مثلاً `تخفیف * درصد`.
- **مسدود کردن فرستنده‌های نام‌دار:** شناسه‌هایی مثل `Snapp` یا `دیجی‌کالا`.
- **لیست سفید:** فرستنده یا کلمه‌ای که هرگز نباید مسدود شود.
- **رابط فارسی و راست‌به‌چپ** با پشتیبانی از انگلیسی.
- **تست فیلتر:** در iOS می‌توانید یک پیامک نمونه را قبل از فعال‌سازی آزمایش کنید.

## نحوهٔ کار

```
پیامک ورودی
   │
   ├─ اندروید: SmsReceiver ──► مخاطب ذخیره‌شده؟ ── بله ──► مجاز
   │                              │ خیر
   │                              ▼
   └─ iOS: Message Filter ──► هستهٔ Rust (هما)
                                  │
                    ۱. لیست سفید فرستنده   ──► مجاز
                    ۲. لیست سفید محتوا     ──► مجاز
                    ۳. فرستندهٔ نام‌دار     ──► اسپم
                    ۴. لیست سیاه فرستنده   ──► اسپم
                    ۵. لیست سیاه محتوا     ──► اسپم
                    ۶. در غیر این صورت     ──► مجاز
```

منطق فیلتر یک بار در **Rust** نوشته شده و با [UniFFI](https://mozilla.github.io/uniffi-rs/) به کاتلین و سوئیفت متصل می‌شود. یعنی هر دو پلتفرم دقیقاً یک رفتار دارند.

## ساخت و اجرا

پیش‌نیازها: Rust، اندروید استودیو (JDK 25) و/یا Xcode روی مک.

```bash
# ۱. تست هستهٔ فیلتر
cd homa_core && cargo test

# ۲. ساخت کتابخانهٔ بومی و اتصال‌های کاتلین (اندروید)
./scripts/build_android.sh
# فایل‌های jniLibs در مخزن ذخیره نمی‌شوند و با این اسکریپت ساخته می‌شوند.

# ۳. ساخت کتابخانهٔ بومی و اتصال‌های سوئیفت (iOS)
./scripts/build_ios.sh
```

`HomaCore.xcframework` در مخزن ذخیره نمی‌شود. آن را با اسکریپت بالا بسازید یا از Release یا خروجی (Artifact) گردش‌کار **iOS core** دانلود کنید. گردش‌کارهای CI فقط هنگام ساخت یک تگ جدید اجرا می‌شوند: **iOS core** فایل xcframework و **Android release** یک APK (همراه با `jniLibs`) می‌سازد و هر دو را به Release همان تگ پیوست می‌کند. اگر Secretهای `ANDROID_KEYSTORE_BASE64`، `ANDROID_KEYSTORE_PASSWORD`، `ANDROID_KEY_ALIAS` و `ANDROID_KEY_PASSWORD` تنظیم شده باشند، APK امضاشدهٔ release ساخته می‌شود؛ در غیر این صورت APK دیباگ.

سپس:

- اندروید: پوشهٔ `android/` را در Android Studio باز کنید و اجرا کنید. برای فعال شدن فیلتر، هما را به‌عنوان **اپ پیام پیش‌فرض** انتخاب کنید.
- iOS: `ios/Homa.xcodeproj` را در Xcode باز کنید. بعد از نصب، از مسیر **Settings → Messages → Unknown & Spam** افزونهٔ هما را فعال کنید.

جزئیات بیشتر برای مشارکت‌کنندگان و عامل‌های هوش مصنوعی در [`AGENTS.md`](AGENTS.md) آمده است.

## مشارکت

از مشارکت شما استقبال می‌کنیم! اگر باگ پیدا کردید یا قانون پیش‌فرض خوبی برای اسپم‌های فارسی می‌شناسید، یک Issue یا Pull Request باز کنید.

- لطفاً هیچ کد شبکه‌ای، ردیاب یا SDK آنالیتیکس اضافه نکنید.
- برای تغییر منطق فیلتر، ابتدا تست در `homa_core/src/lib.rs` یا `normalizer.rs` بنویسید.
- قوانین پیش‌فرض را در هر سه محل (Rust، iOS و اندروید) هماهنگ نگه دارید.

## مجوز

این پروژه تحت مجوز **MIT** منتشر می‌شود. استفاده، تغییر و توزیع آن آزاد است.

---

</div>

<div dir="ltr">

# Homa (هما)

**A fully local SMS spam & ad blocker for Persian users.**

Homa is a free, open-source app that separates unwanted advertising and spam SMS from real messages. All processing happens on your device — no message ever leaves your phone.

> Mobile carriers and businesses in Iran send huge volumes of unsolicited advertising SMS, often even after users opt out. Homa exists to fix that: a simple, configurable, completely private filter.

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

`HomaCore.xcframework` is not committed. Generate it with the script above, or download it from the **iOS core** release/workflow artifact. CI runs only when a new tag is created: **iOS core** builds the xcframework and **Android release** builds an APK (with `jniLibs`), and both are attached to that tag's GitHub Release. If the `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD` secrets are set, the workflow produces a signed release APK; otherwise it falls back to the debug-signed APK.

Then:

- **Android:** open `android/` in Android Studio and run. Set Homa as the **default SMS app** so it can receive and filter messages.
- **iOS:** open `ios/Homa.xcodeproj` in Xcode. After installing, enable the Homa extension under **Settings → Messages → Unknown & Spam**.

See [`AGENTS.md`](AGENTS.md) for a deeper architecture overview and contributor notes.

## Known limitations

- iOS only lets a filter extension inspect messages from senders **not saved in Contacts**, and it can only classify them as Junk/Allow — it cannot delete them.
- Android filtering requires Homa to hold the default SMS role; the system Messages app will not receive SMS while Homa is default.
- The default rules are Persian-oriented and intentionally conservative. Tune them for your own spam.

## Contributing

Contributions are welcome! Open an issue or pull request if you find a bug or know a good default rule for Persian spam.

- Please do **not** add networking code, trackers, or analytics SDKs.
- Add a test in `homa_core/src/lib.rs` or `normalizer.rs` when changing filter logic.
- Keep the default rules in sync across Rust, iOS, and Android.

## License

Released under the **MIT License**. Free to use, modify, and distribute.

</div>
