package ci

import (
	"encoding/json"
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

func TestTargetArgsLeaveOutAMissingVariant(t *testing.T) {
	for variant, want := range map[string][]string{
		"":         {"publish", "build", "mods/tiny/manifest.json"},
		"fabric-1": {"publish", "build", "mods/tiny/manifest.json", "fabric-1"},
	} {
		if got := (Target{Manifest: "mods/tiny/manifest.json", Variant: variant}).Args("publish", "build"); !reflect.DeepEqual(got, want) {
			t.Errorf("Args = %q, want %q", got, want)
		}
	}
}

func TestVariantKeysOfPacksAndMods(t *testing.T) {
	for data, want := range map[string]string{
		`{"mc_version":"26.1.2","loader":{"name":"fabric"}}`:         "26.1.2-fabric",
		`{"id":"fabric-26","mc_version":"26.1.2","loader":"fabric"}`: "fabric-26",
		`{"mc_version":"26.1.2"}`:                                    "26.1.2",
	} {
		var v Variant
		if err := json.Unmarshal([]byte(data), &v); err != nil || v.Key() != want {
			t.Errorf("%s: key %q, %v; want %q", data, v.Key(), err, want)
		}
	}
}
