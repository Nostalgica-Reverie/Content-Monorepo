package boottest

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"runtime"
	"strings"
)

const osName = "linux"

// arch is the architecture name Mojang's rules use.
var arch = map[string]string{"amd64": "x86_64", "arm64": "arm64", "386": "x86"}[runtime.GOARCH]

// Rule is one entry of a Mojang/Fabric `rules` list.
type Rule struct {
	Action   string          `json:"action"`
	OS       map[string]any  `json:"os"`
	Features map[string]bool `json:"features"`
}

// allowed applies rules the way the launcher does: the last matching rule wins, default deny.
func allowed(rules []Rule, features map[string]bool) bool {
	if len(rules) == 0 {
		return true
	}
	result := false
	for _, rule := range rules {
		if field(rule.OS, "name", osName) == osName && field(rule.OS, "arch", arch) == arch && featuresMatch(rule.Features, features) {
			result = rule.Action == "allow"
		}
	}
	return result
}

func field(m map[string]any, key, fallback string) any {
	if v, ok := m[key]; ok {
		return v
	}
	return fallback
}

func featuresMatch(want, have map[string]bool) bool {
	for k, v := range want {
		if have[k] != v {
			return false
		}
	}
	return true
}

func mavenPath(name string) (string, error) {
	parts := strings.Split(name, ":")
	if len(parts) < 3 {
		return "", fmt.Errorf("malformed library name %q", name)
	}
	group, artifact, version := parts[0], parts[1], parts[2]
	suffix := ""
	if len(parts) > 3 {
		suffix = "-" + parts[3]
	}
	return fmt.Sprintf("%s/%s/%s/%s-%s%s.jar", strings.ReplaceAll(group, ".", "/"), artifact, version, artifact, version, suffix), nil
}

// Profile is the subset of a vanilla version JSON or Fabric loader profile the test uses.
type Profile struct {
	ID         string    `json:"id"`
	MainClass  string    `json:"mainClass"`
	Libraries  []Library `json:"libraries"`
	Arguments  Arguments `json:"arguments"`
	AssetIndex struct {
		ID   string `json:"id"`
		URL  string `json:"url"`
		SHA1 string `json:"sha1"`
	} `json:"assetIndex"`
	Downloads   map[string]Download `json:"downloads"`
	JavaVersion struct {
		MajorVersion int `json:"majorVersion"`
	} `json:"javaVersion"`
}

type Arguments struct {
	Game []Argument `json:"game"`
	JVM  []Argument `json:"jvm"`
}

type Download struct {
	Path string `json:"path"`
	URL  string `json:"url"`
	SHA1 string `json:"sha1"`
}

type Library struct {
	Name      string                     `json:"name"`
	URL       *string                    `json:"url"`
	SHA1      string                     `json:"sha1"`
	Rules     []Rule                     `json:"rules"`
	Downloads map[string]json.RawMessage `json:"downloads"`
}

// Argument is a plain string or a {rules, value} object whose value is a string or a list.
type Argument struct {
	Plain *string
	Rules []Rule
	Value []string
}

func (a *Argument) UnmarshalJSON(data []byte) error {
	var s string
	if json.Unmarshal(data, &s) == nil {
		a.Plain = &s
		return nil
	}
	var obj struct {
		Rules []Rule          `json:"rules"`
		Value json.RawMessage `json:"value"`
	}
	if err := json.Unmarshal(data, &obj); err != nil {
		return err
	}
	a.Rules = obj.Rules
	if json.Unmarshal(obj.Value, &s) == nil {
		a.Value = []string{s}
		return nil
	}
	return json.Unmarshal(obj.Value, &a.Value)
}

// libraries lists the classpath of a loader profile and the version it inherits, child first;
// a library the child also names (same group, artifact and classifier) comes from the child.
func libraries(cache string, profiles []*Profile) ([]Job, error) {
	seen := map[string]bool{}
	var jobs []Job
	for _, profile := range profiles {
		for _, lib := range profile.Libraries {
			if !allowed(lib.Rules, nil) {
				continue
			}
			parts := strings.Split(lib.Name, ":")
			if len(parts) < 3 {
				return nil, fmt.Errorf("malformed library name %q", lib.Name)
			}
			key := strings.Join(append([]string{parts[0], parts[1]}, parts[3:]...), ":")
			if seen[key] {
				continue
			}
			seen[key] = true
			var path, url, sha1 string
			if lib.Downloads != nil {
				raw, ok := lib.Downloads["artifact"]
				if !ok || string(raw) == "null" {
					continue // a pre-1.19 natives-only entry
				}
				var info Download
				if err := json.Unmarshal(raw, &info); err != nil {
					return nil, fmt.Errorf("library %s: %w", lib.Name, err)
				}
				if info == (Download{}) {
					continue
				}
				path, url, sha1 = info.Path, info.URL, info.SHA1
			} else {
				p, err := mavenPath(lib.Name)
				if err != nil {
					return nil, err
				}
				base := mojangLibraries
				if lib.URL != nil {
					base = *lib.URL
				}
				path, url, sha1 = p, strings.TrimRight(base, "/")+"/"+p, lib.SHA1
			}
			jobs = append(jobs, Job{URLs: []string{url}, Dest: filepath.Join(cache, "libraries", path), SHA1: sha1})
		}
	}
	return jobs, nil
}

var placeholder = regexp.MustCompile(`\$\{(\w+)\}`)

// expand applies argument rules and substitutes ${variables}, leaving unknown ones as they are.
func expand(arguments []Argument, features map[string]bool, variables map[string]string) []string {
	var out []string
	for _, arg := range arguments {
		if arg.Plain != nil {
			out = append(out, *arg.Plain)
		} else if allowed(arg.Rules, features) {
			out = append(out, arg.Value...)
		}
	}
	for i, a := range out {
		out[i] = placeholder.ReplaceAllStringFunc(a, func(m string) string {
			if v, ok := variables[m[2:len(m)-1]]; ok {
				return v
			}
			return m
		})
	}
	return out
}

func (t *tester) vanillaVersion(ctx context.Context, mc string) (*Profile, error) {
	var manifest struct {
		Versions []struct {
			ID, URL, SHA1 string
		} `json:"versions"`
	}
	if err := t.dl.GetJSON(ctx, versionManifest, &manifest); err != nil {
		return nil, err
	}
	for _, v := range manifest.Versions {
		if v.ID != mc {
			continue
		}
		dest := filepath.Join(t.cache, "versions", mc, mc+".json")
		if err := t.dl.Fetch(ctx, Job{URLs: []string{v.URL}, Dest: dest, SHA1: v.SHA1}); err != nil {
			return nil, err
		}
		return readProfile(dest)
	}
	return nil, fmt.Errorf("Minecraft %s is not in Mojang's version manifest", mc)
}

func readProfile(path string) (*Profile, error) {
	data, err := os.ReadFile(path)
	if err != nil {
		return nil, err
	}
	var p Profile
	if err := json.Unmarshal(data, &p); err != nil {
		return nil, fmt.Errorf("%s: %w", filepath.Base(path), err)
	}
	return &p, nil
}
