package depcheck

import (
	"archive/zip"
	"bytes"
	"encoding/json"
	"reflect"
	"strings"
	"testing"
)

func TestParseTOMLReadsModsToml(t *testing.T) {
	doc, err := parseTOML(`# header
modLoader="javafml" #inline comment
loaderVersion="[47,)"
license='All Rights Reserved'
[[mods]]
modId="yungscavebiomes"
version="${file.jarVersion}"
displayName = "YUNG's Cave Biomes"
description='''
Adds new cave biomes. # not a comment
It's "quoted".'''
authors = """
YUNGNICKYOUNG \
  and friends"""
updated = 1979-05-27 07:32:00Z
logo = [ "a", 'b',
  # comment in an array
  3, ]
[[dependencies.yungscavebiomes]]
    modId="geckolib"
    mandatory=true
    versionRange="[4.7.6,)"
    ordering="NONE"
    side="BOTH"
[[dependencies.yungscavebiomes]]
    modId = "minecraft"
    mandatory = true
    versionRange = "[1.21.1,1.21.2)"
[dependencies."other.mod"]
inline = { a = 1, b.c = "d" }
`)
	if err != nil {
		t.Fatal(err)
	}
	mod := doc["mods"].([]map[string]any)[0]
	if mod["modId"] != "yungscavebiomes" || mod["description"] != "Adds new cave biomes. # not a comment\nIt's \"quoted\"." {
		t.Errorf("mod = %#v", mod)
	}
	if doc["mods"].([]map[string]any)[0]["updated"] != "1979-05-27 07:32:00Z" {
		t.Errorf("updated = %q", mod["updated"])
	}
	if mod["authors"] != "YUNGNICKYOUNG and friends" {
		t.Errorf("authors = %q", mod["authors"])
	}
	if !reflect.DeepEqual(mod["logo"], []any{"a", "b", int64(3)}) {
		t.Errorf("logo = %#v", mod["logo"])
	}
	deps := doc["dependencies"].(map[string]any)
	geckolib := deps["yungscavebiomes"].([]map[string]any)
	if len(geckolib) != 2 || geckolib[0]["modId"] != "geckolib" || geckolib[0]["mandatory"] != true || geckolib[1]["versionRange"] != "[1.21.1,1.21.2)" {
		t.Errorf("dependencies = %#v", geckolib)
	}
	inline := deps["other.mod"].(map[string]any)["inline"].(map[string]any)
	if inline["a"] != int64(1) || inline["b"].(map[string]any)["c"] != "d" {
		t.Errorf("inline = %#v", inline)
	}
}

func TestParseTOMLRejectsBrokenInput(t *testing.T) {
	for _, src := range []string{`a = "unterminated`, `[table`, `a = 1 b = 2`, `= 3`, `a = [1, 2`} {
		if _, err := parseTOML(src); err == nil {
			t.Errorf("parseTOML(%q) succeeded", src)
		}
	}
}

func TestFabricRange(t *testing.T) {
	for _, tc := range []struct {
		pred, version string
		ok, known     bool
	}{
		{`"*"`, "1.0", true, true},
		{`">=1.21.5"`, "26.1.2", true, true},
		{`">=1.21.5"`, "1.21.4", false, true},
		{`"~1.20"`, "1.20.6", true, true},
		{`"~1.20"`, "1.21", false, true},
		{`"^4.7"`, "4.9.3+1.21.1", true, true},
		{`"^4.7"`, "5.0.0", false, true},
		{`"1.20.x"`, "1.20.4", true, true},
		{`"1.20.x"`, "1.21", false, true},
		{`">=0.16.0 <0.17"`, "0.16.14", true, true},
		{`">=0.16.0 <0.17"`, "0.17.2", false, true},
		{`[">=2.0", "1.5"]`, "1.5.0", true, true},
		{`">=1.0.0-beta.2"`, "1.0.0-beta.10", true, true},
		{`">=1.0.0"`, "1.0.0-rc.1", false, true},
		{`">=1.0"`, "${version}", true, false},
		{`"=mc1.21-2.0"`, "mc1.21-2.0", true, true},
		{`">=1.21.5-"`, "1.21.5-pre1", true, true},
	} {
		r, err := parseFabricRange(json.RawMessage(tc.pred))
		if err != nil {
			t.Fatal(err)
		}
		if ok, known := r.match(tc.version); ok != tc.ok || known != tc.known {
			t.Errorf("%s matches %s = %v, %v; want %v, %v", tc.pred, tc.version, ok, known, tc.ok, tc.known)
		}
	}
}

