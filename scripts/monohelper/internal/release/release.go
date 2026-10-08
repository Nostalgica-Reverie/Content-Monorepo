// Package release fetches pinned Tangled release binaries. Each archive's SHA-256 is pinned
// here rather than read from the release's .sha256, which sits beside the archive and would
// change along with it.
package release

import (
	"archive/tar"
	"compress/gzip"
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"fmt"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"time"

	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/ci"
)

// Spec is one pinned release binary; Out is a Tangled `cache` path keyed in-file by tag + digest.
type Spec struct {
	Tag, SHA256, Archive, URL string
	Out, Binary               string
}

const packwandDir = "packwand-bin"

func packwandSpec() Spec {
	tag := envOr("PACKWAND_TAG", "v26.10.4")
	// Download path segment Tangled gives the tag's artifacts (the tag object's id).
	tagID := envOr("PACKWAND_TAG_ID", "64f7896e71b81b13086c075d7cb5b597e5f429b7")
	archive := "packwand-cli-linux-musl-x64.tar.gz"
	return Spec{
		Tag:     tag,
		SHA256:  envOr("PACKWAND_SHA256", "41f102f838c9642cc12a721e42cd5f4cb9ff7c58a345f4c51af22ebffd2ea4db"),
		Archive: archive,
		URL:     "https://tangled.org/omoso.tngl.sh/packwandzig/tags/" + tagID + "/download/" + archive,
		Out:     packwandDir,
		Binary:  "packwand",
	}
}

func packeaterSpec() Spec {
	tag := envOr("PACKEATER_TAG", "v26.2.1")
	tagID := envOr("PACKEATER_TAG_ID", "62e10aa1a14e85c06497b4ad178b518ff9727745")
	archive := "packeater-" + tag + "-linux-x64.tar.gz"
	return Spec{
		Tag:     tag,
		SHA256:  envOr("PACKEATER_SHA256", "81e84e3a1b5c4f2e5dc7a15a9b241b13f71a884e2b9c26a2f850ed7867d0648d"),
		Archive: archive,
		URL:     "https://tangled.org/omoso.tngl.sh/packeater/tags/" + tagID + "/download/" + archive,
		Out:     "packeater-bin",
		Binary:  "packeater-sidecar",
	}
}

// PackwandMain implements `monohelper fetch-packwand`: the static musl Packwand CLI in packwand-bin.
// Replacing packwand-bin also drops a packeater-sidecar from an older cache; fetch-packeater reinstalls it.
func PackwandMain(args []string) (int, error) {
	if len(args) > 0 {
		return 2, ci.UsageError{Msg: "fetch-packwand takes no arguments"}
	}
	spec := packwandSpec()
	cached, err := spec.Fetch()
	if err != nil {
		return 1, err
	}
	if cached {
		fmt.Printf("using cached %s at %s\n", spec.Binary, spec.Tag)
	}
	return 0, ci.Run(filepath.Join(spec.Out, spec.Binary), "version")
}

// PackeaterMain implements `monohelper fetch-packeater`: packeater-sidecar, installed next to
// packwand, where Packwand discovers it.
func PackeaterMain(args []string) (int, error) {
	if len(args) > 0 {
		return 2, ci.UsageError{Msg: "fetch-packeater takes no arguments"}
	}
	spec := packeaterSpec()
	cached, err := spec.Fetch()
	if err != nil {
		return 1, err
	}
	if cached {
		fmt.Printf("using cached %s at %s\n", spec.Binary, spec.Tag)
	}
	if info, err := os.Stat(packwandDir); err != nil || !info.IsDir() {
		return 1, fmt.Errorf("%s does not exist; run fetch-packwand first", packwandDir)
	}
	dest := filepath.Join(packwandDir, spec.Binary)
	if err := copyFile(filepath.Join(spec.Out, spec.Binary), dest, 0o755); err != nil {
		return 1, err
	}
	fmt.Printf("installed %s (%s)\n", dest, spec.Tag)
	return 0, nil
}

