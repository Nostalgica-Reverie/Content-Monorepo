package ci

// The workspace's Luau scripts (.packwandcs/luau), run by the pinned Packwand against fixture
// repositories. Skipped when packwand-bin/packwand has not been fetched (`monohelper
// fetch-packwand`), as in the Go-only lint workflow.

import (
	"encoding/json"
	"os"
	"os/exec"
	"path/filepath"
	"reflect"
	"slices"
	"testing"
)

// repoRoot is the monorepo checkout these tests sit in: the nearest parent holding .packwandcs/luau.
func repoRoot(t *testing.T) string {
	dir, err := os.Getwd()
	if err != nil {
		t.Fatal(err)
	}
	for {
		if info, err := os.Stat(filepath.Join(dir, ".packwandcs", "luau")); err == nil && info.IsDir() {
			return dir
		}
		parent := filepath.Dir(dir)
		if parent == dir {
			t.Fatal("no .packwandcs/luau above the test directory")
		}
		dir = parent
	}
}

// fixture is a git repository in a temporary directory holding the real workspace scripts, made
// the working directory for the test.
type fixture struct {
	t    *testing.T
	root string
}

func newFixture(t *testing.T) *fixture {
	t.Helper()
	root := repoRoot(t)
	bin := filepath.Join(root, "packwand-bin", "packwand")
	if !IsFile(bin) {
		t.Skip("packwand-bin/packwand not fetched; run `monohelper fetch-packwand`")
	}
	t.Setenv("PACKWAND_BIN", bin)
	f := &fixture{t: t, root: t.TempDir()}
	scripts, err := filepath.Glob(filepath.Join(root, ".packwandcs", "luau", "*.luau"))
	if err != nil || len(scripts) == 0 {
		t.Fatalf("no workspace scripts: %v", err)
	}
	for _, script := range scripts {
		data, err := os.ReadFile(script)
		if err != nil {
			t.Fatal(err)
		}
		f.write(".packwandcs/luau/"+filepath.Base(script), string(data))
	}
	f.git("init", "-q")
	t.Chdir(f.root)
	return f
}

func (f *fixture) write(path, text string) {
	f.t.Helper()
	full := filepath.Join(f.root, path)
	if err := os.MkdirAll(filepath.Dir(full), 0o755); err != nil {
		f.t.Fatal(err)
	}
	if err := os.WriteFile(full, []byte(text), 0o644); err != nil {
		f.t.Fatal(err)
	}
}

func (f *fixture) git(args ...string) {
	f.t.Helper()
	base := []string{"-c", "user.name=fixture", "-c", "user.email=fixture@example.invalid", "-c", "commit.gpgsign=false", "-c", "core.hooksPath=/dev/null"}
	cmd := exec.Command("git", append(base, args...)...)
	cmd.Dir = f.root
	if out, err := cmd.CombinedOutput(); err != nil {
		f.t.Fatalf("git %v: %v\n%s", args, err, out)
	}
}

func (f *fixture) commit(message string) {
	f.t.Helper()
	f.git("add", "-A")
	f.git("commit", "-q", "-m", message)
}

// project writes a pwf:31 modpack with one Fabric 26.1.2 variant holding a lock and a config file.
func (f *fixture) project(dir, id, version, role string, extra string) {
	f.t.Helper()
	f.write(dir+"/manifest.json", `{"pack_format":"pwf:31","id":"`+id+`","name":"`+id+`","type":"modpack",`+
		`"version":"`+version+`","release_type":"release","providers":{"modrinth":"`+id+`"},"role":`+role+`,`+
		`"variants":[{"mc_version":"26.1.2","loader":{"name":"fabric","version":"0.16.5"}}],`+
		`"pack":{"changelog":{"source":"file"}}`+extra+`}`)
	f.write(dir+"/changelog.md", "# "+id+"\n\n- first\n")
	f.write(dir+"/26.1.2-fabric/pw.lock", "{}\n")
	f.write(dir+"/26.1.2-fabric/config/a.txt", "a\n")
}

func (f *fixture) data(name string, args ...string) json.RawMessage {
	f.t.Helper()
	data, err := RunScript(PackwandBin(), name, args...)
	if err != nil {
		f.t.Fatal(err)
	}
	return data
}

// seeded is a workspace of four projects (a base, its consumer, two plain packs) and a second
// commit that bumps and edits a, edits b without a bump, edits the base and adds d.
func seeded(t *testing.T) *fixture {
	f := newFixture(t)
	f.project("modpacks/.bases/common", "common", "1", `"base"`, "")
	f.project("modpacks/a", "a", "1", `"none"`, "")
	f.project("modpacks/b", "b", "1", `"none"`, "")
	f.project("modpacks/c", "c", "1", `{"performance_base":{"pack":"common","mappings":[{"source":"26.1.2-fabric","target":"26.1.2-fabric"}]}}`, "")
	f.commit("chore: seed")
	f.project("modpacks/a", "a", "2", `"none"`, "")
	f.write("modpacks/a/26.1.2-fabric/config/a.txt", "a2\n")
	f.write("modpacks/b/26.1.2-fabric/config/a.txt", "b2\n")
	f.write("modpacks/.bases/common/26.1.2-fabric/config/a.txt", "common2\n")
	f.project("modpacks/d", "d", "1", `"none"`, "")
	f.commit("feat: second")
	return f
}

