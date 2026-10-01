#!/usr/bin/env bash

set -euo pipefail

# Resolve the repo root regardless of where this is invoked from.
root="$(git rev-parse --show-toplevel)"
cd "$root"

hooks_dir=".tangled/hooks"

git config core.hooksPath "$hooks_dir"
chmod +x "$hooks_dir"/commit-msg "$hooks_dir"/pre-push "$hooks_dir"/commit-msg-lint.sh 2>/dev/null || true

echo "Installed git hooks: core.hooksPath -> $hooks_dir"

# Commits must be SSH-signed. Configure it for this clone only.
git config gpg.format ssh
git config commit.gpgsign true
echo "Enabled SSH commit signing for this clone"

if [ -z "$(git config user.signingkey 2>/dev/null || true)" ]; then
	echo
	echo "No signing key set; commits will be rejected until one is. Point git at"
	echo "the public half of the SSH key you push with, e.g.:"
	echo "  git config user.signingkey ~/.ssh/id_ed25519.pub"
fi

echo
echo "Note: jj (jujutsu) does not run git hooks. jj users are covered by the"
echo "commit-lint CI workflow; lint locally on demand with:"
echo "  .tangled/hooks/commit-msg-lint.sh --rev @"
