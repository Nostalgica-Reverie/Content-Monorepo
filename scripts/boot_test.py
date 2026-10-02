#!/usr/bin/env python3
"""Boot-test built modpacks with a dedicated-server smoke test, then the real client under Xvfb."""

import argparse
import hashlib
import json
import os
import platform
import re
import shutil
import signal
import socket
import subprocess
import sys
import threading
import time
import uuid
import zipfile
from collections import deque
from collections.abc import Iterator
from concurrent.futures import ThreadPoolExecutor
from contextlib import contextmanager
from dataclasses import dataclass
from pathlib import Path
from urllib.request import Request, urlopen

from ci_lib import BUILD_TARGETS

ROOT = Path(".boot-test").resolve()
CACHE = ROOT / "cache"
WORK = ROOT / "work"

VERSION_MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
ASSETS = "https://resources.download.minecraft.net"
MOJANG_LIBRARIES = "https://libraries.minecraft.net/"
FABRIC_META = "https://meta.fabricmc.net/v2"
USER_AGENT = "Reverie-Projects-monorepo-boot-test/1 (tangled.org/omoso.tngl.sh)"

PLAYER = "BootTest"
WORLD = "boot-test"
DOWNLOAD_THREADS = 16
PRUNE_DAYS = 30
LOG_TAIL = 150

OS_NAME = "linux"
ARCH = {"amd64": "x86_64", "aarch64": "arm64"}.get(platform.machine().lower(), platform.machine().lower())

CRASH = re.compile(r"---- Minecraft Crash Report ----|Caught error loading resourcepacks")
SERVER_READY = re.compile(r"\]: Done \(\d")
CLIENT_JOINED = re.compile(rf"\]: {PLAYER} joined the game")
# The last step of the first resource reload; the title screen follows.
CLIENT_LOADED = re.compile(r"\]: Sound engine started")

# Where software GL/Vulkan and the X client libraries LWJGL dlopen may live: NixOS, Nixery's
# symlinked root, then FHS distros.
LIBRARY_DIRS = ("/run/opengl-driver/lib", "/lib", "/usr/lib64", "/usr/lib/x86_64-linux-gnu", "/usr/lib")


@dataclass
class Result:
    pack: str
    stage: str
    status: str  # pass | fail | skip
    detail: str
    seconds: float = 0.0


# --- downloads ------------------------------------------------------------------------------


def http_get(url: str) -> bytes:
    for attempt in range(1, 4):
        try:
            with urlopen(Request(url, headers={"User-Agent": USER_AGENT}), timeout=120) as response:
                return response.read()
        except OSError as e:
            if attempt == 3:
                raise RuntimeError(f"GET {url} failed: {e}") from e
            time.sleep(5 * attempt)
    raise AssertionError


def fetch_json(url: str) -> dict:
    return json.loads(http_get(url))


def digest(path: Path, algorithm: str) -> str:
    h = hashlib.new(algorithm)
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def matches(path: Path, sha1: str | None, sha512: str | None) -> bool:
    return (not sha1 or digest(path, "sha1") == sha1) and (not sha512 or digest(path, "sha512") == sha512)


def fetch(urls: str | list[str], dest: Path, sha1: str | None = None, sha512: str | None = None) -> Path:
    """Download into the cache unless a verified copy is already there. Every use refreshes the
    file's mtime, which is what pruning goes by."""
    if dest.is_file() and matches(dest, sha1, sha512):
        os.utime(dest)
        return dest
    dest.parent.mkdir(parents=True, exist_ok=True)
    part = dest.with_name(f"{dest.name}.{os.getpid()}-{threading.get_ident()}.part")
    errors = []
    for url in [urls] if isinstance(urls, str) else urls:
        try:
            part.write_bytes(http_get(url))
            if not matches(part, sha1, sha512):
                raise RuntimeError(f"{url}: hash mismatch")
            os.replace(part, dest)
            return dest
        except RuntimeError as e:
            errors.append(str(e))
        finally:
            part.unlink(missing_ok=True)
    raise RuntimeError("; ".join(errors) or f"no download URL for {dest.name}")


