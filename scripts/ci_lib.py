"""Helpers shared by the Tangled CI scripts."""

import os
import subprocess
import sys
from pathlib import Path

PACK_CATEGORIES = ("modpacks", "datapacks", "resourcepacks")

# What `ci_build.py build` built, for later steps such as boot_test.py
BUILD_TARGETS = Path("build-targets.json")

if store := os.environ.get("PACKWAND_STORE"):
    os.environ["PACKWAND_STORE"] = str(Path(store).resolve())


def packwand_bin() -> Path:
    """Absolute path to the Packwand CLI fetched by fetch_packwand.py."""
    return Path(os.environ.get("PACKWAND_BIN", "packwand-bin/packwand")).resolve()


def run(*cmd: str | Path, capture: bool = False) -> subprocess.CompletedProcess[str]:
    """Run a command, raising CalledProcessError on failure."""
    return subprocess.run([str(c) for c in cmd], check=True, text=True, capture_output=capture)


def succeeds(*cmd: str | Path) -> bool:
    """Run a command and report whether it exited 0, without raising."""
    return subprocess.run([str(c) for c in cmd]).returncode == 0


def git_output(*args: str) -> str:
    return run("git", *args, capture=True).stdout.strip()


def require_env(name: str, hint: str | None = None) -> str:
    value = os.environ.get(name)
    if not value:
        sys.exit(f"{name} is not set" + (f"; {hint}" if hint else ""))
    return value
