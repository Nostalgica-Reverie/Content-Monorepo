package boottest

import (
	"bytes"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestOutcome(t *testing.T) {
	for _, tc := range []struct {
		r    Result
		want string
	}{
		{Result{Status: "pass"}, outcomePass},
		{Result{Status: "skip", Detail: "loader forge is not supported yet"}, outcomeSkipped},
		{Result{Status: "fail", Cause: "harness", Detail: "no Java 21+ found"}, outcomeSetup},
		{Result{Status: "fail", Cause: "game", Detail: "crashed: ---- Minecraft Crash Report ----"}, outcomeGame},
		{Result{Status: "fail", Cause: "game", Detail: "exited (1)"}, outcomeGame},
		{Result{Status: "fail", Cause: "game", Detail: "timed out after 900s"}, outcomeTimeout},
		{Result{Status: "fail", Cause: "game", Detail: "did not stop within 120s"}, outcomeTimeout},
		{Result{Status: "fail", Cause: "game", Detail: "cancelled: received terminated"}, outcomeCancelled},
		{Result{Status: "fail", Cause: "harness", Detail: "Get x: context canceled", Outcome: outcomeCancelled}, outcomeCancelled},
	} {
		if got := tc.r.outcome(); got != tc.want {
			t.Errorf("outcome(%+v) = %q, want %q", tc.r, got, tc.want)
		}
	}
}

func TestTally(t *testing.T) {
	results := []Result{
		{Status: "pass"}, {Status: "pass"},
		{Status: "skip"},
		{Status: "fail", Cause: "harness"},
		{Status: "fail", Cause: "game", Detail: "timed out after 900s"},
		{Status: "fail", Cause: "game", Detail: "timed out after 900s"},
	}
	if got, want := tally(results), "2 passed, 1 skipped, 3 failed (setup 1, timeout 2)"; got != want {
		t.Errorf("tally = %q, want %q", got, want)
	}
	if got, want := tally([]Result{{Status: "pass"}}), "1 passed, 0 skipped, 0 failed"; got != want {
		t.Errorf("tally = %q, want %q", got, want)
	}
}

func TestReportToGitHub(t *testing.T) {
	summary := filepath.Join(t.TempDir(), "summary.md")
	t.Setenv("GITHUB_ACTIONS", "true")
	t.Setenv("GITHUB_STEP_SUMMARY", summary)
	results := []Result{
		{Pack: "a", Stage: "server", Status: "pass", Detail: "ready in 9s"},
		{Pack: "a", Stage: "client", Status: "fail", Cause: "game", Detail: "timed out after 900s"},
		{Pack: "b, c", Stage: "setup", Status: "fail", Cause: "harness", Detail: "PortableMC could not install x (exit 1); 100% done\nlast | lines"},
		{Pack: "d", Stage: "-", Status: "skip", Detail: "loader quilt-loader is not supported yet"},
	}
	var out bytes.Buffer
	if err := reportToGitHub(&out, results); err != nil {
		t.Fatal(err)
	}
	want := "::error title=Boot test timeout%3A a client::timed out after 900s\n" +
		"::error title=Boot test setup%3A b%2C c setup::PortableMC could not install x (exit 1); 100%25 done%0Alast | lines\n" +
		"::notice title=Boot test skipped%3A d -::loader quilt-loader is not supported yet\n"
	if out.String() != want {
		t.Errorf("annotations:\n%s\nwant:\n%s", out.String(), want)
	}
	md, err := os.ReadFile(summary)
	if err != nil {
		t.Fatal(err)
	}
	for _, line := range []string{
		"1 passed, 1 skipped, 2 failed (setup 1, timeout 1)",
		"| a | client | timeout | timed out after 900s |",
		"| b, c | setup | setup | PortableMC could not install x (exit 1); 100% done |",
		"| d | - | skipped | loader quilt-loader is not supported yet |",
	} {
		if !strings.Contains(string(md), line) {
			t.Errorf("summary lacks %q:\n%s", line, md)
		}
	}
	if strings.Contains(string(md), "ready in 9s") {
		t.Error("summary lists a passing stage")
	}
}

func TestReportToGitHubOutsideActions(t *testing.T) {
	t.Setenv("GITHUB_ACTIONS", "")
	t.Setenv("GITHUB_STEP_SUMMARY", "")
	var out bytes.Buffer
	if err := reportToGitHub(&out, []Result{{Status: "fail", Cause: "game"}}); err != nil || out.Len() != 0 {
		t.Errorf("wrote %q, %v outside GitHub Actions", out.String(), err)
	}
}

func TestFirstLineCutsOnRunes(t *testing.T) {
	if got := firstLine("ééé\nrest", 3); got != "é…" {
		t.Errorf("firstLine = %q", got)
	}
}
