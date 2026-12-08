package ci

import (
	"encoding/json"
	"fmt"
	"os"
	"strconv"
	"strings"
)

// The tags a workflow moves to the commit it last finished on, so the next run diffs from there:
// Tangled's spindle names only a push's new commit, not where the branch was before it, and a
// failed GitHub run would otherwise leave its commits out of the next push's diff.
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
	Directory string   `json:"directory"`
	ID        string   `json:"id"`
	Reasons   []string `json:"reasons"`
	Variants  []string `json:"variants"`
}

// Plan is what `@pw/ci` decided for base..HEAD (packwandzig's packages/stdlib/ci.luau).
type Plan struct {
	Base       string    `json:"base"`
	Head       string    `json:"head"`
	Projects   []Project `json:"projects"`
	Targets    []Target  `json:"targets"`
	LFSInclude []string  `json:"lfs_include"`
	LintFiles  []string  `json:"lint_files"`
}

// Directories lists the plan's project directories, in its order.
func (p Plan) Directories() []string {
	dirs := make([]string, len(p.Projects))
	for i, project := range p.Projects {
		dirs[i] = project.Directory
	}
	return dirs
}

// LoadPlan runs the workspace's ci-plan script (.packwandcs/luau/ci-plan.luau) over base..HEAD
// at the repository root and reads the plan from its report.
func LoadPlan(pw, base string) (Plan, error) {
	data, err := RunScript(pw, "ci-plan", base, "HEAD")
	if err != nil {
		return Plan{}, err
	}
	return decodePlan(data)
}

// ParsePlan reads the plan from `run ci-plan --json` output: the report's one data item.
func ParsePlan(out string) (Plan, error) {
	data, err := DataItem("ci-plan", out)
	if err != nil {
		return Plan{}, err
	}
	return decodePlan(data)
}

func decodePlan(data json.RawMessage) (Plan, error) {
	var plan Plan
	if err := json.Unmarshal(data, &plan); err != nil {
		return Plan{}, fmt.Errorf("parsing the ci-plan data: %w", err)
	}
	return plan, nil
}

// RunScript runs the workspace script .packwandcs/luau/<name>.luau at the repository root, with
// args as its `...`, and returns the data item it reported: the scripts decide, Go runs what they
// decide (scripts/monohelper/PACKLUAU.md).
func RunScript(pw, name string, args ...string) (json.RawMessage, error) {
	cmd := []string{"run", name, "--json"}
	if len(args) > 0 {
		cmd = append(append(cmd, "--"), args...)
	}
	out, err := Output(pw, cmd...)
	if err != nil {
		return nil, err
	}
	return DataItem(name, out)
}

// DataItem returns the first data item of a script's report, from `run <name> --json` output.
func DataItem(name, out string) (json.RawMessage, error) {
	var run struct {
		Report struct {
			Items []struct {
				Kind  string          `json:"kind"`
				Value json.RawMessage `json:"value"`
			} `json:"items"`
		} `json:"report"`
	}
	if err := json.Unmarshal([]byte(strings.TrimSpace(out)), &run); err != nil {
		return nil, fmt.Errorf("parsing `run %s --json` output: %w", name, err)
	}
	for _, item := range run.Report.Items {
		if item.Kind == "data" {
			return item.Value, nil
		}
	}
	return nil, fmt.Errorf("%s reported no data", name)
}

// ListTargets runs `publish list` over the projects' manifests: every variant `publish build`
// builds, by absolute manifest path.
func ListTargets(pw string, dirs []string) ([]Target, error) {
	if len(dirs) == 0 {
		return nil, nil
	}
	manifests := make([]string, len(dirs))
	for i, dir := range dirs {
		manifests[i] = dir + "/manifest.json"
	}
	out, err := Output(pw, append([]string{"publish", "list"}, manifests...)...)
	if err != nil {
		return nil, err
	}
	var targets []Target
	if err := json.Unmarshal([]byte(out), &targets); err != nil {
		return nil, fmt.Errorf("parsing `publish list` output: %w", err)
	}
	return targets, nil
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
