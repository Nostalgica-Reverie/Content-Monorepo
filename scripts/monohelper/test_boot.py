import hashlib
import io
import json
import os
import re
import sys
import threading
import time
import unittest
import zipfile
from contextlib import nullcontext, redirect_stdout
from pathlib import Path
from unittest.mock import Mock, patch

import boot
import ci
import deps
import game
import main
from test_ci import Fixture, serve


def archive(files):
    data = io.BytesIO()
    with zipfile.ZipFile(data, "w") as z:
        for k, v in files.items():
            z.writestr(k, v if isinstance(v, (bytes, str)) else json.dumps(v))
    return data.getvalue()


def jar(name, **kw):
    return archive({"fabric.mod.json": dict(id=name, **kw)})


def pack(path="demo.mrpack", loader="fabric-loader", mc="1.21.1", files=None):
    p = Path(path)
    p.write_bytes(
        archive(
            {
                "modrinth.index.json": {
                    "dependencies": {"minecraft": mc, loader: "0.16.14"},
                    "files": [],
                },
                **(files or {}),
            }
        )
    )
    return p.resolve()


def sample():
    return pack(
        files={
            "overrides/mods/caves.jar": jar(
                "caves", depends={"geckolib": ">=4.7", "minecraft": "~1.20"}
            ),
            "client-overrides/mods/lib.jar": jar(
                "lib", version="4.7.6", provides=["geckolib"]
            ),
            "overrides/config/fabric_loader_dependencies.json": {
                "version": 1,
                "overrides": {"caves": {"-depends": {"minecraft": ""}}},
            },
        }
    )


