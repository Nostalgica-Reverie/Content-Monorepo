package gitpush

import (
	"encoding/json"
	"fmt"
	"net/http"
	"net/http/httptest"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync/atomic"
	"testing"
	"time"
)

func fakePDS(t *testing.T, minted *atomic.Int32) *httptest.Server {
	t.Helper()
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/xrpc/com.atproto.server.createSession":
			json.NewEncoder(w).Encode(map[string]string{"accessJwt": "session", "did": "did:plc:bot", "handle": "bot.example"})
		case "/xrpc/com.atproto.server.getServiceAuth":
			if r.Header.Get("Authorization") != "Bearer session" {
				http.Error(w, "no session", http.StatusUnauthorized)
				return
			}
			n := minted.Add(1)
			q := r.URL.Query()
			json.NewEncoder(w).Encode(map[string]string{"token": fmt.Sprintf("tok-%d-%s-%s", n, q.Get("aud"), q.Get("lxm"))})
		default:
			http.NotFound(w, r)
		}
	}))
	t.Cleanup(srv.Close)
	return srv
}

func TestFindOpenPullPagesAndMatchesTitleStateAndTarget(t *testing.T) {
	knot := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		rec := func(rkey, title, state, target string) map[string]any {
			return map[string]any{
				"uri":   "at://did:plc:repo/org.tangled.track.ticket/" + rkey,
				"value": map[string]any{"title": map[string]string{"text": title}, "state": state, "targetBranch": target},
			}
		}
		if r.URL.Query().Get("cursor") == "" {
			json.NewEncoder(w).Encode(map[string]any{"cursor": "next", "records": []any{
				rec("closed", "actions: daily auto-update", "closed", "main"),
				rec("issue", "actions: daily auto-update", "open", ""),
				rec("other", "something else", "open", "main"),
			}})
			return
		}
		json.NewEncoder(w).Encode(map[string]any{"records": []any{rec("want", "actions: daily auto-update", "open", "main")}})
	}))
	defer knot.Close()

	c := &atClient{http: knot.Client()}
	got, err := c.findOpenPull(knot.URL, "did:plc:repo", "actions: daily auto-update", "main")
	if err != nil || got != "want" {
		t.Fatalf("findOpenPull = %q, %v; want \"want\"", got, err)
	}
	if got, _ := c.findOpenPull(knot.URL, "did:plc:repo", "nope", "main"); got != "" {
		t.Fatalf("findOpenPull(no match) = %q", got)
	}
}

func TestKnotCallMintsAFreshTokenForEveryRetry(t *testing.T) {
	var minted atomic.Int32
	pds := fakePDS(t, &minted)
	var seen []string
	knot := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		seen = append(seen, r.Header.Get("Authorization"))
		if len(seen) == 1 {
			http.Error(w, "busy", http.StatusBadGateway)
			return
		}
		json.NewEncoder(w).Encode(map[string]string{"uri": "at://did:plc:repo/org.tangled.track.ticket/3abc"})
	}))
	defer knot.Close()

	c := &atClient{http: &http.Client{Timeout: 10 * time.Second}}
	if err := c.loginAt(pds.URL, "bot.example", "pw"); err != nil {
		t.Fatal(err)
	}
	var out struct{ URI string }
	if err := c.knotCall(knot.URL, "did:plc:repo", "com.atproto.repo.createRecord", map[string]any{}, &out); err != nil {
		t.Fatal(err)
	}
	if len(seen) != 2 || seen[0] == seen[1] || !strings.HasSuffix(seen[1], "com.atproto.repo.createRecord") {
		t.Fatalf("tokens sent = %q; want two distinct tokens bound to the method", seen)
	}
	if lastSegment(out.URI) != "3abc" {
		t.Fatalf("rkey = %q", lastSegment(out.URI))
	}
}

