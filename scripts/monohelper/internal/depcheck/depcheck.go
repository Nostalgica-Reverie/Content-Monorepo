// Package depcheck checks a modpack's mods against each other without starting the game: every
// required dependency present on each side in a version it accepts, nothing it declares
// incompatible, and no mod id twice. It reads the metadata the loader reads, fabric.mod.json or
// (neoforge.)mods.toml with their nested jars, so a failure names the mods involved. Where it
// can't tell (a version it can't parse), it lets the game decide.
package depcheck

import (
	"encoding/json"
	"fmt"
	"maps"
	"slices"
	"sort"
	"strings"
)

// Loader is how a pack loads mods.
type Loader struct {
	Name          string // fabric, forge or neoforge
	Minecraft     string
	LoaderVersion string
}

// MetadataFile is where the loader reads a jar's mod metadata; "" when the check can't run.
func (l Loader) MetadataFile() string {
	switch l.Name {
	case "fabric":
		return "fabric.mod.json"
	case "forge":
		if atLeast(l.Minecraft, "1.13") {
			return "META-INF/mods.toml"
		}
	case "neoforge":
		// NeoForge 20.5 renamed the file; 1.20.1's NeoForge is still Forge underneath.
		if atLeast(l.Minecraft, "1.20.5") {
			return "META-INF/neoforge.mods.toml"
		}
		return "META-INF/mods.toml"
	}
	return ""
}

func atLeast(mc, floor string) bool {
	v, err := parseSemver(mc, false)
	if err != nil {
		return true
	}
	f, _ := parseSemver(floor, false)
	return compareSemver(v, f) >= 0
}

// Kind is what a dependency asks of the other mod.
type Kind int

const (
	Required Kind = iota // must be present, in range
	Optional             // in range if present (Forge and NeoForge enforce this)
	Breaks               // must not be present in range
)

type Dep struct {
	ID    string
	Kind  Kind
	Want  versionRange
	Sides string // both, client or server
}

// Mod is one mod a jar declares, top-level or nested inside another jar.
type Mod struct {
	ID, Version string
	Provides    []string
	Jar         string // mods/a.jar, or mods/a.jar > META-INF/jars/b.jar when nested
	Nested      bool
	Sides       string // both, client, server, or none for a nested jar its parent never loads
	Deps        []Dep
	// fabric holds fabric.mod.json's depends and breaks until the pack's overrides apply.
	fabric map[string]map[string]json.RawMessage
}

func (m Mod) loadsOn(side string) bool { return m.Sides == "both" || m.Sides == side }

// Problem is one thing the loader would refuse on one side.
type Problem struct {
	Side    string `json:"side"`
	Mod     string `json:"mod"`
	Jar     string `json:"jar"`
	Message string `json:"message"`
}

func (p Problem) String() string { return p.Side + ": " + p.Message }

// Check checks the mods one side loads. overrides is the pack's
// config/fabric_loader_dependencies.json, or nil.
func Check(loader Loader, side string, mods []Mod, overrides []byte) ([]Problem, error) {
	var loaded []Mod
	for _, m := range mods {
		if m.loadsOn(side) {
			loaded = append(loaded, m)
		}
	}
	loaded = append(loaded, builtins(loader)...)
	if loader.Name == "fabric" {
		var err error
		if loaded, err = applyFabricOverrides(loaded, overrides); err != nil {
			return nil, err
		}
		loaded = pickNestedAlternatives(loader, side, loaded)
	}
	providers := providerMap(loaded)
	jars := map[string][]string{}
	for _, m := range loaded {
		if !m.Nested && m.Jar != "" && !slices.Contains(jars[m.ID], m.Jar) {
			jars[m.ID] = append(jars[m.ID], m.Jar)
		}
	}

	var problems []Problem
	for id, list := range jars {
		if len(list) > 1 {
			sort.Strings(list)
			problems = append(problems, Problem{Side: side, Mod: id, Jar: list[0],
				Message: fmt.Sprintf("mod id %s comes from %d jars: %s", id, len(list), strings.Join(list, ", "))})
		}
	}
	for _, m := range loaded {
		problems = append(problems, depProblems(loader, side, m, providers)...)
	}
	sort.Slice(problems, func(i, j int) bool { return problems[i].Message < problems[j].Message })
	return problems, nil
}

