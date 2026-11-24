// Package gitpush commits the given paths and pushes to the default branch. Pushing to main
// triggers `publish`. Needs the repository secrets TANGLED_CI_SSH_KEY and TANGLED_PUSH_URL.
// If main moved while the job ran, the commit is rebased onto it and the push retried. It also
// moves a workflow's tag to the commit the workflow finished on (ci.Base reads it).
//
//	monohelper commit-and-push -m 'actions: sync' modpacks
//	monohelper ci-tag ci/built-main
package gitpush

import (
	"flag"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"strconv"
	"strings"

	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/ci"
)

const pushAttempts = 3

func Main(args []string) (int, error) {
	fs := flag.NewFlagSet("commit-and-push", flag.ContinueOnError)
	message := os.Getenv("TANGLED_COMMIT_MESSAGE")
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
		return 2, ci.UsageError{Msg: "a commit message is required (-m or TANGLED_COMMIT_MESSAGE)"}
	}
	return CommitAndPush(message, paths)
}

// CommitAndPush returns 0 when there was nothing to commit or the push landed.
func CommitAndPush(message string, paths []string) (int, error) {
	for _, name := range []string{"TANGLED_CI_SSH_KEY", "TANGLED_PUSH_URL"} {
		if os.Getenv(name) == "" {
			fmt.Fprintf(os.Stderr, "%s is not set; configure this Tangled repository secret\n", name)
			return 1, nil
		}
	}
	for _, args := range [][]string{
		{"config", "user.name", "tangled-ci[bot]"},
		{"config", "user.email", "tangled-ci@noreply.invalid"},
		append([]string{"add", "--"}, paths...),
	} {
		if err := ci.Run("git", args...); err != nil {
			return 1, err
		}
	}
	if git(nil, "diff", "--cached", "--quiet") == nil {
		fmt.Println("nothing to commit")
		return 0, nil
	}
	if err := ci.Run("git", "commit", "-m", message); err != nil {
		return 1, err
	}

	branch := defaultBranch()
	url := os.Getenv("TANGLED_PUSH_URL")
	env, cleanup, err := sshEnv()
	if err != nil {
		return 1, err
	}
	defer cleanup()
	for attempt := 1; attempt <= pushAttempts; attempt++ {
		if git(env, "push", url, "HEAD:refs/heads/"+branch) == nil {
			return 0, nil
		}
		if attempt == pushAttempts {
			break
		}
		fmt.Fprintf(os.Stderr, "push rejected (attempt %d/%d); rebasing onto %s\n", attempt, pushAttempts, branch)
		if err := git(env, "pull", "--rebase", url, branch); err != nil {
			return 1, err
		}
	}
	fmt.Fprintln(os.Stderr, "push failed")
	return 1, nil
}

func defaultBranch() string {
	if branch := os.Getenv("TANGLED_REPO_DEFAULT_BRANCH"); branch != "" {
		return branch
	}
	return "main"
}

// sshEnv writes the CI key to a temporary file and returns the environment git pushes with, and
// a cleanup that removes the key.
func sshEnv() ([]string, func(), error) {
	if err := ensurePasswdEntry("/etc/passwd", os.Getuid(), os.Getgid()); err != nil {
		return nil, func() {}, err
	}
	tmp, err := os.MkdirTemp("", "tangled-ci-")
	if err != nil {
		return nil, func() {}, err
	}
	cleanup := func() { os.RemoveAll(tmp) }
	key := filepath.Join(tmp, "id_ed25519")
	keyText := strings.TrimRight(os.Getenv("TANGLED_CI_SSH_KEY"), "\n") + "\n"
	if err := os.WriteFile(key, []byte(keyText), 0o600); err != nil {
		cleanup()
		return nil, func() {}, err
	}
	// The fingerprint is public; logging it shows which key the knot must know.
	if out, err := exec.Command("ssh-keygen", "-lf", key).CombinedOutput(); err != nil {
		cleanup()
		return nil, func() {}, fmt.Errorf("TANGLED_CI_SSH_KEY is not a usable private key: %s", strings.TrimSpace(string(out)))
	} else {
		fmt.Fprintf(os.Stderr, "pushing with CI key %s\n", strings.TrimSpace(string(out)))
	}
	knownHosts := filepath.Join(tmp, "known_hosts")
	return []string{
		"GIT_SSH_COMMAND=ssh -i " + shellQuote(key) + " -o IdentitiesOnly=yes -o StrictHostKeyChecking=accept-new" +
			" -o UserKnownHostsFile=" + shellQuote(knownHosts),
		// The rebase only needs pointers; smudging would download upstream's new objects one by one.
		"GIT_LFS_SKIP_SMUDGE=1",
	}, cleanup, nil
}

// ensurePasswdEntry adds a passwd line for uid when it has none: OpenSSH exits with "No user exists
// for uid N" otherwise, and Nixery images run as root without an /etc/passwd entry for it.
func ensurePasswdEntry(path string, uid, gid int) error {
	data, err := os.ReadFile(path)
	if err != nil && !os.IsNotExist(err) {
		return err
	}
	for _, line := range strings.Split(string(data), "\n") {
		if fields := strings.Split(line, ":"); len(fields) > 2 && fields[2] == strconv.Itoa(uid) {
			return nil
		}
	}
	name, home := "ci", "/tmp"
	if uid == 0 {
		name, home = "root", "/root"
	}
	entry := fmt.Sprintf("%s:x:%d:%d:%s:%s:/bin/sh\n", name, uid, gid, name, home)
	if len(data) > 0 && !strings.HasSuffix(string(data), "\n") {
		entry = "\n" + entry
	}
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		return fmt.Errorf("ssh needs a passwd entry for uid %d: %w", uid, err)
	}
	f, err := os.OpenFile(path, os.O_WRONLY|os.O_APPEND|os.O_CREATE, 0o644)
	if err != nil {
		return fmt.Errorf("ssh needs a passwd entry for uid %d: %w", uid, err)
	}
	if _, err := f.WriteString(entry); err != nil {
		f.Close()
		return fmt.Errorf("ssh needs a passwd entry for uid %d: %w", uid, err)
	}
	return f.Close()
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
	if os.Getenv("TANGLED_PIPELINE_KIND") != "push" || os.Getenv("TANGLED_REF_NAME") != defaultBranch() {
		fmt.Printf("not a push to %s; leaving %s where it is\n", defaultBranch(), tag)
		return 0, nil
	}
	for _, name := range []string{"TANGLED_CI_SSH_KEY", "TANGLED_PUSH_URL"} {
		if os.Getenv(name) == "" {
			fmt.Fprintf(os.Stderr, "warning: %s is not set, so %s stays where it is\n", name, tag)
			return 0, nil
		}
	}
	env, cleanup, err := sshEnv()
	if err != nil {
		return 1, err
	}
	defer cleanup()
	if err := git(env, "push", "--force", os.Getenv("TANGLED_PUSH_URL"), "HEAD:refs/tags/"+tag); err != nil {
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

var shellSafe = regexp.MustCompile(`^[\w@%+=:,./-]+$`)

// shellQuote quotes s for a POSIX shell like Python's shlex.quote.
func shellQuote(s string) string {
	if s == "" {
		return "''"
	}
	if shellSafe.MatchString(s) {
		return s
	}
	return "'" + strings.ReplaceAll(s, "'", `'"'"'`) + "'"
}
