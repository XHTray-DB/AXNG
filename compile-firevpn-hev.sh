#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
UPSTREAM="$ROOT/FireVPN-upstream/app/android/hev-socks5-tunnel"
REV="$(git -C "$ROOT/FireVPN-upstream" rev-parse HEAD)"
ABIS="armeabi-v7a arm64-v8a x86 x86_64"

if [[ -z "${NDK_HOME:-}" || ! -x "$NDK_HOME/ndk-build" ]]; then
  echo "NDK_HOME must point to an installed Android NDK" >&2
  exit 1
fi
if [[ ! -f "$UPSTREAM/Android.mk" ]]; then
  echo "Pinned FireVPN Hev source is missing: $UPSTREAM" >&2
  exit 1
fi

TMPDIR="$(mktemp -d)"
trap 'rm -rf "$TMPDIR"' EXIT
mkdir -p "$TMPDIR/jni/hev-socks5-tunnel"
cp -R "$UPSTREAM/." "$TMPDIR/jni/hev-socks5-tunnel/"

# Keep both module names distinct from AXNG's Hev build. Only the shared
# library is requested by APP_MODULES; no upstream executable is packaged.
sed -i \
  -e 's/LOCAL_MODULE := hev-socks5-tunnel$/LOCAL_MODULE := firevpn-hev-socks5-tunnel/' \
  -e 's/LOCAL_MODULE := hev-socks5-tunnel-bin$/LOCAL_MODULE := firevpn-hev-socks5-tunnel-bin/' \
  "$TMPDIR/jni/hev-socks5-tunnel/Android.mk"
printf 'include $(call all-subdir-makefiles)\n' > "$TMPDIR/jni/Android.mk"

"$NDK_HOME/ndk-build" \
  NDK_PROJECT_PATH="$TMPDIR" \
  APP_BUILD_SCRIPT="$TMPDIR/jni/Android.mk" \
  APP_MODULES=firevpn-hev-socks5-tunnel \
  "APP_ABI=$ABIS" \
  APP_PLATFORM=android-24 \
  NDK_LIBS_OUT="$TMPDIR/libs" \
  NDK_OUT="$TMPDIR/obj" \
  "APP_CFLAGS=-O3 -DPKGNAME=com/v2ray/ang/firevpn -DCLSNAME=FireVpnTun2Socks" \
  "APP_LDFLAGS=-Wl,--build-id=none -Wl,--hash-style=gnu" \
  REV_ID="$REV"

OUT="$ROOT/libs-firevpn"
rm -rf "$OUT"
for ABI in $ABIS; do
  SOURCE="$TMPDIR/libs/$ABI/libfirevpn-hev-socks5-tunnel.so"
  test -s "$SOURCE"
  mkdir -p "$OUT/$ABI"
  cp "$SOURCE" "$OUT/$ABI/"
  file "$OUT/$ABI/libfirevpn-hev-socks5-tunnel.so"
done
