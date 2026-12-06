<div align="center">

# Xenet

**Fast, minimalist Android VPN client powered by Xray & Turbo SSH**

Manage subscriptions, import Xray & NPV Tunnel (`npvt-ssh://`) configs, run real proxy speed & latency tests, smart-connect to the fastest server in one tap, block ads, and benchmark your VPN vs. direct internet with Cloudflare Speed Test.

[![Latest Release](https://img.shields.io/github/v/release/AMIRspel/Xenet?style=flat-square&label=Release&color=13774a)](https://github.com/AMIRspel/Xenet/releases/latest)
[![Android CI](https://img.shields.io/github/actions/workflow/status/AMIRspel/Xenet/android-build.yml?style=flat-square&label=Build%20%26%20Tests)](https://github.com/AMIRspel/Xenet/actions)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg?style=flat-square)](LICENSE)
[![Android 7.0+](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?style=flat-square)](https://github.com/AMIRspel/Xenet/releases/latest)

[**🇮🇷 فارسی (Persian README)**](README.fa.md) · [**Download Latest APK**](https://github.com/AMIRspel/Xenet/releases/latest) · [**Telegram Channel**](https://t.me/XenetVPN) · [**Support**](https://t.me/XenetSup) · [**Bot**](https://t.me/XenetBot)

</div>

---

## Download

Get the latest signed release APK from **[GitHub Releases](https://github.com/AMIRspel/Xenet/releases/latest)**:

| APK / Package | Recommended For |
| --- | --- |
| **`Xenet-*-universal.apk`** | **Android (Recommended)** — works on all Android 7.0+ phones and tablets |
| **`Xenet-*-arm64-v8a.apk`** | Android 64-bit ARM devices (smaller download) |
| **`Xenet-*-armeabi-v7a.apk`** | Older 32-bit ARM Android devices |
| **`Xenet-*-windows-amd64.zip`** | **Windows 10 / 11 (64-bit)** — portable package with Universal Xray-core & Wintun |
| **`Xenet-*-linux-amd64.deb`** | **Ubuntu / Debian (64-bit)** — native `.deb` installer |
| **`Xenet-*-linux-amd64.tar.gz`** | **Linux (64-bit)** — portable archive for any distro |

> **Seamless Updates:** All releases from `v1.1` onward are signed with a permanent release certificate so future updates install directly over the previous version without uninstalling. Verify downloads using `SHA256SUMS.txt`.

---

## Key Features

| Feature | Description |
| --- | --- |
| **Universal Xray-core v26.7.5 (Modern + Legacy)** | Full support for **VLESS Encryption** (`mlkem768x25519plus`), **XHTTP** (`packet-up`, `stream-up`, `auto`), **`vcn` / `pcs` / `ech` / `pqv`**, non-TLS `httpupgrade`/`ws` configs, plus automatic migration & TLS cert pinning for older `allowInsecure=1` and `splithttp` configs. |
| **Auto-Update Subscriptions (8h Default)** | Automatically refreshes subscription links in the background and on launch with a configurable interval (`Off`, `1h`, `3h`, `6h`, `8h`, `12h`, `24h`) in Connection Settings. |
| **Smart Auto-Connect (⚡)** | Tap the lightning button on any subscription or config group to run real speed tests across all configs and automatically connect to the fastest working server. |
| **Turbo Dual-Session SSH** | Native-speed multiplexed SSH tunnel with a 2-session parallel pool, `AES-GCM` / `ChaCha20-Poly1305`, 512 KiB buffers, optional `SSH-SSL (SNI)`, in-place Edit button, and full **`npvt-ssh://` (NPV Tunnel)** import support. |
| **Real Ping (5× Parallel) & Real Test** | Measures real HTTP/HTTPS proxy delay (`generate_204`) through Xray/SSH — never fake TCP pings — and samples real download speed with `Fast` / `Good` / `Fair` / `Slow` badges and detailed long-press reports. |
| **Persistent Test Results** | Test scores stay saved securely in encrypted local storage across app restarts until you re-test or update that subscription. |
| **Cloudflare Speed Test Screen** | Dedicated full-screen **Speed Test** in Settings with animated speedometer gauge, Start button, body-timed Download/Upload, 5-sample Median Ping & Jitter, Route/ISP & IP verification, VPN vs. Direct verdict, and one-tap **Copy report**. |
| **3-Layer Ad Blocker (ON/OFF)** | Combines Xray `geosite:category-ads-all` (`blackhole` with instant HTTP 403), 85+ global/popup/tracker & Iranian ad network rules, and IPv4/IPv6 AdGuard DNS (`94.140.14.14`). |
| **Iran / Anti-DPI Mode (ON/OFF)** | One-tap toggle in Connection Settings (`MTU 1280`, TLS Hello fragmentation `50–100` / `1–3 ms`, TCP Keep-Alive, 5 recovery retries) plus 32 KiB Xray buffers and `tcpNoDelay`. |
| **Auto-Pause on Offline & Phone Calls** | Cleanly pauses the VPN when internet drops (e.g. during incoming phone calls) and automatically reconnects on fresh ports once internet returns — with zero spurious disconnects on signal/RSSI changes. |
| **Modern App Routing** | 3-tab selector (**All apps** / **Bypass VPN** / **Only VPN**) with real app icons, switches, chosen-first sorting, search, and instant apply to active VPN tunnels. |
| **Smooth Native UI** | Hardware-accelerated 60–120fps scrolling, Light & Dark themes, sleek auto-dismiss floating notices, QR/clipboard/JSON/subscription import, and quick access to Telegram & GitHub. |

---

## Supported Protocols

- **Xray Core (`AndroidLibXrayLite`):** `VLESS` (Reality & Vision), `VMess`, `Trojan`, `Shadowsocks`, `SOCKS`, `HTTP(S)`, and valid Xray outbound JSON.
- **Turbo SSH Engine (`JSch`):** `ssh://`, `npvt-ssh://` (NPV Tunnel share codes), and manual SSH Add/Edit with optional `SNI` (SSH-SSL) — chained seamlessly with Xray so SSH servers support Ad Blocker, Real Ping, Real Test, Smart Connect, Speed Test, and App Routing.
- **Not bundled:** `Hysteria2`, `TUIC`, `SSR`, and Shadowsocks plugins.

---

## Build from Source

**Requirements:** JDK 21, Android SDK Platform 35, Build Tools 35.0.0.

```sh
./gradlew :app:testReleaseUnitTest :app:lintRelease :app:assembleDebug
```

- **Application ID:** `app.xenet.client.v1`
- **Current Version:** `1.1` (`versionCode 112`)
- **CI & Automated Testing:** Every push runs **147 JVM unit tests**, Android Lint, and builds signed Release APKs via [GitHub Actions](.github/workflows/android-build.yml).
- **Release Certificate SHA-256:** `13:8A:0B:09:E6:7A:5A:52:64:B3:B9:61:0B:96:E7:02:6C:63:E4:AD:CB:5B:8B:C0:DD:DE:01:73:2B:AC:08:E2`

---

## Community & Support

- **GitHub:** [AMIRspel/Xenet](https://github.com/AMIRspel/Xenet)
- **Telegram Channel:** [@XenetVPN](https://t.me/XenetVPN)
- **Support:** [@XenetSup](https://t.me/XenetSup)
- **Bot:** [@XenetBot](https://t.me/XenetBot)

## License

Licensed under [GPL-3.0](LICENSE). Third-party components retain their respective licenses; see `app/src/main/assets/licenses/` and `third_party/`.
