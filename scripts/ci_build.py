#!/usr/bin/env python3
"""Validation and build steps for the `build` workflow.

    ci_build.py lint       syntax-lint changed files
    ci_build.py validate   preflight the pack manifests touched by HEAD
    ci_build.py build      minify JSON and build every pack
"""

import argparse
import os
import re
import subprocess
import sys

from ci_lib import PACK_CATEGORIES, git_output, packwand_bin, run, succeeds

PACK_DIR = re.compile(rf"^((?:{'|'.join(PACK_CATEGORIES)})/[^/]+)/")


def changed_packs() -> list[str]:
    """Pack directories touched by the HEAD commit."""
    try:
        files = git_output("diff-tree", "--no-commit-id", "--name-only", "-r", "HEAD").splitlines()
    except subprocess.CalledProcessError:
        return []
    return sorted({m.group(1) for f in files if (m := PACK_DIR.match(f))})


def lint() -> int:
    run(packwand_bin(), "lint")
    return 0


def validate() -> int:
    packs = changed_packs()
    if not packs:
        print("no pack manifests to validate.")
        return 0
    # Preflight every pack so one failure doesn't hide the others.
    results = [succeeds(packwand_bin(), "preflight", pack) for pack in packs]
    return 0 if all(results) else 1


def build() -> int:
    os.environ["GITHUB_SHA"] = git_output("rev-parse", "HEAD")
    os.environ.setdefault("CURSEFORGE_API_KEY", "")
    run(packwand_bin(), "json", "minify", *PACK_CATEGORIES)
    run(packwand_bin(), "build", git_output("rev-parse", "--short", "HEAD"))
    return 0


COMMANDS = {"lint": lint, "validate": validate, "build": build}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("command", choices=COMMANDS)
    return COMMANDS[parser.parse_args().command]()


if __name__ == "__main__":
    sys.exit(main())
