package release

import (
	"archive/tar"
	"compress/gzip"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"testing"
)

func writeArchive(t *testing.T, entries ...tar.Header) string {
	t.Helper()
	name := filepath.Join(t.TempDir(), "a.tar.gz")
	f, err := os.Create(name)
	if err != nil {
		t.Fatal(err)
	}
	gz := gzip.NewWriter(f)
	tw := tar.NewWriter(gz)
	for _, hdr := range entries {
		body := ""
		if hdr.Typeflag == tar.TypeReg {
			body = "body"
			hdr.Size = int64(len(body))
		}
		if err := tw.WriteHeader(&hdr); err != nil {
			t.Fatal(err)
		}
		if _, err := tw.Write([]byte(body)); err != nil {
			t.Fatal(err)
		}
	}
	for _, c := range []interface{ Close() error }{tw, gz, f} {
		if err := c.Close(); err != nil {
			t.Fatal(err)
		}
	}
	return name
}

func TestFetchInstallsATreeAndReusesIt(t *testing.T) {
	archive := writeArchive(t,
		tar.Header{Name: "tool-1/", Typeflag: tar.TypeDir, Mode: 0o755},
		tar.Header{Name: "tool-1/bin/", Typeflag: tar.TypeDir, Mode: 0o755},
		tar.Header{Name: "tool-1/bin/real", Typeflag: tar.TypeReg, Mode: 0o755},
		tar.Header{Name: "tool-1/bin/tool", Typeflag: tar.TypeSymlink, Linkname: "real"},
		tar.Header{Name: "tool-1/share/data", Typeflag: tar.TypeReg, Mode: 0o644},
	)
	digest, err := sha256File(archive)
	if err != nil {
		t.Fatal(err)
	}
	requests := 0
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		requests++
		http.ServeFile(w, r, archive)
	}))
	defer server.Close()
	out := filepath.Join(t.TempDir(), "out")
	// What an older pin left there must go.
	if err := os.MkdirAll(out, 0o755); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(out, "tool"), []byte("old"), 0o755); err != nil {
		t.Fatal(err)
	}
	spec := Spec{Tag: "v1", SHA256: digest, Archive: "a.tar.gz", URL: server.URL, Out: out, Binary: "tool", Member: "bin/tool", Tree: true}
	for i, wantCached := range []bool{false, true} {
		if cached, err := spec.Fetch(); err != nil || cached != wantCached {
			t.Fatalf("fetch %d: cached %v, %v", i, cached, err)
		}
	}
	if requests != 1 {
		t.Errorf("%d downloads, want 1", requests)
	}
	if data, err := os.ReadFile(filepath.Join(out, "tool")); err != nil || string(data) != "body" {
		t.Errorf("tool = %q, %v", data, err)
	}
	if info, err := os.Stat(filepath.Join(out, "tool")); err != nil || info.Mode().Perm()&0o100 == 0 {
		t.Errorf("tool is not executable: %v, %v", info, err)
	}
}

func TestExtractTreeStaysInside(t *testing.T) {
	for _, entries := range [][]tar.Header{
		{{Name: "a/../../escaped", Typeflag: tar.TypeReg, Mode: 0o644}},
		{{Name: "a/link", Typeflag: tar.TypeSymlink, Linkname: ".."}, {Name: "a/link/escaped", Typeflag: tar.TypeReg, Mode: 0o644}},
	} {
		if err := extractTree(writeArchive(t, entries...), t.TempDir()); err == nil {
			t.Errorf("extracted %q", entries[len(entries)-1].Name)
		}
	}
}
