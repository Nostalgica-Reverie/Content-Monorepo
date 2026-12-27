// Package gitpush commits the given paths and pushes to the default branch. Pushing to main
// triggers `publish`. It runs in GitHub Actions only, and pushes to origin with the credentials
// actions/checkout left (the BOT_TOKEN secret, as a push with GITHUB_TOKEN starts no workflow).
// Commits are SSH-signed with CI_SSH_KEY. If main moved while the job ran, the commit is rebased
// onto it and the push retried. It also moves a workflow's tag to the commit the workflow
// finished on (ci.Base reads it).
//
//	monohelper commit-and-push -m 'chore: sync' modpacks
//	monohelper ci-tag ci/built-main
package gitpush

import (
	"errors"
	"flag"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"

	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/ci"
)

const (
	pushAttempts  = 3
	defaultBranch = "main"
	notOnGitHub   = "this pushes with the credentials of a GitHub Actions job, so it only runs in one"
)

// remoteEnv is for every git call against origin. The rebase only needs pointers; smudging would
// download upstream's new objects one by one. A refused token should fail, not prompt.
var remoteEnv = []string{"GIT_LFS_SKIP_SMUDGE=1", "GIT_TERMINAL_PROMPT=0"}

func Main(args []string) (int, error) {
	fs := flag.NewFlagSet("commit-and-push", flag.ContinueOnError)
	var message string
	fs.StringVar(&message, "m", message, "commit message")
	fs.StringVar(&message, "message", message, "commit message")
	paths, err := ci.ParseInterspersed(fs, args)
	if err != nil {
		return 2, err
	}
	if len(paths) == 0 {
		return 2, ci.UsageError{Msg: "commit-and-push: at least one path is required"}
	}
	if message == "" {
		return 2, ci.UsageError{Msg: "a commit message is required (-m)"}
	}
	return CommitAndPush(message, paths)
}

// CommitAndPush returns 0 when there was nothing to commit or the push landed.
func CommitAndPush(message string, paths []string) (int, error) {
	if !ci.OnGitHub() {
		return 1, errors.New(notOnGitHub)
	}
	unsign, err := setCommitter()
	if err != nil {
		return 1, err
	}
	defer unsign()
	if err := ci.Run("git", append([]string{"add", "--"}, paths...)...); err != nil {
		return 1, err
	}
	if git(nil, "diff", "--cached", "--quiet") == nil {
		fmt.Println("nothing to commit")
		return 0, nil
	}
	if err := ci.Run("git", "commit", "-m", message); err != nil {
		return 1, err
	}

	for attempt := 1; attempt <= pushAttempts; attempt++ {
		if push("HEAD:refs/heads/"+defaultBranch) == nil {
			return 0, nil
		}
		if attempt == pushAttempts {
			break
		}
		fmt.Fprintf(os.Stderr, "push rejected (attempt %d/%d); rebasing onto %s\n", attempt, pushAttempts, defaultBranch)
		if err := git(remoteEnv, "pull", "--rebase", "origin", defaultBranch); err != nil {
			return 1, err
		}
	}
	fmt.Fprintln(os.Stderr, "push failed")
	return 1, nil
}

// push pushes a refspec to origin.
func push(refspec string, flags ...string) error {
	if os.Getenv("BOT_TOKEN") == "" {
		fmt.Fprintln(os.Stderr, "warning: BOT_TOKEN is not set; pushing with GITHUB_TOKEN, which starts no workflow on GitHub")
	}
	return git(remoteEnv, append(append([]string{"push"}, flags...), "origin", refspec)...)
}

