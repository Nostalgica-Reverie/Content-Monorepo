import io
import json
import re
import tomllib
import zipfile
from collections import defaultdict
from dataclasses import dataclass
from itertools import zip_longest


def semver(value):
    core, sep, pre = value.split("+")[0].partition("-")
    parts = tuple(map(int, core.split(".")))
    suffix = (
        tuple((0, int(p)) if p.isdigit() else (1, p) for p in pre.split("."))
        if pre
        else ()
    )
    return parts, not sep, suffix


def predicate(term, version):
    if term == "*":
        return True
    op, raw = re.fullmatch(r"(>=|<=|>|<|=|~|\^)?(.*)", term).groups()
    try:
        v, final, pre = semver(version)
        wild = re.search(r"(?:^|\.)([xX*])(?:\.[xX*])*$", raw)
        if wild:
            prefix = (
                tuple(map(int, raw[: wild.start()].split("."))) if wild.start() else ()
            )
            return (v + (0,) * len(prefix))[: len(prefix)] == prefix
        w, release, suffix = semver(raw)
    except ValueError:
        return True
    length = max(len(v), len(w), 2)
    v = v + (0,) * (length - len(v))
    w = w + (0,) * (length - len(w))
    a, b = (v, final, pre), (w, release, suffix)
    return {
        ">": a > b,
        ">=": a >= b,
        "<": a < b,
        "<=": a <= b,
        "~": a >= b and v[:2] == w[:2],
        "^": a >= b and v[0] == w[0],
    }.get(op, a == b)


def fabric(spec, version):
    choices = spec if isinstance(spec, list) else [spec]
    if not all(isinstance(s, str) for s in choices):
        return True
    return not choices or any(
        all(predicate(t, version) for t in s.split()) for s in choices
    )


ranks = {
    q: i
    for i, group in enumerate(
        (
            "alpha a",
            "beta b",
            "milestone m",
            "rc cr",
            "snapshot",
            "ga final release",
            "sp",
        )
    )
    for q in group.split()
}


def items(v):
    parts = [
        (1, int(t)) if t.isdigit() else (0, ranks.get(t, 7), "" if t in ranks else t)
        for t in re.findall(r"\d+|[^\d._+-]+", v.lower())
    ]
    while parts and parts[-1] in ((1, 0), (0, 5, "")):
        parts.pop()
    return parts


def compare(a, b):
    for x, y in zip_longest(items(a), items(b)):
        if x is None:
            x = (1, 0) if y[0] else (0, 5, "")
        if y is None:
            y = (1, 0) if x[0] else (0, 5, "")
        if x != y:
            return 1 if x > y else -1
    return 0


def maven(spec, v):
    spans = re.findall(r"([\[(])([^\])]*)([\])])", spec)
    if not spans or not v:
        return True
    for left, inner, right in spans:
        lo, sep, hi = inner.partition(",")
        if not sep:
            hi = lo
        if lo.strip() and compare(v, lo.strip()) < int(left == "("):
            continue
        if hi.strip() and compare(v, hi.strip()) > -int(right == ")"):
            continue
        return True
    return False


def metadata(loader, mc):
    if loader == "fabric":
        return "fabric.mod.json"
    if loader == "neoforge" and predicate(">=1.20.5", mc):
        return "META-INF/neoforge.mods.toml"
    if loader == "neoforge" or loader == "forge" and predicate(">=1.13", mc):
        return "META-INF/mods.toml"


@dataclass
class Mod:
    id: str
    version: str
    jar: str
    provides: list
    deps: list


def fabric_deps(data, override):
    result = []
    for key, kind in (("depends", "required"), ("breaks", "incompatible")):
        deps = (override.get(key, data.get(key)) or {}) | (
            override.get("+" + key) or {}
        )
        for name in sorted(deps.keys() - (override.get("-" + key) or {}).keys()):
            result.append((name, kind, deps[name]))
    return result


def tables(value):
    return [t for t in value if isinstance(t, dict)] if isinstance(value, list) else []


def text_or(value, default):
    return value if isinstance(value, str) else default


