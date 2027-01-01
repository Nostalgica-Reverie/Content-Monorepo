import hashlib
import json
import os
import platform
import re
import select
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
from concurrent.futures import ThreadPoolExecutor, as_completed
from contextlib import contextmanager, suppress
from dataclasses import dataclass
from http.client import HTTPException
from pathlib import Path
from threading import Event, Lock
from urllib.request import Request, urlopen

import release

CANCEL = Event()
INSTALL = Lock()
LOCKS = {}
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
KILL_GRACE = 20
DRAIN_TIMEOUT = 5
OS_NAME = "linux"
ARCH = {"amd64": "x86_64", "aarch64": "arm64"}.get(
    platform.machine().lower(), platform.machine().lower()
)
CRASH = re.compile(
    "---- Minecraft Crash Report ----|Caught error loading resourcepacks"
)
SERVER_READY = re.compile("\\]: Done \\(\\d")
CLIENT_JOINED = re.compile(f"\\]: {PLAYER} joined the game")
CLIENT_LOADED = re.compile("\\]: Sound engine started")
LIBRARY_DIRS = (
    "/run/opengl-driver/lib",
    "/lib",
    "/usr/lib64",
    "/usr/lib/x86_64-linux-gnu",
    "/usr/lib",
)


@dataclass
class Result:
    pack: str
    stage: str
    status: str
    detail: str
    seconds: float = 0.0
    cause: str = ""
    excerpts: list | None = None


def http_get(url: str, dest=None):
    for attempt in range(1, 4):
        if CANCEL.is_set():
            raise RuntimeError("cancelled: download")
        try:
            with urlopen(
                Request(url, headers={"User-Agent": USER_AGENT}), timeout=120
            ) as response:
                if dest is None:
                    return response.read()
                with dest.open("wb") as out:
                    while data := response.read1(1 << 18):
                        if CANCEL.is_set():
                            raise RuntimeError("cancelled: download")
                        out.write(data)
                if getattr(response, "length", None):
                    raise OSError("truncated download")
                return None
        except (OSError, HTTPException) as e:
            if attempt == 3:
                raise RuntimeError(f"GET {url} failed: {e}") from e
            CANCEL.wait(5 * attempt)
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
    return (not sha1 or digest(path, "sha1") == sha1) and (
        not sha512 or digest(path, "sha512") == sha512
    )


def fetch(
    urls: str | list[str],
    dest: Path,
    sha1: str | None = None,
    sha512: str | None = None,
) -> Path:
    if dest.is_file() and matches(dest, sha1, sha512):
        os.utime(dest)
        return dest
    dest.parent.mkdir(parents=True, exist_ok=True)
    part = dest.with_name(f"{dest.name}.{os.getpid()}-{threading.get_ident()}.part")
    errors = []
    for url in [urls] if isinstance(urls, str) else urls:
        try:
            http_get(url, part)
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
        futures = [
            pool.submit(fetch, **job) for job in {j["dest"]: j for j in jobs}.values()
        ]
        try:
            for future in as_completed(futures):
                future.result()
        finally:
            for future in futures:
                future.cancel()


def prune_cache() -> None:
    cutoff = time.time() - PRUNE_DAYS * 86400
    freed = 0
    pmc = CACHE / "portablemc"
    used = pmc / ".used"
    if used.is_file() and used.stat().st_mtime < cutoff:
        shutil.rmtree(pmc)
    for path in CACHE.rglob("*"):
        if pmc in path.parents:
            continue
        if (
            path.is_file()
            and (not path.is_symlink())
            and (path.stat().st_mtime < cutoff)
        ):
            freed += path.stat().st_size
            path.unlink()
    if freed:
        print(f"pruned {freed / 2**20:.0f} MiB of cache unused for {PRUNE_DAYS} days")


def allowed(rules: list[dict] | None, features: dict[str, bool]) -> bool:
    if not rules:
        return True
    result = False
    for rule in rules:
        system = rule.get("os", {})
        if (
            system.get("name", OS_NAME) == OS_NAME
            and system.get("arch", ARCH) == ARCH
            and all(
                (
                    features.get(k, False) == v
                    for k, v in rule.get("features", {}).items()
                )
            )
        ):
            result = rule["action"] == "allow"
    return result


