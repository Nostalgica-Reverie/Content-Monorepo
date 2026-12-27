package boottest

import (
	"archive/zip"
	"bytes"
	"context"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"slices"
	"sort"
	"strings"
	"time"

	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/depcheck"
)

const fabricOverridesFile = "config/fabric_loader_dependencies.json"

// isModJar is a jar the loader loads: directly in mods/.
func isModJar(path string) bool {
	name, ok := strings.CutPrefix(path, "mods/")
	return ok && !strings.Contains(name, "/") && strings.HasSuffix(strings.ToLower(name), ".jar")
}

// testDeps checks each side's mods against each other, from their metadata, before any game
// starts. The jars land in the mod cache the server and client then install from.
func (t *tester) testDeps(ctx context.Context, pack string, archive *zip.Reader, index *MrpackIndex, loader, loaderVersion string) (Result, error) {
	l := depcheck.Loader{Name: loader, Minecraft: index.Dependencies["minecraft"], LoaderVersion: loaderVersion}
	if l.MetadataFile() == "" {
		detail := "Forge before 1.13 declares no dependencies in its metadata"
		if loader == "quilt" {
			detail = "the dependency check doesn't read quilt.mod.json yet"
		}
		return Result{Pack: pack, Stage: "deps", Status: "skip", Detail: detail}, nil
	}
	started := time.Now()

	// A jar is a cached download or a member of the mrpack's overrides; a later entry for the
	// same path replaces an earlier one, as installPack does.
	type jarRef struct {
		cached string
		member *zip.File
	}
	sides := []string{"client", "server"}
	jars := map[string]map[string]jarRef{"client": {}, "server": {}}
	overrides := map[string][]byte{}
	var jobs []Job
	for _, f := range index.Files {
		if !isModJar(f.Path) {
			continue
		}
		sha512 := f.Hashes["sha512"]
		if len(sha512) < 2 {
			return Result{}, fmt.Errorf("modrinth.index.json: %s has no sha512", f.Path)
		}
		cached := filepath.Join(t.cache, "mods", sha512[:2], sha512)
		used := false
		for _, side := range sides {
			if f.Env[side] != "unsupported" {
				jars[side][f.Path] = jarRef{cached: cached}
				used = true
			}
		}
		if used {
			jobs = append(jobs, Job{URLs: f.Downloads, Dest: cached, SHA512: sha512})
		}
	}
	for _, side := range sides {
		for _, prefix := range []string{"overrides/", side + "-overrides/"} {
			for _, member := range archive.File {
				rel, ok := strings.CutPrefix(member.Name, prefix)
				if !ok || member.FileInfo().IsDir() {
					continue
				}
				switch {
				case isModJar(rel):
					jars[side][rel] = jarRef{member: member}
				case rel == fabricOverridesFile:
					data, err := readMember(member)
					if err != nil {
						return Result{}, err
					}
					overrides[side] = data
				}
			}
		}
	}
	if err := t.dl.FetchAll(ctx, jobs); err != nil {
		return Result{}, err
	}

	// Each jar is read once, whichever sides load it.
	type parsed struct {
		mods     []depcheck.Mod
		warnings []string
	}
	cache := map[jarRef]parsed{}
	readJar := func(path string, ref jarRef) (parsed, error) {
		if p, ok := cache[ref]; ok {
			return p, nil
		}
		var r io.ReaderAt
		var size int64
		if ref.member != nil {
			data, err := readMember(ref.member)
			if err != nil {
				return parsed{}, err
			}
			r, size = bytes.NewReader(data), int64(len(data))
		} else {
			f, err := os.Open(ref.cached)
			if err != nil {
				return parsed{}, err
			}
			defer f.Close()
			info, err := f.Stat()
			if err != nil {
				return parsed{}, err
			}
			r, size = f, info.Size()
		}
		mods, warnings := depcheck.ReadJar(l, path, r, size)
		cache[ref] = parsed{mods, warnings}
		return cache[ref], nil
	}

	var problems []depcheck.Problem
	var warnings []string
	counts := map[string]int{}
	for _, side := range sides {
		paths := make([]string, 0, len(jars[side]))
		for path := range jars[side] {
			paths = append(paths, path)
		}
		sort.Strings(paths)
		var mods []depcheck.Mod
		for _, path := range paths {
			p, err := readJar(path, jars[side][path])
			if err != nil {
				return Result{}, err
			}
			mods = append(mods, p.mods...)
			for _, w := range p.warnings {
				if !slices.Contains(warnings, w) {
					warnings = append(warnings, w)
				}
			}
			for _, m := range p.mods {
				if !m.Nested && m.Sides != "none" && (m.Sides == "both" || m.Sides == side) {
					counts[side]++
				}
			}
		}
		found, err := depcheck.Check(l, side, mods, overrides[side])
		if err != nil {
			return Result{Pack: pack, Stage: "deps", Status: "fail", Detail: err.Error(), Cause: "pack", Outcome: outcomeDeps,
				Seconds: time.Since(started).Seconds()}, nil
		}
		problems = append(problems, found...)
	}
	seconds := time.Since(started).Seconds()
	for _, w := range warnings {
		fmt.Fprintf(t.w(), "warning: %s\n", w)
	}
	unread := ""
	if len(warnings) > 0 {
		unread = fmt.Sprintf(" (%d jar(s) unreadable, so unchecked)", len(warnings))
	}
	if len(problems) == 0 {
		detail := fmt.Sprintf("every dependency met: %d mods on the client, %d on the server%s", counts["client"], counts["server"], unread)
		return Result{Pack: pack, Stage: "deps", Status: "pass", Detail: detail, Seconds: seconds}, nil
	}
	lines := make([]string, len(problems))
	for i, p := range problems {
		lines[i] = p.String()
		fmt.Fprintf(t.w(), "  %s\n", lines[i])
	}
	detail := lines[0]
	if len(lines) > 1 {
		detail += fmt.Sprintf("; and %d more", len(lines)-1)
	}
	return Result{Pack: pack, Stage: "deps", Status: "fail", Detail: detail + unread, Seconds: seconds, Cause: "pack", Outcome: outcomeDeps,
		Excerpts: []Excerpt{{Source: "dep-check", Text: strings.Join(lines, "\n")}}}, nil
}

func readMember(member *zip.File) ([]byte, error) {
	r, err := member.Open()
	if err != nil {
		return nil, err
	}
	defer r.Close()
	return io.ReadAll(r)
}
