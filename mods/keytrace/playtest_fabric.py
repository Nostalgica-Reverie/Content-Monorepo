#!/usr/bin/env python3
import hashlib
import json
import re
import subprocess
import sys
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from playtest import PRISM, TIME_LIMIT_SECONDS, allowed_on_linux, prism_environment

CACHE = Path.home() / ".cache/keytrace-playtest"
LOADER = "0.20.1"
JAVA = {"1.16.5": 8, "1.19.2": 17}
VERSIONS = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
PROFILE = "https://meta.fabricmc.net/v2/versions/loader/{}/{}/profile/json"
ASSETS = "https://resources.download.minecraft.net"


def fetch(url):
    request = urllib.request.Request(url, headers={"User-Agent": "keytrace-playtest"})
    with urllib.request.urlopen(request, timeout=60) as response:
        return response.read()


def download(url, path, sha1=None):
    if not path.exists():
        content = fetch(url)
        if sha1 and hashlib.sha1(content).hexdigest() != sha1:
            raise ValueError(f"wrong checksum for {url}")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(content)
    return path


def libraries(game, profile):
    found = {}
    for lib in profile["libraries"]:
        group, artifact, version = lib["name"].split(":")
        path = f"{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}.jar"
        found[f"{group}:{artifact}"] = (lib["url"] + path, CACHE / "libraries" / path, lib.get("sha1"))
    for lib in filter(allowed_on_linux, game["libraries"]):
        files = lib["downloads"]
        natives = files.get("classifiers", {}).get(lib.get("natives", {}).get("linux"))
        group, artifact, _, *classifier = lib["name"].split(":")
        for key, file in ((":".join([group, artifact, *classifier]), files.get("artifact")), (lib["name"] + ":natives", natives)):
            if file:
                found.setdefault(key, (file["url"], CACHE / "libraries" / file["path"], file["sha1"]))
    return list(found.values())


def link_asset(digest):
    name = f"{digest[:2]}/{digest}"
    path = CACHE / "assets/objects" / name
    prism = PRISM / "assets/objects" / name
    if path.exists():
        return
    if prism.exists():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.symlink_to(prism)
    else:
        download(f"{ASSETS}/{name}", path, digest)


def install(version):
    listed = next(entry for entry in json.loads(fetch(VERSIONS))["versions"] if entry["id"] == version)
    game = json.loads(fetch(listed["url"]))
    client = game["downloads"]["client"]
    files = libraries(game, json.loads(fetch(PROFILE.format(version, LOADER))))
    files.append((client["url"], CACHE / f"minecraft-{version}.jar", client["sha1"]))
    index = game["assetIndex"]
    objects = json.loads(download(index["url"], CACHE / f"assets/indexes/{index['id']}.json", index["sha1"]).read_text())["objects"]
    with ThreadPoolExecutor(12) as pool:
        jars = list(pool.map(lambda file: download(*file), files))
        list(pool.map(link_asset, {entry["hash"] for entry in objects.values()}))
    return jars, index["id"]


def main():
    if len(sys.argv) < 4 or sys.argv[1] not in JAVA:
        sys.exit(f"usage: playtest_fabric.py <{'|'.join(JAVA)}> <tag> <game folder> [java arguments]")
    version, tag, game = sys.argv[1], sys.argv[2], Path(sys.argv[3]).resolve()
    mod = Path(__file__).resolve().parent / f"build/libs/keytrace-0.1+{version}.jar"
    if not mod.exists():
        sys.exit(f"build it first: ./gradlew -Pfabric={version} build")
    jars, assets = install(version)
    env, java = prism_environment(JAVA[version])
    log = game / f"{tag}.log"
    with log.open("wb") as out:
        subprocess.run([
            "timeout", str(TIME_LIMIT_SECONDS),
            "gamescope", "--backend", "headless", "-W", "1280", "-H", "720", "-w", "1280", "-h", "720", "--",
            java, "-Xmx3g", "-Dfabric.noGui=true", f"-Dfabric.addMods={mod}", f"-Dkeytrace.playtest={tag}", *sys.argv[4:],
            "-cp", ":".join(map(str, jars)), "net.fabricmc.loader.impl.launch.knot.KnotClient",
            "--username", "Tester", "--version", version, "--gameDir", ".", "--assetsDir", str(CACHE / "assets"),
            "--assetIndex", assets, "--accessToken", "0", "--width", "1280", "--height", "720",
        ], cwd=game, env=env, stdout=out, stderr=subprocess.STDOUT)
    finished = False
    for line in log.read_text(errors="replace").splitlines():
        if result := re.search("PLAYTEST .*", line):
            print(result[0])
            finished |= result[0] == "PLAYTEST finished"
        elif "Mixin apply" in line and "failed" in line or line.startswith("Caused by"):
            print(line)
    sys.exit(not finished)


if __name__ == "__main__":
    main()
