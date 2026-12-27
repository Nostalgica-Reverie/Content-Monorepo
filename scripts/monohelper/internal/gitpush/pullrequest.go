package gitpush

import (
	"bytes"
	"encoding/json"
	"errors"
	"flag"
	"fmt"
	"io"
	"net/http"
	"os"
	"strings"
	"time"

	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/ci"
)

func PullRequestMain(args []string) (int, error) {
	fs := flag.NewFlagSet("open-pr", flag.ContinueOnError)
	var message, branch, title, bodyFile string
	fs.StringVar(&message, "m", "", "commit message")
	fs.StringVar(&branch, "branch", "", "branch to force-push the commit to (never the default branch)")
	fs.StringVar(&title, "title", "", "pull request title; replaces the open one's when the branch has a pull request")
	fs.StringVar(&bodyFile, "body-file", "", "markdown file for the pull request body")
	preflight := fs.Bool("preflight", false, "only check that the variables it needs are set")
	paths, err := ci.ParseInterspersed(fs, args)
	if err != nil {
		return 2, err
	}
	if !ci.OnGitHub() {
		return 1, errors.New(notOnGitHub)
	}
	if missing := missingGitHubEnv(); len(missing) > 0 {
		for _, name := range missing {
			fmt.Fprintf(os.Stderr, "%s is not set; pass it to this step's env in the workflow\n", name)
		}
		return 1, nil
	}
	if os.Getenv("BOT_TOKEN") == "" {
		fmt.Fprintln(os.Stderr, "warning: BOT_TOKEN is not set; GitHub runs no workflow on a pull request GITHUB_TOKEN opens or updates")
	}
	if *preflight {
		fmt.Println("open-pr: the variables it needs are set")
		return 0, nil
	}
	switch {
	case message == "" || branch == "" || title == "":
		return 2, ci.UsageError{Msg: "open-pr: -m, -branch and -title are required"}
	case len(paths) == 0:
		return 2, ci.UsageError{Msg: "open-pr: at least one path is required"}
	case branch == defaultBranch:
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

func openPullRequest(message, branch, title, body string, paths []string) (int, error) {
	unsign, err := setCommitter()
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
	if err := ci.Run("git", "commit", "-m", message); err != nil {
		return 1, err
	}
	var pushErr error
	for attempt := 1; attempt <= pushAttempts; attempt++ {
		if pushErr = push("HEAD:refs/heads/"+branch, "--force"); pushErr == nil {
			return openGitHubPull(branch, title, body)
		}
		time.Sleep(time.Duration(attempt) * 5 * time.Second)
	}
	return 1, pushErr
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
