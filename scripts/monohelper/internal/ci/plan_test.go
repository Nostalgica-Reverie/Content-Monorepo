package ci

import (
	"reflect"
	"testing"
)

// The shape `packwand run ci-plan --json -- <base> HEAD` prints: no plan, one data item.
const recorded = `{"plan":null,"report":{"schema":1,"items":[{"kind":"data","value":` +
	`{"base":"refs/tags/ci/built-main","head":"HEAD","projects":[` +
	`{"directory":"modpacks/.bases/lce-common","id":"lce-common","reasons":["changed"],"variants":["26.1.2-fabric"]},` +
	`{"directory":"modpacks/re-console-main","id":"re-console-main","reasons":["base"],"variants":["26.1.2-fabric"]},` +
	`{"directory":"modpacks/vital","id":"vital","reasons":["changed"],"variants":[""]}],` +
	`"targets":[{"manifest":"modpacks/.bases/lce-common/manifest.json","variant":"26.1.2-fabric"},` +
	`{"manifest":"modpacks/re-console-main/manifest.json","variant":"26.1.2-fabric"},` +
	`{"manifest":"modpacks/vital/manifest.json","variant":""}],` +
	`"lfs_include":["modpacks/.bases/lce-common/**","modpacks/re-console-main/**","modpacks/vital/**"],` +
	`"lint_files":[]}}]}}` + "\n"

func TestParsePlanReadsTheDataItem(t *testing.T) {
	plan, err := ParsePlan(recorded)
	if err != nil {
		t.Fatal(err)
	}
	if want := []string{"modpacks/.bases/lce-common", "modpacks/re-console-main", "modpacks/vital"}; !reflect.DeepEqual(plan.Directories(), want) {
		t.Errorf("Directories = %q, want %q", plan.Directories(), want)
	}
	if plan.Projects[1].Reasons[0] != "base" || len(plan.LintFiles) != 0 || len(plan.Targets) != 3 {
		t.Errorf("plan = %+v", plan)
	}
	if _, err := ParsePlan(`{"plan":null,"report":{"schema":1,"items":[{"kind":"text","text":"x"}]}}`); err == nil {
		t.Error("a report without a data item gave a plan")
	}
	if _, err := ParsePlan("not json"); err == nil {
		t.Error("output that is not JSON gave a plan")
	}
}

func TestKeepPicksThePlannedVariantsOfWhatPublishLists(t *testing.T) {
	plan, err := ParsePlan(recorded)
	if err != nil {
		t.Fatal(err)
	}
	// `publish list` prints absolute manifests and a null variant for a single-version pwf:30 pack.
	listed := []Target{
		{Manifest: Resolve("modpacks/re-console-main/manifest.json"), Variant: "26.1.2-fabric"},
		{Manifest: Resolve("modpacks/re-console-main/manifest.json"), Variant: "1.21.1-fabric"},
		{Manifest: Resolve("modpacks/vital/manifest.json"), Variant: ""},
		{Manifest: Resolve("modpacks/other/manifest.json"), Variant: "26.1.2-fabric"},
	}
	want := []Target{listed[0], listed[2]}
	if got := plan.Keep(listed); !reflect.DeepEqual(got, want) {
		t.Errorf("Keep = %+v, want %+v", got, want)
	}
}

func TestBasePrefersAManualRunsInput(t *testing.T) {
	t.Setenv("GITHUB_ACTIONS", "")
	t.Setenv("TANGLED_INPUT_BASE", "abc123")
	if got := Base(BuildTag, 1); got != "abc123" {
		t.Errorf("Base = %q, want the input", got)
	}
}

func TestDataItemTakesTheFirstDataItemWhateverPrecedesIt(t *testing.T) {
	out := `{"plan":null,"report":{"schema":1,"items":[` +
		`{"kind":"finding","severity":"info","code":"x","message":"m"},{"kind":"text","text":"t"},` +
		`{"kind":"data","value":{"mrpacks":[]}},{"kind":"data","value":2}]}}`
	data, err := DataItem("boot-plan", out)
	if err != nil || string(data) != `{"mrpacks":[]}` {
		t.Errorf("DataItem = %s, %v", data, err)
	}
	if _, err := DataItem("boot-plan", `{"plan":null,"report":{"schema":1,"items":[]}}`); err == nil || err.Error() != "boot-plan reported no data" {
		t.Errorf("an empty report gave %v", err)
	}
}
