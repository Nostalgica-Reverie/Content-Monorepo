// Package boottest boot-tests built modpacks with a dedicated-server smoke test, then the real
// client under Xvfb.
package boottest

import (
	"archive/zip"
	"context"
	"encoding/json"
	"errors"
	"flag"
	"fmt"
	"io"
	"io/fs"
	"os"
	"os/signal"
	"path/filepath"
	"regexp"
	"runtime/debug"
	"sort"
	"strconv"
	"strings"
	"syscall"
	"time"

	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/ci"
)

const (
	versionManifest = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
	assetsBase      = "https://resources.download.minecraft.net"
	mojangLibraries = "https://libraries.minecraft.net/"
	fabricMeta      = "https://meta.fabricmc.net/v2"
	userAgent       = "Reverie-Projects-monorepo-boot-test/1 (tangled.org/omoso.tngl.sh)"

	player    = "BootTest"
	world     = "boot-test"
	pruneDays = 30
)

var (
	serverReady  = regexp.MustCompile(`\]: Done \(\d`)
	clientJoined = regexp.MustCompile(`\]: ` + player + ` joined the game`)
	// The last step of the first resource reload; the title screen follows.
	clientLoaded = regexp.MustCompile(`\]: Sound engine started`)
	// Fabric logs this once the launcher has unpacked its libraries and the vanilla server.
	loaderStarted = regexp.MustCompile(`Loading Minecraft \S+ with Fabric Loader`)
)

type Result struct {
	Pack, Stage string
	Status      string // pass | fail | skip
	Detail      string
	Seconds     float64
	// For --json only: who failed ("game" or "harness"), what was tested, and the log tail and
	// crash reports of a failed game.
	Cause    string
	Inputs   map[string]string
	Excerpts []Excerpt
}

type options struct {
	server, client               bool
	serverTimeout, clientTimeout float64
	settle                       float64
	serverMemory, clientMemory   string
	keep                         bool
	jobs                         int
	memoryBudget                 string
}

type tester struct {
	opts        options
	cache, work string
	dl          *Downloader
	// out is where a pack's progress goes; nil means os.Stdout. Parallel packs each get a buffer.
	out io.Writer
}

func (t *tester) w() io.Writer {
	if t.out == nil {
		return os.Stdout
	}
	return t.out
}

