package boottest

import (
	"bufio"
	"bytes"
	"context"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"os/signal"
	"path/filepath"
	"regexp"
	"strconv"
	"strings"
	"syscall"
	"testing"
	"time"
)

const fakeGameEnv = "MONOHELPER_FAKE_GAME"

// TestMain lets the test binary stand in for a game process when fakeGameEnv is set.
func TestMain(m *testing.M) {
	if mode := os.Getenv(fakeGameEnv); mode != "" {
		fakeGame(mode)
		os.Exit(0)
	}
	os.Exit(m.Run())
}

func fakeGame(mode string) {
	switch mode {
	case "server":
		fmt.Println("[12:00:00] [Server thread/INFO]: Starting minecraft server")
		fmt.Println("[12:00:01] [Server thread/INFO]: Done (1.234s)! For help, type \"help\"")
		in := bufio.NewScanner(os.Stdin)
		for in.Scan() {
			if in.Text() == "stop" {
				fmt.Println("[12:00:02] [Server thread/INFO]: Stopping server")
				return
			}
		}
	case "crash":
		fmt.Println("---- Minecraft Crash Report ----")
		time.Sleep(time.Hour)
	case "exit3":
		os.Exit(3)
	case "hang":
		time.Sleep(time.Hour)
	case "stubborn":
		signal.Ignore(syscall.SIGTERM)
		fmt.Println("ignoring SIGTERM")
		time.Sleep(time.Hour)
	case "fork":
		// The grandchild inherits stdout, so the log pipe stays open after we exit.
		child := exec.Command(os.Args[0])
		child.Env = append(os.Environ(), fakeGameEnv+"=hang")
		child.Stdout = os.Stdout
		if err := child.Start(); err != nil {
			fmt.Println("fork failed:", err)
			os.Exit(1)
		}
		fmt.Printf("child %d\n", child.Process.Pid)
	}
}

func startFake(t *testing.T, mode string, stdin bool) *Game {
	t.Helper()
	g, err := startGame([]string{os.Args[0]}, filepath.Join(t.TempDir(), mode+".log"),
		map[string]*regexp.Regexp{"ready": serverReady},
		gameOptions{env: append(os.Environ(), fakeGameEnv+"="+mode), stdin: stdin})
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(g.Kill)
	return g
}

func shorten(t *testing.T) {
	oldDrain, oldGrace := drainTimeout, killGrace
	drainTimeout, killGrace = 200*time.Millisecond, 500*time.Millisecond
	t.Cleanup(func() { drainTimeout, killGrace = oldDrain, oldGrace })
}

func TestWatcherSeesPatternWithoutPolling(t *testing.T) {
	g := startFake(t, "server", true)
	start := time.Now()
	if problem := g.WaitFor(context.Background(), "ready", 10*time.Second); problem != "" {
		t.Fatalf("WaitFor = %q", problem)
	}
	if took := time.Since(start); took > 900*time.Millisecond {
		t.Errorf("WaitFor took %v; matches should be event-driven, not polled", took)
	}
	if _, err := g.Stdin.Write([]byte("stop\n")); err != nil {
		t.Fatal(err)
	}
	if !g.WaitExit(5 * time.Second) {
		t.Fatal("server did not stop")
	}
	if problem := g.Problem(); problem != "exited (0)" {
		t.Errorf("Problem after stop = %q", problem)
	}
}

func TestWatcherCrash(t *testing.T) {
	g := startFake(t, "crash", false)
	if problem := g.WaitFor(context.Background(), "ready", 10*time.Second); problem != "crashed: ---- Minecraft Crash Report ----" {
		t.Errorf("WaitFor = %q", problem)
	}
}

func TestWatcherExitCode(t *testing.T) {
	shorten(t)
	g := startFake(t, "exit3", false)
	if problem := g.WaitFor(context.Background(), "ready", 10*time.Second); problem != "exited (3)" {
		t.Errorf("WaitFor = %q", problem)
	}
}

func TestWatcherSignalledExit(t *testing.T) {
	shorten(t)
	g := startFake(t, "hang", false)
	syscall.Kill(g.process.Pid, syscall.SIGKILL)
	if problem := g.WaitFor(context.Background(), "ready", 10*time.Second); problem != "exited (-9)" {
		t.Errorf("WaitFor = %q", problem)
	}
}

func TestWatcherTimeoutAndSurvive(t *testing.T) {
	g := startFake(t, "hang", false)
	if problem := g.WaitFor(context.Background(), "ready", 300*time.Millisecond); problem != "timed out after 0s" {
		t.Errorf("WaitFor = %q", problem)
	}
	if problem := g.Survive(context.Background(), 300*time.Millisecond); problem != "" {
		t.Errorf("Survive = %q", problem)
	}
}

func TestWatcherCancelled(t *testing.T) {
	g := startFake(t, "hang", false)
	ctx, cancel := context.WithCancelCause(context.Background())
	cancel(errors.New("received terminated"))
	if problem := g.WaitFor(ctx, "ready", 10*time.Second); problem != "cancelled: received terminated" {
		t.Errorf("WaitFor = %q", problem)
	}
}

// A grandchild holding the log pipe must not hide the game's exit, and Kill must reap it.
func TestWatcherGrandchildHoldsPipe(t *testing.T) {
	shorten(t)
	g := startFake(t, "fork", false)
	result := make(chan string, 1)
	go func() { result <- g.WaitFor(context.Background(), "ready", time.Minute) }()
	select {
	case problem := <-result:
		if problem != "exited (0)" {
			t.Fatalf("WaitFor = %q", problem)
		}
	case <-time.After(3 * time.Second):
		t.Fatal("exit went unnoticed while a grandchild held the log pipe")
	}
	pid := childPid(t, g)
	g.Kill()
	deadline := time.Now().Add(5 * time.Second)
	for running(pid) {
		if time.Now().After(deadline) {
			t.Fatalf("grandchild %d survived Kill", pid)
		}
		time.Sleep(20 * time.Millisecond)
	}
}

func TestKillEscalates(t *testing.T) {
	shorten(t)
	g := startFake(t, "stubborn", false)
	// Wait until the fake has installed its SIGTERM handler.
	for !strings.Contains(strings.Join(g.Tail(), ""), "ignoring SIGTERM") {
		time.Sleep(10 * time.Millisecond)
	}
	start := time.Now()
	g.Kill()
	if !g.hasExited() {
		t.Fatal("Kill returned with the game still running")
	}
	if took := time.Since(start); took > 3*time.Second {
		t.Errorf("Kill took %v", took)
	}
}

// running reports whether pid is alive. A killed orphan stays a zombie where nothing reaps it
// (PID 1 in a CI container), and kill(pid, 0) still succeeds on zombies.
func running(pid int) bool {
	stat, err := os.ReadFile(fmt.Sprintf("/proc/%d/stat", pid))
	if err != nil {
		return false
	}
	fields := strings.Fields(string(stat[bytes.LastIndexByte(stat, ')')+1:]))
	return len(fields) > 0 && fields[0] != "Z" && fields[0] != "X"
}

func childPid(t *testing.T, g *Game) int {
	t.Helper()
	for _, line := range g.Tail() {
		if rest, ok := strings.CutPrefix(strings.TrimSpace(line), "child "); ok {
			pid, err := strconv.Atoi(rest)
			if err != nil {
				t.Fatal(err)
			}
			return pid
		}
	}
	t.Fatalf("no child pid in output %q", g.Tail())
	return 0
}
