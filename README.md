<div align="center">

<img src="docs/banner.svg" alt="Xenet — Fast, minimalist VPN client for Android, Windows & Linux" width="100%" />

<br/>

[![Latest Release](https://img.shields.io/github/v/release/AMIRspel/Xenet?style=for-the-badge&label=Latest%20Version&color=13774a)](https://github.com/AMIRspel/Xenet/releases/latest)
[![Android CI](https://img.shields.io/github/actions/workflow/status/AMIRspel/Xenet/android-build.yml?style=for-the-badge&label=Android&logo=android&logoColor=white)](https://github.com/AMIRspel/Xenet/actions/workflows/android-build.yml)
[![Desktop CI](https://img.shields.io/github/actions/workflow/status/AMIRspel/Xenet/desktop-build.yml?style=for-the-badge&label=Windows%20%26%20Linux&logo=go&logoColor=white)](https://github.com/AMIRspel/Xenet/actions/workflows/desktop-build.yml)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-2b3137?style=for-the-badge)](LICENSE)

<br/>

[**🇮🇷 نسخه فارسی (Persian README)**](README.fa.md) &nbsp;·&nbsp; [**📢 Telegram Channel**](https://t.me/XenetVPN) &nbsp;·&nbsp; [**🤖 Telegram Bot**](https://t.me/XenetBot) &nbsp;·&nbsp; [**💬 Support**](https://t.me/XenetSup)

</div>

---

## Direct Download — Xenet `v1.7`

Click your platform below to **download directly** — no need to browse the Releases page:

<table>
  <tr>
    <th align="center" width="33%">Android (7.0+)</th>
    <th align="center" width="33%">Windows (10 / 11 · 64-bit)</th>
    <th align="center" width="33%">Linux (64-bit)</th>
  </tr>
  <tr>
    <td align="center" valign="top">
      <br/>
      <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7/Xenet-1.7-universal.apk">
        <img src="https://img.shields.io/badge/Download_APK-Universal_(Recommended)-13774a?style=for-the-badge&logo=android&logoColor=white" alt="Download Android Universal APK" />
      </a>
      <br/><br/>
      <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7/Xenet-1.7-arm64-v8a.apk">ARM64 (64-bit)</a> ·
      <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7/Xenet-1.7-armeabi-v7a.apk">ARMv7 (32-bit)</a>
      <br/><br/>
      <sub>Signed release APK · Updates in-place over previous versions</sub>
      <br/>
    </td>
    <td align="center" valign="top">
      <br/>
      <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7/Xenet-1.7-windows-amd64.zip">
        <img src="https://img.shields.io/badge/Download_ZIP-Windows_64--bit-0078D4?style=for-the-badge&logo=windows&logoColor=white" alt="Download Windows 64-bit" />
      </a>
      <br/><br/>
      <sub>Portable package · Includes <code>Xenet.exe</code>, Universal <code>xray.exe</code>, <code>wintun.dll</code> &amp; geodata</sub>
      <br/><br/>
      <sub>Supports <b>System Proxy</b> + <b>TUN Mode</b> + <b>System Tray</b></sub>
      <br/>
    </td>
    <td align="center" valign="top">
      <br/>
      <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7/Xenet-1.7-linux-amd64.deb">
        <img src="https://img.shields.io/badge/Download_.DEB-Ubuntu_%2F_Debian-E95420?style=for-the-badge&logo=ubuntu&logoColor=white" alt="Download Linux DEB" />
      </a>
      <br/><br/>
      <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7/Xenet-1.7-linux-amd64.tar.gz">
        <img src="https://img.shields.io/badge/Download_.TAR.GZ-All_Linux_Distros-30363D?style=for-the-badge&logo=linux&logoColor=white" alt="Download Linux tar.gz" />
      </a>
      <br/><br/>
      <sub>Includes Universal <code>xray</code> · System Tray · One-time Polkit TUN</sub>
      <br/>
    </td>
  </tr>
</table>

<p align="center">
  <sub>
    Verify checksums:
    <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7/SHA256SUMS.txt">Android SHA256SUMS</a> ·
    <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.7/DESKTOP-SHA256SUMS.txt">Desktop SHA256SUMS</a> ·
    <a href="https://github.com/AMIRspel/Xenet/releases">All Releases</a>
  </sub>
</p>

<details>
<summary><b>Quick Installation &amp; TUN Mode Guide (Windows / Linux / Android)</b></summary>

- **Windows:** Extract `Xenet-1.5-windows-amd64.zip` and run `Xenet.exe`. On first launch, click **Grant TUN Permission** (Windows UAC) if you want full-device TUN VPN, or choose **Use System Proxy** to connect without admin privileges.
- **Linux (Ubuntu / Debian):**
  ```bash
  sudo apt install ./Xenet-1.5-linux-amd64.deb
  xenet
  ```
  On first launch, click **Grant TUN Permission** (Polkit password prompt once) to grant `CAP_NET_ADMIN` to `xray` while keeping the GUI safely non-root.
- **Linux (Portable `.tar.gz`):** Extract and run `./Xenet`.
- **Android:** Tap `Xenet-1.5-universal.apk` to install or update directly over your existing Xenet app (permanent release signing key).

</details>

---

## Why Xenet?

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>Universal Xray-core (Modern + Legacy)</h3>
      Connects seamlessly to <b>both</b> modern 2026 configs (<b>VLESS Encryption</b> <code>mlkem768x25519plus</code>, <b>XHTTP</b> <code>packet-up</code>/<code>stream-up</code>, <code>vcn</code>, <code>pcs</code>, <code>ech</code>, REALITY <code>pqv</code>) <b>and</b> legacy / non-TLS configs (<code>httpupgrade</code>/<code>ws</code> with <code>security=none</code>, <code>splithttp</code>, and automatic TLS cert SHA-256 pinning for old <code>allowInsecure=1</code> links).
    </td>
    <td width="50%" valign="top">
      <h3>Turbo Dual-Session SSH + NPV Tunnel</h3>
      Built-in 2-session parallel SSH engine with fast ciphers (<code>ChaCha20-Poly1305</code> / <code>AES-GCM</code>), 512 KiB buffers, optional <b>SSH-SSL (SNI)</b>, in-place <b>Edit</b> button, and direct import of <b><code>npvt-ssh://</code></b> share codes from NPV Tunnel.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Smart Auto-Connect (⚡) &amp; Real Tests</h3>
      Never relies on fake TCP pings. Measures real HTTP/HTTPS proxy latency (5× parallel <code>generate_204</code>) and real download speed, persists results across restarts, and auto-connects to the fastest working server in one tap.
    </td>
    <td width="50%" valign="top">
      <h3>Cloudflare Speed Test &amp; Diagnostics</h3>
      Dedicated Speed Test screen with animated gauge, 5-sample median ping &amp; jitter, body-timed download/upload, Route/ISP &amp; IP verification (comparing VPN vs. Direct), and one-tap report copy.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Rich Connection Settings &amp; System Tray</h3>
      Fine-grained controls for <b>Bypass LAN</b>, <b>Bypass Iran (<code>.ir</code>)</b>, <b>Protocol Sniffing</b>, <b>Domain Strategy</b>, 5 DNS providers, MTU, IPv6, TCP Fast Open, Mux, TLS Fragment, and Ping Server — plus a native <b>System Tray</b> menu on Windows &amp; Linux.
    </td>
    <td width="50%" valign="top">
      <h3>Auto-Update Subs &amp; Rock-Solid Stability</h3>
      Subscriptions refresh automatically every <b>8 hours</b> (configurable: Off, 1h–24h). Android auto-pauses during offline/phone calls and reconnects on fresh ports; Desktop cleans up system proxy automatically on exit.
    </td>
  </tr>
</table>

---

## Supported Protocols & Transports

<div align="center">

`VLESS (incl. Encryption)` · `VMess` · `Trojan` · `Shadowsocks` · `WireGuard (JSON)` · `SOCKS5` · `HTTP/HTTPS` · `SSH` · `npvt-ssh://`

`XHTTP` · `REALITY` · `TLS (vcn / pcs / ech)` · `WebSocket` · `HTTPUpgrade` · `gRPC` · `TCP` · `mKCP` · `SSH-SSL`

</div>

---

## Build from Source

<details>
<summary><b>Android (Gradle) &amp; Desktop (Go + Wails) build commands</b></summary>

### Android
```bash
./gradlew :app:testReleaseUnitTest :app:lintRelease :app:assembleDebug
```

### Desktop (Windows & Linux)
```bash
cd desktop
go test -v ./...
# Linux:
wails build -tags webkit2_41 -clean -o Xenet
# Windows:
wails build -clean -o Xenet.exe
```

</details>

---

<div align="center">

Built with ❤️ by the **Xenet** community · Licensed under [GPL-3.0](LICENSE)

[**Telegram Channel**](https://t.me/XenetVPN) · [**Telegram Bot**](https://t.me/XenetBot) · [**Support**](https://t.me/XenetSup) · [**Issues**](https://github.com/AMIRspel/Xenet/issues)

</div>
