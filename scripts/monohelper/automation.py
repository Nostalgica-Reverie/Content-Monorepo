import base64
import json
import re
import subprocess
import time
from contextlib import suppress
from http.client import HTTPException
from pathlib import Path
from tempfile import TemporaryDirectory
from urllib.error import HTTPError
from urllib.parse import urlencode, urlsplit
from urllib.request import Request, urlopen

from ci import ERRORS, base, changes, env, git, run, warn


def endpoint(remote):
    pattern = (
        r"ssh://(?:[^@/]+@)?([^:/]+)(?::\d+)?/(.+)"
        if "://" in remote
        else r"(?:[^@/]+@)?([^:/]+):(.+)"
    )
    m = re.fullmatch(pattern, remote)
    return (
        f"https://{m[1]}/{m[2].lstrip('/').removesuffix('.git')}/info/lfs" if m else ""
    )


def lfs(a):
    run("git", "checkout", "-B", "main", env=dict(env, GIT_LFS_SKIP_SMUDGE="1"))
    run("git", "lfs", "install", "--local")
    settings = {
        "lfs.concurrenttransfers": env.get("LFS_CONCURRENT_TRANSFERS") or "64",
        "lfs.transfer.maxretries": "20",
        "lfs.transfer.maxretrydelay": "10",
    }
    url = env.get("LFS_URL")
    if not url:
        try:
            url = endpoint(git("remote", "get-url", "origin"))
        except subprocess.CalledProcessError:
            pass
    if url:
        settings["lfs.url"] = url
    for k, v in settings.items():
        run("git", "config", k, v)
    token, server, repo = (
        env.get(k) for k in ("GITHUB_TOKEN", "GITHUB_SERVER_URL", "GITHUB_REPOSITORY")
    )
    if env.get("GITHUB_ACTIONS") == "true" and token and server and repo:
        encoded = base64.b64encode(f"x-access-token:{token}".encode()).decode()
        print("::add-mask::" + encoded, flush=True)
        if run(
            "git",
            "config",
            f"http.{server.rstrip('/')}/{repo}.git/info/lfs.extraheader",
            "AUTHORIZATION: basic " + encoded,
            check=False,
        ):
            raise RuntimeError("LFS authentication configuration failed")
    pull = ["git", "lfs", "pull"]
    if not a.all:
        try:
            _, packs = changes(base(a.tag or "ci/built-main", a.changed))
            if not packs:
                print("no pack changes; nothing to pull")
                return
            pull.extend(["--include", ",".join(f"{p.path.parent}/**" for p in packs)])
        except ERRORS as e:
            warn(e, "pulling everything")
    if run(*pull, check=False):
        time.sleep(10)
        run(*pull)


def guard():
    if env.get("GITHUB_ACTIONS") != "true":
        raise RuntimeError("pushing requires GitHub Actions")
    if not env.get("BOT_TOKEN"):
        warn("warning: GITHUB_TOKEN does not trigger workflows")


def remote(*args):
    return run(
        "git",
        *args,
        env=dict(env, GIT_LFS_SKIP_SMUDGE="1", GIT_TERMINAL_PROMPT="0"),
        check=False,
    )


def tag(a):
    if [env.get("GITHUB_" + x) for x in ("EVENT_NAME", "REF_TYPE", "REF_NAME")] != [
        "push",
        "branch",
        "main",
    ]:
        return
    guard()
    if remote("push", "--force", "origin", "HEAD:refs/tags/" + a.tag):
        warn("warning: could not move", a.tag)
    else:
        print(a.tag, "now marks this commit")


