package ci

import (
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strconv"
)

// The tags a workflow moves to the commit it last finished on, so the next run diffs from there:
// a failed run would otherwise leave its commits out of the next push's diff.
// Build and publish keep one each, since both run on the same push.
const (
	BuildTag   = "ci/built-main"
	PublishTag = "ci/published-main"
)

// emptyTree is git's empty tree: diffing a root commit against it lists everything it holds.
const emptyTree = "4b825dc642cb6eb9a060e54bf8d69288fbee4904"

// Base is the revision CI compares HEAD with, the first of:
//   - a manual run's `base` input (InputBase);
//   - for a pull request, where its branch left the target branch;
//   - `tag`, when the remote has it (the commit the workflow last finished on);
//   - HEAD~back, the first-parent line, so a merge compares with what it merged into, clamped
//     to the clone's depth, and the empty tree for a root commit.
func Base(tag string, back int) string {
	if base := InputBase(); base != "" {
		return base
	}
	if IsPullRequest() {
		if base := pullRequestBase(PullRequestTarget()); base != "" {
			return base
		}
	}
	if tag != "" && fetchTag(tag) {
		return "refs/tags/" + tag
	}
	return parent(back)
}

func pullRequestBase(target string) string {
	if target == "" {
		return ""
	}
	if _, err := GitOutput("fetch", "--quiet", "--no-tags", "--depth=200", "origin", target); err != nil {
		return ""
	}
	base, err := GitOutput("merge-base", "FETCH_HEAD", "HEAD")
	if err != nil {
		return ""
	}
	return base
}

// fetchTag brings the tag's commit into a shallow clone: a tree diff needs only the two commits,
// not the history between them.
func fetchTag(tag string) bool {
	ref := "refs/tags/" + tag
	if _, err := GitOutput("fetch", "--quiet", "--no-tags", "--depth=1", "origin", "+"+ref+":"+ref); err != nil {
		fmt.Fprintf(os.Stderr, "no %s on the remote yet; comparing with the parent commit\n", tag)
		return false
	}
	_, err := GitOutput("rev-parse", "--verify", "--quiet", ref+"^{commit}")
	return err == nil
}

func parent(back int) string {
	count, err := GitOutput("rev-list", "--count", "HEAD")
	if err != nil {
		return "HEAD~1"
	}
	available, err := strconv.Atoi(count)
	if err != nil || available <= 1 {
		return emptyTree
	}
	return fmt.Sprintf("HEAD~%d", min(max(back, 1), available-1))
}

// Target is one buildable variant of a project, as `publish list` and the plan name it.
type Target struct {
	Manifest string `json:"manifest"`
	Variant  string `json:"variant"`
}

// Project is a project the plan touches: its directory, its id, why (changed, or a base it is
// built from changed), and the variants that need building.
type Project struct {
	Directory string
	ID        string
	Reasons   []string
	Variants  []string
}

// Plan is what CI does for base..HEAD.
type Plan struct {
	Projects []Project
	// Unsupported lists touched projects that Packwand 27 can't build (anything but a modpack).
	Unsupported []string
	Targets     []Target
	LFSInclude  []string
	LintFiles   []string
}

// Directories lists the plan's project directories, in its order.
func (p Plan) Directories() []string {
	dirs := make([]string, len(p.Projects))
	for i, project := range p.Projects {
		dirs[i] = project.Directory
	}
	return dirs
}

// LoadPlan plans base..HEAD at the repository root.
func LoadPlan(base string) (Plan, error) {
	paths, changes, err := Changes(base, "HEAD")
	if err != nil {
		return Plan{}, err
	}
	var plan Plan
	for _, c := range changes {
		directory := c.Project.Directory
		plan.LFSInclude = append(plan.LFSInclude, directory+"/**")
		if !c.Project.Supported() {
			plan.Unsupported = append(plan.Unsupported, directory)
			continue
		}
		variants := c.Variants()
		plan.Projects = append(plan.Projects, Project{Directory: directory, ID: c.Project.Manifest.ID, Reasons: c.Reasons(), Variants: variants})
		for _, variant := range variants {
			plan.Targets = append(plan.Targets, Target{Manifest: directory + "/manifest.json", Variant: variant})
		}
	}
	for _, file := range paths {
		// A deleted file is gone, and a symlink's target is linted under its own name.
		if info, err := os.Lstat(file); err == nil && info.Mode().IsRegular() {
			plan.LintFiles = append(plan.LintFiles, file)
		}
	}
	return plan, nil
}

// WarnUnsupported says, as a GitHub annotation, that CI leaves a project out.
func WarnUnsupported(directory, step string) {
	fmt.Printf("::warning file=%s/manifest.json::not %s: Packwand 27 handles modpacks only; use packwand-old (26.12.0) by hand\n", directory, step)
}

// ListTargets runs `publish list` for each project: every variant `publish build` builds, by
// absolute manifest path. A project that can't be listed (one not lifted to pwf:41, say) doesn't
// hide the others: the error joins each failure, and the targets are the rest's.
func ListTargets(pw string, dirs []string) ([]Target, error) {
	var targets []Target
	var failures []error
	for _, dir := range dirs {
		out, err := Output(pw, "publish", "list", dir+"/manifest.json")
		if err != nil {
			failures = append(failures, err)
			continue
		}
		var listed []Target
		if err := json.Unmarshal([]byte(out), &listed); err != nil {
			failures = append(failures, fmt.Errorf("parsing `publish list` output for %s: %w", dir, err))
			continue
		}
		targets = append(targets, listed...)
	}
	return targets, errors.Join(failures...)
}

// Fetch downloads a target's mods, which `publish build` reads from the store. A failure is only
// reported: the build is the judge of whether it needed the missing file, and names it if so.
func Fetch(pw string, t Target) {
	if err := Run(pw, "-C", filepath.Join(filepath.Dir(t.Manifest), t.Variant), "fetch"); err != nil {
		fmt.Fprintf(os.Stderr, "warning: %v\n", err)
	}
}

// MinifyJSON minifies a project's JSON; Packwand updates the locks that hash the files.
func MinifyJSON(pw, dir string) error {
	return Run(pw, "-C", dir, "json", "minify", ".")
}

// Keep returns the targets of `listed` (what `publish list` builds) that the plan names, in
// listed order. Manifest paths compare resolved, so `./x` and `x` match.
func (p Plan) Keep(listed []Target) []Target {
	wanted := map[Target]bool{}
	for _, t := range p.Targets {
		wanted[Target{Manifest: Resolve(t.Manifest), Variant: t.Variant}] = true
	}
	var kept []Target
	for _, t := range listed {
		if wanted[Target{Manifest: Resolve(t.Manifest), Variant: t.Variant}] {
			kept = append(kept, t)
		}
	}
	return kept
}