def fetch_all(jobs: list[dict]) -> None:
    with ThreadPoolExecutor(DOWNLOAD_THREADS) as pool:
        for future in [pool.submit(fetch, **job) for job in jobs]:
            future.result()


def prune_cache() -> None:
    """Drop cache files no run has used for PRUNE_DAYS, so the CI cache doesn't grow forever."""
    cutoff = time.time() - PRUNE_DAYS * 86400
    freed = 0
    for path in CACHE.rglob("*"):
        if path.is_file() and not path.is_symlink() and path.stat().st_mtime < cutoff:
            freed += path.stat().st_size
            path.unlink()
    if freed:
        print(f"pruned {freed / 2**20:.0f} MiB of cache unused for {PRUNE_DAYS} days")


# --- Mojang/Fabric metadata -----------------------------------------------------------------


def allowed(rules: list[dict] | None, features: dict[str, bool]) -> bool:
    if not rules:
        return True
    result = False
    for rule in rules:
        system = rule.get("os", {})
        if (
            system.get("name", OS_NAME) == OS_NAME
            and system.get("arch", ARCH) == ARCH
            and all(features.get(k, False) == v for k, v in rule.get("features", {}).items())
        ):
            result = rule["action"] == "allow"
    return result


def maven_path(name: str) -> str:
    group, artifact, version, *classifier = name.split(":")
    suffix = f"-{classifier[0]}" if classifier else ""
    return f"{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}{suffix}.jar"


def vanilla_version(mc: str) -> dict:
    entry = next((v for v in fetch_json(VERSION_MANIFEST)["versions"] if v["id"] == mc), None)
    if entry is None:
        raise RuntimeError(f"Minecraft {mc} is not in Mojang's version manifest")
    return json.loads(fetch(entry["url"], CACHE / "versions" / mc / f"{mc}.json", sha1=entry["sha1"]).read_text())


def libraries(profiles: list[dict]) -> list[dict]:
    """Classpath entries of a loader profile and the version it inherits, child first; a
    library the child also names (same group, artifact and classifier) comes from the child."""
    seen, jobs = set(), []
    for profile in profiles:
        for lib in profile["libraries"]:
            if not allowed(lib.get("rules"), {}):
                continue
            group, artifact, _version, *classifier = lib["name"].split(":")
            key = (group, artifact, *classifier)
            if key in seen:
                continue
            seen.add(key)
            if "downloads" in lib:
                info = lib["downloads"].get("artifact")
                if not info:
                    continue  # a pre-1.19 natives-only entry
                path, url, sha1 = info["path"], info["url"], info.get("sha1")
            else:
                path = maven_path(lib["name"])
                url, sha1 = lib.get("url", MOJANG_LIBRARIES).rstrip("/") + "/" + path, lib.get("sha1")
            jobs.append({"urls": url, "dest": CACHE / "libraries" / path, "sha1": sha1})
    return jobs


def expand(arguments: list, features: dict[str, bool], variables: dict[str, str]) -> list[str]:
    out = []
    for arg in arguments:
        if isinstance(arg, str):
            out.append(arg)
        elif allowed(arg.get("rules"), features):
            out += arg["value"] if isinstance(arg["value"], list) else [arg["value"]]
    return [re.sub(r"\$\{(\w+)\}", lambda m: variables.get(m[1], m[0]), a) for a in out]


# --- Java and the display -------------------------------------------------------------------


def java_major(java: str) -> int:
    out = subprocess.run([java, "-version"], capture_output=True, text=True).stderr
    m = re.search(r'version "(\d+)(?:\.(\d+))?', out)
    if not m:
        return 0
    return int(m[2] or 0) if m[1] == "1" else int(m[1])


