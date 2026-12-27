package boottest

import (
	"os"
	"reflect"
	"testing"

	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/ci"
)

func TestBuiltMrpacksReadsBuildTargets(t *testing.T) {
	t.Chdir(t.TempDir())
	if _, err := builtMrpacks(); err == nil {
		t.Error("no build-targets.json gave no error")
	}
	write := func(text string) {
		if err := os.WriteFile(ci.BuildTargets, []byte(text), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	write("[]\n")
	if got, err := builtMrpacks(); err != nil || len(got) != 0 {
		t.Errorf("an empty build gave %q, %v", got, err)
	}
	write(`[{"projectType":"modpack","artifacts":[` +
		`{"path":"/a/x.mrpack","platform":"modrinth","exists":true},` +
		`{"path":"/a/x.zip","platform":"curseforge","exists":true},` +
		`{"path":"/a/gone.mrpack","platform":"modrinth","exists":false}]},{}]`)
	if got, err := builtMrpacks(); err != nil || !reflect.DeepEqual(got, []string{"/a/x.mrpack"}) {
		t.Errorf("builtMrpacks = %q, %v", got, err)
	}
}
