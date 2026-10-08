package gitpush

import "testing"

// Expected values come from Python's shlex.quote, which the original script used.
func TestShellQuote(t *testing.T) {
	for in, want := range map[string]string{
		"/tmp/tangled-ci-abc/id_ed25519": "/tmp/tangled-ci-abc/id_ed25519",
		"":                               "''",
		"has space":                      "'has space'",
		"it's":                           `'it'"'"'s'`,
		"a@b%c+d=e:f,g.h/i-j_k":          "a@b%c+d=e:f,g.h/i-j_k",
		"$HOME":                          "'$HOME'",
	} {
		if got := shellQuote(in); got != want {
			t.Errorf("shellQuote(%q) = %q, want %q", in, got, want)
		}
	}
}
