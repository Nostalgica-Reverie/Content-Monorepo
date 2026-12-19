package depcheck

import (
	"archive/zip"
	"bytes"
	"encoding/json"
	"fmt"
	"io"
	"strings"
)

// maxNested caps a nested jar read into memory.
const maxNested = 256 << 20

// ReadJar lists the mods a jar declares for loader, nested jars included. A jar without the
// loader's metadata is a library and declares none. Metadata it can't read comes back as a
// warning, and the jar's mods go unchecked.
func ReadJar(loader Loader, name string, r io.ReaderAt, size int64) (mods []Mod, warnings []string) {
	file := loader.MetadataFile()
	if file == "" {
		return nil, nil
	}
	read(loader, file, name, r, size, false, "both", &mods, &warnings)
	return mods, warnings
}

func read(loader Loader, file, name string, r io.ReaderAt, size int64, nested bool, parentSides string, mods *[]Mod, warnings *[]string) {
	zr, err := zip.NewReader(r, size)
	if err != nil {
		*warnings = append(*warnings, fmt.Sprintf("%s: not a readable jar: %v", name, err))
		return
	}
	data, found, err := member(zr, file)
	if err != nil {
		*warnings = append(*warnings, fmt.Sprintf("%s: %s: %v", name, file, err))
		return
	}
	var declared []Mod
	var children []string
	switch {
	case loader.Name == "fabric":
		if !found {
			return // Fabric skips a jar without fabric.mod.json, nested jars and all
		}
		declared, children, err = parseFabricModJSON(data)
	case found:
		manifest, _, _ := member(zr, "META-INF/MANIFEST.MF")
		requiredByDefault := strings.HasSuffix(file, "neoforge.mods.toml")
		declared, err = parseModsToml(data, manifestValue(manifest, "Implementation-Version"), requiredByDefault)
		if err == nil {
			children, err = jarJarPaths(zr)
		}
	default:
		// A library jar, such as Kotlin for Forge's, can still carry mods in its Jar-in-Jar.
		children, err = jarJarPaths(zr)
	}
	if err != nil {
		*warnings = append(*warnings, fmt.Sprintf("%s: %s: %v", name, file, err))
		return
	}
	sides := parentSides
	for _, m := range declared {
		m.Jar, m.Nested = name, nested
		m.Sides = narrow(parentSides, m.Sides)
		sides = m.Sides
		*mods = append(*mods, m)
	}
	for _, child := range children {
		data, found, err := member(zr, child)
		if err != nil || !found {
			// Fabric and NeoForge both refuse a jar whose nested jar is missing; the game will say so.
			continue
		}
		read(loader, file, name+" > "+child, bytes.NewReader(data), int64(len(data)), true, sides, mods, warnings)
	}
}

// narrow is where a mod loads given where the jar holding it loads.
func narrow(parent, own string) string {
	switch {
	case own == "" || own == "both":
		return parent
	case parent == "both" || parent == own:
		return own
	}
	return "none"
}

func member(zr *zip.Reader, name string) ([]byte, bool, error) {
	f, err := zr.Open(name)
	if err != nil {
		return nil, false, nil
	}
	defer f.Close()
	data, err := io.ReadAll(io.LimitReader(f, maxNested+1))
	if err != nil {
		return nil, true, err
	}
	if len(data) > maxNested {
		return nil, true, fmt.Errorf("over %d MiB", maxNested>>20)
	}
	return data, true, nil
}

func manifestValue(manifest []byte, key string) string {
	var value string
	inKey := false
	for _, line := range strings.Split(strings.ReplaceAll(string(manifest), "\r\n", "\n"), "\n") {
		if inKey && strings.HasPrefix(line, " ") {
			value += line[1:]
			continue
		}
		inKey = false
		if k, v, ok := strings.Cut(line, ": "); ok && k == key {
			value, inKey = v, true
		}
	}
	return value
}

