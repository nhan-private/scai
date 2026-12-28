#!/usr/bin/env bash
# Builds the software video decoders of SCAI: FFmpeg (unchanged, LGPL 2.1 or later) with nothing but the decoders for H.264, HEVC and
# ProRes, as shared libraries, and the small bridge app/src/main/cpp/scaivideo.c.
#
#   NDK=/path/to/android-ndk-r28c tools/ffmpeg/build.sh [work folder] [arm64-v8a armeabi-v7a x86_64 host ...]
#
# The results go to app/src/main/jniLibs/<abi>/, those for "host" (only for tests on this computer) to <work folder>/host/lib.
# BRIDGE=1 builds only the bridge again, with FFmpeg as it was built before.
set -euo pipefail

VERSION=8.1.4
SHA256=8155bdaf6640bfcec206d543a152832d1737a225eb64edf7d9e4f912f0f04bac
URL=https://ffmpeg.org/releases/ffmpeg-$VERSION.tar.xz
API=29

here=$(cd "$(dirname "$0")/../.." && pwd)
work=${1:-$here/build/ffmpeg}; shift || true
abis=("$@"); [ ${#abis[@]} -gt 0 ] || abis=(arm64-v8a armeabi-v7a x86_64)
mkdir -p "$work"; work=$(cd "$work" && pwd)
jobs=${JOBS:-$(nproc)}

[ -f "$work/ffmpeg-$VERSION.tar.xz" ] || curl -fL -o "$work/ffmpeg-$VERSION.tar.xz" "$URL"
echo "$SHA256  $work/ffmpeg-$VERSION.tar.xz" | sha256sum -c -
[ -d "$work/ffmpeg-$VERSION" ] || tar xJf "$work/ffmpeg-$VERSION.tar.xz" -C "$work"
src=$work/ffmpeg-$VERSION

# Only what decodes video from a camera. No GPL and no non-free part is switched on.
common=(--disable-everything --disable-autodetect --disable-programs --disable-doc --disable-debug --disable-network
  --disable-avdevice --disable-avformat --disable-avfilter --disable-swscale --disable-swresample --disable-vulkan
  --enable-decoder=h264,hevc,prores --enable-pthreads --enable-pic --enable-shared --disable-static --disable-symver)

for abi in "${abis[@]}"; do
  out=$work/$abi; [ -n "${BRIDGE:-}" ] && [ -f "$out/lib/libavcodec.so" ] || { BRIDGE=; rm -rf "$out"; mkdir -p "$out/build"; }
  if [ "$abi" = host ]; then
    cc=${CC:-cc}; strip=strip; dest=$out/lib; flags=(--cc="$cc"); jni=(-I"${JAVA_HOME:?}/include" -I"$JAVA_HOME/include/linux"); link=(-Wl,-rpath,'$ORIGIN')
  else
    bin=${NDK:?set NDK to the folder of the Android NDK}/toolchains/llvm/prebuilt/linux-x86_64/bin
    case $abi in
      arm64-v8a) triple=aarch64-linux-android; arch=(--arch=aarch64 --cpu=armv8-a) ;;
      armeabi-v7a) triple=armv7a-linux-androideabi; arch=(--arch=arm --cpu=armv7-a --enable-neon --enable-thumb) ;;
      x86_64) triple=x86_64-linux-android; arch=(--arch=x86_64) ;;
      *) echo "unknown: $abi" >&2; exit 1 ;;
    esac
    cc=$bin/$triple$API-clang; strip=$bin/llvm-strip; dest=$here/app/src/main/jniLibs/$abi; jni=(); link=(-landroid -Wl,-z,max-page-size=16384)
    flags=(--enable-cross-compile --target-os=android "${arch[@]}" --cc="$cc" --as="$cc" --ar="$bin/llvm-ar" --nm="$bin/llvm-nm" --ranlib="$bin/llvm-ranlib" --strip="$strip"
      --extra-ldflags="-Wl,-z,max-page-size=16384")
  fi
  [ -n "${BRIDGE:-}" ] || (cd "$out/build" && "$src/configure" --prefix="$out" "${common[@]}" "${flags[@]}" > configure.log 2>&1 || { tail -30 configure.log ffbuild/config.log; exit 1; }
    grep -qE '^License: LGPL version 2.1 or later' configure.log || { echo "wrong licence"; exit 1; }
    make -s -j"$jobs" > make.log 2>&1 || { tail -30 make.log; exit 1; }; make -s install > install.log 2>&1)
  mkdir -p "$dest"
  "$cc" -shared -fPIC -O2 -Wall -Wextra -Werror -fvisibility=hidden "${jni[@]}" -I"$out/include" "$here/app/src/main/cpp/scaivideo.c" -o "$out/libscaivideo.so" -L"$out/lib" -lavcodec -lavutil -lm "${link[@]}"
  libs=("$out/libscaivideo.so"); [ -n "${BRIDGE:-}" ] || libs+=("$out/lib/libavutil.so" "$out/lib/libavcodec.so")
  for lib in "${libs[@]}"; do cp -L "$lib" "$dest/$(basename "$lib").new"; "$strip" --strip-unneeded "$dest/$(basename "$lib").new"; mv -f "$dest/$(basename "$lib").new" "$dest/$(basename "$lib")"; done
  echo "$abi: $(cd "$dest" && ls -l libavutil.so libavcodec.so libscaivideo.so | awk '{printf "%s %d  ", $9, $5}')"
done