func TestMavenRange(t *testing.T) {
	for _, tc := range []struct {
		spec, version string
		ok            bool
	}{
		{"", "1.0", true},
		{"*", "1.0", true},
		{"4.7", "1.0", true}, // a bare version restricts nothing
		{"[4.7.6,)", "4.7.6", true},
		{"[4.7.6,)", "4.7.5", false},
		{"[4.9.3,5)", "4.10", true},
		{"[4.9.3,5)", "5.0.0", false},
		{"[4.9.3,5)", "5.0.0-beta.1", true}, // a pre-release of 5 sorts before 5
		{"(,1.21.2)", "1.21.1", true},
		{"[1.21.1]", "1.21.1.0", true},
		{"[1.21.1]", "1.21.2", false},
		{"[1,2),[3,)", "3.1", true},
		{"[1,2),[3,)", "2.5", false},
		{"[2.0-rc1,)", "2.0", true},
		{"[2.0,)", "2.0-SNAPSHOT", false},
		{"[21.1.0,)", "21.1.268", true},
	} {
		r, err := parseMavenRange(tc.spec)
		if err != nil {
			t.Fatal(err)
		}
		if ok, known := r.match(tc.version); ok != tc.ok || !known {
			t.Errorf("%s matches %s = %v, %v; want %v", tc.spec, tc.version, ok, known, tc.ok)
		}
	}
	for _, bad := range []string{"[1.0", "(1.0)", "[1,2]x"} {
		if _, err := parseMavenRange(bad); err == nil {
			t.Errorf("parseMavenRange(%q) succeeded", bad)
		}
	}
}

func jar(t *testing.T, files map[string]string) []byte {
	t.Helper()
	var buf bytes.Buffer
	w := zip.NewWriter(&buf)
	for name, body := range files {
		f, err := w.Create(name)
		if err != nil {
			t.Fatal(err)
		}
		f.Write([]byte(body))
	}
	if err := w.Close(); err != nil {
		t.Fatal(err)
	}
	return buf.Bytes()
}

func readJar(t *testing.T, loader Loader, name string, data []byte) []Mod {
	t.Helper()
	mods, warnings := ReadJar(loader, name, bytes.NewReader(data), int64(len(data)))
	if len(warnings) > 0 {
		t.Fatalf("warnings: %v", warnings)
	}
	return mods
}

var fabric = Loader{Name: "fabric", Minecraft: "1.21.1", LoaderVersion: "0.16.14"}

func TestReadJarFabricNestsAndNarrowsSides(t *testing.T) {
	inner := jar(t, map[string]string{"fabric.mod.json": `{"id":"fabric-api-base","version":"0.4.42"}`})
	outer := jar(t, map[string]string{
		"fabric.mod.json":        "{\"id\":\"menus\",\"version\":\"1.0\",\"environment\":\"client\",\"description\":\"raw\tnewline\n\",\"jars\":[{\"file\":\"META-INF/jars/base.jar\"}]}",
		"META-INF/jars/base.jar": string(inner),
	})
	mods := readJar(t, fabric, "mods/menus.jar", outer)
	if len(mods) != 2 || mods[0].ID != "menus" || mods[1].ID != "fabric-api-base" {
		t.Fatalf("mods = %+v", mods)
	}
	if mods[1].Jar != "mods/menus.jar > META-INF/jars/base.jar" || !mods[1].Nested || mods[1].Sides != "client" {
		t.Errorf("nested mod = %+v", mods[1])
	}
	if lib := readJar(t, fabric, "mods/lib.jar", jar(t, map[string]string{"a.class": ""})); len(lib) != 0 {
		t.Errorf("a library declared %+v", lib)
	}
}

