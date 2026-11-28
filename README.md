<div dir="rtl" align="right" lang="fa">

<p align="center">
  <img src="assets/readme/logo.png" width="112" alt="لوگوی هما">
</p>

<h1 align="center">هما</h1>

<p align="center"><b>فیلتر پیامک‌های تبلیغاتی و اسپم، کاملاً روی گوشی خودتان.</b></p>

<p align="center">فارسی · <a href="README.en.md">English</a></p>

</div>

<div dir="ltr" align="center">

![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20iOS-0a7980?style=flat-square)
![Core](https://img.shields.io/badge/Core-Rust-dea584?style=flat-square&logo=rust&logoColor=white)
![Privacy](https://img.shields.io/badge/Privacy-100%25%20offline-2ea44f?style=flat-square)
![Telemetry](https://img.shields.io/badge/Telemetry-none-2ea44f?style=flat-square)
![License](https://img.shields.io/badge/License-MIT-3da639?style=flat-square)
![Stars](https://img.shields.io/github/stars/amirashouri/homa?style=flat-square&color=0a7980&label=stars)

<br>

<a href="https://github.com/amirashouri/homa/releases/latest">
  <img src="https://img.shields.io/badge/Download-Android%20APK-0a7980?style=for-the-badge&logo=android&logoColor=white" alt="دریافت APK اندروید">
</a>

</div>

<div dir="rtl" align="right" lang="fa">

هما یک اپلیکیشن متن‌باز و رایگان برای کاربران ایرانی است که پیامک‌های تبلیغاتی، مزاحم و اسپم را از پیام‌های واقعی جدا می‌کند. همهٔ پردازش‌ها روی گوشی شما انجام می‌شود و هیچ پیامکی به هیچ سروری فرستاده نمی‌شود.

> اپراتورهای موبایل و کسب‌وکارها در ایران هر روز حجم زیادی پیامک تبلیغاتی ناخواسته می‌فرستند؛ حتی بعد از لغو اشتراک. هما برای همین ساخته شده است: یک فیلتر ساده، قابل تنظیم و کاملاً خصوصی.

## دانلود و نصب

- **اندروید:** آخرین نسخهٔ APK را از [صفحهٔ انتشارها](https://github.com/amirashouri/homa/releases/latest) دریافت کنید. اگر هنوز نسخه‌ای منتشر نشده، می‌توانید خروجی ساخت (artifact) را از [گردش‌کار Android release](https://github.com/amirashouri/homa/actions/workflows/android-release.yml) دانلود کنید. اندروید ۸.۰ به بالا لازم است.
- **iOS:** از سورس بسازید (پایین‌تر توضیح داده شده). iOS ۱۶ به بالا لازم است.

بعد از نصب در اندروید، هما را به‌عنوان **اپ پیام پیش‌فرض** انتخاب کنید تا بتواند پیامک‌ها را دریافت و فیلتر کند.

## چرا هما؟

- **هیچ داده‌ای از گوشی خارج نمی‌شود.** نه سرور، نه حساب کاربری، نه آنالیتیکس.
- **بدون اینترنت کار می‌کند.** اپلیکیشن اندروید حتی مجوز دسترسی به اینترنت ندارد.
- **هوشمند در برابر ترفندهای فارسی.** کاراکترهای عربی و فارسی شبیه (`ي`/`ی`، `ك`/`ک`)، اعداد فارسی و عربی (`۲۰`/`20`)، کشیده (`تـخـفـیـف`) و نیم‌فاصله پیش از مقایسه یکسان‌سازی می‌شوند.
- **پیام‌های مهم هرگز مسدود نمی‌شوند.** کد تأیید، رمز یک‌بارمصرف، تراکنش بانکی و پیام مخاطبین شما همیشه مجاز هستند.
- **قوانین دلخواه.** فرستنده یا کلمهٔ کلیدی را با الگوی ساده (`*`) اضافه کنید.

## حریم خصوصی

هما **هیچ** داده‌ای جمع‌آوری، ذخیره یا ارسال نمی‌کند. متن پیام‌ها فقط در حافظهٔ گوشی و در یک فایل تنظیمات محلی (`homa_rules.json`) نگه‌داری می‌شود.

| مورد | وضعیت |
| --- | --- |
| سرور یا API | ❌ ندارد |
| حساب کاربری | ❌ ندارد |
| آنالیتیکس / کرش‌ریپورتینگ | ❌ ندارد |
| تبلیغات | ❌ ندارد |
| مجوز اینترنت در اندروید | ❌ درخواست نمی‌شود |
| پردازش پیامک | ✅ فقط روی دستگاه |

تنها مجوزهای درخواستی همان چیزهایی هستند که یک اپ پیامک برای کارکردن لازم دارد: خواندن، دریافت و ارسال پیامک، خواندن مخاطبین (تا پیام افراد آشنا هرگز فیلتر نشود) و نمایش اعلان.

## ویژگی‌ها

- **اندروید:** جایگزین کامل اپ پیام پیش‌فرض می‌شود؛ دریافت، فیلتر، ذخیره و نمایش پیام‌ها در دو تب «صندوق ورودی» و «اسپم».
- **iOS:** یک افزونهٔ فیلتر پیامک (`Message Filter Extension`) که پیام فرستنده‌های ناشناس را به پوشهٔ Junk منتقل می‌کند. iOS اجازهٔ جایگزینی اپ پیام را نمی‌دهد؛ بنابراین پیام‌ها حذف نمی‌شوند و فقط دسته‌بندی می‌شوند.
- **قوانین فرستنده:** تطابق دقیق، شامل یا شروع با.
- **قوانین محتوا:** کلمهٔ کلیدی یا الگو با `*`؛ مثلاً `تخفیف * درصد`.
- **مسدود کردن فرستنده‌های نام‌دار:** شناسه‌هایی مثل `Snapp` یا `دیجی‌کالا`.
- **لیست سفید:** فرستنده یا کلمه‌ای که هرگز نباید مسدود شود.
- **رابط فارسی و راست‌به‌چپ** با پشتیبانی از انگلیسی.
- **تست فیلتر:** در iOS می‌توانید یک پیامک نمونه را پیش از فعال‌سازی آزمایش کنید.

## نحوهٔ کار

</div>

<div dir="ltr">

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

</div>

<div dir="rtl" align="right" lang="fa">

منطق فیلتر یک بار در **Rust** نوشته شده و با [UniFFI](https://mozilla.github.io/uniffi-rs/) به کاتلین و سوئیفت متصل می‌شود؛ یعنی هر دو پلتفرم دقیقاً یک رفتار دارند.

## ساخت و اجرا

پیش‌نیازها: Rust، اندروید استودیو (JDK 25) و/یا Xcode روی مک.

</div>

<div dir="ltr">

```bash
# 1. Test the filtering core
cd homa_core && cargo test

# 2. Build native libraries + Kotlin bindings (Android)
./scripts/build_android.sh
# jniLibs is not committed; this script generates it before building the app.

# 3. Build native libraries + Swift bindings (iOS)
./scripts/build_ios.sh
```

</div>

<div dir="rtl" align="right" lang="fa">

`HomaCore.xcframework` در مخزن ذخیره نمی‌شود. آن را با اسکریپت بالا بسازید یا از Release یا خروجی (Artifact) گردش‌کار **iOS core** دانلود کنید. گردش‌کارهای CI فقط هنگام ساخت یک تگ جدید اجرا می‌شوند: **iOS core** فایل xcframework و **Android release** یک APK (همراه با `jniLibs`) می‌سازد و هر دو را به Release همان تگ پیوست می‌کند. اگر Secretهای `ANDROID_KEYSTORE_BASE64`، `ANDROID_KEYSTORE_PASSWORD`، `ANDROID_KEY_ALIAS` و `ANDROID_KEY_PASSWORD` تنظیم شده باشند، APK امضاشدهٔ release ساخته می‌شود؛ در غیر این صورت APK دیباگ.

سپس:

- **اندروید:** پوشهٔ `android/` را در Android Studio باز کنید و اجرا کنید. برای فعال شدن فیلتر، هما را به‌عنوان **اپ پیام پیش‌فرض** انتخاب کنید.
- **iOS:** فایل `ios/Homa.xcodeproj` را در Xcode باز کنید. بعد از نصب، از مسیر **Settings → Messages → Unknown & Spam** افزونهٔ هما را فعال کنید.

جزئیات بیشتر برای مشارکت‌کنندگان و عامل‌های هوش مصنوعی در [`AGENTS.md`](AGENTS.md) آمده است.

## محدودیت‌های شناخته‌شده

- iOS فقط اجازه می‌دهد افزونهٔ فیلتر پیام فرستنده‌های **ذخیره‌نشده در مخاطبین** را بررسی کند و تنها می‌تواند آن‌ها را Junk یا Allow دسته‌بندی کند؛ امکان حذف پیام وجود ندارد.
- فیلتر اندروید به نقش «اپ پیام پیش‌فرض» نیاز دارد؛ تا وقتی هما پیش‌فرض است، اپ پیام سیستم پیامکی دریافت نمی‌کند.
- قوانین پیش‌فرض فارسی‌محور و محافظه‌کارانه‌اند. آن‌ها را برای اسپم‌های خودتان تنظیم کنید.
- MMS به‌صورت عمدی پشتیبانی نمی‌شود؛ دریافت آن به MMSC اپراتور نیاز دارد که با وعدهٔ «بدون شبکه» سازگار نیست.

## مشارکت

از مشارکت شما استقبال می‌کنیم! اگر باگ پیدا کردید یا قانون پیش‌فرض خوبی برای اسپم‌های فارسی می‌شناسید، یک Issue یا Pull Request باز کنید.

- لطفاً هیچ کد شبکه‌ای، ردیاب یا SDK آنالیتیکس اضافه نکنید.
- برای تغییر منطق فیلتر، ابتدا تست در `homa_core/src/lib.rs` یا `normalizer.rs` بنویسید.
- قوانین پیش‌فرض را در هر سه محل (Rust، iOS و اندروید) هماهنگ نگه دارید.

## مجوز

این پروژه تحت مجوز **MIT** منتشر می‌شود. استفاده، تغییر و توزیع آن آزاد است.

</div>
