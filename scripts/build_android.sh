#!/usr/bin/env bash
# Build the Rust core for Android and generate Kotlin/UniFFI bindings.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(dirname "$SCRIPT_DIR")"
CORE_DIR="$ROOT_DIR/homa_core"
JNI_DIR="$ROOT_DIR/android/app/src/main/jniLibs"
JAVA_DIR="$ROOT_DIR/android/app/src/main/java"

echo "==> Homa Android core build"

if ! command -v cargo >/dev/null 2>&1; then
  echo "ERROR: cargo not found. Install the Rust toolchain first." >&2
  exit 1
fi
if ! cargo ndk --version >/dev/null 2>&1; then
  echo "ERROR: cargo-ndk not found. Install it with: cargo install cargo-ndk" >&2
  exit 1
fi

mkdir -p "$JNI_DIR" "$JAVA_DIR"
cd "$CORE_DIR"

echo "==> Compiling native libraries (arm64-v8a, armeabi-v7a, x86_64)"
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o "$JNI_DIR" build --release

echo "==> Generating Kotlin bindings"
cargo run --bin uniffi-bindgen generate \
  --library "$JNI_DIR/arm64-v8a/libhoma_core.so" \
  --language kotlin \
  --out-dir "$JAVA_DIR"

echo "==> Done"
echo "    Native libs: $JNI_DIR"
echo "    Kotlin bindings: $JAVA_DIR (package: uniffi.homa_core)"
