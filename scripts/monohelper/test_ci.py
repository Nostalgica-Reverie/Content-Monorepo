import hashlib
import io
import json
import os
import shutil
import subprocess
import sys
import tarfile
import tempfile
import threading
import unittest
from contextlib import chdir, contextmanager, redirect_stderr, redirect_stdout
from http.client import HTTPException
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from unittest.mock import patch
from urllib.error import HTTPError

import automation
import ci
import main
import release

PINNED = Path(
    os.environ.get("PACKWAND_BIN")
    or Path(__file__).resolve().parents[2] / "packwand-bin/packwand"
).resolve()


@contextmanager
def serve(status=200, body=b"x" * 100, length=1000):
    requests = []

    class Handler(BaseHTTPRequestHandler):
        def do_GET(self):
            requests.append(self.path)
            self.send_response(status)
            self.send_header("Content-Length", str(length))
            self.end_headers()
            self.wfile.write(body)
            self.close_connection = True

        def log_message(self, *args):
            pass

    server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    thread = threading.Thread(target=server.serve_forever, args=(0.01,))
    thread.start()
    try:
        yield f"http://127.0.0.1:{server.server_port}", requests
    finally:
        server.shutdown()
        server.server_close()
        thread.join()


class Fixture(unittest.TestCase):
    def setUp(self):
        self.root = Path(self.enterContext(tempfile.TemporaryDirectory()))
        self.enterContext(chdir(self.root))
        self.enterContext(
            patch.dict(
                os.environ,
                {"PATH": os.environ["PATH"], "HOME": str(self.root)},
                clear=True,
            )
        )
        self.out = self.enterContext(redirect_stdout(io.StringIO()))
        self.err = self.enterContext(redirect_stderr(io.StringIO()))

    def project(self, name="modpacks/demo", kind="modpack", **kw):
        path = Path(name) / "manifest.json"
        path.parent.mkdir(parents=True, exist_ok=True)
        data = {
            "id": path.parent.name,
            "type": kind,
            "pack_format": "pwf:41",
            "version": "2",
            "variants": [
                {"mc_version": "1", "loader": "fabric"},
                {"mc_version": "2", "loader": {"name": "fabric"}},
            ],
        }
        data.update(kw)
        path.write_text(json.dumps(data))
        return ci.Project(path, data)


