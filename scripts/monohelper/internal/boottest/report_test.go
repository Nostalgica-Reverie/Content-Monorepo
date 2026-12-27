package boottest

import (
	"archive/zip"
	"bytes"
	"context"
	"encoding/json"
	"io"
	"os"
	"path/filepath"
	"reflect"
	"strings"
	"testing"
	"time"

	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/ci"
)

func decodeReport(t *testing.T, data []byte) report {
	t.Helper()
	var r report
	dec := json.NewDecoder(bytes.NewReader(data))
	dec.DisallowUnknownFields()
	if err := dec.Decode(&r); err != nil {
		t.Fatalf("decoding %s: %v", data, err)
	}
	return r
}

func TestReportShape(t *testing.T) {
	inputs := map[string]string{"mrpack": "/p/a.mrpack", "minecraft": "1.21.1", "loader": "fabric", "loader_version": "0.16.10"}
	excerpts := []Excerpt{
		{Source: "log", Path: "/w/a/client.log", Text: "line\n"},
		{Source: "crash-report", Path: "crash-reports/crash-1.txt", Text: "---- Minecraft Crash Report ----\n"},
	}
	var buf bytes.Buffer
	err := writeReport(&buf, []Result{
		{Pack: "a", Stage: "server", Status: "pass", Detail: "ready in 12s", Seconds: 12.3456, Inputs: inputs},
		{Pack: "a", Stage: "client", Status: "fail", Detail: "crashed", Seconds: 40, Cause: "game", Inputs: inputs, Excerpts: excerpts},
		{Pack: "b", Stage: "setup", Status: "fail", Detail: "no Java 21+ found", Cause: "harness"},
		{Pack: "c", Stage: "-", Status: "skip", Detail: "loader forge is not supported yet"},
	})
	if err != nil {
		t.Fatal(err)
	}
	if !bytes.HasSuffix(buf.Bytes(), []byte("}\n")) || bytes.Count(buf.Bytes(), []byte("\n")) != 1 {
		t.Errorf("report is not one JSON line: %q", buf.String())
	}
	r := decodeReport(t, buf.Bytes())
	if r.Schema != "boot-test/1" || r.Harness.Name != "monohelper boot-test" || r.Harness.Version == "" {
		t.Errorf("header = %q %+v", r.Schema, r.Harness)
	}
	if len(r.Results) != 4 {
		t.Fatalf("got %d results", len(r.Results))
	}
	server, client, setup, skip := r.Results[0], r.Results[1], r.Results[2], r.Results[3]
	if server.Rung != "V5" || server.Status != "pass" || server.Cause != "" || server.DurationMS != 12346 || server.Seconds != 12.3456 {
		t.Errorf("server = %+v", server)
	}
	if !reflect.DeepEqual(server.Inputs, inputs) {
		t.Errorf("server inputs = %v", server.Inputs)
	}
	if client.Rung != "V6" || client.Status != "fail" || client.Cause != "game" || !reflect.DeepEqual(client.Evidence.LogExcerpts, excerpts) {
		t.Errorf("client = %+v", client)
	}
	if setup.Rung != "" || setup.Cause != "harness" || setup.Detail != "no Java 21+ found" {
		t.Errorf("setup = %+v", setup)
	}
	if skip.Status != "skip" || skip.Rung != "" {
		t.Errorf("skip = %+v", skip)
	}

	// Empty inputs and excerpts are written as {} and [], never null, so consumers need no null case.
	var raw struct {
		Results []map[string]json.RawMessage `json:"results"`
	}
	if err := json.Unmarshal(buf.Bytes(), &raw); err != nil {
		t.Fatal(err)
	}
	if got := string(raw.Results[2]["inputs"]); got != "{}" {
		t.Errorf("setup inputs = %s", got)
	}
	if got := string(raw.Results[2]["evidence"]); got != `{"log_excerpts":[]}` {
		t.Errorf("setup evidence = %s", got)
	}
	if _, ok := raw.Results[0]["rung"]; !ok {
		t.Error("server result has no rung")
	}
	if _, ok := raw.Results[2]["rung"]; ok {
		t.Error("setup result has a rung")
	}
}

func TestReportEmpty(t *testing.T) {
	var buf bytes.Buffer
	if err := writeReport(&buf, nil); err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(buf.String(), `"results":[]`) {
		t.Errorf("report = %s", buf.String())
	}
}

