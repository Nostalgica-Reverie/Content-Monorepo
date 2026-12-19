package boottest

import (
	"os"
	"path/filepath"
	"reflect"
	"testing"
)

func TestForgeInstallerURL(t *testing.T) {
	for _, tc := range []struct{ mc, loader, version, want string }{
		{"1.12.2", "forge", "14.23.5.2864", "https://maven.minecraftforge.net/net/minecraftforge/forge/1.12.2-14.23.5.2864/forge-1.12.2-14.23.5.2864-installer.jar"},
		{"1.20.1", "forge", "1.20.1-47.3.0", "https://maven.minecraftforge.net/net/minecraftforge/forge/1.20.1-47.3.0/forge-1.20.1-47.3.0-installer.jar"},
		{"1.20.1", "neoforge", "47.1.106", "https://maven.neoforged.net/releases/net/neoforged/forge/1.20.1-47.1.106/forge-1.20.1-47.1.106-installer.jar"},
		{"1.21.1", "neoforge", "21.1.268", "https://maven.neoforged.net/releases/net/neoforged/neoforge/21.1.268/neoforge-21.1.268-installer.jar"},
	} {
		got, err := forgeInstallerURL(tc.mc, tc.loader, tc.version)
		if err != nil || got != tc.want {
			t.Errorf("forgeInstallerURL(%q, %q, %q) = %q, %v", tc.mc, tc.loader, tc.version, got, err)
		}
	}
	if _, err := forgeInstallerURL("1.20.1", "quilt", "0.26.0"); err == nil {
		t.Error("forgeInstallerURL accepted quilt")
	}
}

func TestForgeServerLaunch(t *testing.T) {
	touch := func(path string) {
		t.Helper()
		if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(path, nil, 0o644); err != nil {
			t.Fatal(err)
		}
	}

	modern := t.TempDir()
	touch(filepath.Join(modern, "libraries", "net", "neoforged", "neoforge", "21.1.268", "unix_args.txt"))
	touch(filepath.Join(modern, "run.sh"))
	if got, err := forgeServerLaunch(modern); err != nil || !reflect.DeepEqual(got, []string{"@libraries/net/neoforged/neoforge/21.1.268/unix_args.txt"}) {
		t.Errorf("modern = %v, %v", got, err)
	}

	legacy := t.TempDir()
	touch(filepath.Join(legacy, "forge-1.12.2-14.23.5.2864.jar"))
	touch(filepath.Join(legacy, "forge-1.12.2-14.23.5.2864-installer.jar"))
	touch(filepath.Join(legacy, "minecraft_server.1.12.2.jar"))
	if got, err := forgeServerLaunch(legacy); err != nil || !reflect.DeepEqual(got, []string{"-jar", "forge-1.12.2-14.23.5.2864.jar"}) {
		t.Errorf("legacy = %v, %v", got, err)
	}

	if _, err := forgeServerLaunch(t.TempDir()); err == nil {
		t.Error("an empty instance has a launch")
	}
}