class Planning(Fixture):
    def test_usage(self):
        for args in (
            "",
            "unknown",
            "build foo",
            "lfs-pull --all --changed",
            "lfs-pull --all --tag a",
            "lfs-pull --changed --changed",
            "commit-and-push -m m",
            "ci-tag",
            "boot-test --client-launcher bad",
            "publish extra",
        ):
            with self.assertRaises(SystemExit) as ex:
                main.parse(args.split())
            self.assertEqual(ex.exception.code, 2)
        with self.assertRaises(SystemExit) as ex:
            main.parse(["help"])
        self.assertEqual(ex.exception.code, 0)
        self.assertEqual(
            main.parse(["commit-and-push", "a", "-m", "m", "b"]).paths, ["a", "b"]
        )

    def test_env_and_packwand_override(self):
        os.environ.update(MPM_STORE="store", MPM_NO_ENGINE="0", PACKWAND_BIN="pw")
        ci.init()
        self.assertEqual(os.environ["MPM_STORE"], str(self.root / "store"))
        self.assertEqual(os.environ["MPM_NO_ENGINE"], "0")
        self.assertEqual(os.environ["MPM_NO_EXPORT_SEAL"], "1")
        Path("pw").touch()
        with patch("ci.run") as run:
            ci.pw("version")
            run.assert_called_once_with(self.root / "pw", "version")

    def test_only_pinned_packwand(self):
        tools = self.root / "tools"
        tools.mkdir()
        (tools / "packwand").write_text("#!/bin/sh\n")
        (tools / "packwand").chmod(0o755)
        os.environ["PATH"] = str(tools)
        pinned = self.root / "packwand-bin/packwand"
        with patch("ci.run") as run:
            with self.assertRaises(SystemExit) as ex:
                ci.pw("version")
            run.assert_not_called()
            self.assertEqual(
                str(ex.exception.code),
                f"monohelper: no Packwand at {pinned}; run monohelper fetch-packwand",
            )
            pinned.parent.mkdir()
            pinned.touch()
            ci.pw("version")
            run.assert_called_once_with(pinned, "version")

    def test_missing_packwand_command(self):
        os.environ.update(MR="mr", CF="cf")
        main_py = Path(__file__).resolve().parent / "main.py"
        subprocess.run(["git", "init", "-q"], check=True)
        subprocess.run(
            [
                "git",
                "-c",
                "user.name=t",
                "-c",
                "user.email=t@t",
                "-c",
                "commit.gpgsign=false",
                "commit",
                "-qm",
                "m",
                "--allow-empty",
            ],
            check=True,
        )
        p = subprocess.run(
            [sys.executable, "-B", main_py, "publish"],
            capture_output=True,
            text=True,
            check=False,
        )
        self.assertEqual((p.returncode, p.stderr.count("\n")), (1, 1), p.stderr)
        self.assertIn("run monohelper fetch-packwand", p.stderr)

    @patch("ci.git")
    def test_bases(self, git):
        os.environ.update(
            CI_INPUT_BASE="custom",
            GITHUB_EVENT_NAME="pull_request_target",
            GITHUB_BASE_REF="main",
        )
        self.assertEqual(ci.base(), "custom")
        git.assert_not_called()
        del os.environ["CI_INPUT_BASE"]
        git.side_effect = ["", "merge"]
        self.assertEqual(ci.base(), "merge")
        del os.environ["GITHUB_BASE_REF"]
        git.side_effect = ["", "abc"]
        self.assertEqual(ci.base(), "refs/tags/ci/built-main")
        fail = subprocess.CalledProcessError(1, "git")
        git.side_effect = [fail, "3", fail, "1"]
        self.assertEqual(ci.base(back=5), "HEAD~2")
        self.assertTrue(ci.base().startswith("4b825dc"))

    def test_keys(self):
        self.assertEqual(
            ci.key({"mc_version": "1", "loader": {"name": "forge"}, "tail": "a"}),
            "1-forge-a",
        )
        p = self.project(
            variants=[
                {"id": "special", "mc_version": "1", "tail": "a"},
                {"mc_version": "1", "loader": "fabric"},
            ]
        )
        self.assertEqual(p.resolve("a-mr"), "special")
        self.assertIsNone(p.resolve("1"))
        self.assertEqual(self.project(pack_format=3).variants, {})
        self.assertEqual(
            self.project(kind="mod", pack_format=3).resolve("1"), "1-fabric"
        )

    def test_changes(self):
        base = self.project("modpacks/.bases/base")
        pack = self.project(
            role={
                "performance_base": {
                    "pack": "base",
                    "mappings": [{"source": "1-cf", "target": "2"}],
                }
            }
        )
        for p in (base, pack):
            (p.path.parent / "1-fabric").mkdir()
        files = [p.path.parent / "1-fabric/ü file" for p in (base, pack)]
        with patch("ci.git", return_value="\0".join(map(str, files)) + "\0"):
            paths, (b, c) = ci.changes("old")
        self.assertEqual(paths, files)
        self.assertEqual(b.selected, {"1-fabric"})
        self.assertEqual(c.selected, {"1-fabric", "2-fabric"})
        self.assertEqual(c.reasons, {"changed", "base"})
        with patch("ci.git", return_value=str(base.path)):
            self.assertEqual(ci.changes("old")[1][1].selected, {"2-fabric"})
        pack.path.write_text("{")
        with self.assertRaisesRegex(ValueError, "demo"):
            ci.projects()

    def test_preview(self):
        p = self.project()
        p.touch("changed", "")
        d = p.path.parent / "lost"
        d.mkdir()
        (d / "pw.lock").touch()
        with (
            patch("ci.changes", return_value=([], [p])),
            patch("ci.pw", return_value=1),
            patch("ci.git", side_effect=["", "manifest", '{"version":"2"}']),
        ):
            self.assertEqual(main.main(["pre-push", "start"]), 1)
        for line in ("publishes (new) -> 2", "changelog.md", "lost/"):
            self.assertIn(line, self.out.getvalue())
        with patch.object(p, "version", return_value="2"):
            self.assertFalse(p.preview("a", "b", []))
        self.assertFalse(self.project("modpacks/.bases/b").preview("a", "b", []))
        self.assertFalse(self.project().preview("a", "b", []))

    def test_lint_batches_and_validation(self):
        files = [Path(str(i)) for i in range(501)]
        for f in files:
            f.touch()
        Path("link").symlink_to("0")
        p = self.project()
        os.environ["CI_INPUT_BASE"] = "start"
        with (
            patch(
                "ci.changes",
                return_value=(
                    files + [Path("link"), Path("gone")],
                    [p, self.project("mods/m", "mod")],
                ),
            ),
            patch("ci.pw", side_effect=[1, 0, 0]) as pw,
        ):
            self.assertEqual(main.main(["build", "lint"]), 1)
            self.assertEqual(main.main(["build", "validate"]), 0)
            self.assertEqual([len(c.args) for c in pw.call_args_list], [501, 2, 2])
            pw.assert_called_with("validate", p.path, check=False)

    def test_build_partial_and_fetch_warning(self):
        p = self.project()
        p.touch("changed", "1-fabric")
        other = self.project("resourcepacks/r", "resourcepack")
        targets = json.dumps(
            [{"manifest": str(p.path.resolve()), "variant": v} for v in p.variants]
        )
        with (
            patch("ci.git", return_value="head"),
            patch("ci.changes", return_value=([], [p, other])),
            patch("ci.pw", side_effect=[targets, 0, 1, '{"ok":true}', "bad"]) as pw,
        ):
            self.assertEqual(main.main(["build", "build"]), 1)
        self.assertEqual(json.loads(ci.TARGETS.read_text()), [{"ok": True}])
        self.assertEqual(pw.call_args_list[3].args[-1], "1-fabric")
        self.assertIn("fetch failed", self.err.getvalue())
        ci.process([], False)
        self.assertEqual(json.loads(ci.TARGETS.read_text()), [])

    def test_publish_secrets_bump_and_sequence(self):
        p = self.project()
        p.touch("changed", "")
        with (
            patch("ci.git", return_value="sha"),
            patch("ci.changes", return_value=([], [p])),
            patch.object(p, "version", side_effect=["1", "2"]),
            patch(
                "ci.pw",
                side_effect=[
                    0,
                    json.dumps([{"manifest": str(p.path)}]),
                    0,
                    0,
                    0,
                    0,
                    0,
                    0,
                    0,
                ],
            ) as pw,
        ):
            self.assertEqual(main.main(["publish"]), 1)
            os.environ.update(MR="mr", CF="cf")
            self.assertEqual(main.main(["publish"]), 0)
            self.assertEqual(
                [x.args[0] for x in pw.call_args_list],
                [
                    "batch",
                    "publish",
                    "validate",
                    "-C",
                    "-C",
                    "changelog",
                    "publish",
                    "publish",
                    "publish",
                ],
            )
            self.assertIn("--live", pw.call_args_list[-2].args)
            self.assertEqual(os.environ["CURSEFORGE_TOKEN"], "cf")

    def test_publish_gating(self):
        def mapping(name):
            return {
                "performance_base": {
                    "pack": name,
                    "mappings": [{"source": "1-fabric", "target": "1-fabric"}],
                }
            }

        self.project("modpacks/.bases/base")
        self.project("modpacks/consumer", role=mapping("base"))
        self.project("modpacks/same")
        self.project("modpacks/bumped")
        paths = [
            f"modpacks/{name}/manifest.json"
            for name in (".bases/base", "same", "bumped")
        ]

        def git(*args):
            if args[0] == "diff":
                return "\0".join(paths)
            if args[0] == "show":
                rev, path = args[1].split(":")
                old = rev != "HEAD" and "same" not in path
                return json.dumps({"version": "1" if old else "2"})
            return "found"

        def pw(*args, **kwargs):
            if args[:2] == ("publish", "list"):
                return json.dumps([{"manifest": str(args[2])}])
            return 0

        os.environ.update(MR="mr", CF="cf", CI_INPUT_BASE="old")
        with (
            patch("ci.git", side_effect=git),
            patch("ci.pw", side_effect=pw) as run,
            patch("ci.time.sleep"),
        ):
            self.assertEqual(main.main(["publish"]), 0)
        uploads = [
            c.args[2] for c in run.call_args_list if c.args[:2] == ("publish", "upload")
        ]
        self.assertEqual(uploads, ["modpacks/bumped/manifest.json"])

    def test_failed_capture_prints_stdout(self):
        p = self.project()
        p.touch("changed", "1-fabric")
        listed = json.dumps([{"manifest": str(p.path), "variant": "1-fabric"}])

        def failure(text):
            return subprocess.CalledProcessError(1, ["packwand"], output=text)

        for effects, text in (
            ([failure("list said why\n")], "list said why"),
            ([listed, 0, 0, failure("build said why\n")], "build said why"),
        ):
            with patch("ci.pw", side_effect=effects):
                self.assertEqual(ci.process([p], False), 1)
            self.assertIn(text, self.out.getvalue())

    def test_null_manifest_objects(self):
        self.project("modpacks/.bases/base")
        for data in ({"role": {"performance_base": None}}, {"pack": None}):
            self.project(**data)
            with (
                patch(
                    "ci.git",
                    side_effect=lambda *a: (
                        "modpacks/demo/manifest.json" if a[0] == "diff" else ""
                    ),
                ),
                patch("ci.pw", return_value=0),
            ):
                self.assertEqual(main.main(["pre-push", "start"]), 1)
            self.assertIn("monohelper pre-push: 'NoneType'", self.err.getvalue())

    def test_message_spellings(self):
        for command in ("commit-and-push", "open-pr"):
            for flag in ("-m", "-message", "--message"):
                a = main.parse([command, flag, "text", "path"])
                self.assertEqual((a.message, a.paths), ("text", ["path"]))
        self.assertEqual(main.parse(["open-pr", "-mtext", "p"]).message, "text")

    def test_launcher(self):
        launcher = Path(__file__).resolve().parent / "monohelper"
        tools = self.root / "tools"
        tools.mkdir()
        link = self.root / "link"
        link.symlink_to(launcher)
        for name in ("dirname", "realpath"):
            (tools / name).symlink_to(shutil.which(name))
        sh = shutil.which("sh")

        def launch():
            return subprocess.run(
                [sh, link, "--help"],
                env={"PATH": str(tools), "PYTHONDONTWRITEBYTECODE": "1"},
                capture_output=True,
                text=True,
                check=False,
            )

        def stub(name, text):
            (tools / name).write_text(f"#!{sh}\n{text}\n")
            (tools / name).chmod(0o755)

        p = launch()
        self.assertEqual((p.returncode, p.stderr.count("\n")), (127, 1))
        self.assertIn("Python 3.12", p.stderr)
        stub("python3", "exit 1")
        stub("uv", 'echo "uv $1"')
        self.assertEqual(launch().stdout, "uv run\n")
        (tools / "python3").unlink()
        self.assertEqual(launch().stdout, "uv run\n")
        (tools / "python3").symlink_to(sys.executable)
        self.assertIn("fetch-packwand", launch().stdout)

    def test_gradle_once_and_publish_failure(self):
        p = self.project("mods/a", "mod")
        targets = json.dumps(
            [{"manifest": str(p.path), "variant": k} for k in p.variants]
        )
        with (
            patch(
                "ci.pw", side_effect=[targets, RuntimeError("failed"), 0, 0, 0]
            ) as pw,
            patch("ci.run", return_value=0) as run,
            patch("ci.time.sleep") as sleep,
        ):
            self.assertEqual(ci.process([p], True), 1)
            run.assert_called_once_with(
                "./gradlew", "build", cwd=p.path.parent, check=False
            )
            sleep.assert_called_once_with(3)
            self.assertIn(p.path.parent / "changelog.md", pw.call_args_list[-2].args)

    @unittest.skipUnless(PINNED.is_file(), "requires the pinned Packwand")
    def test_real_packwand_resourcepack(self):
        p = self.project(
            "resourcepacks/demo",
            "resourcepack",
            variants=[{"mc_version": "26.1.2"}],
        )
        p.data.update(
            name="Demo",
            release_type="release",
            authors=["test"],
            modrinth_id="demo",
            role="none",
        )
        del p.data["pack_format"]
        p.path.write_text(json.dumps(p.data))
        d = p.path.parent / "26.1.2"
        d.mkdir()
        (d / "pack.mcmeta").write_text("{}")
        p.touch("changed", "")
        os.environ["PACKWAND_BIN"] = str(PINNED)
        ci.init()
        self.assertEqual(ci.process([p], False), 0)
        data = json.loads(ci.TARGETS.read_text())[0]
        self.assertTrue(Path(data["artifacts"][0]["path"]).exists())
        self.assertEqual(
            (data["projectType"], data["variant"], data["artifacts"][0]["platform"]),
            ("resourcepack", "26.1.2", "modrinth"),
        )


