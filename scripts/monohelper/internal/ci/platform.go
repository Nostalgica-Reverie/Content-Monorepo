package ci

import "os"

// OnGitHub reports whether this runs in a GitHub Actions job.
func OnGitHub() bool {
	return os.Getenv("GITHUB_ACTIONS") == "true"
}

// InputBase is a manual run's `base` input, or "". GitHub passes workflow_dispatch inputs to run
// steps only through the workflow, which sets CI_INPUT_BASE.
func InputBase() string {
	return os.Getenv("CI_INPUT_BASE")
}

// IsPullRequest reports whether the run tests a pull request.
func IsPullRequest() bool {
	event := os.Getenv("GITHUB_EVENT_NAME")
	return event == "pull_request" || event == "pull_request_target"
}

// PullRequestTarget is the branch the pull request under test merges into, or "".
func PullRequestTarget() string {
	return os.Getenv("GITHUB_BASE_REF")
}

// PushedBranch is the branch a push started this run on, or "" for any other run.
func PushedBranch() string {
	if os.Getenv("GITHUB_EVENT_NAME") == "push" && os.Getenv("GITHUB_REF_TYPE") == "branch" {
		return os.Getenv("GITHUB_REF_NAME")
	}
	return ""
}
