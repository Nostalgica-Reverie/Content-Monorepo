import json
import os
import subprocess
import sys
import time
from dataclasses import dataclass, field
from http.client import HTTPException
from pathlib import Path

env = os.environ
TARGETS = Path("build-targets.json")
ERRORS = (
    OSError,
    ValueError,
    subprocess.CalledProcessError,
    RuntimeError,
    HTTPException,
)


def init():
    if env.get("MPM_STORE"):
        env["MPM_STORE"] = str(Path(env["MPM_STORE"]).resolve())
    for name in ("MPM_NO_ENGINE", "MPM_NO_FETCH_SEAL", "MPM_NO_EXPORT_SEAL"):
        if not env.get(name):
            env[name] = "1"


def warn(*args):
    print(*args, file=sys.stderr)


def run(*args, capture=False, check=True, **kwargs):
    sys.stdout.flush()
    p = subprocess.run(
        args,
        text=True,
        stdout=subprocess.PIPE if capture else None,
        check=check,
        **kwargs,
    )
    return p.stdout.rstrip("\n") if capture else p.returncode


def git(*args):
    return run("git", *args, capture=True)


def pw(*args, **kwargs):
    binary = Path(env.get("PACKWAND_BIN") or "packwand-bin/packwand").resolve()
    if not binary.is_file():
        sys.exit(f"monohelper: no Packwand at {binary}; run monohelper fetch-packwand")
    return run(binary, *args, **kwargs)


def base(tag="ci/built-main", back=1):
    if manual := env.get("CI_INPUT_BASE"):
        return manual
    target = env.get("GITHUB_BASE_REF")
    if target and env.get("GITHUB_EVENT_NAME") in (
        "pull_request",
        "pull_request_target",
    ):
        try:
            git("fetch", "--quiet", "--no-tags", "--depth=200", "origin", target)
            return git("merge-base", "FETCH_HEAD", "HEAD")
        except subprocess.CalledProcessError:
            pass
    ref = f"refs/tags/{tag}"
    try:
        git("fetch", "--quiet", "--no-tags", "--depth=1", "origin", f"+{ref}:{ref}")
        git("rev-parse", "--verify", "--quiet", ref + "^{commit}")
        return ref
    except subprocess.CalledProcessError:
        warn(f"No usable {tag}, comparing against parent")
    try:
        count = int(git("rev-list", "--count", "HEAD"))
    except subprocess.CalledProcessError:
        return "HEAD~1"
    return (
        f"HEAD~{min(max(1, back), count - 1)}"
        if count > 1
        else "4b825dc642cb6eb9a060e54bf8d69288fbee4904"
    )


def key(v):
    loader = v.get("loader", "")
    if isinstance(loader, dict):
        loader = loader.get("name")
    return v.get("id") or "-".join(
        filter(None, (v.get("mc_version"), loader, v.get("tail")))
    )


@dataclass
class Project:
    path: Path
    data: dict
    reasons: set = field(default_factory=set)
    selected: set = field(default_factory=set)
    all_variants: bool = False

    @property
    def kind(self):
        return self.data.get("type")

    @property
    def variants(self):
        if self.kind == "modpack" and not isinstance(self.data.get("pack_format"), str):
            return {}
        return {key(v): v for v in self.data.get("variants", [])}

    def resolve(self, name):
        for candidate in (name, name.removesuffix("-mr").removesuffix("-cf")):
            if not candidate:
                continue
            versions = []
            for k, v in self.variants.items():
                if candidate in (k, v.get("tail")):
                    return k
                if v.get("mc_version") == candidate:
                    versions.append(k)
            if len(versions) == 1:
                return versions[0]

    def touch(self, reason, variant):
        self.reasons.add(reason)
        self.all_variants |= not variant
        self.selected.update([variant] if variant else self.variants)

    def version(self, rev):
        if git("ls-tree", "--name-only", "--full-tree", rev, "--", self.path):
            return json.loads(git("show", f"{rev}:{self.path}")).get("version", "")

    def preview(self, base, head, paths):
        folder = self.path.parent
        if ".bases" in folder.parts:
            print(f"{folder}: a base project: never publishes; its consumers rebuild")
        elif "changed" not in self.reasons:
            print(f"{folder}: rebuilds because its base changed")
        else:
            old, new = self.version(base), self.version(head)
            if new is None:
                new = self.data.get("version", "")
            if old != new:
                print(f"{folder}: publishes {old or '(new)'} -> {new}")
                if (
                    self.data.get("pack", {}).get("changelog", {}).get("source", "")
                    in ("", "file")
                    and folder / "changelog.md" not in paths
                ):
                    print(
                        f"{folder}: warning: version bumped, but changelog.md did not change"
                    )
                return True
            print(
                f"{folder}: warning: changed, but version is still {new}: CI will not publish it"
            )
        return False


def projects():
    found = []
    for category in ("mods", "modpacks", "datapacks", "resourcepacks"):
        for root in (Path(category), Path(category) / ".bases"):
            for path in sorted(root.glob("*/manifest.json")):
                if path.parent.is_symlink():
                    continue
                try:
                    found.append(Project(path, json.loads(path.read_text())))
                except ValueError as e:
                    raise ValueError(f"{path}: {e}") from e
    return sorted(found, key=lambda p: p.data.get("id", ""))


