#!/usr/bin/env python3
"""Run full automation for every opted-in pack and push each version bump.

Serialized: each bump is pushed to main, which triggers `publish`.
"""

import json
import subprocess
import sys
from pathlib import Path

from ci_lib import PACK_CATEGORIES, packwand_bin, run
from commit_and_push import commit_and_push

REPORT = Path("automate-report.json")


def find_pack(pack_id: str) -> Path | None:
    for category in PACK_CATEGORIES:
        entry = Path(category) / pack_id
        if (entry / "manifest.json").is_file():
            return entry
    return None


def automate(entry: Path) -> dict | None:
    """Run automation for one pack; return its report, or None if none was written."""
    try:
        run(packwand_bin(), "automation", "run", entry, "--report", REPORT)
    except subprocess.CalledProcessError:
        print(f"automation failed for {entry}", file=sys.stderr)
    if not REPORT.is_file():
        return None
    try:
        report = json.loads(REPORT.read_text())
        print(json.dumps(report, indent=2))
        return report
    finally:
        REPORT.unlink(missing_ok=True)


def main() -> int:
    ids = run(packwand_bin(), "automation", "list-full-auto", capture=True).stdout.split()
    for pack_id in ids:
        entry = find_pack(pack_id)
        report = automate(entry) if entry else None
        if report and report.get("status") == "ready_to_publish":
            message = f"release({report['pack_id']}): automated -> {report['new_version']}"
            if commit_and_push(message, [str(entry)]) != 0:
                return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
