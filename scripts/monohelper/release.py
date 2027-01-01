import hashlib
import shutil
import tarfile
import time
from http.client import HTTPException
from pathlib import Path
from tempfile import TemporaryDirectory
from urllib.request import urlopen

from ci import env, run


def download(url, path):
    for attempt in range(4):
        try:
            with urlopen(url, timeout=120) as src, path.open("wb") as dst:
                shutil.copyfileobj(src, dst)
                if getattr(src, "length", None):
                    raise OSError("truncated download")
            return
        except (OSError, HTTPException):
            if attempt == 3:
                raise
            time.sleep(attempt + 1)


def install(out, binary, tag, digest, url, member, tree=False):
    stamp = tag + " " + digest
    rev = out / ".rev"
    if (out / binary).is_file() and rev.is_file() and rev.read_text().strip() == stamp:
        return out / binary
    out.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=out.parent) as tmp:
        archive = Path(tmp) / "archive"
        dest = Path(tmp) / "bin"
        dest.mkdir()
        download(url, archive)
        with archive.open("rb") as src:
            if hashlib.file_digest(src, "sha256").hexdigest() != digest:
                raise ValueError(f"{url}: sha256 mismatch")
        with tarfile.open(archive, "r:gz") as tar:
            for item in tar:
                path = Path(item.name)
                if path.is_absolute() or ".." in path.parts:
                    raise ValueError(item.name)
                if tree:
                    if len(path.parts) < 2:
                        continue
                    if not (item.isdir() or item.isfile() or item.issym()):
                        raise ValueError(item.name)
                    tar.extract(
                        item.replace(name=str(Path(*path.parts[1:]))),
                        dest,
                        filter="data",
                    )
                elif str(path) == member and item.isfile():
                    tar.extract(
                        item.replace(name=binary, mode=0o755), dest, filter="data"
                    )
                    break
        if tree:
            (dest / binary).symlink_to(member)
        if not (dest / binary).is_file():
            raise ValueError(f"missing {member}")
        (dest / ".rev").write_text(stamp + "\n")
        if out.exists():
            out.rename(Path(tmp) / "previous")
        dest.rename(out)
    return out / binary


def packwand(a):
    tag = env.get("PACKWAND_TAG") or "packwand-v27.1.1"
    ident = env.get("PACKWAND_TAG_ID") or "4e3e7b6258e291df813e45ff5888496acab7898d"
    digest = (
        env.get("PACKWAND_SHA256")
        or "d41f5086b905f8a570b9f7a6fe912ca354dbba66c3eca19eca3437257e8bb872"
    )
    binary = install(
        Path("packwand-bin"),
        "packwand",
        tag,
        digest,
        f"https://tangled.org/omoso.tngl.sh/packtools/tags/{ident}/download/packwand-cli-linux-x64.tar.gz",
        "bin/packwand",
        True,
    )
    run(binary, "version")


def portable(cache):
    name = "portablemc-5.0.6-linux-x86_64-gnu"
    return install(
        cache / "portablemc-cli",
        "portablemc",
        "v5.0.6",
        "9b55d0d75b4e5a30d697109869a301009c5927883d34746ce212605e8a61ecad",
        f"https://github.com/theorzr/portablemc/releases/download/v5.0.6/{name}.tar.gz",
        name + "/portablemc",
    )
