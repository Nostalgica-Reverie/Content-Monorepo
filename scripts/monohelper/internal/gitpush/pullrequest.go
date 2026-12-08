package gitpush

import (
	"bytes"
	"encoding/json"
	"errors"
	"flag"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/url"
	"os"
	"os/exec"
	"strings"
	"time"

	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/ci"
)

const (
	ticketNSID  = "org.tangled.track.ticket"
	maxBodyText = 200_000 // the lexicon allows 262144; leave room for the truncation note
	xrpcRetries = 3
)

var pullSecrets = []string{"TANGLED_BOT_HANDLE", "TANGLED_BOT_APP_PASSWORD"}

func PullRequestMain(args []string) (int, error) {
	fs := flag.NewFlagSet("open-pr", flag.ContinueOnError)
	var message, branch, title, bodyFile string
	fs.StringVar(&message, "m", "", "commit message")
	fs.StringVar(&branch, "branch", "", "branch to force-push the commit to (never the default branch)")
	fs.StringVar(&title, "title", "", "pull request title; an open pull request with this title gets a new round")
	fs.StringVar(&bodyFile, "body-file", "", "markdown file for the pull request body")
	preflight := fs.Bool("preflight", false, "only check that the secrets and repo variables are set")
	paths, err := ci.ParseInterspersed(fs, args)
	if err != nil {
		return 2, err
	}
	if ci.OnGitHub() {
		if missing := missingGitHubEnv(); len(missing) > 0 {
			for _, name := range missing {
				fmt.Fprintf(os.Stderr, "%s is not set; pass it to this step's env in the workflow\n", name)
			}
			return 1, nil
		}
		if os.Getenv("BOT_TOKEN") == "" {
			fmt.Fprintln(os.Stderr, "warning: BOT_TOKEN is not set; GitHub runs no workflow on a pull request GITHUB_TOKEN opens or updates")
		}
	} else if missing := missingPullEnv(); len(missing) > 0 {
		for _, name := range missing {
			if strings.HasPrefix(name, "TANGLED_REPO_") {
				fmt.Fprintf(os.Stderr, "%s is not set; the spindle sets it, so run this in a Tangled pipeline\n", name)
			} else {
				fmt.Fprintf(os.Stderr, "%s is not set; configure this Tangled repository secret\n", name)
			}
		}
		return 1, nil
	}
	if *preflight {
		fmt.Println("open-pr: secrets and repo variables are set")
		return 0, nil
	}
	switch {
	case message == "" || branch == "" || title == "":
		return 2, ci.UsageError{Msg: "open-pr: -m, -branch and -title are required"}
	case len(paths) == 0:
		return 2, ci.UsageError{Msg: "open-pr: at least one path is required"}
	case branch == defaultBranch():
		return 2, ci.UsageError{Msg: "open-pr: -branch must not be the default branch"}
	}
	body := ""
	if bodyFile != "" {
		data, err := os.ReadFile(bodyFile)
		if err != nil {
			return 1, err
		}
		body = string(data)
	}
	return openPullRequest(message, branch, title, body, paths)
}

func missingPullEnv() []string {
	var missing []string
	for _, name := range append(pullSecrets, "TANGLED_REPO_KNOT", "TANGLED_REPO_REPO_DID") {
		if os.Getenv(name) == "" {
			missing = append(missing, name)
		}
	}
	return missing
}