// pickNestedAlternatives drops the nested copies of a mod Fabric would not load. A jar may bundle
// one copy per Minecraft version under the same id (macos-input-fixes does); Fabric's resolver
// loads a copy whose dependencies hold, so only when none of them does is every copy kept.
func pickNestedAlternatives(loader Loader, side string, loaded []Mod) []Mod {
	copies := map[string]int{}
	for _, m := range loaded {
		if m.Nested {
			copies[m.ID]++
		}
	}
	providers := providerMap(loaded)
	clean := map[string]bool{}
	for _, m := range loaded {
		if m.Nested && copies[m.ID] > 1 && len(depProblems(loader, side, m, providers)) == 0 {
			clean[m.ID] = true
		}
	}
	var kept []Mod
	for _, m := range loaded {
		if m.Nested && clean[m.ID] && len(depProblems(loader, side, m, providers)) > 0 {
			continue
		}
		kept = append(kept, m)
	}
	return kept
}

func providerMap(loaded []Mod) map[string][]candidate {
	providers := map[string][]candidate{}
	for _, m := range loaded {
		providers[m.ID] = append(providers[m.ID], candidate{m.ID, m.Version})
		for _, id := range m.Provides {
			providers[id] = append(providers[id], candidate{m.ID, m.Version})
		}
	}
	return providers
}

// depProblems checks one mod's dependencies against what the side loads.
func depProblems(loader Loader, side string, m Mod, providers map[string][]candidate) []Problem {
	var problems []Problem
	for _, d := range m.Deps {
		if d.Sides != "both" && d.Sides != side {
			continue
		}
		var have []string
		matched, mismatched := false, false
		for _, c := range providers[d.ID] {
			ok, known := d.Want.match(c.version)
			if alt, listed := supportMatrix[loader.Name][loader.Minecraft][d.ID]; !ok && listed {
				if altOK, _ := d.Want.match(alt); altOK {
					ok = true
				}
			}
			have = append(have, describe(d.ID, c))
			switch {
			case ok:
				matched = true
			case known:
				mismatched = true
			}
		}
		present := len(providers[d.ID]) > 0
		who := m.ID
		if m.Jar != "" {
			who = fmt.Sprintf("%s (%s)", m.ID, m.Jar)
		}
		var message string
		switch d.Kind {
		case Required:
			if !present {
				message = fmt.Sprintf("%s requires %s %s, which the %s doesn't have", who, d.ID, d.Want, side)
			} else if !matched && mismatched {
				message = fmt.Sprintf("%s requires %s %s, but the %s has %s", who, d.ID, d.Want, side, strings.Join(have, ", "))
			}
		case Optional:
			if present && !matched && mismatched {
				message = fmt.Sprintf("%s only works with %s %s, but the %s has %s", who, d.ID, d.Want, side, strings.Join(have, ", "))
			}
		case Breaks:
			if matched {
				message = fmt.Sprintf("%s is incompatible with %s %s, but the %s has %s", who, d.ID, d.Want, side, strings.Join(have, ", "))
			}
		}
		if message != "" {
			problems = append(problems, Problem{Side: side, Mod: m.ID, Jar: m.Jar, Message: message})
		}
	}
	return problems
}