class Versions(unittest.TestCase):
    def test_fabric(self):
        for spec, v, want in [
            ("*", "1.0", True),
            (">=1.21.5", "26.1.2", True),
            (">=1.21.5", "1.21.4", False),
            ("~1.20", "1.20.6", True),
            ("~1.20", "1.21", False),
            ("^4.7", "4.9.3+1.21.1", True),
            ("^4.7", "5.0.0", False),
            ("1.20.x", "1.20.4", True),
            ("1.20.x", "1.21", False),
            (">=0.16.0 <0.17", "0.16.14", True),
            (">=0.16.0 <0.17", "0.17.2", False),
            ([">=2.0", "1.5"], "1.5.0", True),
            (">=1.0.0-beta.2", "1.0.0-beta.10", True),
            (">=1.0.0", "1.0.0-rc.1", False),
            (">=1.0", "${version}", True),
            ("=mc1.21-2.0", "mc1.21-2.0", True),
            (">=1.21.5-", "1.21.5-pre1", True),
        ]:
            with self.subTest(spec=spec, v=v):
                self.assertEqual(deps.fabric(spec, v), want)

    def test_maven(self):
        for spec, v, want in [
            ("", "1.0", True),
            ("*", "1.0", True),
            ("4.7", "1.0", True),
            ("[4.7.6,)", "4.7.6", True),
            ("[4.7.6,)", "4.7.5", False),
            ("[4.9.3,5)", "4.10", True),
            ("[4.9.3,5)", "5.0.0", False),
            ("[4.9.3,5)", "5.0.0-beta.1", True),
            ("(,1.21.2)", "1.21.1", True),
            ("[1.21.1]", "1.21.1.0", True),
            ("[1.21.1]", "1.21.2", False),
            ("[1,2),[3,)", "3.1", True),
            ("[1,2),[3,)", "2.5", False),
            ("[2.0-rc1,)", "2.0", True),
            ("[2.0,)", "2.0-SNAPSHOT", False),
            ("[21.1.0,)", "21.1.268", True),
        ]:
            with self.subTest(spec=spec, v=v):
                self.assertEqual(deps.maven(spec, v), want)

    def test_metadata(self):
        self.assertIsNone(deps.metadata("quilt", "1.21"))
        self.assertIsNone(deps.metadata("forge", "1.12.2"))
        self.assertEqual(deps.metadata("neoforge", "1.20.1"), "META-INF/mods.toml")
        self.assertEqual(
            deps.metadata("neoforge", "26.1"), "META-INF/neoforge.mods.toml"
        )

    def test_builtin_overrides_and_breaks(self):
        mods = [
            deps.Mod("a", "1", name, [], [("fabricloader", "incompatible", ">=0.15")])
            for name in ("1.jar", "2.jar")
        ]
        errors = deps.check(
            mods,
            "server",
            "fabric",
            "1.21.1",
            "0.16.14",
            {"minecraft": {"+depends": {"fabricloader": ">=0.20"}}},
        )
        self.assertEqual(len(errors), 4)
        self.assertIn(
            "server: minecraft requires fabricloader >=0.20, but the server has fabricloader 0.16.14",
            errors,
        )
        self.assertTrue(any("2 jars" in e for e in errors))
        self.assertEqual(
            deps.fabric_deps(
                {"depends": {"old": "*"}}, {"depends": {}, "+depends": {"a": "*"}}
            ),
            [("a", "required", "*")],
        )

    def test_support_matrix(self):
        for loader, mc, version, dep, spec, ok in [
            ("neoforge", "1.21.1", "21.1.268", "neoforge", "[21.0,21.1]", True),
            ("neoforge", "1.21.1", "21.1.268", "neoforge", "[20.4,21.0.100]", False),
            ("neoforge", "1.21.8", "21.8.40", "minecraft", "[1.21.7]", True),
            ("forge", "1.20.1", "47.4.0", "minecraft", "[1.20]", False),
            ("neoforge", "1.20.1", "1.20.1-47.1", "forge", "[47.1]", True),
        ]:
            mod = deps.Mod("a", "1", "a.jar", [], [(dep, "required", spec)])
            self.assertEqual(not deps.check([mod], "client", loader, mc, version), ok)

    def test_neo_jarjar_manifest_and_sides(self):
        metadata = """[[mods]]
modId="a"
version="${file.jarVersion}"
[[dependencies.a]]
modId="missing"
side="CLIENT"
[[dependencies.a]]
modId="minecraft"
type="optional"
versionRange="[1.20]"
[[dependencies.a]]
modId="ignored"
type="discouraged"
"""
        file = deps.metadata("neoforge", "1.21.1")
        child = archive(
            {
                file: metadata,
                "META-INF/MANIFEST.MF": "Implementation-Version: 1.\r\n 23\r\n",
            }
        )
        data = archive(
            {
                "META-INF/jarjar/metadata.json": {"jars": [{"path": "nested.jar"}]},
                "nested.jar": child,
            }
        )
        for side, n in (("client", 2), ("server", 1)):
            mods = list(deps.read_jar(io.BytesIO(data), "lib", file, side, {}, set()))
            self.assertEqual(mods[0].version, "1.23")
            self.assertEqual(mods[0].jar, "lib > nested.jar")
            self.assertEqual(len(deps.check(mods, side, "neoforge", "1.21.1", "21")), n)

    def test_nested_fabric_narrowing_and_alternatives(self):
        data = archive(
            {
                "fabric.mod.json": {
                    "environment": "client",
                    "id": "p",
                    "jars": [{"file": "1"}, {"file": "2"}],
                },
                "1": jar("mod", depends={"minecraft": "<26.1"}),
                "2": jar("mod", depends={"minecraft": ">=26.1"}),
            }
        )

        def read(side):
            return list(
                deps.read_jar(
                    io.BytesIO(data), "p.jar", "fabric.mod.json", side, {}, set()
                )
            )

        self.assertFalse(read("server"))
        self.assertEqual(len(read("client")), 3)
        self.assertFalse(deps.check(read("client"), "client", "fabric", "26.1", "0.17"))


NEO = "META-INF/neoforge.mods.toml"


def neo(body, **files):
    return archive({NEO: body, **files})


def mods_toml(extra="", version='"2"'):
    return f'[[mods]]\nmodId="lib"\nversion={version}\n{extra}'


NEEDS_LIB = (
    '[[mods]]\nmodId="user"\nversion="1"\n[[dependencies.user]]\n'
    'modId="lib"\ntype="required"\nversionRange="[1,)"\n'
)