func openPullRequest(message, branch, title, body string, paths []string) (int, error) {
	var at *atClient
	if !ci.OnGitHub() {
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
		fmt.Println("nothing to commit; no pull request needed")
		return 0, nil
	}
	base, err := revParse("HEAD")
	if err != nil {
		return 1, err
	}
	if err := ci.Run("git", "commit", "-m", message); err != nil {
		return 1, err
	}
	head, err := revParse("HEAD")
	if err != nil {
		return 1, err
	}

	r, err := openRemote(at)
	if err != nil {
		return 1, err
	}
	defer r.cleanup()
	pushArgs := []string{"--force"}
	if !ci.OnGitHub() {
		// skip-ci: the pull request's own pipeline tests this commit, so the push needn't. GitHub
		// runs no push workflow on this branch anyway.
		pushArgs = append(pushArgs, "-o", "skip-ci")
	}
	pushArgs = append(pushArgs, r.url, "HEAD:refs/heads/"+branch)
	var pushErr error
	for attempt := 1; attempt <= pushAttempts; attempt++ {
		if pushErr = r.push(pushArgs...); pushErr == nil {
			break
		}
		time.Sleep(time.Duration(attempt) * 5 * time.Second)
	}
	if pushErr != nil {
		return 1, pushErr
	}
	if ci.OnGitHub() {
		return openGitHubPull(branch, title, body)
	}

	knot := knotURL()
	repo := os.Getenv("TANGLED_REPO_REPO_DID")
	target := defaultBranch()
	if len(body) > maxBodyText {
		body = body[:maxBodyText] + "\n\n…(truncated; the full report is in the pipeline log)\n"
	}

	open, err := at.findOpenPull(knot, repo, title, target)
	if err != nil {
		return 1, fmt.Errorf("listing pull requests: %w", err)
	}
	rkey, created := open, false
	if rkey == "" {
		var made struct{ URI string }
		err := at.knotCall(knot, repo, "com.atproto.repo.createRecord", map[string]any{
			"repo":       repo,
			"collection": ticketNSID,
			"record": map[string]any{
				"$type":        ticketNSID,
				"title":        map[string]any{"$type": "org.tangled.markup.markdown#inline", "text": title},
				"body":         map[string]any{"$type": "org.tangled.markup.markdown", "text": body},
				"state":        "open",
				"createdAt":    time.Now().UTC().Format(time.RFC3339),
				"targetBranch": target,
			},
		}, &made)
		if err != nil {
			return 1, fmt.Errorf("creating the pull request: %w", err)
		}
		rkey, created = lastSegment(made.URI), true
	}
	err = at.knotCall(knot, repo, "org.tangled.review.submitPatch", map[string]any{
		"repo": repo,
		"patch": map[string]any{
			"ticket":     rkey,
			"base":       map[string]string{"oid": base},
			"head":       map[string]string{"oid": head},
			"sourceRepo": repo,
			// Without a source branch the web UI offers no resubmit button.
			"sourceBranch": branch,
		},
	}, nil)
	if err != nil {
		if created {
			// As Tangled's web UI does: a pull request without a patch is just noise.
			at.knotCall(knot, repo, "com.atproto.repo.deleteRecord",
				map[string]any{"repo": repo, "collection": ticketNSID, "rkey": rkey}, nil)
		}
		return 1, fmt.Errorf("submitting the patch: %w", err)
	}
	if created {
		fmt.Printf("opened pull request at://%s/%s/%s from %s\n", repo, ticketNSID, rkey, branch)
	} else {
		fmt.Printf("added a round to the open pull request at://%s/%s/%s\n", repo, ticketNSID, rkey)
	}
	return 0, nil
}

func revParse(rev string) (string, error) {
	out, err := exec.Command("git", "rev-parse", rev).Output()
	if err != nil {
		return "", fmt.Errorf("git rev-parse %s: %w", rev, err)
	}
	return strings.TrimSpace(string(out)), nil
}

func lastSegment(uri string) string {
	return uri[strings.LastIndex(uri, "/")+1:]
}

type atClient struct {
	http         *http.Client
	pds, session string
	did, handle  string // the logged-in account
}

func (c *atClient) login(handle, password string) error {
	pds := os.Getenv("TANGLED_PDS_URL")
	if pds == "" {
		var err error
		if pds, err = c.resolvePDS(handle); err != nil {
			return err
		}
	}
	return c.loginAt(pds, handle, password)
}

func (c *atClient) loginAt(pds, handle, password string) error {
	c.pds = strings.TrimSuffix(pds, "/")
	var out struct{ AccessJwt, Did, Handle string }
	err := c.do(http.MethodPost, c.pds+"/xrpc/com.atproto.server.createSession", "",
		map[string]string{"identifier": handle, "password": password}, &out)
	if err != nil {
		return err
	}
	c.session, c.did, c.handle = out.AccessJwt, out.Did, out.Handle
	return nil
}

// resolvePDS finds the PDS hosting handle: handle -> DID (HTTPS well-known, then DNS) -> DID
// document -> its #atproto_pds service. TANGLED_PDS_URL skips all of it.
func (c *atClient) resolvePDS(handle string) (string, error) {
	did := handle
	if !strings.HasPrefix(did, "did:") {
		did = ""
		if text, err := c.getText("https://" + handle + "/.well-known/atproto-did"); err == nil && strings.HasPrefix(strings.TrimSpace(text), "did:") {
			did = strings.TrimSpace(text)
		} else if records, err := net.LookupTXT("_atproto." + handle); err == nil {
			for _, r := range records {
				if v, ok := strings.CutPrefix(r, "did="); ok {
					did = v
				}
			}
		}
		if did == "" {
			return "", fmt.Errorf("could not resolve handle %s to a DID; set TANGLED_PDS_URL", handle)
		}
	}
	var docURL string
	switch {
	case strings.HasPrefix(did, "did:plc:"):
		docURL = "https://plc.directory/" + did
	case strings.HasPrefix(did, "did:web:"):
		docURL = "https://" + strings.TrimPrefix(did, "did:web:") + "/.well-known/did.json"
	default:
		return "", fmt.Errorf("unsupported DID method: %s", did)
	}
	var doc struct {
		Service []struct {
			ID              string `json:"id"`
			ServiceEndpoint string `json:"serviceEndpoint"`
		} `json:"service"`
	}
	if err := c.do(http.MethodGet, docURL, "", nil, &doc); err != nil {
		return "", err
	}
	for _, s := range doc.Service {
		if strings.HasSuffix(s.ID, "#atproto_pds") {
			return s.ServiceEndpoint, nil
		}
	}
	return "", fmt.Errorf("%s names no PDS; set TANGLED_PDS_URL", did)
}

