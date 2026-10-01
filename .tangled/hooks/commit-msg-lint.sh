#!/usr/bin/env bash
#
# commit-msg-lint.sh — enforce the repo's commit policy:
#
#   1. Conventional Commits   https://www.conventionalcommits.org/en/v1.0.0/
#
#        type(scope)!: short description
#
#        Optional body, separated from the summary by a blank line.
#
#      Scope is the project tag (e.g. `fix(rc-main): ...`, see CONTRIBUTING.md).
#
#   2. SSH-signed commits. GPG is rejected: GPG keys embed an email address,
#      SSH keys don't. The commit-msg hook runs before git signs the commit, so
#      --file only checks SSH signing is configured; --rev, --range and --revs
#      check the commit object carries an SSH signature. Signature *validity*
#      is not verified (CI has no allowed-signers list).
#
# Usage:
#   commit-msg-lint.sh --file <path>     # lint a message file (git commit-msg hook)
#   commit-msg-lint.sh --rev  <rev>      # lint one commit
#   commit-msg-lint.sh --range <a> <b>   # lint every commit in a..b (exclusive of a)
#   commit-msg-lint.sh --revs            # lint commit SHAs read from stdin (pre-push)
#   ... | commit-msg-lint.sh             # lint a message on stdin
#
# Flags:
#   --strict   treat warnings as errors (exit non-zero on warnings too)
#
# Exit status: 0 = clean, 1 = at least one error (or warning under --strict).

set -euo pipefail

# Conventional Commits types accepted (lowercase only).
TYPES="feat fix docs style refactor perf test build ci chore revert"

# Summary length above which we warn. Not a hard limit.
MAX_SUMMARY_LEN=72

STRICT=0
errors=0
warnings=0

err()  { printf '  \033[31merror\033[0m  %s\n' "$1" >&2; errors=$((errors + 1)); }
warn() { printf '  \033[33mwarn\033[0m   %s\n' "$1" >&2; warnings=$((warnings + 1)); }

# clean_message <message> — drop everything from the `git commit -v` scissors
# line down, then strip comment lines and surplus whitespace like git does.
clean_message() {
	printf '%s\n' "$1" |
		sed '/^. -\{24\} >8 -\{24\}$/,$d' |
		git stripspace --strip-comments
}

# lint_message <label> <message> <signed: ssh|gpg|no|config>
#
# Validates a single commit message. <label> is used only in diagnostics.
lint_message() {
	local label="$1" msg="$2" signed="$3"
	local before="$errors"

	msg="$(clean_message "$msg")"

	local -a lines=()
	while IFS= read -r line || [ -n "$line" ]; do
		lines+=("$line")
	done <<<"$msg"

	local summary="${lines[0]:-}"

	if [ -z "${summary// /}" ]; then
		err "$label: empty commit message"
		return 0
	fi

	# Merges and rebase fixup/squash markers don't follow the format and are
	# either generated or squashed away before landing.
	case "$summary" in
		"Merge "* | "fixup! "* | "squash! "* | "amend! "*)
			return 0
			;;
	esac

	# --- Conventional Commits ------------------------------------------------

	# `git revert`'s default `Revert "..."` summary is accepted as-is.
	if [[ "$summary" != "Revert \""* ]]; then
		local re='^([a-z]+)(\([^()]+\))?(!)?: (.*)$'
		if [[ ! "$summary" =~ $re ]]; then
			err "$label: summary must be \"type(scope): description\" (Conventional Commits)"
		else
			local type="${BASH_REMATCH[1]}" desc="${BASH_REMATCH[4]}"
			case " $TYPES " in
				*" $type "*) ;;
				*) err "$label: unknown type \"$type\" (allowed: $TYPES)" ;;
			esac
			if [ -z "${desc// /}" ]; then
				err "$label: summary has no description after \"$type:\""
			fi
		fi
	fi

	if [ "${#summary}" -gt "$MAX_SUMMARY_LEN" ]; then
		warn "$label: summary is ${#summary} chars (prefer under $MAX_SUMMARY_LEN)"
	fi

	if [ "${#lines[@]}" -gt 1 ] && [ -n "${lines[1]// /}" ]; then
		err "$label: leave a blank line between the summary and the body"
	fi

	# --- signing -------------------------------------------------------------

	case "$signed" in
		no)
			err "$label: commit is not signed (run .tangled/hooks/install.sh to set up SSH signing)"
			;;
		gpg)
			err "$label: commit is GPG-signed; this repo requires SSH signing"
			;;
		config)
			if [ "$(git config --bool commit.gpgsign 2>/dev/null || true)" != "true" ]; then
				err "$label: commit signing is not enabled (run .tangled/hooks/install.sh)"
			fi
			if [ "$(git config gpg.format 2>/dev/null || true)" != "ssh" ]; then
				err "$label: this repo requires SSH signing (run \`git config gpg.format ssh\`)"
			fi
			if [ -z "$(git config user.signingkey 2>/dev/null || true)" ]; then
				err "$label: no signing key set (run \`git config user.signingkey ~/.ssh/id_ed25519.pub\`)"
			fi
			;;
	esac

	if [ "$errors" -eq "$before" ]; then
		printf '  \033[32mok\033[0m     %s\n' "$label" >&2
	fi
}

