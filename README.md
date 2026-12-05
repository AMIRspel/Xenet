# Xenet

**An Android VPN client for managing and testing Xray-based connections.**

Xenet brings subscriptions, individual configurations, connection controls, real proxy testing, and network diagnostics together in a clean Android interface.

[Download Xenet](https://github.com/AMIRspel/Xenet/releases/latest) · [Telegram channel](https://t.me/XenetVPN) · [Support](https://t.me/XenetSup) · [Telegram bot](https://t.me/XenetBot)

---

## Download

Get the latest Xenet APK from the [Releases page](https://github.com/AMIRspel/Xenet/releases/latest).

| APK | Device |
| --- | --- |
| **Universal** | Recommended if you do not know your phone's architecture |
| **ARM64** | 64-bit ARM devices |
| **ARMv7** | 32-bit ARM devices |

Xenet targets Android 5.0 (API 21) and later. Compatibility can vary between devices and networks. Each release includes `SHA256SUMS.txt` for checking downloaded files.

## Features

- **Flexible imports:** add supported configuration links, outbound JSON, subscriptions, or QR codes.
- **Subscription updates:** see when an update is running, succeeds, or fails. Failed downloads or parsing do not replace the existing group.
- **Real Ping:** measures real HTTP/HTTPS proxy delay (`generate_204`) through the Xray engine rather than a raw TCP handshake, ranking working servers by latency within their group.
- **Real Test:** runs a real proxy ping followed by a download speed sample through each configuration, showing quality labels (`Fast`, `Good`, `Fair`, `Slow`) and full test reports on long-press.
- **Persistent test results:** test reports stay saved under each configuration across app restarts until you re-test or update that subscription group.
- **Internet & VPN check:** available in Settings to test both direct internet (without VPN) and VPN connectivity side by side, clearly indicating whether an issue is with your internet connection or the VPN/server.
- **App routing:** choose whether all apps, selected apps, or all except selected apps use the VPN.
- **Connection controls:** adjust supported network and recovery settings, with light and dark themes.

### How Real Ping & Real Test work

- **Real Ping** starts the Xray core for each configuration and sends lightweight `generate_204` HTTPS probes through the local proxy, measuring warm steady-state round-trip latency and filtering out broken configs that only accept raw TCP connections.
- **Real Test** runs Real Ping first and then samples an HTTPS download (up to 2 MiB or 4 seconds, with fallback if the primary endpoint fails). Servers are ranked within their own group by speed, then ping, with failed configs moved to the bottom.

## Supported configurations

Xenet uses a third-party Xray-based engine and supports VMess, VLESS, Trojan, Shadowsocks, SOCKS and HTTP(S) links, plus supported Xray outbound JSON. Support depends on the configuration and transport. Hysteria2, TUIC, SSR and Shadowsocks plugins are not supported by the bundled UI and engine.

## Build from source

Requirements: JDK 21, Android SDK Platform 35, Build Tools 35.0.0, and internet access for Gradle and Maven dependencies. Set `ANDROID_HOME` or use `local.properties`, then run:

```sh
./gradlew :app:assembleDebug :app:testReleaseUnitTest :app:lintRelease
```

Debug builds use a debug signing key and cannot update an APK signed with a different release key without uninstalling first. Release builds without a local signing key are unsigned. Signing credentials are not included in this repository.

The application ID is `app.xenet.client.v1` and the current version is `1.1` (version code `102`). The repository includes the prebuilt AndroidLibXrayLite AAR, native tun2socks libraries, and an Xray core source snapshot under `third_party/archives/`. Go dependencies are not fully vendored, and reproduction of the bundled native binaries has not been verified.

## Testing and compatibility

The CI build runs **141 JVM unit tests** and Android lint with zero errors. Compatibility of the bundled native engine with 16 KiB memory page devices remains unresolved, and no independent security or DNS/IPv6 leak audit has been completed.

## Contact

- Telegram channel: [@XenetVPN](https://t.me/XenetVPN)
- Support: [@XenetSup](https://t.me/XenetSup)
- Bot: [@XenetBot](https://t.me/XenetBot)

## License

The application is distributed under [GPL-3.0](LICENSE). Third-party components retain their respective licenses; see the notices in `app/src/main/assets/licenses/` and `third_party/`.
