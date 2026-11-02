#!/usr/bin/env bash
set -euo pipefail
iris_root=$(cd "$(dirname "$0")/../.." && pwd)
iris_sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:?Android SDK required}}
iris_ndk="$iris_sdk/ndk/26.3.11579264/toolchains/llvm/prebuilt/linux-x86_64/bin"
command -v rustup >/dev/null
rustup toolchain install 1.95.0 --profile minimal
rustup target add aarch64-linux-android --toolchain 1.95.0
cd "$iris_root/third_party/audile-songrecfp"
cargo +1.95.0 test --locked -- --nocapture
CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$iris_ndk/aarch64-linux-android28-clang" \
 RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384" \
 cargo +1.95.0 build --release --locked --target aarch64-linux-android
mkdir -p "$iris_root/dicio/app/src/main/jniLibs/arm64-v8a"
cp target/aarch64-linux-android/release/libsongrecfp.so "$iris_root/dicio/app/src/main/jniLibs/arm64-v8a/"
"$iris_ndk/llvm-readelf" -lW "$iris_root/dicio/app/src/main/jniLibs/arm64-v8a/libsongrecfp.so" | awk '/LOAD/{print}'
