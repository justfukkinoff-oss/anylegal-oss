#!/usr/bin/env bash
# Build the optional Ubuntu arm64 rootfs for the Android app.
#
# debootstrap creates the tree on an x86 runner with --foreign, then qemu-user
# runs the second stage and apt inside it. The result is a plain tar.gz that the
# app downloads and unpacks into its private storage. proot then gives the app a
# root filesystem without root.
#
# Usage: sudo bash scripts/build-rootfs.sh /path/to/out
set -euo pipefail

OUT_DIR="${1:-out}"
SUITE="${ROOTFS_SUITE:-noble}"
MIRROR="${ROOTFS_MIRROR:-http://ports.ubuntu.com/ubuntu-ports}"
ROOT="$OUT_DIR/rootfs"
TARBALL="$OUT_DIR/anylegal-rootfs-arm64.tar.gz"
SUDO=""
if [ "$(id -u)" -ne 0 ]; then SUDO="sudo"; fi

QEMU_STATIC="$(command -v qemu-aarch64-static || true)"
if [ ! -e /proc/sys/fs/binfmt_misc/qemu-aarch64 ]; then
    echo "ERROR: the qemu-aarch64 binfmt handler is not registered." >&2
    echo "       The arm64 second stage needs it. Install qemu-user-static and register binfmt." >&2
    exit 1
fi

echo "==> debootstrap $SUITE arm64 into $ROOT"
rm -rf "$ROOT"
mkdir -p "$ROOT"
$SUDO debootstrap --arch=arm64 --foreign --variant=minbase "$SUITE" "$ROOT" "$MIRROR"

echo "==> second stage under qemu"
if [ -n "$QEMU_STATIC" ] && [ -f "$QEMU_STATIC" ]; then
    $SUDO cp "$QEMU_STATIC" "$ROOT/usr/bin/"
fi
$SUDO chroot "$ROOT" /debootstrap/debootstrap --second-stage

$SUDO tee "$ROOT/etc/apt/sources.list" >/dev/null <<EOF
deb $MIRROR $SUITE main universe
deb $MIRROR $SUITE-updates main universe
deb $MIRROR $SUITE-security main universe
EOF

$SUDO cp /etc/resolv.conf "$ROOT/etc/resolv.conf" || true
$SUDO chroot "$ROOT" apt-get update

echo "==> installing python, document and text tooling"
$SUDO chroot "$ROOT" env DEBIAN_FRONTEND=noninteractive apt-get install -y \
    --no-install-recommends \
    ca-certificates curl git python3 python3-pip python3-venv \
    python3-docx python3-lxml python3-openpyxl python3-dateutil \
    pandoc poppler-utils unzip less

echo "==> verifying the guest"
$SUDO chroot "$ROOT" python3 -c "import docx, lxml; print('python-docx and lxml OK')"

echo "==> shrinking"
$SUDO rm -f "$ROOT/usr/bin/qemu-aarch64-static" || true
$SUDO rm -rf "$ROOT/var/lib/apt/lists"/* "$ROOT/var/cache/apt"/* "$ROOT/tmp"/* "$ROOT/root/.cache"/*
$SUDO mkdir -p "$ROOT/tmp" "$ROOT/var/tmp"
$SUDO chmod 1777 "$ROOT/tmp" "$ROOT/var/tmp"

echo "==> packing $TARBALL"
mkdir -p "$OUT_DIR"
$SUDO tar --numeric-owner -C "$ROOT" -czf "$TARBALL" .
$SUDO chown "$(id -u):$(id -g)" "$TARBALL" 2>/dev/null || true
sha256sum "$TARBALL" | tee "$TARBALL.sha256"
ls -lh "$TARBALL"
