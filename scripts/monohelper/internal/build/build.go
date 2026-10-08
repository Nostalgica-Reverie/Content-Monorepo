// Package build holds the validation and build steps of the `build` workflow.
//
//	monohelper build lint       syntax-lint changed files
//	monohelper build validate   preflight the pack manifests touched by HEAD
//	monohelper build build      minify JSON and build the packs touched by HEAD
package build

import (
	"bytes"
	"encoding/json"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"sort"
	"strings"

	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/ci"
)

func Main(args []string) (int, error) {
	if len(args) != 1 {
		return 2, ci.UsageError{Msg: "usage: monohelper build {lint,validate,build}"}
	}
	switch args[0] {
	case "lint":
		return lint()
	case "validate":
		return validate()
	case "build":
		return build()
	}
	return 2, ci.UsageError{Msg: fmt.Sprintf("build: invalid choice: %q (choose from lint, validate, build)", args[0])}
}

// changedPacks lists pack directories touched by the HEAD commit that have a manifest.
func changedPacks() []string {
	files, err := ci.GitOutput("diff-tree", "--no-commit-id", "--name-only", "-r", "HEAD")
	if err != nil {
		return nil
	}
	set := map[string]bool{}
	for _, f := range strings.Split(files, "\n") {
		if m := ci.PackDir.FindStringSubmatch(f); m != nil && ci.IsFile(filepath.Join(m[1], "manifest.json")) {
			set[m[1]] = true
		}
	}
	packs := make([]string, 0, len(set))
	for p := range set {
		packs = append(packs, p)
	}
	sort.Strings(packs)
	return packs
}

func lint() (int, error) {
	if err := ci.Run(ci.PackwandBin(), "lint"); err != nil {
		return 1, err
	}
	return 0, nil
}

func validate() (int, error) {
	packs := changedPacks()
	if len(packs) == 0 {
		fmt.Println("no pack manifests to validate.")
		return 0, nil
	}
	// Preflight every pack so one failure doesn't hide the others.
	ok := true
	for _, pack := range packs {
		ok = ci.Succeeds(ci.PackwandBin(), "preflight", pack) && ok
	}
	if !ok {
		return 1, nil
	}
	return 0, nil
}

type target struct {
	Manifest string `json:"manifest"`
	Variant  string `json:"variant"`
}

func build() (int, error) {
	sha, err := ci.GitOutput("rev-parse", "HEAD")
	if err != nil {
		return 1, err
	}
	os.Setenv("GITHUB_SHA", sha)
	packs := changedPacks()
	if len(packs) == 0 {
		fmt.Println("no pack manifests to build.")
		// An empty list tells boot-test there is nothing to test; a missing file means build never ran.
		return 0, os.WriteFile(ci.BuildTargets, []byte("[]\n"), 0o644)
	}
	pw := ci.PackwandBin()
	// Only the packs being built need minifying, as in publish.
	if err := ci.Run(pw, append([]string{"json", "minify"}, packs...)...); err != nil {
		return 1, err
	}
	manifests := make([]string, len(packs))
	for i, pack := range packs {
		manifests[i] = pack + "/manifest.json"
	}
	// `packwand build` only exports -mr/-cf subdirs; `publish build` is what publish ships
	// and also handles plain version subdirs.
	out, err := ci.Output(pw, append([]string{"publish", "list"}, manifests...)...)
	if err != nil {
		return 1, err
	}
	var targets []target
	if err := json.Unmarshal([]byte(out), &targets); err != nil {
		return 1, fmt.Errorf("parsing `publish list` output: %w", err)
	}
	// Build every target so one failure doesn't hide the others.
	built := []json.RawMessage{}
	for _, t := range targets {
		if resolved, ok := buildTarget(pw, t); ok {
			built = append(built, resolved)
		}
	}
	// Raw messages keep each target's key order from `publish build`.
	var data bytes.Buffer
	enc := json.NewEncoder(&data)
	enc.SetEscapeHTML(false)
	enc.SetIndent("", "  ")
	if err := enc.Encode(built); err != nil {
		return 1, err
	}
	if err := os.WriteFile(ci.BuildTargets, data.Bytes(), 0o644); err != nil {
		return 1, err
	}
	if len(built) != len(targets) {
		return 1, nil
	}
	return 0, nil
}

// buildTarget runs `publish build` for one target and returns its resolved target (with artifact paths).
func buildTarget(pw string, t target) (json.RawMessage, bool) {
	args := []string{"publish", "build", t.Manifest}
	if t.Variant != "" {
		args = append(args, t.Variant)
	}
	var stdout bytes.Buffer
	cmd := exec.Command(pw, args...)
	cmd.Stdout, cmd.Stderr = &stdout, os.Stderr
	err := cmd.Run()
	os.Stdout.Write(stdout.Bytes())
	if err != nil {
		return nil, false
	}
	if !json.Valid(stdout.Bytes()) {
		// Built fine; later steps just won't see it.
		fmt.Fprintf(os.Stderr, "could not parse `publish build` output for %s\n", t.Manifest)
		return json.RawMessage("{}"), true
	}
	return json.RawMessage(bytes.TrimSpace(stdout.Bytes())), true
}
