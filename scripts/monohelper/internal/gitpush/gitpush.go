// Package gitpush commits the given paths and pushes to the default branch. Pushing to main
// triggers `publish`. Needs the repository secrets TANGLED_CI_SSH_KEY and TANGLED_PUSH_URL.
// If main moved while the job ran, the commit is rebased onto it and the push retried.
//
//	monohelper commit-and-push -m 'actions: sync' modpacks
package gitpush

import (
	"flag"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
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

	branch := os.Getenv("TANGLED_REPO_DEFAULT_BRANCH")
	if branch == "" {
		branch = "main"
	}
	url := os.Getenv("TANGLED_PUSH_URL")
	tmp, err := os.MkdirTemp("", "tangled-ci-")
	if err != nil {
		return 1, err
	}
	defer os.RemoveAll(tmp)
	key := filepath.Join(tmp, "id_ed25519")
	keyText := strings.TrimRight(os.Getenv("TANGLED_CI_SSH_KEY"), "\n") + "\n"
	if err := os.WriteFile(key, []byte(keyText), 0o600); err != nil {
		return 1, err
	}
	env := []string{
		"GIT_SSH_COMMAND=ssh -i " + shellQuote(key) + " -o IdentitiesOnly=yes -o StrictHostKeyChecking=accept-new",
		// The rebase only needs pointers; smudging would download upstream's new objects one by one.
		"GIT_LFS_SKIP_SMUDGE=1",
	}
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
