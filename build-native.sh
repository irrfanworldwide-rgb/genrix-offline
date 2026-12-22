#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME first}"
ndk="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/27.0.12077973}"
export PATH="$ANDROID_HOME/cmake/3.22.1/bin:$PATH"
mkdir -p build app/src/main/jniLibs/arm64-v8a
archive=build/llama-1.2.0.tar.gz
if [ ! -f "$archive" ]; then
  curl -fLSs --retry 3 https://codeload.github.com/ggml-org/llama.cpp/tar.gz/refs/tags/v1.2.0 -o "$archive.part"
  mv "$archive.part" "$archive"
fi
echo "37b7738ab4410424bc0534720c39b9cfd0157f2ee99f971b2428f512c386f895  $archive" | sha256sum -c -
tar -xf "$archive" -C build
cmake -S native -B build/arm64 -G Ninja -DLLAMA_DIR="$PWD/build/llama.cpp-1.2.0" \
  -DCMAKE_BUILD_TYPE=Release -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DANDROID_STL=c++_static \
  -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON
cmake --build build/arm64 --target genrix -j "${JOBS:-3}"
cp build/arm64/libgenrix.so app/src/main/jniLibs/arm64-v8a/
