// Package gitpush commits the given paths and pushes to the default branch. Pushing to main
// triggers `publish`. On GitHub Actions it pushes to origin with the credentials actions/checkout
// left (the BOT_TOKEN secret, as a push with GITHUB_TOKEN starts no workflow). On Tangled it
// pushes over HTTPS as the bot (secrets TANGLED_BOT_HANDLE and TANGLED_BOT_APP_PASSWORD), or over
// SSH with TANGLED_CI_SSH_KEY and TANGLED_PUSH_URL. Commits are SSH-signed with CI_SSH_KEY
// (TANGLED_CI_SSH_KEY on Tangled). If main moved while the job ran, the commit is rebased onto
// it and the push retried. It also moves a workflow's tag to the commit the workflow finished on
// (ci.Base reads it).
//
//	monohelper commit-and-push -m 'chore: sync' modpacks
//	monohelper ci-tag ci/built-main
package gitpush

import (
	"errors"
	"flag"
	"fmt"
	"io"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"strconv"
	"strings"
	"time"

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
	if pushTransport() == "" {
		fmt.Fprintln(os.Stderr, noPushCredentials)
		return 1, nil
	}
	var at *atClient
	if pushTransport() == "https" {
		var err error
		if at, err = loginBot(); err != nil {
			return 1, err
		}
	}
	unsign, err := setCommitter(at)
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

	branch := defaultBranch()
	r, err := openRemote(at)
	if err != nil {
		return 1, err
	}
	defer r.cleanup()
	for attempt := 1; attempt <= pushAttempts; attempt++ {
		if r.push(r.url, "HEAD:refs/heads/"+branch) == nil {
			return 0, nil
		}
		if attempt == pushAttempts {
			break
		}
		fmt.Fprintf(os.Stderr, "push rejected (attempt %d/%d); rebasing onto %s\n", attempt, pushAttempts, branch)
		if err := git(r.env, "pull", "--rebase", r.url, branch); err != nil {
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

const (
	receivePackNSID   = "org.tangled.git.receivePack"
	noPushCredentials = "no push credentials: set the Tangled secrets TANGLED_BOT_HANDLE and TANGLED_BOT_APP_PASSWORD" +
		" (HTTPS push), or TANGLED_CI_SSH_KEY and TANGLED_PUSH_URL (SSH push)"
)

var (
	httpsPushEnv = []string{"TANGLED_BOT_HANDLE", "TANGLED_BOT_APP_PASSWORD", "TANGLED_REPO_KNOT", "TANGLED_REPO_REPO_DID"}
	sshPushEnv   = []string{"TANGLED_CI_SSH_KEY", "TANGLED_PUSH_URL"}
)

// pushTransport is "github" on GitHub Actions, where origin carries checkout's credentials. On
// Tangled it is "https" when the bot account can push, "ssh" when only the SSH key is set, and
// "" when neither is.
func pushTransport() string {
	switch {
	case ci.OnGitHub():
		return "github"
	case allSet(httpsPushEnv):
		return "https"
	case allSet(sshPushEnv):
		return "ssh"
	}
	return ""
}

func allSet(names []string) bool {
	for _, name := range names {
		if os.Getenv(name) == "" {
			return false
		}
	}
	return true
}

func knotURL() string {
	return "https://" + strings.TrimSuffix(strings.TrimPrefix(os.Getenv("TANGLED_REPO_KNOT"), "https://"), "/")
}

func loginBot() (*atClient, error) {
	at := &atClient{http: &http.Client{Timeout: 60 * time.Second}}
	if err := at.login(os.Getenv("TANGLED_BOT_HANDLE"), os.Getenv("TANGLED_BOT_APP_PASSWORD")); err != nil {
		return nil, fmt.Errorf("logging in to the bot's PDS: %w", err)
	}
	return at, nil
}

// remote is where git pushes and how it authenticates there.
type remote struct {
	url     string
	env     []string                 // for every git call against the remote
	pushEnv func() ([]string, error) // added for one push
	cleanup func()
}

// openRemote reuses at, a logged-in bot session, when given one for an HTTPS push.
func openRemote(at *atClient) (*remote, error) {
	noEnv := func() ([]string, error) { return nil, nil }
	switch pushTransport() {
	case "github":
		if os.Getenv("BOT_TOKEN") == "" {
			fmt.Fprintln(os.Stderr, "warning: BOT_TOKEN is not set; pushing with GITHUB_TOKEN, which starts no workflow on GitHub")
		}
		return &remote{
			url: "origin",
			// The rebase only needs pointers; smudging would download upstream's new objects one by one.
			env:     []string{"GIT_LFS_SKIP_SMUDGE=1", "GIT_TERMINAL_PROMPT=0"},
			pushEnv: noEnv,
			cleanup: func() {},
		}, nil
	case "https":
		if at == nil {
			var err error
			if at, err = loginBot(); err != nil {
				return nil, err
			}
		}
		return httpsRemote(at, knotURL(), os.Getenv("TANGLED_REPO_REPO_DID"))
	case "ssh":
		env, cleanup, err := sshEnv()
		if err != nil {
			return nil, err
		}
		return &remote{url: os.Getenv("TANGLED_PUSH_URL"), env: env, pushEnv: noEnv, cleanup: cleanup}, nil
	}
	return nil, errors.New(noPushCredentials)
}

// httpsRemote mints a token per push, since service-auth tokens expire after a minute.
// It goes in a header through GIT_CONFIG_*, keeping it out of argv and the remote URL.
func httpsRemote(at *atClient, knot, repo string) (*remote, error) {
	fmt.Fprintf(os.Stderr, "pushing over HTTPS as %s\n", os.Getenv("TANGLED_BOT_HANDLE"))
	url := knot + "/" + repo
	aud, err := probePushAudience(at, url, pushAudiences(repo, knot))
	if err != nil {
		return nil, err
	}
	fmt.Fprintf(os.Stderr, "the knot accepts push tokens addressed to %s\n", aud)
	return &remote{
		url: url,
		// The rebase only needs pointers; smudging would download upstream's new objects one by one.
		// No terminal in CI: a refused token should fail the push, not prompt for a username.
		env: []string{"GIT_LFS_SKIP_SMUDGE=1", "GIT_TERMINAL_PROMPT=0"},
		pushEnv: func() ([]string, error) {
			token, err := at.serviceAuth(aud, receivePackNSID)
			if err != nil {
				return nil, fmt.Errorf("minting a push token: %w", err)
			}
			return gitConfigEnv(
				"http."+knot+"/.extraHeader", "Authorization: Bearer "+token,
				// Lock verification is a separate LFS call the push token isn't bound to.
				"lfs.locksverify", "false",
			), nil
		},
		cleanup: func() {},
	}, nil
}

// pushAudiences lists the audiences a push token may need. Tangled's docs only call it "a DID
// service ref for the service", so probePushAudience asks the knot which one it takes.
func pushAudiences(repo, knot string) []string {
	web := "did:web:" + strings.ReplaceAll(strings.TrimPrefix(strings.TrimPrefix(knot, "https://"), "http://"), ":", "%3A")
	return []string{repo, repo + "#tangled_knot", web, web + "#tangled_knot"}
}

// probePushAudience asks for the receive-pack advertisement, which changes nothing, with a
// token for each audience in turn, and returns the first the knot accepts. When none is
// accepted, the error carries every refusal as the knot worded it.
func probePushAudience(at *atClient, url string, auds []string) (string, error) {
	var refusals []string
	for _, aud := range auds {
		token, err := at.serviceAuth(aud, receivePackNSID)
		if err != nil {
			refusals = append(refusals, fmt.Sprintf("%s: the PDS would not mint it: %v", aud, err))
			continue
		}
		req, err := http.NewRequest(http.MethodGet, url+"/info/refs?service=git-receive-pack", nil)
		if err != nil {
			return "", err
		}
		req.Header.Set("Authorization", "Bearer "+token)
		resp, err := at.http.Do(req)
		if err != nil {
			return "", fmt.Errorf("asking the knot for the push advertisement: %w", err)
		}
		body, _ := io.ReadAll(io.LimitReader(resp.Body, 2048))
		resp.Body.Close()
		if resp.StatusCode == http.StatusOK {
			return aud, nil
		}
		refusals = append(refusals, fmt.Sprintf("%s: HTTP %d %s", aud, resp.StatusCode, strings.TrimSpace(string(body))))
	}
	return "", fmt.Errorf("the knot refused a push token for every audience:\n  %s", strings.Join(refusals, "\n  "))
}

func (r *remote) push(args ...string) error {
	extra, err := r.pushEnv()
	if err != nil {
		return err
	}
	return git(append(append([]string{}, r.env...), extra...), append([]string{"push"}, args...)...)
}

// gitConfigEnv passes key/value pairs to git as GIT_CONFIG_COUNT/KEY_n/VALUE_n.
func gitConfigEnv(pairs ...string) []string {
	env := []string{"GIT_CONFIG_COUNT=" + strconv.Itoa(len(pairs)/2)}
	for i := 0; i+1 < len(pairs); i += 2 {
		env = append(env, fmt.Sprintf("GIT_CONFIG_KEY_%d=%s", i/2, pairs[i]), fmt.Sprintf("GIT_CONFIG_VALUE_%d=%s", i/2, pairs[i+1]))
	}
	return env
}

// sshEnv writes the CI key to a temporary file and returns the environment git pushes with, and
// a cleanup that removes the key.
func sshEnv() ([]string, func(), error) {
	if err := ensurePasswdEntry("/etc/passwd", os.Getuid(), os.Getgid()); err != nil {
		return nil, func() {}, err
	}
	key, fingerprint, cleanup, err := writeCIKey()
	if err != nil {
		return nil, func() {}, err
	}
	fmt.Fprintf(os.Stderr, "pushing with CI key %s\n", fingerprint)
	knownHosts := filepath.Join(filepath.Dir(key), "known_hosts")
	return []string{
		"GIT_SSH_COMMAND=ssh -i " + shellQuote(key) + " -o IdentitiesOnly=yes -o StrictHostKeyChecking=accept-new" +
			" -o UserKnownHostsFile=" + shellQuote(knownHosts),
		// The rebase only needs pointers; smudging would download upstream's new objects one by one.
		"GIT_LFS_SKIP_SMUDGE=1",
	}, cleanup, nil
}

// ciSSHKey is the private key CI signs (and on Tangled, pushes) with: CI_SSH_KEY, or Tangled's
// TANGLED_CI_SSH_KEY.
func ciSSHKey() string {
	if key := os.Getenv("CI_SSH_KEY"); key != "" {
		return key
	}
	return os.Getenv("TANGLED_CI_SSH_KEY")
}

// writeCIKey writes the CI key (ciSSHKey) to a temporary file and returns its path, its
// fingerprint (public, so it can be logged to show which key the knot must know) and a cleanup.
func writeCIKey() (key, fingerprint string, cleanup func(), err error) {
	tmp, err := os.MkdirTemp("", "monohelper-ci-")
	if err != nil {
		return "", "", func() {}, err
	}
	cleanup = func() { os.RemoveAll(tmp) }
	key = filepath.Join(tmp, "id_ed25519")
	keyText := strings.TrimRight(ciSSHKey(), "\n") + "\n"
	if err := os.WriteFile(key, []byte(keyText), 0o600); err != nil {
		cleanup()
		return "", "", func() {}, err
	}
	out, err := exec.Command("ssh-keygen", "-lf", key).CombinedOutput()
	if err != nil {
		cleanup()
		return "", "", func() {}, fmt.Errorf("the CI SSH key is not a usable private key: %s", strings.TrimSpace(string(out)))
	}
	return key, strings.TrimSpace(string(out)), cleanup, nil
}

// setCommitter makes the next commits the bot's, with an SSH signature from the CI key
// (ciSSHKey), which commit-lint requires. On GitHub the author is github-actions[bot] (the
// workflow's GIT_AUTHOR_*/GIT_COMMITTER_* override it); on Tangled it is the bot's handle and
// its DID as email, which Tangled links to the account, or without a bot login (SSH push only) a
// placeholder. The cleanup removes the signing key, so call it after the last commit or rebase.
func setCommitter(at *atClient) (func(), error) {
	name, email := "tangled-ci[bot]", "tangled-ci@noreply.invalid"
	switch {
	case ci.OnGitHub():
		name, email = "github-actions[bot]", "41898282+github-actions[bot]@users.noreply.github.com"
	case at != nil && at.did != "":
		name, email = at.handle, at.did
	}
	config := [][2]string{{"user.name", name}, {"user.email", email}}
	cleanup := func() {}
	if ciSSHKey() == "" {
		fmt.Fprintln(os.Stderr, "warning: CI_SSH_KEY is not set; the commit will be unsigned and fail commit-lint")
	} else {
		if err := ensurePasswdEntry("/etc/passwd", os.Getuid(), os.Getgid()); err != nil {
			return cleanup, err
		}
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
	if ci.PushedBranch() != defaultBranch() {
		fmt.Printf("not a push to %s; leaving %s where it is\n", defaultBranch(), tag)
		return 0, nil
	}
	if pushTransport() == "" {
		fmt.Fprintf(os.Stderr, "warning: %s, so %s stays where it is\n", noPushCredentials, tag)
		return 0, nil
	}
	r, err := openRemote(nil)
	if err != nil {
		return 1, err
	}
	defer r.cleanup()
	if err := r.push("--force", r.url, "HEAD:refs/tags/"+tag); err != nil {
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
