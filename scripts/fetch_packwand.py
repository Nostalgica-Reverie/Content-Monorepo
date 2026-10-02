#!/usr/bin/env python3
"""Fetch the Packwand CLI (the Zig port, omoso.tngl.sh/packwandzig) from a release, for Tangled workflows.

Result: packwand-bin/packwand

The release archive is the static x86_64-linux-musl build that packwandzig's
`zig build release` produces, so it does not depend on the Nixery image's libc
or loader path. packwand-bin is a Tangled `cache` path; a cached binary from
the same tag and digest is reused.
"""

import hashlib
import os
import shutil
import subprocess
import sys
import tarfile
import tempfile
from pathlib import Path

TAG = os.environ.get("PACKWAND_TAG", "v26.10.2")
# Download path segment Tangled gives the tag's artifacts (the tag object's id,
# the first line of `git ls-remote --tags <repo> <tag>`).
TAG_ID = os.environ.get("PACKWAND_TAG_ID", "75999dfea7406e031a84fedd1e7435cd5d39fcef")
# Pinned here rather than read from the release's .sha256, which sits beside
# the archive and would change along with it.
SHA256 = os.environ.get("PACKWAND_SHA256", "f9b3a48891cec2d108194175a5940e2afe12da94a0e8ee5be9f69cf9fd55b60f")
ARCHIVE = "packwand-cli-linux-musl-x64.tar.gz"
URL = f"https://tangled.org/omoso.tngl.sh/packwandzig/tags/{TAG_ID}/download/{ARCHIVE}"

OUT = Path("packwand-bin")
BINARY = "packwand"


def report_version() -> None:
    subprocess.run([OUT / BINARY, "version"], check=True)


def main() -> int:
    stamp = f"{TAG} {SHA256}"
    rev_file = OUT / ".rev"
    if (OUT / BINARY).is_file() and rev_file.is_file() and rev_file.read_text().strip() == stamp:
        print(f"using cached {BINARY} at {TAG}")
        report_version()
        return 0

    with tempfile.TemporaryDirectory() as tmp:
        archive = Path(tmp) / ARCHIVE
        subprocess.run(["curl", "-fsSL", "--retry", "3", "-o", str(archive), URL], check=True)
        digest = hashlib.sha256(archive.read_bytes()).hexdigest()
        if digest != SHA256:
            print(f"{ARCHIVE} has sha256 {digest}, expected {SHA256}", file=sys.stderr)
            return 1
        with tarfile.open(archive) as tar:
            tar.extract(BINARY, tmp, filter="data")
        # Also drops a packeater-sidecar from an older cache; fetch_packeater.py reinstalls it.
        shutil.rmtree(OUT, ignore_errors=True)
        OUT.mkdir()
        shutil.copy2(Path(tmp) / BINARY, OUT / BINARY)

    (OUT / BINARY).chmod(0o755)
    rev_file.write_text(stamp + "\n")
    report_version()
    return 0


if __name__ == "__main__":
    sys.exit(main())
