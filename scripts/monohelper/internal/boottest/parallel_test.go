package boottest

import (
	"os"
	"path/filepath"
	"testing"
	"time"
)

func TestParseMemoryReadsXmxSizes(t *testing.T) {
	for in, want := range map[string]int64{
		"3G": 3 << 30, "512m": 512 << 20, "64K": 64 << 10, "1048576": 1 << 20, "": 0, "lots": 0, "-1G": 0,
	} {
		if got := parseMemory(in); got != want {
			t.Errorf("parseMemory(%q) = %d, want %d", in, got, want)
		}
	}
}

func TestAutoJobsNeverExceedsThePackCount(t *testing.T) {
	if got := autoJobs(1, "3G", 0); got != 1 {
		t.Fatalf("autoJobs(1) = %d, want 1", got)
	}
	if got := autoJobs(100, "3G", 0); got < 1 || got > maxAutoJobs {
		t.Fatalf("autoJobs(100) = %d, want 1..%d", got, maxAutoJobs)
	}
}

func TestAutoJobsStaysInsideTheMemoryBudget(t *testing.T) {
	if got := autoJobs(100, "3G", 10<<30); got > 2 {
		t.Fatalf("autoJobs(10G budget) = %d, want at most 2", got)
	}
	if got := autoJobs(100, "3G", 2<<30); got != 1 {
		t.Fatalf("autoJobs(2G budget) = %d, want 1", got)
	}
}

func TestVersionKeyNamesFabricPacksOnly(t *testing.T) {
	dir := t.TempDir()
	fabric := filepath.Join(dir, "a.mrpack")
	writeMrpack(t, fabric, map[string]string{"minecraft": "1.21.1", "fabric-loader": "0.17.2"})
	neo := filepath.Join(dir, "b.mrpack")
	writeMrpack(t, neo, map[string]string{"minecraft": "1.21.1", "neoforge": "21.1.1"})

	if key, ok := versionKey(fabric); !ok || key != "fabric-1.21.1-0.17.2" {
		t.Errorf("versionKey(fabric) = %q, %v", key, ok)
	}
	if _, ok := versionKey(neo); ok {
		t.Error("versionKey(neoforge) has a key")
	}
	if _, ok := versionKey(filepath.Join(dir, "missing.mrpack")); ok {
		t.Error("versionKey(missing) has a key")
	}
}

func TestMarkWarmTouchesUnpackedFilesAndExpiresBeforePruning(t *testing.T) {
	tt := &tester{cache: t.TempDir()}
	lib := filepath.Join(tt.cache, "libraries", "org", "x.jar")
	os.MkdirAll(filepath.Dir(lib), 0o755)
	os.WriteFile(lib, []byte("jar"), 0o644)
	old := time.Now().Add(-40 * 24 * time.Hour)
	os.Chtimes(lib, old, old)

	key := warmKey("1.21.1", "0.17.2")
	if tt.isWarm(key) {
		t.Fatal("warm before any boot")
	}
	tt.markWarm("1.21.1", "0.17.2")
	if !tt.isWarm(key) {
		t.Fatal("not warm after markWarm")
	}
	if info, _ := os.Stat(lib); time.Since(info.ModTime()) > time.Hour {
		t.Error("markWarm left an unpacked library's mtime old, so pruning would remove it")
	}

	stale := time.Now().Add(-(pruneDays - 1) * 24 * time.Hour)
	os.Chtimes(tt.warmMarker(key), stale, stale)
	if tt.isWarm(key) {
		t.Error("a marker about to outlive what it vouches for still counts as warm")
	}
}

func TestJobShapeCountsWhatRunsAtOnce(t *testing.T) {
	server := &tester{opts: options{server: true, serverMemory: "3G", clientMemory: "4G"}}
	if perJob, cores := server.jobShape(); perJob != 4<<30 || cores != serverCores {
		t.Errorf("server only = %d, %d", perJob, cores)
	}
	builtin := &tester{opts: options{server: true, client: true, serverMemory: "3G", clientMemory: "4G", clientLauncher: launcherBuiltin}}
	if perJob, cores := builtin.jobShape(); perJob != 4<<30+clientOverhead || cores != clientCores {
		t.Errorf("builtin client = %d, %d", perJob, cores)
	}
	// A server PortableMC's client joins stays up beside it.
	portable := &tester{opts: options{server: true, client: true, serverMemory: "3G", clientMemory: "4G", clientLauncher: launcherPortablemc}}
	if perJob, _ := portable.jobShape(); perJob != 4<<30+clientOverhead+4<<30 {
		t.Errorf("portablemc client = %d", perJob)
	}
}

func TestLockKeySerializesOneKeyOnly(t *testing.T) {
	tt := &tester{shared: &sharedState{}}
	unlockA := tt.lockKey("forge-1.20.1-47.3.0")
	unlockB := tt.lockKey("neoforge-1.21.1-21.1.268") // a different key doesn't wait
	acquired := make(chan struct{})
	go func() {
		defer close(acquired)
		tt.lockKey("forge-1.20.1-47.3.0")()
	}()
	select {
	case <-acquired:
		t.Fatal("a second lock on the same key didn't wait")
	case <-time.After(50 * time.Millisecond):
	}
	unlockA()
	<-acquired
	unlockB()
}

func TestAutoJobsForFitsClientsInTheBudget(t *testing.T) {
	perJob := int64(4<<30 + clientOverhead)
	if got := autoJobsFor(100, perJob, clientCores, 12<<30); got > 2 {
		t.Fatalf("autoJobsFor(12G budget) = %d, want at most 2", got)
	}
	if got := autoJobsFor(100, perJob, clientCores, 4<<30); got != 1 {
		t.Fatalf("autoJobsFor(4G budget) = %d, want 1", got)
	}
}
