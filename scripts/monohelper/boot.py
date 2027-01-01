import json
import os
import re
import shutil
import signal
import subprocess
import sys
import tarfile
import threading
import time
import zipfile
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from contextlib import nullcontext, redirect_stdout, suppress
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory

import ci
import deps
import game
from game import CANCEL, Result

STAGE_ERRORS = (
    *ci.ERRORS,
    KeyError,
    TypeError,
    AttributeError,
    IndexError,
    StopIteration,
    zipfile.BadZipFile,
    tarfile.TarError,
    subprocess.SubprocessError,
)


def dependencies(pack, archive, index, loader, mc, v):
    if not deps.metadata(loader, mc):
        return Result(
            pack,
            "deps",
            "skip",
            "the dependency check doesn't read quilt.mod.json yet"
            if loader == "quilt"
            else "Forge before 1.13 declares no dependencies in its metadata",
        )
    start = time.monotonic()
    problems = []
    warnings = set()
    counts = {}
    with TemporaryDirectory() as tmp:
        for side in ("client", "server"):
            folder = Path(tmp).resolve() / side
            game.install_pack(archive, index, side, folder, True)
            try:
                counts[side], issues = deps.scan(folder, side, loader, mc, v, warnings)
            except ValueError as e:
                return Result(
                    pack, "deps", "fail", str(e), time.monotonic() - start, "pack"
                )
            problems.extend(issues)
    for w in sorted(warnings):
        ci.warn("warning:", w)
    suffix = f" ({len(warnings)} jar(s) unreadable, so unchecked)" if warnings else ""
    elapsed = time.monotonic() - start
    if not problems:
        return Result(
            pack,
            "deps",
            "pass",
            f"every dependency met: {counts['client']} mods on the client, {counts['server']} on the server"
            + suffix,
            elapsed,
        )
    text = "\n".join(problems)
    print(text)
    detail = problems[0] + (
        f"; and {len(problems) - 1} more" if len(problems) > 1 else ""
    )
    return Result(
        pack,
        "deps",
        "fail",
        detail + suffix,
        elapsed,
        "pack",
        [{"source": "dep-check", "path": "", "text": text}],
    )


def outcome(r):
    if r.status != "fail":
        return "pass" if r.status == "pass" else "skipped"
    if r.detail.startswith("cancelled:"):
        return "cancelled"
    if r.cause == "pack":
        return "deps"
    if r.cause == "harness":
        return "setup"
    if r.detail.startswith(("timed out after", "did not stop within")):
        return "timeout"
    return "game"


def record(r, inputs):
    data = {
        "pack": r.pack,
        "stage": r.stage,
        "status": r.status,
        "outcome": outcome(r),
        "detail": r.detail,
        "seconds": r.seconds,
        "duration_ms": int(r.seconds * 1000 + 0.5),
        "inputs": inputs,
        "evidence": {"log_excerpts": r.excerpts or []},
    }
    if r.cause:
        data["cause"] = r.cause
    if r.stage in ("server", "client"):
        data["rung"] = "V5" if r.stage == "server" else "V6"
    return data


def loader_for(dependencies):
    for key in ("fabric-loader", "quilt-loader", "forge", "neoforge"):
        if key in dependencies:
            return key.removesuffix("-loader"), dependencies[key]
    return "", ""


