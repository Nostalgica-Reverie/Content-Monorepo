// Package lfs fetches Git LFS objects for a CI job.
package lfs

import (
	"encoding/base64"
	"fmt"
	"os"
	"os/exec"
	"regexp"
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
	changed int    // commits to look back when the workflow's tag is missing; 0 when --all
	tag     string // the workflow's tag (ci.Base); "" means ci.BuildTag
}

// Main implements `monohelper lfs-pull --changed [N] [--tag T] | --all`. With --changed, the
// ci-plan script (`@pw/ci`) names the projects base..HEAD touched, bases' consumers included,
// so Packwand must be fetched first.
func Main(args []string) (int, error) {
	opts, err := parseArgs(args)
	if err != nil {
		return 2, err
	}
	if opts.tag == "" {
		opts.tag = ci.BuildTag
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
		plan, err := ci.LoadPlan(ci.PackwandBin(), ci.Base(opts.tag, opts.changed))
		switch {
		case err != nil:
			fmt.Fprintf(os.Stderr, "could not plan the changed projects (%v); pulling everything\n", err)
		case len(plan.LFSInclude) == 0:
			fmt.Println("no pack changes; nothing to pull")
			return 0, nil
		default:
			fmt.Println("pulling LFS objects for:\n  " + strings.Join(plan.LFSInclude, "\n  "))
			pull = append(pull, "--include", includeFor(plan.LFSInclude))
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
		case arg == "--tag" && i+1 < len(args):
			opts.tag = args[i+1]
			i++
		case strings.HasPrefix(arg, "--tag="):
			opts.tag = strings.TrimPrefix(arg, "--tag=")
		default:
			return opts, ci.UsageError{Msg: "unrecognized argument: " + arg}
		}
	}
	if seen != 1 || (opts.all && opts.tag != "") {
		return opts, ci.UsageError{Msg: "usage: monohelper lfs-pull (--changed [N] [--tag T] | --all)"}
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
	return useJobTokenForLFS()
}

// useJobTokenForLFS gives GitHub's LFS endpoint the job's own token. A checkout made with
// BOT_TOKEN (so its pushes start workflows) sends that personal access token to every github.com
// URL, and GitHub's LFS refuses it; the most specific http.<url>.extraheader wins, so git and its
// pushes keep BOT_TOKEN and only LFS requests change.
func useJobTokenForLFS() error {
	key, value, ok := jobTokenHeader(os.Getenv)
	if !ok {
		return nil
	}
	fmt.Println("::add-mask::" + strings.TrimPrefix(value, "AUTHORIZATION: basic "))
	cmd := exec.Command("git", "config", key, value)
	cmd.Stdout, cmd.Stderr = os.Stdout, os.Stderr
	if err := cmd.Run(); err != nil {
		return fmt.Errorf("git config %s: %w", key, err)
	}
	return nil
}

// jobTokenHeader is the extraheader setting for the repository's GitHub LFS endpoint, from
// GITHUB_TOKEN; ok is false off GitHub Actions or without a token.
func jobTokenHeader(env func(string) string) (key, value string, ok bool) {
	token, server, repo := env("GITHUB_TOKEN"), env("GITHUB_SERVER_URL"), env("GITHUB_REPOSITORY")
	if env("GITHUB_ACTIONS") != "true" || token == "" || server == "" || repo == "" {
		return "", "", false
	}
	key = "http." + strings.TrimSuffix(server, "/") + "/" + repo + ".git/info/lfs.extraheader"
	value = "AUTHORIZATION: basic " + base64.StdEncoding.EncodeToString([]byte("x-access-token:"+token))
	return key, value, true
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

// includeFor is git-lfs's --include value for the plan's globs.
func includeFor(globs []string) string {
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
