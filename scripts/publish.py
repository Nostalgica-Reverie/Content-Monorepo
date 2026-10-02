#!/usr/bin/env python3
"""Publish every planned pack/mod variant, one at a time.

Needs the repository secrets MR (Modrinth) and CF (CurseForge). Entries are
published sequentially, spaced apart, so publish timestamps keep display order.
"""

import json
import os
import subprocess
import sys
import time
from pathlib import Path

from ci_lib import packwand_bin, require_env, run

PUBLISH_SPACING_SECONDS = 3
RELEASE_NOTES = Path("release-notes.md")


def configure_env() -> None:
    # secrets brah
    os.environ["GITHUB_SHA"] = run("git", "rev-parse", "HEAD", capture=True).stdout.strip()
    os.environ["MODRINTH_TOKEN"] = require_env("MR", "the MR secret is required")
    # CF is an upload token, not an API key; leave CURSEFORGE_API_KEY unset so Packwand
    # reads with its built-in key, or every CurseForge lookup gets a bare 403
    os.environ["CURSEFORGE_TOKEN"] = require_env("CF", "the CF secret is required")


def publish_entry(manifest: str, variant: str | None) -> None:
    pw = packwand_bin()
    target = [manifest, *([variant] if variant else [])]
    run(pw, "preflight", Path(manifest).parent)
    run(pw, "json", "minify", Path(manifest).parent)
    run(pw, "changelog", "generate", manifest, RELEASE_NOTES)
    run(pw, "publish", "build", *target)
    run(pw, "publish", "upload", "--live", "--changelog-file", RELEASE_NOTES, *target)
    run(pw, "publish", "verify", *target)


def main() -> int:
    configure_env()
    pw = packwand_bin()
    run(pw, "batch", "refresh")
    plan = json.loads(run(pw, "publish", "plan", "--no-validate", capture=True).stdout)

    failed = False
    for order, entry in enumerate(plan):
        manifest, variant = entry["manifest"], entry.get("variant") or None
        label = f"{manifest} ({variant})" if variant else manifest
        if order:
            time.sleep(PUBLISH_SPACING_SECONDS)
        try:
            publish_entry(manifest, variant)
        except subprocess.CalledProcessError:
            print(f"publish failed for {label}", file=sys.stderr)
            failed = True
        else:
            print(f"published {label}")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
