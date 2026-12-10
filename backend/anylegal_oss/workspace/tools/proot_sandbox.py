"""
PROOT sandbox backend for ``run_code``.

This replaces the Docker sandbox on Android and on any machine without a Docker
daemon. The code runs inside a downloaded Ubuntu arm64 rootfs with ``proot``,
the same technique the AnyLegal Android app uses.

Environment:
    SANDBOX_BACKEND          auto | docker | proot | off   (default: auto)
    ANYLEGAL_PROOT_ROOTFS    path to the unpacked rootfs (e.g. /data/.../rootfs)
    ANYLEGAL_PROOT_BIN       proot binary (default: proot on PATH)
    ANYLEGAL_PROOT_LOADER    proot loader, needed when proot is a packaged .so

Differences from the Docker sandbox, and they are real:
  - No network namespace. The process can reach the network unless the caller
    drops it. Do not run untrusted code in this backend on a shared machine.
  - No memory or CPU cgroup. Only the wall-clock timeout applies.
  - The rootfs is read-write unless the caller mounts it read-only.
"""

import logging
import os
import shutil
import subprocess
from typing import List, Optional, Tuple

logger = logging.getLogger(__name__)

ROOTFS_ENV = "ANYLEGAL_PROOT_ROOTFS"
PROOT_BIN_ENV = "ANYLEGAL_PROOT_BIN"
PROOT_LOADER_ENV = "ANYLEGAL_PROOT_LOADER"

DEFAULT_PATH = "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"


def backend_mode() -> str:
    return (os.getenv("SANDBOX_BACKEND") or "auto").strip().lower()


def proot_rootfs() -> Optional[str]:
    value = os.getenv(ROOTFS_ENV)
    if value:
        return value
    for candidate in ("/srv/anylegal/rootfs", os.path.expanduser("~/anylegal/rootfs")):
        if os.path.isdir(os.path.join(candidate, "bin")):
            return candidate
    return None


def proot_binary() -> Optional[str]:
    explicit = os.getenv(PROOT_BIN_ENV)
    if explicit:
        return explicit if os.path.exists(explicit) else None
    return shutil.which("proot")


def availability() -> Tuple[bool, str]:
    """Return (available, reason)."""
    binary = proot_binary()
    if not binary:
        return False, "proot is not installed (set ANYLEGAL_PROOT_BIN)"
    rootfs = proot_rootfs()
    if not rootfs:
        return False, f"rootfs not found (set {ROOTFS_ENV})"
    if not os.path.isfile(os.path.join(rootfs, "bin", "sh")):
        return False, f"rootfs at {rootfs} has no /bin/sh"
    if not os.path.isfile(os.path.join(rootfs, "usr", "bin", "env")):
        return False, f"rootfs at {rootfs} has no /usr/bin/env"
    return True, "ready"


def build_proot_command(
    code_path: str,
    input_dir: str,
    output_dir: str,
    language: str = "python",
    cwd: str = "/sandbox",
) -> List[str]:
    """Build the proot argv for one run_code call.

    The paths inside the guest are the same as in the Docker sandbox
    (/sandbox/input, /sandbox/output) so the SKILL.md files keep working.
    """
    available, reason = availability()
    if not available:
        raise RuntimeError(reason)

    rootfs = proot_rootfs()
    binary = proot_binary()
    code_name = "code.py" if language != "node" else "code.js"

    cmd: List[str] = [
        binary,
        "--root-id",
        "--link2symlink",
        "--kill-on-exit",
        "-r", rootfs,
        "-w", cwd,
        "-b", f"{input_dir}:/sandbox/input",
        "-b", f"{output_dir}:/sandbox/output",
        "-b", f"{code_path}:/sandbox/{code_name}",
    ]
    for path in ("/dev", "/proc", "/sys", "/dev/pts"):
        if os.path.exists(path):
            cmd += ["-b", path]

    cmd += [
        "/usr/bin/env", "-i",
        "HOME=/root",
        f"PATH={DEFAULT_PATH}",
        "TERM=xterm-256color",
        "LANG=C.UTF-8",
        "LC_ALL=C.UTF-8",
        "PYTHONUNBUFFERED=1",
        "CI=true",
        "NO_COLOR=1",
        "PAGER=cat",
        "/bin/sh", "-l", "-c",
        "cd -- \"$1\" && exec \"$2\" \"$3\"",
        "anylegal",
        cwd,
        "node" if language == "node" else "python3",
        f"/sandbox/{code_name}",
    ]
    return cmd


def run_proot(
    code_path: str,
    input_dir: str,
    output_dir: str,
    language: str,
    timeout: int,
) -> subprocess.CompletedProcess:
    cmd = build_proot_command(code_path, input_dir, output_dir, language)
    env = os.environ.copy()
    loader = os.getenv(PROOT_LOADER_ENV)
    if loader:
        env["PROOT_LOADER"] = loader
    tmp = os.path.join(output_dir, "..", "tmp")
    os.makedirs(tmp, exist_ok=True)
    env["PROOT_TMP_DIR"] = os.path.abspath(tmp)
    env["TMPDIR"] = os.path.abspath(tmp)
    logger.info("run_code backend=proot rootfs=%s language=%s", proot_rootfs(), language)
    return subprocess.run(cmd, capture_output=True, text=True, timeout=timeout, env=env)
