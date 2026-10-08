package boottest

import (
	"archive/zip"
	"context"
	"crypto/md5"
	"encoding/hex"
	"errors"
	"fmt"
	"io"
	"io/fs"
	"net"
	"os"
	"path/filepath"
	"strings"
)

// MrpackIndex is the subset of modrinth.index.json the test uses.
type MrpackIndex struct {
	Dependencies map[string]string `json:"dependencies"`
	Files        []struct {
		Path      string            `json:"path"`
		Hashes    map[string]string `json:"hashes"`
		Downloads []string          `json:"downloads"`
		Env       map[string]string `json:"env"`
	} `json:"files"`
}

// installPack lays out the mrpack's files for one side, hard-linked out of the mod cache, then
// its overrides.
func (t *tester) installPack(ctx context.Context, archive *zip.Reader, index *MrpackIndex, side, instance string) error {
	type placed struct{ path, cached string }
	var files []placed
	var jobs []Job
	for _, f := range index.Files {
		env, ok := f.Env[side]
		if !ok {
			env = "required"
		}
		if env == "unsupported" {
			continue
		}
		sha512 := f.Hashes["sha512"]
		if len(sha512) < 2 {
			return fmt.Errorf("modrinth.index.json: %s has no sha512", f.Path)
		}
		cached := filepath.Join(t.cache, "mods", sha512[:2], sha512)
		files = append(files, placed{f.Path, cached})
		jobs = append(jobs, Job{URLs: f.Downloads, Dest: cached, SHA512: sha512})
	}
	if err := t.dl.FetchAll(ctx, jobs); err != nil {
		return err
	}
	for _, f := range files {
		target, err := safeJoin(instance, f.path)
		if err != nil {
			return err
		}
		if err := os.MkdirAll(filepath.Dir(target), 0o755); err != nil {
			return err
		}
		if _, err := os.Stat(target); err == nil {
			// Launchers let a later entry win; say so, since it's usually a packaging slip.
			fmt.Fprintf(os.Stderr, "warning: modrinth.index.json lists %s more than once\n", f.path)
			if err := os.Remove(target); err != nil {
				return err
			}
		}
		if err := os.Link(f.cached, target); err != nil {
			if err := copyFile(f.cached, target); err != nil {
				return err
			}
		}
	}
	for _, prefix := range []string{"overrides/", side + "-overrides/"} {
		for _, member := range archive.File {
			if !strings.HasPrefix(member.Name, prefix) || member.FileInfo().IsDir() {
				continue
			}
			target, err := safeJoin(instance, member.Name[len(prefix):])
			if err != nil {
				return err
			}
			if err := os.MkdirAll(filepath.Dir(target), 0o755); err != nil {
				return err
			}
			if err := extractTo(member, target); err != nil {
				return err
			}
		}
	}
	return nil
}

// extractTo replaces target rather than writing into it: target may be a hard link into the
// mod cache, and truncating it would corrupt the cached file.
func extractTo(member *zip.File, target string) error {
	if err := os.Remove(target); err != nil && !errors.Is(err, fs.ErrNotExist) {
		return err
	}
	src, err := member.Open()
	if err != nil {
		return err
	}
	defer src.Close()
	dst, err := os.OpenFile(target, os.O_CREATE|os.O_EXCL|os.O_WRONLY, 0o644)
	if err != nil {
		return err
	}
	if _, err := io.Copy(dst, src); err != nil {
		dst.Close()
		return err
	}
	return dst.Close()
}

// safeJoin joins an mrpack path onto the instance, refusing anything that escapes it.
func safeJoin(root, relative string) (string, error) {
	target := filepath.Join(root, relative)
	rel, err := filepath.Rel(root, target)
	if filepath.IsAbs(relative) || err != nil || rel == ".." || strings.HasPrefix(rel, ".."+string(filepath.Separator)) {
		return "", fmt.Errorf("mrpack path escapes the instance: %s", relative)
	}
	return target, nil
}

