package release

import (
	"archive/tar"
	"compress/gzip"
	"os"
	"path/filepath"
	"testing"
)

func TestExtractNestedMember(t *testing.T) {
	dir := t.TempDir()
	archive := filepath.Join(dir, "a.tar.gz")
	f, err := os.Create(archive)
	if err != nil {
		t.Fatal(err)
	}
	gz := gzip.NewWriter(f)
	tw := tar.NewWriter(gz)
	for _, m := range []struct{ name, body string }{{"tool-1.0/README", "readme"}, {"tool-1.0/tool", "binary"}} {
		if err := tw.WriteHeader(&tar.Header{Name: m.name, Mode: 0o755, Size: int64(len(m.body)), Typeflag: tar.TypeReg}); err != nil {
			t.Fatal(err)
		}
		if _, err := tw.Write([]byte(m.body)); err != nil {
			t.Fatal(err)
		}
	}
	for _, c := range []interface{ Close() error }{tw, gz, f} {
		if err := c.Close(); err != nil {
			t.Fatal(err)
		}
	}

	out := filepath.Join(dir, "out")
	if err := extractMember(archive, "tool-1.0/tool", out); err != nil {
		t.Fatal(err)
	}
	if got, _ := os.ReadFile(out); string(got) != "binary" {
		t.Fatalf("extracted %q, want %q", got, "binary")
	}
	if err := extractMember(archive, "tool", out); err == nil {
		t.Fatal("a bare name matched a nested member")
	}
}

func TestPortablemcSpecMember(t *testing.T) {
	s := PortablemcSpec("out")
	if s.Member != "portablemc-5.0.6-linux-x86_64-gnu/portablemc" {
		t.Fatalf("Member = %q", s.Member)
	}
}
