// Package build holds the validation and build steps of the `build` workflow. What to lint,
// validate and build is decided by the workspace's ci-plan script on Packwand's packluau
// (.packwandcs/luau/ci-plan.luau, which runs `@pw/ci`); Go runs what it decides.
//
//	monohelper build lint       syntax-lint the files the push changed
//	monohelper build validate   validate the manifests of the projects the push changed
//	monohelper build build      minify JSON and build the variants the push changed
package build

import (
	"bytes"
	"encoding/json"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"slices"

	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/ci"
)

// lintBatch keeps one `packwand lint` command line well under the system's argument limit.
const lintBatch = 500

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

// plan is the build workflow's plan: base..HEAD, where base is the commit the last successful
// build finished on (ci.BuildTag), or HEAD's first parent.
func plan(pw string) (ci.Plan, error) {
	base := ci.Base(ci.BuildTag, 1)
	fmt.Printf("planning %s..HEAD\n", base)
	return ci.LoadPlan(pw, base)
}

func lint() (int, error) {
	pw := ci.PackwandBin()
	p, err := plan(pw)
	if err != nil {
		return 1, err
	}
	if len(p.LintFiles) == 0 {
		fmt.Println("no changed files to lint.")
		return 0, nil
	}
	ok := true
	for files := range slices.Chunk(p.LintFiles, lintBatch) {
		ok = ci.Succeeds(pw, append([]string{"lint"}, files...)...) && ok
	}
	if !ok {
		return 1, nil
	}
	return 0, nil
}

func validate() (int, error) {
	pw := ci.PackwandBin()
	p, err := plan(pw)
	if err != nil {
		return 1, err
	}
	if len(p.Projects) == 0 {
		fmt.Println("no pack manifests to validate.")
		return 0, nil
	}
	// `validate` checks the whole workspace (a base and its consumers together) and reports the
	// projects named.
	manifests := make([]string, len(p.Projects))
	for i, dir := range p.Directories() {
		manifests[i] = filepath.Join(dir, "manifest.json")
	}
	if !ci.Succeeds(pw, append([]string{"validate"}, manifests...)...) {
		return 1, nil
	}
	return 0, nil
}

func build() (int, error) {
	sha, err := ci.GitOutput("rev-parse", "HEAD")
	if err != nil {
		return 1, err
	}
	os.Setenv("GITHUB_SHA", sha)
	pw := ci.PackwandBin()
	p, err := plan(pw)
	if err != nil {
		return 1, err
	}
	// `publish build` is what publish ships; `publish list` names every variant it builds, and
	// the plan picks the ones the push changed.
	listed, err := ci.ListTargets(pw, p.Directories())
	if err != nil {
		return 1, err
	}
	targets := p.Keep(listed)
	if len(targets) == 0 {
		fmt.Println("no pack variants to build.")
		// An empty list tells boot-test there is nothing to test; a missing file means build never ran.
		return 0, os.WriteFile(ci.BuildTargets, []byte("[]\n"), 0o644)
	}
	// Only the packs being built need minifying, as in publish.
	var packs []string
	for _, t := range targets {
		if dir := filepath.Dir(t.Manifest); !slices.Contains(packs, dir) {
			packs = append(packs, dir)
		}
	}
	if err := ci.Run(pw, append([]string{"json", "minify"}, packs...)...); err != nil {
		return 1, err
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
func buildTarget(pw string, t ci.Target) (json.RawMessage, bool) {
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
