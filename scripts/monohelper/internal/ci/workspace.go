package ci

import (
	"encoding/json"
	"errors"
	"fmt"
	"io/fs"
	"os"
	"path"
	"path/filepath"
	"slices"
	"sort"
	"strings"
)

// projectCategories are the top-level folders that hold projects, in discovery order. A
// category's `.bases` folder holds the base projects its packs are built from.
var projectCategories = []string{"mods", "modpacks", "datapacks", "resourcepacks"}

const basesFolder = ".bases"

// Manifest is what planning reads of a project's manifest.json.
type Manifest struct {
	PackFormat json.RawMessage `json:"pack_format"`
	ID         string          `json:"id"`
	Type       string          `json:"type"`
	Version    string          `json:"version"`
	Role       json.RawMessage `json:"role"`
	Variants   []Variant       `json:"variants"`
	Pack       struct {
		Changelog struct {
			Source string `json:"source"`
		} `json:"changelog"`
	} `json:"pack"`
	Automation struct {
		FullAuto struct {
			Enabled json.RawMessage `json:"enabled"`
		} `json:"full_auto"`
	} `json:"automation"`
}

type Variant struct {
	ID        string `json:"id"`
	MCVersion string `json:"mc_version"`
	Loader    Loader `json:"loader"`
	Tail      string `json:"tail"`
}

// Loader is an object in a modpack's manifest and a bare name in a mod's.
type Loader struct{ Name string }

func (l *Loader) UnmarshalJSON(data []byte) error {
	if json.Unmarshal(data, &l.Name) == nil {
		return nil
	}
	var object struct {
		Name string `json:"name"`
	}
	err := json.Unmarshal(data, &object)
	l.Name = object.Name
	return err
}

// Key is the variant's directory and its name in `publish list`: `<mc_version>-<loader>[-<tail>]`,
// without the loader for a resource pack or datapack. A mod's variant is named by its `id`.
func (v Variant) Key() string {
	if v.ID != "" {
		return v.ID
	}
	key := v.MCVersion
	if v.Loader.Name != "" {
		key += "-" + v.Loader.Name
	}
	if v.Tail != "" {
		key += "-" + v.Tail
	}
	return key
}

// WorkspaceProject is a project as it is in the working tree.
type WorkspaceProject struct {
	Directory string
	Manifest  Manifest
}

// IsBase reports whether the project is a base: it feeds other packs and never publishes itself.
func (p WorkspaceProject) IsBase() bool {
	return strings.Contains(p.Directory, "/"+basesFolder+"/")
}

// IsModpack reports whether the project is a modpack. Packwand builds and publishes resource packs
// and datapacks too, but validates, minifies, fetches and generates changelogs for modpacks only.
func (m Manifest) IsModpack() bool { return m.Type == "modpack" }

// IsMod reports whether the project is a mod. Packwand publishes the jar Gradle left and never runs
// Gradle itself.
func (m Manifest) IsMod() bool { return m.Type == "mod" }

// ReadManifest reads the manifest of the project in a directory.
func ReadManifest(directory string) (Manifest, error) {
	data, err := os.ReadFile(filepath.Join(directory, "manifest.json"))
	if err != nil {
		return Manifest{}, err
	}
	return parseManifest(directory, data)
}

// IsModpack reads the type of the project in a directory.
func IsModpack(directory string) (bool, error) {
	manifest, err := ReadManifest(directory)
	return manifest.IsModpack(), err
}

// FullAuto reports whether the project opted in to full automation, with exactly `true`.
func (p WorkspaceProject) FullAuto() bool {
	return string(p.Manifest.Automation.FullAuto.Enabled) == "true"
}

// hasVariants reports whether each variant has a directory of its own, named by its key: always,
// except for a modpack that declares no named pack format (pwf:31 or later).
func (p WorkspaceProject) hasVariants() bool {
	return !p.Manifest.IsModpack() || strings.HasPrefix(string(p.Manifest.PackFormat), `"`)
}

func (p WorkspaceProject) keys() []string {
	if !p.hasVariants() {
		return nil
	}
	keys := make([]string, len(p.Manifest.Variants))
	for i, v := range p.Manifest.Variants {
		keys[i] = v.Key()
	}
	return keys
}