func TestKnotCallDoesNotRetryARefusal(t *testing.T) {
	var minted atomic.Int32
	pds := fakePDS(t, &minted)
	calls := 0
	knot := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		calls++
		http.Error(w, `{"error":"Forbidden"}`, http.StatusForbidden)
	}))
	defer knot.Close()

	c := &atClient{http: &http.Client{Timeout: 10 * time.Second}}
	if err := c.loginAt(pds.URL, "bot.example", "pw"); err != nil {
		t.Fatal(err)
	}
	if err := c.knotCall(knot.URL, "did:plc:repo", "org.tangled.review.submitPatch", map[string]any{}, nil); err == nil || calls != 1 {
		t.Fatalf("err = %v after %d calls; want one refused call", err, calls)
	}
}

func TestPushTransportPrefersTheBotOverSSH(t *testing.T) {
	t.Setenv("GITHUB_ACTIONS", "")
	for _, name := range append(httpsPushEnv, sshPushEnv...) {
		t.Setenv(name, "")
	}
	if got := pushTransport(); got != "" {
		t.Fatalf("nothing set: transport = %q", got)
	}
	for _, name := range sshPushEnv {
		t.Setenv(name, "x")
	}
	if got := pushTransport(); got != "ssh" {
		t.Fatalf("SSH secrets only: transport = %q", got)
	}
	for _, name := range httpsPushEnv {
		t.Setenv(name, "x")
	}
	if got := pushTransport(); got != "https" {
		t.Fatalf("bot and SSH secrets: transport = %q", got)
	}
}

// A real git push against a fake knot that takes only did:web push tokens: the probe must find
// that audience, and every push after it must send a fresh token for it as a Bearer header.
func TestHTTPSPushFindsTheAudienceAndSendsAFreshTokenPerPush(t *testing.T) {
	var minted atomic.Int32
	pds := fakePDS(t, &minted)
	var gitAuths []string
	knot := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		auth := r.Header.Get("Authorization")
		fromGit := strings.HasPrefix(r.UserAgent(), "git/")
		if fromGit {
			gitAuths = append(gitAuths, auth)
		}
		switch {
		case !strings.Contains(auth, "-did:web:") || strings.Contains(auth, "#"):
			http.Error(w, "bad audience", http.StatusUnauthorized)
		case fromGit:
			http.Error(w, "refused", http.StatusForbidden) // ends the push; only the header matters
		default:
			w.Write([]byte("001f# service=git-receive-pack\n0000"))
		}
	}))
	defer knot.Close()

	c := &atClient{http: &http.Client{Timeout: 10 * time.Second}}
	if err := c.loginAt(pds.URL, "bot.example", "pw"); err != nil {
		t.Fatal(err)
	}
	t.Chdir(t.TempDir())
	for _, args := range [][]string{{"init", "-q"}, {"-c", "user.name=t", "-c", "user.email=t@t", "commit", "-q", "--allow-empty", "-m", "x"}} {
		if out, err := exec.Command("git", args...).CombinedOutput(); err != nil {
			t.Fatalf("git %v: %v\n%s", args, err, out)
		}
	}
	r, err := httpsRemote(c, knot.URL, "did:plc:repo")
	if err != nil {
		t.Fatal(err)
	}
	for range 2 {
		if err := r.push(r.url, "HEAD:refs/heads/main"); err == nil {
			t.Fatal("push to a refusing knot succeeded")
		}
	}
	web := "did:web:" + strings.ReplaceAll(strings.TrimPrefix(knot.URL, "http://"), ":", "%3A")
	want := []string{"Bearer tok-4-" + web + "-" + receivePackNSID, "Bearer tok-5-" + web + "-" + receivePackNSID}
	if len(gitAuths) != 2 || gitAuths[0] != want[0] || gitAuths[1] != want[1] {
		t.Fatalf("git sent Authorization %q, want %q", gitAuths, want)
	}
	if !strings.HasSuffix(r.url, "/did:plc:repo") {
		t.Fatalf("push URL = %q", r.url)
	}
}

