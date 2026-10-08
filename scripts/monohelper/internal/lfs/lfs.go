// Package lfs fetches Git LFS objects for a CI job.
package lfs

import (
	"fmt"
	"os"
	"os/exec"
	"regexp"
	"sort"
	"strconv"
	"strings"
	"time"

	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/ci"
)

const (
	pullAttempts               = 2
	retryPause                 = 10 * time.Second
	defaultConcurrentTransfers = "64"
)

type options struct {
	all     bool
	changed int // commits to look back; 0 when --all
}

// Main implements `monohelper lfs-pull --changed [N] | --all`.
func Main(args []string) (int, error) {
	opts, err := parseArgs(args)
	if err != nil {
		return 2, err
	}
	// The knot rejects the detached "HEAD" ref that shallow clones leave us on.
	if err := checkoutMain(); err != nil {
		return 1, err
	}
	if err := ci.Run("git", "lfs", "install", "--local"); err != nil {
		return 1, err
	}
	if err := configure(); err != nil {
		return 1, err
	}

	pull := []string{"lfs", "pull"}
	if !opts.all {
		packs, err := changedPacks(opts.changed)
		switch {
		case err != nil:
			fmt.Fprintln(os.Stderr, "could not compute changed packs; pulling everything")
		case len(packs) == 0:
			fmt.Println("no pack changes; nothing to pull")
			return 0, nil
		default:
			fmt.Println("pulling LFS objects for:\n  " + strings.Join(packs, "\n  "))
			pull = append(pull, "--include", includeFor(packs))
		}
	}
	// One batched pull; git-lfs retries each object itself, so a second pass only covers a dropout.
	for attempt := 1; attempt <= pullAttempts; attempt++ {
		if ci.Run("git", pull...) == nil {
			return 0, nil
		}
		if attempt < pullAttempts {
			fmt.Fprintf(os.Stderr, "lfs pull incomplete (attempt %d/%d); retrying in %s\n", attempt, pullAttempts, retryPause)
			time.Sleep(retryPause)
		}
	}
	return 1, nil
}

func parseArgs(args []string) (options, error) {
	var opts options
	seen := 0
	for i := 0; i < len(args); i++ {
		switch arg := args[i]; {
		case arg == "--all":
			opts.all = true
			seen++
		case arg == "--changed":
			opts.changed = 1
			if i+1 < len(args) {
				if n, err := strconv.Atoi(args[i+1]); err == nil {
					opts.changed = n
					i++
				}
			}
			seen++
		case strings.HasPrefix(arg, "--changed="):
			n, err := strconv.Atoi(strings.TrimPrefix(arg, "--changed="))
			if err != nil {
				return opts, ci.UsageError{Msg: "--changed: invalid int value: " + arg}
			}
			opts.changed = n
			seen++
		default:
			return opts, ci.UsageError{Msg: "unrecognized argument: " + arg}
		}
	}
	if seen != 1 {
		return opts, ci.UsageError{Msg: "usage: monohelper lfs-pull (--changed [N] | --all)"}
	}
	return opts, nil
}

// configure sets transfer options, and an HTTPS endpoint when the remote is SSH: pure-SSH
// transfers drop out mid-pull, and the knot serves read-only LFS over anonymous HTTPS.
func configure() error {
	concurrency := os.Getenv("LFS_CONCURRENT_TRANSFERS")
	if concurrency == "" {
		concurrency = defaultConcurrentTransfers
	}
	settings := [][2]string{
		{"lfs.concurrenttransfers", concurrency},
		{"lfs.transfer.maxretries", "20"},
		{"lfs.transfer.maxretrydelay", "10"},
	}
	url := os.Getenv("LFS_URL")
	if url == "" {
		if remote, err := ci.GitOutput("remote", "get-url", "origin"); err == nil {
			url = httpsEndpoint(remote)
		}
	}
	if url != "" {
		settings = append(settings, [2]string{"lfs.url", url})
	}
	for _, kv := range settings {
		if err := ci.Run("git", "config", kv[0], kv[1]); err != nil {
			return err
		}
	}
	return nil
}

var (
	scpRemote = regexp.MustCompile(`^(?:[^@/]+@)?([^:/]+):(.+)$`)
	sshRemote = regexp.MustCompile(`^ssh://(?:[^@/]+@)?([^:/]+)(?::\d+)?/(.+)$`)
)

// httpsEndpoint maps an SSH remote to its HTTPS LFS endpoint; "" for anything else.
func httpsEndpoint(remote string) string {
	m := sshRemote.FindStringSubmatch(remote)
	if m == nil && !strings.Contains(remote, "://") {
		m = scpRemote.FindStringSubmatch(remote)
	}
	if m == nil {
		return ""
	}
	return "https://" + m[1] + "/" + strings.TrimSuffix(strings.TrimPrefix(m[2], "/"), ".git") + "/info/lfs"
}

// changedPacks lists packs touched by the last `commits` commits, limited to the clone's depth.
func changedPacks(commits int) ([]string, error) {
	count, err := ci.GitOutput("rev-list", "--count", "HEAD")
	if err != nil {
		return nil, err
	}
	available, err := strconv.Atoi(count)
	if err != nil {
		return nil, err
	}
	var files string
	if available > 1 {
		files, err = ci.GitOutput("diff", "--name-only", fmt.Sprintf("HEAD~%d", min(commits, available-1)), "HEAD")
	} else {
		// Single-commit clone: HEAD is a root commit, so list what it contains.
		files, err = ci.GitOutput("diff-tree", "--root", "--no-commit-id", "--name-only", "-r", "HEAD")
	}
	if err != nil {
		return nil, err
	}
	return packsIn(strings.Split(files, "\n")), nil
}

func packsIn(files []string) []string {
	set := map[string]bool{}
	for _, f := range files {
		if m := ci.PackDir.FindStringSubmatch(f); m != nil {
			set[m[1]] = true
		}
	}
	packs := make([]string, 0, len(set))
	for p := range set {
		packs = append(packs, p)
	}
	sort.Strings(packs)
	return packs
}

func includeFor(packs []string) string {
	globs := make([]string, len(packs))
	for i, p := range packs {
		globs[i] = p + "/**"
	}
	return strings.Join(globs, ",")
}

// checkoutMain keeps smudging off, so nothing downloads object-by-object through the filter.
func checkoutMain() error {
	cmd := exec.Command("git", "checkout", "-B", "main")
	cmd.Env = append(os.Environ(), "GIT_LFS_SKIP_SMUDGE=1")
	cmd.Stdout, cmd.Stderr = os.Stdout, os.Stderr
	if err := cmd.Run(); err != nil {
		return fmt.Errorf("git checkout -B main: %w", err)
	}
	return nil
}
