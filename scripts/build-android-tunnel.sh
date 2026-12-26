#!/usr/bin/env bash
# Build the Android SOCKS bridge for all APKs from a fixed upstream tree.
set -euo pipefail
cd "$(dirname "$0")/.."
ndk=${ANDROID_NDK_HOME:-${NDK_HOME:-}}
test -x "$ndk/ndk-build" || { echo "Set ANDROID_NDK_HOME to an installed NDK" >&2; exit 1; }
rev=d9dca26c7ad0e494492244f0309e80ee583e739e
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
src="$work/jni/hev-socks5-tunnel"
git init -q "$src"
git -C "$src" fetch --depth 1 https://github.com/heiher/hev-socks5-tunnel "$rev"
git -C "$src" checkout --detach "$rev"
git -C "$src" submodule update --init --recursive --depth 1
echo 'include $(call all-subdir-makefiles)' > "$work/jni/Android.mk"
"$ndk/ndk-build" -C "$work" -j2 NDK_PROJECT_PATH=. APP_BUILD_SCRIPT=jni/Android.mk \
  'APP_ABI=armeabi-v7a arm64-v8a x86 x86_64' APP_PLATFORM=android-24 \
  'APP_CFLAGS=-O3 -DPKGNAME=app/xenet/client' 'APP_LDFLAGS=-Wl,--build-id=none'
for abi in arm64-v8a armeabi-v7a x86 x86_64; do
  install -m 644 -D "$work/libs/$abi/libhev-socks5-tunnel.so" "app/src/main/jniLibs/$abi/libhev-socks5-tunnel.so"
done
