package gitpush

import (
	"encoding/json"
	"fmt"
	"net/http"
	"net/http/httptest"
	"os/exec"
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
			json.NewEncoder(w).Encode(map[string]string{"accessJwt": "session"})
		case "/xrpc/com.atproto.server.getServiceAuth":
			if r.Header.Get("Authorization") != "Bearer session" {
				http.Error(w, "no session", http.StatusUnauthorized)
				return
			}
			n := minted.Add(1)
			json.NewEncoder(w).Encode(map[string]string{"token": fmt.Sprintf("tok-%d-%s", n, r.URL.Query().Get("lxm"))})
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

// A real git push against a fake knot: the token must arrive as a Bearer header, bound to
// receivePack and addressed to the repo, and a second push must mint a fresh one.
func TestHTTPSPushSendsAFreshReceivePackToken(t *testing.T) {
	var minted atomic.Int32
	pds := fakePDS(t, &minted)
	var auths []string
	knot := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		auths = append(auths, r.Header.Get("Authorization"))
		http.Error(w, "refused", http.StatusForbidden)
	}))
	defer knot.Close()

	c := &atClient{http: &http.Client{Timeout: 10 * time.Second}}
	if err := c.loginAt(pds.URL, "bot.example", "pw"); err != nil {
		t.Fatal(err)
	}
	dir := t.TempDir()
	t.Chdir(dir)
	for _, args := range [][]string{{"init", "-q"}, {"-c", "user.name=t", "-c", "user.email=t@t", "commit", "-q", "--allow-empty", "-m", "x"}} {
		if out, err := exec.Command("git", args...).CombinedOutput(); err != nil {
			t.Fatalf("git %v: %v\n%s", args, err, out)
		}
	}
	r := httpsRemote(c, knot.URL, "did:plc:repo")
	for range 2 {
		if err := r.push(r.url, "HEAD:refs/heads/main"); err == nil {
			t.Fatal("push to a refusing knot succeeded")
		}
	}
	want := []string{"Bearer tok-1-" + receivePackNSID, "Bearer tok-2-" + receivePackNSID}
	if len(auths) != 2 || auths[0] != want[0] || auths[1] != want[1] {
		t.Fatalf("Authorization headers = %q, want %q", auths, want)
	}
	if !strings.HasSuffix(r.url, "/did:plc:repo") {
		t.Fatalf("push URL = %q", r.url)
	}
}
