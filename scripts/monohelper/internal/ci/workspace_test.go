package ci

import (
	"os"
	"os/exec"
	"path/filepath"
	"reflect"
	"strings"
	"testing"
)

// fixture is a git repository in a temporary directory, made the working directory for the test.
type fixture struct{ t *testing.T }

func newFixture(t *testing.T) fixture {
	t.Helper()
	t.Chdir(t.TempDir())
	f := fixture{t}
	f.git("init", "-q")
	return f
}

func (f fixture) write(path, text string) {
	f.t.Helper()
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		f.t.Fatal(err)
	}
	if err := os.WriteFile(path, []byte(text), 0o644); err != nil {
		f.t.Fatal(err)
	}
}

func (f fixture) git(args ...string) {
	f.t.Helper()
	config := []string{"-c", "user.name=fixture", "-c", "user.email=fixture@example.invalid", "-c", "commit.gpgsign=false", "-c", "core.hooksPath=/dev/null"}
	if out, err := exec.Command("git", append(config, args...)...).CombinedOutput(); err != nil {
		f.t.Fatalf("git %v: %v\n%s", args, err, out)
	}
}

func (f fixture) commit() {
	f.t.Helper()
	f.git("add", "-A")
	f.git("commit", "-q", "-m", "fixture")
}

// project writes a modpack with a Fabric variant for each Minecraft version.
func (f fixture) project(dir, version, role string, mcVersions ...string) {
	f.t.Helper()
	var variants []string
	for _, mc := range mcVersions {
		variants = append(variants, `{"mc_version":"`+mc+`","loader":{"name":"fabric","version":"0.20.1"}}`)
		f.write(dir+"/"+mc+"-fabric/config/a.txt", "a\n")
	}
	f.write(dir+"/manifest.json", `{"pack_format":"pwf:41","id":"`+filepath.Base(dir)+`","type":"modpack","version":"`+version+`",`+
		`"role":`+role+`,"variants":[`+strings.Join(variants, ",")+`]}`)
}

func consumes(base string, mappings ...string) string {
	var list []string
	for _, m := range mappings {
		source, target, _ := strings.Cut(m, ">")
		list = append(list, `{"source":"`+source+`","target":"`+target+`"}`)
	}
	return `{"performance_base":{"pack":"` + base + `","mappings":[` + strings.Join(list, ",") + `]}}`
}

func mustPlan(t *testing.T, base string) Plan {
	t.Helper()
	plan, err := LoadPlan(base)
	if err != nil {
		t.Fatal(err)
	}
	return plan
}

func TestPlanRebuildsTheVariantsAChangeTouches(t *testing.T) {
	f := newFixture(t)
	f.project("modpacks/.bases/common", "1", `"base"`, "1.21.1", "26.1.2")
	f.project("modpacks/a", "1", `"none"`, "1.21.1", "26.1.2")
	f.project("modpacks/b", "1", `"none"`, "26.1.2")
	// An old mapping names a bare Minecraft version.
	f.project("modpacks/c", "1", consumes("common", "1.21.1-fabric>1.21.1-fabric", "26.1.2>26.1.2-fabric"), "1.21.1", "26.1.2")
	f.write("modpacks/a/gone.txt", "x")
	f.write("resourcepacks/r/manifest.json", `{"id":"r","type":"resourcepack","version":"1","variants":[{"mc_version":"1.21.1"},{"mc_version":"26.1.2"}]}`)
	f.write("resourcepacks/r/1.21.1/pack.mcmeta", "{}")
	f.commit()
	f.write("modpacks/a/26.1.2-fabric/config/ünï code.txt", "a2\n")
	f.write("modpacks/.bases/common/26.1.2-fabric/config/a.txt", "common2\n")
	f.write("resourcepacks/r/26.1.2/pack.mcmeta", "{}")
	f.commit()

	plan := mustPlan(t, "HEAD~1")
	want := Plan{
		Projects: []Project{
			{Directory: "modpacks/.bases/common", ID: "common", Reasons: []string{"changed"}, Variants: []string{"26.1.2-fabric"}},
			{Directory: "modpacks/a", ID: "a", Reasons: []string{"changed"}, Variants: []string{"26.1.2-fabric"}},
			{Directory: "modpacks/c", ID: "c", Reasons: []string{"base"}, Variants: []string{"26.1.2-fabric"}},
			{Directory: "resourcepacks/r", ID: "r", Reasons: []string{"changed"}, Variants: []string{"26.1.2"}},
		},
		Targets: []Target{
			{"modpacks/.bases/common/manifest.json", "26.1.2-fabric"},
			{"modpacks/a/manifest.json", "26.1.2-fabric"},
			{"modpacks/c/manifest.json", "26.1.2-fabric"},
			{"resourcepacks/r/manifest.json", "26.1.2"},
		},
		LFSInclude: []string{"modpacks/.bases/common/**", "modpacks/a/**", "modpacks/c/**", "resourcepacks/r/**"},
		LintFiles:  []string{"modpacks/.bases/common/26.1.2-fabric/config/a.txt", "modpacks/a/26.1.2-fabric/config/ünï code.txt", "resourcepacks/r/26.1.2/pack.mcmeta"},
	}
	if !reflect.DeepEqual(plan, want) {
		t.Errorf("plan = %+v\nwant   %+v", plan, want)
	}

	// A file outside the variants touches them all, and a deleted file isn't linted.
	f.git("rm", "-q", "modpacks/a/gone.txt")
	f.commit()
	plan = mustPlan(t, "HEAD~1")
	if len(plan.Projects) != 1 || !reflect.DeepEqual(plan.Projects[0].Variants, []string{"1.21.1-fabric", "26.1.2-fabric"}) || plan.LintFiles != nil {
		t.Errorf("after deleting a shared file: %+v", plan)
	}

	if plan := mustPlan(t, "HEAD"); !reflect.DeepEqual(plan, Plan{}) {
		t.Errorf("an unchanged range planned %+v", plan)
	}
	if plan := mustPlan(t, emptyTree); len(plan.Targets) != 9 {
		t.Errorf("from the empty tree: %+v", plan.Targets)
	}
}