class Automation(Fixture):
    def test_lfs_urls(self):
        for url in (
            "git@host:org/repo.git",
            "ssh://git@host:22/org/repo",
            "host:org/repo",
        ):
            self.assertEqual(automation.endpoint(url), "https://host/org/repo/info/lfs")
        for url in ("https://host/repo", "/local"):
            self.assertFalse(automation.endpoint(url))

    def test_lfs_auth_and_changed(self):
        os.environ.update(
            GITHUB_ACTIONS="true",
            GITHUB_TOKEN="token",
            GITHUB_SERVER_URL="https://host/",
            GITHUB_REPOSITORY="o/r",
            LFS_URL="url",
        )
        with (
            patch("automation.run", return_value=0) as run,
            patch("automation.base") as base,
            patch(
                "automation.changes",
                return_value=([], [self.project(), self.project("mods/m", "mod")]),
            ),
        ):
            main.main(["lfs-pull", "--changed=3", "--tag", "ci/test"])
            base.assert_called_once_with("ci/test", 3)
            self.assertIn(
                "http.https://host/o/r.git/info/lfs.extraheader",
                run.call_args_list[-2].args,
            )
            self.assertIn("::add-mask::", self.out.getvalue())
            run.assert_called_with(
                "git",
                "lfs",
                "pull",
                "--include",
                "modpacks/demo/**,mods/m/**",
                check=False,
            )

    def test_lfs_empty_fallback_and_retry(self):
        os.environ.update(CI_INPUT_BASE="old", LFS_URL="url")
        with (
            patch("automation.run", return_value=1) as run,
            patch("automation.changes", side_effect=[([], []), ValueError()]),
            patch("automation.time.sleep") as sleep,
        ):
            main.main(["lfs-pull", "--changed"])
            self.assertFalse(any("pull" in c.args for c in run.call_args_list))
            main.main(["lfs-pull", "--changed"])
            run.assert_called_with("git", "lfs", "pull")
            sleep.assert_called_once_with(10)
            main.main(["lfs-pull", "--all"])
            self.assertEqual(sleep.call_count, 2)

    def test_guards_and_tag(self):
        with patch("automation.remote", return_value=1) as remote:
            self.assertEqual(main.main(["commit-and-push", "-m", "msg", "a"]), 1)
            self.assertEqual(main.main(["open-pr", "--preflight"]), 1)
            main.main(["ci-tag", "ci/test"])
            remote.assert_not_called()
            os.environ.update(
                GITHUB_EVENT_NAME="push",
                GITHUB_REF_TYPE="branch",
                GITHUB_REF_NAME="main",
            )
            self.assertEqual(main.main(["ci-tag", "ci/test"]), 1)
            os.environ["GITHUB_ACTIONS"] = "true"
            self.assertEqual(main.main(["ci-tag", "ci/test"]), 0)
            remote.assert_called_once_with(
                "push", "--force", "origin", "HEAD:refs/tags/ci/test"
            )

    def test_signed_rebase_and_no_changes(self):
        os.environ.update(GITHUB_ACTIONS="true", CI_SSH_KEY="fake")
        with (
            patch(
                "automation.run", side_effect=lambda *cmd, **kw: int("diff" in cmd)
            ) as run,
            patch("automation.remote", side_effect=[1, 0, 0]) as remote,
        ):
            self.assertTrue(automation.commit("m", ["a"]))
            self.assertIn("commit.gpgsign=true", run.call_args.args)
            self.assertFalse(run.call_args_list[0].args[-1].exists())
            self.assertIn("--rebase", remote.call_args_list[1].args)
        with (
            patch("automation.run", return_value=0),
            patch("automation.remote") as remote,
        ):
            self.assertFalse(automation.commit("m", ["a"]))
            remote.assert_not_called()
        with patch("automation.run", side_effect=RuntimeError("key")) as run:
            self.assertEqual(main.main(["commit-and-push", "-m", "msg", "a"]), 1)
            self.assertEqual(run.call_count, 1)

    def test_pull_preflight_branch_and_sync(self):
        os.environ.update(GITHUB_ACTIONS="true")
        self.assertEqual(main.main(["open-pr", "--preflight"]), 1)
        os.environ.update(GITHUB_TOKEN="token", GITHUB_REPOSITORY="o/r")
        self.assertEqual(main.main(["open-pr", "--preflight"]), 0)
        args = [
            "open-pr",
            "-m",
            "msg",
            "-title",
            "title",
            "-body-file",
            "body",
            "a",
            "-branch",
        ]
        with self.assertRaises(SystemExit):
            main.main([*args, "main"])
        Path("body").write_text("x" * 70000)
        pull = {"number": 4, "html_url": "test"}
        with (
            patch("automation.git"),
            patch("automation.run", return_value=1),
            patch("automation.remote", side_effect=[1, 0]) as remote,
            patch("automation.time.sleep"),
            patch("automation.api", side_effect=[[], pull, [pull], pull]) as api,
        ):
            self.assertEqual(main.main([*args, "branch"]), 0)
            remote.assert_called_with(
                "push", "--force", "origin", "HEAD:refs/heads/branch"
            )
            self.assertIn("truncated", api.call_args.args[2]["body"])
            automation.sync("branch", "title", "body")
            self.assertEqual(
                [c.args[0] for c in api.call_args_list], ["GET", "POST", "GET", "PATCH"]
            )

    def test_http_retries_and_refusal(self):
        os.environ.update(GITHUB_TOKEN="token", GITHUB_REPOSITORY="o/r")
        with (
            patch(
                "automation.urlopen",
                side_effect=[
                    HTTPError("", 429, "", {}, None),
                    OSError(),
                    io.BytesIO(b"[]"),
                    HTTPError("", 403, "", {}, None),
                ],
            ) as get,
            patch("automation.time.sleep"),
        ):
            self.assertEqual(automation.api("GET", ""), [])
            with self.assertRaises(HTTPError):
                automation.api("GET", "")
            self.assertEqual(get.call_count, 4)

    def test_http_error_text(self):
        os.environ.update(GITHUB_TOKEN="hush", GITHUB_REPOSITORY="o/r")
        body = b'{"message":"Validation Failed \xff"}'
        with serve(422, body, len(body)) as (url, _):
            os.environ["GITHUB_API_URL"] = url
            with self.assertRaises(HTTPError) as ex:
                automation.api("GET", "?head=x")
        text = str(ex.exception)
        for part in ("GET /repos/o/r/pulls: ", "422", "Validation Failed"):
            self.assertIn(part, text)
        self.assertNotIn("hush", text)
        self.assertEqual(ex.exception.code, 422)

    def test_truncated_response(self):
        os.environ.update(GITHUB_TOKEN="token", GITHUB_REPOSITORY="o/r")
        os.environ.update(GITHUB_ACTIONS="true")
        with serve() as (url, requests), patch("automation.time.sleep"):
            os.environ["GITHUB_API_URL"] = url
            with self.assertRaises(HTTPException):
                automation.api("GET", "")
            self.assertEqual(len(requests), 3)
            with patch("automation.commit", return_value=True):
                args = ["open-pr", "-m", "m", "-branch", "b", "-title", "t", "path"]
                self.assertEqual(main.main(args), 1)
        self.assertIn("monohelper open-pr: IncompleteRead", self.err.getvalue())