def changes(start, end="HEAD"):
    paths = [
        Path(x)
        for x in git(
            "diff", "--name-only", "--no-renames", "-z", start, end, "--"
        ).split("\0")
        if x
    ]
    packs = projects()
    by_id = {p.data.get("id"): p for p in packs}
    for p in packs:
        for path in paths:
            if path.is_relative_to(p.path.parent):
                parts = path.relative_to(p.path.parent).parts
                specific = (
                    len(parts) > 1
                    and parts[0] in p.variants
                    and (p.path.parent / parts[0]).is_dir()
                )
                p.touch("changed", parts[0] if specific else "")
    for p in packs:
        role = p.data.get("role")
        if not isinstance(role, dict):
            continue
        mapping = role.get("performance_base", {})
        source = by_id.get(mapping.get("pack"))
        if source and source.reasons:
            for m in mapping.get("mappings", []):
                target = p.resolve(m["target"])
                if target and (
                    source.all_variants
                    or source.resolve(m["source"]) in source.selected
                ):
                    p.touch("base", target)
    return paths, sorted((p for p in packs if p.reasons), key=lambda p: p.path)


def validate(packs):
    manifests = [p.path for p in packs if p.kind == "modpack"]
    return pw("validate", *manifests, check=False) if manifests else 0


def preview(args):
    paths, packs = changes(args.base, args.head)
    for p in packs:
        p.preview(args.base, args.head, paths)
        for d in sorted(p.path.parent.iterdir()):
            if (
                not d.is_symlink()
                and d.name not in p.variants
                and any(
                    (d / name).is_file()
                    for name in ("pw.lock", "mpm.lock", "pack.json")
                )
            ):
                print(
                    f"{p.path.parent}: warning: {d.name}/ holds a pack, but no variant names it: never built or published"
                )
    return int(bool(validate(packs)))


def release_target(p, target, gradle):
    folder = p.path.parent
    notes = folder / "changelog.md"
    if p.kind == "mod":
        if folder not in gradle:
            gradle[folder] = run("./gradlew", "build", cwd=folder, check=False)
        if gradle[folder]:
            raise RuntimeError(f"Gradle failed in {folder}")
    if p.kind == "modpack":
        notes = "release-notes.md"
        pw("changelog", "generate", target[0], notes)
    pw("publish", "build", *target)
    pw("publish", "upload", *target, "--live", "--changelog-file", notes)
    pw("publish", "verify", *target)


def report(error):
    if out := getattr(error, "stdout", None):
        print(out.rstrip("\n"))
    warn(error)


def process(packs, publish):
    built = []
    failed = False
    gradle = {}
    order = 0
    for p in packs:
        try:
            targets = []
            for t in json.loads(pw("publish", "list", p.path, capture=True)):
                variant = t.get("variant") or ""
                if Path(t["manifest"]).resolve() != p.path.resolve():
                    raise ValueError(f"unexpected manifest for {p.path}")
                if publish or variant in p.selected:
                    targets.append([t["manifest"]] + ([variant] if variant else []))
            if targets and not publish and p.kind == "modpack":
                pw("-C", p.path.parent, "json", "minify", ".")
        except ERRORS as e:
            report(e)
            failed = True
            continue
        for target in targets:
            try:
                if publish and order:
                    time.sleep(3)
                order += 1
                if p.kind == "modpack":
                    if publish:
                        pw("validate", target[0])
                        pw("-C", p.path.parent, "json", "minify", ".")
                    if pw(
                        "-C",
                        Path(target[0]).parent.joinpath(*target[1:]),
                        "fetch",
                        check=False,
                    ):
                        warn("warning: fetch failed", target)
                if publish:
                    release_target(p, target, gradle)
                    print("published", *target)
                else:
                    out = pw("publish", "build", *target, capture=True)
                    print(out)
                    try:
                        built.append(json.loads(out))
                    except ValueError:
                        warn("could not parse publish build output", target)
                        built.append({})
            except ERRORS as e:
                report(e)
                failed = True
    if not publish:
        TARGETS.write_text(json.dumps(built, indent=2) + "\n")
    return int(failed)


def build(args):
    publish = args.command == "publish"
    if publish or args.stage == "build":
        env["GITHUB_SHA"] = git("rev-parse", "HEAD")
    if publish:
        for source, dest in (("MR", "MODRINTH_TOKEN"), ("CF", "CURSEFORGE_TOKEN")):
            if not env.get(source):
                raise ValueError(f"{source} is not set")
            env[dest] = env[source]
        pw("batch", "refresh")
    start = base("ci/published-main" if publish else "ci/built-main")
    print(f"planning {start}..HEAD")
    paths, packs = changes(start)
    if publish:
        return process([p for p in packs if p.preview(start, "HEAD", paths)], True)
    packs = [p for p in packs if p.kind != "mod"]
    if args.stage == "lint":
        files = [f for f in paths if not f.is_symlink() and f.is_file()]
        failed = False
        for i in range(0, len(files), 500):
            if pw("lint", *files[i : i + 500], check=False):
                failed = True
        return int(failed)
    if args.stage == "validate":
        return int(bool(validate(packs)))
    return process(packs, False)
