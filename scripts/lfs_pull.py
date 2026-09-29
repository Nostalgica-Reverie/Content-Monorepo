#!/usr/bin/env python3
"""Fetch Git LFS objects for a CI job"""

import argparse
import re
import subprocess
import sys

from ci_lib import PACK_CATEGORIES, git_output, run

PACK_DIR = re.compile(rf"^((?:{'|'.join(PACK_CATEGORIES)})/[^/]+)/")


def changed_packs(commits: int) -> list[str] | None:
    try:
        files = git_output("diff", "--name-only", f"HEAD~{commits}", "HEAD").splitlines()
    except subprocess.CalledProcessError:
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
        ("lfs.concurrenttransfers", "1"),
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
    return subprocess.run(cmd).returncode


if __name__ == "__main__":
    sys.exit(main())
