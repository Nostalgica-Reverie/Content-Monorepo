## Contributing Guidelines

The Content Monorepo has some guidelines and suggestions to keep the commits of the 30+ projects hosted here trackable.

### Commit Tagging

Please adhere to the [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) handbook for writing your commits. Please also tag your commits according to the project, ie, if you are fixing an issue on Re-Console Main, do fix(rc-main), or fix(rc):.

### Signing

Every commit must be signed with an SSH key. GPG signatures are rejected, since GPG keys carry an email address and SSH keys don't. `install.sh` below turns on SSH signing for your clone; point it at the public half of the key you push with, e.g. `git config user.signingkey ~/.ssh/id_ed25519.pub`, and add that key to your forge account as a signing key so commits show as verified.

### Commit Hooks

Install the repo's hooks once per clone:

```sh
./.tangled/hooks/install.sh
```

The `commit-msg` hook checks the Conventional Commits format and that SSH signing is enabled; the `pre-push` hook checks every commit you push is actually SSH-signed. The `commit-lint` CI workflow runs the same checks, so `--no-verify` won't get a commit merged. jj users (which skips git hooks) can lint on demand with `.tangled/hooks/commit-msg-lint.sh --rev @`.

VSCodium will suggest the Conventional Commits extension from `.vscode/extensions.json`. If a commit is rejected, click "Show Command Output" on the error to see why.

### LFS
Utilize Git LFS for all images or large binary files whenever possible.  

[git-lfs](https://git-lfs.com) must be installed to push. `install.sh` points `core.hooksPath` at `.tangled/hooks`, which hides the hooks `git lfs install` writes to `.git/hooks`, so the repo's own hooks call git-lfs instead (`pre-push` uploads LFS objects after the commit lint passes). If you cloned before installing git-lfs, re-run `install.sh` to enable the LFS filters and fetch the real files. Don't run plain `git lfs install` in this clone; it tries to write hooks into `.tangled/hooks`.

## Tooling
Monorepo3 runs Packwand, a Ziglang based tool that manages modpacks as packages.
