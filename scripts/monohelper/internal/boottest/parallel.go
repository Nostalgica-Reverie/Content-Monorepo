package boottest

import (
	"archive/zip"
	"bytes"
	"context"
	"fmt"
	"io/fs"
	"os"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
	"sync"
	"time"
)

const (
	maxAutoJobs   = 6
	budgetReserve = 3 << 29 // 1.5 GiB of --memory kept for everything but the servers
	// A client's JVM holds GL buffers and the integrated server outside its heap.
	clientOverhead = 3 << 29
	// Cores one pack keeps busy: a server alone, or a client with the server it joins (llvmpipe
	// gets clientCores render threads, see headlessEnv).
	serverCores = 2
	clientCores = 4
)

// sharedState is what parallel packs share; tester copies point at one.
type sharedState struct {
	installs sync.Mutex
	mu       sync.Mutex
	keys     map[string]*sync.Mutex
}

// lockKey serializes work on one loader version's shared server cache.
func (t *tester) lockKey(key string) func() {
	if t.shared == nil {
		return func() {}
	}
	t.shared.mu.Lock()
	if t.shared.keys == nil {
		t.shared.keys = map[string]*sync.Mutex{}
	}
	m, ok := t.shared.keys[key]
	if !ok {
		m = &sync.Mutex{}
		t.shared.keys[key] = m
	}
	t.shared.mu.Unlock()
	m.Lock()
	return m.Unlock
}

// lockInstalls serializes installs into PortableMC's shared main dir.
func (t *tester) lockInstalls() func() {
	if t.shared == nil {
		return func() {}
	}
	t.shared.installs.Lock()
	return t.shared.installs.Unlock
}

// jobShape is the memory one pack needs at its peak and the cores it keeps busy. With PortableMC
// the server stays up while its client joins, so both heaps count.
func (t *tester) jobShape() (perJob int64, cores int) {
	server := parseMemory(t.opts.serverMemory) + 1<<30
	if !t.opts.client {
		return server, serverCores
	}
	perJob = parseMemory(t.opts.clientMemory) + clientOverhead
	if t.opts.server {
		if t.opts.clientLauncher == launcherPortablemc {
			perJob += server
		} else {
			perJob = max(perJob, server)
		}
	}
	return perJob, clientCores
}

func (t *tester) testAll(ctx context.Context, mrpacks []string) []Result {
	if t.shared == nil {
		t.shared = &sharedState{}
	}
	jobs := t.opts.jobs
	if jobs <= 0 {
		perJob, cores := t.jobShape()
		jobs = autoJobsFor(len(mrpacks), perJob, cores, parseMemory(t.opts.memoryBudget))
	}
	perPack := make([][]Result, len(mrpacks))
	if jobs <= 1 || len(mrpacks) == 1 {
		for i, mrpack := range mrpacks {
			if ctx.Err() != nil {
				break
			}
			perPack[i] = t.testPack(ctx, mrpack)
		}
		return flatten(perPack)
	}

	var first, rest []int
	cold := map[string]bool{}
	for i, mrpack := range mrpacks {
		key, ok := versionKey(mrpack)
		if ok && !t.isWarm(key) && !cold[key] {
			cold[key] = true
			first = append(first, i)
		} else {
			rest = append(rest, i)
		}
	}
	fmt.Printf("boot-testing %d pack(s), %d at a time (%d first, alone, to fill cold caches)\n", len(mrpacks), jobs, len(first))
	for _, i := range first {
		if ctx.Err() != nil {
			return flatten(perPack)
		}
		perPack[i] = t.testPack(ctx, mrpacks[i])
	}

	var printing sync.Mutex
	queue := make(chan int)
	var wg sync.WaitGroup
	for range min(jobs, len(rest)) {
		wg.Add(1)
		go func() {
			defer wg.Done()
			for i := range queue {
				var buf bytes.Buffer
				pt := *t
				pt.out = &buf
				started := time.Now()
				perPack[i] = pt.testPack(ctx, mrpacks[i])
				printing.Lock()
				os.Stdout.Write(buf.Bytes())
				fmt.Printf("(%s finished after %.0fs)\n", packName(mrpacks[i]), time.Since(started).Seconds())
				printing.Unlock()
			}
		}()
	}
	for _, i := range rest {
		if ctx.Err() != nil {
			break
		}
		queue <- i
	}
	close(queue)
	wg.Wait()
	return flatten(perPack)
}

func flatten(perPack [][]Result) []Result {
	var all []Result
	for _, results := range perPack {
		all = append(all, results...)
	}
	return all
}

func packName(mrpack string) string {
	return strings.TrimSuffix(filepath.Base(mrpack), filepath.Ext(mrpack))
}

// versionKey names the shared caches a Fabric pack's server writes to. A pack that can't be read
// or isn't Fabric gets no key; testPack reports it without touching those caches. Forge-family
// servers keep a cache per loader version and lock it while installing instead (lockKey).
func versionKey(mrpack string) (string, bool) {
	zr, err := zip.OpenReader(mrpack)
	if err != nil {
		return "", false
	}
	defer zr.Close()
	index, err := readIndex(&zr.Reader)
	if err != nil {
		return "", false
	}
	loader, ok := index.Dependencies["fabric-loader"]
	if !ok {
		return "", false
	}
	return warmKey(index.Dependencies["minecraft"], loader), true
}