func Main(args []string) (int, error) {
	root := ci.Resolve(".boot-test")
	t := &tester{cache: filepath.Join(root, "cache"), work: filepath.Join(root, "work"), dl: NewDownloader()}
	fs := flag.NewFlagSet("boot-test", flag.ContinueOnError)
	noServer := fs.Bool("no-server", false, "skip the dedicated-server test")
	noClient := fs.Bool("no-client", false, "skip the client test")
	fs.Float64Var(&t.opts.serverTimeout, "server-timeout", 600, "seconds for the server to finish booting")
	fs.Float64Var(&t.opts.clientTimeout, "client-timeout", 900, "seconds for the client to load/join")
	fs.Float64Var(&t.opts.settle, "settle", 30, "seconds the client must keep running afterwards")
	fs.StringVar(&t.opts.serverMemory, "server-memory", "3G", "server -Xmx")
	fs.StringVar(&t.opts.clientMemory, "client-memory", "4G", "client -Xmx")
	fs.BoolVar(&t.opts.keep, "keep", false, "keep instances under "+t.work)
	fs.IntVar(&t.opts.jobs, "jobs", 0, "packs to boot at once; 0 picks from free memory and cores (always 1 with the client test)")
	fs.StringVar(&t.opts.memoryBudget, "memory", "", "the runner's total RAM, e.g. 10G, which caps the automatic --jobs")
	asJSON := fs.Bool("json", false, "print a "+reportSchema+" report on stdout; progress goes to stderr")
	mrpacks, err := ci.ParseInterspersed(fs, args)
	if err != nil {
		return 2, err
	}
	// The report keeps stdout to itself: every fmt.Print below goes to stderr instead.
	reportOut := os.Stdout
	if *asJSON {
		os.Stdout = os.Stderr
		defer func() { os.Stdout = reportOut }()
	}
	t.opts.server, t.opts.client = !*noServer, !*noClient

	if len(mrpacks) == 0 {
		if mrpacks, err = builtMrpacks(); err != nil {
			return 1, err
		}
	} else {
		for i, p := range mrpacks {
			mrpacks[i] = ci.Resolve(p)
		}
	}
	if len(mrpacks) == 0 {
		fmt.Println("no built modpacks to boot-test.")
		if *asJSON {
			return 0, writeReport(reportOut, nil)
		}
		return 0, nil
	}

	// SIGINT/SIGTERM cancel downloads and waits; deferred kills then stop every game's process group.
	ctx, cancel := context.WithCancelCause(context.Background())
	defer cancel(nil)
	signals := make(chan os.Signal, 1)
	signal.Notify(signals, syscall.SIGINT, syscall.SIGTERM)
	defer signal.Stop(signals)
	caught := make(chan syscall.Signal, 1)
	go func() {
		sig := (<-signals).(syscall.Signal)
		caught <- sig
		cancel(fmt.Errorf("received %s", sig))
	}()

	results := t.testAll(ctx, mrpacks)
	t.pruneCache()

	fmt.Println("\n=== boot test summary")
	failed := false
	for _, r := range results {
		fmt.Printf("%-4s  %s  %s  %s\n", strings.ToUpper(r.Status), r.Pack, r.Stage, r.Detail)
		failed = failed || r.Status == "fail"
	}
	if *asJSON {
		if err := writeReport(reportOut, results); err != nil {
			return 1, err
		}
	}
	select {
	case sig := <-caught:
		return 128 + int(sig), nil
	default:
	}
	if failed {
		return 1, nil
	}
	return 0, nil
}

// builtMrpacks lists the Modrinth artifacts of the modpack targets `build build` produced, as the
// workspace's boot-plan script reads them (.packwandcs/luau/boot-plan.luau).
func builtMrpacks() ([]string, error) {
	data, err := ci.RunScript(ci.PackwandBin(), "boot-plan")
	if err != nil {
		return nil, err
	}
	var plan struct {
		Built   bool     `json:"built"`
		Mrpacks []string `json:"mrpacks"`
	}
	if err := json.Unmarshal(data, &plan); err != nil {
		return nil, fmt.Errorf("parsing the boot-plan data: %w", err)
	}
	if !plan.Built {
		return nil, fmt.Errorf("%s not found: run `monohelper build build` first or pass mrpacks to test", ci.BuildTargets)
	}
	return plan.Mrpacks, nil
}