def find_java(major: int) -> str:
    """JAVA_HOME_<major>, then JAVA_HOME, then PATH, then installed JDKs; the first that is new enough.

    The installed-JDK fallback is for the nixery CI image, where JAVA_HOME is unset and `java` is
    not on PATH (nixpkgs' openjdk ships `bin` as a symlink to `lib/openjdk/bin`).
    """
    homes = [os.environ.get(f"JAVA_HOME_{major}"), os.environ.get("JAVA_HOME")]
    javas = [str(Path(home) / "bin" / "java") for home in homes if home] + [shutil.which("java") or ""]
    installed = [*Path("/nix/store").glob("*-openjdk-*/bin/java"), *Path("/usr/lib/jvm").glob("*/bin/java")]
    javas += [str(java) for java in installed]
    tried = []
    for java in dict.fromkeys(filter(None, javas)):
        if os.access(java, os.X_OK):
            found = java_major(java)
            if found >= major:
                return java
            tried.append(f"{java} (Java {found})")
    detail = f"; tried {', '.join(tried)}" if tried else ""
    raise RuntimeError(f"no Java {major}+ found (set JAVA_HOME_{major} or put it on PATH){detail}")


@contextmanager
def virtual_display(log: Path) -> Iterator[str]:
    xvfb = shutil.which("Xvfb")
    if not xvfb:
        if display := os.environ.get("DISPLAY"):
            print(f"Xvfb is not on PATH; using DISPLAY={display}")
            yield display
            return
        raise RuntimeError("Xvfb is not on PATH and no DISPLAY is set")
    read, write = os.pipe()
    with open(log, "w") as out:
        proc = subprocess.Popen(
            [xvfb, "-displayfd", str(write), "-screen", "0", "1280x720x24", "-nolisten", "tcp", "+extension", "GLX"],
            pass_fds=(write,),
            stdout=out,
            stderr=subprocess.STDOUT,
        )
    os.close(write)
    with os.fdopen(read) as f:
        number = f.readline().strip()  # Xvfb writes the display number once it accepts clients
    if not number:
        proc.wait()
        raise RuntimeError(f"Xvfb failed to start:\n{log.read_text()}")
    try:
        yield f":{number}"
    finally:
        proc.terminate()
        proc.wait(10)


def headless_env(display: str) -> dict[str, str]:
    """Force Mesa's software renderers and point the loader at them, and give OpenAL its null
    device so the sound engine (and sound mods) start without audio hardware.
    BOOT_TEST_LIBRARY_PATH adds library directories for hosts where they aren't in a standard place."""
    env = dict(
        os.environ,
        DISPLAY=display,
        LIBGL_ALWAYS_SOFTWARE="1",
        GALLIUM_DRIVER="llvmpipe",
        __GLX_VENDOR_LIBRARY_NAME="mesa",
        ALSOFT_DRIVERS="null",
    )
    extra = [d for d in os.environ.get("BOOT_TEST_LIBRARY_PATH", "").split(":") if d]
    dirs = extra + [d for d in LIBRARY_DIRS if Path(d, "libGL.so.1").exists()]
    env["LD_LIBRARY_PATH"] = ":".join(dict.fromkeys(dirs + [d for d in env.get("LD_LIBRARY_PATH", "").split(":") if d]))
    for d in map(Path, dirs):
        if (d / "dri").is_dir():
            env.setdefault("LIBGL_DRIVERS_PATH", str(d / "dri"))
        if icds := sorted((d.parent / "share" / "vulkan" / "icd.d").glob("lvp_icd*.json")):
            env.setdefault("VK_DRIVER_FILES", ":".join(map(str, icds)))
            env.setdefault("VK_ICD_FILENAMES", env["VK_DRIVER_FILES"])
    return env


# --- running a game -------------------------------------------------------------------------