// resolve is the variant key a base mapping's `name` stands for: a key, a tail, or a Minecraft
// version that only one variant has; then the same without an old `-mr`/`-cf` suffix. "" if none.
func (p WorkspaceProject) resolve(name string) string {
	if key := p.resolveExactly(name); key != "" {
		return key
	}
	for _, suffix := range []string{"-mr", "-cf"} {
		if stem, ok := strings.CutSuffix(name, suffix); ok {
			return p.resolveExactly(stem)
		}
	}
	return ""
}

func (p WorkspaceProject) resolveExactly(name string) string {
	if name == "" || !p.hasVariants() {
		return ""
	}
	var byVersion []string
	for _, v := range p.Manifest.Variants {
		if v.Key() == name || v.Tail == name {
			return v.Key()
		}
		if v.MCVersion == name {
			byVersion = append(byVersion, v.Key())
		}
	}
	if len(byVersion) == 1 {
		return byVersion[0]
	}
	return ""
}

// performanceBase is the base project the manifest's `role` names, if any, and its mappings.
func (m Manifest) performanceBase() (pack string, mappings []baseMapping) {
	var role struct {
		PerformanceBase struct {
			Pack     string        `json:"pack"`
			Mappings []baseMapping `json:"mappings"`
		} `json:"performance_base"`
	}
	// `role` is a string for projects that consume no base.
	if json.Unmarshal(m.Role, &role) != nil {
		return "", nil
	}
	return role.PerformanceBase.Pack, role.PerformanceBase.Mappings
}

type baseMapping struct {
	Source string `json:"source"`
	Target string `json:"target"`
}

// Projects finds the repository's projects, sorted by id: `<category>/<name>` and
// `<category>/.bases/<name>` directories with a manifest.json. A manifest that does not parse
// fails the walk, since skipping it would hide a broken project.
func Projects() ([]WorkspaceProject, error) {
	var found []WorkspaceProject
	for _, category := range projectCategories {
		for _, folder := range []string{category, category + "/" + basesFolder} {
			entries, err := os.ReadDir(folder)
			if errors.Is(err, fs.ErrNotExist) {
				continue
			}
			if err != nil {
				return nil, err
			}
			for _, entry := range entries {
				directory := folder + "/" + entry.Name()
				data, err := os.ReadFile(directory + "/manifest.json")
				if errors.Is(err, fs.ErrNotExist) || !entry.IsDir() {
					continue
				}
				if err != nil {
					return nil, err
				}
				manifest, err := parseManifest(directory, data)
				if err != nil {
					return nil, err
				}
				found = append(found, WorkspaceProject{Directory: directory, Manifest: manifest})
			}
		}
	}
	sort.SliceStable(found, func(i, j int) bool { return found[i].Manifest.ID < found[j].Manifest.ID })
	return found, nil
}

func parseManifest(directory string, data []byte) (Manifest, error) {
	var manifest Manifest
	if err := json.Unmarshal(data, &manifest); err != nil {
		return Manifest{}, fmt.Errorf("%s/manifest.json: %w", directory, err)
	}
	return manifest, nil
}

// Change is a project that a range of commits touches.
type Change struct {
	Project WorkspaceProject
	// Edited: a file of the project itself changed. FromBase: a base it is built from changed.
	Edited, FromBase bool
	all              bool
	variants         map[string]bool
}

// Reasons names why the project is in the plan, sorted.
func (c *Change) Reasons() []string {
	var reasons []string
	if c.FromBase {
		reasons = append(reasons, "base")
	}
	if c.Edited {
		reasons = append(reasons, "changed")
	}
	return reasons
}

// Variants lists the variants to rebuild, sorted, as `publish list` names them.
func (c *Change) Variants() []string {
	names := []string{}
	for _, key := range c.Project.keys() {
		if c.all || c.variants[key] {
			names = append(names, key)
		}
	}
	slices.Sort(names)
	return slices.Compact(names)
}

// touch marks one variant, or all of them when variant is "".
func (c *Change) touch(variant string) {
	if variant == "" {
		c.all = true
		return
	}
	c.variants[variant] = true
}

