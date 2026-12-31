<div align="center">

<img src="design/readme/xenet.png" width="100%" alt="Xenet · Open-source SSH and V2Ray client for Android, Windows and Linux">

[Website](https://amirspel.github.io/Xenet/) · [Release notes](https://github.com/AMIRspel/Xenet/releases/latest) · [Support](https://t.me/XenetSup)

### Download Xenet · v1.8.2

<a href="https://github.com/AMIRspel/Xenet/releases/download/v1.8.2/Xenet-1.8.2-universal.apk"><img src="design/readme/android.svg" width="156" alt="Download Android · Universal APK"></a> <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.8.2/Xenet-1.8.2-windows-amd64.zip"><img src="design/readme/windows.svg" width="156" alt="Download Windows · ZIP"></a> <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.8.2/Xenet-1.8.2-linux-amd64.deb"><img src="design/readme/debian.svg" width="156" alt="Download Linux · DEB"></a> <a href="https://github.com/AMIRspel/Xenet/releases/download/v1.8.2/Xenet-1.8.2-linux-amd64.tar.gz"><img src="design/readme/portable.svg" width="156" alt="Download Linux · TAR.GZ"></a>

<sub>Android 7+ · Windows 10 / 11 · Linux x86_64</sub>

</div>

<details>
<summary><b>Which file should I choose?</b></summary>

- **Android** — The universal APK works across supported devices. For a smaller file, choose [ARM64](https://github.com/AMIRspel/Xenet/releases/download/v1.8.2/Xenet-1.8.2-arm64-v8a.apk), [ARMv7](https://github.com/AMIRspel/Xenet/releases/download/v1.8.2/Xenet-1.8.2-armeabi-v7a.apk), [x86](https://github.com/AMIRspel/Xenet/releases/download/v1.8.2/Xenet-1.8.2-x86.apk) or [x86_64](https://github.com/AMIRspel/Xenet/releases/download/v1.8.2/Xenet-1.8.2-x86_64.apk). Back up your profiles before upgrading from v1.1 or v1.2 because the signing key changed.
- **Windows** — Extract the entire ZIP into a writable folder and run `Xenet.exe`. Keep the bundled files together.
- **Linux** — Open the DEB on Debian or Ubuntu. For a portable copy, extract the TAR.GZ archive and run `./Xenet` from its folder.

**SHA-256**　[Android](https://github.com/AMIRspel/Xenet/releases/download/v1.8.2/SHA256SUMS.txt) · [Windows & Linux](https://github.com/AMIRspel/Xenet/releases/download/v1.8.2/DESKTOP-SHA256SUMS.txt)

</details>

## Your first connection

Bring a server link, an SSH account or a subscription from your provider. Xenet does not include a VPN account.

1. **Import** — Open **Add Config** and paste your link or enter the SSH details. On desktop, press `Ctrl+V` on the main screen to import a link.
2. **Choose** — Select a server and press **Connect**. To compare a group first, tap **⚡**. Choose Everyday for responsiveness or Maximum speed for downloads.
3. **Allow access** — Approve the VPN prompt on Android. On desktop, choose **Proxy** for apps that follow system proxy settings or **TUN** for device-wide routing.

## Find the right server

| I want to… | Use | What happens |
| :--- | :--- | :--- |
| Check responsiveness | **Real Ping** | Measures request latency through the tunnel. |
| Compare downloads | **Real Test** | Tests latency and download speed for each profile in a group. |
| Connect automatically | **⚡** | Compares a shortlist, verifies the winning tunnel, and tries a backup if verification fails. |

**Everyday** prefers responsive servers under load. **Maximum speed** uses extra download samples to find high-throughput paths even when latency is higher. Both modes use data. For a low-data check, use Real Ping.

Smart Connect screens up to four paths at once and tests finalists one at a time. On large groups it can stop early. Use Real Test to measure the entire group. A blocked download can still leave a usable latency result. Local ranking hints expire after 24 hours and are scoped by network, profile and mode. If you compare again while connected, a healthy current server stays connected when scores are within 10%.

**Profiles**　`VLESS`　`VMess`　`Trojan`　`Shadowsocks`　`SSH`　`npvt-ssh://`

**Connection options**　`REALITY`　`XHTTP`　`HTTPUpgrade`　`VLESS Encryption`

## Help & updates

Android uses HEV to forward TCP and UDP to Xray. If both TCP DNS resolvers fail on SSH, Xenet tries Cloudflare DNS over HTTPS through the same SSH tunnel.

<details>
<summary><b>Websites work, but calls won’t connect</b></summary>

On Windows or Linux, switch to **TUN** if your calling app ignores the system proxy. Your server needs to support UDP. For SSH, ask your provider for the **BadVPN UDPGW** port and enter it in the SSH profile. A standard SSH account alone only carries TCP.

</details>

<details>
<summary><b>What does Xenet check in the background?</b></summary>

For the subscription map, Xenet requests country codes from `ipinfo.io/country`, falling back to Cloudflare’s `www.cloudflare.com/cdn-cgi/trace` and then `api.country.is` when needed. The origin uses the physical network and the exit uses the active tunnel. Each contacted provider sees the public IP of that connection. Xenet keeps only the two country codes in memory for the map. The dots mark approximate country centers. The map draws a route once both country codes are available. The [NASA Black Marble 2016 night map](https://science.nasa.gov/earth/earth-observatory/earth-at-night/maps/) is bundled offline in grayscale. NASA Earth Observatory imagery by Joshua Stevens, using Suomi NPP VIIRS data from Miguel Román, NASA GSFC.

While connected, Xenet sends a small HTTPS request through the tunnel about once a minute to the selected Google or Cloudflare endpoint. If it fails, Xenet tries the other provider. Repeated failures can trigger recovery. Auto MTU can retry at 1280 bytes. A manual MTU stays fixed.

Health checks are kept in memory. The latest result of a manual server test stays visible beside the profile.

</details>

<details>
<summary><b>How do I update Xenet?</b></summary>

Open **Settings → Check for Updates** to review release notes and download the update. The startup check does not download the package. Android asks you to confirm installation. For portable desktop updates, keep the original executable name and use a writable folder.

</details>

<details>
<summary><b>Build from source</b></summary>

**Android** · JDK 21 and Android SDK 35

```bash
bash scripts/prepare-android.sh
./gradlew :app:testReleaseUnitTest :app:lintRelease :app:assembleDebug
```

**Desktop** · Go 1.22 and Wails 2.9.2

```bash
cd desktop
go test ./...
# Linux
wails build -tags webkit2_41 -clean -o Xenet
# Windows
wails build -clean -o Xenet.exe
```

Follow the [desktop packaging workflow](.github/workflows/desktop-build.yml) to bundle Xray, its data files and Wintun on Windows.

</details>

---

<div align="center">

[Telegram channel](https://t.me/XenetVPN) · [Bot](https://t.me/XenetBot) · [Report a bug](https://github.com/AMIRspel/Xenet/issues) · [GPL-3.0](LICENSE)

</div>
