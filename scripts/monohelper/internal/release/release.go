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
	"path"
	"path/filepath"
	"strings"
	"time"

	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/ci"
)

// Spec is one pinned release binary; Out is a cached path keyed in-file by tag + digest.
// Member is the binary's path inside the archive, when it isn't Binary at the top level. Tree
// installs the archive's one top-level directory as Out, for a binary that needs the files beside
// it; Out/Binary is then a link to Member, a path in that directory.
type Spec struct {
	Tag, SHA256, Archive, URL string
	Out, Binary, Member       string
	Tree                      bool
}

const packwandDir = "packwand-bin"

func packwandSpec() Spec {
	tag := envOr("PACKWAND_TAG", "packwand-v27.0.0")
	// Download path segment Tangled gives the tag's artifacts (the tag object's id).
	tagID := envOr("PACKWAND_TAG_ID", "99dd5b8c7de6bc906fcf703c8ed79e0b518334d3")
	archive := "packwand-cli-linux-x64.tar.gz"
	return Spec{
		Tag:     tag,
		SHA256:  envOr("PACKWAND_SHA256", "8a4031a63015def84b8be71ca189e9bb54e8c3fd2ed9d60920931bddcf874440"),
		Archive: archive,
		URL:     "https://tangled.org/omoso.tngl.sh/packtools/tags/" + tagID + "/download/" + archive,
		Out:     packwandDir,
		Binary:  "packwand",
		Member:  "bin/packwand",
		Tree:    true,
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
// with the worker programs and data it runs from beside it.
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
	if s.Tree {
		if err := s.installTree(archive); err != nil {
			return false, err
		}
		return false, os.WriteFile(revFile, []byte(stamp+"\n"), 0o644)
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

// installTree replaces Out with the archive's top-level directory and links Binary to Member.
func (s Spec) installTree(archive string) error {
	if err := os.RemoveAll(s.Out); err != nil {
		return err
	}
	if err := os.Mkdir(s.Out, 0o755); err != nil {
		return err
	}
	if err := extractTree(archive, s.Out); err != nil {
		return err
	}
	if !ci.IsFile(filepath.Join(s.Out, s.Member)) {
		return fmt.Errorf("%s has no %s", s.Archive, s.Member)
	}
	return os.Symlink(s.Member, filepath.Join(s.Out, s.Binary))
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

// extractTree unpacks a .tar.gz into dest without each entry's first path segment. os.Root keeps
// every write inside dest.
func extractTree(archive, dest string) error {
	root, err := os.OpenRoot(dest)
	if err != nil {
		return err
	}
	defer root.Close()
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
			return nil
		}
		if err != nil {
			return err
		}
		_, name, _ := strings.Cut(strings.TrimPrefix(hdr.Name, "./"), "/")
		if name = strings.TrimSuffix(name, "/"); name == "" {
			continue
		}
		if err := extractEntry(root, tr, hdr, name); err != nil {
			return fmt.Errorf("%s: %s: %w", filepath.Base(archive), hdr.Name, err)
		}
	}
}

func extractEntry(root *os.Root, r io.Reader, hdr *tar.Header, name string) error {
	if err := root.MkdirAll(path.Dir(name), 0o755); err != nil {
		return err
	}
	switch hdr.Typeflag {
	case tar.TypeDir:
		return root.MkdirAll(name, 0o755)
	case tar.TypeSymlink:
		return root.Symlink(hdr.Linkname, name)
	case tar.TypeReg:
		out, err := root.OpenFile(name, os.O_CREATE|os.O_WRONLY|os.O_EXCL, hdr.FileInfo().Mode().Perm())
		if err != nil {
			return err
		}
		if _, err := io.Copy(out, r); err != nil {
			out.Close()
			return err
		}
		return out.Close()
	}
	return fmt.Errorf("unexpected entry type %q", hdr.Typeflag)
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
