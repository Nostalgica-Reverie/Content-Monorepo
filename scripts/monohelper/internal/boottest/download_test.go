package boottest

import (
	"archive/zip"
	"bytes"
	"context"
	"crypto/sha1"
	"crypto/sha512"
	"encoding/hex"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"sync/atomic"
	"testing"
	"time"
)

func sha1Hex(b []byte) string   { s := sha1.Sum(b); return hex.EncodeToString(s[:]) }
func sha512Hex(b []byte) string { s := sha512.Sum512(b); return hex.EncodeToString(s[:]) }

func testDownloader() *Downloader {
	d := NewDownloader()
	d.retry = time.Millisecond
	return d
}

func TestFetchVerifiesAndCaches(t *testing.T) {
	body := []byte("jar bytes")
	var hits atomic.Int32
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		hits.Add(1)
		w.Write(body)
	}))
	defer srv.Close()

	dest := filepath.Join(t.TempDir(), "a", "b.jar")
	job := Job{URLs: []string{srv.URL}, Dest: dest, SHA1: sha1Hex(body), SHA512: sha512Hex(body)}
	d := testDownloader()
	if err := d.Fetch(context.Background(), job); err != nil {
		t.Fatal(err)
	}
	old := time.Now().Add(-48 * time.Hour)
	os.Chtimes(dest, old, old)
	if err := d.Fetch(context.Background(), job); err != nil {
		t.Fatal(err)
	}
	if n := hits.Load(); n != 1 {
		t.Errorf("server hit %d times; a verified cache copy should be reused", n)
	}
	if info, _ := os.Stat(dest); info.ModTime().Before(time.Now().Add(-time.Hour)) {
		t.Error("cache hit did not refresh mtime")
	}
	leftovers, _ := filepath.Glob(filepath.Join(filepath.Dir(dest), "*.part"))
	if len(leftovers) > 0 {
		t.Errorf("left .part files: %v", leftovers)
	}
}

func TestFetchFallsBackOnMismatch(t *testing.T) {
	good := []byte("good")
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path == "/bad" {
			w.Write([]byte("tampered"))
			return
		}
		w.Write(good)
	}))
	defer srv.Close()

	dest := filepath.Join(t.TempDir(), "mod.jar")
	job := Job{URLs: []string{srv.URL + "/bad", srv.URL + "/good"}, Dest: dest, SHA512: sha512Hex(good)}
	if err := testDownloader().Fetch(context.Background(), job); err != nil {
		t.Fatal(err)
	}
	assertFile(t, dest, "good")

	job.URLs = []string{srv.URL + "/bad"}
	job.Dest = filepath.Join(t.TempDir(), "other.jar")
	err := testDownloader().Fetch(context.Background(), job)
	if err == nil || !strings.Contains(err.Error(), "hash mismatch") {
		t.Errorf("Fetch = %v, want a hash mismatch", err)
	}
	if _, statErr := os.Stat(job.Dest); statErr == nil {
		t.Error("a mismatched download was left in place")
	}
}

func TestFetchAllFailsFastAndDedupes(t *testing.T) {
	var requests atomic.Int32
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		requests.Add(1)
		switch r.URL.Path {
		case "/missing":
			http.NotFound(w, r)
		case "/slow":
			select {
			case <-r.Context().Done():
			case <-time.After(30 * time.Second):
			}
		default:
			w.Write([]byte("x"))
		}
	}))
	defer srv.Close()
	dir := t.TempDir()

	dup := Job{URLs: []string{srv.URL + "/dup"}, Dest: filepath.Join(dir, "dup")}
	if err := testDownloader().FetchAll(context.Background(), []Job{dup, dup, dup}); err != nil {
		t.Fatal(err)
	}
	if n := requests.Load(); n != 1 {
		t.Errorf("duplicate jobs made %d requests, want 1", n)
	}

	jobs := []Job{{URLs: []string{srv.URL + "/missing"}, Dest: filepath.Join(dir, "missing")}}
	for i := range 40 {
		jobs = append(jobs, Job{URLs: []string{srv.URL + "/slow"}, Dest: filepath.Join(dir, "slow", string(rune('a'+i)))})
	}
	start := time.Now()
	err := testDownloader().FetchAll(context.Background(), jobs)
	if err == nil || !strings.Contains(err.Error(), "404") {
		t.Errorf("FetchAll = %v, want the 404", err)
	}
	if took := time.Since(start); took > 5*time.Second {
		t.Errorf("FetchAll took %v after a failure; it should cancel the rest", took)
	}
}

// An override at the same path as a hard-linked mod must not truncate the cached copy.
func TestOverrideDoesNotWriteThroughHardLink(t *testing.T) {
	modBytes := []byte("cached mod jar")
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { w.Write(modBytes) }))
	defer srv.Close()

	var buf bytes.Buffer
	zw := zip.NewWriter(&buf)
	w, _ := zw.Create("overrides/mods/shared.jar")
	w.Write([]byte("override"))
	zw.Close()
	zr, err := zip.NewReader(bytes.NewReader(buf.Bytes()), int64(buf.Len()))
	if err != nil {
		t.Fatal(err)
	}

	var index MrpackIndex
	mustUnmarshal(t, `{"files":[{"path":"mods/shared.jar","hashes":{"sha512":"`+sha512Hex(modBytes)+`"},"downloads":["`+srv.URL+`"]}]}`, &index)
	root := t.TempDir()
	tt := &tester{cache: filepath.Join(root, "cache"), dl: testDownloader()}
	instance := filepath.Join(root, "instance")
	if err := tt.installPack(context.Background(), zr, &index, "server", instance); err != nil {
		t.Fatal(err)
	}
	assertFile(t, filepath.Join(instance, "mods", "shared.jar"), "override")
	sum := sha512Hex(modBytes)
	assertFile(t, filepath.Join(tt.cache, "mods", sum[:2], sum), string(modBytes))
}