func TestReportFailureExcerpts(t *testing.T) {
	instance := t.TempDir()
	if err := os.Mkdir(filepath.Join(instance, "crash-reports"), 0o755); err != nil {
		t.Fatal(err)
	}
	for name, text := range map[string]string{
		"crash-2026-10-27_12.00.01-server.txt": "---- Minecraft Crash Report ----\nDescription: Exception in server tick loop\n",
		"crash-2026-10-27_12.00.00-server.txt": "first\xff\n",
	} {
		if err := os.WriteFile(filepath.Join(instance, "crash-reports", name), []byte(text), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	g := startFake(t, "crash", false)
	if problem := g.WaitFor(context.Background(), "ready", 10*time.Second); !strings.HasPrefix(problem, "crashed") {
		t.Fatalf("WaitFor = %q", problem)
	}
	excerpts := g.reportFailure(io.Discard, instance)
	want := []Excerpt{
		{Source: "log", Path: g.Log, Text: "---- Minecraft Crash Report ----\n"},
		{Source: "crash-report", Path: "crash-reports/crash-2026-10-27_12.00.00-server.txt", Text: "first�\n"},
		{Source: "crash-report", Path: "crash-reports/crash-2026-10-27_12.00.01-server.txt", Text: "---- Minecraft Crash Report ----\nDescription: Exception in server tick loop\n"},
	}
	if !reflect.DeepEqual(excerpts, want) {
		t.Errorf("excerpts = %q", excerpts)
	}
}

// runJSON runs boot-test --json in a scratch directory and returns what it wrote to stdout.
func runJSON(t *testing.T, args ...string) (int, []byte) {
	t.Helper()
	t.Chdir(t.TempDir())
	out, err := os.CreateTemp(t.TempDir(), "stdout")
	if err != nil {
		t.Fatal(err)
	}
	defer out.Close()
	stdout := os.Stdout
	os.Stdout = out
	code, err := Main(append([]string{"--json"}, args...))
	os.Stdout = stdout
	if err != nil {
		t.Fatalf("Main: %v", err)
	}
	if os.Stdout != stdout {
		t.Fatal("Main left os.Stdout redirected")
	}
	data, err := os.ReadFile(out.Name())
	if err != nil {
		t.Fatal(err)
	}
	return code, data
}

func writeMrpack(t *testing.T, path string, deps map[string]string) {
	t.Helper()
	f, err := os.Create(path)
	if err != nil {
		t.Fatal(err)
	}
	defer f.Close()
	zw := zip.NewWriter(f)
	w, err := zw.Create("modrinth.index.json")
	if err != nil {
		t.Fatal(err)
	}
	if err := json.NewEncoder(w).Encode(map[string]any{"dependencies": deps, "files": []any{}}); err != nil {
		t.Fatal(err)
	}
	if err := zw.Close(); err != nil {
		t.Fatal(err)
	}
}

// With --json, stdout carries the report and nothing else; the exit code is unchanged.
func TestMainJSONOnlyReportOnStdout(t *testing.T) {
	dir := t.TempDir()
	forge := filepath.Join(dir, "forge-pack.mrpack")
	writeMrpack(t, forge, map[string]string{"minecraft": "1.20.1", "forge": "47.3.0"})
	broken := filepath.Join(dir, "broken.mrpack")
	if err := os.WriteFile(broken, []byte("not a zip"), 0o644); err != nil {
		t.Fatal(err)
	}
	// boot-test resolves symlinks in the paths it is given.
	forge, broken = ci.Resolve(forge), ci.Resolve(broken)

	code, data := runJSON(t, "--no-deps", forge, broken)
	if code != 1 {
		t.Errorf("exit code = %d, want 1 for the setup failure", code)
	}
	r := decodeReport(t, data)
	if len(r.Results) != 2 {
		t.Fatalf("results = %+v", r.Results)
	}
	skip, setup := r.Results[0], r.Results[1]
	wantSkip := map[string]string{"mrpack": forge, "minecraft": "1.20.1", "loader": "forge"}
	if skip.Pack != "forge-pack" || skip.Status != "skip" || !reflect.DeepEqual(skip.Inputs, wantSkip) {
		t.Errorf("skip = %+v", skip)
	}
	if setup.Pack != "broken" || setup.Stage != "setup" || setup.Status != "fail" || setup.Cause != "harness" ||
		!reflect.DeepEqual(setup.Inputs, map[string]string{"mrpack": broken}) {
		t.Errorf("setup = %+v", setup)
	}
}

func modJar(t *testing.T, fabricModJSON string) []byte {
	t.Helper()
	var buf bytes.Buffer
	zw := zip.NewWriter(&buf)
	w, err := zw.Create("fabric.mod.json")
	if err != nil {
		t.Fatal(err)
	}
	w.Write([]byte(fabricModJSON))
	if err := zw.Close(); err != nil {
		t.Fatal(err)
	}
	return buf.Bytes()
}

// The dependency check reads the jars each side installs; here the library is client-only.
func TestDepCheckFailsTheSideMissingALibrary(t *testing.T) {
	path := filepath.Join(t.TempDir(), "fabric-pack.mrpack")
	f, err := os.Create(path)
	if err != nil {
		t.Fatal(err)
	}
	zw := zip.NewWriter(f)
	for name, body := range map[string][]byte{
		"modrinth.index.json":                              []byte(`{"dependencies":{"minecraft":"1.21.1","fabric-loader":"0.16.14"},"files":[]}`),
		"overrides/mods/caves.jar":                         modJar(t, `{"id":"caves","version":"1.0","depends":{"geckolib":">=4.7","minecraft":"~1.21"}}`),
		"client-overrides/mods/geckolib.jar":               modJar(t, `{"id":"geckolib","version":"4.7.6"}`),
		"overrides/config/fabric_loader_dependencies.json": []byte(`{"version":1,"overrides":{"caves":{"-depends":{"minecraft":""}}}}`),
	} {
		w, err := zw.Create(name)
		if err != nil {
			t.Fatal(err)
		}
		w.Write(body)
	}
	if err := zw.Close(); err != nil {
		t.Fatal(err)
	}
	f.Close()
	path = ci.Resolve(path)

	code, data := runJSON(t, "--no-server", "--no-client", path)
	if code != 1 {
		t.Errorf("exit code = %d, want 1", code)
	}
	r := decodeReport(t, data)
	if len(r.Results) != 1 {
		t.Fatalf("results = %+v", r.Results)
	}
	got := r.Results[0]
	want := "server: caves (mods/caves.jar) requires geckolib >=4.7, which the server doesn't have"
	if got.Stage != "deps" || got.Status != "fail" || got.Outcome != outcomeDeps || got.Cause != "pack" || got.Detail != want {
		t.Errorf("result = %+v", got)
	}
	if len(got.Evidence.LogExcerpts) != 1 || got.Evidence.LogExcerpts[0].Text != want {
		t.Errorf("excerpts = %+v", got.Evidence.LogExcerpts)
	}
}