class Oddities(unittest.TestCase):
    def check(self, jars, loader="neoforge"):
        warnings = set()
        file = deps.metadata(loader, "1.21.1")
        mods = []
        for i, data in enumerate(jars):
            mods += deps.read_jar(
                io.BytesIO(data), f"{i}.jar", file, "client", {}, warnings
            )
        version = "21.1.200" if loader == "neoforge" else "0.17.2"
        return deps.check(mods, "client", loader, "1.21.1", version), warnings

    def test_odd_but_readable_toml(self):
        needs = neo(NEEDS_LIB)
        for name, lib in (
            ("float version", mods_toml(version="1.0")),
            ("dependency list", mods_toml('[[dependencies]]\nmodId="x"\n')),
            ("dependency table", mods_toml('[dependencies.lib]\nmodId="x"\n')),
            ("latin1", mods_toml('authors="J\xe9"\n').encode("latin-1")),
            (
                "odd types",
                mods_toml(
                    "[[dependencies.lib]]\nmodId=1\n[[dependencies.lib]]\n"
                    'modId="minecraft"\ntype=1\nside=1\nversionRange=1\n'
                ),
            ),
        ):
            with self.subTest(name):
                self.assertEqual(self.check([neo(lib), needs]), ([], set()))

    def test_rejected_toml_keeps_the_mod(self):
        needs = neo(NEEDS_LIB)
        child = neo(mods_toml().replace('"lib"', '"nested"'))
        nested = {
            "META-INF/jarjar/metadata.json": {"jars": [{"path": "n.jar"}]},
            "n.jar": child,
        }
        for name, lib in (
            ("duplicate key", mods_toml('version="2"\n')),
            ("bad escape", mods_toml('description="a\\d"\n')),
            ("control character", mods_toml('description="a\x07b"\n')),
            ("multi-line inline", 'mods=[{modId="lib",\nversion="2"}]\n'),
        ):
            with self.subTest(name):
                jar = neo(lib, **nested)
                problems, warnings = self.check([jar, needs])
                self.assertEqual(problems, [])
                self.assertEqual(len(warnings), 1)
                mods = deps.read_jar(io.BytesIO(jar), "a", NEO, "client", {}, set())
                self.assertEqual(
                    [(m.id, m.version) for m in mods], [("lib", "2"), ("nested", "2")]
                )

    def test_odd_fabric_json(self):
        def fab(**kw):
            return jar("a", **kw)

        for name, data, warned in (
            ("object spec", fab(version="1", depends={"minecraft": {"v": 1}}), 0),
            ("number in list", fab(depends={"minecraft": [1]}), 0),
            ("nulls", fab(depends=None, breaks=None, provides=None, jars=None), 0),
            ("null version", fab(version=None), 0),
            ("array", archive({"fabric.mod.json": []}), 1),
            ("int version", fab(version=1), 1),
        ):
            with self.subTest(name):
                problems, warnings = self.check(
                    [data, jar("b", depends={"minecraft": ">=1"})], "fabric"
                )
                self.assertEqual((problems, len(warnings)), ([], warned))