class Release(Fixture):
    def archive(self, files):
        data = io.BytesIO()
        with tarfile.open(fileobj=data, mode="w:gz") as tar:
            for name, body in files.items():
                info = tarfile.TarInfo(name)
                info.mode = 0o755
                info.size = len(body)
                tar.addfile(info, io.BytesIO(body))
        return data.getvalue()

    def test_tree_cache_pin_and_version(self):
        data = self.archive({"root/bin/packwand": b"binary", "root/share/a": b"data"})
        os.environ.update(
            PACKWAND_SHA256=hashlib.sha256(data).hexdigest(), PACKWAND_TAG="v1"
        )
        with (
            patch("release.urlopen", return_value=io.BytesIO(data)) as get,
            patch("release.run") as run,
        ):
            for i in range(2):
                self.assertEqual(main.main(["fetch-packwand"]), 0)
            get.assert_called_once()
            run.assert_called_with(Path("packwand-bin/packwand"), "version")
            self.assertEqual(Path("packwand-bin/share/a").read_bytes(), b"data")
            self.assertTrue(Path("packwand-bin/packwand").is_symlink())

    def test_member_retry_hash_and_escape(self):
        for key in ("root/bin", "root/../escape"):
            data = self.archive({key: b"tool"})
            args = (Path("tools"), "bin", "tag")
            digest = hashlib.sha256(data).hexdigest()
            with (
                patch(
                    "release.urlopen",
                    side_effect=[OSError(), io.BytesIO(data), io.BytesIO(data)],
                ),
                patch("release.time.sleep"),
            ):
                with self.assertRaisesRegex(ValueError, "sha256"):
                    release.install(*args, "bad", "url", "root/bin")
                if key == "root/bin":
                    self.assertEqual(
                        release.install(*args, digest, "url", key).read_bytes(), b"tool"
                    )
                else:
                    with self.assertRaises(ValueError):
                        release.install(*args, digest, "url", "bin", True)

    def test_truncated_download(self):
        with serve() as (url, requests), patch("release.time.sleep"):
            with self.assertRaisesRegex(OSError, "truncated"):
                release.install(Path("tools"), "bin", "tag", "0", url, "bin")
            self.assertEqual(len(requests), 4)
        self.assertEqual(list(self.root.iterdir()), [])


