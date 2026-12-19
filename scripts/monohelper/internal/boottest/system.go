package boottest

import (
	"bufio"
	"context"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"sort"
	"strconv"
	"strings"
	"syscall"
	"time"
)

// libraryDirs is where software GL/Vulkan and the X client libraries LWJGL dlopen may live:
// NixOS, Nixery's symlinked root, then FHS distros.
var libraryDirs = []string{"/run/opengl-driver/lib", "/lib", "/usr/lib64", "/usr/lib/x86_64-linux-gnu", "/usr/lib"}

var javaVersion = regexp.MustCompile(`version "(\d+)(?:\.(\d+))?`)

func javaMajor(java string) int {
	var stderr strings.Builder
	cmd := exec.Command(java, "-version")
	cmd.Stderr = &stderr
	_ = cmd.Run()
	m := javaVersion.FindStringSubmatch(stderr.String())
	if m == nil {
		return 0
	}
	if m[1] == "1" {
		n, _ := strconv.Atoi(m[2])
		return n
	}
	n, _ := strconv.Atoi(m[1])
	return n
}

// findJava tries JAVA_HOME_<major>, JAVA_HOME, PATH, then installed JDKs, and returns the first
// that is new enough. The installed-JDK fallback is for the Nixery image, where JAVA_HOME is unset
// and `java` is not on PATH (nixpkgs' openjdk ships `bin` as a symlink to `lib/openjdk/bin`).
func findJava(major int) (string, error) {
	return pickJava(major, false, nil)
}

// findJavaExact returns a Java of exactly this major version, also trying the runner's
// JAVA_HOME_<major>_X64 and the extra candidates (such as PortableMC's Mojang runtimes).
func findJavaExact(major int, extra []string) (string, error) {
	if home := os.Getenv(fmt.Sprintf("JAVA_HOME_%d_X64", major)); home != "" {
		extra = append([]string{filepath.Join(home, "bin", "java")}, extra...)
	}
	return pickJava(major, true, extra)
}

func pickJava(major int, exact bool, extra []string) (string, error) {
	var javas []string
	for _, home := range []string{os.Getenv(fmt.Sprintf("JAVA_HOME_%d", major)), os.Getenv("JAVA_HOME")} {
		if home != "" {
			javas = append(javas, filepath.Join(home, "bin", "java"))
		}
	}
	if java, err := exec.LookPath("java"); err == nil {
		javas = append(javas, java)
	}
	for _, pattern := range []string{"/nix/store/*-openjdk-*/bin/java", "/usr/lib/jvm/*/bin/java"} {
		installed, _ := filepath.Glob(pattern)
		javas = append(javas, installed...)
	}
	javas = append(javas, extra...)
	var tried []string
	seen := map[string]bool{}
	for _, java := range javas {
		if seen[java] {
			continue
		}
		seen[java] = true
		if syscall.Access(java, 1) != nil { // X_OK
			continue
		}
		found := javaMajor(java)
		if found == major || (!exact && found > major) {
			return java, nil
		}
		tried = append(tried, fmt.Sprintf("%s (Java %d)", java, found))
	}
	detail := ""
	if len(tried) > 0 {
		detail = "; tried " + strings.Join(tried, ", ")
	}
	if exact {
		return "", fmt.Errorf("no Java %d found (set JAVA_HOME_%d or put it on PATH)%s", major, major, detail)
	}
	return "", fmt.Errorf("no Java %d+ found (set JAVA_HOME_%d or put it on PATH)%s", major, major, detail)
}

