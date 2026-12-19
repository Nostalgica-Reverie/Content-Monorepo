package boottest

import (
	"bufio"
	"bytes"
	"context"
	"errors"
	"fmt"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
	"sync"
	"syscall"
	"time"
)

const logTail = 150

// drainTimeout bounds the wait for the reader after an exit, since the crash banner may still be in the pipe.
var drainTimeout = 5 * time.Second

// killGrace is how long a game gets to exit after SIGTERM before SIGKILL.
var killGrace = 20 * time.Second

// Detail prefixes outcome() classifies by.
const (
	timedOutPrefix   = "timed out after"
	cancelledPrefix  = "cancelled: "
	noStopPrefix     = "did not stop within"
	serverDownPrefix = "the server went down: "
	// A kicked client sits on the disconnected screen and stays up; only the server log says so.
	disconnectedPrefix = "the client was disconnected: "
	noOpenGLPrefix     = "no OpenGL: "
)

// noOpenGL is a client that can't get an OpenGL context: LWJGL 3's GLFW, or LWJGL 2. NeoForge
// and Forge then show an error window and keep running, so it would otherwise wait out the timeout.
var noOpenGL = regexp.MustCompile(`Failed to find (?:any )?(?:a )?valid GLFW profile|GLX: Failed to load GLX|Pixel format not accelerated|Could not create context`)

var crash = regexp.MustCompile(`---- Minecraft Crash Report ----|Caught error loading resourcepacks`)

// Game is a process whose output goes to a log file while patterns are watched for. Exit is
// detected with Process.Wait, never by the pipe closing, which a forked grandchild can hold open.
type Game struct {
	Log      string
	Stdin    io.WriteCloser
	process  *os.Process
	patterns map[string]*regexp.Regexp

	mu       sync.Mutex
	seen     map[string]string
	tail     []string
	changed  chan struct{} // signalled when a pattern is first seen
	exited   chan struct{}
	drained  chan struct{}
	exitDesc string
}

type gameOptions struct {
	dir   string
	env   []string
	stdin bool
}

func startGame(cmdline []string, logPath string, patterns map[string]*regexp.Regexp, opts gameOptions) (*Game, error) {
	logFile, err := os.Create(logPath)
	if err != nil {
		return nil, err
	}
	read, write, err := os.Pipe()
	if err != nil {
		logFile.Close()
		return nil, err
	}
	cmd := exec.Command(cmdline[0], cmdline[1:]...)
	cmd.Dir, cmd.Env = opts.dir, opts.env
	cmd.Stdout, cmd.Stderr = write, write
	cmd.SysProcAttr = &syscall.SysProcAttr{Setsid: true}
	g := &Game{
		Log:      logPath,
		patterns: map[string]*regexp.Regexp{"crash": crash},
		seen:     map[string]string{},
		changed:  make(chan struct{}, 1),
		exited:   make(chan struct{}),
		drained:  make(chan struct{}),
	}
	for name, p := range patterns {
		g.patterns[name] = p
	}
	var stdinRead *os.File
	if opts.stdin {
		var stdinWrite *os.File
		if stdinRead, stdinWrite, err = os.Pipe(); err != nil {
			read.Close()
			write.Close()
			logFile.Close()
			return nil, err
		}
		cmd.Stdin, g.Stdin = stdinRead, stdinWrite
	}
	err = cmd.Start()
	write.Close()
	if stdinRead != nil {
		stdinRead.Close()
	}
	if err != nil {
		read.Close()
		logFile.Close()
		if g.Stdin != nil {
			g.Stdin.Close()
		}
		return nil, err
	}
	g.process = cmd.Process
	go g.read(read, logFile)
	go g.wait()
	return g, nil
}

func (g *Game) read(r *os.File, logFile *os.File) {
	defer close(g.drained)
	defer logFile.Close()
	defer r.Close()
	br := bufio.NewReaderSize(r, 64<<10)
	for {
		line, err := br.ReadBytes('\n')
		if len(line) > 0 {
			logFile.Write(line)
			g.observe(string(bytes.TrimRight(line, "\r\n")))
		}
		if err != nil {
			return
		}
	}
}