def maven_path(name: str) -> str:
    group, artifact, version, *classifier = name.split(":")
    suffix = f"-{classifier[0]}" if classifier else ""
    return f"{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}{suffix}.jar"


def vanilla_version(mc: str) -> dict:
    entry = next(
        (v for v in fetch_json(VERSION_MANIFEST)["versions"] if v["id"] == mc), None
    )
    if entry is None:
        raise RuntimeError(f"Minecraft {mc} is not in Mojang's version manifest")
    return json.loads(
        fetch(
            entry["url"], CACHE / "versions" / mc / f"{mc}.json", sha1=entry["sha1"]
        ).read_text()
    )


def libraries(profiles: list[dict]) -> list[dict]:
    seen, jobs = (set(), [])
    for profile in profiles:
        for lib in profile.get("libraries", []):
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
                    continue
                path, url, sha1 = (info["path"], info["url"], info.get("sha1"))
            else:
                path = maven_path(lib["name"])
                url, sha1 = (
                    lib.get("url", MOJANG_LIBRARIES).rstrip("/") + "/" + path,
                    lib.get("sha1"),
                )
            jobs.append({"urls": url, "dest": CACHE / "libraries" / path, "sha1": sha1})
    return jobs


def expand(
    arguments: list, features: dict[str, bool], variables: dict[str, str]
) -> list[str]:
    out = []
    for arg in arguments:
        if isinstance(arg, str):
            out.append(arg)
        elif allowed(arg.get("rules"), features):
            out += arg["value"] if isinstance(arg["value"], list) else [arg["value"]]
    return [
        re.sub("\\$\\{(\\w+)\\}", lambda m: variables.get(m[1], m[0]), a) for a in out
    ]


def java_major(java: str) -> int:
    out = subprocess.run(
        [java, "-version"], capture_output=True, check=False, text=True
    ).stderr
    m = re.search('version "(\\d+)(?:\\.(\\d+))?', out)
    if not m:
        return 0
    return int(m[2] or 0) if m[1] == "1" else int(m[1])


def find_java(major: int, exact=False) -> str:
    homes = [os.environ.get(f"JAVA_HOME_{major}"), os.environ.get("JAVA_HOME")]
    javas = [str(Path(home) / "bin" / "java") for home in homes if home] + [
        shutil.which("java") or ""
    ]
    installed = [
        *Path("/nix/store").glob("*-openjdk-*/bin/java"),
        *Path("/usr/lib/jvm").glob("*/bin/java"),
    ]
    javas += [str(java) for java in installed]
    if exact:
        if home := os.environ.get(f"JAVA_HOME_{major}_X64"):
            javas.append(str(Path(home) / "bin/java"))
        javas.extend(map(str, (CACHE / "portablemc/jvm").glob("*/bin/java")))
    tried = []
    for java in dict.fromkeys(filter(None, javas)):
        if os.access(java, os.X_OK):
            found = java_major(java)
            if found == major or (not exact and found >= major):
                return java
            tried.append(f"{java} (Java {found})")
    detail = f"; tried {', '.join(tried)}" if tried else ""
    raise RuntimeError(
        f"no Java {major}+ found (set JAVA_HOME_{major} or put it on PATH){detail}"
    )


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
            [
                xvfb,
                "-displayfd",
                str(write),
                "-screen",
                "0",
                "1280x720x24",
                "-nolisten",
                "tcp",
                "+extension",
                "GLX",
            ],
            pass_fds=(write,),
            stdout=out,
            stderr=subprocess.STDOUT,
        )
    os.close(write)
    try:
        with os.fdopen(read) as f:
            while not select.select([f], [], [], 0.1)[0]:
                if CANCEL.is_set():
                    raise RuntimeError("cancelled: Xvfb")
            number = f.readline().strip()
        if not number:
            raise RuntimeError(
                f"Xvfb failed to start:\n{log.read_text(errors='replace')[-4096:]}"
            )
        yield f":{number}"
    finally:
        proc.terminate()
        try:
            proc.wait(10)
        except subprocess.TimeoutExpired:
            proc.kill()
            proc.wait()


