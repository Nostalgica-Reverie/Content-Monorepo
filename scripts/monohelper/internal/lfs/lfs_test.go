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

func TestPacksAndInclude(t *testing.T) {
	packs := packsIn([]string{
		"modpacks/reminiscence/1.20.1/pack.toml",
		"modpacks/reminiscence/manifest.json",
		"resourcepacks/foo/pack.png",
		"modpacks/top-level-file",
		"scripts/monohelper/main.go",
		"",
	})
	if want := []string{"modpacks/reminiscence", "resourcepacks/foo"}; !reflect.DeepEqual(packs, want) {
		t.Errorf("packsIn = %q, want %q", packs, want)
	}
	if got := includeFor(packs); got != "modpacks/reminiscence/**,resourcepacks/foo/**" {
		t.Errorf("includeFor = %q", got)
	}
}