func (g *Game) observe(line string) {
	g.mu.Lock()
	defer g.mu.Unlock()
	g.tail = append(g.tail, line+"\n")
	if len(g.tail) > logTail {
		g.tail = g.tail[len(g.tail)-logTail:]
	}
	for name, p := range g.patterns {
		if _, ok := g.seen[name]; !ok && p.MatchString(line) {
			g.seen[name] = strings.TrimSpace(line)
			select {
			case g.changed <- struct{}{}:
			default:
			}
		}
	}
}

func (g *Game) wait() {
	state, err := g.process.Wait()
	switch {
	case err != nil:
		g.exitDesc = fmt.Sprintf("exited (%v)", err)
	case state.Sys().(syscall.WaitStatus).Signaled():
		// Negative signal number, as Python reports a signalled child's returncode.
		g.exitDesc = fmt.Sprintf("exited (%d)", -int(state.Sys().(syscall.WaitStatus).Signal()))
	default:
		g.exitDesc = fmt.Sprintf("exited (%d)", state.ExitCode())
	}
	close(g.exited)
}

func (g *Game) seenLine(name string) (string, bool) {
	g.mu.Lock()
	defer g.mu.Unlock()
	line, ok := g.seen[name]
	return line, ok
}

func (g *Game) hasExited() bool {
	select {
	case <-g.exited:
		return true
	default:
		return false
	}
}

// Problem says why the game is down, if it is.
func (g *Game) Problem() string {
	if _, crashed := g.seenLine("crash"); !crashed && g.hasExited() {
		g.waitDrained(drainTimeout)
	}
	if line, crashed := g.seenLine("crash"); crashed {
		return "crashed: " + line
	}
	if line, ok := g.seenLine("nogl"); ok {
		return noOpenGLPrefix + line
	}
	if g.hasExited() {
		return g.exitDesc
	}
	return ""
}

// WaitFor returns "" once `name` is logged, else why it never will be.
func (g *Game) WaitFor(ctx context.Context, name string, timeout time.Duration) string {
	deadline := time.NewTimer(timeout)
	defer deadline.Stop()
	for {
		if _, ok := g.seenLine(name); ok {
			return ""
		}
		if problem := g.Problem(); problem != "" {
			return problem
		}
		select {
		case <-g.changed:
		case <-g.exited:
		case <-deadline.C:
			if _, ok := g.seenLine(name); ok {
				return ""
			}
			if problem := g.Problem(); problem != "" {
				return problem
			}
			return fmt.Sprintf(timedOutPrefix+" %.0fs", timeout.Seconds())
		case <-ctx.Done():
			return cancelledPrefix + context.Cause(ctx).Error()
		}
	}
}

// waitJoined returns "" once the server logs the player joining, else why it never will: the
// client or the server went down, or time ran out.
func waitJoined(ctx context.Context, client, server *Game, timeout time.Duration) string {
	deadline := time.NewTimer(timeout)
	defer deadline.Stop()
	for {
		if _, ok := server.seenLine("joined"); ok {
			return ""
		}
		if line, ok := server.seenLine("left"); ok {
			return disconnectedPrefix + line
		}
		if problem := client.Problem(); problem != "" {
			return problem
		}
		if problem := server.Problem(); problem != "" {
			return serverDownPrefix + problem
		}
		select {
		case <-client.changed:
		case <-client.exited:
		case <-server.changed:
		case <-server.exited:
		case <-deadline.C:
			if _, ok := server.seenLine("joined"); ok {
				return ""
			}
			if problem := client.Problem(); problem != "" {
				return problem
			}
			return fmt.Sprintf(timedOutPrefix+" %.0fs", timeout.Seconds())
		case <-ctx.Done():
			return cancelledPrefix + context.Cause(ctx).Error()
		}
	}
}

