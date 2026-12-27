package boottest

import (
	"archive/zip"
	"context"
	"fmt"
	"io/fs"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"runtime"
	"strconv"
	"strings"
	"syscall"
	"time"

	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/release"
)

const (
	launcherBuiltin    = "builtin"
	launcherPortablemc = "portablemc"

	// portablemcDir is PortableMC's main dir: versions, libraries, assets, natives and Mojang JVMs.
	portablemcDir = "portablemc"
	// portablemcUsed is touched on every use; pruneCache drops the whole main dir once it goes stale.
	portablemcUsed = ".used"
)

// PortableMC re-renders log4j events as `[time] [thread] [LEVEL] message`, without the `]: `
// the builtin launcher's patterns anchor on.
var (
	portablemcJoined = regexp.MustCompile(`\b` + player + ` joined the game`)
	portablemcLoaded = regexp.MustCompile(`\bSound engine started`)
	// Legacy Forge starts the sound engine before mods finish loading; this line comes after.
	legacyForgeLoaded = regexp.MustCompile(`\bForge Mod Loader has successfully loaded \d+ mods`)
)

// loadedPattern is the line that means the client reached the title screen.
func loadedPattern(mc, loader string) *regexp.Regexp {
	if loader == "forge" && legacyMinecraft(mc) {
		return legacyForgeLoaded
	}
	return portablemcLoaded
}

// legacyMinecraft reports a 1.12.2-or-older release, the LaunchWrapper era of Forge.
func legacyMinecraft(mc string) bool {
	minor, ok := minorVersion(mc)
	return ok && minor <= 12
}

// minorVersion is N of a 1.N[.x] release.
func minorVersion(mc string) (int, bool) {
	rest, ok := strings.CutPrefix(mc, "1.")
	if !ok {
		return 0, false
	}
	minor, _, _ := strings.Cut(rest, ".")
	n, err := strconv.Atoi(minor)
	return n, err == nil
}

// mrpackLoaders maps modrinth.index.json dependency keys to PortableMC loader names, Fabric first
// so a Fabric pack keeps the builtin path's behaviour.
var mrpackLoaders = []struct{ key, name, title string }{
	{"fabric-loader", "fabric", "Fabric Loader"},
	{"quilt-loader", "quilt", "Quilt Loader"},
	{"forge", "forge", "Forge"},
	{"neoforge", "neoforge", "NeoForge"},
}

// packLoader returns the pack's loader name, version and display title; name is "" without one.
func packLoader(deps map[string]string) (name, version, title string) {
	for _, l := range mrpackLoaders {
		if v, ok := deps[l.key]; ok {
			return l.name, v, l.title
		}
	}
	return "", "", ""
}

// portablemcVersion is PortableMC's `start` version for a loader pinned to an exact release.
func portablemcVersion(mc, loader, version string) (string, error) {
	switch loader {
	case "fabric", "quilt":
		return loader + ":" + mc + ":" + version, nil
	case "forge", "neoforge":
		return loader + "::" + loaderArtifactVersion(mc, loader, version), nil
	}
	return "", fmt.Errorf("PortableMC has no loader %q", loader)
}

// portablemc fetches the pinned PortableMC CLI into the cache and returns its path.
func (t *tester) portablemc() (string, error) {
	if runtime.GOOS != "linux" || runtime.GOARCH != "amd64" {
		return "", fmt.Errorf("PortableMC is only pinned for linux/amd64, not %s/%s", runtime.GOOS, runtime.GOARCH)
	}
	if err := os.MkdirAll(t.cache, 0o755); err != nil {
		return "", err
	}
	spec := release.PortablemcSpec(filepath.Join(t.cache, "portablemc-cli"))
	if _, err := spec.Fetch(); err != nil {
		return "", fmt.Errorf("fetching PortableMC: %w", err)
	}
	return filepath.Join(spec.Out, spec.Binary), nil
}