def forge_mods(doc, jar, impl, modern, side):
    dependencies = doc.get("dependencies")
    if not isinstance(dependencies, dict):
        dependencies = {}
    for mod in tables(doc.get("mods")):
        name = text_or(mod.get("modId"), "")
        if not name:
            continue
        version = text_or(mod.get("version"), "").replace("${file.jarVersion}", impl)
        deps = []
        for d in tables(dependencies.get(name)):
            ident = text_or(d.get("modId"), "")
            wanted = text_or(d.get("side"), "both").lower()
            if not ident or wanted not in ("both", side):
                continue
            mandatory = d.get("mandatory")
            if not isinstance(mandatory, bool):
                mandatory = modern
            kind = text_or(
                d.get("type"), "required" if mandatory else "optional"
            ).lower()
            if kind in ("required", "optional", "incompatible"):
                deps.append((ident, kind, text_or(d.get("versionRange"), "*")))
        yield Mod(name, "" if "${" in version else version, jar, [], deps)


def scan_toml(text):
    header = r"""(?m)^[ \t]*\[\[?[\w."' \t-]+\]\]?[ \t\r]*(?:#.*)?$"""
    sections = re.split(r"(?m)^[ \t]*\[\[[ \t]*mods[ \t]*\]\].*$", text)[1:]
    chunks = [re.split(header, s)[0] for s in sections]
    if inline := re.search(r"(?ms)^[ \t]*mods\s*=\s*\[(.*?)\]", text):
        chunks += re.findall(r"(?s)\{.*?\}", inline[1])
    field = r"""(?m)(?:^|[{,])[ \t]*(modId|version)[ \t]*=[ \t]*(["'])(.*?)\2"""
    return {"mods": [{k: v for k, _, v in re.findall(field, c)} for c in chunks]}


def read_jar(src, name, file, side, overrides, warnings):
    try:
        with zipfile.ZipFile(src) as z:

            def read(path):
                if z.getinfo(path).file_size > 256 << 20:
                    raise ValueError("over 256 MiB")
                return z.read(path)

            children = []
            if file == "fabric.mod.json":
                if file not in z.namelist():
                    return
                data = json.loads(read(file), strict=False)
                if (
                    data.get("environment") in ("client", "server")
                    and data["environment"] != side
                ):
                    return
                ident = data["id"]
                version = data.get("version")
                if version is None:
                    version = ""
                provides = data.get("provides") or []
                if not all(isinstance(v, str) for v in [ident, version, *provides]):
                    raise ValueError(f"{file}: id, version or provides is not a string")
                yield Mod(
                    ident,
                    version,
                    name,
                    provides,
                    fabric_deps(data, overrides.get(ident) or {}),
                )
                children = [j["file"] for j in data.get("jars") or []]
            else:
                if file in z.namelist():
                    mf = "META-INF/MANIFEST.MF"
                    text = (
                        read(mf).decode(errors="replace") if mf in z.namelist() else ""
                    )
                    impl = dict(
                        line.split(": ", 1)
                        for line in re.sub(r"\r?\n ", "", text).splitlines()
                        if ": " in line
                    ).get("Implementation-Version", "")
                    source = read(file).decode("utf-8-sig", errors="replace")
                    try:
                        doc = tomllib.loads(source)
                    except tomllib.TOMLDecodeError as e:
                        warnings.add(f"{name}: {file}: {e}")
                        doc = scan_toml(source)
                    yield from forge_mods(doc, name, impl, "neoforge" in file, side)
                meta = "META-INF/jarjar/metadata.json"
                if meta in z.namelist():
                    children = [
                        j["path"] for j in json.loads(read(meta)).get("jars") or []
                    ]
            for path in children:
                if path in z.namelist():
                    yield from read_jar(
                        io.BytesIO(read(path)),
                        name + " > " + path,
                        file,
                        side,
                        overrides,
                        warnings,
                    )
    except (
        AttributeError,
        ValueError,
        KeyError,
        TypeError,
        OSError,
        zipfile.BadZipFile,
    ) as e:
        warnings.add(f"{name}: {e}")