// Survive returns "" if the game is still up, without a crash, after d.
func (g *Game) Survive(ctx context.Context, d time.Duration) string {
	deadline := time.NewTimer(d)
	defer deadline.Stop()
	for {
		if problem := g.Problem(); problem != "" {
			return problem
		}
		select {
		case <-g.changed:
		case <-g.exited:
		case <-deadline.C:
			return g.Problem()
		case <-ctx.Done():
			return cancelledPrefix + context.Cause(ctx).Error()
		}
	}
}

// WaitExit waits up to d for the process to exit.
func (g *Game) WaitExit(d time.Duration) bool {
	select {
	case <-g.exited:
		return true
	case <-time.After(d):
		return false
	}
}

func (g *Game) waitDrained(d time.Duration) {
	select {
	case <-g.drained:
	case <-time.After(d):
	}
}

// Kill stops the whole process group: SIGTERM, then SIGKILL after killGrace.
func (g *Game) Kill() {
	if g.Stdin != nil {
		g.Stdin.Close()
	}
	if !g.hasExited() {
		syscall.Kill(-g.process.Pid, syscall.SIGTERM)
		if !g.WaitExit(killGrace) {
			syscall.Kill(-g.process.Pid, syscall.SIGKILL)
			<-g.exited
		}
	}
	// Anything the game forked into its group goes too, so nothing keeps the log pipe open.
	if err := syscall.Kill(-g.process.Pid, syscall.SIGKILL); err != nil && !errors.Is(err, syscall.ESRCH) {
		fmt.Fprintf(os.Stderr, "warning: killing process group %d: %v\n", g.process.Pid, err)
	}
	g.waitDrained(drainTimeout)
}

// Tail returns the last logTail lines of output.
func (g *Game) Tail() []string {
	g.mu.Lock()
	defer g.mu.Unlock()
	return append([]string(nil), g.tail...)
}

// reportFailure prints the log tail and every crash report, and returns them as excerpts for --json.
func (g *Game) reportFailure(out io.Writer, instance string) []Excerpt {
	fmt.Fprintf(out, "--- last %d log lines (%s) ---\n", logTail, g.Log)
	tail := g.Tail()
	for _, line := range tail {
		fmt.Fprint(out, line)
	}
	excerpts := []Excerpt{{Source: "log", Path: g.Log, Text: strings.ToValidUTF8(strings.Join(tail, ""), "�")}}
	for _, report := range crashReports(instance) {
		fmt.Fprintf(out, "--- %s ---\n", report)
		text, _ := os.ReadFile(filepath.Join(instance, "crash-reports", report))
		fmt.Fprintln(out, strings.ToValidUTF8(string(text), "�"))
		excerpts = append(excerpts, Excerpt{Source: "crash-report", Path: "crash-reports/" + report, Text: strings.ToValidUTF8(string(text), "�")})
	}
	return excerpts
}

// withCrashCause appends what the instance's first crash report says went wrong to detail: its
// description, then up to three mod-loading failure messages.
func withCrashCause(detail, instance string) string {
	reports := crashReports(instance)
	if len(reports) == 0 {
		return detail
	}
	lines, err := readLines(filepath.Join(instance, "crash-reports", reports[0]))
	if err != nil {
		return detail
	}
	var description string
	var failures []string
	for _, line := range lines {
		line = strings.TrimSpace(line)
		if d, ok := strings.CutPrefix(line, "Description: "); ok && description == "" {
			description = d
		} else if f, ok := strings.CutPrefix(line, "Failure message: "); ok {
			failures = append(failures, f)
		}
	}
	cause := description
	if len(failures) > 0 {
		shown := failures[:min(3, len(failures))]
		cause += ": " + strings.Join(shown, "; ")
		if more := len(failures) - len(shown); more > 0 {
			cause += fmt.Sprintf("; and %d more", more)
		}
	}
	if cause == "" {
		return detail
	}
	return detail + " (" + reports[0] + ": " + cause + ")"
}

func crashReports(instance string) []string {
	paths, _ := filepath.Glob(filepath.Join(instance, "crash-reports", "*.txt"))
	names := make([]string, len(paths))
	for i, p := range paths {
		names[i] = filepath.Base(p)
	}
	sort.Strings(names)
	return names
}
