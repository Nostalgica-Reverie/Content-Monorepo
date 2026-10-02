#!/usr/bin/env python3
"""Fetch packeater-sidecar from a Packeater release"""

import hashlib
import os
import shutil
import subprocess
import sys
import tarfile
import tempfile
from pathlib import Path

TAG = os.environ.get("PACKEATER_TAG", "v26.2.1")
# Download path segment Tangled gives the tag's artifacts (the tag object's id).
TAG_ID = os.environ.get("PACKEATER_TAG_ID", "62e10aa1a14e85c06497b4ad178b518ff9727745")
# Pinned here rather than read from the release's .sha256, which sits beside
# the archive and would change along with it.
SHA256 = os.environ.get("PACKEATER_SHA256", "81e84e3a1b5c4f2e5dc7a15a9b241b13f71a884e2b9c26a2f850ed7867d0648d")
ARCHIVE = f"packeater-{TAG}-linux-x64.tar.gz"
URL = f"https://tangled.org/omoso.tngl.sh/packeater/tags/{TAG_ID}/download/{ARCHIVE}"

OUT = Path("packeater-bin")
PACKWAND_DIR = Path("packwand-bin")
BINARY = "packeater-sidecar"


def install() -> int:
    """Put the sidecar next to packwand, where Packwand discovers it."""
    if not PACKWAND_DIR.is_dir():
        print(f"{PACKWAND_DIR} does not exist; run fetch_packwand.py first", file=sys.stderr)
        return 1
    shutil.copy2(OUT / BINARY, PACKWAND_DIR / BINARY)
    print(f"installed {PACKWAND_DIR / BINARY} ({TAG})")
    return 0


def main() -> int:
    stamp = f"{TAG} {SHA256}"
    rev_file = OUT / ".rev"
    if (OUT / BINARY).is_file() and rev_file.is_file() and rev_file.read_text().strip() == stamp:
        print(f"using cached {BINARY} at {TAG}")
        return install()

    with tempfile.TemporaryDirectory() as tmp:
        archive = Path(tmp) / ARCHIVE
        subprocess.run(["curl", "-fsSL", "--retry", "3", "-o", str(archive), URL], check=True)
        digest = hashlib.sha256(archive.read_bytes()).hexdigest()
        if digest != SHA256:
            print(f"{ARCHIVE} has sha256 {digest}, expected {SHA256}", file=sys.stderr)
            return 1
        with tarfile.open(archive) as tar:
            tar.extract(BINARY, tmp, filter="data")
        shutil.rmtree(OUT, ignore_errors=True)
        OUT.mkdir()
        shutil.copy2(Path(tmp) / BINARY, OUT / BINARY)

    (OUT / BINARY).chmod(0o755)
    rev_file.write_text(stamp + "\n")
    return install()


if __name__ == "__main__":
    sys.exit(main())
