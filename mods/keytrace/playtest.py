#!/usr/bin/env python3
import json
import os
import re
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

PRISM = Path.home() / ".local/share/PrismLauncher"
COMPONENTS = ("net.minecraftforge/14.23.5.2864", "org.lwjgl/2.9.4-nightly-20150209", "net.minecraft/1.12.2")
TIME_LIMIT_SECONDS = 170


def library(name, classifier=None):
    group, artifact, version, *rest = name.split(":")
    suffix = "-".join([artifact, version, *(rest or ([classifier] if classifier else []))])
    return PRISM / "libraries" / group.replace(".", "/") / artifact / version / f"{suffix}.jar"


def allowed_on_linux(lib):
    allowed = "rules" not in lib
    for rule in lib.get("rules", []):
        if rule.get("os", {}).get("name", "linux").startswith("linux"):
            allowed = rule["action"] == "allow"
    return allowed


def collect(natives):
    jars = []
    for component in COMPONENTS:
        for lib in json.loads((PRISM / "meta" / f"{component}.json").read_text())["libraries"]:
            if not allowed_on_linux(lib):
                continue
            classifier = lib.get("natives", {}).get("linux")
            if classifier:
                with zipfile.ZipFile(library(lib["name"], classifier)) as jar:
                    for entry in jar.namelist():
                        if entry.endswith(".so") and "/" not in entry:
                            (natives / entry).write_bytes(jar.read(entry))
            if library(lib["name"]).exists() and library(lib["name"]) not in jars:
                jars.append(library(lib["name"]))
    return [*jars, PRISM / "libraries/com/mojang/minecraft/1.12.2/minecraft-1.12.2-client.jar"]


def prism_environment(java_version=8):
    env = dict(os.environ)
    wrapper = Path(shutil.which("prismlauncher") or "/dev/null").resolve().read_bytes().decode("latin-1")
    values = {}
    for name, value in re.findall(r"--(?:set|prefix) '(\w+)' (?:':' )?'([^']*)'", wrapper):
        values.setdefault(name, value)
    if "LD_LIBRARY_PATH" in values:
        env["LD_LIBRARY_PATH"] = values["LD_LIBRARY_PATH"]
        env["PATH"] += ":" + values.get("PATH", "")
    java = next((path for path in values.get("PRISMLAUNCHER_JAVA_PATHS", "").split(":") if f"jdk-{java_version}" in path), None)
    return env, env.get(f"JAVA{java_version}") or java or "java"


def main():
    tag, game = sys.argv[1], Path(sys.argv[2]).resolve()
    work = game / "playtest"
    natives, assets = work / "natives", work / "assets"
    natives.mkdir(parents=True, exist_ok=True)
    assets.mkdir(exist_ok=True)
    for name in ("indexes", "objects"):
        if not (assets / name).is_symlink():
            (assets / name).symlink_to(PRISM / "assets" / name)
    env, java = prism_environment()
    log = game / f"{tag}.log"
    with log.open("wb") as out:
        subprocess.run([
            "timeout", str(TIME_LIMIT_SECONDS),
            "gamescope", "--backend", "headless", "-W", "1280", "-H", "720", "-w", "1280", "-h", "720", "--",
            java, "-Xmx3g", f"-Dkeytrace.playtest={tag}", *sys.argv[3:], f"-Djava.library.path={natives}",
            "-cp", ":".join(map(str, collect(natives))), "net.minecraft.launchwrapper.Launch",
            "--username", "Tester", "--version", "1.12.2", "--gameDir", ".", "--assetsDir", str(assets),
            "--assetIndex", "1.12", "--uuid", "0" * 31 + "1", "--accessToken", "0", "--userProperties", "{}",
            "--userType", "legacy", "--versionType", "release", "--width", "1280", "--height", "720",
            "--tweakClass", "net.minecraftforge.fml.common.launcher.FMLTweaker",
        ], cwd=game, env=env, stdout=out, stderr=subprocess.STDOUT)
    for line in log.read_text(errors="replace").splitlines():
        if result := re.search("(PLAYTEST|BENCHMARK) .*", line):
            print(result[0])
        elif "Crash report saved" in line or line.startswith("Caused by"):
            print(line)


if __name__ == "__main__":
    main()
