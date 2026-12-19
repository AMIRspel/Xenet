<div align="center">

<img src="docs/banner.svg" alt="Xenet" width="100%" />

<br/>

[![Download Website](https://img.shields.io/badge/Download_Page-amirspel.github.io/Xenet-111317?style=for-the-badge)](https://amirspel.github.io/Xenet/)
&nbsp;
[![Latest Release](https://img.shields.io/github/v/release/AMIRspel/Xenet?style=for-the-badge&label=Release&color=2b3038)](https://github.com/AMIRspel/Xenet/releases/latest)

[فارسی](README.fa.md) · [Telegram](https://t.me/XenetVPN) · [Bot](https://t.me/XenetBot) · [Support](https://t.me/XenetSup)

</div>

<br/>

Xenet is a fast, lightweight VPN client for Android, Windows, and Linux. It runs on Xray-core and a native SSH tunnel, with no ads and no clutter.

### Download

The easiest way is the [download page](https://amirspel.github.io/Xenet/), or grab the files directly here:

| Platform | File | Notes |
| --- | --- | --- |
| **Android** (7.0+) | [Xenet-1.3-universal.apk](https://github.com/AMIRspel/Xenet/releases/download/v1.3/Xenet-1.3-universal.apk) | Also: [arm64](https://github.com/AMIRspel/Xenet/releases/download/v1.3/Xenet-1.3-arm64-v8a.apk) / [armv7](https://github.com/AMIRspel/Xenet/releases/download/v1.3/Xenet-1.3-armeabi-v7a.apk) |
| **Windows** (10 / 11) | [Xenet-1.3-windows-amd64.zip](https://github.com/AMIRspel/Xenet/releases/download/v1.3/Xenet-1.3-windows-amd64.zip) | Extract and run `Xenet.exe` |
| **Linux** (64-bit) | [Xenet-1.3-linux-amd64.deb](https://github.com/AMIRspel/Xenet/releases/download/v1.3/Xenet-1.3-linux-amd64.deb) | Portable: [.tar.gz](https://github.com/AMIRspel/Xenet/releases/download/v1.3/Xenet-1.3-linux-amd64.tar.gz) |

Checksums: [Android](https://github.com/AMIRspel/Xenet/releases/download/v1.3/SHA256SUMS.txt) · [Desktop](https://github.com/AMIRspel/Xenet/releases/download/v1.3/DESKTOP-SHA256SUMS.txt)

### What it does

- Runs both modern and older V2Ray configs (`VLESS`, `XHTTP`, `Reality`, `VMess`, `Trojan`, `Shadowsocks`, non-TLS `HTTPUpgrade`/`WS`) plus `SSH` and `npvt-ssh://`.
- Finds and connects to the fastest server automatically using real proxy ping and throughput tests.
- Imports configs or subscription links in one tap from clipboard, camera QR, or gallery images.
- Tracks subscription data/expiry and updates links automatically in the background.
- Includes Cloudflare speed test, per-app routing (Android), System Proxy + TUN mode (Windows/Linux), Quick Settings Tile, and System Tray.

<details>
<summary>Build from source</summary>

```bash
# Android
./gradlew :app:testReleaseUnitTest :app:lintRelease :app:assembleDebug

# Desktop (Windows / Linux)
cd desktop && go test ./...
wails build -tags webkit2_41 -clean -o Xenet
```

</details>

---

<div align="center">
  <sub>Licensed under <a href="LICENSE">GPL-3.0</a> · If Xenet helps you, a star on GitHub is always appreciated.</sub>
</div>
