#!/bin/bash
# Cross-build OpenSSL libcrypto and libplist for android-arm64 into
# app/src/main/cpp/deps/. Already-built artifacts are committed, so this
# is only needed to upgrade or rebuild them. Requires the NDK at
# .tools/ndk-r27d (download: https://dl.google.com/android/repository/android-ndk-r27d-darwin.zip)
set -euo pipefail
repo_dir="$(cd "$(dirname "$0")/.." && pwd)"
tools="$repo_dir/.tools"
ndk="$tools/ndk-r27d"
out="$repo_dir/app/src/main/cpp/deps"
api=29
host=aarch64-linux-android

# Release tarballs are checked against these. To upgrade, take the new value from the project's release
# page (openssl-<version>.tar.gz.sha256, or the digest GitHub shows for libplist), not from the download.
openssl_version=3.0.16
openssl_sha256=57e03c50feab5d31b152af2b764f10379aecd8ee92f16c985983ce4a99f7ef86
libplist_version=2.6.0
libplist_sha256=67be9ee3169366589c92dc7c22809b90f51911dd9de22520c39c9a64fb047c9c

# fetch <url> <sha256> <file>: download unless present, and stop unless the checksum matches
fetch() {
  [ -f "$3" ] || curl -fsSL -o "$3" "$1"
  echo "$2  $3" | shasum -a 256 -c - || { echo "checksum mismatch: delete $3 and try again" >&2; exit 1; }
}

[ -d "$ndk" ] || { echo "NDK not found at $ndk" >&2; exit 1; }
mkdir -p "$tools"
openssl_tar="$tools/openssl-$openssl_version.tar.gz"
libplist_tar="$tools/libplist-$libplist_version.tar.bz2"
fetch "https://github.com/openssl/openssl/releases/download/openssl-$openssl_version/openssl-$openssl_version.tar.gz" \
  "$openssl_sha256" "$openssl_tar"
fetch "https://github.com/libimobiledevice/libplist/releases/download/$libplist_version/libplist-$libplist_version.tar.bz2" \
  "$libplist_sha256" "$libplist_tar"
openssl_src="$tools/openssl-$openssl_version"
plist_src="$tools/libplist-$libplist_version"
rm -rf "$openssl_src" "$plist_src" "$tools/libplist-install"
tar xf "$openssl_tar" -C "$tools"
tar xf "$libplist_tar" -C "$tools"

# OpenSSL: static libcrypto only (3.0 wants ANDROID_NDK_ROOT)
export ANDROID_NDK_HOME="$ndk"
export ANDROID_NDK_ROOT="$ndk"
export PATH="$ndk/toolchains/llvm/prebuilt/darwin-x86_64/bin:$PATH"
cd "$openssl_src"
./Configure android-arm64 -D__ANDROID_API__=$api no-shared no-tests no-ui-console
make -j"$(sysctl -n hw.ncpu)" build_libs
mkdir -p "$out/openssl/lib/arm64-v8a" "$out/openssl/include"
cp libcrypto.a "$out/openssl/lib/arm64-v8a/"
cp -r include/openssl "$out/openssl/include/"

# libplist: static C library (libplist-2.0) via autotools (the 2.6.0 release
# tarball has no CMake build). C++ bindings are unused but harmless.
tc="$ndk/toolchains/llvm/prebuilt/darwin-x86_64/bin"
cd "$plist_src"
./configure --host=$host CC=$host$api-clang CXX=$host$api-clang++ \
  AR=llvm-ar RANLIB=llvm-ranlib STRIP=llvm-strip \
  --disable-shared --enable-static --without-cython --without-tests \
  --prefix="$tools/libplist-install"
make -j"$(sysctl -n hw.ncpu)"
make install || true   # ranlib lookup can fail post-install; archive is already in place
"$tc/llvm-ranlib" "$tools/libplist-install/lib/libplist-2.0.a"
# Drop DWARF debug info: it embeds absolute local build paths and isn't needed to link.
"$tc/llvm-strip" --strip-debug "$tools/libplist-install/lib/libplist-2.0.a"
mkdir -p "$out/plist/lib/arm64-v8a" "$out/plist/include/plist"
cp "$tools/libplist-install/lib/libplist-2.0.a" "$out/plist/lib/arm64-v8a/"
cp "$plist_src/include/plist/plist.h" "$out/plist/include/plist/"
# test-native.sh checks the committed archives against this list
(cd "$out" && shasum -a 256 openssl/lib/arm64-v8a/libcrypto.a plist/lib/arm64-v8a/libplist-2.0.a > SHA256SUMS)
echo "deps installed to $out"
