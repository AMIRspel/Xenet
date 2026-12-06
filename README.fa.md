<div align="center">

# Xenet (زنت)

**کلاینت اندروید سریع، سبک و مینیمال برای مدیریت و تست کانفیگ‌های Xray**

مدیریت لینک‌های سابسکریپشن، تست واقعی پینگ و سرعت، اتصال هوشمند به سریع‌ترین سرور با یک کلیک، تست سرعت دقیق اینترنت کلودفلر و بهینه‌سازی اختصاصی برای اینترنت ایران.

[![Latest Release](https://img.shields.io/github/v/release/AMIRspel/Xenet?style=flat-square&label=%D8%A2%D8%AE%D8%B1%DB%8C%D9%86%20%D9%86%D8%B3%D8%AE%D9%87&color=13774a)](https://github.com/AMIRspel/Xenet/releases/latest)
[![Android CI](https://img.shields.io/github/actions/workflow/status/AMIRspel/Xenet/android-build.yml?style=flat-square&label=%D8%A8%DB%8C%D9%84%D8%AF%20%D9%88%20%D8%AA%D8%B3%D8%AA)](https://github.com/AMIRspel/Xenet/actions)
[![License: GPL-3.0](https://img.shields.io/badge/%D9%84%D8%A7%DB%8C%D8%B3%D9%86%D8%B3-GPL--3.0-blue.svg?style=flat-square)](LICENSE)
[![Android 5.0+](https://img.shields.io/badge/%D8%A7%D9%86%D8%AF%D8%B1%D9%88%DB%8C%D8%AF-5.0%2B-3DDC84?style=flat-square)](https://github.com/AMIRspel/Xenet/releases/latest)

[**English README**](README.md) · [**دانلود آخرین نسخه (APK)**](https://github.com/AMIRspel/Xenet/releases/latest) · [**کانال تلگرام**](https://t.me/XenetVPN) · [**پشتیبانی**](https://t.me/XenetSup) · [**ربات تلگرام**](https://t.me/XenetBot)

</div>

---

<div dir="rtl">

## دانلود برنامه

آخرین نسخه امضاشده **Xenet** را از صفحه **[Releases](https://github.com/AMIRspel/Xenet/releases/latest)** دانلود کنید:

| فایل APK | مناسب برای |
| --- | --- |
| **`Xenet-*-universal.apk`** | **پیشنهادی** — قابل نصب روی تمام گوشی‌ها و تبلت‌های اندرویدی |
| **`Xenet-*-arm64-v8a.apk`** | گوشی‌های جدید ۶۴ بیتی (حجم کمتر) |
| **`Xenet-*-armeabi-v7a.apk`** | گوشی‌های قدیمی‌تر ۳۲ بیتی |

> **نکته درباره آپدیت:** از نسخه `v1.3` به بعد، تمام نسخه‌های منتشرشده با کلید ریلیز دائمی یکسان امضا می‌شوند و مستقیم روی نسخه قبلی بدون نیاز به حذف برنامه آپدیت می‌شوند. فایل `SHA256SUMS.txt` نیز برای بررسی اصالت فایل‌ها در هر ریلیز قرار دارد.

---

## امکانات و ویژگی‌های کلیدی

| ویژگی | توضیحات |
| --- | --- |
| **اتصال هوشمند به سریع‌ترین کانفیگ (⚡)** | با لمس آیکون صاعقه در کادر هر ساب یا گروه، برنامه از تمام کانفیگ‌ها تست سرعت واقعی می‌گیرد و به‌طور خودکار به سریع‌ترین سرور متصل می‌شود. |
| **تست پینگ واقعی (Real Ping — ۵ برابر سریع‌تر)** | به‌جای پینگ خام و غیرواقعی TCP، تأخیر واقعی HTTP/HTTPS (`generate_204`) را از داخل هسته Xray و به‌صورت ۵ سرور هم‌زمان اندازه‌گیری می‌کند و سرورها را مرتب می‌سازد. |
| **تست سرعت واقعی (Real Test)** | ابتدا پینگ واقعی پروکسی را چک می‌کند و سپس سرعت دانلود واقعی هر سرور را می‌سنجد؛ برچسب کیفیت (`Fast` / `Good` / `Fair` / `Slow`) و گزارش کامل با نگه‌داشتن روی هر کانفیگ نمایش داده می‌شود. |
| **ماندگاری گزارش‌های تست** | نتایج تست هر کانفیگ به‌صورت رمزنگاری‌شده ذخیره می‌شود و با بستن و باز کردن مجدد برنامه پاک نمی‌شود (تا زمانی که دوباره تست بگیرید یا لینک ساب را آپدیت کنید). |
| **صفحه اختصاصی تست سرعت کلودفلر** | در بخش **Settings → Internet & VPN speed test** با دکمه شروع، سرعت دقیق **پینگ، جیتر، دانلود، آپلود، مسیر/ISP و IP** را (در صورت اتصال VPN، اول با VPN و سپس بدون VPN) می‌سنجد و با یک کلیک گزارش متنی آن را کپی می‌کند. |
| **توقف و وصل مجدد خودکار هنگام قطعی نت** | هر زمان اینترنت گوشی قطع شود (مثلاً هنگام زنگ خوردن گوشی و قطع دیتای موبایل)، اتصال کانفیگ را تمیز متوقف می‌کند و به‌محض بازگشت اینترنت، خودکار دوباره متصل می‌شود. |
| **تنظیمات آماده برای اینترنت ایران (Iran / Anti-DPI Preset)** | با یک کلیک در بخش **Connection settings** تنظیمات بهینه ضد فیلترینگ (`MTU 1280`، `TLS Hello Fragment 50-100 / 1-3ms`، `TCP Keep-Alive`، DNS کلودفلر و ۵ بار تلاش مجدد) را فعال کنید. |
| **مدیریت هوشمند برنامه‌ها (App Routing)** | رابط کاربری مدرن با ۳ حالت واضح (**All apps** / **Bypass VPN** / **Only VPN**)، آیکون واقعی برنامه‌ها، جستجو و اعمال فوری روی تونل فعال. |
| **افزودن آسان کانفیگ و ساب** | پشتیبانی از کلیپ‌بورد، لینک مستقیم، JSON خروجی Xray، اسکن QR Code و لینک سابسکریپشن HTTPS با محافظت در برابر خراب شدن لیست هنگام خطای آپدیت. |

---

## پروتکل‌های پشتیبانی‌شده

مبتنی بر هسته **Xray-core** (`AndroidLibXrayLite`):

- **پشتیبانی می‌شود:** `VLESS` (از جمله Reality و Vision)، `VMess`، `Trojan`، `Shadowsocks`، **`SSH`** (پشتیبانی از لینک `ssh://`، کدهای اشتراک‌گذاری **`npvt-ssh://`** برنامه NPV Tunnel، دکمه ویرایش مستقیم SSH، استخر ۲ سشن هم‌زمان با AES-GCM/ChaCha20 و پشتیبانی از SNI)، `SOCKS`، `HTTP(S)` و کانفیگ‌های استاندارد Xray Outbound JSON.
- **پشتیبانی نمی‌شود:** `Hysteria2`، `TUIC`، `SSR` و پلاگین‌های Shadowsocks.

---

## بهینه‌سازی برای اینترنت ایران

- **پریست تک‌کلیکی ایران:** وارد **Settings → Connection settings → Iran / Anti-DPI preset** شوید تا بهترین تنظیمات فرگمنت، MTU و Keep-Alive بدون دست‌کاری کانفیگ‌های اصلی اعمال شود.
- **بافر ۳۲ کیلوبایتی Xray و `tcpNoDelay`:** برای کاهش تأخیر در هندشیک و افزایش سرعت دانلود/آپلود در مسیرهای بین‌المللی به‌صورت پیش‌فرض فعال است.
- **حل DNS در سمت سرور پروکسی:** جلوگیری از اختلال و مسمومیت DNS در شبکه اپراتورها.

---

## ساخت از سورس (Build from Source)

**پیش‌نیازها:** JDK 21، Android SDK Platform 35، Build Tools 35.0.0.

```sh
./gradlew :app:testReleaseUnitTest :app:lintRelease :app:assembleDebug
```

- **شناسه برنامه:** `app.xenet.client.v1`
- **نسخه فعلی:** `2.0` (`versionCode 111`)
- **تست و انتشار خودکار:** با هر تغییر روی مخزن، **۱۴۷ تست واحد** و Android Lint از طریق [GitHub Actions](.github/workflows/android-build.yml) اجرا می‌شود.

---

## ارتباط و پشتیبانی

- **کانال تلگرام:** [@XenetVPN](https://t.me/XenetVPN)
- **پشتیبانی:** [@XenetSup](https://t.me/XenetSup)
- **ربات تلگرام:** [@XenetBot](https://t.me/XenetBot)

## لایسنس

این پروژه تحت مجوز [GPL-3.0](LICENSE) منتشر شده است.

</div>
