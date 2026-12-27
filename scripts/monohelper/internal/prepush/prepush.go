// Package prepush previews what CI will do with a range of commits, for the pre-push hook: what
// `validate` will reject, what publishes, and pack folders nothing builds. It reads the working
// tree, so it is only a preview, and the hook never stops a push over it.
package prepush

import (
	"fmt"
	"path/filepath"
	"slices"

	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/ci"
)

// Main implements `monohelper pre-push <base> [head]`. It exits 1 when CI would reject the range.
func Main(args []string) (int, error) {
	if len(args) < 1 || len(args) > 2 {
		return 2, ci.UsageError{Msg: "usage: monohelper pre-push <base> [head]"}
	}
	base, head := args[0], "HEAD"
	if len(args) == 2 {
		head = args[1]
	}
	paths, changes, err := ci.Changes(base, head)
	if err != nil {
		return 1, err
	}
	var manifests []string
	for _, c := range changes {
		lines, err := preview(c, paths, base, head)
		if err != nil {
			return 1, err
		}
		for _, line := range lines {
			fmt.Printf("%s: %s\n", c.Project.Directory, line)
		}
		if c.Project.Supported() {
			manifests = append(manifests, filepath.Join(c.Project.Directory, "manifest.json"))
		}
	}
	if len(manifests) > 0 && !ci.Succeeds(ci.PackwandBin(), append([]string{"validate"}, manifests...)...) {
		return 1, nil
	}
	return 0, nil
}

// preview says what CI makes of one project.
func preview(c *ci.Change, paths []string, base, head string) ([]string, error) {
	var lines []string
	p := c.Project
	switch {
	case p.IsBase():
		lines = append(lines, "a base project: never publishes; its consumers rebuild")
	case !c.Edited:
		lines = append(lines, "rebuilds because its base changed; the sync workflow brings the change in")
	default:
		bump, err := ci.VersionBump(p, base, head)
		if err != nil {
			return nil, err
		}
		if bump == nil {
			lines = append(lines, fmt.Sprintf("warning: changed, but version is still %s: CI will not publish it", p.Manifest.Version))
			break
		}
		if !p.Supported() {
			lines = append(lines, "warning: version bumped, but Packwand 27 handles modpacks only: CI will not publish it")
			break
		}
		from := bump.From
		if from == "" {
			from = "(new)"
		}
		lines = append(lines, fmt.Sprintf("publishes %s -> %s", from, bump.To))
		source := p.Manifest.Pack.Changelog.Source
		if (source == "" || source == "file") && !slices.Contains(paths, p.Directory+"/changelog.md") {
			lines = append(lines, "warning: version bumped, but changelog.md did not change")
		}
	}
	if !p.Supported() {
		return lines, nil
	}
	unlisted, err := ci.UnlistedDirs(p)
	if err != nil {
		return nil, err
	}
	for _, dir := range unlisted {
		lines = append(lines, fmt.Sprintf("warning: %s/ holds a pack, but no variant names it: never built or published", dir))
	}
	return lines, nil
}
