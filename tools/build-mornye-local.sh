#!/usr/bin/env bash
# Local test build. Use a fresh checkout of mornyeapp/Mornye at the revision below.
set -euo pipefail
root=$(cd "$(dirname "$0")"/.. && pwd)
out="$root/build/mornye"
cd "${1:?path to Mornye checkout}"/rust_backend
test "$(git rev-parse HEAD)" = a0de3896a30b6d31729a07b7ba999464bedd0ea9
git diff --quiet HEAD -- crates Cargo.lock Cargo.toml
mkdir -p "$out"/{linux,android,kotlin}
export CARGO_PROFILE_DEV_DEBUG=0 CARGO_PROFILE_RELEASE_LTO=false CARGO_PROFILE_RELEASE_CODEGEN_UNITS=16
cargo build --locked -j 6 -p mornye-bindgen
build() {
  cargo build --locked --release -j 6 -p mornye-mobile --target "$1"
  mkdir -p "$out/$2"
  cp "target/$1/release/libmornye_mobile.so" "$out/$2/"
}
build x86_64-unknown-linux-gnu linux/linux-x86-64
target/debug/mornye-bindgen generate --library "$out/linux/linux-x86-64/libmornye_mobile.so" --language kotlin --out-dir "$out/kotlin" --no-format --metadata-no-deps
ndk=${ANDROID_NDK_HOME:-$HOME/Android/Sdk/ndk/29.0.14206865}/toolchains/llvm/prebuilt/linux-x86_64
android() (
  target=$1
  prefix=${target//-/_}
  clang="${3:-$target}30"
  export "CC_$prefix=$ndk/bin/$clang-clang" "CXX_$prefix=$ndk/bin/$clang-clang++"
  export "AR_$prefix=$ndk/bin/llvm-ar" "CARGO_TARGET_${prefix^^}_LINKER=$ndk/bin/$clang-clang"
  export "BINDGEN_EXTRA_CLANG_ARGS_$prefix=--sysroot=$ndk/sysroot --target=$clang"
  export "CARGO_TARGET_${prefix^^}_RUSTFLAGS=-C link-arg=-Wl,-z,max-page-size=16384"
  build "$target" "android/$2"
)
android aarch64-linux-android arm64-v8a
android x86_64-linux-android x86_64
android armv7-linux-androideabi armeabi-v7a armv7a-linux-androideabi
