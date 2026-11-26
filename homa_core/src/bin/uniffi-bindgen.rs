//! Standalone binding generator used by scripts/build_android.sh and scripts/build_ios.sh.
//!
//! Example:
//!   cargo run --bin uniffi-bindgen generate \
//!     --library ../android/app/src/main/jniLibs/arm64-v8a/libhoma_core.so \
//!     --language kotlin \
//!     --out-dir ../android/app/src/main/java

fn main() {
    uniffi::uniffi_bindgen_main();
}
