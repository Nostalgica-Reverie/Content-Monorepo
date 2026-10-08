package boottest

import (
	"context"
	"crypto/sha1"
	"crypto/sha512"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"hash"
	"io"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

const (
	downloadThreads = 16
	getAttempts     = 3
	stallTimeout    = 120 * time.Second
)

// Job is one file to fetch into the cache, from the first URL whose content matches the hashes.
type Job struct {
	URLs   []string
	Dest   string
	SHA1   string
	SHA512 string
}

// Downloader shares one keep-alive HTTP client across every fetch.
type Downloader struct {
	client *http.Client
	retry  time.Duration // pause unit between GET attempts
}

func NewDownloader() *Downloader {
	transport := http.DefaultTransport.(*http.Transport).Clone()
	transport.MaxIdleConnsPerHost = downloadThreads
	transport.ResponseHeaderTimeout = stallTimeout
	transport.DialContext = (&net.Dialer{Timeout: 30 * time.Second, KeepAlive: 30 * time.Second}).DialContext
	return &Downloader{client: &http.Client{Transport: transport}, retry: 5 * time.Second}
}

// Fetch downloads into the cache unless a verified copy is already there. Every use refreshes
// the file's mtime, which is what pruning goes by.
func (d *Downloader) Fetch(ctx context.Context, job Job) error {
	if ok, _ := matches(job.Dest, job.SHA1, job.SHA512); ok {
		now := time.Now()
		return os.Chtimes(job.Dest, now, now)
	}
	if err := os.MkdirAll(filepath.Dir(job.Dest), 0o755); err != nil {
		return err
	}
	var errs []string
	for _, url := range job.URLs {
		err := d.fetchFrom(ctx, url, job)
		if err == nil {
			return nil
		}
		if ctx.Err() != nil {
			return ctx.Err()
		}
		errs = append(errs, err.Error())
	}
	if len(errs) == 0 {
		return fmt.Errorf("no download URL for %s", filepath.Base(job.Dest))
	}
	return errors.New(strings.Join(errs, "; "))
}

// fetchFrom streams one URL to a .part file, hashing as it writes, and renames it into place.
func (d *Downloader) fetchFrom(ctx context.Context, url string, job Job) error {
	part, err := os.CreateTemp(filepath.Dir(job.Dest), filepath.Base(job.Dest)+".*.part")
	if err != nil {
		return err
	}
	defer os.Remove(part.Name())
	defer part.Close()

	var sum *hashes
	for attempt := 1; ; attempt++ {
		if _, err := part.Seek(0, io.SeekStart); err != nil {
			return err
		}
		if err := part.Truncate(0); err != nil {
			return err
		}
		sum = newHashes(job.SHA1, job.SHA512)
		err = d.get(ctx, url, io.MultiWriter(part, sum))
		if err == nil {
			break
		}
		if attempt == getAttempts || ctx.Err() != nil {
			return fmt.Errorf("GET %s failed: %w", url, err)
		}
		select {
		case <-time.After(time.Duration(attempt) * d.retry):
		case <-ctx.Done():
			return ctx.Err()
		}
	}
	if !sum.match(job.SHA1, job.SHA512) {
		return fmt.Errorf("%s: hash mismatch", url)
	}
	if err := part.Close(); err != nil {
		return err
	}
	return os.Rename(part.Name(), job.Dest)
}

func (d *Downloader) get(ctx context.Context, url string, w io.Writer) error {
	ctx, cancel := context.WithCancelCause(ctx)
	defer cancel(nil)
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, url, nil)
	if err != nil {
		return err
	}
	req.Header.Set("User-Agent", userAgent)
	resp, err := d.client.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode < 200 || resp.StatusCode > 299 {
		return fmt.Errorf("HTTP %s", resp.Status)
	}
	// A body that stops flowing for stallTimeout fails instead of hanging the run.
	stall := time.AfterFunc(stallTimeout, func() { cancel(errors.New("download stalled")) })
	defer stall.Stop()
	buf := make([]byte, 256<<10)
	for {
		n, err := resp.Body.Read(buf)
		if n > 0 {
			stall.Reset(stallTimeout)
			if _, werr := w.Write(buf[:n]); werr != nil {
				return werr
			}
		}
		if errors.Is(err, io.EOF) {
			return nil
		}
		if err != nil {
			if cause := context.Cause(ctx); cause != nil {
				return cause
			}
			return err
		}
	}
}

func (d *Downloader) GetJSON(ctx context.Context, url string, v any) error {
	var body strings.Builder
	var err error
	for attempt := 1; attempt <= getAttempts; attempt++ {
		body.Reset()
		if err = d.get(ctx, url, &body); err == nil {
			return json.Unmarshal([]byte(body.String()), v)
		}
		if ctx.Err() != nil {
			return ctx.Err()
		}
		if attempt < getAttempts {
			select {
			case <-time.After(time.Duration(attempt) * d.retry):
			case <-ctx.Done():
				return ctx.Err()
			}
		}
	}
	return fmt.Errorf("GET %s failed: %w", url, err)
}

// FetchAll fetches jobs with bounded concurrency, deduplicated by destination; the first
// failure cancels the rest.
func (d *Downloader) FetchAll(ctx context.Context, jobs []Job) error {
	ctx, cancel := context.WithCancelCause(ctx)
	defer cancel(nil)
	queue := make(chan Job)
	var wg sync.WaitGroup
	for range downloadThreads {
		wg.Go(func() {
			for job := range queue {
				if err := d.Fetch(ctx, job); err != nil {
					cancel(err)
				}
			}
		})
	}
	seen := map[string]bool{}
feed:
	for _, job := range jobs {
		if seen[job.Dest] {
			continue
		}
		seen[job.Dest] = true
		select {
		case queue <- job:
		case <-ctx.Done():
			break feed
		}
	}
	close(queue)
	wg.Wait()
	return context.Cause(ctx)
}

type hashes struct {
	sha1, sha512 hash.Hash
}

func newHashes(sha1sum, sha512sum string) *hashes {
	h := &hashes{}
	if sha1sum != "" {
		h.sha1 = sha1.New()
	}
	if sha512sum != "" {
		h.sha512 = sha512.New()
	}
	return h
}

func (h *hashes) Write(p []byte) (int, error) {
	if h.sha1 != nil {
		h.sha1.Write(p)
	}
	if h.sha512 != nil {
		h.sha512.Write(p)
	}
	return len(p), nil
}

func (h *hashes) match(sha1sum, sha512sum string) bool {
	return (h.sha1 == nil || hex.EncodeToString(h.sha1.Sum(nil)) == strings.ToLower(sha1sum)) &&
		(h.sha512 == nil || hex.EncodeToString(h.sha512.Sum(nil)) == strings.ToLower(sha512sum))
}

// matches reports whether path exists and has the given hashes, reading it once.
func matches(path, sha1sum, sha512sum string) (bool, error) {
	f, err := os.Open(path)
	if err != nil {
		return false, err
	}
	defer f.Close()
	if info, err := f.Stat(); err != nil || !info.Mode().IsRegular() {
		return false, err
	}
	sum := newHashes(sha1sum, sha512sum)
	if _, err := io.Copy(sum, f); err != nil {
		return false, err
	}
	return sum.match(sha1sum, sha512sum), nil
}
