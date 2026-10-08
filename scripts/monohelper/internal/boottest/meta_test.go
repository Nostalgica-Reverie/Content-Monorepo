package boottest

import (
	"encoding/json"
	"os"
	"path/filepath"
	"reflect"
	"testing"
)

// Expected values below were produced by running the same inputs through the original Python boot_test.py.

func TestAllowed(t *testing.T) {
	cases := []struct {
		rules string
		want  bool
	}{
		{`null`, true},
		{`[]`, true},
		{`[{"action":"allow"}]`, true},
		{`[{"action":"allow"},{"action":"disallow","os":{"name":"osx"}}]`, true},
		{`[{"action":"allow","os":{"name":"linux"}}]`, true},
		{`[{"action":"allow","os":{"name":"windows"}}]`, false},
		{`[{"action":"allow","os":{"arch":"x86"}}]`, false},
		{`[{"action":"allow","features":{"is_demo_user":true}}]`, false},
		{`[{"action":"allow","features":{"is_quick_play_singleplayer":true}}]`, true},
		{`[{"action":"allow","features":{"has_custom_resolution":false}}]`, true},
		{`[{"action":"disallow"}]`, false},
	}
	if arch != "x86_64" {
		t.Skip("expectations were generated for x86_64")
	}
	features := map[string]bool{"is_quick_play_singleplayer": true}
	for _, c := range cases {
		var rules []Rule
		if err := json.Unmarshal([]byte(c.rules), &rules); err != nil {
			t.Fatal(err)
		}
		if got := allowed(rules, features); got != c.want {
			t.Errorf("allowed(%s) = %v, want %v", c.rules, got, c.want)
		}
	}
}

func TestMavenPath(t *testing.T) {
	for name, want := range map[string]string{
		"net.fabricmc:fabric-loader:0.16.10":  "net/fabricmc/fabric-loader/0.16.10/fabric-loader-0.16.10.jar",
		"org.lwjgl:lwjgl:3.3.3:natives-linux": "org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3-natives-linux.jar",
		"a.b.c:d:1:x:y":                       "a/b/c/d/1/d-1-x.jar",
	} {
		if got, err := mavenPath(name); err != nil || got != want {
			t.Errorf("mavenPath(%q) = %q, %v; want %q", name, got, err, want)
		}
	}
	if _, err := mavenPath("too:short"); err == nil {
		t.Error("mavenPath accepted a name without a version")
	}
}

func TestExpand(t *testing.T) {
	var args []Argument
	raw := `["--username","${auth_player_name}","${unknown}","x${version_name}y",
		{"rules":[{"action":"allow","features":{"is_quick_play_singleplayer":true}}],"value":["--quickPlaySingleplayer","${quickPlaySingleplayer}"]},
		{"rules":[{"action":"allow","features":{"is_demo_user":true}}],"value":"--demo"},
		{"rules":[{"action":"allow","os":{"name":"linux"}}],"value":"-Dlinux=${auth_xuid}"}]`
	if err := json.Unmarshal([]byte(raw), &args); err != nil {
		t.Fatal(err)
	}
	got := expand(args, map[string]bool{"is_quick_play_singleplayer": true}, map[string]string{
		"auth_player_name": "BootTest", "version_name": "fabric-1.21", "quickPlaySingleplayer": "boot-test", "auth_xuid": "0",
	})
	want := []string{"--username", "BootTest", "${unknown}", "xfabric-1.21y", "--quickPlaySingleplayer", "boot-test", "-Dlinux=0"}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("expand = %q\nwant     %q", got, want)
	}
}

