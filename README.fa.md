<div align="center">

# Xenet (زنت)

**کلاینت اندروید سریع، سبک و مینیمال با پشتیبانی از Xray و SSH پرسرعت**

مدیریت سابسکریپشن‌ها، ایمپورت کانفیگ‌های Xray و کدهای **`npvt-ssh://`** (NPV Tunnel)، تست واقعی پینگ و سرعت، اتصال هوشمند به سریع‌ترین سرور با یک کلیک، ضد تبلیغ ۳ لایه و تست سرعت دقیق کلودفلر.

[![Latest Release](https://img.shields.io/github/v/release/AMIRspel/Xenet?style=flat-square&label=%D8%A2%D8%AE%D8%B1%DB%8C%D9%86%20%D9%86%D8%B3%D8%AE%D9%87&color=13774a)](https://github.com/AMIRspel/Xenet/releases/latest)
[![Android CI](https://img.shields.io/github/actions/workflow/status/AMIRspel/Xenet/android-build.yml?style=flat-square&label=%D8%A8%DB%8C%D9%84%D8%AF%20%D9%88%20%D8%AA%D8%B3%D8%AA)](https://github.com/AMIRspel/Xenet/actions)
[![License: GPL-3.0](https://img.shields.io/badge/%D9%84%D8%A7%DB%8C%D8%B3%D9%86%D8%B3-GPL--3.0-blue.svg?style=flat-square)](LICENSE)
[![Android 7.0+](https://img.shields.io/badge/%D8%A7%D9%86%D8%AF%D8%B1%D9%88%DB%8C%D8%AF-7.0%2B-3DDC84?style=flat-square)](https://github.com/AMIRspel/Xenet/releases/latest)

[**🇬🇧 English README**](README.md) · [**دانلود آخرین نسخه (APK)**](https://github.com/AMIRspel/Xenet/releases/latest) · [**کانال تلگرام**](https://t.me/XenetVPN) · [**پشتیبانی**](https://t.me/XenetSup) · [**ربات تلگرام**](https://t.me/XenetBot)

</div>

---

<div dir="rtl">

## دانلود برنامه

آخرین نسخه امضاشده **Xenet** را از صفحه **[Releases](https://github.com/AMIRspel/Xenet/releases/latest)** دانلود کنید:

| فایل | مناسب برای |
| --- | --- |
| **`Xenet-*-universal.apk`** | **اندروید (پیشنهادی)** — قابل نصب روی تمام گوشی‌ها و تبلت‌های اندروید ۷ به بالا |
| **`Xenet-*-arm64-v8a.apk`** | گوشی‌های اندروید ۶۴ بیتی (حجم کمتر) |
| **`Xenet-*-armeabi-v7a.apk`** | گوشی‌های اندروید ۳۲ بیتی |
| **`Xenet-*-windows-amd64.zip`** | **ویندوز ۱۰ و ۱۱ (۶۴ بیتی)** — نسخه پرتابل همراه با Xray-core و درایور Wintun (System Proxy + TUN) |
| **`Xenet-*-linux-amd64.deb`** | **لینوکس اوبونتو / دبیان (۶۴ بیتی)** — بسته نصبی `.deb` |
| **`Xenet-*-linux-amd64.tar.gz`** | **سایر توزیع‌های لینوکس (۶۴ بیتی)** — نسخه پرتابل |

> **آپدیت بدون حذف برنامه:** تمام نسخه‌ها از `v1.1` به بعد با کلید ریلیز دائمی یکسان امضا می‌شوند و مستقیم روی نسخه قبلی بدون نیاز به پاک کردن برنامه آپدیت می‌شوند. فایل `SHA256SUMS.txt` نیز برای بررسی اصالت فایل‌ها در هر ریلیز قرار دارد.

---

## امکانات و ویژگی‌های کلیدی

| ویژگی | توضیحات |
| --- | --- |
| **هسته جامع Xray-core v26.7.5 (سازگار با قدیم و جدید)** | پشتیبانی کامل از **VLESS Encryption** (`mlkem768x25519plus`)، **XHTTP** (`packet-up` و `stream-up`)، پارامترهای **`vcn` / `pcs` / `ech` / `pqv`**، کانفیگ‌های بدون TLS (`httpupgrade`/`ws` با `security=none`) و سازگاری خودکار با کانفیگ‌های قدیمی (`allowInsecure=1` و `splithttp`). |
| **آپدیت خودکار ساب (پیش‌فرض هر ۸ ساعت)** | به‌روزرسانی خودکار لینک‌های ساب در پس‌زمینه و هنگام باز کردن برنامه، با قابلیت تنظیم بازه زمانی (`خاموش`، `۱`، `۳`، `۶`، `۸`، `۱۲` یا `۲۴` ساعت) در تنظیمات اتصال. |
| **اتصال هوشمند به سریع‌ترین کانفیگ (⚡)** | با لمس آیکون صاعقه در کادر هر ساب یا گروه، برنامه از تمام کانفیگ‌ها تست سرعت واقعی می‌گیرد و به‌طور خودکار به سریع‌ترین سرور متصل می‌شود. |
| **موتور پرسرعت SSH + ایمپورت NPV Tunnel** | استخر **۲ سشن موازی SSH** برای حذف گلوگاه TCP، رمزنگاری سریع `AES-GCM`/`ChaCha20`، بافر ۵۱۲ کیلوبایتی، پشتیبانی از `SSH-SSL (SNI)`، دکمه **ویرایش (Edit)** روی کانفیگ‌های SSH و ایمپورت مستقیم کدهای **`npvt-ssh://`** برنامه NPV Tunnel. |
| **تست پینگ واقعی (۵× موازی) و Real Test** | به‌جای پینگ خام و غیرواقعی TCP، تأخیر واقعی HTTP/HTTPS (`generate_204`) را از داخل هسته اندازه‌گیری می‌کند و در Real Test سرعت دانلود واقعی را با برچسب کیفیت (`Fast`/`Good`/`Fair`/`Slow`) و گزارش کامل نمایش می‌دهد. |
| **ماندگاری گزارش‌های تست** | نتایج تست هر کانفیگ در حافظه رمزنگاری‌شده ذخیره می‌شود و با بستن و باز کردن مجدد برنامه پاک نمی‌شود (تا زمان تست مجدد یا آپدیت لینک ساب). |
| **صفحه اختصاصی تست سرعت کلودفلر** | صفحه تمام‌صفحه **Speed Test** در تنظیمات با گیج سرعت انیمیشن‌دار، دکمه شروع، اندازه‌گیری دقیق پینگ، جیتر، دانلود، آپلود، مسیر/ISP و IP (مقایسه VPN و اینترنت مستقیم) و دکمه **Copy report**. |
| **ضد تبلیغ ۳ لایه (ON / OFF)** | ترکیب دیتابیس `geosite:category-ads-all` با پاسخ فوری `HTTP 403`، بیش از ۸۵ شبکه تبلیغاتی، پاپ‌آپ، ردیاب و ۱۸ شبکه تبلیغاتی ایرانی (یکتانت، تپسل، ادیوری، نجوا و...) و AdGuard DNS (IPv4 + IPv6). |
| **حالت ضد فیلترینگ ایران (ON / OFF)** | دکمه فعال/غیرفعال در **Connection Settings** با `MTU 1280`، فرگمنت `TLS Hello` (`50–100` / `1–3 ms`)، `TCP Keep-Alive` و ۵ بار تلاش مجدد، به‌همراه بافر ۳۲ کیلوبایتی Xray و `tcpNoDelay`. |
| **توقف و وصل مجدد خودکار هنگام قطعی نت** | هنگام قطع شدن اینترنت (مثلاً زنگ خوردن گوشی و قطع دیتای موبایل) اتصال را تمیز متوقف می‌کند و به‌محض بازگشت نت، خودکار با پورت تازه متصل می‌شود — بدون قطعی‌های بی‌دلیل ناشی از تغییر آنتن‌دهی. |
| **مدیریت مدرن برنامه‌ها (App Routing)** | ۳ تب واضح (**All apps** / **Bypass VPN** / **Only VPN**) با آیکون واقعی برنامه‌ها، جستجو، سوییچ‌های مدرن و اعمال فوری روی تونل فعال. |
| **رابط کاربری روان و سبک** | اسکرول ۶۰ تا ۱۲۰ فریم سخت‌افزاری بدون لگ، تم روشن و تاریک، اعلان‌های شناور با محو شدن خودکار، ایمپورت از کلیپ‌بورد/QR/JSON/ساب و دسترسی سریع به تلگرام و گیت‌هاب. |

---

## پروتکل‌های پشتیبانی‌شده

- **هسته Xray (`AndroidLibXrayLite`):** `VLESS` (شامل Reality و Vision)، `VMess`، `Trojan`، `Shadowsocks`، `SOCKS`، `HTTP(S)` و Xray Outbound JSON.
- **موتور SSH پرسرعت (`JSch`):** لینک‌های `ssh://`، کدهای **`npvt-ssh://`** (NPV Tunnel) و فرم افزودن/ویرایش SSH با پشتیبانی از `SNI` — یکپارچه با Xray (پشتیبانی کامل از ضد تبلیغ، تست پینگ/سرعت، اتصال هوشمند و App Routing).
- **پشتیبانی نمی‌شود:** `Hysteria2`، `TUIC`، `SSR` و پلاگین‌های Shadowsocks.

---

## ساخت از سورس (Build from Source)

**پیش‌نیازها:** JDK 21، Android SDK Platform 35، Build Tools 35.0.0.

```sh
./gradlew :app:testReleaseUnitTest :app:lintRelease :app:assembleDebug
```

- **شناسه برنامه:** `app.xenet.client.v1`
- **نسخه فعلی:** `1.1` (`versionCode 112`)
- **تست و انتشار خودکار:** با هر تغییر روی مخزن، **۱۴۷ تست واحد** و Android Lint از طریق [GitHub Actions](.github/workflows/android-build.yml) اجرا می‌شود.

---

## ارتباط و پشتیبانی

- **گیت‌هاب پروژه:** [AMIRspel/Xenet](https://github.com/AMIRspel/Xenet)
- **کانال تلگرام:** [@XenetVPN](https://t.me/XenetVPN)
- **پشتیبانی:** [@XenetSup](https://t.me/XenetSup)
- **ربات تلگرام:** [@XenetBot](https://t.me/XenetBot)

## لایسنس

این پروژه تحت مجوز [GPL-3.0](LICENSE) منتشر شده است.

</div>