func parseFabricModJSON(data []byte) ([]Mod, []string, error) {
	var meta struct {
		ID          string                     `json:"id"`
		Version     string                     `json:"version"`
		Environment string                     `json:"environment"`
		Provides    []string                   `json:"provides"`
		Depends     map[string]json.RawMessage `json:"depends"`
		Breaks      map[string]json.RawMessage `json:"breaks"`
		Jars        []struct {
			File string `json:"file"`
		} `json:"jars"`
	}
	data = bytes.TrimPrefix(data, []byte("\uFEFF"))
	if err := json.Unmarshal(data, &meta); err != nil {
		// Fabric's reader also takes raw newlines and tabs inside strings, which some mods ship.
		if err2 := json.Unmarshal(escapeControls(data), &meta); err2 != nil {
			return nil, nil, err
		}
	}
	if meta.ID == "" {
		return nil, nil, fmt.Errorf("no mod id")
	}
	sides := "both"
	switch meta.Environment {
	case "client", "server":
		sides = meta.Environment
	}
	mod := Mod{ID: meta.ID, Version: meta.Version, Provides: meta.Provides, Sides: sides,
		fabric: map[string]map[string]json.RawMessage{"depends": meta.Depends, "breaks": meta.Breaks}}
	var children []string
	for _, j := range meta.Jars {
		if j.File != "" {
			children = append(children, j.File)
		}
	}
	return []Mod{mod}, children, nil
}

// escapeControls escapes raw control characters inside JSON strings.
func escapeControls(data []byte) []byte {
	var out bytes.Buffer
	inString, escaped := false, false
	for _, c := range data {
		switch {
		case escaped:
			escaped = false
		case inString && c == '\\':
			escaped = true
		case c == '"':
			inString = !inString
		case inString && c < 0x20:
			fmt.Fprintf(&out, `\u%04x`, c)
			continue
		}
		out.WriteByte(c)
	}
	return out.Bytes()
}

// parseModsToml reads [[mods]] and [[dependencies.<id>]]. In neoforge.mods.toml a dependency
// without a type is required; mods.toml says so with mandatory.
func parseModsToml(data []byte, jarVersion string, requiredByDefault bool) ([]Mod, error) {
	doc, err := parseTOML(string(data))
	if err != nil {
		return nil, err
	}
	var mods []Mod
	for _, entry := range tables(doc["mods"]) {
		id, _ := entry["modId"].(string)
		if id == "" {
			continue
		}
		version, _ := entry["version"].(string)
		version = strings.ReplaceAll(version, "${file.jarVersion}", jarVersion)
		if strings.Contains(version, "${") {
			version = ""
		}
		mods = append(mods, Mod{ID: id, Version: version, Sides: "both"})
	}
	deps, _ := doc["dependencies"].(map[string]any)
	for i := range mods {
		for _, entry := range tables(deps[mods[i].ID]) {
			dep, ok := forgeDep(entry, requiredByDefault)
			if ok {
				mods[i].Deps = append(mods[i].Deps, dep)
			}
		}
	}
	return mods, nil
}

// tables reads an array of tables, written either as [[x]] or as x = [{...}].
func tables(v any) []map[string]any {
	switch list := v.(type) {
	case []map[string]any:
		return list
	case []any:
		var out []map[string]any
		for _, item := range list {
			if m, ok := item.(map[string]any); ok {
				out = append(out, m)
			}
		}
		return out
	}
	return nil
}

func forgeDep(entry map[string]any, requiredByDefault bool) (Dep, bool) {
	id, _ := entry["modId"].(string)
	if id == "" {
		return Dep{}, false
	}
	kind := Optional
	if t, ok := entry["type"].(string); ok {
		switch strings.ToLower(t) {
		case "required":
			kind = Required
		case "optional":
			kind = Optional
		case "incompatible":
			kind = Breaks
		default: // discouraged only warns
			return Dep{}, false
		}
	} else if mandatory, ok := entry["mandatory"].(bool); ok {
		if mandatory {
			kind = Required
		}
	} else if requiredByDefault {
		kind = Required
	}
	spec, _ := entry["versionRange"].(string)
	want, err := parseMavenRange(spec)
	if err != nil {
		want = anyVersion{}
	}
	sides := "both"
	if s, ok := entry["side"].(string); ok {
		switch strings.ToLower(s) {
		case "client", "server":
			sides = strings.ToLower(s)
		}
	}
	return Dep{ID: id, Kind: kind, Want: want, Sides: sides}, true
}

// jarJarPaths lists the jars Forge's and NeoForge's Jar-in-Jar nest in this one.
func jarJarPaths(zr *zip.Reader) ([]string, error) {
	data, found, err := member(zr, "META-INF/jarjar/metadata.json")
	if err != nil || !found {
		return nil, err
	}
	var meta struct {
		Jars []struct {
			Path string `json:"path"`
		} `json:"jars"`
	}
	if err := json.Unmarshal(data, &meta); err != nil {
		return nil, fmt.Errorf("META-INF/jarjar/metadata.json: %w", err)
	}
	var paths []string
	for _, j := range meta.Jars {
		if j.Path != "" {
			paths = append(paths, j.Path)
		}
	}
	return paths, nil
}