// supportMatrix mirrors (Neo)Forge's VersionSupportMatrix, by loader, Minecraft version and
// dependency id: a dependency whose range misses the real version still passes when it contains
// the version listed here. 1.21.1 accepts mods made for 1.21, for example.
var supportMatrix = map[string]map[string]map[string]string{
	"neoforge": {
		"1.21.1": {"minecraft": "1.21", "neoforge": "21.0.166"},
		"1.21.8": {"minecraft": "1.21.7", "neoforge": "21.7.26-beta"},
	},
	"forge": {
		"1.19.2": {"minecraft": "1.19.1", "forge": "42.0.9"},
		"1.20.1": {"forge": "47.1.79"},
		"1.21.1": {"minecraft": "1.21", "forge": "51.0.33"},
	},
}

// candidate is a mod that answers to an id: as itself, or by providing it.
type candidate struct{ mod, version string }

func describe(id string, c candidate) string {
	name := id
	if c.mod != id {
		name = fmt.Sprintf("%s (from %s)", id, c.mod)
	}
	if c.version == "" {
		return name
	}
	return name + " " + c.version
}

// builtins are the mods the loader itself provides.
func builtins(l Loader) []Mod {
	mod := func(id, version string) Mod { return Mod{ID: id, Version: version, Sides: "both"} }
	loaderVersion := strings.TrimPrefix(l.LoaderVersion, l.Minecraft+"-")
	mods := []Mod{mod("minecraft", l.Minecraft)}
	switch l.Name {
	case "fabric":
		mods = append(mods, mod("fabricloader", loaderVersion), mod("java", ""))
		if atLeast(loaderVersion, "0.15") {
			// Loader 0.15 ships MixinExtras.
			mods = append(mods, mod("mixinextras", ""))
		}
	case "forge":
		mods = append(mods, mod("forge", loaderVersion))
	case "neoforge":
		mods = append(mods, mod("neoforge", loaderVersion))
		if !atLeast(l.Minecraft, "1.20.2") {
			// 1.20.1's NeoForge still answers to forge, at its own version.
			mods = append(mods, mod("forge", loaderVersion))
		}
	}
	return mods
}

// applyFabricOverrides edits depends and breaks as Fabric Loader's
// config/fabric_loader_dependencies.json does, then parses them.
func applyFabricOverrides(mods []Mod, data []byte) ([]Mod, error) {
	var file struct {
		Version   int                                              `json:"version"`
		Overrides map[string]map[string]map[string]json.RawMessage `json:"overrides"`
	}
	if len(data) > 0 {
		if err := json.Unmarshal(data, &file); err != nil {
			return nil, fmt.Errorf("config/fabric_loader_dependencies.json: %w", err)
		}
		if file.Version != 1 {
			return nil, fmt.Errorf("config/fabric_loader_dependencies.json: version %d, want 1", file.Version)
		}
	}
	out := make([]Mod, len(mods))
	for i, m := range mods {
		raw := map[string]map[string]json.RawMessage{}
		for kind, deps := range m.fabric {
			raw[kind] = maps.Clone(deps)
		}
		if o := file.Overrides[m.ID]; o != nil {
			for _, kind := range []string{"depends", "breaks"} {
				if replace, ok := o[kind]; ok {
					raw[kind] = maps.Clone(replace)
				}
				if add := o["+"+kind]; add != nil {
					if raw[kind] == nil {
						raw[kind] = map[string]json.RawMessage{}
					}
					for id, v := range add {
						raw[kind][id] = v
					}
				}
				for id := range o["-"+kind] {
					delete(raw[kind], id)
				}
			}
		}
		m.Deps = slices.Clone(m.Deps)
		for _, kind := range []string{"depends", "breaks"} {
			ids := make([]string, 0, len(raw[kind]))
			for id := range raw[kind] {
				ids = append(ids, id)
			}
			sort.Strings(ids)
			for _, id := range ids {
				want, err := parseFabricRange(raw[kind][id])
				if err != nil {
					want = anyVersion{}
				}
				k := Required
				if kind == "breaks" {
					k = Breaks
				}
				m.Deps = append(m.Deps, Dep{ID: id, Kind: k, Want: want, Sides: "both"})
			}
		}
		out[i] = m
	}
	return out, nil
}