// virtualDisplay starts Xvfb and returns its display and a stop function; without Xvfb it falls
// back to an existing DISPLAY.
func virtualDisplay(ctx context.Context, logPath string) (string, func(), error) {
	xvfb, err := exec.LookPath("Xvfb")
	if err != nil {
		if display := os.Getenv("DISPLAY"); display != "" {
			fmt.Printf("Xvfb is not on PATH; using DISPLAY=%s\n", display)
			return display, func() {}, nil
		}
		return "", nil, errors.New("Xvfb is not on PATH and no DISPLAY is set")
	}
	log, err := os.Create(logPath)
	if err != nil {
		return "", nil, err
	}
	defer log.Close()
	read, write, err := os.Pipe()
	if err != nil {
		return "", nil, err
	}
	defer read.Close()
	cmd := exec.Command(xvfb, "-displayfd", "3", "-screen", "0", "1280x720x24", "-nolisten", "tcp", "+extension", "GLX")
	cmd.Stdout, cmd.Stderr, cmd.ExtraFiles = log, log, []*os.File{write}
	err = cmd.Start()
	write.Close()
	if err != nil {
		return "", nil, err
	}
	exited := make(chan struct{})
	go func() { cmd.Wait(); close(exited) }()
	stop := func() {
		cmd.Process.Signal(syscall.SIGTERM)
		select {
		case <-exited:
		case <-time.After(10 * time.Second):
			cmd.Process.Kill()
			<-exited
		}
	}

	// Xvfb writes the display number once it accepts clients.
	line := make(chan string, 1)
	go func() {
		s, _ := bufio.NewReader(read).ReadString('\n')
		line <- strings.TrimSpace(s)
	}()
	select {
	case number := <-line:
		if number == "" {
			<-exited
			text, _ := os.ReadFile(logPath)
			return "", nil, fmt.Errorf("Xvfb failed to start:\n%s", text)
		}
		return ":" + number, stop, nil
	case <-ctx.Done():
		stop()
		return "", nil, ctx.Err()
	}
}

// headlessEnv forces Mesa's software renderers, points the loader at them, and gives OpenAL its
// null device so the sound engine (and sound mods) start without audio hardware.
// BOOT_TEST_LIBRARY_PATH adds library directories for hosts where they aren't in a standard place.
func headlessEnv(display string) []string {
	env := map[string]string{}
	for _, kv := range os.Environ() {
		if k, v, ok := strings.Cut(kv, "="); ok {
			env[k] = v
		}
	}
	for k, v := range map[string]string{
		"DISPLAY":                   display,
		"LIBGL_ALWAYS_SOFTWARE":     "1",
		"GALLIUM_DRIVER":            "llvmpipe",
		"__GLX_VENDOR_LIBRARY_NAME": "mesa",
		"ALSOFT_DRIVERS":            "null",
	} {
		env[k] = v
	}
	// llvmpipe otherwise starts a render thread per host core in every client running at once.
	if _, ok := env["LP_NUM_THREADS"]; !ok {
		env["LP_NUM_THREADS"] = strconv.Itoa(clientCores)
	}
	// Minecraft 26.4 opens its window with SDL, which finds no matching GLX visual on Xvfb; EGL works.
	if _, ok := env["SDL_VIDEO_FORCE_EGL"]; !ok {
		env["SDL_VIDEO_FORCE_EGL"] = "1"
	}
	dirs := nonEmpty(strings.Split(os.Getenv("BOOT_TEST_LIBRARY_PATH"), ":"))
	for _, d := range libraryDirs {
		if _, err := os.Stat(filepath.Join(d, "libGL.so.1")); err == nil {
			dirs = append(dirs, d)
		}
	}
	env["LD_LIBRARY_PATH"] = strings.Join(dedupe(append(append([]string{}, dirs...), nonEmpty(strings.Split(env["LD_LIBRARY_PATH"], ":"))...)), ":")
	setDefault := func(k, v string) {
		if _, ok := env[k]; !ok {
			env[k] = v
		}
	}
	for _, d := range dirs {
		if info, err := os.Stat(filepath.Join(d, "dri")); err == nil && info.IsDir() {
			setDefault("LIBGL_DRIVERS_PATH", filepath.Join(d, "dri"))
		}
		icds, _ := filepath.Glob(filepath.Join(filepath.Dir(d), "share", "vulkan", "icd.d", "lvp_icd*.json"))
		if len(icds) > 0 {
			sort.Strings(icds)
			setDefault("VK_DRIVER_FILES", strings.Join(icds, ":"))
			setDefault("VK_ICD_FILENAMES", env["VK_DRIVER_FILES"])
		}
	}
	out := make([]string, 0, len(env))
	for k, v := range env {
		out = append(out, k+"="+v)
	}
	sort.Strings(out)
	return out
}

func nonEmpty(items []string) []string {
	var out []string
	for _, s := range items {
		if s != "" {
			out = append(out, s)
		}
	}
	return out
}

func dedupe(items []string) []string {
	seen := map[string]bool{}
	var out []string
	for _, s := range items {
		if !seen[s] {
			seen[s] = true
			out = append(out, s)
		}
	}
	return out
}
