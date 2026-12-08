package gitpush

import (
	"fmt"
	"net/http"
	"net/url"
	"os"
	"strings"
	"time"
)

// GitHub's side of open-pr: one pull request per branch, opened through the REST API and given
// the new title and body on every later run. The token is BOT_TOKEN when set: GitHub runs no
// workflow for a pull request that GITHUB_TOKEN opens or pushes to, so build.yml would not test it.

const githubMaxBody = 60_000 // GitHub refuses a body over 65536 characters

func missingGitHubEnv() []string {
	var missing []string
	if os.Getenv("GITHUB_REPOSITORY") == "" {
		missing = append(missing, "GITHUB_REPOSITORY")
	}
	if githubToken() == "" {
		missing = append(missing, "BOT_TOKEN or GITHUB_TOKEN")
	}
	return missing
}

func githubToken() string {
	if token := os.Getenv("BOT_TOKEN"); token != "" {
		return token
	}
	return os.Getenv("GITHUB_TOKEN")
}

type githubClient struct {
	http             *http.Client
	api, repo, token string
}

func newGitHubClient() *githubClient {
	api := os.Getenv("GITHUB_API_URL")
	if api == "" {
		api = "https://api.github.com"
	}
	return &githubClient{
		http:  &http.Client{Timeout: 60 * time.Second},
		api:   strings.TrimSuffix(api, "/"),
		repo:  os.Getenv("GITHUB_REPOSITORY"),
		token: githubToken(),
	}
}

// call retries rate limits, server errors and network errors, as knotCall does.
func (c *githubClient) call(method, path string, input, out any) error {
	var err error
	for attempt := 1; attempt <= xrpcRetries; attempt++ {
		if err = doJSON(c.http, method, c.api+path, c.token, input, out); err == nil || !retryable(err) {
			return err
		}
		time.Sleep(time.Duration(attempt) * 5 * time.Second)
	}
	return err
}

type githubPull struct {
	Number  int    `json:"number"`
	HTMLURL string `json:"html_url"`
}

// syncPull opens a pull request from branch into target, or retitles the open one and replaces
// its body; it reports which.
func (c *githubClient) syncPull(branch, target, title, body string) (githubPull, bool, error) {
	if len(body) > githubMaxBody {
		body = body[:githubMaxBody] + "\n\n…(truncated; the full report is in the workflow log)\n"
	}
	owner, _, _ := strings.Cut(c.repo, "/")
	q := url.Values{"state": {"open"}, "head": {owner + ":" + branch}, "base": {target}}
	var open []githubPull
	if err := c.call(http.MethodGet, "/repos/"+c.repo+"/pulls?"+q.Encode(), nil, &open); err != nil {
		return githubPull{}, false, fmt.Errorf("listing pull requests: %w", err)
	}
	var pull githubPull
	if len(open) > 0 {
		err := c.call(http.MethodPatch, fmt.Sprintf("/repos/%s/pulls/%d", c.repo, open[0].Number),
			map[string]string{"title": title, "body": body}, &pull)
		if err != nil {
			return githubPull{}, false, fmt.Errorf("updating pull request #%d: %w", open[0].Number, err)
		}
		return pull, false, nil
	}
	err := c.call(http.MethodPost, "/repos/"+c.repo+"/pulls",
		map[string]string{"title": title, "head": branch, "base": target, "body": body}, &pull)
	if err != nil {
		return githubPull{}, false, fmt.Errorf("opening the pull request: %w", err)
	}
	return pull, true, nil
}

func openGitHubPull(branch, title, body string) (int, error) {
	pull, created, err := newGitHubClient().syncPull(branch, defaultBranch(), title, body)
	if err != nil {
		return 1, err
	}
	if created {
		fmt.Printf("opened pull request #%d from %s: %s\n", pull.Number, branch, pull.HTMLURL)
	} else {
		fmt.Printf("updated pull request #%d with the new commit: %s\n", pull.Number, pull.HTMLURL)
	}
	return 0, nil
}
