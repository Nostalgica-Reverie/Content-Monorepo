package ci

import (
	"reflect"
	"testing"
)

func TestKeepPicksThePlannedVariantsOfWhatPublishLists(t *testing.T) {
	plan := Plan{Targets: []Target{
		{Manifest: "modpacks/.bases/lce-common/manifest.json", Variant: "26.1.2-fabric"},
		{Manifest: "modpacks/re-console-main/manifest.json", Variant: "26.1.2-fabric"},
	}}
	// `publish list` prints absolute manifests.
	listed := []Target{
		{Manifest: Resolve("modpacks/re-console-main/manifest.json"), Variant: "26.1.2-fabric"},
		{Manifest: Resolve("modpacks/re-console-main/manifest.json"), Variant: "1.21.1-fabric"},
		{Manifest: Resolve("modpacks/other/manifest.json"), Variant: "26.1.2-fabric"},
	}
	want := []Target{listed[0]}
	if got := plan.Keep(listed); !reflect.DeepEqual(got, want) {
		t.Errorf("Keep = %+v, want %+v", got, want)
	}
}

func TestBasePrefersAManualRunsInput(t *testing.T) {
	t.Setenv("CI_INPUT_BASE", "abc123")
	if got := Base(BuildTag, 1); got != "abc123" {
		t.Errorf("Base = %q, want the input", got)
	}
}
