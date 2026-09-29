#!/usr/bin/env python3
"""Fetch Git LFS objects for a CI job"""

import argparse
import re
import subprocess
import sys
import time

from ci_lib import PACK_CATEGORIES, git_output, run

PULL_ATTEMPTS = 20
RETRY_PAUSE = 60

PACK_DIR = re.compile(rf"^((?:{'|'.join(PACK_CATEGORIES)})/[^/]+)/")


def changed_packs(commits: int) -> list[str] | None:
    """Packs touched by the last `commits` commits, limited to the clone's depth."""
    try:
        available = int(git_output("rev-list", "--count", "HEAD"))
        if available > 1:
            files = git_output("diff", "--name-only", f"HEAD~{min(commits, available - 1)}", "HEAD").splitlines()
        else:
            # Single-commit clone: HEAD is a root commit, so list what it contains
            files = git_output("diff-tree", "--root", "--no-commit-id", "--name-only", "-r", "HEAD").splitlines()
    except (subprocess.CalledProcessError, ValueError):
        return None
    return sorted({m.group(1) for f in files if (m := PACK_DIR.match(f))})


def main() -> int:
    parser = argparse.ArgumentParser()
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--changed", nargs="?", type=int, const=1, metavar="N")
    group.add_argument("--all", action="store_true")
    args = parser.parse_args()

    # The knot rejects the detached "HEAD" ref that shallow clones leave us on
    run("git", "checkout", "-B", "main")
    run("git", "lfs", "install", "--local")
    for key, value in (
        ("lfs.transfer.maxretries", "20"),
        ("lfs.transfer.maxretrydelay", "30"),
    ):
        run("git", "config", key, value)

    cmd = ["git", "lfs", "pull"]
    if args.changed is not None:
        packs = changed_packs(args.changed)
        if packs is None:
            print("could not compute changed packs; pulling everything", file=sys.stderr)
        elif not packs:
            print("no pack changes; nothing to pull")
            return 0
        else:
            print("pulling LFS objects for:", *packs, sep="\n  ")
            cmd += ["--include", ",".join(f"{p}/**" for p in packs)]
    # Objects already fetched are skipped, so each pass resumes where the last stopped
    for attempt in range(1, PULL_ATTEMPTS + 1):
        if subprocess.run(cmd).returncode == 0:
            return 0
        print(f"lfs pull incomplete (attempt {attempt}/{PULL_ATTEMPTS}); waiting {RETRY_PAUSE}s", file=sys.stderr)
        time.sleep(RETRY_PAUSE)
    return 1


if __name__ == "__main__":
    sys.exit(main())