func TestPublishPlanPublishesBumpedProjectsAndNeverABase(t *testing.T) {
	f := seeded(t)
	var plan struct {
		Publish []struct{ Directory, Manifest, From, To string } `json:"publish"`
		Skipped []struct{ Directory, Why string }                `json:"skipped"`
	}
	if err := json.Unmarshal(f.data("publish-plan", "HEAD~1", "HEAD"), &plan); err != nil {
		t.Fatal(err)
	}
	var published []string
	for _, p := range plan.Publish {
		published = append(published, p.Directory+" "+p.From+"->"+p.To)
	}
	if want := []string{"modpacks/a 1->2", "modpacks/d ->1"}; !reflect.DeepEqual(published, want) {
		t.Errorf("publish = %q, want %q", published, want)
	}
	var skipped []string
	for _, s := range plan.Skipped {
		skipped = append(skipped, s.Directory+": "+s.Why)
	}
	// c only rebuilds for its base: sync.yml's commit is what publishes it.
	if want := []string{"modpacks/.bases/common: base project", "modpacks/b: no version bump"}; !reflect.DeepEqual(skipped, want) {
		t.Errorf("skipped = %q, want %q", skipped, want)
	}
}

func TestPublishPlanOfAnUnchangedRangeIsEmpty(t *testing.T) {
	f := seeded(t)
	if got := string(f.data("publish-plan", "HEAD", "HEAD")); got != `{"base":"HEAD","head":"HEAD","publish":[],"skipped":[]}` {
		t.Errorf("publish-plan = %s", got)
	}
}

func TestFullAutoListsOptedInProjectsIncludingBases(t *testing.T) {
	f := newFixture(t)
	optIn := `,"automation":{"full_auto":{"enabled":true}}`
	f.project("modpacks/.bases/common", "common", "1", `"base"`, optIn)
	f.project("modpacks/a", "a", "1", `"none"`, optIn)
	f.project("modpacks/b", "b", "1", `"none"`, `,"automation":{"full_auto":{"enabled":"yes"}}`)
	f.commit("chore: seed")
	if got := string(f.data("full-auto")); got != `[{"id":"a","directory":"modpacks/a"},{"id":"common","directory":"modpacks/.bases/common"}]` {
		t.Errorf("full-auto = %s", got)
	}
}

func TestBootPlanReadsBuildTargets(t *testing.T) {
	f := newFixture(t)
	f.write("README.md", "fixture\n")
	f.commit("chore: seed")
	if got := string(f.data("boot-plan")); got != `{"built":false,"mrpacks":[]}` {
		t.Errorf("boot-plan before a build = %s", got)
	}
	f.write(BuildTargets, `[{"projectType":"modpack","artifacts":[`+
		`{"path":"/a/x.mrpack","platform":"modrinth","exists":true},`+
		`{"path":"/a/x.zip","platform":"curseforge","exists":true},`+
		`{"path":"/a/gone.mrpack","platform":"modrinth","exists":false}]},`+
		`{"projectType":"resourcepack","artifacts":[{"path":"/r.zip","platform":"modrinth","exists":true}]}]`)
	if got := string(f.data("boot-plan")); got != `{"built":true,"mrpacks":["/a/x.mrpack"]}` {
		t.Errorf("boot-plan = %s", got)
	}
}

func TestPrePushReportsWhatCIWillMakeOfTheRange(t *testing.T) {
	f := seeded(t)
	// e breaks what validate checks: no role, no changelog, a missing and an unlisted variant dir.
	f.write("modpacks/e/manifest.json", `{"pack_format":"pwf:31","id":"e","name":"e","type":"modpack","version":"1",`+
		`"release_type":"release","providers":{"modrinth":"e"},"variants":[`+
		`{"mc_version":"26.1.2","loader":{"name":"fabric","version":"0.16.5"}},`+
		`{"mc_version":"26.3","loader":{"name":"fabric","version":"0.19.5"}}]}`)
	f.write("modpacks/e/26.1.2-fabric/config/a.txt", "e\n")
	f.write("modpacks/e/26.2/pack.json", "{}\n")
	f.commit("feat: e")
	out, err := Output(PackwandBin(), "run", "pre-push", "--json", "--", "HEAD~2", "HEAD")
	if err != nil {
		t.Fatal(err)
	}
	var run struct {
		Report struct {
			Items []struct{ Kind, Severity, Code, Path string } `json:"items"`
		} `json:"report"`
	}
	if err := json.Unmarshal([]byte(out), &run); err != nil {
		t.Fatal(err)
	}
	var got []string
	for _, item := range run.Report.Items {
		if item.Kind == "finding" {
			got = append(got, item.Severity+" "+item.Code+" "+item.Path)
		}
	}
	for _, want := range []string{
		"info base-project modpacks/.bases/common/manifest.json",
		"info publishes modpacks/a/manifest.json",
		"warning changelog-untouched modpacks/a/changelog.md",
		"warning no-version-bump modpacks/b/manifest.json",
		"info base-changed modpacks/c/manifest.json",
		"info publishes modpacks/d/manifest.json",
		"error role-missing modpacks/e/manifest.json",
		"error changelog-missing modpacks/e/changelog.md",
		"error lock-missing modpacks/e/26.1.2-fabric",
		"error variant-dir-missing modpacks/e/manifest.json",
		"warning variant-dir-unlisted modpacks/e/26.2",
	} {
		if !slices.Contains(got, want) {
			t.Errorf("no %q in the findings:\n%q", want, got)
		}
	}
	// d's changelog is new with its version, so it counts as touched.
	if slices.Contains(got, "warning changelog-untouched modpacks/d/changelog.md") {
		t.Errorf("a new project's changelog was reported untouched")
	}
}
