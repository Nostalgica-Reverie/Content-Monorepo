package lfs

import (
	"reflect"
	"strings"
	"testing"
)

func TestHTTPSEndpoint(t *testing.T) {
	for remote, want := range map[string]string{
		"git@knot.nostalgica.net:did:plc:7fglpcnhg7cr4w4k2xgtwvb7":       "https://knot.nostalgica.net/did:plc:7fglpcnhg7cr4w4k2xgtwvb7/info/lfs",
		"ssh://git@knot.nostalgica.net/did:plc:7fglpcnhg7cr4w4k2xgtwvb7": "https://knot.nostalgica.net/did:plc:7fglpcnhg7cr4w4k2xgtwvb7/info/lfs",
		"ssh://git@example.org:2222/owner/repo.git":                      "https://example.org/owner/repo/info/lfs",
		"git@example.org:owner/repo.git":                                 "https://example.org/owner/repo/info/lfs",
		"https://knot.nostalgica.net/did:plc:7fglpcnhg7cr4w4k2xgtwvb7":   "",
		"/home/me/repo":        "",
		"file:///home/me/repo": "",
	} {
		if got := httpsEndpoint(remote); got != want {
			t.Errorf("httpsEndpoint(%q) = %q, want %q", remote, got, want)
		}
	}
}

func TestParseArgs(t *testing.T) {
	good := map[string]options{
		"--all":       {all: true},
		"--changed":   {changed: 1},
		"--changed 5": {changed: 5},
		"--changed=3": {changed: 3},
	}
	for in, want := range good {
		got, err := parseArgs(strings.Fields(in))
		if err != nil || got != want {
			t.Errorf("parseArgs(%q) = %+v, %v; want %+v", in, got, err, want)
		}
	}
	for _, in := range []string{"", "--all --changed", "--changed 5 6", "--bogus", "--changed=x"} {
		if _, err := parseArgs(strings.Fields(in)); err == nil {
			t.Errorf("parseArgs(%q) accepted bad arguments", in)
		}
	}
}

// Replaces TestPacksAndInclude: the changed projects now come from the ci-plan script (`@pw/ci`,
// whose test in packwandzig pins the path-to-project mapping); Go only joins its globs.
func TestIncludeJoinsThePlansGlobs(t *testing.T) {
	globs := []string{"modpacks/.bases/lce-common/**", "modpacks/re-console-main/**"}
	if got := includeFor(globs); got != "modpacks/.bases/lce-common/**,modpacks/re-console-main/**" {
		t.Errorf("includeFor = %q", got)
	}
}

func TestParseArgsTakesAWorkflowTag(t *testing.T) {
	got, err := parseArgs(strings.Fields("--changed 5 --tag ci/published-main"))
	if want := (options{changed: 5, tag: "ci/published-main"}); err != nil || !reflect.DeepEqual(got, want) {
		t.Errorf("parseArgs = %+v, %v; want %+v", got, err, want)
	}
	if _, err := parseArgs(strings.Fields("--all --tag ci/built-main")); err == nil {
		t.Error("parseArgs accepted a tag with --all, which plans nothing")
	}
}

func TestJobTokenHeaderTargetsOnlyTheLFSEndpoint(t *testing.T) {
	env := map[string]string{
		"GITHUB_ACTIONS":    "true",
		"GITHUB_TOKEN":      "abc",
		"GITHUB_SERVER_URL": "https://github.com",
		"GITHUB_REPOSITORY": "Owner/Repo",
	}
	key, value, ok := jobTokenHeader(func(k string) string { return env[k] })
	if !ok || key != "http.https://github.com/Owner/Repo.git/info/lfs.extraheader" || value != "AUTHORIZATION: basic eC1hY2Nlc3MtdG9rZW46YWJj" {
		t.Errorf("got %q, %q, %v", key, value, ok)
	}
	delete(env, "GITHUB_TOKEN")
	if _, _, ok := jobTokenHeader(func(k string) string { return env[k] }); ok {
		t.Error("set a header without a token")
	}
}
