package gitpush

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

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

func TestEnsurePasswdEntry(t *testing.T) {
	dir := t.TempDir()
	for name, tc := range map[string]struct {
		before, want string
		uid          int
	}{
		"missing file": {"", "root:x:0:0:root:/root:/bin/sh\n", 0},
		"no entry":     {"nobody:x:65534:65534::/:/bin/false\n", "nobody:x:65534:65534::/:/bin/false\nroot:x:0:0:root:/root:/bin/sh\n", 0},
		"no newline":   {"nobody:x:65534:65534::/:/bin/false", "nobody:x:65534:65534::/:/bin/false\nroot:x:0:0:root:/root:/bin/sh\n", 0},
		"has entry":    {"root:x:0:0::/root:/bin/bash\n", "root:x:0:0::/root:/bin/bash\n", 0},
		"non-root":     {"root:x:0:0::/root:/bin/bash\n", "root:x:0:0::/root:/bin/bash\nci:x:1000:0:ci:/tmp:/bin/sh\n", 1000},
	} {
		path := filepath.Join(dir, strings.ReplaceAll(name, " ", "-"), "passwd")
		if tc.before != "" {
			os.MkdirAll(filepath.Dir(path), 0o755)
			os.WriteFile(path, []byte(tc.before), 0o644)
		}
		for range 2 { // a second call must not append again
			if err := ensurePasswdEntry(path, tc.uid, 0); err != nil {
				t.Fatalf("%s: %v", name, err)
			}
		}
		if got, _ := os.ReadFile(path); string(got) != tc.want {
			t.Errorf("%s: got %q, want %q", name, got, tc.want)
		}
	}
}
