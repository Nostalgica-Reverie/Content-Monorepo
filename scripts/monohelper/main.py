import argparse
import sys
import tarfile

import automation
import boot
import ci
import release


def parse(argv):
    parser = argparse.ArgumentParser(prog="monohelper", allow_abbrev=False)
    commands = parser.add_subparsers(required=True, dest="command")

    def command(name, handler, help):
        p = commands.add_parser(name, help=help, allow_abbrev=False)
        p.set_defaults(handler=handler, parser=p)
        return p

    command("fetch-packwand", release.packwand, "install the pinned Packwand CLI")
    command("publish", ci.build, "publish projects with version changes")
    command(
        "ci-tag", automation.tag, "move a workflow tag on pushes to main"
    ).add_argument("tag")
    command("build", ci.build, "check or build changed projects").add_argument(
        "stage", choices=("lint", "validate", "build")
    )
    p = command("pre-push", ci.preview, "preview validation and publishing")
    p.add_argument("base")
    p.add_argument("head", nargs="?", default="HEAD")
    p = command("lfs-pull", automation.lfs, "fetch LFS objects")
    group = p.add_mutually_exclusive_group(required=True)
    group.add_argument("--all", action="store_true")
    group.add_argument("--changed", type=int, nargs="?", const=1)
    p.add_argument("--tag")
    for name in ("commit-and-push", "open-pr"):
        pr = name == "open-pr"
        p = command(
            name,
            automation.push,
            "open or update a pull request" if pr else "commit and push paths to main",
        )
        p.add_argument("-m", "-message", "--message", required=not pr)
        p.add_argument("paths", nargs="*" if pr else "+")
        if pr:
            for flag in ("branch", "title", "body-file"):
                p.add_argument("-" + flag, "--" + flag)
            p.add_argument("-preflight", "--preflight", action="store_true")
    for name in ("boot-test", "dep-check"):
        p = command(
            name,
            boot.main,
            "check dependencies"
            + (" and boot server and client" if name == "boot-test" else ""),
        )
        for flag in ("no-deps", "no-server", "no-client", "keep", "json"):
            p.add_argument("--" + flag, action="store_true")
        for flag, value in (
            ("server-timeout", 600.0),
            ("client-timeout", 900.0),
            ("settle", 30.0),
            ("server-memory", "3G"),
            ("client-memory", "4G"),
            ("jobs", 0),
            ("memory", ""),
        ):
            p.add_argument("--" + flag, type=type(value), default=value)
        p.add_argument(
            "--client-launcher", choices=("builtin", "portablemc"), default="builtin"
        )
        p.add_argument("packs", nargs="*")
    if argv == ["help"]:
        argv = ["--help"]
    if argv and argv[0] in ("boot-test", "dep-check", "commit-and-push", "open-pr"):
        p = commands.choices[argv[0]]
        a = p.parse_intermixed_args(argv[1:])
        a.command = argv[0]
    else:
        a = parser.parse_args(argv)
    if a.command == "lfs-pull" and (
        a.all
        and a.tag
        or sum(x.split("=")[0] in ("--all", "--changed") for x in argv) != 1
    ):
        parser.error("choose --all or --changed [N] [--tag TAG]")
    if a.command == "commit-and-push" and not a.message:
        parser.error("a commit message is required")
    if a.command == "ci-tag" and not a.tag:
        parser.error("a tag is required")
    return a


def main(argv):
    a = parse(argv)
    ci.init()
    try:
        return a.handler(a) or 0
    except (
        *ci.ERRORS,
        tarfile.TarError,
        KeyError,
        TypeError,
        AttributeError,
    ) as e:
        ci.warn(f"monohelper {a.command}: {e}")
        return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