class Game:
    """A game process whose output goes to a log file while patterns are watched for."""

    def __init__(self, cmd: list[str], cwd: Path, log: Path, patterns: dict[str, re.Pattern], **kwargs):
        self.patterns = {**patterns, "crash": CRASH}
        self.seen: dict[str, str] = {}
        self.tail: deque[str] = deque(maxlen=LOG_TAIL)
        self.log = log
        self.proc = subprocess.Popen(
            cmd,
            cwd=cwd,
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            text=True,
            errors="replace",
            start_new_session=True,
            **kwargs,
        )
        self.reader = threading.Thread(target=self._read, daemon=True)
        self.reader.start()

    def _read(self) -> None:
        assert self.proc.stdout
        with open(self.log, "w") as log:
            for line in self.proc.stdout:
                log.write(line)
                self.tail.append(line)
                for name, pattern in self.patterns.items():
                    if name not in self.seen and pattern.search(line):
                        self.seen[name] = line.strip()

    def problem(self) -> str | None:
        """Why the game is down, if it is."""
        if "crash" not in self.seen and self.proc.poll() is not None:
            self.reader.join(5)  # the crash banner may still be in the pipe
        if "crash" in self.seen:
            return f"crashed: {self.seen['crash']}"
        if self.proc.poll() is not None:
            return f"exited ({self.proc.returncode})"
        return None

    def wait_for(self, name: str, timeout: float) -> str | None:
        """None once `name` is logged, else why it never will be."""
        deadline = time.monotonic() + timeout
        while name not in self.seen:
            if problem := self.problem():
                return problem
            if time.monotonic() > deadline:
                return f"timed out after {timeout:.0f}s"
            time.sleep(1)
        return None

    def survive(self, seconds: float) -> str | None:
        """None if the game is still up, without a crash, after `seconds`."""
        deadline = time.monotonic() + seconds
        while time.monotonic() < deadline:
            if problem := self.problem():
                return problem
            time.sleep(1)
        return self.problem()

    def kill(self) -> None:
        if self.proc.poll() is None:
            os.killpg(self.proc.pid, signal.SIGTERM)
            try:
                self.proc.wait(20)
            except subprocess.TimeoutExpired:
                os.killpg(self.proc.pid, signal.SIGKILL)
                self.proc.wait()
        self.reader.join(5)


def report_failure(game: Game, instance: Path) -> None:
    print(f"--- last {LOG_TAIL} log lines ({game.log}) ---")
    sys.stdout.writelines(game.tail)
    for report in sorted((instance / "crash-reports").glob("*.txt")):
        print(f"--- {report.name} ---")
        print(report.read_text(errors="replace"))


def crash_reports(instance: Path) -> list[str]:
    return sorted(p.name for p in (instance / "crash-reports").glob("*.txt"))


# --- instances ------------------------------------------------------------------------------


def install_pack(archive: zipfile.ZipFile, index: dict, side: str, instance: Path) -> None:
    """The mrpack's files for one side, hard-linked out of the mod cache, then its overrides."""
    files = [f for f in index["files"] if f.get("env", {}).get(side, "required") != "unsupported"]
    jobs = []
    for f in files:
        sha512 = f["hashes"]["sha512"]
        jobs.append({"urls": f["downloads"], "dest": CACHE / "mods" / sha512[:2] / sha512, "sha512": sha512})
    fetch_all(jobs)
    for f, job in zip(files, jobs, strict=True):
        target = safe_join(instance, f["path"])
        target.parent.mkdir(parents=True, exist_ok=True)
        if target.exists():
            # Launchers let a later entry win; say so, since it's usually a packaging slip.
            print(f"warning: modrinth.index.json lists {f['path']} more than once", file=sys.stderr)
            target.unlink()
        try:
            os.link(job["dest"], target)
        except OSError:
            shutil.copyfile(job["dest"], target)
    for prefix in ("overrides/", f"{side}-overrides/"):
        for member in archive.infolist():
            if member.filename.startswith(prefix) and not member.is_dir():
                target = safe_join(instance, member.filename[len(prefix) :])
                target.parent.mkdir(parents=True, exist_ok=True)
                with archive.open(member) as src, open(target, "wb") as dst:
                    shutil.copyfileobj(src, dst)