// testPack runs every enabled stage for one mrpack; any failure becomes a Result, never an abort.
func (t *tester) testPack(ctx context.Context, mrpack string) []Result {
	pack := strings.TrimSuffix(filepath.Base(mrpack), filepath.Ext(mrpack))
	inputs := map[string]string{"mrpack": mrpack}
	setupFailure := func(err error) []Result {
		r := Result{Pack: pack, Stage: "setup", Status: "fail", Detail: err.Error(), Cause: "harness", Inputs: inputs}
		fmt.Fprintf(t.w(), "%s: %s %s: %s\n", strings.ToUpper(r.Status), pack, r.Stage, r.Detail)
		return []Result{r}
	}

	zr, err := zip.OpenReader(mrpack)
	if err != nil {
		return setupFailure(err)
	}
	defer zr.Close()
	index, err := readIndex(&zr.Reader)
	if err != nil {
		return setupFailure(err)
	}
	deps := index.Dependencies
	inputs["minecraft"] = deps["minecraft"]
	loader, ok := deps["fabric-loader"]
	if !ok {
		var loaders []string
		for name := range deps {
			if name != "minecraft" {
				loaders = append(loaders, name)
			}
		}
		sort.Strings(loaders)
		names := strings.Join(loaders, ", ")
		if names == "" {
			names = "none"
		}
		inputs["loader"] = names
		return []Result{{Pack: pack, Stage: "-", Status: "skip", Detail: "loader " + names + " is not supported yet", Inputs: inputs}}
	}
	inputs["loader"], inputs["loader_version"] = "fabric", loader
	fmt.Fprintf(t.w(), "\n=== %s: Minecraft %s, Fabric Loader %s\n", pack, deps["minecraft"], loader)
	dir := filepath.Join(t.work, pack)
	if err := os.RemoveAll(dir); err != nil {
		return setupFailure(err)
	}
	if !t.opts.keep {
		defer os.RemoveAll(dir)
	}
	version, err := t.vanillaVersion(ctx, deps["minecraft"])
	if err != nil {
		return setupFailure(err)
	}

	var results []Result
	var worldDir string
	for _, stage := range []struct {
		name    string
		enabled bool
	}{{"server", t.opts.server}, {"client", t.opts.client}} {
		if !stage.enabled || ctx.Err() != nil {
			continue
		}
		fmt.Fprintf(t.w(), "--- %s: %s\n", pack, stage.name)
		result := t.runStage(pack, stage.name, func() (Result, error) {
			if stage.name == "server" {
				r, w, err := t.testServer(ctx, pack, &zr.Reader, index, version, loader)
				worldDir = w
				return r, err
			}
			return t.testClient(ctx, pack, &zr.Reader, index, version, loader, worldDir)
		})
		fmt.Fprintf(t.w(), "%s: %s %s: %s\n", strings.ToUpper(result.Status), pack, stage.name, result.Detail)
		result.Inputs = inputs
		results = append(results, result)
	}
	return results
}

// runStage turns an error or panic in a stage into a failed Result, so other stages and packs still run.
func (t *tester) runStage(pack, stage string, run func() (Result, error)) (result Result) {
	defer func() {
		if p := recover(); p != nil {
			result = Result{Pack: pack, Stage: stage, Status: "fail", Detail: fmt.Sprintf("panic: %v\n%s", p, debug.Stack()), Cause: "harness"}
		}
	}()
	result, err := run()
	if err != nil {
		return Result{Pack: pack, Stage: stage, Status: "fail", Detail: err.Error(), Cause: "harness"}
	}
	return result
}

func readIndex(archive *zip.Reader) (*MrpackIndex, error) {
	f, err := archive.Open("modrinth.index.json")
	if err != nil {
		return nil, err
	}
	defer f.Close()
	var index MrpackIndex
	if err := json.NewDecoder(f).Decode(&index); err != nil {
		return nil, fmt.Errorf("modrinth.index.json: %w", err)
	}
	return &index, nil
}