// serviceAuth mints a service-auth token addressed to aud and bound to the lexicon method lxm.
func (c *atClient) serviceAuth(aud, lxm string) (string, error) {
	var auth struct{ Token string }
	q := url.Values{"aud": {aud}, "lxm": {lxm}}
	err := c.do(http.MethodGet, c.pds+"/xrpc/com.atproto.server.getServiceAuth?"+q.Encode(), c.session, nil, &auth)
	return auth.Token, err
}

// knotCall calls a knot procedure with a service-auth token addressed to the repo. The knot
// takes each token once, so every attempt mints a fresh one.
func (c *atClient) knotCall(knot, repo, nsid string, input, out any) error {
	var err error
	for attempt := 1; attempt <= xrpcRetries; attempt++ {
		token, authErr := c.serviceAuth(repo, nsid)
		if authErr != nil {
			return authErr
		}
		if err = c.do(http.MethodPost, knot+"/xrpc/"+nsid, token, input, out); err == nil || !retryable(err) {
			return err
		}
		time.Sleep(time.Duration(attempt) * 5 * time.Second)
	}
	return err
}

// findOpenPull returns the record key of the open pull request into target titled title.
func (c *atClient) findOpenPull(knot, repo, title, target string) (string, error) {
	cursor := ""
	for page := 0; page < 20; page++ {
		q := url.Values{"repo": {repo}, "collection": {ticketNSID}, "limit": {"100"}}
		if cursor != "" {
			q.Set("cursor", cursor)
		}
		var out struct {
			Cursor  string
			Records []struct {
				URI   string
				Value struct {
					Title        struct{ Text string }
					State        string
					TargetBranch string
				}
			}
		}
		if err := c.do(http.MethodGet, knot+"/xrpc/com.atproto.repo.listRecords?"+q.Encode(), "", nil, &out); err != nil {
			return "", err
		}
		for _, r := range out.Records {
			if r.Value.State == "open" && r.Value.TargetBranch == target && r.Value.Title.Text == title {
				return lastSegment(r.URI), nil
			}
		}
		if out.Cursor == "" || len(out.Records) == 0 {
			return "", nil
		}
		cursor = out.Cursor
	}
	return "", nil
}

type httpError struct {
	status int
	body   string
}

func (e httpError) Error() string { return fmt.Sprintf("HTTP %d: %s", e.status, e.body) }

func retryable(err error) bool {
	var he httpError
	if errors.As(err, &he) {
		return he.status == http.StatusTooManyRequests || he.status >= 500
	}
	return true // network errors
}

func (c *atClient) getText(u string) (string, error) {
	resp, err := c.http.Get(u)
	if err != nil {
		return "", err
	}
	defer resp.Body.Close()
	data, err := io.ReadAll(io.LimitReader(resp.Body, 4096))
	if resp.StatusCode != http.StatusOK {
		return "", httpError{resp.StatusCode, string(data)}
	}
	return string(data), err
}

func (c *atClient) do(method, u, token string, input, out any) error {
	return doJSON(c.http, method, u, token, input, out)
}

// doJSON sends input as JSON with token as a Bearer header, and decodes a 2xx reply into out.
func doJSON(hc *http.Client, method, u, token string, input, out any) error {
	var body io.Reader
	if input != nil {
		data, err := json.Marshal(input)
		if err != nil {
			return err
		}
		body = bytes.NewReader(data)
	}
	req, err := http.NewRequest(method, u, body)
	if err != nil {
		return err
	}
	if input != nil {
		req.Header.Set("Content-Type", "application/json")
	}
	if token != "" {
		req.Header.Set("Authorization", "Bearer "+token)
	}
	resp, err := hc.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	data, err := io.ReadAll(io.LimitReader(resp.Body, 8<<20))
	if err != nil {
		return err
	}
	if resp.StatusCode/100 != 2 {
		// Strip the query: it never carries secrets here, but keeps logs short.
		return fmt.Errorf("%s %s: %w", method, strings.SplitN(u, "?", 2)[0], httpError{resp.StatusCode, strings.TrimSpace(string(data))})
	}
	if out == nil {
		return nil
	}
	return json.Unmarshal(data, out)
}
