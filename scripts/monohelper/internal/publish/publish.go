// Package publish publishes every planned modpack, resource pack, datapack and mod variant, one at a time.
//
// Needs the repository secrets MR (Modrinth) and CF (CurseForge). Entries are published
// sequentially, spaced apart, so publish timestamps keep display order. What publishes is every
// project changed since the commit the last successful publish finished on (ci.PublishTag) whose
// version was bumped, never a base under `.bases`.
package publish

import (
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"time"

	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/ci"
)

const (
	spacing      = 3 * time.Second
	releaseNotes = "release-notes.md"
)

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
	base := ci.Base(ci.PublishTag, 1)
	fmt.Printf("planning %s..HEAD\n", base)
	dirs, err := plan(base, "HEAD")
	if err != nil {
		return 1, err
	}
	// Every variant of a bumped project ships under its one new version.
	targets, err := ci.ListTargets(pw, dirs)
	failed := err != nil
	if failed {
		fmt.Fprintf(os.Stderr, "not publishing every project: %v\n", err)
	}

	gradle := map[string]error{}
	for order, t := range targets {
		label := fmt.Sprintf("%s (%s)", t.Manifest, t.Variant)
		if order > 0 {
			time.Sleep(spacing)
		}
		if err := publishTarget(pw, t, gradle); err != nil {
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

// plan names the projects to publish, sorted: those edited in base..head whose version was
// bumped. A base never publishes itself, and a pack whose base changed waits for sync's commit.
func plan(base, head string) ([]string, error) {
	_, changes, err := ci.Changes(base, head)
	if err != nil {
		return nil, err
	}
	var dirs []string
	for _, c := range changes {
		if !c.Edited {
			continue
		}
		directory := c.Project.Directory
		if c.Project.IsBase() {
			fmt.Printf("not publishing %s: base project\n", directory)
			continue
		}
		bump, err := ci.VersionBump(c.Project, base, head)
		if err != nil {
			return nil, err
		}
		switch {
		case bump == nil:
			fmt.Printf("not publishing %s: no version bump\n", directory)
		default:
			fmt.Printf("publishing %s %s -> %s\n", directory, bump.From, bump.To)
			dirs = append(dirs, directory)
		}
	}
	return dirs, nil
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

// buildMod builds every jar of a mod, which `publish build` then picks from.
func buildMod(dir string) error {
	cmd := exec.Command("./gradlew", "build")
	cmd.Dir, cmd.Stdout, cmd.Stderr = dir, os.Stdout, os.Stderr
	if err := cmd.Run(); err != nil {
		return fmt.Errorf("gradlew build in %s: %w", dir, err)
	}
	return nil
}

// publishTarget publishes one target. gradle holds the result of each mod's build, which all its
// variants share.
func publishTarget(pw string, t ci.Target, gradle map[string]error) error {
	dir := filepath.Dir(t.Manifest)
	manifest, err := ci.ReadManifest(dir)
	if err != nil {
		return err
	}
	if manifest.IsMod() {
		if _, built := gradle[dir]; !built {
			gradle[dir] = buildMod(dir)
		}
		if err := gradle[dir]; err != nil {
			return err
		}
	}
	notes := filepath.Join(dir, "changelog.md")
	if manifest.IsModpack() {
		notes = releaseNotes
		if err := ci.Run(pw, "validate", t.Manifest); err != nil {
			return err
		}
		if err := ci.MinifyJSON(pw, dir); err != nil {
			return err
		}
		ci.Fetch(pw, t)
		if err := ci.Run(pw, "changelog", "generate", t.Manifest, notes); err != nil {
			return err
		}
	}
	for _, args := range [][]string{
		t.Args("publish", "build"),
		t.Args("publish", "upload", "--live", "--changelog-file", notes),
		t.Args("publish", "verify"),
	} {
		if err := ci.Run(pw, args...); err != nil {
			return err
		}
	}
	return nil
}