func (t *tester) testServer(ctx context.Context, pack string, archive *zip.Reader, index *MrpackIndex, version *Profile, loader string) (Result, string, error) {
	mc := version.ID
	instance := filepath.Join(t.work, pack, "server")
	if err := mkdirNew(instance); err != nil {
		return Result{}, "", err
	}
	if err := t.installPack(ctx, archive, index, "server", instance); err != nil {
		return Result{}, "", err
	}

	server, ok := version.Downloads["server"]
	if !ok {
		return Result{}, "", fmt.Errorf("Minecraft %s has no server download", mc)
	}
	serverJar := filepath.Join(t.cache, "versions", mc, mc+"-server.jar")
	if err := t.dl.Fetch(ctx, Job{URLs: []string{server.URL}, Dest: serverJar, SHA1: server.SHA1}); err != nil {
		return Result{}, "", err
	}
	var installers []struct {
		Version string `json:"version"`
		Stable  bool   `json:"stable"`
	}
	if err := t.dl.GetJSON(ctx, fabricMeta+"/versions/installer", &installers); err != nil {
		return Result{}, "", err
	}
	installer := ""
	for _, i := range installers {
		if i.Stable {
			installer = i.Version
			break
		}
	}
	if installer == "" {
		return Result{}, "", errors.New("Fabric meta lists no stable installer")
	}
	launcher := filepath.Join(t.cache, "fabric", fmt.Sprintf("fabric-server-%s-%s-%s.jar", mc, loader, installer))
	launcherURL := fmt.Sprintf("%s/versions/loader/%s/%s/%s/server/jar", fabricMeta, mc, loader, installer)
	if err := t.dl.Fetch(ctx, Job{URLs: []string{launcherURL}, Dest: launcher}); err != nil {
		return Result{}, "", err
	}
	// Everything the launcher and the vanilla bundler unpack lands in cached directories. Only
	// .fabric/remappedJars is shared: the rest of .fabric is per pack, so parallel packs never
	// write the same files.
	for _, link := range [][2]string{
		{"libraries", filepath.Join(t.cache, "libraries")},
		{"versions", filepath.Join(t.cache, "server-versions")},
		{filepath.Join(".fabric", "remappedJars"), filepath.Join(t.cache, "fabric-data", "server", "remappedJars")},
	} {
		if err := os.MkdirAll(filepath.Dir(filepath.Join(instance, link[0])), 0o755); err != nil {
			return Result{}, "", err
		}
		if err := linkCache(instance, link[0], link[1]); err != nil {
			return Result{}, "", err
		}
	}
	if err := setProperties(filepath.Join(instance, "fabric-server-launcher.properties"), [][2]string{{"serverJar", serverJar}}); err != nil {
		return Result{}, "", err
	}
	if err := os.WriteFile(filepath.Join(instance, "eula.txt"), []byte("eula=true\n"), 0o644); err != nil {
		return Result{}, "", err
	}
	port, err := freePort()
	if err != nil {
		return Result{}, "", err
	}
	if err := setProperties(filepath.Join(instance, "server.properties"), [][2]string{
		{"online-mode", "false"},
		{"server-ip", "127.0.0.1"},
		{"server-port", strconv.Itoa(port)},
		{"level-name", "world"},
		{"view-distance", "4"},
		{"simulation-distance", "4"},
		{"max-tick-time", "-1"},
		{"enable-rcon", "false"},
		{"enable-query", "false"},
	}); err != nil {
		return Result{}, "", err
	}

	java, err := findJava(version.JavaVersion.MajorVersion)
	if err != nil {
		return Result{}, "", err
	}
	cmd := []string{java, "-Xmx" + t.opts.serverMemory, "-Djava.awt.headless=true", "-jar", launcher, "nogui"}
	started := time.Now()
	game, err := startGame(cmd, filepath.Join(t.work, pack, "server.log"),
		map[string]*regexp.Regexp{"ready": serverReady, "loader": loaderStarted},
		gameOptions{dir: instance, stdin: true})
	if err != nil {
		return Result{}, "", err
	}
	defer game.Kill()
	// Once Fabric is up, the shared caches hold this version's files, whatever the mods do next.
	defer func() {
		if _, ok := game.seenLine("loader"); ok {
			t.markWarm(mc, loader)
		}
	}()
	fail := func(detail string, seconds float64) (Result, string, error) {
		excerpts := game.reportFailure(t.w(), instance)
		return Result{Pack: pack, Stage: "server", Status: "fail", Detail: detail, Seconds: seconds, Cause: "game", Excerpts: excerpts}, "", nil
	}

	if problem := game.WaitFor(ctx, "ready", seconds(t.opts.serverTimeout)); problem != "" {
		return fail(problem, time.Since(started).Seconds())
	}
	boot := time.Since(started).Seconds()
	if _, err := game.Stdin.Write([]byte("stop\n")); err != nil {
		return fail("could not send stop: "+err.Error(), boot)
	}
	if !game.WaitExit(120 * time.Second) {
		return fail("did not stop within 120s", boot)
	}
	game.waitDrained(drainTimeout)
	if reports := crashReports(instance); len(reports) > 0 {
		return fail("crash report on shutdown: "+reports[0], boot)
	}
	worldDir := filepath.Join(instance, "world")
	if info, err := os.Stat(worldDir); err != nil || !info.IsDir() {
		worldDir = ""
	}
	return Result{Pack: pack, Stage: "server", Status: "pass", Detail: fmt.Sprintf("ready in %.0fs", boot), Seconds: boot}, worldDir, nil
}