matrix = {
    ("neoforge", "1.21.1"): {"minecraft": "1.21", "neoforge": "21.0.166"},
    ("neoforge", "1.21.8"): {"minecraft": "1.21.7", "neoforge": "21.7.26-beta"},
    ("forge", "1.19.2"): {"minecraft": "1.19.1", "forge": "42.0.9"},
    ("forge", "1.20.1"): {"forge": "47.1.79"},
    ("forge", "1.21.1"): {"minecraft": "1.21", "forge": "51.0.33"},
}


def check(mods, side, loader, mc, version, overrides=None):
    version = version.removeprefix(mc + "-")
    builtin = {"minecraft": mc}
    if loader == "fabric":
        builtin.update(fabricloader=version, java="")
        if predicate(">=0.15", version):
            builtin["mixinextras"] = ""
    else:
        builtin[loader] = version
        if loader == "neoforge" and not predicate(">=1.20.2", mc):
            builtin["forge"] = version
    if loader == "fabric" and overrides:
        mods = mods + [
            Mod(i, v, "", [], fabric_deps({}, overrides.get(i) or {}))
            for i, v in builtin.items()
        ]
        builtin = {}
    alt = matrix.get((loader, mc), {})
    match = fabric if loader == "fabric" else maven

    def providers(mods):
        result = defaultdict(list)
        for ident, v in builtin.items():
            result[ident].append((ident, v))
        for mod in mods:
            for ident in [mod.id, *mod.provides]:
                result[ident].append((mod.id, mod.version))
        return result

    def issues(mod, available):
        for ident, kind, spec in mod.deps:
            have = available[ident]
            ok = any(
                match(spec, v) or ident in alt and match(spec, alt[ident])
                for _, v in have
            )
            if (
                kind == "incompatible"
                and not ok
                or kind != "incompatible"
                and (ok or kind == "optional" and not have)
            ):
                continue
            verb = {
                "required": "requires",
                "optional": "only works with",
                "incompatible": "is incompatible with",
            }[kind]
            want = " || ".join(spec) if isinstance(spec, list) else spec
            who = f"{mod.id} ({mod.jar})" if mod.jar else mod.id
            prefix = f"{who} {verb} {ident} {want}"
            versions = ", ".join(
                (ident + (f" (from {i})" if i != ident else "") + " " + v).strip()
                for i, v in have
            )
            yield prefix + (
                f", but the {side} has {versions}"
                if have
                else f", which the {side} doesn't have"
            )

    available = providers(mods)
    if loader == "fabric":
        clean = {m.id for m in mods if " > " in m.jar and not any(issues(m, available))}
        mods = [
            m
            for m in mods
            if " > " not in m.jar or m.id not in clean or not any(issues(m, available))
        ]
        available = providers(mods)
    jars = defaultdict(set)
    problems = []
    for mod in mods:
        if mod.jar and " > " not in mod.jar:
            jars[mod.id].add(mod.jar)
        problems.extend(issues(mod, available))
    for ident, paths in jars.items():
        if len(paths) > 1:
            problems.append(
                f"mod id {ident} comes from {len(paths)} jars: {', '.join(sorted(paths))}"
            )
    return [f"{side}: {p}" for p in sorted(problems)]


def scan(folder, side, loader, mc, version, warnings):
    override = folder / "config/fabric_loader_dependencies.json"
    overrides = {}
    if loader == "fabric" and override.exists():
        data = json.loads(override.read_text())
        if data.get("version") != 1:
            raise ValueError(
                "config/fabric_loader_dependencies.json: expected version 1"
            )
        overrides = data.get("overrides") or {}
    mods = []
    for jar in sorted((folder / "mods").glob("*")):
        if jar.suffix.lower() == ".jar":
            mods.extend(
                read_jar(
                    jar,
                    "mods/" + jar.name,
                    metadata(loader, mc),
                    side,
                    overrides,
                    warnings,
                )
            )
    return sum(" > " not in m.jar for m in mods), check(
        mods, side, loader, mc, version, overrides
    )