def headless_env(display: str) -> dict[str, str]:
    env = dict(
        os.environ,
        DISPLAY=display,
        LIBGL_ALWAYS_SOFTWARE="1",
        GALLIUM_DRIVER="llvmpipe",
        __GLX_VENDOR_LIBRARY_NAME="mesa",
        ALSOFT_DRIVERS="null",
    )
    env.setdefault("LP_NUM_THREADS", "4")
    extra = [d for d in os.environ.get("BOOT_TEST_LIBRARY_PATH", "").split(":") if d]
    dirs = extra + [d for d in LIBRARY_DIRS if Path(d, "libGL.so.1").exists()]
    env["LD_LIBRARY_PATH"] = ":".join(
        dict.fromkeys(
            dirs + [d for d in env.get("LD_LIBRARY_PATH", "").split(":") if d]
        )
    )
    for d in map(Path, dirs):
        if (d / "dri").is_dir():
            env.setdefault("LIBGL_DRIVERS_PATH", str(d / "dri"))
        if icds := sorted(
            (d.parent / "share" / "vulkan" / "icd.d").glob("lvp_icd*.json")
        ):
            env.setdefault("VK_DRIVER_FILES", ":".join(map(str, icds)))
            env.setdefault("VK_ICD_FILENAMES", env["VK_DRIVER_FILES"])
    env.setdefault("SDL_VIDEO_FORCE_EGL", "1")
    return env


class Game:
    def __init__(
        self,
        cmd: list[str],
        cwd: Path,
        log: Path,
        patterns: dict[str, re.Pattern],
        **kwargs,
    ):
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
        self.wake = Event()
        self.reader = threading.Thread(target=self._read, daemon=True)
        self.reader.start()

    def _read(self) -> None:
        assert self.proc.stdout
        with self.proc.stdout, open(self.log, "w") as log:
            for line in self.proc.stdout:
                log.write(line)
                self.tail.append(line)
                for name, pattern in self.patterns.items():
                    if name not in self.seen and pattern.search(line):
                        self.seen[name] = line.strip()
                        self.wake.set()
        self.wake.set()

    def problem(self) -> str | None:
        if CANCEL.is_set():
            return "cancelled: signal"
        if "crash" not in self.seen and self.proc.poll() is not None:
            self.reader.join(DRAIN_TIMEOUT)
        if "crash" in self.seen:
            return f"crashed: {self.seen['crash']}"
        if "nogl" in self.seen:
            return "no OpenGL: " + self.seen["nogl"]
        if self.proc.poll() is not None:
            return f"exited ({self.proc.returncode})"
        return None

    def wait_for(self, name: str, timeout: float) -> str | None:
        deadline = time.monotonic() + timeout
        while name not in self.seen:
            if problem := self.problem():
                return problem
            if time.monotonic() > deadline:
                return f"timed out after {timeout:.0f}s"
            self.wake.wait(max(0, min(0.1, deadline - time.monotonic())))
            self.wake.clear()
        return None

    def survive(self, seconds: float) -> str | None:
        deadline = time.monotonic() + seconds
        while time.monotonic() < deadline:
            if problem := self.problem():
                return problem
            self.wake.wait(max(0, min(0.1, deadline - time.monotonic())))
            self.wake.clear()
        return self.problem()

    def kill(self) -> None:
        with suppress(ProcessLookupError):
            os.killpg(self.proc.pid, signal.SIGTERM)
        with suppress(subprocess.TimeoutExpired):
            self.proc.wait(KILL_GRACE)
        with suppress(ProcessLookupError):
            os.killpg(self.proc.pid, signal.SIGKILL)
        self.proc.wait()
        if self.proc.stdin:
            self.proc.stdin.close()
        self.reader.join(DRAIN_TIMEOUT)


def crash_reports(instance: Path) -> list[str]:
    return sorted(p.name for p in (instance / "crash-reports").glob("*.txt"))