func TestReadJarNeoForgeReadsJarJarAndManifestVersion(t *testing.T) {
	neo := Loader{Name: "neoforge", Minecraft: "1.21.1", LoaderVersion: "21.1.268"}
	inner := jar(t, map[string]string{"META-INF/neoforge.mods.toml": "[[mods]]\nmodId=\"geckolib\"\nversion=\"4.7.6\"\n"})
	outer := jar(t, map[string]string{
		"META-INF/MANIFEST.MF":          "Manifest-Version: 1.0\r\nImplementation-Version: 2.0.\r\n 3\r\n",
		"META-INF/neoforge.mods.toml":   "[[mods]]\nmodId=\"graveyard\"\nversion=\"${file.jarVersion}\"\n[[dependencies.graveyard]]\nmodId=\"geckolib\"\nversionRange=\"[4.9.3,5)\"\n[[dependencies.graveyard]]\nmodId=\"jei\"\ntype=\"optional\"\nside=\"CLIENT\"\nversionRange=\"[19,)\"\n",
		"META-INF/jarjar/metadata.json": `{"jars":[{"path":"META-INF/jarjar/geckolib.jar"}]}`,
		"META-INF/jarjar/geckolib.jar":  string(inner),
	})
	mods := readJar(t, neo, "mods/graveyard.jar", outer)
	if len(mods) != 2 || mods[0].Version != "2.0.3" || mods[1].ID != "geckolib" || !mods[1].Nested {
		t.Fatalf("mods = %+v", mods)
	}
	deps := mods[0].Deps
	if len(deps) != 2 || deps[0].Kind != Required || deps[1].Kind != Optional || deps[1].Sides != "client" {
		t.Errorf("deps = %+v", deps)
	}
	// Forge 1.20.1 reads mods.toml, where a dependency is required only with mandatory=true.
	forge := Loader{Name: "forge", Minecraft: "1.20.1", LoaderVersion: "47.3.0"}
	old := readJar(t, forge, "mods/old.jar", jar(t, map[string]string{
		"META-INF/mods.toml": "[[mods]]\nmodId=\"old\"\n[[dependencies.old]]\nmodId=\"a\"\nmandatory=true\n[[dependencies.old]]\nmodId=\"b\"\n",
	}))
	if len(old[0].Deps) != 2 || old[0].Deps[0].Kind != Required || old[0].Deps[1].Kind != Optional {
		t.Errorf("mods.toml deps = %+v", old[0].Deps)
	}
}

func messages(problems []Problem) []string {
	var out []string
	for _, p := range problems {
		out = append(out, p.String())
	}
	return out
}

func TestCheckFindsAClientOnlyLibraryTheServerNeeds(t *testing.T) {
	neo := Loader{Name: "neoforge", Minecraft: "1.21.1", LoaderVersion: "21.1.268"}
	geckolib := Mod{ID: "geckolib", Version: "4.7.6", Jar: "mods/geckolib.jar", Sides: "client"}
	caves := Mod{ID: "yungscavebiomes", Version: "3.1", Jar: "mods/caves.jar", Sides: "both", Deps: []Dep{
		{ID: "geckolib", Kind: Required, Want: must(parseMavenRange("[4.7.6,)")), Sides: "both"},
		{ID: "neoforge", Kind: Required, Want: must(parseMavenRange("[21.1,)")), Sides: "both"},
		{ID: "jei", Kind: Optional, Want: must(parseMavenRange("[19,)")), Sides: "both"},
	}}
	mods := []Mod{geckolib, caves}
	client, err := Check(neo, "client", mods, nil)
	if err != nil || len(client) != 0 {
		t.Errorf("client = %v, %v", messages(client), err)
	}
	server, _ := Check(neo, "server", mods, nil)
	want := []string{"server: yungscavebiomes (mods/caves.jar) requires geckolib [4.7.6,), which the server doesn't have"}
	if !reflect.DeepEqual(messages(server), want) {
		t.Errorf("server = %q, want %q", messages(server), want)
	}
}

func TestCheckVersionsBreaksAndDuplicates(t *testing.T) {
	r := func(s string) versionRange { return must(parseFabricRange(json.RawMessage(s))) }
	mods := []Mod{
		{ID: "sodium", Version: "0.6.0", Jar: "mods/sodium.jar", Sides: "both", fabric: map[string]map[string]json.RawMessage{
			"depends": {"minecraft": json.RawMessage(`"~1.21"`), "fabricloader": json.RawMessage(`">=0.16"`)},
			"breaks":  {"optifabric": json.RawMessage(`"*"`)},
		}},
		{ID: "optifabric", Version: "1.14", Jar: "mods/optifabric.jar", Sides: "both"},
		{ID: "lithium", Version: "0.13", Jar: "mods/lithium-a.jar", Sides: "both"},
		{ID: "lithium", Version: "0.13", Jar: "mods/lithium-b.jar", Sides: "both"},
		{ID: "api", Version: "0.100", Jar: "mods/api.jar", Sides: "both", Deps: []Dep{{ID: "fabricloader", Kind: Required, Want: r(`">=0.17"`), Sides: "both"}}},
		{ID: "menus", Version: "1", Jar: "mods/menus.jar", Sides: "client", Deps: []Dep{{ID: "missing", Kind: Required, Want: anyVersion{}, Sides: "both"}}},
	}
	got, err := Check(fabric, "server", mods, nil)
	if err != nil {
		t.Fatal(err)
	}
	want := []string{
		"server: api (mods/api.jar) requires fabricloader >=0.17, but the server has fabricloader 0.16.14",
		"server: mod id lithium comes from 2 jars: mods/lithium-a.jar, mods/lithium-b.jar",
		"server: sodium (mods/sodium.jar) is incompatible with optifabric *, but the server has optifabric 1.14",
	}
	if !reflect.DeepEqual(messages(got), want) {
		t.Errorf("got\n%q\nwant\n%q", messages(got), want)
	}
}