func TestAManifestThatDoesNotParseFailsThePlan(t *testing.T) {
	f := newFixture(t)
	f.write("modpacks/a/manifest.json", "{")
	f.commit()
	if _, err := LoadPlan("HEAD"); err == nil || !strings.Contains(err.Error(), "modpacks/a/manifest.json") {
		t.Errorf("err = %v", err)
	}
}

func TestVersionBump(t *testing.T) {
	f := newFixture(t)
	f.project("modpacks/a", "1", `"none"`, "26.1.2")
	f.project("modpacks/b", "1", `"none"`, "26.1.2")
	// The older revision may be in a format whose other members have other shapes.
	f.write("modpacks/a/manifest.json", `{"id":"a","version":"1","variants":[{"loader":"fabric"}]}`)
	f.commit()
	f.project("modpacks/a", "2", `"none"`, "26.1.2")
	f.project("modpacks/c", "5", `"none"`, "26.1.2")
	f.commit()
	projects, err := Projects()
	if err != nil {
		t.Fatal(err)
	}
	want := map[string]*Bump{"a": {"1", "2"}, "b": nil, "c": {"", "5"}}
	for _, p := range projects {
		got, err := VersionBump(p, "HEAD~1", "HEAD")
		if err != nil || !reflect.DeepEqual(got, want[p.Manifest.ID]) {
			t.Errorf("%s: %+v, %v; want %+v", p.Manifest.ID, got, err, want[p.Manifest.ID])
		}
	}
	if _, err := VersionBump(projects[0], "no-such-revision", "HEAD"); err == nil {
		t.Error("an unknown revision read as a new project")
	}
}

func TestFullAutoIsExactlyTrue(t *testing.T) {
	for enabled, want := range map[string]bool{"true": true, `"yes"`: false, "false": false} {
		m, err := parseManifest("modpacks/a", []byte(`{"automation":{"full_auto":{"enabled":`+enabled+`}}}`))
		if err != nil || (WorkspaceProject{Manifest: m}).FullAuto() != want {
			t.Errorf("full_auto %s: want %v (%v)", enabled, want, err)
		}
	}
}

func TestUnlistedDirs(t *testing.T) {
	f := newFixture(t)
	f.project("modpacks/a", "1", `"none"`, "26.1.2")
	f.write("modpacks/a/26.1.2-fabric/mpm.lock", "{}")
	f.write("modpacks/a/26.2/pack.json", "{}")
	f.write("modpacks/a/artifacts/x.txt", "")
	projects, err := Projects()
	if err != nil {
		t.Fatal(err)
	}
	if got, err := UnlistedDirs(projects[0]); err != nil || !reflect.DeepEqual(got, []string{"26.2"}) {
		t.Errorf("UnlistedDirs = %q, %v", got, err)
	}
}
