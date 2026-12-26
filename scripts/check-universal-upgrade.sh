#!/usr/bin/env bash
set -euo pipefail
apk=${1:?Pass a signed universal APK}
base="$RUNNER_TEMP/Xenet-1.7.2-universal.apk"
gh release download v1.7.2 --pattern Xenet-1.7.2-universal.apk --dir "$RUNNER_TEMP"
echo "7dc3a429c6def161f79dc9ffac604a46e8c5000550c36daf0e0303efd3051d0a  $base" | sha256sum -c -
tools="$ANDROID_HOME/build-tools/35.0.0"
identity() {
  "$tools/apksigner" verify --print-certs "$1" | grep '^Signer #1 certificate SHA-256 digest:'
}
old=$(identity "$base")
new=$(identity "$apk")
test "$old" = "$new"
"$tools/aapt" dump badging "$apk" > "$RUNNER_TEMP/badging"
grep -F "package: name='app.xenet.client.v1' " "$RUNNER_TEMP/badging"
code=$(sed -n "s/^package: .*versionCode='\([0-9]*\)'.*/\1/p" "$RUNNER_TEMP/badging")
test "$code" -gt 172
for abi in arm64-v8a armeabi-v7a x86 x86_64; do
  for lib in libgojni libhev-socks5-tunnel libtun2socks; do
    unzip -tq "$apk" "lib/$abi/$lib.so" >/dev/null
  done
done
unzip -tq "$apk" META-INF/MANIFEST.MF >/dev/null
unset GH_TOKEN
sudo chown "$(id -un)" /dev/kvm
image="system-images;android-29;default;x86_64"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
sdkmanager "emulator" "$image"
export ANDROID_USER_HOME="$RUNNER_TEMP/android-user"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd --force -n xenet -k "$image"
if [[ ! -f "$ANDROID_AVD_HOME/xenet.ini" ]]; then
  ini=$(find "$HOME" "$RUNNER_TEMP" -name xenet.ini -print -quit)
  test -n "$ini"
  export ANDROID_AVD_HOME="$(dirname "$ini")"
fi
"$ANDROID_HOME/emulator/emulator" -list-avds | grep -Fx xenet
"$ANDROID_HOME/emulator/emulator" -avd xenet -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect > /tmp/emu.log 2>&1 &
pid=$!
trap 'tail -40 /tmp/emu.log; adb emu kill || true' EXIT
for i in {1..80}; do
  kill -0 "$pid"
  if adb shell getprop sys.boot_completed 2>/dev/null | grep -q 1; then break; fi
  sleep 3
done
adb shell getprop sys.boot_completed | grep -q 1

pkg=app.xenet.client.v1
launch() {
  adb shell am start -W -n "$pkg/app.xenet.client.MainActivity" | tee /tmp/start.log
  grep -q 'Status: ok' /tmp/start.log
  adb shell pidof "$pkg"
}
adb install "$base"
uid_before=$(adb shell pm list packages -U "$pkg")
adb install -r "$apk"
test "$uid_before" = "$(adb shell pm list packages -U "$pkg")"
adb shell dumpsys package "$pkg" > /tmp/installed
grep -F "versionCode=$code " /tmp/installed
launch
adb uninstall "$pkg"
adb install "$apk"
launch
