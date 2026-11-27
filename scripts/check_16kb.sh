#!/usr/bin/env bash
# Verify that an APK is 16 KB page-size compatible.
#
# Android 15+ devices may use 16 KB pages, and Google Play requires 16 KB
# support for apps targeting Android 15+. Two things must hold:
#
#   1. Every packaged .so is stored uncompressed at a 16 KB-aligned offset
#      (checked with `zipalign -c -P 16`).
#   2. Every 64-bit .so has ELF LOAD segments aligned to at least 16 KB
#      (checked with llvm-readelf). 32-bit ABIs are exempt: 16 KB devices
#      are 64-bit only.
#
# Usage: scripts/check_16kb.sh path/to/app.apk
set -euo pipefail

APK="${1:-}"
if [ -z "$APK" ] || [ ! -f "$APK" ]; then
  echo "usage: $0 <apk>" >&2
  exit 2
fi

SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
ZIPALIGN="${ZIPALIGN:-$(ls "$SDK_ROOT"/build-tools/*/zipalign 2>/dev/null | tail -1 || true)}"
if [ -z "$ZIPALIGN" ] || [ ! -x "$ZIPALIGN" ]; then
  echo "ERROR: zipalign not found (set ZIPALIGN or install Android build-tools)." >&2
  exit 1
fi

find_readelf() {
  if [ -n "${READELF:-}" ]; then echo "$READELF"; return; fi
  local ndk="${ANDROID_NDK_HOME:-}"
  if [ -z "$ndk" ]; then
    ndk="$(ls -d "$SDK_ROOT"/ndk/* 2>/dev/null | sort -V | tail -1 || true)"
  fi
  if [ -n "$ndk" ]; then
    local found
    # llvm-readelf is often a symlink in the NDK, so do not filter on -type f.
    found="$(find "$ndk" -name llvm-readelf 2>/dev/null | head -1 || true)"
    if [ -n "$found" ]; then echo "$found"; return; fi
  fi
  command -v llvm-readelf 2>/dev/null || command -v readelf 2>/dev/null || true
}

READELF_BIN="$(find_readelf)"
if [ -z "$READELF_BIN" ]; then
  echo "ERROR: no readelf found (set READELF or ANDROID_NDK_HOME)." >&2
  exit 1
fi

echo "==> Checking zip alignment ($(basename "$ZIPALIGN"))"
if ! "$ZIPALIGN" -c -P 16 -v 4 "$APK" >/tmp/homa_zipalign.log 2>&1; then
  grep -v "(OK)" /tmp/homa_zipalign.log >&2 || true
  echo "ERROR: $APK is not 16 KB zip-aligned." >&2
  exit 1
fi
echo "    all native libraries are stored and 16 KB-aligned"

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
unzip -q "$APK" 'lib/*' -d "$TMP"

fail=0
checked=0
for abi in arm64-v8a x86_64; do
  [ -d "$TMP/lib/$abi" ] || continue
  for so in "$TMP/lib/$abi"/*.so; do
    [ -f "$so" ] || continue
    checked=$((checked + 1))
    if ! "$READELF_BIN" -l "$so" > "$TMP/phdr.txt"; then
      echo "ERROR: readelf failed on ${so#"$TMP"/}" >&2
      fail=1
      continue
    fi
    bad_align=""
    while read -r align; do
      # 0x4000 = 16384. Bash arithmetic understands the 0x prefix.
      if [ $((align)) -lt 16384 ]; then
        bad_align="$bad_align $align"
      fi
    done < <(awk '$1 == "LOAD" {print $NF}' "$TMP/phdr.txt" | sort -u)
    if [ -n "$bad_align" ]; then
      echo "ERROR: ${so#"$TMP"/} has LOAD segments below 16 KB alignment (${bad_align# })" >&2
      fail=1
    fi
  done
done

if [ "$checked" -eq 0 ]; then
  echo "ERROR: no 64-bit native libraries found in $APK." >&2
  exit 1
fi
if [ "$fail" -ne 0 ]; then
  echo "ERROR: 16 KB page-size check failed." >&2
  exit 1
fi

echo "    $checked 64-bit native libraries have 16 KB ELF alignment"
echo "==> 16 KB page-size check passed"
