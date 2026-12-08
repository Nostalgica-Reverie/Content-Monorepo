package ci

import "testing"

func TestPlatformReadsGitHubActions(t *testing.T) {
	t.Setenv("GITHUB_ACTIONS", "true")
	t.Setenv("TANGLED_PIPELINE_KIND", "push")
	t.Setenv("TANGLED_REF_NAME", "main")
	t.Setenv("TANGLED_INPUT_BASE", "tangled")
	t.Setenv("CI_INPUT_BASE", "abc123")
	t.Setenv("GITHUB_EVENT_NAME", "pull_request")
	t.Setenv("GITHUB_BASE_REF", "main")
	t.Setenv("GITHUB_REF_TYPE", "branch")
	t.Setenv("GITHUB_REF_NAME", "42/merge")
	if !IsPullRequest() || PullRequestTarget() != "main" || PushedBranch() != "" || InputBase() != "abc123" {
		t.Errorf("pull_request: IsPullRequest=%v target=%q pushed=%q input=%q", IsPullRequest(), PullRequestTarget(), PushedBranch(), InputBase())
	}
	t.Setenv("GITHUB_EVENT_NAME", "push")
	t.Setenv("GITHUB_REF_NAME", "main")
	if IsPullRequest() || PushedBranch() != "main" {
		t.Errorf("push: IsPullRequest=%v pushed=%q", IsPullRequest(), PushedBranch())
	}
	t.Setenv("GITHUB_REF_TYPE", "tag")
	if PushedBranch() != "" {
		t.Errorf("a tag push reported branch %q", PushedBranch())
	}
	t.Setenv("GITHUB_EVENT_NAME", "workflow_dispatch")
	t.Setenv("GITHUB_REF_TYPE", "branch")
	if IsPullRequest() || PushedBranch() != "" {
		t.Errorf("workflow_dispatch: IsPullRequest=%v pushed=%q", IsPullRequest(), PushedBranch())
	}
}

func TestPlatformReadsTangled(t *testing.T) {
	t.Setenv("GITHUB_ACTIONS", "")
	t.Setenv("CI_INPUT_BASE", "github")
	t.Setenv("TANGLED_INPUT_BASE", "abc123")
	t.Setenv("TANGLED_PIPELINE_KIND", "pull_request")
	t.Setenv("TANGLED_PR_TARGET_BRANCH", "main")
	t.Setenv("TANGLED_REF_NAME", "feature")
	if !IsPullRequest() || PullRequestTarget() != "main" || PushedBranch() != "" || InputBase() != "abc123" {
		t.Errorf("pull_request: IsPullRequest=%v target=%q pushed=%q input=%q", IsPullRequest(), PullRequestTarget(), PushedBranch(), InputBase())
	}
	t.Setenv("TANGLED_PIPELINE_KIND", "push")
	if IsPullRequest() || PushedBranch() != "feature" {
		t.Errorf("push: IsPullRequest=%v pushed=%q", IsPullRequest(), PushedBranch())
	}
}