def install_pack(
    archive: zipfile.ZipFile, index: dict, side: str, instance: Path, only_mods=False
) -> None:

    def wanted(path):
        return (
            not only_mods
            or re.fullmatch("mods/[^/]+[.]jar", path, re.IGNORECASE)
            or path == "config/fabric_loader_dependencies.json"
        )

    files = [
        f
        for f in index.get("files", [])
        if wanted(f["path"]) and f.get("env", {}).get(side, "required") != "unsupported"
    ]
    jobs = []
    for f in files:
        sha512 = f["hashes"]["sha512"]
        if not re.fullmatch("[a-fA-F0-9]{128}", sha512):
            raise ValueError("invalid sha512")
        jobs.append(
            {
                "urls": f["downloads"],
                "dest": CACHE / "mods" / sha512[:2] / sha512,
                "sha512": sha512,
            }
        )
    fetch_all(jobs)
    for f, job in zip(files, jobs, strict=True):
        target = safe_join(instance, f["path"])
        target.parent.mkdir(parents=True, exist_ok=True)
        if target.exists():
            print(
                f"warning: modrinth.index.json lists {f['path']} more than once",
                file=sys.stderr,
            )
            target.unlink()
        try:
            os.link(job["dest"], target)
        except OSError:
            shutil.copyfile(job["dest"], target)
    for prefix in ("overrides/", f"{side}-overrides/"):
        for member in archive.infolist():
            if member.filename.startswith(prefix) and (not member.is_dir()):
                if not wanted(member.filename[len(prefix) :]):
                    continue
                target = safe_join(instance, member.filename[len(prefix) :])
                target.parent.mkdir(parents=True, exist_ok=True)
                target.unlink(missing_ok=True)
                with archive.open(member) as src, open(target, "wb") as dst:
                    shutil.copyfileobj(src, dst)


def safe_join(root: Path, relative: str) -> Path:
    target = (root / relative).resolve()
    if (
        Path(relative).is_absolute()
        or target == root
        or (not target.is_relative_to(root.resolve()))
    ):
        raise RuntimeError(f"mrpack path escapes the instance: {relative}")
    return target


def link_cache(instance: Path, name: str, cached: Path) -> None:
    cached.mkdir(parents=True, exist_ok=True)
    (instance / name).symlink_to(cached, target_is_directory=True)


def set_properties(path: Path, values: dict[str, str]) -> None:
    lines = path.read_text().splitlines() if path.exists() else []
    pending = dict(values)
    for i, line in enumerate(lines):
        key = line.split("=", 1)[0].strip()
        if key in pending:
            lines[i] = f"{key}={pending.pop(key)}"
    path.write_text("\n".join(lines + [f"{k}={v}" for k, v in pending.items()]) + "\n")


def set_options(path: Path) -> None:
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