class Compatibility(Fixture):
    def test_push_limits_and_remote_env(self):
        os.environ["GITHUB_ACTIONS"] = "true"
        with patch(
            "automation.run",
            side_effect=lambda *args, **kwargs: int("push" in args or "diff" in args),
        ) as run:
            with self.assertRaisesRegex(RuntimeError, "push failed"):
                automation.commit("msg", ["a"])
            pushes = [c for c in run.call_args_list if "push" in c.args]
            self.assertEqual(len(pushes), 3)
            self.assertEqual(pushes[0].kwargs["env"]["GIT_TERMINAL_PROMPT"], "0")
            self.assertEqual(pushes[0].kwargs["env"]["GIT_LFS_SKIP_SMUDGE"], "1")

    def test_unparseable_build_response_and_unexpected_target(self):
        p = self.project()
        p.touch("changed", "")
        listed = json.dumps([{"manifest": str(p.path), "variant": "1-fabric"}])
        with patch("ci.pw", side_effect=[listed, 0, 0, "text"]):
            self.assertEqual(ci.process([p], False), 0)
            self.assertEqual(json.loads(ci.TARGETS.read_text()), [{}])
        with patch("ci.pw", return_value='[{"manifest":"elsewhere"}]') as pw:
            self.assertEqual(ci.process([p], True), 1)
            pw.assert_called_once()

    def test_lfs_origin_and_masked_config_failure(self):
        os.environ.update(
            GITHUB_ACTIONS="true",
            GITHUB_TOKEN="secret",
            GITHUB_SERVER_URL="https://host",
            GITHUB_REPOSITORY="org/r",
        )
        with (
            patch("automation.git", return_value="git@host:org/r.git"),
            patch("automation.run", return_value=1) as run,
        ):
            self.assertEqual(main.main(["lfs-pull", "--all"]), 1)
            self.assertEqual(
                run.call_args_list[-2].args,
                ("git", "config", "lfs.url", "https://host/org/r/info/lfs"),
            )
            self.assertNotIn("secret", self.err.getvalue())
            self.assertNotIn(run.call_args.args[-1], self.err.getvalue())
