package gitpush

import (
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"testing"
)

func run(t *testing.T, dir, name string, args ...string) string {
	t.Helper()
	cmd := exec.Command(name, args...)
	cmd.Dir = dir
	out, err := cmd.CombinedOutput()
	if err != nil {
		t.Fatalf("%s %v: %v\n%s", name, args, err, out)
	}
	return strings.TrimSpace(string(out))
}

// job is a GitHub Actions job's environment, in a clone of a bare origin with one commit on main.
// It returns origin's path.
func job(t *testing.T) string {
	t.Helper()
	for name, value := range map[string]string{
		"GITHUB_ACTIONS": "true", "GITHUB_EVENT_NAME": "push", "GITHUB_REF_TYPE": "branch", "GITHUB_REF_NAME": "main",
		"BOT_TOKEN": "", "CI_SSH_KEY": "", "GIT_CONFIG_GLOBAL": os.DevNull, "GIT_CONFIG_NOSYSTEM": "1",
		"GIT_AUTHOR_NAME": "", "GIT_AUTHOR_EMAIL": "", "GIT_COMMITTER_NAME": "", "GIT_COMMITTER_EMAIL": "",
	} {
		t.Setenv(name, value)
		if strings.HasPrefix(name, "GIT_AUTHOR") || strings.HasPrefix(name, "GIT_COMMITTER") {
			os.Unsetenv(name)
		}
	}
	root := t.TempDir()
	origin := filepath.Join(root, "origin.git")
	run(t, root, "git", "init", "-q", "--bare", "-b", "main", origin)
	other := filepath.Join(root, "other")
	run(t, root, "git", "clone", "-q", origin, other)
	commitElsewhere(t, other, "first.txt")
	work := filepath.Join(root, "work")
	run(t, root, "git", "clone", "-q", origin, work)
	t.Chdir(work)
	return origin
}

// commitElsewhere pushes a commit to origin's main from another clone.
func commitElsewhere(t *testing.T, clone, file string) {
	t.Helper()
	if err := os.WriteFile(filepath.Join(clone, file), []byte("x\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	run(t, clone, "git", "add", file)
	run(t, clone, "git", "-c", "user.name=other", "-c", "user.email=other@example.invalid", "commit", "-q", "-m", "chore: "+file)
	run(t, clone, "git", "push", "-q", "origin", "HEAD:main")
}

func TestCommitAndPushSignsAndRebasesOntoAMovedMain(t *testing.T) {
	origin := job(t)
	key := filepath.Join(t.TempDir(), "k")
	run(t, "", "ssh-keygen", "-q", "-t", "ed25519", "-N", "", "-f", key)
	keyText, err := os.ReadFile(key)
	if err != nil {
		t.Fatal(err)
	}
	t.Setenv("CI_SSH_KEY", string(keyText))
	commitElsewhere(t, filepath.Join(filepath.Dir(origin), "other"), "moved.txt")
	if err := os.WriteFile("mine.txt", []byte("x\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	if code, err := CommitAndPush("chore: sync", []string{"mine.txt"}); code != 0 || err != nil {
		t.Fatalf("code %d, %v", code, err)
	}
	if got := run(t, origin, "git", "log", "--format=%s", "main"); got != "chore: sync\nchore: moved.txt\nchore: first.txt" {
		t.Errorf("origin's main:\n%s", got)
	}
	commit := run(t, origin, "git", "cat-file", "commit", "main")
	if !strings.Contains(commit, "\nauthor github-actions[bot] <") || !strings.Contains(commit, "\ngpgsig -----BEGIN SSH SIGNATURE-----") {
		t.Errorf("not the bot's signed commit:\n%s", commit)
	}
	// The key is gone, and a later commit in the job must not fail on it.
	if out, err := exec.Command("git", "config", "user.signingkey").Output(); err == nil {
		t.Errorf("user.signingkey is still %s", out)
	}
	run(t, "", "git", "commit", "-q", "--allow-empty", "-m", "chore: later")
}

func TestCommitAndPushRefusesAKeyThatCannotSign(t *testing.T) {
	job(t)
	dir := t.TempDir()
	run(t, dir, "ssh-keygen", "-q", "-t", "ed25519", "-N", "", "-f", "plain")
	run(t, dir, "ssh-keygen", "-q", "-t", "ed25519", "-N", "secret", "-f", "locked")
	for _, file := range []string{"plain.pub", "locked"} {
		keyText, err := os.ReadFile(filepath.Join(dir, file))
		if err != nil {
			t.Fatal(err)
		}
		t.Setenv("CI_SSH_KEY", string(keyText))
		if code, err := CommitAndPush("chore: sync", []string{"first.txt"}); code != 1 || err == nil || !strings.Contains(err.Error(), "CI_SSH_KEY") {
			t.Errorf("%s: code %d, %v", file, code, err)
		}
	}
}

func TestCommitAndPushWithNothingToCommit(t *testing.T) {
	origin := job(t)
	before := run(t, origin, "git", "rev-parse", "main")
	if code, err := CommitAndPush("chore: sync", []string{"first.txt"}); code != 0 || err != nil {
		t.Fatalf("code %d, %v", code, err)
	}
	if after := run(t, origin, "git", "rev-parse", "main"); after != before {
		t.Error("origin's main moved")
	}
}

func TestTagMainMovesTheTagOnlyForAPushToMain(t *testing.T) {
	origin := job(t)
	tagged := func() string {
		return run(t, origin, "git", "for-each-ref", "--format=%(objectname)", "refs/tags/ci/built-main")
	}
	t.Setenv("GITHUB_EVENT_NAME", "pull_request")
	if code, err := TagMain([]string{"ci/built-main"}); code != 0 || err != nil || tagged() != "" {
		t.Fatalf("a pull request: code %d, %v, tag %q", code, err, tagged())
	}
	t.Setenv("GITHUB_EVENT_NAME", "push")
	for range 2 { // the second move is a force-push
		if code, err := TagMain([]string{"ci/built-main"}); code != 0 || err != nil {
			t.Fatalf("code %d, %v", code, err)
		}
		if head := run(t, "", "git", "rev-parse", "HEAD"); tagged() != head {
			t.Errorf("tag at %q, want %q", tagged(), head)
		}
		run(t, "", "git", "-c", "user.name=x", "-c", "user.email=x@example.invalid", "commit", "-q", "--amend", "-m", "chore: amended")
	}
}

func TestNothingIsPushedOutsideGitHubActions(t *testing.T) {
	origin := job(t)
	t.Setenv("GITHUB_ACTIONS", "")
	before := run(t, origin, "git", "for-each-ref")
	if err := os.WriteFile("mine.txt", []byte("x\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	if code, err := CommitAndPush("chore: sync", []string{"mine.txt"}); code == 0 || err == nil {
		t.Error("commit-and-push ran")
	}
	if code, err := TagMain([]string{"ci/built-main"}); code == 0 || err == nil {
		t.Error("ci-tag ran")
	}
	if code, err := PullRequestMain([]string{"-preflight"}); code == 0 || err == nil {
		t.Error("open-pr ran")
	}
	if after := run(t, origin, "git", "for-each-ref"); after != before {
		t.Errorf("origin changed:\n%s", after)
	}
}
