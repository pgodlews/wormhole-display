#!/bin/bash
set -euo pipefail
repo_dir="$(cd "$(dirname "$0")/.." && pwd)"
ux="$repo_dir/app/src/main/cpp/uxplay/lib"
test_dir="$(mktemp -d "${TMPDIR:-/tmp}/wormhole-native.XXXXXX")"
trap 'rm -rf "$test_dir"' EXIT
# The prebuilt libraries in the APK are the ones scripts/build-deps.sh recorded.
(cd "$repo_dir/app/src/main/cpp/deps" && shasum -a 256 -c SHA256SUMS)
"${CC:-clang}" -g -O1 -fsanitize="${SANITIZERS:-undefined}" -fno-omit-frame-pointer -fno-sanitize-recover=all \
  -DPLIST_230 -DTARGET_POSIX -D_XOPEN_SOURCE=700 -D_DARWIN_C_SOURCE -D_DEFAULT_SOURCE \
  -include signal.h -I"$ux" -I"$repo_dir/app/src/main/cpp/deps/plist/include" \
  "$repo_dir/tests/native/mirror_regression.c" "$ux/byteutils.c" "$ux/netutils.c" "$ux/logger.c" \
  -lpthread -o "$test_dir/mirror-regression"
if [ "${GUARD_MALLOC:-0}" = 1 ]; then
  MALLOC_STRICT_SIZE=1 DYLD_INSERT_LIBRARIES=/usr/lib/libgmalloc.dylib "$test_dir/mirror-regression"
else
  "$test_dir/mirror-regression"
fi
"${CC:-clang}" -g -O1 -fsanitize="${SANITIZERS:-undefined}" -fno-omit-frame-pointer -fno-sanitize-recover=all \
  -I"$repo_dir/app/src/main/cpp" \
  "$repo_dir/tests/native/dmap_test.c" "$repo_dir/app/src/main/cpp/dmap.c" -o "$test_dir/dmap-test"
"$test_dir/dmap-test"
if command -v pkg-config >/dev/null && pkg-config --atleast-version=2.3.0 libplist-2.0; then
  "${CC:-clang}" -g -O1 -fsanitize="${SANITIZERS:-undefined}" -fno-omit-frame-pointer -fno-sanitize-recover=all \
    -I"$repo_dir/app/src/main/cpp" "$repo_dir/tests/native/sender_report_test.c" \
    $(pkg-config --cflags --libs libplist-2.0) -o "$test_dir/sender-report-test"
  "$test_dir/sender-report-test"
else
  echo "Skipping binary sender report tests (requires pkg-config and libplist >= 2.3.0)"
fi
"${CC:-clang}" -g -O1 -fsanitize="${SANITIZERS:-undefined}" -fno-omit-frame-pointer -fno-sanitize-recover=all \
  -I"$ux" \
  "$repo_dir/tests/native/mirror_buffer_test.c" -o "$test_dir/mirror-buffer-test"
"$test_dir/mirror-buffer-test"
