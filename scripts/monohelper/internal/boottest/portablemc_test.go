package boottest

import (
	"os"
	"path/filepath"
	"regexp"
	"testing"
	"time"
)

func TestPackLoader(t *testing.T) {
	for _, tc := range []struct {
		deps                 map[string]string
		name, version, title string
	}{
		{map[string]string{"minecraft": "1.21.1", "fabric-loader": "0.16.5"}, "fabric", "0.16.5", "Fabric Loader"},
		{map[string]string{"minecraft": "1.20.1", "quilt-loader": "0.26.0"}, "quilt", "0.26.0", "Quilt Loader"},
		{map[string]string{"minecraft": "1.12.2", "forge": "14.23.5.2860"}, "forge", "14.23.5.2860", "Forge"},
		{map[string]string{"minecraft": "1.21.1", "neoforge": "21.1.77"}, "neoforge", "21.1.77", "NeoForge"},
		{map[string]string{"minecraft": "1.21.1", "neoforge": "21.1.77", "fabric-loader": "0.16.5"}, "fabric", "0.16.5", "Fabric Loader"},
		{map[string]string{"minecraft": "1.21.1"}, "", "", ""},
	} {
		name, version, title := packLoader(tc.deps)
		if name != tc.name || version != tc.version || title != tc.title {
			t.Errorf("packLoader(%v) = %q, %q, %q; want %q, %q, %q", tc.deps, name, version, title, tc.name, tc.version, tc.title)
		}
	}
}

func TestPortablemcVersion(t *testing.T) {
	for _, tc := range []struct{ mc, loader, version, want string }{
		{"1.21.1", "fabric", "0.16.5", "fabric:1.21.1:0.16.5"},
		{"1.20.1", "quilt", "0.26.0", "quilt:1.20.1:0.26.0"},
		{"1.12.2", "forge", "14.23.5.2860", "forge::1.12.2-14.23.5.2860"},
		{"1.20.1", "forge", "1.20.1-47.3.0", "forge::1.20.1-47.3.0"},
		{"1.21.1", "neoforge", "21.1.77", "neoforge::21.1.77"},
		{"1.20.1", "neoforge", "47.1.106", "neoforge::1.20.1-47.1.106"},
	} {
		got, err := portablemcVersion(tc.mc, tc.loader, tc.version)
		if err != nil || got != tc.want {
			t.Errorf("portablemcVersion(%q, %q, %q) = %q, %v; want %q", tc.mc, tc.loader, tc.version, got, err, tc.want)
		}
	}
	if _, err := portablemcVersion("1.21.1", "rift", "1"); err == nil {
		t.Error("portablemcVersion accepted an unknown loader")
	}
}

func TestPortablemcPatterns(t *testing.T) {
	for _, tc := range []struct {
		name, line string
		want       bool
	}{
		{"loaded", "[12:00:01] [Sound Library Loader] [INFO] Sound engine started", true},
		{"loaded", "[12:00:01] [Sound Library Loader/INFO] [minecraft/SoundManager]: Sound engine started", true},
		{"loaded", "[12:00:01] [main] [INFO] Starting sound engine", false},
		{"joined", "[12:00:09] [Server thread] [INFO] BootTest joined the game", true},
		{"joined", "[12:00:09] [Server thread/INFO]: BootTest joined the game", true},
		{"joined", "[12:00:09] [Server thread] [INFO] NotBootTest joined the game", false},
	} {
		pattern := map[string]bool{"loaded": portablemcLoaded.MatchString(tc.line), "joined": portablemcJoined.MatchString(tc.line)}[tc.name]
		if pattern != tc.want {
			t.Errorf("%s pattern on %q = %v, want %v", tc.name, tc.line, pattern, tc.want)
		}
	}
}

func TestPrunePortablemc(t *testing.T) {
	tr := &tester{cache: t.TempDir()}
	dir := filepath.Join(tr.cache, portablemcDir)
	lib := filepath.Join(dir, "libraries", "a.jar")
	if err := os.MkdirAll(filepath.Dir(lib), 0o755); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(lib, []byte("jar"), 0o644); err != nil {
		t.Fatal(err)
	}
	stamp := filepath.Join(dir, portablemcUsed)
	if err := os.WriteFile(stamp, nil, 0o644); err != nil {
		t.Fatal(err)
	}
	cutoff := time.Now().Add(-pruneDays * 24 * time.Hour)

	old := cutoff.Add(-48 * time.Hour)
	if err := os.Chtimes(lib, old, old); err != nil {
		t.Fatal(err)
	}
	if freed := tr.prunePortablemc(cutoff); freed != 0 {
		t.Fatalf("pruned a recently used dir (%d bytes)", freed)
	}
	tr.pruneCache()
	if _, err := os.Stat(lib); err != nil {
		t.Fatalf("pruneCache removed a file from a recently used dir: %v", err)
	}

	if err := os.Chtimes(stamp, old, old); err != nil {
		t.Fatal(err)
	}
	if freed := tr.prunePortablemc(cutoff); freed != 3 {
		t.Fatalf("freed %d bytes, want 3", freed)
	}
	if _, err := os.Stat(dir); !os.IsNotExist(err) {
		t.Fatalf("stale dir still there: %v", err)
	}
}

func TestLoadedPattern(t *testing.T) {
	for _, tc := range []struct {
		mc, loader string
		want       *regexp.Regexp
	}{
		{"1.12.2", "forge", legacyForgeLoaded},
		{"1.7.10", "forge", legacyForgeLoaded},
		{"1.20.1", "forge", portablemcLoaded},
		{"1.12.2", "fabric", portablemcLoaded},
		{"26.1.2", "neoforge", portablemcLoaded},
	} {
		if got := loadedPattern(tc.mc, tc.loader); got != tc.want {
			t.Errorf("loadedPattern(%q, %q) = %v, want %v", tc.mc, tc.loader, got, tc.want)
		}
	}
	if !legacyForgeLoaded.MatchString("[18:15:38] [Client thread] [INFO] Forge Mod Loader has successfully loaded 14 mods") {
		t.Error("legacyForgeLoaded misses the FML line")
	}
}