def stages(pack, archive, index, a, inputs, results):
    dep = index.get("dependencies", {})
    mc = dep.get("minecraft", "")
    inputs["minecraft"] = mc
    loader, v = loader_for(dep)

    def error(stage, e):
        return Result(pack, stage, "fail", str(e), 0, "harness")

    if loader and not a.no_deps:
        inputs.update(loader=loader, loader_version=v)
        print(f"--- {pack}: deps", flush=True)
        try:
            results.append(dependencies(pack, archive, index, loader, mc, v))
        except STAGE_ERRORS as e:
            results.append(error("deps", e))
    if a.no_server and a.no_client:
        return
    portable = not a.no_client and a.client_launcher == "portablemc"
    if loader != "fabric" and (not loader or not portable):
        names = ", ".join(sorted(dep.keys() - {"minecraft"})) or "none"
        inputs.setdefault("loader", names)
        results.append(
            Result(pack, "-", "skip", f"loader {names} is not supported yet")
        )
        return
    inputs.update(loader=loader, loader_version=v)
    if portable:
        inputs["client_launcher"] = "portablemc"
    if any(not re.fullmatch(r"[\w.+-]+", s) or s in (".", "..") for s in (mc, v)):
        raise ValueError("invalid Minecraft or loader version")
    folder = game.WORK / pack
    if folder.exists():
        shutil.rmtree(folder)
    live = world = None
    try:
        version = game.vanilla_version(mc)
        if not a.no_server and not CANCEL.is_set():
            if loader == "quilt":
                results.append(
                    Result(
                        pack,
                        "server",
                        "skip",
                        "the server test doesn't support Quilt yet",
                    )
                )
            else:
                print(f"--- {pack}: server", flush=True)
                server_index = len(results)
                try:
                    result, live = game.server(
                        pack, archive, index, version, loader, v, a
                    )
                    results.append(result)
                    path = folder / "server/world"
                    if not portable and result.status == "pass" and path.is_dir():
                        world = path
                except STAGE_ERRORS as e:
                    results.append(error("server", e))
        if not a.no_client and not CANCEL.is_set():
            print(f"--- {pack}: client", flush=True)
            try:
                results.append(
                    game.client(
                        pack, archive, index, version, loader, v, a, live, world
                    )
                )
            except STAGE_ERRORS as e:
                results.append(error("client", e))
    finally:
        if live:
            results[server_index] = game.stop(live, results[server_index])
        if not a.keep:
            shutil.rmtree(folder, ignore_errors=True)


def one(path, a):
    inputs = {"mrpack": str(path)}
    results = []
    if CANCEL.is_set():
        return []
    try:
        if path.stem in (".", "..", ""):
            raise ValueError("invalid pack name")
        with zipfile.ZipFile(path) as archive:
            stages(
                path.stem,
                archive,
                json.loads(archive.read("modrinth.index.json")),
                a,
                inputs,
                results,
            )
    except STAGE_ERRORS as e:
        results.append(Result(path.stem, "setup", "fail", str(e), cause="harness"))
    return [record(r, inputs) for r in results]


def memory(value):
    m = re.fullmatch(r"(\d+)([kmgt]?)", value.strip().lower())
    return int(m[1]) << (" kmgt".index(m[2]) * 10) if m else 0