func (t *tester) testClient(ctx context.Context, pack string, archive *zip.Reader, index *MrpackIndex, version *Profile, loader, worldDir string) (Result, error) {
	mc := version.ID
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
	if err := linkCache(instance, ".fabric", filepath.Join(t.cache, "fabric-data", "client")); err != nil {
		return Result{}, err
	}
	if worldDir != "" {
		if err := copyTree(worldDir, filepath.Join(instance, "saves", world)); err != nil {
			return Result{}, err
		}
	}

	var fabric Profile
	if err := t.dl.GetJSON(ctx, fmt.Sprintf("%s/versions/loader/%s/%s/profile/json", fabricMeta, mc, loader), &fabric); err != nil {
		return Result{}, err
	}
	libs, err := libraries(t.cache, []*Profile{&fabric, version})
	if err != nil {
		return Result{}, err
	}
	client, ok := version.Downloads["client"]
	if !ok {
		return Result{}, fmt.Errorf("Minecraft %s has no client download", mc)
	}
	jobs := append(libs, Job{URLs: []string{client.URL}, Dest: filepath.Join(t.cache, "versions", mc, mc+".jar"), SHA1: client.SHA1})
	classpath := make([]string, len(jobs))
	for i, job := range jobs {
		classpath[i] = job.Dest
	}
	assetIndex := version.AssetIndex
	indexFile := filepath.Join(t.cache, "assets", "indexes", assetIndex.ID+".json")
	if err := t.dl.Fetch(ctx, Job{URLs: []string{assetIndex.URL}, Dest: indexFile, SHA1: assetIndex.SHA1}); err != nil {
		return Result{}, err
	}
	objects, err := assetObjects(indexFile)
	if err != nil {
		return Result{}, err
	}
	for _, h := range objects {
		jobs = append(jobs, Job{URLs: []string{assetsBase + "/" + h[:2] + "/" + h}, Dest: filepath.Join(t.cache, "assets", "objects", h[:2], h), SHA1: h})
	}
	if err := t.dl.FetchAll(ctx, jobs); err != nil {
		return Result{}, err
	}

	natives := filepath.Join(instance, "natives")
	if err := os.Mkdir(natives, 0o755); err != nil {
		return Result{}, err
	}
	variables := map[string]string{
		"auth_player_name":      player,
		"auth_uuid":             offlineUUID(player),
		"auth_access_token":     "0",
		"auth_xuid":             "0",
		"clientid":              "0",
		"user_type":             "msa",
		"user_properties":       "{}",
		"version_name":          fabric.ID,
		"version_type":          "release",
		"game_directory":        instance,
		"assets_root":           filepath.Join(t.cache, "assets"),
		"assets_index_name":     assetIndex.ID,
		"natives_directory":     natives,
		"launcher_name":         "boot-test",
		"launcher_version":      "1",
		"classpath":             strings.Join(classpath, string(os.PathListSeparator)),
		"classpath_separator":   string(os.PathListSeparator),
		"library_directory":     filepath.Join(t.cache, "libraries"),
		"quickPlaySingleplayer": world,
	}
	features := map[string]bool{"is_quick_play_singleplayer": worldDir != ""}
	var jvm, gameArgs []string
	for _, p := range []*Profile{version, &fabric} {
		jvm = append(jvm, expand(p.Arguments.JVM, features, variables)...)
		gameArgs = append(gameArgs, expand(p.Arguments.Game, features, variables)...)
	}
	java, err := findJava(version.JavaVersion.MajorVersion)
	if err != nil {
		return Result{}, err
	}
	// Headless AWT keeps a loader or mod error dialog from waiting forever for a click.
	cmd := append(append([]string{java, "-Xmx" + t.opts.clientMemory, "-Djava.awt.headless=true"}, jvm...), fabric.MainClass)
	cmd = append(cmd, gameArgs...)

	milestone := "loaded"
	if worldDir != "" {
		milestone = "joined"
	}
	display, stopDisplay, err := virtualDisplay(ctx, filepath.Join(t.work, pack, "xvfb.log"))
	if err != nil {
		return Result{}, err
	}
	defer stopDisplay()
	started := time.Now()
	game, err := startGame(cmd, filepath.Join(t.work, pack, "client.log"),
		map[string]*regexp.Regexp{"joined": clientJoined, "loaded": clientLoaded},
		gameOptions{dir: instance, env: headlessEnv(display)})
	if err != nil {
		return Result{}, err
	}
	defer game.Kill()

	problem := game.WaitFor(ctx, milestone, seconds(t.opts.clientTimeout))
	boot := time.Since(started).Seconds()
	if problem == "" {
		problem = game.Survive(ctx, seconds(t.opts.settle))
	}
	if problem == "" {
		if reports := crashReports(instance); len(reports) > 0 {
			problem = "crash report written: " + reports[0]
		}
	}
	if problem != "" {
		excerpts := game.reportFailure(t.w(), instance)
		return Result{Pack: pack, Stage: "client", Status: "fail", Detail: problem, Seconds: boot, Cause: "game", Excerpts: excerpts}, nil
	}
	where := "reached the title screen"
	if worldDir != "" {
		where = "joined the world"
	}
	detail := fmt.Sprintf("%s in %.0fs, stable for %ss", where, boot, pyFloat(t.opts.settle))
	return Result{Pack: pack, Stage: "client", Status: "pass", Detail: detail, Seconds: boot}, nil
}