func warmKey(mc, loader string) string {
	return "fabric-" + mc + "-" + loader
}

func (t *tester) warmMarker(key string) string {
	return filepath.Join(t.cache, "warm", key)
}

// isWarm reports whether a boot of this version already filled the shared caches recently
// enough that pruning hasn't started removing what it unpacked.
func (t *tester) isWarm(key string) bool {
	info, err := os.Stat(t.warmMarker(key))
	return err == nil && time.Since(info.ModTime()) < (pruneDays-2)*24*time.Hour
}

// markWarm records that the shared caches hold this version's files. Files the launcher and the
// bundler unpacked are never fetched through the Downloader, so nothing else refreshes their
// mtimes; touching them here keeps pruning from removing them while the marker says warm.
func (t *tester) markWarm(mc, loader string) {
	t.markWarmKey(warmKey(mc, loader), "libraries", "server-versions", filepath.Join("fabric-data", "server"))
}

// markWarmKey marks key warm, touching the files under the cache dirs it vouches for.
func (t *tester) markWarmKey(key string, dirs ...string) {
	if t.isWarm(key) {
		return
	}
	now := time.Now()
	for _, dir := range dirs {
		filepath.WalkDir(filepath.Join(t.cache, dir), func(path string, d fs.DirEntry, err error) error {
			if err == nil && d.Type().IsRegular() {
				os.Chtimes(path, now, now)
			}
			return nil
		})
	}
	marker := t.warmMarker(key)
	if err := os.MkdirAll(filepath.Dir(marker), 0o755); err == nil {
		os.WriteFile(marker, nil, 0o644)
	}
}

// autoJobs fits as many servers as free memory holds (heap plus about 1 GiB of JVM overhead
// each) and half the cores allow, since world generation keeps several threads busy. A budget
// (--memory) caps free memory, since a container doesn't always expose its runner's limit.
func autoJobs(packs int, heap string, budget int64) int {
	return autoJobsFor(packs, parseMemory(heap)+1<<30, serverCores, budget)
}

// autoJobsFor fits jobs of perJob bytes and cores CPUs each into free memory and the CPU quota.
func autoJobsFor(packs int, perJob int64, cores int, budget int64) int {
	// GOMAXPROCS follows the container's CPU quota (Go 1.25+), unlike NumCPU.
	jobs := min(packs, maxAutoJobs, max(1, runtime.GOMAXPROCS(0)/cores))
	avail := availableMemory()
	if budget > 0 && (avail == 0 || budget-budgetReserve < avail) {
		avail = max(0, budget-budgetReserve)
	}
	if avail > 0 && perJob > 1<<30 {
		jobs = min(jobs, int(avail/perJob))
	}
	return max(1, jobs)
}

// parseMemory reads a -Xmx size such as 3G, 512m or 1048576 into bytes; 0 if it can't.
func parseMemory(size string) int64 {
	size = strings.TrimSpace(size)
	if size == "" {
		return 0
	}
	unit := int64(1)
	switch size[len(size)-1] {
	case 'k', 'K':
		unit = 1 << 10
	case 'm', 'M':
		unit = 1 << 20
	case 'g', 'G':
		unit = 1 << 30
	case 't', 'T':
		unit = 1 << 40
	}
	if unit > 1 {
		size = size[:len(size)-1]
	}
	n, err := strconv.ParseInt(size, 10, 64)
	if err != nil || n < 0 {
		return 0
	}
	return n * unit
}

// availableMemory is the smaller of MemAvailable and what the cgroup limit leaves, in bytes, or
// 0 if neither is known. Inside a container /proc/meminfo describes the whole host.
func availableMemory() int64 {
	avail := memInfoAvailable()
	if left := cgroupMemoryLeft(); left > 0 && (avail == 0 || left < avail) {
		avail = left
	}
	return avail
}

func cgroupMemoryLeft() int64 {
	limit, err := readInt("/sys/fs/cgroup/memory.max") // "max" when unlimited
	if err != nil {
		return 0
	}
	used, _ := readInt("/sys/fs/cgroup/memory.current")
	return max(0, limit-used)
}

func readInt(path string) (int64, error) {
	data, err := os.ReadFile(path)
	if err != nil {
		return 0, err
	}
	return strconv.ParseInt(strings.TrimSpace(string(data)), 10, 64)
}

func memInfoAvailable() int64 {
	data, err := os.ReadFile("/proc/meminfo")
	if err != nil {
		return 0
	}
	for _, line := range strings.Split(string(data), "\n") {
		if rest, ok := strings.CutPrefix(line, "MemAvailable:"); ok {
			fields := strings.Fields(rest)
			if len(fields) == 0 {
				return 0
			}
			kib, err := strconv.ParseInt(fields[0], 10, 64)
			if err != nil {
				return 0
			}
			return kib << 10
		}
	}
	return 0
}
