#!/usr/bin/env bash
# Fetch the proot binaries and put them where Gradle packs native libraries.
#
# Why jniLibs: Android 10+ refuses execve() on files in the app data directory.
# The one place an app may still execute from is nativeLibraryDir, and the only
# way to get a file there is to ship it as jniLibs/<abi>/lib*.so with
# useLegacyPackaging = true.
#
# Source: Termux packages (proot is GPL-2.0+, talloc LGPL-3.0, libandroid-shmem
# MIT). Binaries are not committed: this script downloads them at build time and
# verifies the published SHA-256.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# Only the direct flavor gets these. The foss flavor has no jniLibs directory,
# so its APK contains no prebuilt binary at all.
DEST="${1:-$SCRIPT_DIR/../app/src/direct/jniLibs/arm64-v8a}"
BASE="https://packages.termux.dev/apt/termux-main/pool/main"

PROOT_DEB="$BASE/p/proot/proot_5.1.107.105_aarch64.deb"
PROOT_SHA="da329490a50b9708d3be17357013cb3cd1c20b84c1849b51d437cb19ea2b1439"
TALLOC_DEB="$BASE/libt/libtalloc/libtalloc_2.5.0_aarch64.deb"
TALLOC_SHA="556591f43bb773ad8777e1a29522640866a55f95dab71914418b94a8c58ad5a7"
SHMEM_DEB="$BASE/liba/libandroid-shmem/libandroid-shmem_0.7_aarch64.deb"
SHMEM_SHA="0da3a24d558b93c92bcf8d611e0826a99ff96e396b148e6cdf33b47c47c57ff6"

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$DEST"

unpack() {
    local url="$1" sha="$2" name="$3"
    local deb="$WORK/$name.deb"
    local dir="$WORK/$name"
    curl -fsSL --retry 3 --retry-delay 2 "$url" -o "$deb"
    echo "$sha  $deb" | sha256sum -c - >/dev/null
    rm -rf "$dir"
    mkdir -p "$dir"
    (cd "$dir" && ar x "$deb" && tar xf data.tar.xz)
    echo "$dir"
}

echo "==> proot"
PROOT_DIR="$(unpack "$PROOT_DEB" "$PROOT_SHA" proot)"
PREFIX="$PROOT_DIR/data/data/com.termux/files/usr"
cp "$PREFIX/bin/proot" "$DEST/libproot_exec.so"
cp "$PREFIX/libexec/proot/loader" "$DEST/libproot_loader.so"

echo "==> libtalloc"
TALLOC_DIR="$(unpack "$TALLOC_DEB" "$TALLOC_SHA" talloc)"
TALLOC_LIB="$(find "$TALLOC_DIR" -name 'libtalloc.so.2*' | head -1)"
cp "$TALLOC_LIB" "$DEST/libtalloc.so"

echo "==> libandroid-shmem"
SHMEM_DIR="$(unpack "$SHMEM_DEB" "$SHMEM_SHA" shmem)"
SHMEM_LIB="$(find "$SHMEM_DIR" -name 'libandroid-shmem.so*' | head -1)"
cp "$SHMEM_LIB" "$DEST/libandroid-shmem.so"

chmod 755 "$DEST"/libproot_exec.so "$DEST"/libproot_loader.so

if command -v patchelf >/dev/null 2>&1; then
    echo "==> patching dynamic section"
    # The Termux binary asks for libtalloc.so.2 and for a Termux-prefix rpath.
    # Neither exists inside another app, so point both at $ORIGIN, which is
    # nativeLibraryDir at run time.
    patchelf --replace-needed libtalloc.so.2 libtalloc.so "$DEST/libproot_exec.so"
    patchelf --set-rpath '$ORIGIN' "$DEST/libproot_exec.so"
    patchelf --set-soname libtalloc.so "$DEST/libtalloc.so"
    patchelf --set-soname libandroid-shmem.so "$DEST/libandroid-shmem.so"
else
    echo "WARNING: patchelf not found. The APK will ship proot that cannot load libtalloc." >&2
fi

ls -l "$DEST"
echo "proot ready in $DEST"