func assetObjects(indexFile string) ([]string, error) {
	data, err := os.ReadFile(indexFile)
	if err != nil {
		return nil, err
	}
	var index struct {
		Objects map[string]struct {
			Hash string `json:"hash"`
		} `json:"objects"`
	}
	if err := json.Unmarshal(data, &index); err != nil {
		return nil, fmt.Errorf("%s: %w", filepath.Base(indexFile), err)
	}
	hashes := make([]string, 0, len(index.Objects))
	for _, obj := range index.Objects {
		if len(obj.Hash) < 2 {
			return nil, fmt.Errorf("%s: malformed asset hash %q", filepath.Base(indexFile), obj.Hash)
		}
		hashes = append(hashes, obj.Hash)
	}
	sort.Strings(hashes)
	return dedupe(hashes), nil
}

// pruneCache drops cache files no run has used for pruneDays, so the CI cache doesn't grow forever.
func (t *tester) pruneCache() {
	cutoff := time.Now().Add(-pruneDays * 24 * time.Hour)
	var freed int64
	filepath.WalkDir(t.cache, func(path string, d fs.DirEntry, err error) error {
		if err != nil || !d.Type().IsRegular() {
			return nil
		}
		if info, err := d.Info(); err == nil && info.ModTime().Before(cutoff) {
			if os.Remove(path) == nil {
				freed += info.Size()
			}
		}
		return nil
	})
	if freed > 0 {
		fmt.Printf("pruned %.0f MiB of cache unused for %d days\n", float64(freed)/(1<<20), pruneDays)
	}
}

// mkdirNew creates dir and its parents, failing if dir itself already exists.
func mkdirNew(dir string) error {
	if err := os.MkdirAll(filepath.Dir(dir), 0o755); err != nil {
		return err
	}
	return os.Mkdir(dir, 0o755)
}

func seconds(s float64) time.Duration {
	return time.Duration(s * float64(time.Second))
}

// pyFloat formats like Python's str(float) for ordinary values: 30 -> "30.0", 2.5 -> "2.5".
func pyFloat(f float64) string {
	s := strconv.FormatFloat(f, 'f', -1, 64)
	if !strings.ContainsAny(s, ".nN") {
		s += ".0"
	}
	return s
}
