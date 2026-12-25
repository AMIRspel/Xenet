<div align="center">

<img src="docs/banner.svg" alt="Xenet" width="100%" />

<br/>

[![Release](https://img.shields.io/github/v/release/AMIRspel/Xenet?style=flat-square&label=Release&color=1f242c)](https://github.com/AMIRspel/Xenet/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/AMIRspel/Xenet/total?style=flat-square&label=Downloads&color=2b313a)](https://github.com/AMIRspel/Xenet/releases)
[![Stars](https://img.shields.io/github/stars/AMIRspel/Xenet?style=flat-square&label=Stars&color=2b313a)](https://github.com/AMIRspel/Xenet/stargazers)
[![Android CI](https://img.shields.io/github/actions/workflow/status/AMIRspel/Xenet/android-build.yml?style=flat-square&label=Android&logo=android&logoColor=white)](https://github.com/AMIRspel/Xenet/actions/workflows/android-build.yml)
[![Desktop CI](https://img.shields.io/github/actions/workflow/status/AMIRspel/Xenet/desktop-build.yml?style=flat-square&label=Desktop&logo=go&logoColor=white)](https://github.com/AMIRspel/Xenet/actions/workflows/desktop-build.yml)
[![License](https://img.shields.io/badge/License-GPL--3.0-2b313a?style=flat-square)](LICENSE)

<br/>

<a href="https://amirspel.github.io/Xenet/">
  <img src="https://img.shields.io/badge/Download_Website-amirspel.github.io/Xenet-111317?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Open Download Website" />
</a>

<br/><br/>

[**نسخه فارسی (Persian)**](README.fa.md) · [**Website**](https://amirspel.github.io/Xenet/) · [**Channel**](https://t.me/XenetVPN) · [**Bot**](https://t.me/XenetBot) · [**Support**](https://t.me/XenetSup)

</div>

---

<div align="center">
  <img src="docs/preview.svg" alt="Xenet Mobile and Desktop Preview" width="100%" />
</div>

---

## Direct Download (`v1.7.1`)

### Android (7.0+)

<p>
  <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/Xenet-1.7.1-universal.apk">
    <img src="https://img.shields.io/badge/Download_APK-Universal_(All_Devices)-181c22?style=for-the-badge&logo=android&logoColor=white" alt="Download Android APK" />
  </a>
</p>

- Other builds: [ARM64 (64-bit)](https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/Xenet-1.7.1-arm64-v8a.apk) · [ARMv7 (32-bit)](https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/Xenet-1.7.1-armeabi-v7a.apk)

### Windows (10 / 11 · 64-bit)

<p>
  <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/Xenet-1.7.1-windows-amd64.zip">
    <img src="https://img.shields.io/badge/Download_ZIP-Windows_64--bit-181c22?style=for-the-badge&logo=windows&logoColor=white" alt="Download Windows ZIP" />
  </a>
</p>

### Linux (64-bit)

<p>
  <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/Xenet-1.7.1-linux-amd64.deb">
    <img src="https://img.shields.io/badge/Download_.DEB-Ubuntu_%2F_Debian-181c22?style=for-the-badge&logo=ubuntu&logoColor=white" alt="Download Linux DEB" />
  </a>
  &nbsp;
  <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/Xenet-1.7.1-linux-amd64.tar.gz">
    <img src="https://img.shields.io/badge/Download_.TAR.GZ-Portable-2b313a?style=for-the-badge&logo=linux&logoColor=white" alt="Download Linux TAR.GZ" />
  </a>
</p>

> Checksums: [Android SHA256](https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/SHA256SUMS.txt) · [Desktop SHA256](https://github.com/AMIRspel/Xenet/releases/download/v1.7.1/DESKTOP-SHA256SUMS.txt) · [All Releases](https://github.com/AMIRspel/Xenet/releases)

<details>
<summary><b>Install Notes</b></summary>

- **Android:** Open `Xenet-1.7.1-universal.apk` to update an official installation from v1.3 or later. For v1.1 or v1.2, back up your configs before reinstalling because the signing key changed.
- **Windows:** Extract `Xenet-1.7.1-windows-amd64.zip` and run `Xenet.exe`. Works in both **System Proxy** and **TUN Mode**.
- **Linux:**
  ```bash
  sudo apt install ./Xenet-1.7.1-linux-amd64.deb
  ```

</details>

---

## Connection and update settings

Xenet checks GitHub Releases on entry. If a newer version is available, select ↑ Update → Open Settings → Check for Updates. No package is downloaded automatically.

- Auto MTU starts with the network interface estimate. If consecutive health checks trigger recovery, the tunnel retries at 1280 bytes. A manual MTU stays fixed. Desktop system proxy mode has no TUN MTU.
- While connected, Xenet sends a small HTTPS check through the tunnel about once per minute to the selected ping endpoint (Google or Cloudflare). If it fails, Xenet tries the other provider and checks more frequently before attempting recovery. These checks are never saved.
- With compatible multiplexing, VLESS, VMess and Trojan use a separate path through the same server for UDP. Your server and network must allow UDP.
- For SSH calls, enter your provider’s BadVPN UDPGW port. Ordinary SSH supports TCP only. On desktop choose TUN for apps that ignore the system proxy.
- From v1.5.0, use Settings → Check for Updates for future releases. Android requires system confirmation. Portable desktop updates require a writable folder and the original executable name. Debian packages open in the system installer.

## Highlights

<table>
  <tr>
    <td width="50%">
      <b>All V2Ray &amp; SSH Configs</b><br/>
      Runs both new configs (<code>VLESS Encryption</code>, <code>XHTTP</code>, <code>Reality</code>) and older non-TLS links, plus dual-session <code>SSH</code> and <code>npvt-ssh://</code>.
    </td>
    <td width="50%">
      <b>Connect to the best server</b><br/>
      The lightning bolt tests latency and download speed through each profile in the group and connects to the highest-ranked server.
    </td>
  </tr>
  <tr>
    <td>
      <b>1-Tap Import &amp; QR Gallery</b><br/>
      Auto-detects configs and subscriptions from clipboard with auto naming, plus camera and gallery QR scanning.
    </td>
    <td>
      <b>Auto-Updating Subscriptions</b><br/>
      Refreshes subscription links on schedule and shows remaining data and expiry right on each group.
    </td>
  </tr>
  <tr>
    <td>
      <b>Cloudflare Speed Test</b><br/>
      Measures real ping, jitter, download, upload, and IP routing (VPN vs. direct) inside the app.
    </td>
    <td>
      <b>Built for Daily Use</b><br/>
      Lightweight and ad-free, with App Routing &amp; Quick Tile on Android and System Tray + TUN Mode on desktop.
    </td>
  </tr>
</table>

---

## Supported Protocols

<div align="center">

![VLESS](https://img.shields.io/badge/VLESS-181c22?style=flat-square)
![XHTTP](https://img.shields.io/badge/XHTTP-181c22?style=flat-square)
![Reality](https://img.shields.io/badge/REALITY-181c22?style=flat-square)
![VMess](https://img.shields.io/badge/VMess-181c22?style=flat-square)
![Trojan](https://img.shields.io/badge/Trojan-181c22?style=flat-square)
![Shadowsocks](https://img.shields.io/badge/Shadowsocks-181c22?style=flat-square)
![HTTPUpgrade](https://img.shields.io/badge/HTTPUpgrade-181c22?style=flat-square)
![SSH](https://img.shields.io/badge/Turbo_SSH-181c22?style=flat-square)
![NPVT](https://img.shields.io/badge/npvt--ssh://-181c22?style=flat-square)

</div>

<details>
<summary><b>Build from Source</b></summary>

```bash
# Android
bash scripts/prepare-android.sh
./gradlew :app:testReleaseUnitTest :app:lintRelease :app:assembleDebug

# Desktop
cd desktop && go test ./...
wails build -tags webkit2_41 -clean -o Xenet
```

</details>

---

<div align="center">

[**Download Page**](https://amirspel.github.io/Xenet/) · [**Telegram Channel**](https://t.me/XenetVPN) · [**Bot**](https://t.me/XenetBot) · [**Support**](https://t.me/XenetSup) · [**Issues**](https://github.com/AMIRspel/Xenet/issues)

<sub>Licensed under <a href="LICENSE">GPL-3.0</a> · Star the repo if you like Xenet.</sub>

</div>