def safe_join(root: Path, relative: str) -> Path:
    target = (root / relative).resolve()
    if not target.is_relative_to(root):
        raise RuntimeError(f"mrpack path escapes the instance: {relative}")
    return target


def link_cache(instance: Path, name: str, cached: Path) -> None:
    cached.mkdir(parents=True, exist_ok=True)
    (instance / name).symlink_to(cached, target_is_directory=True)


def set_properties(path: Path, values: dict[str, str]) -> None:
    """Set keys in a .properties file, keeping whatever else the pack put there."""
    lines = path.read_text().splitlines() if path.exists() else []
    pending = dict(values)
    for i, line in enumerate(lines):
        key = line.split("=", 1)[0].strip()
        if key in pending:
            lines[i] = f"{key}={pending.pop(key)}"
    path.write_text("\n".join(lines + [f"{k}={v}" for k, v in pending.items()]) + "\n")


def set_options(path: Path) -> None:
    """Skip first-launch prompts and keep the render load modest, over the pack's own options."""
    wanted = {
        "onboardAccessibility": "false",
        "tutorialStep": "none",
        "joinedFirstServer": "true",
        "skipMultiplayerWarning": "true",
        "pauseOnLostFocus": "false",
        "narrator": "0",
        "renderDistance": "6",
        "simulationDistance": "5",
    }
    lines = path.read_text().splitlines() if path.exists() else []
    keep = [line for line in lines if line.split(":", 1)[0] not in wanted]
    path.write_text("\n".join(keep + [f"{k}:{v}" for k, v in wanted.items()]) + "\n")


def free_port() -> int:
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


# --- the two tests --------------------------------------------------------------------------


def test_server(pack: str, archive: zipfile.ZipFile, index: dict, version: dict, args) -> tuple[Result, Path | None]:
    mc, loader = version["id"], index["dependencies"]["fabric-loader"]
    instance = WORK / pack / "server"
    instance.mkdir(parents=True)
    install_pack(archive, index, "server", instance)

    server = version["downloads"]["server"]
    server_jar = fetch(server["url"], CACHE / "versions" / mc / f"{mc}-server.jar", sha1=server["sha1"])
    installer = next(i["version"] for i in fetch_json(f"{FABRIC_META}/versions/installer") if i["stable"])
    launcher = fetch(
        f"{FABRIC_META}/versions/loader/{mc}/{loader}/{installer}/server/jar",
        CACHE / "fabric" / f"fabric-server-{mc}-{loader}-{installer}.jar",
    )
    # Everything the launcher and the vanilla bundler unpack lands in cached directories.
    link_cache(instance, "libraries", CACHE / "libraries")
    link_cache(instance, "versions", CACHE / "server-versions")
    link_cache(instance, ".fabric", CACHE / "fabric-data" / "server")
    set_properties(instance / "fabric-server-launcher.properties", {"serverJar": str(server_jar)})
    (instance / "eula.txt").write_text("eula=true\n")
    set_properties(
        instance / "server.properties",
        {
            "online-mode": "false",
            "server-ip": "127.0.0.1",
            "server-port": str(free_port()),
            "level-name": "world",
            "view-distance": "4",
            "simulation-distance": "4",
            "max-tick-time": "-1",
            "enable-rcon": "false",
            "enable-query": "false",
        },
    )

    java = find_java(version["javaVersion"]["majorVersion"])
    cmd = [java, f"-Xmx{args.server_memory}", "-Djava.awt.headless=true", "-jar", str(launcher), "nogui"]
    started = time.monotonic()
    game = Game(cmd, instance, WORK / pack / "server.log", {"ready": SERVER_READY}, stdin=subprocess.PIPE)
    try:
        if problem := game.wait_for("ready", args.server_timeout):
            report_failure(game, instance)
            return Result(pack, "server", "fail", problem, time.monotonic() - started), None
        boot = time.monotonic() - started
        assert game.proc.stdin
        game.proc.stdin.write("stop\n")
        game.proc.stdin.flush()
        try:
            game.proc.wait(120)
        except subprocess.TimeoutExpired:
            report_failure(game, instance)
            return Result(pack, "server", "fail", "did not stop within 120s", boot), None
        game.reader.join(5)
        if reports := crash_reports(instance):
            report_failure(game, instance)
            return Result(pack, "server", "fail", f"crash report on shutdown: {reports[0]}", boot), None
        world = instance / "world"
        return Result(pack, "server", "pass", f"ready in {boot:.0f}s", boot), world if world.is_dir() else None
    finally:
        game.kill()


