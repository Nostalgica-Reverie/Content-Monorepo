// Package publish publishes every planned pack/mod variant, one at a time.
//
// Needs the repository secrets MR (Modrinth) and CF (CurseForge). Entries are published
// sequentially, spaced apart, so publish timestamps keep display order.
package publish

import (
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"time"

	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/ci"
)

const (
	spacing      = 3 * time.Second
	releaseNotes = "release-notes.md"
)

type entry struct {
	Manifest string `json:"manifest"`
	Variant  string `json:"variant"`
}

func Main(args []string) (int, error) {
	if len(args) > 0 {
		return 2, ci.UsageError{Msg: "publish takes no arguments"}
	}
	if err := configureEnv(); err != nil {
		return 1, err
	}
	pw := ci.PackwandBin()
	if err := ci.Run(pw, "batch", "refresh"); err != nil {
		return 1, err
	}
	out, err := ci.Output(pw, "publish", "plan", "--no-validate")
	if err != nil {
		return 1, err
	}
	var plan []entry
	if err := json.Unmarshal([]byte(out), &plan); err != nil {
		return 1, fmt.Errorf("parsing `publish plan` output: %w", err)
	}

	failed := false
	for order, e := range plan {
		label := e.Manifest
		if e.Variant != "" {
			label = fmt.Sprintf("%s (%s)", e.Manifest, e.Variant)
		}
		if order > 0 {
			time.Sleep(spacing)
		}
		if err := publishEntry(pw, e); err != nil {
			fmt.Fprintf(os.Stderr, "publish failed for %s: %v\n", label, err)
			failed = true
		} else {
			fmt.Printf("published %s\n", label)
		}
	}
	if failed {
		return 1, nil
	}
	return 0, nil
}

func configureEnv() error {
	sha, err := ci.GitOutput("rev-parse", "HEAD")
	if err != nil {
		return err
	}
	os.Setenv("GITHUB_SHA", sha)
	mr, err := ci.RequireEnv("MR", "the MR secret is required")
	if err != nil {
		return err
	}
	os.Setenv("MODRINTH_TOKEN", mr)
	// CF is an upload token, not an API key; leave CURSEFORGE_API_KEY unset so Packwand
	// reads with its built-in key, or every CurseForge lookup gets a bare 403.
	cf, err := ci.RequireEnv("CF", "the CF secret is required")
	if err != nil {
		return err
	}
	os.Setenv("CURSEFORGE_TOKEN", cf)
	return nil
}

func publishEntry(pw string, e entry) error {
	target := []string{e.Manifest}
	if e.Variant != "" {
		target = append(target, e.Variant)
	}
	dir := filepath.Dir(e.Manifest)
	steps := [][]string{
		{"preflight", dir},
		{"json", "minify", dir},
		{"changelog", "generate", e.Manifest, releaseNotes},
		append([]string{"publish", "build"}, target...),
		append([]string{"publish", "upload", "--live", "--changelog-file", releaseNotes}, target...),
		append([]string{"publish", "verify"}, target...),
	}
	for _, args := range steps {
		if err := ci.Run(pw, args...); err != nil {
			return err
		}
	}
	return nil
}
