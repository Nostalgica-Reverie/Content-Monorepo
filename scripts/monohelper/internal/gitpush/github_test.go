package gitpush

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"os/exec"
	"strings"
	"testing"
	"time"
)

// fakeGitHub serves the pulls endpoints for owner/repo, with `open` as the open pull requests.
func fakeGitHub(t *testing.T, open []githubPull, got *[]string, sent *map[string]string) *githubClient {
	t.Helper()
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		*got = append(*got, r.Method+" "+r.URL.RequestURI())
		if r.Header.Get("Authorization") != "Bearer tok" {
			http.Error(w, "bad credentials", http.StatusUnauthorized)
			return
		}
		switch {
		case r.Method == http.MethodGet && r.URL.Path == "/repos/owner/repo/pulls":
			json.NewEncoder(w).Encode(open)
		case r.Method == http.MethodPost && r.URL.Path == "/repos/owner/repo/pulls",
			r.Method == http.MethodPatch && r.URL.Path == "/repos/owner/repo/pulls/7":
			json.NewDecoder(r.Body).Decode(sent)
			json.NewEncoder(w).Encode(githubPull{Number: 7, HTMLURL: "https://github.example/owner/repo/pull/7"})
		default:
			http.NotFound(w, r)
		}
	}))
	t.Cleanup(srv.Close)
	return &githubClient{http: &http.Client{Timeout: 10 * time.Second}, api: srv.URL, repo: "owner/repo", token: "tok"}
}

func TestSyncPullOpensOneWhenNoneIsOpen(t *testing.T) {
	var got []string
	var sent map[string]string
	c := fakeGitHub(t, nil, &got, &sent)
	pull, created, err := c.syncPull("actions/auto-update", "main", "actions: daily auto-update", "body")
	if err != nil || !created || pull.Number != 7 {
		t.Fatalf("pull=%+v created=%v err=%v", pull, created, err)
	}
	if len(got) != 2 || got[0] != "GET /repos/owner/repo/pulls?base=main&head=owner%3Aactions%2Fauto-update&state=open" || got[1] != "POST /repos/owner/repo/pulls" {
		t.Errorf("requests = %q", got)
	}
	if sent["head"] != "actions/auto-update" || sent["base"] != "main" || sent["title"] != "actions: daily auto-update" || sent["body"] != "body" {
		t.Errorf("created with %v", sent)
	}
}

func TestSyncPullUpdatesTheOpenOneAndTruncatesTheBody(t *testing.T) {
	var got []string
	var sent map[string]string
	c := fakeGitHub(t, []githubPull{{Number: 7}}, &got, &sent)
	_, created, err := c.syncPull("actions/auto-update", "main", "t", strings.Repeat("x", githubMaxBody+10))
	if err != nil || created {
		t.Fatalf("created=%v err=%v", created, err)
	}
	if len(got) != 2 || got[1] != "PATCH /repos/owner/repo/pulls/7" {
		t.Errorf("requests = %q", got)
	}
	if len(sent["body"]) > 65536 || !strings.Contains(sent["body"], "truncated") {
		t.Errorf("body of %d characters was not truncated", len(sent["body"]))
	}
}

func TestSyncPullDoesNotRetryARefusal(t *testing.T) {
	var got []string
	var sent map[string]string
	c := fakeGitHub(t, nil, &got, &sent)
	c.token = "wrong"
	if _, _, err := c.syncPull("b", "main", "t", ""); err == nil || len(got) != 1 {
		t.Fatalf("err = %v after %d requests; want one refused request", err, len(got))
	}
}

func TestOnGitHubPushesToOriginAsTheActionsBot(t *testing.T) {
	t.Setenv("GITHUB_ACTIONS", "true")
	t.Setenv("GIT_CONFIG_GLOBAL", os.DevNull)
	t.Setenv("CI_SSH_KEY", "")
	t.Setenv("TANGLED_CI_SSH_KEY", "")
	if got := pushTransport(); got != "github" {
		t.Fatalf("transport = %q", got)
	}
	r, err := openRemote(nil)
	if err != nil || r.url != "origin" {
		t.Fatalf("remote = %+v, %v", r, err)
	}
	t.Chdir(t.TempDir())
	if out, err := exec.Command("git", "init", "-q").CombinedOutput(); err != nil {
		t.Fatalf("git init: %v\n%s", err, out)
	}
	cleanup, err := setCommitter(nil)
	if err != nil {
		t.Fatal(err)
	}
	defer cleanup()
	out, _ := exec.Command("git", "config", "user.name").Output()
	if got := strings.TrimSpace(string(out)); got != "github-actions[bot]" {
		t.Fatalf("user.name = %q", got)
	}
}