def jobs(count, a):
    if a.jobs > 0:
        return min(count, a.jobs)
    cores = (
        len(os.sched_getaffinity(0))
        if hasattr(os, "sched_getaffinity")
        else os.cpu_count() or 1
    )
    limits = []
    cg = Path("/sys/fs/cgroup")
    with suppress(OSError, ValueError):
        quota, period = map(int, (cg / "cpu.max").read_text().split())
        cores = min(cores, (quota + period - 1) // period)
    with suppress(OSError, ValueError):
        limits.append(
            int((cg / "memory.max").read_text())
            - int((cg / "memory.current").read_text())
        )
    with suppress(OSError, IndexError):
        limits.append(
            int(
                re.findall(r"MemAvailable:\s+(\d+)", Path("/proc/meminfo").read_text())[
                    0
                ]
            )
            * 1024
        )
    if budget := memory(a.memory):
        limits.append(budget - (3 << 29))
    server = 0 if a.no_server else memory(a.server_memory) + (1 << 30)
    client = 0 if a.no_client else memory(a.client_memory) + (3 << 29)
    cost = client + server if a.client_launcher == "portablemc" else max(client, server)
    n = min(count, 6, cores // (4 if client else 2))
    if limits and cost:
        n = min(n, min(limits) // cost)
    return max(1, n)


class PerThread:
    def __init__(self, out):
        self.out = out
        self.local = threading.local()

    def write(self, text):
        return getattr(self.local, "buffer", self.out).write(text)

    def flush(self):
        self.out.flush()


def parallel(paths, a):
    n = jobs(len(paths), a)
    if n <= 1:
        return [r for path in paths for r in one(path, a)]
    print(f"boot-testing {len(paths)} packs, {n} at a time", flush=True)
    batches = {}
    cold = set()
    for i, path in enumerate(paths):
        try:
            with zipfile.ZipFile(path) as archive:
                dep = json.loads(archive.read("modrinth.index.json"))["dependencies"]
                key = f"fabric-{dep['minecraft']}-{dep['fabric-loader']}"
                if "/" not in key and key not in cold and not game.warm(key):
                    cold.add(key)
                    batches[i] = one(path, a)
        except (ValueError, KeyError, OSError, zipfile.BadZipFile, TypeError):
            pass
    output = PerThread(sys.stdout)
    printing = threading.Lock()

    def buffered(path):
        output.local.buffer = StringIO()
        started = time.monotonic()
        try:
            return one(path, a)
        finally:
            with printing:
                output.out.write(output.local.buffer.getvalue())
                elapsed = time.monotonic() - started
                print(
                    f"({path.stem} finished after {elapsed:.0f}s)",
                    file=output.out,
                    flush=True,
                )
            del output.local.buffer

    with redirect_stdout(output), ThreadPoolExecutor(n) as pool:
        futures = {
            i: pool.submit(buffered, path)
            for i, path in enumerate(paths)
            if i not in batches
        }
        batches.update({i: f.result() for i, f in futures.items()})
    return [r for i in range(len(paths)) for r in batches[i]]


def escape(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def summary(results):
    counts = Counter(r["outcome"] for r in results)
    failed = len(results) - counts["pass"] - counts["skipped"]
    tally = f"{counts['pass']} passed, {counts['skipped']} skipped, {failed} failed"
    if failed:
        tally += (
            " ("
            + ", ".join(
                f"{x} {counts[x]}"
                for x in ("deps", "setup", "game", "timeout", "cancelled")
                if counts[x]
            )
            + ")"
        )
    rows = []
    for r in results:
        label = f"{r['pack']} {r['stage']}"
        detail = r["detail"]
        print(r["status"].upper(), label, detail)
        if r["status"] == "pass":
            continue
        if os.getenv("GITHUB_ACTIONS") == "true":
            level = "error" if r["status"] == "fail" else "notice"
            title = (
                escape(f"Boot test {r['outcome']}: {label}")
                .replace(":", "%3A")
                .replace(",", "%2C")
            )
            print(f"::{level} title={title}::{escape(detail)}")
        line = detail.partition("\n")[0].encode()
        cells = [
            r["pack"],
            r["stage"],
            r["outcome"],
            line[:300].decode(errors="ignore") + ("…" if len(line) > 300 else ""),
        ]
        rows.append(
            "| "
            + " | ".join(
                re.sub(r"[\r\n]", " ", cell).replace("|", "\\|") for cell in cells
            )
            + " |"
        )
    print(tally)
    if path := os.getenv("GITHUB_STEP_SUMMARY"):
        try:
            with open(path, "a") as out:
                print("### Boot test\n\n" + tally + "\n", file=out)
                if rows:
                    print(
                        "| Pack | Stage | Outcome | Detail |\n| --- | --- | --- | --- |",
                        *rows,
                        sep="\n",
                        file=out,
                    )
        except OSError as e:
            ci.warn(e)
    return int(bool(failed))


def built():
    if not ci.TARGETS.exists():
        raise ValueError(
            "build-targets.json not found: run monohelper build build first or pass mrpacks"
        )
    return [
        Path(f["path"])
        for t in json.loads(ci.TARGETS.read_text())
        if t.get("projectType") == "modpack"
        for f in t.get("artifacts", [])
        if f.get("platform") == "modrinth" and f.get("exists")
    ]


def main(a):
    paths = [Path(p).resolve() for p in a.packs] or built()
    if a.command == "dep-check":
        a.no_server = a.no_client = True
    if a.no_client:
        a.client_launcher = "builtin"
    if len({p.stem for p in paths}) < len(paths):
        a.jobs = 1
    signals = []
    CANCEL.clear()

    def cancel(sig, frame):
        signals.append(sig)
        CANCEL.set()

    previous = {s: signal.signal(s, cancel) for s in (signal.SIGINT, signal.SIGTERM)}
    try:
        with redirect_stdout(sys.stderr) if a.json else nullcontext():
            results = parallel(paths, a) if paths else []
            if paths:
                with suppress(OSError):
                    game.prune_cache()
            else:
                print("no built modpacks to boot-test.")
            code = summary(results)
    finally:
        for s, handler in previous.items():
            signal.signal(s, handler)
    if a.json:
        print(
            json.dumps(
                {
                    "schema": "boot-test/1",
                    "harness": {"name": "monohelper boot-test", "version": "1.0.0"},
                    "results": results,
                }
            )
        )
    return 128 + signals[0] if signals else code