def test_client(pack: str, archive: zipfile.ZipFile, index: dict, version: dict, world: Path | None, args) -> Result:
    mc, loader = version["id"], index["dependencies"]["fabric-loader"]
    instance = WORK / pack / "client"
    instance.mkdir(parents=True)
    install_pack(archive, index, "client", instance)
    set_options(instance / "options.txt")
    link_cache(instance, ".fabric", CACHE / "fabric-data" / "client")
    if world:
        shutil.copytree(world, instance / "saves" / WORLD)

    fabric = fetch_json(f"{FABRIC_META}/versions/loader/{mc}/{loader}/profile/json")
    libs = libraries([fabric, version])
    client = version["downloads"]["client"]
    jobs = libs + [{"urls": client["url"], "dest": CACHE / "versions" / mc / f"{mc}.jar", "sha1": client["sha1"]}]
    asset_index = version["assetIndex"]
    index_file = fetch(
        asset_index["url"], CACHE / "assets" / "indexes" / f"{asset_index['id']}.json", asset_index["sha1"]
    )
    for obj in json.loads(index_file.read_text())["objects"].values():
        h = obj["hash"]
        jobs.append({"urls": f"{ASSETS}/{h[:2]}/{h}", "dest": CACHE / "assets" / "objects" / h[:2] / h, "sha1": h})
    fetch_all(jobs)

    natives = instance / "natives"
    natives.mkdir()
    variables = {
        "auth_player_name": PLAYER,
        "auth_uuid": uuid.UUID(bytes=hashlib.md5(f"OfflinePlayer:{PLAYER}".encode()).digest(), version=3).hex,
        "auth_access_token": "0",
        "auth_xuid": "0",
        "clientid": "0",
        "user_type": "msa",
        "user_properties": "{}",
        "version_name": fabric["id"],
        "version_type": "release",
        "game_directory": str(instance),
        "assets_root": str(CACHE / "assets"),
        "assets_index_name": asset_index["id"],
        "natives_directory": str(natives),
        "launcher_name": "boot-test",
        "launcher_version": "1",
        "classpath": os.pathsep.join(str(job["dest"]) for job in jobs[: len(libs) + 1]),
        "classpath_separator": os.pathsep,
        "library_directory": str(CACHE / "libraries"),
        "quickPlaySingleplayer": WORLD,
    }
    features = {"is_quick_play_singleplayer": world is not None}
    profiles = (version, fabric)
    jvm = [a for p in profiles for a in expand(p.get("arguments", {}).get("jvm", []), features, variables)]
    game_args = [a for p in profiles for a in expand(p.get("arguments", {}).get("game", []), features, variables)]
    java = find_java(version["javaVersion"]["majorVersion"])
    # Headless AWT keeps a loader or mod error dialog from waiting forever for a click.
    cmd = [java, f"-Xmx{args.client_memory}", "-Djava.awt.headless=true", *jvm, fabric["mainClass"], *game_args]

    milestone = "joined" if world else "loaded"
    with virtual_display(WORK / pack / "xvfb.log") as display:
        started = time.monotonic()
        game = Game(
            cmd,
            instance,
            WORK / pack / "client.log",
            {"joined": CLIENT_JOINED, "loaded": CLIENT_LOADED},
            env=headless_env(display),
            stdin=subprocess.DEVNULL,
        )
        try:
            problem = game.wait_for(milestone, args.client_timeout)
            boot = time.monotonic() - started
            if not problem:
                problem = game.survive(args.settle)
            if not problem and (reports := crash_reports(instance)):
                problem = f"crash report written: {reports[0]}"
            if problem:
                report_failure(game, instance)
                return Result(pack, "client", "fail", problem, boot)
            where = "joined the world" if world else "reached the title screen"
            return Result(pack, "client", "pass", f"{where} in {boot:.0f}s, stable for {args.settle}s", boot)
        finally:
            game.kill()