// testClientPortablemc lets PortableMC launch the client under Xvfb. Its exit code is ignored,
// as the builtin path's is: the log, the crash reports and the process staying up decide. With a
// live server it joins it; without one (the server stage failed or is off) it stops at the title screen.
func (t *tester) testClientPortablemc(ctx context.Context, pack string, archive *zip.Reader, index *MrpackIndex, mc, loader, loaderVersion string, live *liveServer) (Result, error) {
	instance := filepath.Join(t.work, pack, "client")
	if err := mkdirNew(instance); err != nil {
		return Result{}, err
	}
	if err := t.installPack(ctx, archive, index, "client", instance); err != nil {
		return Result{}, err
	}
	if err := setOptions(filepath.Join(instance, "options.txt")); err != nil {
		return Result{}, err
	}
	if loader == "fabric" {
		if err := linkFabricClientCache(instance, t.cache); err != nil {
			return Result{}, err
		}
	}

	// Installed first, so a loader that won't install is a harness failure, not a game that never started.
	bin, version, err := t.portablemcPrepare(ctx, pack, mc, loader, loaderVersion)
	if err != nil {
		return Result{}, err
	}
	args := []string{
		"--main-dir", filepath.Join(t.cache, portablemcDir),
		"start", version,
		"--mc-dir", instance,
		// Natives per pack: parallel launches of one version would otherwise unpack into one dir.
		"--bin-dir", filepath.Join(instance, "natives"),
		"-u", player,
		"-i", offlineUUID(player),
		"--jvm-arg=-Xmx" + t.opts.clientMemory + ",-Djava.awt.headless=true",
	}
	var server *Game
	if live != nil {
		args = append(args, "--join-server", "127.0.0.1", "--join-server-port", strconv.Itoa(live.port))
		server = live.game
	}
	result, err := t.runClient(ctx, pack, instance, append([]string{bin}, args...),
		map[string]*regexp.Regexp{"joined": portablemcJoined, "loaded": loadedPattern(mc, loader)}, live != nil, server)
	if err == nil && live == nil && t.opts.server && result.Status == "pass" {
		result.Detail += "; no server to join"
	}
	return result, err
}

// portablemcPrepare fetches PortableMC and installs the version into the shared main dir. Packs
// install one at a time, since PortableMC doesn't lock the files it downloads.
func (t *tester) portablemcPrepare(ctx context.Context, pack, mc, loader, loaderVersion string) (bin, version string, err error) {
	unlock := t.lockInstalls()
	defer unlock()
	if bin, err = t.portablemc(); err != nil {
		return "", "", err
	}
	if version, err = portablemcVersion(mc, loader, loaderVersion); err != nil {
		return "", "", err
	}
	args := []string{"--main-dir", filepath.Join(t.cache, portablemcDir), "start", version, "--dry"}
	return bin, version, t.portablemcInstall(ctx, bin, version, args, filepath.Join(t.work, pack, "client-install.log"))
}

// portablemcInstall runs a `start --dry`, which installs the version without launching it.
func (t *tester) portablemcInstall(ctx context.Context, bin, version string, args []string, logPath string) error {
	if err := os.MkdirAll(filepath.Join(t.cache, portablemcDir), 0o755); err != nil {
		return err
	}
	if err := os.WriteFile(filepath.Join(t.cache, portablemcDir, portablemcUsed), nil, 0o644); err != nil {
		return err
	}
	logFile, err := os.Create(logPath)
	if err != nil {
		return err
	}
	defer logFile.Close()
	cmd := exec.CommandContext(ctx, bin, args...)
	cmd.Stdout, cmd.Stderr = logFile, logFile
	// Its own group, so cancelling also stops a Forge installer it started.
	cmd.SysProcAttr = &syscall.SysProcAttr{Setsid: true}
	cmd.Cancel = func() error { return syscall.Kill(-cmd.Process.Pid, syscall.SIGKILL) }
	cmd.WaitDelay = killGrace
	fmt.Fprintf(t.w(), "installing %s with PortableMC\n", version)
	if err := cmd.Run(); err != nil {
		return fmt.Errorf("PortableMC could not install %s (%v); last lines of %s:\n%s", version, err, logPath, logTail40(logPath))
	}
	return nil
}

// linkFabricClientCache shares only .fabric/remappedJars: the rest of .fabric is per pack, so
// parallel clients never write the same files.
func linkFabricClientCache(instance, cache string) error {
	if err := os.MkdirAll(filepath.Join(instance, ".fabric"), 0o755); err != nil {
		return err
	}
	return linkCache(instance, filepath.Join(".fabric", "remappedJars"), filepath.Join(cache, "fabric-data", "client", "remappedJars"))
}

// prunePortablemc removes PortableMC's main dir whole once no run has used it for pruneDays:
// pruning single files could leave an install it believes complete.
func (t *tester) prunePortablemc(cutoff time.Time) int64 {
	dir := filepath.Join(t.cache, portablemcDir)
	info, err := os.Stat(filepath.Join(dir, portablemcUsed))
	if err != nil || !info.ModTime().Before(cutoff) {
		return 0
	}
	var size int64
	filepath.WalkDir(dir, func(path string, d fs.DirEntry, err error) error {
		if err == nil && d.Type().IsRegular() {
			if info, err := d.Info(); err == nil {
				size += info.Size()
			}
		}
		return nil
	})
	if os.RemoveAll(dir) != nil {
		return 0
	}
	return size
}