def commit(message, paths, branch=None):
    guard()
    if branch:
        git("check-ref-format", "refs/heads/" + branch)
    with TemporaryDirectory() as temp:
        config = [
            "-c",
            "user.name=github-actions[bot]",
            "-c",
            "user.email=41898282+github-actions[bot]@users.noreply.github.com",
        ]
        if secret := env.get("CI_SSH_KEY"):
            key = Path(temp) / "id_ed25519"
            key.touch(mode=0o600)
            key.write_text(secret.rstrip("\n") + "\n")
            run("ssh-keygen", "-y", "-P", "", "-f", key, capture=True)
            run("ssh-keygen", "-lf", key)
            config.extend(
                [
                    "-c",
                    "gpg.format=ssh",
                    "-c",
                    f"user.signingkey={key}",
                    "-c",
                    "commit.gpgsign=true",
                ]
            )
        else:
            warn("warning: CI_SSH_KEY missing, unsigned commits fail commit-lint")
        run("git", "add", "--", *paths)
        code = run("git", "diff", "--cached", "--quiet", check=False)
        if not code:
            print("nothing to commit")
            return False
        if code != 1:
            raise RuntimeError("git diff failed")
        run("git", *config, "commit", "-m", message)
        for attempt in range(1, 4):
            if not remote(
                "push",
                *(["--force"] if branch else []),
                "origin",
                "HEAD:refs/heads/" + (branch or "main"),
            ):
                return True
            if attempt == 3:
                break
            if branch:
                time.sleep(5 * attempt)
            elif remote(*config, "pull", "--rebase", "origin", "main"):
                raise RuntimeError("rebase failed")
        raise RuntimeError("push failed")


def describe(method, url, error):
    body = b""
    if error.fp:
        with suppress(OSError, HTTPException):
            body = error.read(2000)
    message = f"{method} {urlsplit(url).path}: {body.decode(errors='replace')}"
    return HTTPError(url, error.code, message, error.headers, None)


def api(method, suffix, data=None):
    root = (env.get("GITHUB_API_URL") or "https://api.github.com").rstrip("/")
    token = env.get("BOT_TOKEN") or env["GITHUB_TOKEN"]
    request = Request(
        f"{root}/repos/{env['GITHUB_REPOSITORY']}/pulls{suffix}",
        method=method,
        headers={
            "Authorization": "Bearer " + token,
            "Content-Type": "application/json",
        },
        data=json.dumps(data).encode() if data else None,
    )
    for attempt in range(1, 4):
        try:
            with urlopen(request, timeout=60) as result:
                return json.load(result)
        except (OSError, HTTPException) as e:
            if (
                attempt == 3
                or isinstance(e, HTTPError)
                and e.code < 500
                and e.code != 429
            ):
                if isinstance(e, HTTPError):
                    raise describe(method, request.full_url, e) from e
                raise
            time.sleep(5 * attempt)


def sync(branch, title, body):
    owner = env["GITHUB_REPOSITORY"].split("/")[0]
    query = urlencode({"state": "open", "head": owner + ":" + branch, "base": "main"})
    pulls = api("GET", "?" + query)
    if len(body.encode()) > 60000:
        body = (
            body.encode()[:60000].decode(errors="ignore")
            + "\n\n…(truncated; the full report is in the workflow log)\n"
        )
    data = {"title": title, "body": body}
    if pulls:
        pull = api("PATCH", f"/{pulls[0]['number']}", data)
    else:
        pull = api("POST", "", dict(data, head=branch, base="main"))
    print(
        "updated" if pulls else "opened",
        f"pull request #{pull['number']}",
        pull["html_url"],
    )


def push(a):
    if a.command == "commit-and-push":
        commit(a.message, a.paths)
        return
    guard()
    if not env.get("GITHUB_REPOSITORY") or not (
        env.get("BOT_TOKEN") or env.get("GITHUB_TOKEN")
    ):
        raise RuntimeError(
            "open-pr needs GITHUB_REPOSITORY and BOT_TOKEN or GITHUB_TOKEN"
        )
    if a.preflight:
        print("open-pr: the variables it needs are set")
        return
    if not all((a.message, a.branch, a.title, a.paths)) or a.branch == "main":
        a.parser.error("provide -m, -branch (other than main), -title and paths")
    body = Path(a.body_file).read_text() if a.body_file else ""
    if commit(a.message, a.paths, a.branch):
        sync(a.branch, a.title, body)