func TestHTTPSPushReportsEveryRefusal(t *testing.T) {
	var minted atomic.Int32
	pds := fakePDS(t, &minted)
	knot := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		http.Error(w, "not a collaborator", http.StatusForbidden)
	}))
	defer knot.Close()
	c := &atClient{http: &http.Client{Timeout: 10 * time.Second}}
	if err := c.loginAt(pds.URL, "bot.example", "pw"); err != nil {
		t.Fatal(err)
	}
	_, err := httpsRemote(c, knot.URL, "did:plc:repo")
	if err == nil || strings.Count(err.Error(), "HTTP 403 not a collaborator") != 4 {
		t.Fatalf("err = %v; want all four refusals with the knot's message", err)
	}
}

func TestSetCommitterSignsAsTheBot(t *testing.T) {
	t.Setenv("GITHUB_ACTIONS", "")
	t.Setenv("CI_SSH_KEY", "")
	t.Setenv("GIT_CONFIG_GLOBAL", os.DevNull)
	t.Setenv("GIT_CONFIG_NOSYSTEM", "1")
	keyDir := t.TempDir()
	key := filepath.Join(keyDir, "k")
	if out, err := exec.Command("ssh-keygen", "-q", "-t", "ed25519", "-N", "", "-f", key).CombinedOutput(); err != nil {
		t.Fatalf("ssh-keygen: %v\n%s", err, out)
	}
	keyText, err := os.ReadFile(key)
	if err != nil {
		t.Fatal(err)
	}
	t.Setenv("TANGLED_CI_SSH_KEY", string(keyText))
	t.Chdir(t.TempDir())
	if out, err := exec.Command("git", "init", "-q").CombinedOutput(); err != nil {
		t.Fatalf("git init: %v\n%s", err, out)
	}

	cleanup, err := setCommitter(&atClient{did: "did:plc:bot", handle: "bot.example"})
	if err != nil {
		t.Fatal(err)
	}
	signingKey, _ := exec.Command("git", "config", "user.signingkey").Output()
	commitAndRead := func() string {
		if out, err := exec.Command("git", "commit", "-q", "--allow-empty", "-m", "chore: x").CombinedOutput(); err != nil {
			t.Fatalf("git commit: %v\n%s", err, out)
		}
		out, err := exec.Command("git", "cat-file", "commit", "HEAD").Output()
		if err != nil {
			t.Fatal(err)
		}
		return string(out)
	}
	commit := commitAndRead()
	if !strings.Contains(commit, "\nauthor bot.example <did:plc:bot> ") {
		t.Errorf("author is not the bot:\n%s", commit)
	}
	if !strings.Contains(commit, "\ngpgsig -----BEGIN SSH SIGNATURE-----") {
		t.Errorf("commit is not SSH-signed:\n%s", commit)
	}

	cleanup()
	if _, err := os.Stat(strings.TrimSpace(string(signingKey))); !os.IsNotExist(err) {
		t.Errorf("signing key %q survived cleanup: %v", signingKey, err)
	}
	if strings.Contains(commitAndRead(), "gpgsig") {
		t.Error("a commit after cleanup was signed with the removed key")
	}
}

func TestSetCommitterWithoutALoginUsesThePlaceholder(t *testing.T) {
	t.Setenv("GITHUB_ACTIONS", "")
	t.Setenv("CI_SSH_KEY", "")
	t.Setenv("GIT_CONFIG_GLOBAL", os.DevNull)
	t.Setenv("TANGLED_CI_SSH_KEY", "")
	t.Chdir(t.TempDir())
	if out, err := exec.Command("git", "init", "-q").CombinedOutput(); err != nil {
		t.Fatalf("git init: %v\n%s", err, out)
	}
	cleanup, err := setCommitter(nil)
	if err != nil {
		t.Fatal(err)
	}
	defer cleanup()
	out, _ := exec.Command("git", "config", "user.email").Output()
	if got := strings.TrimSpace(string(out)); got != "tangled-ci@noreply.invalid" {
		t.Fatalf("user.email = %q", got)
	}
}