func TestCheckAppliesFabricOverridesAndProvides(t *testing.T) {
	mods := []Mod{
		{ID: "emojitype", Version: "1", Jar: "mods/emojitype.jar", Sides: "both", fabric: map[string]map[string]json.RawMessage{
			"depends": {"minecraft": json.RawMessage(`"1.21.4"`), "kotlin": json.RawMessage(`"*"`)},
		}},
		{ID: "flk", Version: "1.13", Provides: []string{"kotlin"}, Jar: "mods/flk.jar", Sides: "both"},
		{ID: "loose", Version: "1", Jar: "mods/loose.jar", Sides: "both", fabric: map[string]map[string]json.RawMessage{
			"depends": {"gone": json.RawMessage(`"*"`)},
		}},
	}
	overrides := []byte(`{"version":1,"overrides":{
		"emojitype":{"-depends":{"minecraft":""}},
		"loose":{"depends":{}},
		"minecraft":{"+depends":{"fabricloader":">=0.20.1"}}}}`)
	got, err := Check(fabric, "client", mods, overrides)
	if err != nil {
		t.Fatal(err)
	}
	want := []string{"client: minecraft requires fabricloader >=0.20.1, but the client has fabricloader 0.16.14"}
	if !reflect.DeepEqual(messages(got), want) {
		t.Errorf("got %q, want %q", messages(got), want)
	}
	if _, err := Check(fabric, "client", mods, []byte(`{"version":2}`)); err == nil || !strings.Contains(err.Error(), "version 2") {
		t.Errorf("an unknown overrides version = %v", err)
	}
}

func TestMetadataFile(t *testing.T) {
	for _, tc := range []struct{ loader, mc, want string }{
		{"fabric", "1.18.2", "fabric.mod.json"},
		{"forge", "1.12.2", ""},
		{"forge", "1.20.1", "META-INF/mods.toml"},
		{"neoforge", "1.20.1", "META-INF/mods.toml"},
		{"neoforge", "1.21.1", "META-INF/neoforge.mods.toml"},
		{"neoforge", "26.1.2", "META-INF/neoforge.mods.toml"},
		{"quilt", "1.20.1", ""},
	} {
		if got := (Loader{Name: tc.loader, Minecraft: tc.mc}).MetadataFile(); got != tc.want {
			t.Errorf("%s %s: %q, want %q", tc.loader, tc.mc, got, tc.want)
		}
	}
}

func must(r versionRange, err error) versionRange {
	if err != nil {
		panic(err)
	}
	return r
}

func TestCheckAllowsAForgeModMadeForTheMinorRelease(t *testing.T) {
	neo := Loader{Name: "neoforge", Minecraft: "1.21.1", LoaderVersion: "21.1.268"}
	mods := []Mod{{ID: "alternate_current", Version: "1.9.0", Jar: "mods/ac.jar", Sides: "both", Deps: []Dep{
		{ID: "minecraft", Kind: Required, Want: must(parseMavenRange("[1.21,1.21.1)")), Sides: "both"},
		{ID: "minecraft", Kind: Required, Want: must(parseMavenRange("[1.20.6]")), Sides: "both"},
	}}}
	got, _ := Check(neo, "client", mods, nil)
	want := []string{"client: alternate_current (mods/ac.jar) requires minecraft [1.20.6], but the client has minecraft 1.21.1"}
	if !reflect.DeepEqual(messages(got), want) {
		t.Errorf("got %q, want %q", messages(got), want)
	}
}

