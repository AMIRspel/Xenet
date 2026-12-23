#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
version=v26.7.5
digest=24d40bfd529430c273e52cdeb9dec1c6f5c7e76db632a908052248ce2c2ec325
target=app/libs/libv2ray-$version.aar
mkdir -p app/libs
verify() {
  if command -v sha256sum >/dev/null; then
    printf '%s  %s\n' "$digest" "$1" | sha256sum -c -
  else
    printf '%s  %s\n' "$digest" "$1" | shasum -a 256 -c -
  fi
}
if [[ -f "$target" ]] && verify "$target"; then exit 0; fi
tmp=$(mktemp "$target.XXXXXXXX")
trap 'rm -f "$tmp"' EXIT
curl --proto '=https' --proto-redir '=https' -fSL --retry 3 -o "$tmp" \
  "https://github.com/2dust/AndroidLibXrayLite/releases/download/$version/libv2ray.aar"
verify "$tmp"
mv "$tmp" "$target"