def builtin(
    pack: str,
    index: dict,
    version: dict,
    world: Path | None,
    args,
) -> list[str]:
    mc, loader = (version["id"], index["dependencies"]["fabric-loader"])
    instance = WORK / pack / "client"
    if world:
        shutil.copytree(world, instance / "saves" / WORLD)
    fabric = fetch_json(f"{FABRIC_META}/versions/loader/{mc}/{loader}/profile/json")
    libs = libraries([fabric, version])
    client = version["downloads"]["client"]
    jobs = libs + [
        {
            "urls": client["url"],
            "dest": CACHE / "versions" / mc / f"{mc}.jar",
            "sha1": client["sha1"],
        }
    ]
    asset_index = version["assetIndex"]
    index_file = fetch(
        asset_index["url"],
        CACHE / "assets" / "indexes" / f"{asset_index['id']}.json",
        asset_index["sha1"],
    )
    for obj in json.loads(index_file.read_text())["objects"].values():
        h = obj["hash"]
        jobs.append(
            {
                "urls": f"{ASSETS}/{h[:2]}/{h}",
                "dest": CACHE / "assets" / "objects" / h[:2] / h,
                "sha1": h,
            }
        )
    fetch_all(jobs)
    natives = instance / "natives"
    natives.mkdir()
    variables = {
        "auth_player_name": PLAYER,
        "auth_uuid": offline_uuid(),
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
    jvm = [
        a
        for p in profiles
        for a in expand(p.get("arguments", {}).get("jvm", []), features, variables)
    ]
    game_args = [
        a
        for p in profiles
        for a in expand(p.get("arguments", {}).get("game", []), features, variables)
    ]
    java = find_java(version["javaVersion"]["majorVersion"])
    cmd = [
        java,
        f"-Xmx{args.client_memory}",
        "-Djava.awt.headless=true",
        *jvm,
        fabric["mainClass"],
        *game_args,
    ]
    return cmd


def offline_uuid():
    return uuid.UUID(
        bytes=hashlib.md5(f"OfflinePlayer:{PLAYER}".encode()).digest(), version=3
    ).hex


def failure(game, detail, seconds):
    instance = game.log.parent / game.log.stem
    excerpts = [
        {"source": "log", "path": str(game.log), "text": "".join(game.tail.copy())}
    ]
    for name in crash_reports(instance):
        path = Path("crash-reports") / name
        text = (instance / path).read_text(errors="replace")
        if len(excerpts) == 1:
            description = re.findall(r"(?m)^\s*Description: (.*)", text)
            failures = re.findall(r"(?m)^\s*Failure message: (.*)", text)
            cause = ": ".join(
                description[:1] + (["; ".join(failures[:3])] if failures else [])
            )
            if len(failures) > 3:
                cause += f"; and {len(failures) - 3} more"
            if cause:
                detail += f" ({name}: {cause})"
        excerpts.append({"source": "crash-report", "path": str(path), "text": text})
    for x in excerpts:
        print(x["text"])
    return Result(
        instance.parent.name,
        instance.name,
        "fail",
        detail,
        seconds,
        "harness" if detail.startswith("no OpenGL") else "game",
        excerpts,
    )


def install(cmd, log, cwd=None):
    with (
        log.open("w") as output,
        subprocess.Popen(
            cmd,
            cwd=cwd,
            stdout=output,
            stderr=subprocess.STDOUT,
            start_new_session=True,
        ) as proc,
    ):
        while proc.poll() is None:
            if CANCEL.wait(0.1):
                with suppress(ProcessLookupError):
                    os.killpg(proc.pid, signal.SIGKILL)
                raise RuntimeError("cancelled: installation")
        if proc.returncode:
            raise RuntimeError(
                f"{cmd[0]} failed: "
                + "\n".join(log.read_text(errors="replace").splitlines()[-40:])
            )


def artifact(mc, loader, v):
    if (loader == "forge" or mc == "1.20.1") and not v.startswith(mc + "-"):
        return mc + "-" + v
    return v


def legacy(mc):
    return bool(re.match(r"^1\.(?:\d|1[0-2])(?:\.|$)", mc))


def prepare(pack, mc, loader, v):
    if sys.platform != "linux" or ARCH != "x86_64":
        raise RuntimeError("PortableMC requires Linux x86_64")
    version = (
        f"{loader}:{mc}:{v}"
        if loader in ("fabric", "quilt")
        else f"{loader}::{artifact(mc, loader, v)}"
    )
    with INSTALL:
        root = CACHE / "portablemc"
        root.mkdir(parents=True, exist_ok=True)
        (root / ".used").touch()
        cmd = [release.portable(CACHE), "--main-dir", root, "start", version]
        install([*cmd, "--dry"], WORK / pack / "client-install.log")
        return cmd


def installer_url(mc, loader, v):
    full = artifact(mc, loader, v)
    if loader == "forge":
        base = "https://maven.minecraftforge.net/net/minecraftforge"
    else:
        base = "https://maven.neoforged.net/releases/net/neoforged"
    name = "forge" if mc == "1.20.1" else loader
    return f"{base}/{name}/{full}/{name}-{full}-installer.jar"


def forge_launch(instance):
    files = list(instance.glob("libraries/net/*/*/*/unix_args.txt"))
    if len(files) == 1:
        return ["@" + str(files[0].relative_to(instance))]
    jars = [
        p.name
        for pattern in ("forge-*.jar", "neoforge-*.jar")
        for p in instance.glob(pattern)
        if not p.name.endswith("-installer.jar")
    ]
    if files or len(jars) != 1:
        raise ValueError("expected one server argument file or jar")
    return ["-jar", jars[0]]


def warm(key):
    path = CACHE / "warm" / key
    return (
        path.is_file() and time.time() - path.stat().st_mtime < (PRUNE_DAYS - 2) * 86400
    )


def mark(key, *folders):
    if warm(key):
        return
    for folder in folders:
        for f in (CACHE / folder).rglob("*"):
            if not f.is_symlink() and f.is_file():
                os.utime(f)
    marker = CACHE / "warm" / key
    marker.parent.mkdir(parents=True, exist_ok=True)
    marker.touch()


def fabric_cache(instance):
    (instance / ".fabric").mkdir(exist_ok=True)
    link_cache(
        instance,
        ".fabric/remappedJars",
        CACHE / "fabric-data" / instance.name / "remappedJars",
    )


def server_cmd(instance, version, loader, v):
    mc = version["id"]
    major = version["javaVersion"]["majorVersion"]
    if loader == "fabric":
        java = find_java(major)
        server = version["downloads"]["server"]
        jar = fetch(
            server["url"],
            CACHE / "versions" / mc / f"{mc}-server.jar",
            sha1=server["sha1"],
        )
        stable = next(
            i["version"]
            for i in fetch_json(f"{FABRIC_META}/versions/installer")
            if i["stable"]
        )
        launcher = fetch(
            f"{FABRIC_META}/versions/loader/{mc}/{v}/{stable}/server/jar",
            CACHE / "fabric" / f"fabric-server-{mc}-{v}-{stable}.jar",
        )
        link_cache(instance, "libraries", CACHE / "libraries")
        link_cache(instance, "versions", CACHE / "server-versions")
        fabric_cache(instance)
        set_properties(
            instance / "fabric-server-launcher.properties", {"serverJar": str(jar)}
        )
        return java, ["-jar", launcher]
    url = installer_url(mc, loader, v)
    installer = fetch(url, CACHE / "forge-installers" / url.split("/")[-1])
    try:
        java = find_java(major, True)
    except RuntimeError:
        if legacy(mc):
            prepare(instance.parent.name, mc, loader, v)
        java = find_java(major, legacy(mc))
    key = f"{loader}-{mc}-{v}"
    folder = Path("forge-server") / key
    link_cache(instance, "libraries", CACHE / folder / "libraries")
    with LOCKS.setdefault(key, Lock()):
        install(
            [
                java,
                "-Djava.awt.headless=true",
                "-jar",
                installer,
                "--installServer",
                instance,
            ],
            instance.parent / "server-install.log",
            instance,
        )
        mark(key, folder)
    return java, forge_launch(instance)


def stop(game, result):
    try:
        problem = game.problem()
        if not problem:
            game.proc.stdin.write("stop\n")
            game.proc.stdin.flush()
            game.proc.wait(120)
            if reports := crash_reports(game.log.parent / "server"):
                problem = "crash report on shutdown: " + reports[0]
    except subprocess.TimeoutExpired:
        problem = "did not stop within 120s"
    except OSError as e:
        problem = str(e)
    finally:
        game.kill()
    return failure(game, problem, result.seconds) if problem else result


def server(pack, archive, index, version, loader, v, args):
    instance = WORK / pack / "server"
    instance.mkdir(parents=True)
    install_pack(archive, index, "server", instance)
    java, launch = server_cmd(instance, version, loader, v)
    port = free_port()
    (instance / "eula.txt").write_text("eula=true\n")
    set_properties(
        instance / "server.properties",
        {
            "online-mode": "false",
            "server-ip": "127.0.0.1",
            "server-port": str(port),
            "level-name": "world",
            "view-distance": "4",
            "simulation-distance": "4",
            "max-tick-time": "-1",
            "enable-rcon": "false",
            "enable-query": "false",
        },
    )
    cmd = [
        java,
        "-Xmx" + args.server_memory,
        "-Djava.awt.headless=true",
        *launch,
        "nogui",
    ]
    start = time.monotonic()
    game = Game(
        cmd,
        instance,
        instance.parent / "server.log",
        {
            "ready": SERVER_READY,
            "joined": CLIENT_JOINED,
            "left": re.compile(r"\bBootTest\b.*\blost connection\b"),
            "loader": re.compile(r"Loading Minecraft \S+ with Fabric Loader"),
        },
        stdin=subprocess.PIPE,
    )
    game.port = port
    try:
        problem = game.wait_for("ready", args.server_timeout)
        elapsed = time.monotonic() - start
        if "loader" in game.seen:
            mark(
                f"fabric-{version['id']}-{v}",
                "libraries",
                "server-versions",
                "fabric-data/server",
            )
        if problem:
            game.kill()
            return failure(game, problem, elapsed), None
        result = Result(pack, "server", "pass", f"ready in {elapsed:.0f}s", elapsed)
        if args.client_launcher == "portablemc":
            return result, game
        return stop(game, result), None
    except BaseException:
        game.kill()
        raise


def joined(game, live, timeout):
    deadline = time.monotonic() + timeout
    while True:
        if issue := game.problem():
            return issue
        if "left" in live.seen:
            return "the client was disconnected: " + live.seen["left"]
        if issue := live.problem():
            return "the server went down: " + issue
        if "joined" in live.seen:
            return None
        if time.monotonic() >= deadline:
            return f"timed out after {timeout:.0f}s"
        CANCEL.wait(0.05)


def client(pack, archive, index, version, loader, v, args, live, world):
    instance = WORK / pack / "client"
    instance.mkdir(parents=True)
    install_pack(archive, index, "client", instance)
    set_options(instance / "options.txt")
    if loader == "fabric":
        fabric_cache(instance)
    loaded = CLIENT_LOADED
    if args.client_launcher == "portablemc":
        mc = version["id"]
        cmd = prepare(pack, mc, loader, v) + [
            "--mc-dir",
            instance,
            "--bin-dir",
            instance / "natives",
            "-u",
            PLAYER,
            "-i",
            offline_uuid(),
            "--jvm-arg=-Xmx" + args.client_memory + ",-Djava.awt.headless=true",
        ]
        if live:
            cmd += ["--join-server", "127.0.0.1", "--join-server-port", str(live.port)]
        loaded = re.compile(
            r"\bForge Mod Loader has successfully loaded \d+ mods"
            if loader == "forge" and legacy(mc)
            else r"\bSound engine started"
        )
    else:
        cmd = builtin(pack, index, version, world, args)
    patterns = {
        "joined": CLIENT_JOINED,
        "loaded": loaded,
        "nogl": re.compile(
            r"Failed to find (?:any )?(?:a )?valid GLFW profile|GLX: Failed to load GLX|Pixel format not accelerated|Could not create context"
        ),
    }
    with virtual_display(instance.parent / "xvfb.log") as display:
        started = time.monotonic()
        game = Game(
            cmd,
            instance,
            instance.parent / "client.log",
            patterns,
            env=headless_env(display),
            stdin=subprocess.DEVNULL,
        )
        try:
            problem = (
                joined(game, live, args.client_timeout)
                if live
                else game.wait_for("joined" if world else "loaded", args.client_timeout)
            )
            elapsed = time.monotonic() - started
            problem = problem or game.survive(args.settle)
            if live and not problem:
                problem = joined(game, live, 0)
            if not problem and (reports := crash_reports(instance)):
                problem = "crash report written: " + reports[0]
            if problem:
                return failure(game, problem, elapsed)
            where = (
                "joined the server"
                if live
                else "joined the world"
                if world
                else "reached the title screen"
            )
            detail = f"{where} in {elapsed:.0f}s, stable for {args.settle}s"
            if not live and args.client_launcher == "portablemc" and not args.no_server:
                detail += "; no server to join"
            return Result(pack, "client", "pass", detail, elapsed)
        finally:
            game.kill()
