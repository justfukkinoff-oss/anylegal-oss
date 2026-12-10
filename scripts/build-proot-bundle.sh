#!/usr/bin/env bash
# Build the arm64 proot bundle that the FOSS build downloads at run time.
#
# The bundle holds proot, its loader and the two libraries proot's dynamic
# section asks for. It is assembled from the Termux packages, whose URLs and
# SHA-256 values are pinned below, and packed deterministically so the SHA-256
# printed here is the same on every run and can be pinned in the app source.
#
# Nothing here goes into the git tree or into the FOSS APK: the archive is a
# release asset, downloaded by the user from inside the app.
set -euo pipefail

OUT_DIR="${1:-out}"
BASE="https://packages.termux.dev/apt/termux-main/pool/main"

PROOT_DEB="$BASE/p/proot/proot_5.1.107.105_aarch64.deb"
PROOT_SHA="da329490a50b9708d3be17357013cb3cd1c20b84c1849b51d437cb19ea2b1439"
TALLOC_DEB="$BASE/libt/libtalloc/libtalloc_2.5.0_aarch64.deb"
TALLOC_SHA="556591f43bb773ad8777e1a29522640866a55f95dab71914418b94a8c58ad5a7"
SHMEM_DEB="$BASE/liba/libandroid-shmem/libandroid-shmem_0.7_aarch64.deb"
SHMEM_SHA="0da3a24d558b93c92bcf8d611e0826a99ff96e396b148e6cdf33b47c47c57ff6"

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
STAGE="$WORK/bundle"
mkdir -p "$STAGE" "$OUT_DIR"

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
install -m 755 "$PREFIX/bin/proot" "$STAGE/proot"
install -m 755 "$PREFIX/libexec/proot/loader" "$STAGE/loader"

echo "==> libtalloc"
TALLOC_DIR="$(unpack "$TALLOC_DEB" "$TALLOC_SHA" talloc)"
TALLOC_LIB="$(find "$TALLOC_DIR" -name 'libtalloc.so.2*' | head -1)"
install -m 644 "$TALLOC_LIB" "$STAGE/libtalloc.so.2"

echo "==> libandroid-shmem"
SHMEM_DIR="$(unpack "$SHMEM_DEB" "$SHMEM_SHA" shmem)"
SHMEM_LIB="$(find "$SHMEM_DIR" -name 'libandroid-shmem.so*' | head -1)"
install -m 644 "$SHMEM_LIB" "$STAGE/libandroid-shmem.so"

cat > "$STAGE/README.txt" <<'EOF'
AnyLegal Pro Se - proot bundle (arm64)

Files:
  proot                  proot 5.1.107.105 (Termux build)
  loader                 proot loader
  libtalloc.so.2         libtalloc 2.5.0
  libandroid-shmem.so    libandroid-shmem 0.7

Sources: packages.termux.dev (proot is GPL-2.0+, libtalloc LGPL-3.0,
libandroid-shmem MIT). Run with PROOT_LOADER=<dir>/loader and
LD_LIBRARY_PATH=<dir>.

This bundle is not part of the APK. The app downloads it from the GitHub
release and verifies the SHA-256 before use.
EOF

echo "==> packing (deterministic)"
# Fixed mtime, owner, group and sorted entries, plus gzip -n, so the archive
# bytes depend only on the pinned inputs.
tar --sort=name --format=gnu --mtime=@0 --owner=0 --group=0 --numeric-owner \
    -C "$STAGE" -cf - . | gzip -n -9 > "$OUT_DIR/anylegal-proot-arm64.tar.gz"

sha256sum "$OUT_DIR/anylegal-proot-arm64.tar.gz" | tee "$OUT_DIR/anylegal-proot-arm64.tar.gz.sha256"
ls -lh "$OUT_DIR/anylegal-proot-arm64.tar.gz"
