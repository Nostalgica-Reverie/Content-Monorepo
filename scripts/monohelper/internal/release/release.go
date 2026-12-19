// Package release fetches pinned release binaries. Each archive's SHA-256 is pinned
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
// Member is the binary's path inside the archive, when it isn't Binary at the top level.
type Spec struct {
	Tag, SHA256, Archive, URL string
	Out, Binary, Member       string
}

const packwandDir = "packwand-bin"

func packwandSpec() Spec {
	tag := envOr("PACKWAND_TAG", "packwand-v26.11.1")
	// Download path segment Tangled gives the tag's artifacts (the tag object's id).
	tagID := envOr("PACKWAND_TAG_ID", "b0b266804c41d8d2a6fe1167ebf26c2be7424f9a")
	archive := "packwand-cli-linux-x64.tar.gz"
	return Spec{
		Tag:     tag,
		SHA256:  envOr("PACKWAND_SHA256", "14f3ba32d604a736d3e8eba10e38554a831bbba219ba5760f228b03098e47c38"),
		Archive: archive,
		URL:     "https://tangled.org/omoso.tngl.sh/packtools/tags/" + tagID + "/download/" + archive,
		Out:     packwandDir,
		Binary:  "packwand",
	}
}

// PortablemcSpec is the PortableMC CLI the client boot test launches the game with, installed into out.
func PortablemcSpec(out string) Spec {
	const version = "5.0.6"
	archive := "portablemc-" + version + "-linux-x86_64-gnu.tar.gz"
	return Spec{
		Tag:     "v" + version,
		SHA256:  "9b55d0d75b4e5a30d697109869a301009c5927883d34746ce212605e8a61ecad",
		Archive: archive,
		URL:     "https://github.com/theorzr/portablemc/releases/download/v" + version + "/" + archive,
		Out:     out,
		Binary:  "portablemc",
		Member:  strings.TrimSuffix(archive, ".tar.gz") + "/portablemc",
	}
}

// PackwandMain implements `monohelper fetch-packwand`: the static Packwand CLI in packwand-bin,
// which bundles Packopt.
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
	member := s.Member
	if member == "" {
		member = s.Binary
	}
	if err := extractMember(archive, member, extracted); err != nil {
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
