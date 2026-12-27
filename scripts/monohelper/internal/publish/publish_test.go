package publish

import (
	"os"
	"os/exec"
	"path/filepath"
	"reflect"
	"testing"
)

func git(t *testing.T, args ...string) {
	t.Helper()
	config := []string{"-c", "user.name=fixture", "-c", "user.email=fixture@example.invalid", "-c", "commit.gpgsign=false", "-c", "core.hooksPath=/dev/null"}
	if out, err := exec.Command("git", append(config, args...)...).CombinedOutput(); err != nil {
		t.Fatalf("git %v: %v\n%s", args, err, out)
	}
}

func TestPlanPublishesBumpedProjectsAndNeverABase(t *testing.T) {
	t.Chdir(t.TempDir())
	write := func(dir, kind, version, role string) {
		t.Helper()
		if err := os.MkdirAll(dir, 0o755); err != nil {
			t.Fatal(err)
		}
		manifest := `{"pack_format":"pwf:41","id":"` + filepath.Base(dir) + `","type":"` + kind + `","version":"` + version + `","role":` + role +
			`,"variants":[{"mc_version":"26.1.2","loader":{"name":"fabric"}}]}`
		if err := os.WriteFile(dir+"/manifest.json", []byte(manifest), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	consumer := `{"performance_base":{"pack":"common","mappings":[{"source":"26.1.2-fabric","target":"26.1.2-fabric"}]}}`
	git(t, "init", "-q")
	write("modpacks/.bases/common", "modpack", "1", `"base"`)
	write("modpacks/bumped", "modpack", "1", `"none"`)
	write("modpacks/edited", "modpack", "1", `"none"`)
	write("modpacks/consumer", "modpack", "1", consumer)
	write("resourcepacks/res", "resourcepack", "1", `"none"`)
	git(t, "add", "-A")
	git(t, "commit", "-q", "-m", "one")
	write("modpacks/.bases/common", "modpack", "2", `"base"`)
	write("modpacks/bumped", "modpack", "2", `"none"`)
	write("modpacks/edited", "modpack", "1", `"client_only"`)
	write("modpacks/new", "modpack", "1", `"none"`)
	write("resourcepacks/res", "resourcepack", "2", `"none"`)
	git(t, "add", "-A")
	git(t, "commit", "-q", "-m", "two")

	got, err := plan("HEAD~1", "HEAD")
	if want := []string{"modpacks/bumped", "modpacks/new", "resourcepacks/res"}; err != nil || !reflect.DeepEqual(got, want) {
		t.Errorf("plan = %q, %v; want %q", got, err, want)
	}
	if got, err := plan("HEAD", "HEAD"); err != nil || len(got) != 0 {
		t.Errorf("an unchanged range publishes %q, %v", got, err)
	}
}
