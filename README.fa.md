<div align="center">

<img src="docs/banner.svg" alt="Xenet — کلاینت سریع و مینیمال برای اندروید، ویندوز و لینوکس" width="100%" />

<br/>

[![آخرین نسخه](https://img.shields.io/github/v/release/AMIRspel/Xenet?style=flat-square&label=%D9%86%D8%B3%D8%AE%D9%87&color=13774a)](https://github.com/AMIRspel/Xenet/releases/latest)
[![بیلد اندروید](https://img.shields.io/github/actions/workflow/status/AMIRspel/Xenet/android-build.yml?style=flat-square&label=Android&logo=android&logoColor=white)](https://github.com/AMIRspel/Xenet/actions/workflows/android-build.yml)
[![بیلد دسکتاپ](https://img.shields.io/github/actions/workflow/status/AMIRspel/Xenet/desktop-build.yml?style=flat-square&label=Desktop&logo=go&logoColor=white)](https://github.com/AMIRspel/Xenet/actions/workflows/desktop-build.yml)
[![لایسنس](https://img.shields.io/badge/License-GPL--3.0-2b3137?style=flat-square)](LICENSE)

[**🇬🇧 English**](README.md) · [**📢 کانال تلگرام**](https://t.me/XenetVPN) · [**🤖 ربات**](https://t.me/XenetBot) · [**💬 پشتیبانی**](https://t.me/XenetSup)

</div>

---

<div dir="rtl">

## دانلود مستقیم — Xenet نسخه `v1.1`

بدون نیاز به ورود به صفحه Releases، مستقیماً روی سیستم‌عامل خود بزنید تا دانلود شروع شود:

### اندروید (۷.۰ به بالا)

<p>
  <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.1/Xenet-1.1-universal.apk">
    <img src="https://img.shields.io/badge/%D8%AF%D8%A7%D9%86%D9%84%D9%88%D8%AF_APK-%D9%86%D8%B3%D8%AE%D9%87_%D8%AC%D8%A7%D9%85%D8%B9_(%D9%BE%DB%8C%D8%B4%D9%86%D9%87%D8%A7%D8%AF%DB%8C)-13774a?style=for-the-badge&logo=android&logoColor=white" alt="دانلود نسخه جامع اندروید" />
  </a>
</p>

- نسخه‌های دیگر: [۶۴ بیتی (ARM64)](https://github.com/AMIRspel/Xenet/releases/download/v1.1/Xenet-1.1-arm64-v8a.apk) · [۳۲ بیتی (ARMv7)](https://github.com/AMIRspel/Xenet/releases/download/v1.1/Xenet-1.1-armeabi-v7a.apk)
- امضاشده با کلید دائمی — مستقیماً روی نسخه قبلی بدون حذف برنامه آپدیت می‌شود.

### ویندوز (۱۰ و ۱۱ · ۶۴ بیتی)

<p>
  <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.1/Xenet-1.1-windows-amd64.zip">
    <img src="https://img.shields.io/badge/%D8%AF%D8%A7%D9%86%D9%84%D9%88%D8%AF_ZIP-%D9%88%DB%8C%D9%86%D8%AF%D9%88%D8%B2_64_%D8%A8%DB%8C%D8%AA%DB%8C-0078D4?style=for-the-badge&logo=windows&logoColor=white" alt="دانلود نسخه ویندوز" />
  </a>
</p>

- نسخه پرتابل کامل شامل `Xenet.exe`، هسته جامع `xray.exe` و درایور `wintun.dll`.
- پشتیبانی از **System Proxy**، **TUN Mode** (درخواست دسترسی خودکار UAC) و **System Tray** کنار ساعت.

### لینوکس (۶۴ بیتی)

<p>
  <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.1/Xenet-1.1-linux-amd64.deb">
    <img src="https://img.shields.io/badge/%D8%AF%D8%A7%D9%86%D9%84%D9%88%D8%AF_.DEB-%D8%A7%D9%88%D8%A8%D9%88%D9%86%D8%AA%D9%88_%2F_%D8%AF%D8%A8%DB%8C%D8%A7%D9%86-E95420?style=for-the-badge&logo=ubuntu&logoColor=white" alt="دانلود بسته لینوکس DEB" />
  </a>
  &nbsp;
  <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.1/Xenet-1.1-linux-amd64.tar.gz">
    <img src="https://img.shields.io/badge/%D8%AF%D8%A7%D9%86%D9%84%D9%88%D8%AF_.TAR.GZ-%D8%B3%D8%A7%DB%8C%D8%B1_%D8%AA%D9%88%D8%B2%DB%8C%D8%B9%E2%80%8C%D9%87%D8%A7-30363D?style=for-the-badge&logo=linux&logoColor=white" alt="دانلود نسخه پرتابل لینوکس" />
  </a>
</p>

- شامل هسته جامع `xray`، کنترل از **System Tray** و فعال‌سازی یک‌باره **TUN Mode** با Polkit (بدون اجرای گرافیکی با Root).

> **بررسی اصالت فایل‌ها:** [SHA256 اندروید](https://github.com/AMIRspel/Xenet/releases/download/v1.1/SHA256SUMS.txt) · [SHA256 دسکتاپ](https://github.com/AMIRspel/Xenet/releases/download/v1.1/DESKTOP-SHA256SUMS.txt) · [آرشیو نسخه‌ها](https://github.com/AMIRspel/Xenet/releases)

<details>
<summary><b>راهنمای سریع نصب و فعال‌سازی TUN Mode</b></summary>

- **اندروید:** فایل `Xenet-1.1-universal.apk` را نصب کنید. می‌توانید کاشی سریع **Xenet** را در نوار اعلان کنار Wi-Fi و بلوتوث اضافه کنید.
- **ویندوز:** فایل `Xenet-1.1-windows-amd64.zip` را استخراج و `Xenet.exe` را اجرا کنید. در اولین اجرا برای حالت VPN کامل روی **Grant TUN Permission** بزنید یا از **System Proxy** استفاده کنید.
- **لینوکس (اوبونتو / دبیان):**
  ```bash
  sudo apt install ./Xenet-1.1-linux-amd64.deb
  xenet
  ```
- **لینوکس (پرتابل):** فایل `Xenet-1.1-linux-amd64.tar.gz` را اکسترکت و `./Xenet` را اجرا کنید.

</details>

---

## امکانات و ویژگی‌های کلیدی

- **هسته جامع Xray-core (سازگار با قدیم و جدید):** اتصال همزمان به کانفیگ‌های جدید ۲۰۲۶ (**VLESS Encryption** `mlkem768x25519plus`، **XHTTP**، `vcn`، `pcs`، `ech`، REALITY `pqv`) و کانفیگ‌های قدیمی و بدون TLS (`httpupgrade`/`ws` با `security=none`، `splithttp` و پین خودکار گواهی برای `allowInsecure=1`).
- **موتور پرسرعت SSH + ایمپورت NPV Tunnel:** استخر ۲ سشن موازی SSH (`ChaCha20-Poly1305` / `AES-GCM`، بافر ۵۱۲ کیلوبایت، پشتیبانی `SSH-SSL`)، دکمه **ویرایش** و ایمپورت مستقیم **`npvt-ssh://`**.
- **اتصال هوشمند (⚡) و تست واقعی:** تست پینگ واقعی ۵× موازی (`generate_204`)، تست سرعت واقعی، ذخیره نتایج و اتصال خودکار به سریع‌ترین سرور.
- **نمایش حجم باقی‌مانده، تاریخ انقضا و آپدیت خودکار ساب:** خواندن هدر `Subscription-Userinfo` با نوار پیشرفت رنگی زیر هر ساب + آپدیت خودکار هر **۸ ساعت** (قابل تنظیم).
- **تست سرعت کلودفلر:** گیج انیمیشن‌دار با پینگ میانه، جیتر، دانلود، آپلود، IP و ISP (مقایسه VPN و اینترنت مستقیم).
- **تنظیمات کامل اتصال:** عبور مستقیم شبکه داخلی (LAN) و **سایت‌های ایرانی (`.ir`)**، Sniffing، Domain Strategy، ۵ سرور DNS، MTU، کلید IPv6، Keep-Alive، TCP Fast Open، Mux، TLS Fragment و انتخاب سرور پینگ.
- **دسترسی سریع در همه پلتفرم‌ها:** کاشی سریع **Quick Settings Tile** در اندروید، **System Tray** کنار ساعت و باتری در ویندوز و لینوکس، و میانبرهای کیبورد دسکتاپ (`Ctrl+Shift+X`، `Ctrl+N`، `Ctrl+,`، `Ctrl+T`).

---

## پروتکل‌ها و ترنسپورت‌ها

<div dir="ltr">

`VLESS (incl. Encryption)` · `VMess` · `Trojan` · `Shadowsocks` · `WireGuard (JSON)` · `SOCKS5` · `HTTP/HTTPS` · `SSH` · `npvt-ssh://`

`XHTTP` · `REALITY` · `TLS (vcn / pcs / ech)` · `WebSocket` · `HTTPUpgrade` · `gRPC` · `TCP` · `mKCP` · `SSH-SSL`

</div>

</div>

---

<div align="center">

ساخته‌شده با ❤️ برای جامعه **Xenet** · لایسنس [GPL-3.0](LICENSE)

[**کانال تلگرام**](https://t.me/XenetVPN) · [**ربات تلگرام**](https://t.me/XenetBot) · [**پشتیبانی**](https://t.me/XenetSup) · [**گزارش مشکل**](https://github.com/AMIRspel/Xenet/issues)

</div>
