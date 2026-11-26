#!/usr/bin/env bash
# Build the Rust core for iOS, generate Swift bindings, and package HomaCore.xcframework.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(dirname "$SCRIPT_DIR")"
CORE_DIR="$ROOT_DIR/homa_core"
IOS_DIR="$ROOT_DIR/ios"
SWIFT_DIR="$IOS_DIR/Homa"
STAGE_DIR="$IOS_DIR/build/HomaCore"
HEADERS_DIR="$STAGE_DIR/Headers"
XCFRAMEWORK_DIR="$IOS_DIR/HomaCore.xcframework"

DEVICE_TARGET="aarch64-apple-ios"
SIM_ARM_TARGET="aarch64-apple-ios-sim"
SIM_X86_TARGET="x86_64-apple-ios"

echo "==> Homa iOS core build"

if ! command -v cargo >/dev/null 2>&1; then
  echo "ERROR: cargo not found. Install the Rust toolchain first." >&2
  exit 1
fi
if ! command -v lipo >/dev/null 2>&1 || ! command -v xcodebuild >/dev/null 2>&1; then
  echo "ERROR: lipo and xcodebuild are required; run this script on macOS with Xcode installed." >&2
  exit 1
fi

if command -v rustup >/dev/null 2>&1; then
  for target in "$DEVICE_TARGET" "$SIM_ARM_TARGET" "$SIM_X86_TARGET"; do
    if ! rustup target list --installed | grep -qx "$target"; then
      echo "ERROR: missing Rust target $target. Install it with: rustup target add $target" >&2
      exit 1
    fi
  done
fi

mkdir -p "$STAGE_DIR/ios-arm64" "$STAGE_DIR/ios-simulator" "$HEADERS_DIR" "$SWIFT_DIR"
cd "$CORE_DIR"

echo "==> Compiling device and simulator targets"
for target in "$DEVICE_TARGET" "$SIM_ARM_TARGET" "$SIM_X86_TARGET"; do
  cargo build --release --target "$target"
done

echo "==> Combining simulator slices with lipo"
cp "$CORE_DIR/target/$DEVICE_TARGET/release/libhoma_core.a" \
   "$STAGE_DIR/ios-arm64/libhoma_core.a"
lipo -create \
  "$CORE_DIR/target/$SIM_ARM_TARGET/release/libhoma_core.a" \
  "$CORE_DIR/target/$SIM_X86_TARGET/release/libhoma_core.a" \
  -output "$STAGE_DIR/ios-simulator/libhoma_core.a"

echo "==> Generating Swift bindings"
cargo run --bin uniffi-bindgen generate \
  --library "$CORE_DIR/target/$DEVICE_TARGET/release/libhoma_core.a" \
  --language swift \
  --out-dir "$SWIFT_DIR"

MODULEMAP="$SWIFT_DIR/homa_coreFFI.modulemap"
if [ ! -f "$MODULEMAP" ]; then
  echo "ERROR: expected generated modulemap at $MODULEMAP" >&2
  exit 1
fi
mv "$MODULEMAP" "$SWIFT_DIR/module.modulemap"
cp "$SWIFT_DIR/homa_coreFFI.h" "$HEADERS_DIR/"
cp "$SWIFT_DIR/module.modulemap" "$HEADERS_DIR/"

echo "==> Packaging HomaCore.xcframework"
if [ -e "$XCFRAMEWORK_DIR" ]; then
  BACKUP="${XCFRAMEWORK_DIR}.backup.$(date +%Y%m%d%H%M%S)"
  mv "$XCFRAMEWORK_DIR" "$BACKUP"
  echo "    Previous xcframework moved to $BACKUP"
fi

xcodebuild -create-xcframework \
  -library "$STAGE_DIR/ios-arm64/libhoma_core.a" -headers "$HEADERS_DIR" \
  -library "$STAGE_DIR/ios-simulator/libhoma_core.a" -headers "$HEADERS_DIR" \
  -output "$XCFRAMEWORK_DIR"

echo "==> Done"
echo "    XCFramework: $XCFRAMEWORK_DIR"
echo "    Swift binding: $SWIFT_DIR/homa_core.swift (add to both Xcode targets)"