def test_pack(mrpack: Path, args) -> list[Result]:
    pack = mrpack.stem
    with zipfile.ZipFile(mrpack) as archive:
        index = json.loads(archive.read("modrinth.index.json"))
        deps = index["dependencies"]
        loaders = sorted(set(deps) - {"minecraft"})
        if "fabric-loader" not in deps:
            return [Result(pack, "-", "skip", f"loader {', '.join(loaders) or 'none'} is not supported yet")]
        print(f"\n=== {pack}: Minecraft {deps['minecraft']}, Fabric Loader {deps['fabric-loader']}", flush=True)
        shutil.rmtree(WORK / pack, ignore_errors=True)
        version = vanilla_version(deps["minecraft"])
        results, world = [], None
        for stage, enabled in (("server", args.server), ("client", args.client)):
            if not enabled:
                continue
            print(f"--- {pack}: {stage}", flush=True)
            try:
                if stage == "server":
                    result, world = test_server(pack, archive, index, version, args)
                else:
                    result = test_client(pack, archive, index, version, world, args)
            except Exception as e:  # one broken pack shouldn't stop the others
                result = Result(pack, stage, "fail", f"{type(e).__name__}: {e}")
            print(f"{result.status.upper()}: {pack} {stage}: {result.detail}", flush=True)
            results.append(result)
    if not args.keep:
        shutil.rmtree(WORK / pack, ignore_errors=True)
    return results


def built_mrpacks() -> list[Path]:
    """The Modrinth artifacts of the modpack targets `ci_build.py build` produced."""
    if not BUILD_TARGETS.is_file():
        return []
    targets = json.loads(BUILD_TARGETS.read_text())
    return [
        Path(a["path"])
        for t in targets
        if t.get("projectType") == "modpack"
        for a in t.get("artifacts", [])
        if a.get("platform") == "modrinth" and a.get("exists")
    ]


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument(
        "mrpacks", nargs="*", type=Path, help=f"packs to test (default: those listed in {BUILD_TARGETS})"
    )
    parser.add_argument("--no-server", dest="server", action="store_false", help="skip the dedicated-server test")
    parser.add_argument("--no-client", dest="client", action="store_false", help="skip the client test")
    parser.add_argument("--server-timeout", type=float, default=600, help="seconds for the server to finish booting")
    parser.add_argument("--client-timeout", type=float, default=900, help="seconds for the client to load/join")
    parser.add_argument("--settle", type=float, default=30, help="seconds the client must keep running afterwards")
    parser.add_argument("--server-memory", default="3G", help="server -Xmx")
    parser.add_argument("--client-memory", default="4G", help="client -Xmx")
    parser.add_argument("--keep", action="store_true", help=f"keep instances under {WORK}")
    args = parser.parse_args()

    mrpacks = [p.resolve() for p in args.mrpacks] or built_mrpacks()
    if not mrpacks:
        print("no built modpacks to boot-test.")
        return 0
    results = [r for mrpack in mrpacks for r in test_pack(mrpack, args)]
    prune_cache()

    print("\n=== boot test summary")
    for r in results:
        print(f"{r.status.upper():4}  {r.pack}  {r.stage}  {r.detail}")
    return 1 if any(r.status == "fail" for r in results) else 0


if __name__ == "__main__":
    sys.exit(main())