class Boot(Fixture):
    def setUp(self):
        super().setUp()
        self.enterContext(
            patch.multiple(game, CACHE=self.root / "cache", WORK=self.root / "work")
        )
        game.CANCEL.clear()
        self.addCleanup(game.CANCEL.clear)

    def report(self, *args, code=0):
        with redirect_stdout(io.StringIO()) as out:
            self.assertEqual(main.main([*map(str, args), "--json"]), code)
        report = json.loads(out.getvalue())
        self.assertEqual(report["schema"], "boot-test/1")
        self.assertEqual(report["harness"]["name"], "monohelper boot-test")
        return report["results"]

    def test_side_specific_dependency_failure(self):
        (r,) = self.report("dep-check", sample(), code=1)
        self.assertEqual((r["cause"], r["outcome"]), ("pack", "deps"))
        self.assertEqual(
            r["detail"],
            "server: caves (mods/caves.jar) requires geckolib >=4.7, which the server doesn't have",
        )
        self.assertEqual(r["evidence"]["log_excerpts"][0]["text"], r["detail"])

    def test_override_error_and_unreadable(self):
        path = pack(
            files={"overrides/config/fabric_loader_dependencies.json": {"version": 2}}
        )
        self.assertEqual(self.report("dep-check", path, code=1)[0]["cause"], "pack")
        path = pack(files={"overrides/mods/bad.jar": b"bad"})
        self.assertIn(
            "1 jar(s) unreadable", self.report("dep-check", path)[0]["detail"]
        )

    def test_built_and_empty(self):
        self.assertEqual(main.main(["dep-check"]), 1)
        ci.TARGETS.write_text("[]")
        self.assertEqual(self.report("boot-test"), [])
        artifacts = [
            {"path": str(pack()), "platform": "modrinth", "exists": True},
            {"path": "missing", "platform": "modrinth", "exists": False},
            {"path": "other", "platform": "curseforge", "exists": True},
        ]
        ci.TARGETS.write_text(
            json.dumps(
                [{"projectType": k, "artifacts": artifacts} for k in ("modpack", "mod")]
            )
        )
        self.assertEqual(len(self.report("dep-check")), 1)

    def test_skips_setup_and_order(self):
        paths = [
            pack("forge.mrpack", "forge", "1.12.2"),
            pack("quilt.mrpack", "quilt-loader"),
            pack("fabric.mrpack"),
            "missing",
        ]
        results = self.report("dep-check", paths[0], "--jobs", "3", *paths[1:], code=1)
        self.assertEqual(
            [x["outcome"] for x in results], ["skipped", "skipped", "pass", "setup"]
        )
        self.assertEqual(
            self.report("boot-test", "--no-deps", paths[0])[0]["stage"], "-"
        )

    def test_github_summary_and_tally(self):
        r = game.Result("a:b,ü", "client", "fail", "x|y%\n" + "ü" * 301, 1.234, "game")
        data = boot.record(r, {})
        self.assertEqual((data["duration_ms"], data["rung"]), (1234, "V6"))
        self.assertEqual(boot.summary([data]), 1)
        self.assertNotIn("::error", self.out.getvalue())
        os.environ.update(GITHUB_ACTIONS="true", GITHUB_STEP_SUMMARY="summary")
        boot.summary([data, boot.record(game.Result("p", "-", "skip", "none"), {})])
        self.assertIn("::notice", self.out.getvalue())
        self.assertIn("a%3Ab%2Cü", self.out.getvalue())
        self.assertIn("x|y%25%0A", self.out.getvalue())
        self.assertIn(r"x\|y", Path("summary").read_text())
        self.assertIn("1 skipped, 1 failed (game 1)", self.out.getvalue())
        for detail, outcome in [
            ("timed out after", "timeout"),
            ("did not stop within", "timeout"),
            ("cancelled: signal", "cancelled"),
        ]:
            r.detail = detail
            self.assertEqual(boot.outcome(r), outcome)

    def test_jobs_memory(self):
        for val, expected in [
            ("512m", 512 << 20),
            ("3G", 3 << 30),
            ("64K", 65536),
            ("1048576", 1 << 20),
            ("bad", 0),
            ("-3G", 0),
        ]:
            self.assertEqual(boot.memory(val), expected)
        args = main.parse(
            ["boot-test", "--memory", "10G", "--client-launcher", "portablemc"]
        )
        self.assertEqual(boot.jobs(10, args), 1)
        args.no_client = True
        self.assertLessEqual(boot.jobs(100, args), 2)
        args.jobs = 3
        self.assertEqual(boot.jobs(10, args), 3)

    def test_cache_warming_and_expiration(self):
        old = time.time() - 31 * 86400
        for name in ("libraries/a", "portablemc/.used", "portablemc/a", "unused"):
            f = game.CACHE / name
            f.parent.mkdir(parents=True, exist_ok=True)
            f.touch()
            os.utime(f, (old, old))
        game.mark("key", "libraries")
        self.assertTrue(game.warm("key"))
        marker = game.CACHE / "warm/key"
        os.utime(marker, (old, old))
        self.assertFalse(game.warm("key"))
        game.prune_cache()
        self.assertTrue((game.CACHE / "libraries/a").exists())
        self.assertFalse((game.CACHE / "portablemc").exists())
        self.assertFalse((game.CACHE / "unused").exists())

    def test_fetch_fallback_dedupe_hash_and_cache(self):
        dest = self.root / "dest"
        job = {
            "urls": ["https://test/1", "https://test/2"],
            "dest": dest,
            "sha1": hashlib.sha1(b"ok").hexdigest(),
        }
        with patch(
            "game.urlopen", side_effect=[io.BytesIO(b"wrong"), io.BytesIO(b"ok")]
        ) as get:
            game.fetch_all([job, job])
            game.fetch(**job)
            self.assertEqual(get.call_count, 2)
            self.assertEqual(dest.read_bytes(), b"ok")
        with self.assertRaises(RuntimeError):
            game.fetch_all([{"urls": [], "dest": self.root / "other"}])

    def test_safe_join_and_hardlinks(self):
        for path in ("../escape", "a/../../b", "/tmp/file"):
            with self.assertRaises(RuntimeError):
                game.safe_join(self.root, path)
        self.assertEqual(game.safe_join(self.root, "a/../b"), self.root / "b")
        h = hashlib.sha512(b"ok").hexdigest()
        cache = game.CACHE / "mods" / h[:2] / h
        cache.parent.mkdir(parents=True)
        cache.write_bytes(b"ok")
        file = {"path": "mods/a.jar", "hashes": {"sha512": h}, "downloads": []}
        with zipfile.ZipFile(
            io.BytesIO(
                archive(
                    {
                        "overrides/mods/a.jar": b"new",
                        "server-overrides/mods/a.jar": b"last",
                    }
                )
            )
        ) as z:
            game.install_pack(z, {"files": [file]}, "server", self.root)
        self.assertEqual(cache.read_bytes(), b"ok")
        self.assertEqual(Path("mods/a.jar").read_bytes(), b"last")

    def test_profile_options_and_headless(self):
        self.assertEqual(game.offline_uuid(), "7b90daab686e3656b055db6ffe0bfab3")
        self.assertEqual(game.maven_path("a.b:c:1:n"), "a/b/c/1/c-1-n.jar")
        libs = game.libraries(
            [{"libraries": [{"name": "a:b:2"}]}, {"libraries": [{"name": "a:b:1"}]}]
        )
        self.assertEqual(len(libs), 1)
        self.assertIn("b-2.jar", libs[0]["urls"])
        self.assertFalse(
            game.allowed([{"action": "allow", "os": {"name": "windows"}}], {})
        )
        self.assertEqual(
            game.expand(
                [
                    "${x}",
                    {
                        "rules": [{"action": "allow", "features": {"ok": True}}],
                        "value": ["${a}"],
                    },
                ],
                {"ok": True},
                {"a": "b"},
            ),
            ["${x}", "b"],
        )
        p = Path("options.txt")
        p.write_text("lang:x\nrenderDistance:12\n")
        game.set_options(p)
        self.assertTrue(p.read_text().startswith("lang:x"))
        self.assertIn("renderDistance:6", p.read_text())
        p.write_text("a=1\nb=x\n")
        game.set_properties(p, {"a": "2", "c": "3"})
        self.assertEqual(p.read_text(), "a=2\nb=x\nc=3\n")
        self.assertEqual(game.headless_env(":9")["SDL_VIDEO_FORCE_EGL"], "1")
        os.environ.update(SDL_VIDEO_FORCE_EGL="0", DISPLAY=":0")
        with (
            patch("game.shutil.which", return_value=None),
            game.virtual_display(p) as display,
        ):
            self.assertEqual(game.headless_env(display)["SDL_VIDEO_FORCE_EGL"], "0")

    def test_forge_launch_and_installer(self):
        with self.assertRaises(ValueError):
            game.forge_launch(self.root)
        Path("forge-a.jar").touch()
        Path("forge-a-installer.jar").touch()
        self.assertEqual(game.forge_launch(self.root), ["-jar", "forge-a.jar"])
        args = Path("libraries/net/neoforged/neoforge/21/unix_args.txt")
        args.parent.mkdir(parents=True)
        args.touch()
        self.assertEqual(game.forge_launch(self.root), ["@" + str(args)])
        self.assertTrue(
            game.installer_url("1.20.1", "neoforge", "47").endswith(
                "forge/1.20.1-47/forge-1.20.1-47-installer.jar"
            )
        )
        self.assertIn("neoforge-21", game.installer_url("1.21", "neoforge", "21"))
        self.assertIn("forge-1.12.2-14", game.installer_url("1.12.2", "forge", "14"))

    def test_portable_versions_and_preinstall(self):
        with (
            patch("game.ARCH", "x86_64"),
            patch("release.portable", return_value="pmc"),
            patch("game.install") as install,
        ):
            for loader, mc, v, want in [
                ("fabric", "1.21", "1", "fabric:1.21:1"),
                ("quilt", "1.20", "2", "quilt:1.20:2"),
                ("forge", "1.12.2", "14", "forge::1.12.2-14"),
                ("forge", "1.20.1", "1.20.1-47", "forge::1.20.1-47"),
                ("neoforge", "1.21", "21", "neoforge::21"),
            ]:
                self.assertEqual(game.prepare("p", mc, loader, v)[-1], want)
                self.assertEqual(install.call_args.args[0][-1], "--dry")
        self.assertTrue(game.legacy("1.12.2"))
        self.assertFalse(game.legacy("1.21"))

    def fake(self, code):
        g = game.Game(
            [sys.executable, "-uc", code],
            self.root,
            self.root / "client.log",
            {"ready": re.compile("ready"), "nogl": re.compile("no gl")},
        )
        self.addCleanup(g.kill)
        return g

    def test_watcher(self):
        g = self.fake("import time; print('ready');time.sleep(20)")
        self.assertIsNone(g.wait_for("ready", 3))
        self.assertIsNone(g.survive(0.01))
        self.assertIn("timed out", g.wait_for("other", 0.01))
        game.CANCEL.set()
        self.assertIn("cancelled", g.wait_for("other", 1))

    def test_exit_signal_crash_and_opengl(self):
        for code, want in [
            ("exit(3)", "exited (3)"),
            ("import os;os.kill(os.getpid(),9)", "exited (-9)"),
            ("print('---- Minecraft Crash Report ----')", "crashed"),
            ("import time;print('no gl');time.sleep(10)", "no OpenGL"),
        ]:
            self.assertIn(want, self.fake(code).wait_for("ready", 3))

    def test_crash_evidence(self):
        d = self.root / "client/crash-reports"
        d.mkdir(parents=True)
        (d / "a.txt").write_text("Description: oops\nFailure message: mod failed\n")
        r = game.failure(self.fake("exit()"), "crashed", 1)
        self.assertIn("oops: mod failed", r.detail)
        self.assertEqual([e["source"] for e in r.excerpts], ["log", "crash-report"])

    def test_disconnect_and_lost_server(self):
        g = Mock(seen={"joined": "x"})
        g.problem.return_value = None
        self.assertIsNone(game.joined(g, g, 0))
        g.seen["left"] = "lost"
        self.assertIn("disconnected", game.joined(g, g, 0))
        self.assertIn(
            "server went down", game.joined(g, Mock(seen={}, problem=lambda: "exit"), 0)
        )

    def test_server_client_pipeline(self):
        real = game.Game

        def fake(cmd, cwd, log, patterns, **kwargs):
            if cwd.name == "server":
                script = "import os;os.mkdir('world');print('[INFO]: Done (1s)');print('[INFO]: BootTest joined the game');input()"
            else:
                script = "import time;print('[INFO]: BootTest joined the game');time.sleep(10)"
            return real([sys.executable, "-uc", script], cwd, log, patterns, **kwargs)

        with (
            patch("game.vanilla_version", return_value={"id": "1.21.1"}),
            patch("game.server_cmd", return_value=("java", [])),
            patch("game.builtin", return_value=["java"]) as builtin,
            patch("game.prepare", return_value=["pmc"]),
            patch("game.virtual_display", return_value=nullcontext(":1")),
            patch("game.free_port", return_value=12345),
            patch("game.Game", side_effect=fake) as process,
        ):
            args = [
                "boot-test",
                pack(),
                "--settle",
                "0.05",
                "--client-timeout",
                "3",
                "--server-timeout",
                "3",
            ]
            result = self.report(*args)
            self.assertEqual([r["status"] for r in result], ["pass"] * 3)
            self.assertEqual(builtin.call_args.args[-2].name, "world")
            self.assertFalse((game.WORK / "demo").exists())
            s, c = self.report(
                *args, "--client-launcher", "portablemc", "--keep", "--no-deps"
            )
            self.assertEqual((s["rung"], c["rung"]), ("V5", "V6"))
            self.assertIn("--join-server", process.call_args.args[0])
            self.assertTrue((game.WORK / "demo/server.log").exists())

    def test_metadata_retry_and_vanilla_hash(self):
        body = b'{"id":"1.21"}'
        manifest = {
            "versions": [
                {
                    "id": "1.21",
                    "sha1": hashlib.sha1(body).hexdigest(),
                    "url": "https://test/version",
                }
            ]
        }
        with (
            patch(
                "game.urlopen",
                side_effect=[
                    OSError(),
                    io.BytesIO(json.dumps(manifest).encode()),
                    io.BytesIO(body),
                ],
            ),
            patch.object(game.CANCEL, "wait") as wait,
        ):
            self.assertEqual(game.vanilla_version("1.21"), {"id": "1.21"})
            wait.assert_called_once_with(5)
        with (
            patch("game.fetch_json", return_value=manifest),
            self.assertRaises(RuntimeError),
        ):
            game.vanilla_version("unknown")

    def test_java_version_and_exact_runner_jdk(self):
        with patch("game.subprocess.run") as run:
            for text, want in [
                ('java version "1.8.0"', 8),
                ('openjdk version "25.0.1"', 25),
                ("bad", 0),
            ]:
                run.return_value.stderr = text
                self.assertEqual(game.java_major("java"), want)
        os.environ.update(JAVA_HOME_8_X64="/runner", JAVA_HOME="/other")
        with (
            patch("game.os.access", return_value=True),
            patch(
                "game.java_major",
                side_effect=lambda p: 8 if p == "/runner/bin/java" else 25,
            ),
            patch("game.Path.glob", return_value=[]),
        ):
            self.assertEqual(game.find_java(8, True), "/runner/bin/java")
            self.assertEqual(game.find_java(8), "/other/bin/java")
            with self.assertRaises(RuntimeError):
                game.find_java(30)

    def test_builtin_profile_world_assets_and_classpath(self):
        (game.WORK / "demo/client").mkdir(parents=True)
        world = self.root / "world"
        world.mkdir()
        (world / "level.dat").touch()
        Path("assets.json").write_text('{"objects":{"foo":{"hash":"abcdef"}}}')
        version = {
            "id": "1",
            "libraries": [
                {
                    "name": "a:b:1",
                    "downloads": {"artifact": {"path": "lib.jar", "url": "url"}},
                }
            ],
            "downloads": {"client": {"url": "client", "sha1": "hash"}},
            "assetIndex": {"id": "i", "url": "index", "sha1": "hash"},
            "javaVersion": {"majorVersion": 21},
            "arguments": {
                "jvm": ["-cp", "${classpath}"],
                "game": ["${quickPlaySingleplayer}"],
            },
        }
        profile = {
            "id": "fabric",
            "mainClass": "Main",
            "libraries": [],
            "arguments": {"game": ["${auth_player_name}"]},
        }
        with (
            patch("game.fetch_json", return_value=profile),
            patch("game.fetch", return_value=Path("assets.json")),
            patch("game.fetch_all") as fetch,
            patch("game.find_java", return_value="java"),
        ):
            cmd = game.builtin(
                "demo",
                {"dependencies": {"fabric-loader": "2"}},
                version,
                world,
                main.parse(["boot-test"]),
            )
        self.assertEqual(cmd[-3:], ["Main", "boot-test", "BootTest"])
        self.assertIn("lib.jar", cmd[-4])
        self.assertEqual(
            fetch.call_args.args[0][-1]["dest"], game.CACHE / "assets/objects/ab/abcdef"
        )
        self.assertTrue((game.WORK / "demo/client/saves/boot-test/level.dat").exists())

    def test_fabric_server_setup(self):
        folder = self.root / "server"
        folder.mkdir()
        version = {
            "id": "1",
            "javaVersion": {"majorVersion": 21},
            "downloads": {"server": {"url": "server", "sha1": "hash"}},
        }
        with (
            patch("game.fetch_json", return_value=[{"version": "2", "stable": True}]),
            patch("game.fetch", side_effect=lambda url, dest, **kwargs: dest),
            patch("game.find_java", return_value="java"),
        ):
            java, launch = game.server_cmd(folder, version, "fabric", "3")
        self.assertEqual(java, "java")
        self.assertEqual(launch[1].name, "fabric-server-1-3-2.jar")
        self.assertTrue((folder / ".fabric/remappedJars").is_symlink())
        self.assertIn(
            "1-server.jar", (folder / "fabric-server-launcher.properties").read_text()
        )

    def test_legacy_forge_installer_and_java_fallback(self):
        folder = self.root / "server"
        folder.mkdir()
        (folder / "forge-14.jar").touch()
        version = {"id": "1.12.2", "javaVersion": {"majorVersion": 8}}
        with (
            patch("game.fetch", return_value="installer"),
            patch("game.find_java", side_effect=[RuntimeError(), "java8"]),
            patch("game.install") as install,
            patch("game.prepare") as prepare,
        ):
            self.assertEqual(
                game.server_cmd(folder, version, "forge", "14"),
                ("java8", ["-jar", "forge-14.jar"]),
            )
            prepare.assert_called_once()
            self.assertIn("--installServer", install.call_args.args[0])
            self.assertTrue(game.warm("forge-1.12.2-14"))

    def test_install_log_and_cancel(self):
        with self.assertRaisesRegex(RuntimeError, "oops"):
            game.install([sys.executable, "-c", "print('oops');exit(1)"], Path("log"))
        game.CANCEL.set()
        with self.assertRaisesRegex(RuntimeError, "cancelled"):
            game.install(
                [sys.executable, "-c", "import time;time.sleep(15)"], Path("log")
            )

    def test_stage_errors_do_not_hide_other_results(self):
        with (
            patch("game.vanilla_version", return_value={}),
            patch("game.server", side_effect=RuntimeError("server failed")),
            patch("game.client", side_effect=RuntimeError("client failed")),
            patch("boot.dependencies", side_effect=OSError("download failed")),
        ):
            result = self.report(
                "boot-test",
                pack(),
                "--client-launcher",
                "portablemc",
                pack("q.mrpack", "quilt-loader"),
                code=1,
            )
            self.assertEqual(
                [r["status"] for r in result],
                ["fail", "fail", "fail", "fail", "skip", "fail"],
            )
            self.assertEqual(result[0]["outcome"], "setup")
            self.assertEqual(result[2]["detail"], "client failed")

    def test_shutdown_failure(self):
        server = Mock(log=self.root / "server.log", tail=[])
        server.problem.return_value = None
        server.proc.wait.side_effect = game.subprocess.TimeoutExpired("java", 120)
        result = game.stop(server, game.Result("p", "server", "pass", "ready"))
        self.assertEqual(boot.outcome(result), "timeout")
        server.kill.assert_called_once()

    def test_display_number_and_cleanup(self):
        def launch(*args, pass_fds, **kwargs):
            os.write(pass_fds[0], b"22\n")
            return proc

        proc = Mock()
        with (
            patch("game.shutil.which", return_value="Xvfb"),
            patch("game.subprocess.Popen", side_effect=launch),
            game.virtual_display(Path("x.log")) as display,
        ):
            self.assertEqual(display, ":22")
        proc.terminate.assert_called_once()

    def test_termination_exit_code(self):
        import signal

        def terminate(*args):
            signal.raise_signal(signal.SIGTERM)
            return []

        with patch("boot.parallel", side_effect=terminate):
            self.report("boot-test", pack(), code=143)

    def test_truncated_download(self):
        with serve() as (url, requests), patch.object(game.CANCEL, "wait"):
            with self.assertRaisesRegex(RuntimeError, "truncated"):
                game.fetch(url, self.root / "installer.jar")
            self.assertEqual(len(requests), 3)
            with self.assertRaisesRegex(RuntimeError, "IncompleteRead"):
                game.fetch_json(url)
        self.assertEqual(list(self.root.iterdir()), [])

    def test_nonzero_exit_after_stop_passes(self):
        g = game.Game(
            [sys.executable, "-c", "input();exit(1)"],
            self.root,
            self.root / "server.log",
            {},
            stdin=game.subprocess.PIPE,
        )
        result = game.stop(g, game.Result("p", "server", "pass", "ready"))
        self.assertEqual((g.proc.returncode, result.status), (1, "pass"))

    def test_client_limits(self):
        os.environ.pop("LP_NUM_THREADS", None)
        self.assertEqual(game.headless_env(":9")["LP_NUM_THREADS"], "4")
        os.environ["LP_NUM_THREADS"] = "2"
        self.assertEqual(game.headless_env(":9")["LP_NUM_THREADS"], "2")
        g = Mock()
        g.proc.pid = 1
        with patch("game.os.killpg"):
            game.Game.kill(g)
        self.assertEqual(g.proc.wait.call_args_list[0].args, (20,))
        g = Mock(seen={})
        g.proc.poll.return_value = 0
        game.Game.problem(g)
        g.reader.join.assert_called_once_with(5)
        g.seen = {"nogl": "no gl", "crash": "boom"}
        self.assertEqual(game.Game.problem(g), "crashed: boom")

    def test_parallel_output_is_not_interleaved(self):
        barrier = threading.Barrier(2, timeout=5)

        def one(path, a):
            for step in range(3):
                barrier.wait()
                print(path.stem, step)
            return [path.stem]

        paths = [Path("a.mrpack"), Path("b.mrpack")]
        with (
            patch("boot.one", side_effect=one),
            patch("boot.jobs", return_value=2),
            redirect_stdout(io.StringIO()) as out,
        ):
            self.assertEqual(boot.parallel(paths, None), ["a", "b"])
        text = re.sub(r"after \d+s", "", out.getvalue())
        for name in "ab":
            block = "".join(f"{name} {i}\n" for i in range(3))
            self.assertIn(f"{block}({name} finished )", text)

    def test_portablemc_pin(self):
        with patch("release.install") as install:
            game.release.portable(game.CACHE)
            self.assertEqual(
                install.call_args.args[-1],
                "portablemc-5.0.6-linux-x86_64-gnu/portablemc",
            )
