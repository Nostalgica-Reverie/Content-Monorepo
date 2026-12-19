package boottest

import (
	"archive/zip"
	"context"
	"fmt"
	"os"
	"os/exec"
	"path"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
	"syscall"
)

const (
	forgeMaven    = "https://maven.minecraftforge.net"
	neoforgeMaven = "https://maven.neoforged.net/releases"
)

// loaderArtifactVersion is the version a Forge-family loader's Maven artifacts use: Forge, and
// NeoForge for 1.20.1, prefix the Minecraft version.
func loaderArtifactVersion(mc, loader, version string) string {
	if (loader == "forge" || mc == "1.20.1") && !strings.HasPrefix(version, mc+"-") {
		return mc + "-" + version
	}
	return version
}

func forgeInstallerURL(mc, loader, version string) (string, error) {
	full := loaderArtifactVersion(mc, loader, version)
	switch {
	case loader == "forge":
		return fmt.Sprintf("%s/net/minecraftforge/forge/%s/forge-%s-installer.jar", forgeMaven, full, full), nil
	case loader == "neoforge" && mc == "1.20.1":
		return fmt.Sprintf("%s/net/neoforged/forge/%s/forge-%s-installer.jar", neoforgeMaven, full, full), nil
	case loader == "neoforge":
		return fmt.Sprintf("%s/net/neoforged/neoforge/%s/neoforge-%s-installer.jar", neoforgeMaven, full, full), nil
	}
	return "", fmt.Errorf("no server installer for loader %q", loader)
}

// loaderKey names a non-Fabric loader version's shared server caches and warm marker.
func loaderKey(loader, mc, version string) string {
	return loader + "-" + mc + "-" + version
}

// testServerForge boots a Forge or NeoForge dedicated server installed by the loader's own installer.
func (t *tester) testServerForge(ctx context.Context, pack string, archive *zip.Reader, index *MrpackIndex, version *Profile, loader, loaderVersion string, keep bool) (Result, string, *liveServer, error) {
	mc := version.ID
	instance := filepath.Join(t.work, pack, "server")
	if err := mkdirNew(instance); err != nil {
		return Result{}, "", nil, err
	}
	if err := t.installPack(ctx, archive, index, "server", instance); err != nil {
		return Result{}, "", nil, err
	}
	url, err := forgeInstallerURL(mc, loader, loaderVersion)
	if err != nil {
		return Result{}, "", nil, err
	}
	installer := filepath.Join(t.cache, "forge-installers", path.Base(url))
	if err := t.dl.Fetch(ctx, Job{URLs: []string{url}, Dest: installer}); err != nil {
		return Result{}, "", nil, err
	}
	java, err := t.serverJava(ctx, pack, mc, loader, loaderVersion, version.JavaVersion.MajorVersion)
	if err != nil {
		return Result{}, "", nil, err
	}
	key := loaderKey(loader, mc, loaderVersion)
	if err := linkCache(instance, "libraries", filepath.Join(t.cache, "forge-server", key, "libraries")); err != nil {
		return Result{}, "", nil, err
	}
	unlock := t.lockKey(key)
	err = t.runInstaller(ctx, java, installer, instance, filepath.Join(t.work, pack, "server-install.log"))
	unlock()
	if err != nil {
		return Result{}, "", nil, err
	}
	t.markWarmKey(key, filepath.Join("forge-server", key))
	launch, err := forgeServerLaunch(instance)
	if err != nil {
		return Result{}, "", nil, err
	}
	port, err := writeServerFiles(instance)
	if err != nil {
		return Result{}, "", nil, err
	}
	cmd := append([]string{java, "-Xmx" + t.opts.serverMemory, "-Djava.awt.headless=true"}, launch...)
	cmd = append(cmd, "nogui")
	return t.bootServer(ctx, pack, instance, port, cmd, map[string]*regexp.Regexp{"ready": serverReady}, keep, nil)
}

// serverJava is the Java to install and run a Forge-family server with. LaunchWrapper-era Forge
// needs exactly Java 8; PortableMC's Mojang runtime supplies one when the host has none.
func (t *tester) serverJava(ctx context.Context, pack, mc, loader, loaderVersion string, major int) (string, error) {
	mojang := func() []string {
		javas, _ := filepath.Glob(filepath.Join(t.cache, portablemcDir, "jvm", "*", "bin", "java"))
		return javas
	}
	if java, err := findJavaExact(major, mojang()); err == nil {
		return java, nil
	} else if !legacyMinecraft(mc) {
		return findJava(major)
	}
	if _, _, err := t.portablemcPrepare(ctx, pack, mc, loader, loaderVersion); err != nil {
		return "", err
	}
	return findJavaExact(major, mojang())
}

// runInstaller runs `--installServer` into instance, failing with the end of its log.
func (t *tester) runInstaller(ctx context.Context, java, installer, instance, logPath string) error {
	fmt.Fprintf(t.w(), "installing the server with %s\n", filepath.Base(installer))
	logFile, err := os.Create(logPath)
	if err != nil {
		return err
	}
	defer logFile.Close()
	cmd := exec.CommandContext(ctx, java, "-Djava.awt.headless=true", "-jar", installer, "--installServer", instance)
	cmd.Dir = instance
	cmd.Stdout, cmd.Stderr = logFile, logFile
	cmd.SysProcAttr = &syscall.SysProcAttr{Setsid: true}
	cmd.Cancel = func() error { return syscall.Kill(-cmd.Process.Pid, syscall.SIGKILL) }
	cmd.WaitDelay = killGrace
	if err := cmd.Run(); err != nil {
		return fmt.Errorf("%s failed (%v); last lines of %s:\n%s", filepath.Base(installer), err, logPath, logTail40(logPath))
	}
	return nil
}

// forgeServerLaunch is what follows `java` to start an installed server: the installer's argument
// file on 1.17+, else the server jar it wrote.
func forgeServerLaunch(instance string) ([]string, error) {
	argFiles, _ := filepath.Glob(filepath.Join(instance, "libraries", "net", "*", "*", "*", "unix_args.txt"))
	if len(argFiles) == 1 {
		rel, err := filepath.Rel(instance, argFiles[0])
		if err != nil {
			return nil, err
		}
		return []string{"@" + rel}, nil
	}
	if len(argFiles) > 1 {
		return nil, fmt.Errorf("several server argument files: %s", strings.Join(argFiles, ", "))
	}
	var jars []string
	for _, pattern := range []string{"forge-*.jar", "neoforge-*.jar"} {
		found, _ := filepath.Glob(filepath.Join(instance, pattern))
		for _, jar := range found {
			if !strings.HasSuffix(jar, "-installer.jar") {
				jars = append(jars, jar)
			}
		}
	}
	sort.Strings(jars)
	if len(jars) != 1 {
		return nil, fmt.Errorf("the installer left %d server jars in %s, want 1", len(jars), instance)
	}
	return []string{"-jar", filepath.Base(jars[0])}, nil
}

func logTail40(logPath string) string {
	lines, _ := readLines(logPath)
	if len(lines) > 40 {
		lines = lines[len(lines)-40:]
	}
	return strings.Join(lines, "\n")
}
