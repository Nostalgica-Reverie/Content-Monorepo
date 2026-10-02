#!/usr/bin/env python3
"""Build the Packwand CLI (the Zig port, omoso.tngl.sh/packwandzig) for Tangled workflows.

Result: packwand-bin/packwand

PACKWANDZIG_REV pins the source revision (branch, tag or commit); bump it
deliberately. packwand-bin and .zig-cache are Tangled `cache` paths, so both
may exist before this runs; a cached binary built from the same rev and
target is reused.
"""

import os
import shutil
import subprocess
import sys
from pathlib import Path

URL = os.environ.get("PACKWANDZIG_URL", "https://tangled.org/omoso.tngl.sh/packwandzig")
# v26.10.1
REV = os.environ.get("PACKWANDZIG_REV", "d5122fffc5431d91a416ec6245c0f680355238c7")
# Static musl binary: no dependence on the Nixery image's libc or loader path.
TARGET = os.environ.get("PACKWANDZIG_TARGET", "x86_64-linux-musl")
ZIG_VERSION = "0.16.0"

OUT = Path("packwand-bin")
SRC = Path("packwandzig-src")
# Holds the fetched C dependencies (pcre2, zlib-ng, tomlc17) and build artifacts across runs.
ZIG_CACHE = Path(".zig-cache")


def run(*cmd: str | Path, cwd: Path | None = None) -> None:
    subprocess.run([str(c) for c in cmd], cwd=cwd, check=True)


def report_version() -> None:
    run(OUT / "packwand", "version")


def main() -> int:
    stamp = f"{REV} {TARGET}"
    rev_file = OUT / ".rev"
    if (OUT / "packwand").is_file() and rev_file.is_file() and rev_file.read_text().strip() == stamp:
        print(f"using cached packwand at {stamp}")
        report_version()
        return 0

    # Fetch the pinned rev into a plain directory (no `git clone`) so a
    # pre-restored cache never blocks it.
    SRC.mkdir(exist_ok=True)
    if not (SRC / ".git").exists():
        run("git", "init", "-q", cwd=SRC)
    run("git", "fetch", "-q", "--depth", "1", URL, REV, cwd=SRC)
    run("git", "checkout", "-q", "-f", "FETCH_HEAD", cwd=SRC)

    # build.zig.zon sets minimum_zig_version; fail early and clearly if the
    # Nixery zig does not match the version the port pins.
    probe = subprocess.run(["zig", "version"], capture_output=True, text=True)
    if probe.returncode != 0 or probe.stdout.strip() != ZIG_VERSION:
        sys.stderr.write(probe.stderr)
        print(
            f"packwandzig needs zig {ZIG_VERSION}, found {probe.stdout.strip() or 'none'}; check the nixpkgs zig",
            file=sys.stderr,
        )
        return 1

    cache = ZIG_CACHE.resolve()
    os.environ.update(
        ZIG_GLOBAL_CACHE_DIR=str(cache / "global"),
        ZIG_LOCAL_CACHE_DIR=str(cache / "local"),
    )

    shutil.rmtree(OUT, ignore_errors=True)
    run(
        "zig",
        "build",
        f"-Dtarget={TARGET}",
        "-Doptimize=ReleaseSafe",
        "--prefix",
        Path.cwd() / "zig-out",
        cwd=SRC,
    )
    OUT.mkdir()
    shutil.copy2(Path("zig-out") / "bin" / "packwand", OUT / "packwand")
    if not os.access(OUT / "packwand", os.X_OK):
        print(f"build produced no executable at {OUT / 'packwand'}", file=sys.stderr)
        return 1
    rev_file.write_text(stamp + "\n")
    report_version()
    return 0


if __name__ == "__main__":
    sys.exit(main())
