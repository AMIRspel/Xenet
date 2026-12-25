<div align="center">

<img src="design/readme/cover-fa.png" width="100%" alt="Xenet · کلاینت متن‌باز SSH و V2Ray برای اندروید، ویندوز و لینوکس">

[وب‌سایت](https://amirspel.github.io/Xenet/) · **[English](README.md)** · [تغییرات نسخه](https://github.com/AMIRspel/Xenet/releases/latest) · [پشتیبانی](https://t.me/XenetSup)

### دانلود Xenet · v1.7.1

<a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/Xenet-1.7.1-universal.apk"><img src="design/readme/android.svg" width="156" alt="دانلود Android · Universal APK"></a> <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/Xenet-1.7.1-windows-amd64.zip"><img src="design/readme/windows.svg" width="156" alt="دانلود Windows · ZIP"></a> <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/Xenet-1.7.1-linux-amd64.deb"><img src="design/readme/debian.svg" width="156" alt="دانلود Linux · DEB"></a> <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/Xenet-1.7.1-linux-amd64.tar.gz"><img src="design/readme/portable.svg" width="156" alt="دانلود Linux · TAR.GZ"></a>

<sub>اندروید ۷ به بالا · ویندوز ۱۰ و ۱۱ · لینوکس ۶۴ بیتی</sub>

</div>

<div dir="rtl">

<details>
<summary><b>کدام فایل را دانلود کنم؟</b></summary>

- **اندروید** — اگر مدل پردازنده را نمی‌دانید، نسخهٔ Universal را بگیرید. برای دانلود کم‌حجم‌تر، نسخهٔ مناسب دستگاه را انتخاب کنید. [ARM64](https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/Xenet-1.7.1-arm64-v8a.apk) · [ARMv7](https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/Xenet-1.7.1-armeabi-v7a.apk) · [x86](https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/Xenet-1.7.1-x86.apk) · [x86_64](https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/Xenet-1.7.1-x86_64.apk)
  اگر از نسخهٔ ۱٫۱ یا ۱٫۲ ارتقا می‌دهید، به دلیل تغییر کلید امضا ابتدا از کانفیگ‌ها پشتیبان بگیرید.
- **ویندوز** — کل فایل ZIP را در پوشه‌ای که اجازهٔ نوشتن در آن دارید استخراج کنید. فایل‌ها را کنار هم نگه دارید و `Xenet.exe` را اجرا کنید.
- **لینوکس** — در دبیان یا اوبونتو فایل DEB را باز کنید. برای نسخهٔ قابل‌حمل، TAR.GZ را استخراج کنید و در همان پوشه `./Xenet` را اجرا کنید.

**SHA-256**　[اندروید](https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/SHA256SUMS.txt) · [ویندوز و لینوکس](https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/DESKTOP-SHA256SUMS.txt)

</details>

## اولین اتصال

برای شروع به لینک سرور، حساب SSH یا لینک اشتراک سرویس‌دهنده‌تان نیاز دارید. همراه برنامه حساب VPN ارائه نمی‌شود.

۱. **افزودن کانفیگ** — گزینهٔ **Add Config** را بزنید و لینک را بچسبانید یا اطلاعات SSH را وارد کنید. در دسکتاپ، میان‌بر `Ctrl+V` در صفحهٔ اصلی هم لینک را وارد می‌کند.

۲. **انتخاب سرور** — یک سرور را انتخاب کنید و **Connect** را بزنید. اگر بین چند کانفیگ مردد هستید، **⚡** کنار گروه را بزنید تا برنامه همه را آزمایش کند و به بهترین گزینه وصل شود.

۳. **اجازهٔ اتصال** — در اندروید درخواست VPN را تأیید کنید. در دسکتاپ، **Proxy** برای برنامه‌هایی است که از پروکسی سیستم استفاده می‌کنند. برای اتصال کل دستگاه **TUN** را انتخاب کنید.

## کدام تست مناسب من است؟

| هدف | دکمه | نتیجه |
| ---: | :---: | ---: |
| بررسی تأخیر | **Real Ping** | زمان پاسخ درخواست از داخل تونل را می‌سنجد. |
| مقایسهٔ سرعت | **Real Test** | پینگ و سرعت دانلود تک‌تک کانفیگ‌های گروه را می‌سنجد. |
| اتصال خودکار | **⚡** | با مقایسهٔ سرعت و پینگ همین تست، بهترین گزینه را انتخاب و وصل می‌کند. |

در **Real Test** و **⚡** برای هر سرور مقداری داده دانلود می‌شود. اگر حجم اینترنتتان محدود است، ابتدا **Real Ping** را امتحان کنید.

**پروتکل‌ها و لینک‌ها**　`VLESS`　`VMess`　`Trojan`　`Shadowsocks`　`SSH`　`npvt-ssh://`

**گزینه‌های اتصال**　`REALITY`　`XHTTP`　`HTTPUpgrade`　`VLESS Encryption`

## راهنما و به‌روزرسانی

<details>
<summary><b>سایت‌ها باز می‌شوند، اما تماس برقرار نمی‌شود. چه کنم؟</b></summary>

در ویندوز و لینوکس اگر پیام‌رسان از پروکسی سیستم استفاده نمی‌کند، حالت **TUN** را امتحان کنید. سرور باید از UDP پشتیبانی کند. برای تماس روی SSH، پورت **BadVPN UDPGW** را از سرویس‌دهنده بگیرید و در تنظیمات همان کانفیگ وارد کنید. حساب SSH معمولی به‌تنهایی فقط TCP را منتقل می‌کند.

</details>

<details>
<summary><b>برنامه در پس‌زمینه چه چیزی را بررسی می‌کند؟</b></summary>

هنگام اتصال، برنامه تقریباً هر دقیقه یک درخواست کوچک HTTPS از داخل تونل به مقصد انتخابی گوگل یا کلادفلر می‌فرستد. اگر پاسخی نگیرد، مقصد دوم را امتحان می‌کند. پس از چند تلاش ناموفق ممکن است اتصال را از نو برقرار کند. در حالت خودکار، برنامه می‌تواند MTU را با اندازهٔ ۱۲۸۰ بایت امتحان کند. مقدار دستی تغییر نمی‌کند.

نتیجهٔ بررسی‌های پس‌زمینه فقط در حافظه می‌ماند. آخرین نتیجهٔ تست دستی کنار هر کانفیگ قابل مشاهده است.

</details>

<details>
<summary><b>چطور برنامه را به‌روز کنم؟</b></summary>

در **Settings** گزینهٔ **Check for Updates** را بزنید، تغییرات نسخه را بخوانید و دانلود را شروع کنید. هنگام باز کردن برنامه، فایل آپدیت خودکار دانلود نمی‌شود. در اندروید نصب را تأیید کنید. در نسخهٔ قابل‌حمل دسکتاپ، نام فایل اجرایی را تغییر ندهید و برنامه را در پوشه‌ای با دسترسی نوشتن نگه دارید.

</details>

<details>
<summary><b>ساخت برنامه از روی کد منبع</b></summary>

**اندروید** · با JDK 21 و Android SDK 35

```bash
bash scripts/prepare-android.sh
./gradlew :app:testReleaseUnitTest :app:lintRelease :app:assembleDebug
```

**دسکتاپ** · با Go 1.22 و Wails 2.9.2

```bash
cd desktop
go test ./...
# Linux
wails build -tags webkit2_41 -clean -o Xenet
# Windows
wails build -clean -o Xenet.exe
```

برای افزودن Xray و فایل‌های دادهٔ آن و همچنین Wintun در ویندوز، [مراحل بسته‌بندی دسکتاپ](.github/workflows/desktop-build.yml) را ببینید.

</details>

</div>

---

<div align="center">

[کانال تلگرام](https://t.me/XenetVPN) · [ربات](https://t.me/XenetBot) · [گزارش مشکل](https://github.com/AMIRspel/Xenet/issues) · [GPL-3.0](LICENSE)

</div>