// Fetch downloads and installs the binary into Out unless a copy of the same tag and digest is
// there; it reports whether the cached copy was used.
func (s Spec) Fetch() (cached bool, err error) {
	stamp := s.Tag + " " + s.SHA256
	revFile := filepath.Join(s.Out, ".rev")
	if ci.IsFile(filepath.Join(s.Out, s.Binary)) {
		if rev, err := os.ReadFile(revFile); err == nil && strings.TrimSpace(string(rev)) == stamp {
			return true, nil
		}
	}

	tmp, err := os.MkdirTemp("", "monohelper-release-")
	if err != nil {
		return false, err
	}
	defer os.RemoveAll(tmp)
	archive := filepath.Join(tmp, s.Archive)
	if err := download(s.URL, archive); err != nil {
		return false, err
	}
	if digest, err := sha256File(archive); err != nil {
		return false, err
	} else if digest != s.SHA256 {
		return false, fmt.Errorf("%s has sha256 %s, expected %s", s.Archive, digest, s.SHA256)
	}
	extracted := filepath.Join(tmp, "extracted")
	if err := extractMember(archive, s.Binary, extracted); err != nil {
		return false, err
	}
	if err := os.RemoveAll(s.Out); err != nil {
		return false, err
	}
	if err := os.Mkdir(s.Out, 0o755); err != nil {
		return false, err
	}
	if err := copyFile(extracted, filepath.Join(s.Out, s.Binary), 0o755); err != nil {
		return false, err
	}
	return false, os.WriteFile(revFile, []byte(stamp+"\n"), 0o644)
}

// download fetches url to dest, retrying transient failures like `curl --retry 3`.
func download(url, dest string) error {
	var err error
	for attempt := 0; attempt <= 3; attempt++ {
		if attempt > 0 {
			time.Sleep(time.Duration(attempt) * time.Second)
		}
		if err = downloadOnce(url, dest); err == nil {
			return nil
		}
	}
	return err
}

func downloadOnce(url, dest string) error {
	resp, err := http.Get(url)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return fmt.Errorf("GET %s: %s", url, resp.Status)
	}
	f, err := os.Create(dest)
	if err != nil {
		return err
	}
	if _, err := io.Copy(f, resp.Body); err != nil {
		f.Close()
		return fmt.Errorf("GET %s: %w", url, err)
	}
	return f.Close()
}

func sha256File(path string) (string, error) {
	f, err := os.Open(path)
	if err != nil {
		return "", err
	}
	defer f.Close()
	h := sha256.New()
	if _, err := io.Copy(h, f); err != nil {
		return "", err
	}
	return hex.EncodeToString(h.Sum(nil)), nil
}

// extractMember writes the regular-file member `name` of a .tar.gz to dest.
func extractMember(archive, name, dest string) error {
	f, err := os.Open(archive)
	if err != nil {
		return err
	}
	defer f.Close()
	gz, err := gzip.NewReader(f)
	if err != nil {
		return err
	}
	tr := tar.NewReader(gz)
	for {
		hdr, err := tr.Next()
		if errors.Is(err, io.EOF) {
			return fmt.Errorf("%s has no member %q", filepath.Base(archive), name)
		}
		if err != nil {
			return err
		}
		if strings.TrimPrefix(hdr.Name, "./") != name {
			continue
		}
		if hdr.Typeflag != tar.TypeReg {
			return fmt.Errorf("%s: %q is not a regular file", filepath.Base(archive), name)
		}
		out, err := os.OpenFile(dest, os.O_CREATE|os.O_WRONLY|os.O_TRUNC, 0o755)
		if err != nil {
			return err
		}
		if _, err := io.Copy(out, tr); err != nil {
			out.Close()
			return err
		}
		return out.Close()
	}
}

func copyFile(src, dest string, mode os.FileMode) error {
	in, err := os.Open(src)
	if err != nil {
		return err
	}
	defer in.Close()
	out, err := os.OpenFile(dest, os.O_CREATE|os.O_WRONLY|os.O_TRUNC, mode)
	if err != nil {
		return err
	}
	if _, err := io.Copy(out, in); err != nil {
		out.Close()
		return err
	}
	if err := out.Close(); err != nil {
		return err
	}
	return os.Chmod(dest, mode)
}

func envOr(name, fallback string) string {
	if v := os.Getenv(name); v != "" {
		return v
	}
	return fallback
}
