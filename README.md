<div align="center">

<img src="docs/banner.svg" alt="Xenet — Fast, minimalist VPN client for Android, Windows & Linux" width="100%" />

<br/>

[![Latest Release](https://img.shields.io/github/v/release/AMIRspel/Xenet?style=flat-square&label=Release&color=13774a)](https://github.com/AMIRspel/Xenet/releases/latest)
[![Android CI](https://img.shields.io/github/actions/workflow/status/AMIRspel/Xenet/android-build.yml?style=flat-square&label=Android&logo=android&logoColor=white)](https://github.com/AMIRspel/Xenet/actions/workflows/android-build.yml)
[![Desktop CI](https://img.shields.io/github/actions/workflow/status/AMIRspel/Xenet/desktop-build.yml?style=flat-square&label=Desktop&logo=go&logoColor=white)](https://github.com/AMIRspel/Xenet/actions/workflows/desktop-build.yml)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-2b3137?style=flat-square)](LICENSE)

[**🇮🇷 نسخه فارسی (Persian)**](README.fa.md) · [**📢 Channel**](https://t.me/XenetVPN) · [**🤖 Bot**](https://t.me/XenetBot) · [**💬 Support**](https://t.me/XenetSup)

</div>

---

## Direct Download — Xenet `v1.1`

Tap your platform below to **download directly** (no need to visit the Releases page):

### Android (7.0+)

<p>
  <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.1/Xenet-1.1-universal.apk">
    <img src="https://img.shields.io/badge/Download_APK-Universal_(Recommended)-13774a?style=for-the-badge&logo=android&logoColor=white" alt="Download Android Universal APK" />
  </a>
</p>

- Also available: [ARM64 (64-bit)](https://github.com/AMIRspel/Xenet/releases/download/v1.1/Xenet-1.1-arm64-v8a.apk) · [ARMv7 (32-bit)](https://github.com/AMIRspel/Xenet/releases/download/v1.1/Xenet-1.1-armeabi-v7a.apk)
- Signed with a permanent release key — updates directly over previous versions without uninstalling.

### Windows (10 / 11 · 64-bit)

<p>
  <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.1/Xenet-1.1-windows-amd64.zip">
    <img src="https://img.shields.io/badge/Download_ZIP-Windows_64--bit-0078D4?style=for-the-badge&logo=windows&logoColor=white" alt="Download Windows 64-bit" />
  </a>
</p>

- Portable package including `Xenet.exe`, Universal `xray.exe`, `wintun.dll`, and geodata.
- Supports **System Proxy**, **TUN Mode** (UAC prompt on launch), and **System Tray** next to the clock.

### Linux (64-bit)

<p>
  <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.1/Xenet-1.1-linux-amd64.deb">
    <img src="https://img.shields.io/badge/Download_.DEB-Ubuntu_%2F_Debian-E95420?style=for-the-badge&logo=ubuntu&logoColor=white" alt="Download Linux DEB" />
  </a>
  &nbsp;
  <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.1/Xenet-1.1-linux-amd64.tar.gz">
    <img src="https://img.shields.io/badge/Download_.TAR.GZ-All_Distros-30363D?style=for-the-badge&logo=linux&logoColor=white" alt="Download Linux tar.gz" />
  </a>
</p>

- Includes Universal `xray`, geodata, native **System Tray**, and one-time Polkit **TUN Mode** setup (GUI stays safely non-root).

> **Checksums:** [Android SHA256SUMS](https://github.com/AMIRspel/Xenet/releases/download/v1.1/SHA256SUMS.txt) · [Desktop SHA256SUMS](https://github.com/AMIRspel/Xenet/releases/download/v1.1/DESKTOP-SHA256SUMS.txt) · [All Releases](https://github.com/AMIRspel/Xenet/releases)

<details>
<summary><b>Quick Install &amp; TUN Mode Guide</b></summary>

- **Android:** Tap `Xenet-1.1-universal.apk` to install or update in place. Add the **Xenet** Quick Settings Tile next to Wi-Fi/Bluetooth for one-tap control.
- **Windows:** Extract `Xenet-1.1-windows-amd64.zip` and run `Xenet.exe`. Click **Grant TUN Permission** on launch for full-device VPN, or use **System Proxy** without admin rights.
- **Linux (Ubuntu / Debian):**
  ```bash
  sudo apt install ./Xenet-1.1-linux-amd64.deb
  xenet
  ```
- **Linux (Portable):** Extract `Xenet-1.1-linux-amd64.tar.gz` and run `./Xenet`.

</details>

---

## Key Features

- **Universal Xray-core (Modern + Legacy):** Connects to modern 2026 configs (**VLESS Encryption** `mlkem768x25519plus`, **XHTTP** `packet-up`/`stream-up`, `vcn`, `pcs`, `ech`, REALITY `pqv`) **and** legacy / non-TLS configs (`httpupgrade`/`ws` with `security=none`, `splithttp`, and automatic TLS cert SHA-256 pinning for old `allowInsecure=1` links).
- **Turbo Dual-Session SSH + NPV Tunnel:** Parallel 2-session SSH pool (`ChaCha20-Poly1305` / `AES-GCM`, 512 KiB buffers, optional `SSH-SSL` SNI), in-place **Edit** button, and direct import of **`npvt-ssh://`** share codes.
- **Smart Auto-Connect (⚡) & Real Tests:** 5× parallel Real HTTP Ping (`generate_204`), Real Speed Test, persistent encrypted results, and one-tap auto-connect to the fastest server.
- **Subscription Quota, Expiry & Auto-Update:** Displays remaining data, expiry countdown, and color-coded progress bars (`Subscription-Userinfo`) on every subscription card, plus automatic updates every **8 hours** (configurable).
- **Cloudflare Speed Test:** Animated gauge with 5-sample median ping & jitter, download/upload, Route/ISP & IP verification (VPN vs. Direct), and one-tap copy.
- **Expanded Connection Settings:** Bypass LAN, Bypass Iran (`.ir` / `geosite:ir` / `geoip:ir`), Protocol Sniffing, Domain Strategy, 5 DNS providers, MTU (`1280`–`1500`), IPv6 toggle, TCP Keep-Alive, TCP Fast Open, Mux, TLS Fragment, and Ping Server selection.
- **Quick Controls Everywhere:** Android **Quick Settings Tile** (next to Wi-Fi/Bluetooth), Windows/Linux **System Tray** (next to clock & battery), and Desktop keyboard shortcuts (`Ctrl+Shift+X`, `Ctrl+N`, `Ctrl+,`, `Ctrl+T`).

---

## Supported Protocols & Transports

`VLESS (incl. Encryption)` · `VMess` · `Trojan` · `Shadowsocks` · `WireGuard (JSON)` · `SOCKS5` · `HTTP/HTTPS` · `SSH` · `npvt-ssh://`

`XHTTP` · `REALITY` · `TLS (vcn / pcs / ech)` · `WebSocket` · `HTTPUpgrade` · `gRPC` · `TCP` · `mKCP` · `SSH-SSL`

---

<details>
<summary><b>Build from Source</b></summary>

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