# lint_rev <rev> — lint a committed revision, including its signature.
lint_rev() {
	local rev="$1" label header signed=no
	label="$(git rev-parse --short "$rev"): $(git log -1 --format=%s "$rev")"
	header="$(git cat-file commit "$rev" | sed '/^$/q')"
	if grep -qE '^gpgsig(-sha256)? -----BEGIN SSH SIGNATURE-----' <<<"$header"; then
		signed=ssh
	elif grep -qE '^gpgsig(-sha256)? ' <<<"$header"; then
		signed=gpg
	fi
	lint_message "$label" "$(git log -1 --format=%B "$rev")" "$signed"
}

# --- argument handling -------------------------------------------------------

mode="stdin"
a=""
b=""

while [ "$#" -gt 0 ]; do
	case "$1" in
		--strict) STRICT=1; shift ;;
		--file)   mode="file";  a="${2:-}"; shift 2 ;;
		--rev)    mode="rev";   a="${2:-}"; shift 2 ;;
		--range)  mode="range"; a="${2:-}"; b="${3:-}"; shift 3 ;;
		--revs)   mode="revs";  shift ;;
		-h | --help)
			sed -n '2,29p' "$0"; exit 0 ;;
		*) shift ;;
	esac
done

case "$mode" in
	file)
		lint_message "commit message" "$(cat "$a")" config
		;;
	stdin)
		lint_message "(stdin)" "$(cat)" config
		;;
	rev)
		lint_rev "$a"
		;;
	range | revs)
		if [ "$mode" = "range" ]; then
			revs="$(git rev-list --no-merges "$a..$b")"
		else
			revs="$(cat)"
		fi
		if [ -z "$revs" ]; then
			echo "commit-msg-lint: no commits to lint" >&2
			exit 0
		fi
		while IFS= read -r rev; do
			[ -z "$rev" ] && continue
			lint_rev "$rev"
		done <<<"$revs"
		;;
esac

# --- summary -----------------------------------------------------------------

if [ "$errors" -gt 0 ] || { [ "$STRICT" -eq 1 ] && [ "$warnings" -gt 0 ]; }; then
	printf '\ncommit-msg-lint: \033[31m%d error(s), %d warning(s)\033[0m\n' "$errors" "$warnings" >&2
	printf 'Commits must be Conventional Commits and SSH-signed — see CONTRIBUTING.md\n' >&2
	exit 1
fi

if [ "$warnings" -gt 0 ]; then
	printf '\ncommit-msg-lint: %d warning(s)\n' "$warnings" >&2
fi
exit 0