func TestLibrariesChildWins(t *testing.T) {
	var child, parent Profile
	mustUnmarshal(t, `{"libraries":[
		{"name":"org.ow2.asm:asm:9.7","url":"https://maven.fabricmc.net/","sha1":"aaa"},
		{"name":"net.fabricmc:intermediary:1.21","url":"https://maven.fabricmc.net"},
		{"name":"org.lwjgl:lwjgl:3.3.3:natives-linux","downloads":{"classifiers":{}}}]}`, &child)
	mustUnmarshal(t, `{"libraries":[
		{"name":"org.ow2.asm:asm:9.6","downloads":{"artifact":{"path":"org/ow2/asm/asm/9.6/asm-9.6.jar","url":"https://libraries.minecraft.net/org/ow2/asm/asm/9.6/asm-9.6.jar","sha1":"bbb"}}},
		{"name":"org.lwjgl:lwjgl:3.3.3:natives-linux","downloads":{"artifact":{"path":"p","url":"u","sha1":"s"}}},
		{"name":"org.lwjgl:lwjgl:3.3.3","downloads":{"artifact":{"path":"org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3.jar","url":"https://libraries.minecraft.net/x.jar","sha1":"ccc"}}},
		{"name":"com.mojang:empty:1","downloads":{"artifact":{}}},
		{"name":"com.mojang:osx-only:1","rules":[{"action":"allow","os":{"name":"osx"}}],"downloads":{"artifact":{"path":"q","url":"v","sha1":"t"}}},
		{"name":"com.mojang:plain:2"}]}`, &parent)
	got, err := libraries("/cache", []*Profile{&child, &parent})
	if err != nil {
		t.Fatal(err)
	}
	want := []Job{
		{URLs: []string{"https://maven.fabricmc.net/org/ow2/asm/asm/9.7/asm-9.7.jar"}, Dest: "/cache/libraries/org/ow2/asm/asm/9.7/asm-9.7.jar", SHA1: "aaa"},
		{URLs: []string{"https://maven.fabricmc.net/net/fabricmc/intermediary/1.21/intermediary-1.21.jar"}, Dest: "/cache/libraries/net/fabricmc/intermediary/1.21/intermediary-1.21.jar"},
		{URLs: []string{"https://libraries.minecraft.net/x.jar"}, Dest: "/cache/libraries/org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3.jar", SHA1: "ccc"},
		{URLs: []string{"https://libraries.minecraft.net/com/mojang/plain/2/plain-2.jar"}, Dest: "/cache/libraries/com/mojang/plain/2/plain-2.jar"},
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("libraries =\n%+v\nwant\n%+v", got, want)
	}
}

func TestSetProperties(t *testing.T) {
	dir := t.TempDir()
	path := filepath.Join(dir, "server.properties")
	writeFile(t, path, "#comment\nserver-port = 25565\nmotd=hi\nserver-port=1\r\nonline-mode=true")
	err := setProperties(path, [][2]string{{"online-mode", "false"}, {"server-port", "4242"}, {"level-name", "world"}, {"enable-rcon", "false"}})
	if err != nil {
		t.Fatal(err)
	}
	assertFile(t, path, "#comment\nserver-port=4242\nmotd=hi\nserver-port=1\nonline-mode=false\nlevel-name=world\nenable-rcon=false\n")

	fresh := filepath.Join(dir, "new.properties")
	if err := setProperties(fresh, [][2]string{{"serverJar", "/x/y.jar"}}); err != nil {
		t.Fatal(err)
	}
	assertFile(t, fresh, "serverJar=/x/y.jar\n")
}

func TestSetOptions(t *testing.T) {
	dir := t.TempDir()
	wanted := "onboardAccessibility:false\ntutorialStep:none\njoinedFirstServer:true\nskipMultiplayerWarning:true\npauseOnLostFocus:false\nnarrator:0\nrenderDistance:6\nsimulationDistance:5\n"
	path := filepath.Join(dir, "options.txt")
	writeFile(t, path, "lang:en_us\nrenderDistance:12\nnarrator : 1\nfov:0.5\n")
	if err := setOptions(path); err != nil {
		t.Fatal(err)
	}
	assertFile(t, path, "lang:en_us\nnarrator : 1\nfov:0.5\n"+wanted)

	fresh := filepath.Join(dir, "none.txt")
	if err := setOptions(fresh); err != nil {
		t.Fatal(err)
	}
	assertFile(t, fresh, wanted)
}

func TestOfflineUUID(t *testing.T) {
	if got, want := offlineUUID("BootTest"), "7b90daab686e3656b055db6ffe0bfab3"; got != want {
		t.Errorf("offlineUUID = %s, want %s", got, want)
	}
}

func TestPyFloat(t *testing.T) {
	for in, want := range map[float64]string{30: "30.0", 2.5: "2.5", 0: "0.0", 45.25: "45.25"} {
		if got := pyFloat(in); got != want {
			t.Errorf("pyFloat(%v) = %q, want %q", in, got, want)
		}
	}
}

func TestSafeJoin(t *testing.T) {
	for _, rel := range []string{"mods/a.jar", "config/x/../y.toml"} {
		if _, err := safeJoin("/inst", rel); err != nil {
			t.Errorf("safeJoin(%q) = %v", rel, err)
		}
	}
	for _, rel := range []string{"../escape", "mods/../../escape", "/etc/passwd"} {
		if _, err := safeJoin("/inst", rel); err == nil {
			t.Errorf("safeJoin(%q) allowed an escape", rel)
		}
	}
}

func mustUnmarshal(t *testing.T, data string, v any) {
	t.Helper()
	if err := json.Unmarshal([]byte(data), v); err != nil {
		t.Fatal(err)
	}
}

func writeFile(t *testing.T, path, text string) {
	t.Helper()
	if err := os.WriteFile(path, []byte(text), 0o644); err != nil {
		t.Fatal(err)
	}
}

func assertFile(t *testing.T, path, want string) {
	t.Helper()
	got, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	if string(got) != want {
		t.Errorf("%s =\n%q\nwant\n%q", filepath.Base(path), got, want)
	}
}
