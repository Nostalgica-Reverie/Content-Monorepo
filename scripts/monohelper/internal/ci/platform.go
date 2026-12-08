package ci

import "os"

// MonoHelper runs on Tangled's spindle and on GitHub Actions. These read what the run is from
// whichever of the two set its variables.

// OnGitHub reports whether this runs in a GitHub Actions job.
func OnGitHub() bool {
	return os.Getenv("GITHUB_ACTIONS") == "true"
}

// InputBase is a manual run's `base` input, or "". GitHub passes workflow_dispatch inputs to run
// steps only through the workflow, which sets CI_INPUT_BASE.
func InputBase() string {
	if OnGitHub() {
		return os.Getenv("CI_INPUT_BASE")
	}
	return os.Getenv("TANGLED_INPUT_BASE")
}

// IsPullRequest reports whether the run tests a pull request.
func IsPullRequest() bool {
	if OnGitHub() {
		event := os.Getenv("GITHUB_EVENT_NAME")
		return event == "pull_request" || event == "pull_request_target"
	}
	return os.Getenv("TANGLED_PIPELINE_KIND") == "pull_request"
}

// PullRequestTarget is the branch the pull request under test merges into, or "".
func PullRequestTarget() string {
	if OnGitHub() {
		return os.Getenv("GITHUB_BASE_REF")
	}
	return os.Getenv("TANGLED_PR_TARGET_BRANCH")
}

// PushedBranch is the branch a push started this run on, or "" for any other run.
func PushedBranch() string {
	if OnGitHub() {
		if os.Getenv("GITHUB_EVENT_NAME") == "push" && os.Getenv("GITHUB_REF_TYPE") == "branch" {
			return os.Getenv("GITHUB_REF_NAME")
		}
		return ""
	}
	if os.Getenv("TANGLED_PIPELINE_KIND") == "push" {
		return os.Getenv("TANGLED_REF_NAME")
	}
	return ""
}