func linkCache(instance, name, cached string) error {
	if err := os.MkdirAll(cached, 0o755); err != nil {
		return err
	}
	return os.Symlink(cached, filepath.Join(instance, name))
}

// splitLines splits on \n, \r\n and \r without a trailing empty line.
func splitLines(text string) []string {
	text = strings.ReplaceAll(strings.ReplaceAll(text, "\r\n", "\n"), "\r", "\n")
	if text == "" {
		return nil
	}
	return strings.Split(strings.TrimSuffix(text, "\n"), "\n")
}

func readLines(path string) ([]string, error) {
	data, err := os.ReadFile(path)
	if errors.Is(err, fs.ErrNotExist) {
		return nil, nil
	}
	return splitLines(string(data)), err
}

// setProperties sets keys in a .properties file, keeping whatever else the pack put there.
func setProperties(path string, values [][2]string) error {
	lines, err := readLines(path)
	if err != nil {
		return err
	}
	pending := map[string]string{}
	for _, kv := range values {
		pending[kv[0]] = kv[1]
	}
	for i, line := range lines {
		key, _, _ := strings.Cut(line, "=")
		key = strings.TrimSpace(key)
		if v, ok := pending[key]; ok {
			lines[i] = key + "=" + v
			delete(pending, key)
		}
	}
	for _, kv := range values {
		if v, ok := pending[kv[0]]; ok {
			lines = append(lines, kv[0]+"="+v)
		}
	}
	return os.WriteFile(path, []byte(strings.Join(lines, "\n")+"\n"), 0o644)
}

// wantedOptions skip first-launch prompts and keep the render load modest, over the pack's own options.
var wantedOptions = [][2]string{
	{"onboardAccessibility", "false"},
	{"tutorialStep", "none"},
	{"joinedFirstServer", "true"},
	{"skipMultiplayerWarning", "true"},
	{"pauseOnLostFocus", "false"},
	{"narrator", "0"},
	{"renderDistance", "6"},
	{"simulationDistance", "5"},
}

func setOptions(path string) error {
	lines, err := readLines(path)
	if err != nil {
		return err
	}
	wanted := map[string]bool{}
	for _, kv := range wantedOptions {
		wanted[kv[0]] = true
	}
	var keep []string
	for _, line := range lines {
		if key, _, _ := strings.Cut(line, ":"); !wanted[key] {
			keep = append(keep, line)
		}
	}
	for _, kv := range wantedOptions {
		keep = append(keep, kv[0]+":"+kv[1])
	}
	return os.WriteFile(path, []byte(strings.Join(keep, "\n")+"\n"), 0o644)
}

func freePort() (int, error) {
	l, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return 0, err
	}
	defer l.Close()
	return l.Addr().(*net.TCPAddr).Port, nil
}

// offlineUUID is the name-based (v3) UUID offline-mode servers give a player, as 32 hex digits.
func offlineUUID(player string) string {
	sum := md5.Sum([]byte("OfflinePlayer:" + player))
	sum[6] = sum[6]&0x0f | 0x30
	sum[8] = sum[8]&0x3f | 0x80
	return hex.EncodeToString(sum[:])
}

func copyFile(src, dest string) error {
	in, err := os.Open(src)
	if err != nil {
		return err
	}
	defer in.Close()
	info, err := in.Stat()
	if err != nil {
		return err
	}
	out, err := os.OpenFile(dest, os.O_CREATE|os.O_WRONLY|os.O_TRUNC, info.Mode().Perm())
	if err != nil {
		return err
	}
	if _, err := io.Copy(out, in); err != nil {
		out.Close()
		return err
	}
	return out.Close()
}

// copyTree copies a directory of regular files and directories, creating dest and its parents.
func copyTree(src, dest string) error {
	return filepath.WalkDir(src, func(path string, d fs.DirEntry, err error) error {
		if err != nil {
			return err
		}
		rel, err := filepath.Rel(src, path)
		if err != nil {
			return err
		}
		target := filepath.Join(dest, rel)
		if d.IsDir() {
			return os.MkdirAll(target, 0o755)
		}
		return copyFile(path, target)
	})
}
