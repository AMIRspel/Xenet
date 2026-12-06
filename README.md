<div align="center">

# Xenet

**Fast, minimalist Android VPN client powered by Xray**

Manage subscriptions, run real proxy speed & latency tests, smart-connect to the fastest server with one tap, and diagnose your internet vs. VPN speed.

[![Latest Release](https://img.shields.io/github/v/release/AMIRspel/Xenet?style=flat-square&label=Release&color=13774a)](https://github.com/AMIRspel/Xenet/releases/latest)
[![Android CI](https://img.shields.io/github/actions/workflow/status/AMIRspel/Xenet/android-build.yml?style=flat-square&label=Build%20%26%20Tests)](https://github.com/AMIRspel/Xenet/actions)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg?style=flat-square)](LICENSE)
[![Android 5.0+](https://img.shields.io/badge/Android-5.0%2B%20(API%2021)-3DDC84?style=flat-square)](https://github.com/AMIRspel/Xenet/releases/latest)

[**فارسی (Persian README)**](README.fa.md) · [Download Latest APK](https://github.com/AMIRspel/Xenet/releases/latest) · [Telegram Channel](https://t.me/XenetVPN) · [Support](https://t.me/XenetSup) · [Telegram Bot](https://t.me/XenetBot)

</div>

---

## Download

Grab the latest build from the **[Releases](https://github.com/AMIRspel/Xenet/releases/latest)** page:

| APK | Recommended For |
| --- | --- |
| **`Xenet-*-universal.apk`** | **Recommended** — works on all Android phones and tablets |
| **`Xenet-*-arm64-v8a.apk`** | Modern 64-bit ARM devices (smaller download) |
| **`Xenet-*-armeabi-v7a.apk`** | Older 32-bit ARM devices |

Every release includes `SHA256SUMS.txt` so you can verify file integrity before installing.

---

## Highlights & Features

| Feature | What It Does |
| --- | --- |
| **Smart Auto-Connect (⚡)** | Tap the lightning button on any subscription or config group to test servers in parallel and automatically connect to the fastest working one. |
| **Real Ping (3× Parallel)** | Measures real HTTP/HTTPS proxy round-trip delay (`generate_204`) through the Xray engine — never fake TCP port pings — and ranks working servers automatically. |
| **Real Test (Ping + Download)** | Verifies real proxy latency first, then samples download speed (up to 2 MiB / 4 s with automatic fallback), displaying `Fast` / `Good` / `Fair` / `Slow` ratings and full reports on long-press. |
| **Persistent Test Results** | Test scores stay saved securely in encrypted storage across app restarts until you re-test or update that subscription group. |
| **Internet & VPN Speed Test** | Built into **Settings** — measures Ping, Download, and Upload speeds **With VPN** first (when connected) and **Without VPN (Direct)**, pinpointing whether an issue is your internet or the VPN, with one-tap **Copy report**. |
| **Tuned Xray Performance** | Uses 16 KiB per-connection Xray buffers, faster 4 s handshake timeouts, `http`/`tls`/`quic` sniffing, and 32 KiB stream buffers for snappier connections and higher throughput. |
| **Flexible Imports & Subscriptions** | Import from clipboard, raw links, outbound JSON, QR codes, or HTTPS subscription URLs. Failed updates never overwrite your existing configs. |
| **App Routing & Connection Controls** | Route all apps, only selected apps, or exclude selected apps; tune DNS, MTU, TCP Keep-Alive, Mux, TLS Fragment, Auto-Reconnect, and Light/Dark themes. |

---

## Supported Protocols

Powered by Xray-core (`AndroidLibXrayLite`):

- **Supported:** `VLESS` (including Reality & Vision), `VMess`, `Trojan`, `Shadowsocks`, **`SSH`** (`ssh://`, **`npvt-ssh://`** NPV Tunnel share codes, or manual SSH editor, dual-session AES-GCM/ChaCha20 + optional SSH-SSL SNI), `SOCKS`, `HTTP(S)`, and valid Xray outbound JSON.
- **Not bundled:** `Hysteria2`, `TUIC`, `SSR`, and Shadowsocks plugins.

---

## How Diagnostics & Testing Work

1. **⚡ Smart Connect:** Runs a 3-worker parallel Real Ping across all configs in the chosen group, saves the results, selects the lowest-latency working server, and immediately establishes the VPN tunnel.
2. **Real Ping:** Starts Xray for each config and sends warm `generate_204` HTTPS probes through the proxy, filtering out dead or misconfigured servers that only answer raw TCP handshakes.
3. **Real Test:** Runs Real Ping first, then streams a binary download sample through the proxy and ranks results within each group. Long-press any server to inspect its full report (ping, download speed, sampled size, and timestamp).
4. **Settings → Internet & VPN Speed Test:**
   - **When VPN is connected:** tests Ping, Download, and Upload through the active VPN tunnel first, then tests your direct physical network (bypassing the VPN tunnel) and displays a clear verdict.
   - **When VPN is disconnected:** tests your direct internet (Ping, Download, Upload) only.
   - Tap **Copy report** to copy a formatted plain-text summary ready to share anywhere.

---

## Build from Source

**Requirements:** JDK 21, Android SDK Platform 35, Build Tools 35.0.0.

```sh
./gradlew :app:testReleaseUnitTest :app:lintRelease :app:assembleDebug
```

- **Application ID:** `app.xenet.client.v1`
- **Current Version:** `2.0` (`versionCode 111`)
- **Automated CI & Signed Releases:** Every push runs JVM unit tests (**147 tests**), Android Lint, and builds consistently signed Release APKs via [GitHub Actions](.github/workflows/android-build.yml) so updates install directly over previous releases (`v1.3+`) without uninstalling.

> **Signing certificate SHA-256 (`v1.3+`):** `13:8A:0B:09:E6:7A:5A:52:64:B3:B9:61:0B:96:E7:02:6C:63:E4:AD:CB:5B:8B:C0:DD:DE:01:73:2B:AC:08:E2`

---

## Community & Support

- **Telegram Channel:** [@XenetVPN](https://t.me/XenetVPN)
- **Support:** [@XenetSup](https://t.me/XenetSup)
- **Bot:** [@XenetBot](https://t.me/XenetBot)

## License

Licensed under [GPL-3.0](LICENSE). Third-party components retain their respective licenses; see `app/src/main/assets/licenses/` and `third_party/`.