// writeCIKey writes CI_SSH_KEY to a temporary file and returns its path, its fingerprint (public,
// so it can be logged) and a cleanup.
func writeCIKey() (key, fingerprint string, cleanup func(), err error) {
	tmp, err := os.MkdirTemp("", "monohelper-ci-")
	if err != nil {
		return "", "", func() {}, err
	}
	cleanup = func() { os.RemoveAll(tmp) }
	key = filepath.Join(tmp, "id_ed25519")
	keyText := strings.TrimRight(os.Getenv("CI_SSH_KEY"), "\n") + "\n"
	if err := os.WriteFile(key, []byte(keyText), 0o600); err != nil {
		cleanup()
		return "", "", func() {}, err
	}
	// -y needs the private key; -lf alone also takes a public one, which then fails at the commit.
	out, err := exec.Command("ssh-keygen", "-y", "-P", "", "-f", key).CombinedOutput()
	if err == nil {
		out, err = exec.Command("ssh-keygen", "-lf", key).CombinedOutput()
	}
	if err != nil {
		cleanup()
		return "", "", func() {}, fmt.Errorf("CI_SSH_KEY must be a private key without a passphrase: %s", strings.TrimSpace(string(out)))
	}
	return key, strings.TrimSpace(string(out)), cleanup, nil
}

// setCommitter makes the next commits github-actions[bot]'s (the workflow's GIT_AUTHOR_* and
// GIT_COMMITTER_* override it), with an SSH signature from CI_SSH_KEY, which commit-lint requires.
// The cleanup removes the signing key, so call it after the last commit or rebase.
func setCommitter() (func(), error) {
	name, email := "github-actions[bot]", "41898282+github-actions[bot]@users.noreply.github.com"
	config := [][2]string{{"user.name", name}, {"user.email", email}}
	cleanup := func() {}
	if os.Getenv("CI_SSH_KEY") == "" {
		fmt.Fprintln(os.Stderr, "warning: CI_SSH_KEY is not set; the commit will be unsigned and fail commit-lint")
	} else {
		key, fingerprint, removeKey, err := writeCIKey()
		if err != nil {
			return cleanup, err
		}
		// Stop signing once the key is gone, so a later commit in the job doesn't fail on it.
		cleanup = func() {
			git(nil, "config", "--unset", "commit.gpgsign")
			git(nil, "config", "--unset", "user.signingkey")
			removeKey()
		}
		fmt.Fprintf(os.Stderr, "signing commits with CI key %s\n", fingerprint)
		config = append(config, [2]string{"gpg.format", "ssh"}, [2]string{"user.signingkey", key}, [2]string{"commit.gpgsign", "true"})
	}
	for _, kv := range config {
		if err := ci.Run("git", "config", kv[0], kv[1]); err != nil {
			cleanup()
			return func() {}, err
		}
	}
	fmt.Fprintf(os.Stderr, "committing as %s <%s>\n", name, email)
	return cleanup, nil
}

// TagMain implements `monohelper ci-tag <tag>`: at the end of a workflow that ran on a push to
// the default branch, it moves <tag> to HEAD, so the next run compares with this commit
// (ci.Base). Any other run leaves the tag alone. A failed push only warns: the next run then
// compares with an older commit, which costs build time, not correctness.
func TagMain(args []string) (int, error) {
	if len(args) != 1 || args[0] == "" {
		return 2, ci.UsageError{Msg: "usage: monohelper ci-tag <tag>"}
	}
	tag := args[0]
	if ci.PushedBranch() != defaultBranch {
		fmt.Printf("not a push to %s; leaving %s where it is\n", defaultBranch, tag)
		return 0, nil
	}
	if !ci.OnGitHub() {
		return 1, errors.New(notOnGitHub)
	}
	if err := push("HEAD:refs/tags/"+tag, "--force"); err != nil {
		fmt.Fprintf(os.Stderr, "warning: could not move %s: %v\n", tag, err)
		return 0, nil
	}
	fmt.Printf("%s now marks this commit\n", tag)
	return 0, nil
}

func git(extraEnv []string, args ...string) error {
	cmd := exec.Command("git", args...)
	cmd.Env = append(os.Environ(), extraEnv...)
	cmd.Stdout, cmd.Stderr = os.Stdout, os.Stderr
	if err := cmd.Run(); err != nil {
		return fmt.Errorf("git %s: %w", strings.Join(args, " "), err)
	}
	return nil
}
