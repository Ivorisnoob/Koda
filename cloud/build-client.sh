#!/bin/sh
# Builds Koda Cloud's client (koda-cloud's Rust client/) for the app's ABIs and links it
# with the JNI shim into app/src/main/jniLibs/<abi>/libkodacloud.so, where the build packs
# it. The libraries are built, not committed; a build without them still works, with
# Koda Cloud saying it isn't in that build (cloud/README.md). Usage:
#   cloud/build-client.sh <path to koda-cloud>
# Needs Rust with the aarch64-linux-android and armv7-linux-androideabi targets, and the
# Android NDK (ANDROID_NDK_HOME, or the newest under the SDK's ndk/).
set -eu
cloud="$(cd "$1" && pwd)"
here="$(cd "$(dirname "$0")" && pwd)"
app="$here/../app/src/main/jniLibs"
api=26

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
ndk="${ANDROID_NDK_HOME:-${ANDROID_NDK_LATEST_HOME:-$(ls -d "$sdk"/ndk/* 2>/dev/null | sort -V | tail -1)}}"
[ -d "$ndk" ] || { echo "no Android NDK: set ANDROID_NDK_HOME" >&2; exit 2; }
case "$(uname -s)" in
  Darwin) host=darwin-x86_64 ;;
  *) host=linux-x86_64 ;;
esac
bin="$ndk/toolchains/llvm/prebuilt/$host/bin"

build() {
  target="$1"; abi="$2"; clang="$3"
  upper="$(echo "$target" | tr 'a-z-' 'A-Z_')"
  export "CARGO_TARGET_${upper}_LINKER=$bin/$clang"
  export "CC_$(echo "$target" | tr '-' '_')=$bin/$clang"
  export "AR_$(echo "$target" | tr '-' '_')=$bin/llvm-ar"
  (cd "$cloud/client" && cargo build --release --target "$target")
  mkdir -p "$app/$abi"
  # 16 KB pages: Android 15 devices may use them, and a library aligned for 4 KB won't load there.
  "$bin/$clang" -shared -O2 -fPIC -o "$app/$abi/libkodacloud.so" "$here/jni/koda_jni.c" \
    "$cloud/client/target/$target/release/libkoda_client.a" \
    -Wl,--gc-sections -Wl,-z,max-page-size=16384 -Wl,--no-undefined -llog -ldl -lm
  "$bin/llvm-strip" --strip-unneeded "$app/$abi/libkodacloud.so"
  ls -l "$app/$abi/libkodacloud.so"
}

build aarch64-linux-android arm64-v8a "aarch64-linux-android$api-clang"
build armv7-linux-androideabi armeabi-v7a "armv7a-linux-androideabi$api-clang"