func TestCheckFollowsTheVersionSupportMatrix(t *testing.T) {
	neoforgeDep := func(r string) []Dep {
		return []Dep{{ID: "neoforge", Kind: Required, Want: must(parseMavenRange(r)), Sides: "both"}}
	}
	minecraftDep := func(r string) []Dep {
		return []Dep{{ID: "minecraft", Kind: Required, Want: must(parseMavenRange(r)), Sides: "both"}}
	}
	cases := []struct {
		name   string
		loader Loader
		deps   []Dep
		ok     bool
	}{
		{"neoforge range made for 1.21 on 1.21.1", Loader{Name: "neoforge", Minecraft: "1.21.1", LoaderVersion: "21.1.268"}, neoforgeDep("[21.0,21.1]"), true},
		{"neoforge range below the matrix entry", Loader{Name: "neoforge", Minecraft: "1.21.1", LoaderVersion: "21.1.268"}, neoforgeDep("[20.4,21.0.100]"), false},
		{"minecraft 1.21.7 on 1.21.8", Loader{Name: "neoforge", Minecraft: "1.21.8", LoaderVersion: "21.8.40"}, minecraftDep("[1.21.7]"), true},
		{"minecraft 1.21 is not accepted on 1.21.8", Loader{Name: "neoforge", Minecraft: "1.21.8", LoaderVersion: "21.8.40"}, minecraftDep("[1.21]"), false},
		{"forge 1.20.1 has no minecraft entry", Loader{Name: "forge", Minecraft: "1.20.1", LoaderVersion: "47.4.0"}, minecraftDep("[1.20]"), false},
	}
	for _, c := range cases {
		mods := []Mod{{ID: "m", Version: "1", Jar: "mods/m.jar", Sides: "both", Deps: c.deps}}
		got, _ := Check(c.loader, "client", mods, nil)
		if (len(got) == 0) != c.ok {
			t.Errorf("%s: got %q, want ok=%v", c.name, messages(got), c.ok)
		}
	}
}

func TestReadJarFindsModsInALibrarysJarJar(t *testing.T) {
	neo := Loader{Name: "neoforge", Minecraft: "1.21.1", LoaderVersion: "21.1.268"}
	kff := jar(t, map[string]string{"META-INF/neoforge.mods.toml": "[[mods]]\nmodId=\"kotlinforforge\"\nversion=\"5.13.0\"\n"})
	all := jar(t, map[string]string{
		"META-INF/MANIFEST.MF":          "Manifest-Version: 1.0\nFMLModType: LIBRARY\n",
		"META-INF/jarjar/metadata.json": `{"jars":[{"path":"META-INF/jarjar/kffmod.jar"}]}`,
		"META-INF/jarjar/kffmod.jar":    string(kff),
	})
	mods := readJar(t, neo, "mods/kotlinforforge-all.jar", all)
	if len(mods) != 1 || mods[0].ID != "kotlinforforge" || !mods[0].Nested {
		t.Errorf("mods = %+v", mods)
	}
}

func TestCheckLetsFabricPickANestedCopyThatFits(t *testing.T) {
	mc := func(want string) []Dep {
		return []Dep{{ID: "minecraft", Kind: Required, Want: must(parseFabricRange(json.RawMessage(`"` + want + `"`))), Sides: "both"}}
	}
	helper := Mod{ID: "macos_input_fixes_helper", Version: "1.16", Jar: "mods/mif.jar", Sides: "both"}
	old := Mod{ID: "macos_input_fixes", Version: "1.16+1.21.11", Jar: "mods/mif.jar > META-INF/jars/old.jar", Nested: true, Sides: "both", Deps: mc("<26.1")}
	current := Mod{ID: "macos_input_fixes", Version: "1.16+26.3", Jar: "mods/mif.jar > META-INF/jars/new.jar", Nested: true, Sides: "both", Deps: mc(">=26.1")}
	loader := Loader{Name: "fabric", Minecraft: "26.1.2", LoaderVersion: "0.20.1"}
	if problems, err := Check(loader, "client", []Mod{helper, old, current}, nil); err != nil || len(problems) != 0 {
		t.Errorf("one copy fits: %q, %v", messages(problems), err)
	}
	future := current
	future.Deps = mc(">=26.3")
	problems, _ := Check(loader, "client", []Mod{helper, old, future}, nil)
	if len(problems) != 2 {
		t.Errorf("no copy fits, want both reported: %q", messages(problems))
	}
}
