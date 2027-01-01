## Contributing Guidelines

The Content Monorepo has some guidelines and suggestions to keep the commits of the 30+ projects hosted here trackable.

If you are an outside contributor, you are free to make changes and open pull requests. However, monorepo3 is structured in a specific way for a reason, uses our internal tooling and is held to a high quality standard. We may ask for extensive reviews on changes, and may not accept yours dependent on pack/project. Please do not take this as a slight.

### Commit Tagging

Please adhere to the [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) handbook for writing your commits. Please also tag your commits according to the project, ie, if you are fixing an issue on Re-Console Main, do fix(rc-main), or fix(rc):.

### Signing

Every commit must be signed with an SSH key. GPG signatures are rejected, since GPG keys carry an email address and SSH keys don't. `install.sh` below turns on SSH signing for your clone; point it at the public half of the key you push with, e.g. `git config user.signingkey ~/.ssh/id_ed25519.pub`, and add that key to your forge account as a signing key so commits show as verified.

### Commit Hooks

Install the repo's hooks once per clone:

```sh
./.github/hooks/install.sh
```

The `commit-msg` hook checks the Conventional Commits format and that SSH signing is enabled; the `pre-push` hook checks every commit you push is actually SSH-signed. The `commit-lint` CI workflow runs the same checks, so `--no-verify` won't get a commit merged. jj users (which skips git hooks) can lint on demand with `.github/hooks/commit-msg-lint.sh --rev @`.

`pre-push` also previews what CI will do with the projects you changed: what `validate` will reject, what publishes (only projects whose `version` changed), and pack folders nothing builds. It only warns and never stops a push. You need Python 3.12 or newer, or uv. Run these commands from the repo root. The launcher uses the checked-out Python source and fetches CI's pinned Packwand on request.

```sh
./scripts/monohelper/monohelper fetch-packwand
./scripts/monohelper/monohelper pre-push origin/main
(cd scripts/monohelper && python3 -m unittest)
```

VSCodium will suggest the Conventional Commits extension from `.vscode/extensions.json`. If a commit is rejected, click "Show Command Output" on the error to see why.

### LFS
Utilize Git LFS for all images or large binary files whenever possible.  

[git-lfs](https://git-lfs.com) must be installed to push. `install.sh` points `core.hooksPath` at `.github/hooks`, which hides the hooks `git lfs install` writes to `.git/hooks`, so the repo's own hooks call git-lfs instead (`pre-push` uploads LFS objects after the commit lint passes). If you cloned before installing git-lfs, re-run `install.sh` to enable the LFS filters and fetch the real files. Don't run plain `git lfs install` in this clone; it tries to write hooks into `.github/hooks`.

# Tooling
Monorepo3 runs Packwand, a Rust based tool that manages modpacks as packages. CI uses Packwand 27, which only takes packs in the `pwf:41` format: run `packwand lift` in an older pack first. This is a CLI tool you can install [here](https://tangled.org/omoso.tngl.sh/packtools).

We recommend using VSCode or VSCodium for development. These editors are intuitive and easy to work with, so you can get started quickly with a terminal and an editor.

For help, run ``packwand``. This gives you a list of commands!

### Nix
On x86-64 Linux or WSL with [Nix](https://nixos.org) 2.35 or newer and flakes enabled, run `nix develop` in the repo root. It opens a shell with the Packwand version CI uses, MonoHelper, Python, Git LFS, Java 25 and the linters. The lint workflows use the smaller `nix develop .#lint`. `nix run . -- <command>` runs only Packwand. Older Nix versions work too, but they copy the whole repo whenever a file changes.

The flake reads the Packwand version from `scripts/monohelper/release.py`, so that is the only place to update it.

## MonoHelper
MonoHelper is a Python program used here in the Monorepo for CI/CD and help. You do not need to utilize this yourself.

TLDR;
- All the CI runs is Monohelper on top of Packwand

## PackLSP
PackLSP is an optional add-on for VSCodium (.vsix) that adds in a language server for KubeJS, Packwand config files and ZenScript. This is an OCaml tool and lives in the same repo as Packwand.