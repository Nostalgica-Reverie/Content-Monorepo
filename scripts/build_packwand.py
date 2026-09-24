#!/usr/bin/env python3
"""Build the Packwand CLI (the .NET port, omoso.tngl.sh/packwandcs) for Tangled workflows.

Result: packwand-bin/packwand

PACKWANDCS_REV pins the source revision (branch, tag or commit); bump it
deliberately. packwand-bin and .nuget are Tangled `cache` paths, so both may
exist before this runs; a cached binary built from the same rev is reused.
"""

import grp
import os
import pwd
import shutil
import subprocess
import sys
from pathlib import Path

URL = os.environ.get("PACKWANDCS_URL", "https://tangled.org/omoso.tngl.sh/packwandcs")
REV = os.environ.get("PACKWANDCS_REV", "29845669ff46d12b0ecc321d19e815ccf2efb116")
RID = os.environ.get("PACKWANDCS_RID", "linux-x64")

OUT = Path("packwand-bin")
SRC = Path("packwandcs-src")


def run(*cmd: str | Path, cwd: Path | None = None) -> None:
    subprocess.run([str(c) for c in cmd], cwd=cwd, check=True)


def report_version() -> None:
    run(OUT / "packwand", "version")


def ensure_user_entry() -> bool:
    """Nixery images ship no /etc/passwd"""
    uid, gid = os.getuid(), os.getgid()
    name = "root" if uid == 0 else "ci"
    try:
        pwd.getpwuid(uid)
    except KeyError:
        home = os.environ.get("HOME", "/")
        if not append_line("/etc/passwd", f"{name}:x:{uid}:{gid}::{home}:/bin/sh"):
            return False
    try:
        grp.getgrgid(gid)
    except KeyError:
        if not append_line("/etc/group", f"{name}:x:{gid}:"):
            return False
    return True


def append_line(path: str, line: str) -> bool:
    try:
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "a") as f:
            f.write(line + "\n")
    except OSError as e:
        print(f"cannot add '{line}' to {path} (dotnet hangs without it): {e}", file=sys.stderr)
        return False
    return True


def main() -> int:
    if not ensure_user_entry():
        return 1

    rev_file = OUT / ".rev"
    if (OUT / "packwand").is_file() and rev_file.is_file() and rev_file.read_text().strip() == REV:
        print(f"using cached packwand at {REV}")
        report_version()
        return 0

    os.environ.update(
        DOTNET_NOLOGO="1",
        DOTNET_CLI_TELEMETRY_OPTOUT="1",
        NUGET_PACKAGES=str(Path.cwd() / ".nuget" / "packages"),
    )

    # Fetch the pinned rev into a plain directory (no `git clone`) so a
    # pre-restored cache never blocks it.
    SRC.mkdir(exist_ok=True)
    if not (SRC / ".git").exists():
        run("git", "init", "-q", cwd=SRC)
    run("git", "fetch", "-q", "--depth", "1", URL, REV, cwd=SRC)
    run("git", "checkout", "-q", "-f", "FETCH_HEAD", cwd=SRC)

    # global.json pins the SDK (rollForward: latestPatch); fail early and
    # clearly if the Nixery dotnet-sdk_10 is older than that.
    probe = subprocess.run(["dotnet", "--version"], cwd=SRC, capture_output=True, text=True)
    if probe.returncode != 0:
        sys.stderr.write(probe.stderr)
        print(
            f"dotnet SDK does not satisfy {SRC}/global.json; the nixpkgs dotnet-sdk_10 may be too old",
            file=sys.stderr,
        )
        return 1

    shutil.rmtree(OUT, ignore_errors=True)
    run(
        "dotnet",
        "publish",
        SRC / "src" / "Packwand.Cli",
        "-c",
        "Release",
        "-r",
        RID,
        "--self-contained",
        "-p:PublishSingleFile=true",
        "-p:EnableCompressionInSingleFile=true",
        "-p:DebugType=None",
        "-p:DebugSymbols=false",
        "-p:ContinuousIntegrationBuild=true",
        "-o",
        OUT,
    )
    if not os.access(OUT / "packwand", os.X_OK):
        print(f"build produced no executable at {OUT / 'packwand'}", file=sys.stderr)
        return 1
    rev_file.write_text(REV + "\n")
    report_version()
    return 0


if __name__ == "__main__":
    sys.exit(main())