// Changes is what differs between two revisions: the files, and the projects they touch, sorted
// by directory. A file in a variant's directory touches that variant, and any other file of the
// project touches them all. A base's change also touches the variants its consumers map from it.
func Changes(base, head string) (paths []string, changes []*Change, err error) {
	projects, err := Projects()
	if err != nil {
		return nil, nil, err
	}
	out, err := Output("git", "diff", "--name-only", "--no-renames", "-z", base, head, "--")
	if err != nil {
		return nil, nil, err
	}
	paths = strings.FieldsFunc(out, func(r rune) bool { return r == 0 })

	touched := map[string]*Change{}
	change := func(p WorkspaceProject) *Change {
		if touched[p.Directory] == nil {
			touched[p.Directory] = &Change{Project: p, variants: map[string]bool{}}
		}
		return touched[p.Directory]
	}
	for _, file := range paths {
		for _, p := range projects {
			rest, inside := strings.CutPrefix(file, p.Directory+"/")
			if !inside {
				continue
			}
			c := change(p)
			c.Edited = true
			variant, _, nested := strings.Cut(rest, "/")
			if !nested || !slices.Contains(p.keys(), variant) || !isDir(path.Join(p.Directory, variant)) {
				variant = ""
			}
			c.touch(variant)
			break
		}
	}

	byID := map[string]WorkspaceProject{}
	for _, p := range projects {
		byID[p.Manifest.ID] = p
	}
	for _, consumer := range projects {
		id, mappings := consumer.Manifest.performanceBase()
		source, known := byID[id]
		if !known || touched[source.Directory] == nil {
			continue
		}
		changed := touched[source.Directory]
		for _, m := range mappings {
			target := consumer.resolve(m.Target)
			if target != "" && (changed.all || changed.variants[source.resolve(m.Source)]) {
				c := change(consumer)
				c.FromBase = true
				c.touch(target)
			}
		}
	}

	for _, c := range touched {
		changes = append(changes, c)
	}
	sort.Slice(changes, func(i, j int) bool { return changes[i].Project.Directory < changes[j].Project.Directory })
	return paths, changes, nil
}

// Bump is a project whose version differs between two revisions; From is "" for a new project.
type Bump struct{ From, To string }

// VersionBump compares the project's version at two revisions; nil when it did not change.
func VersionBump(p WorkspaceProject, base, head string) (*Bump, error) {
	from, existed, err := versionAt(base, p.Directory)
	if err != nil {
		return nil, err
	}
	to, exists, err := versionAt(head, p.Directory)
	if err != nil {
		return nil, err
	}
	if !exists {
		to = p.Manifest.Version
	}
	if existed && from == to {
		return nil, nil
	}
	return &Bump{From: from, To: to}, nil
}

// versionAt reads the project's version as of a revision, and whether the project existed there.
// It reads nothing else of the manifest, which may be in an older pack format.
func versionAt(rev, directory string) (version string, exists bool, err error) {
	file := directory + "/manifest.json"
	listed, err := GitOutput("ls-tree", "--name-only", "--full-tree", rev, "--", file)
	if err != nil || listed == "" {
		return "", false, err
	}
	data, err := Output("git", "show", rev+":"+file)
	if err != nil {
		return "", false, err
	}
	var manifest struct {
		Version string `json:"version"`
	}
	if err := json.Unmarshal([]byte(data), &manifest); err != nil {
		return "", false, fmt.Errorf("%s:%s: %w", rev, file, err)
	}
	return manifest.Version, true, nil
}

// UnlistedDirs names the project's directories that hold a pack but that no variant names, so
// nothing builds or publishes them.
func UnlistedDirs(p WorkspaceProject) ([]string, error) {
	entries, err := os.ReadDir(p.Directory)
	if err != nil {
		return nil, err
	}
	var unlisted []string
	for _, entry := range entries {
		dir := filepath.Join(p.Directory, entry.Name())
		holdsPack := entry.IsDir() && slices.ContainsFunc([]string{"mpm.lock", "pw.lock", "pack.json"}, func(name string) bool {
			return IsFile(filepath.Join(dir, name))
		})
		if holdsPack && !slices.Contains(p.keys(), entry.Name()) {
			unlisted = append(unlisted, entry.Name())
		}
	}
	return unlisted, nil
}

func isDir(name string) bool {
	info, err := os.Stat(name)
	return err == nil && info.IsDir()
}
