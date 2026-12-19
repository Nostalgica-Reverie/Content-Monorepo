package boottest

import (
	"fmt"
	"io"
	"os"
	"strings"
)

// Outcomes group results for CI: why a stage passed, was skipped or failed.
const (
	outcomePass      = "pass"
	outcomeSkipped   = "skipped"
	outcomeDeps      = "deps"    // the mods' own metadata says a side won't load: see deps.go
	outcomeSetup     = "setup"   // the harness couldn't run the game: Java, Xvfb, a download, an installer
	outcomeGame      = "game"    // the game crashed, exited, or left a crash report
	outcomeTimeout   = "timeout" // the game never reached its milestone, or never stopped
	outcomeCancelled = "cancelled"
)

var failOutcomes = []string{outcomeDeps, outcomeSetup, outcomeGame, outcomeTimeout, outcomeCancelled}

func (r Result) outcome() string {
	switch {
	case r.Outcome != "":
		return r.Outcome
	case r.Status == "pass":
		return outcomePass
	case r.Status == "skip":
		return outcomeSkipped
	case strings.HasPrefix(r.Detail, cancelledPrefix):
		return outcomeCancelled
	case r.Cause == "harness":
		return outcomeSetup
	case strings.HasPrefix(r.Detail, timedOutPrefix), strings.HasPrefix(r.Detail, noStopPrefix):
		return outcomeTimeout
	}
	return outcomeGame
}

// tally is the one-line count of results by outcome.
func tally(results []Result) string {
	counts := map[string]int{}
	for _, r := range results {
		counts[r.outcome()]++
	}
	failed := 0
	var kinds []string
	for _, o := range failOutcomes {
		if n := counts[o]; n > 0 {
			failed += n
			kinds = append(kinds, fmt.Sprintf("%s %d", o, n))
		}
	}
	line := fmt.Sprintf("%d passed, %d skipped, %d failed", counts[outcomePass], counts[outcomeSkipped], failed)
	if len(kinds) > 0 {
		line += " (" + strings.Join(kinds, ", ") + ")"
	}
	return line
}

// reportToGitHub annotates each failure and skip on GitHub Actions, and appends a table to the
// job summary when GITHUB_STEP_SUMMARY is set. Elsewhere it does nothing.
func reportToGitHub(w io.Writer, results []Result) error {
	if os.Getenv("GITHUB_ACTIONS") == "true" {
		for _, r := range results {
			level := "error"
			switch r.Status {
			case "pass":
				continue
			case "skip":
				level = "notice"
			}
			title := fmt.Sprintf("Boot test %s: %s %s", r.outcome(), r.Pack, r.Stage)
			fmt.Fprintf(w, "::%s title=%s::%s\n", level, escapeProperty(title), escapeData(r.Detail))
		}
	}
	path := os.Getenv("GITHUB_STEP_SUMMARY")
	if path == "" {
		return nil
	}
	f, err := os.OpenFile(path, os.O_APPEND|os.O_CREATE|os.O_WRONLY, 0o644)
	if err != nil {
		return err
	}
	if _, err := io.WriteString(f, stepSummary(results)); err != nil {
		f.Close()
		return err
	}
	return f.Close()
}

// stepSummary is the job-summary markdown: the tally, then every result that didn't pass.
func stepSummary(results []Result) string {
	var b strings.Builder
	b.WriteString("### Boot test\n\n" + tally(results) + "\n\n")
	var rows []Result
	for _, r := range results {
		if r.Status != "pass" {
			rows = append(rows, r)
		}
	}
	if len(rows) == 0 {
		return b.String()
	}
	b.WriteString("| Pack | Stage | Outcome | Detail |\n| --- | --- | --- | --- |\n")
	for _, r := range rows {
		fmt.Fprintf(&b, "| %s | %s | %s | %s |\n", cell(r.Pack), cell(r.Stage), r.outcome(), cell(firstLine(r.Detail, 300)))
	}
	return b.String() + "\n"
}

func firstLine(s string, limit int) string {
	s, _, _ = strings.Cut(s, "\n")
	if len(s) > limit {
		s = strings.ToValidUTF8(s[:limit], "") + "…"
	}
	return s
}

func cell(s string) string {
	return strings.NewReplacer("|", `\|`, "\r", " ", "\n", " ").Replace(s)
}

// escapeData and escapeProperty escape workflow-command text as GitHub's toolkit does.
func escapeData(s string) string {
	return strings.NewReplacer("%", "%25", "\r", "%0D", "\n", "%0A").Replace(s)
}

func escapeProperty(s string) string {
	return strings.NewReplacer("%", "%25", "\r", "%0D", "\n", "%0A", ":", "%3A", ",", "%2C").Replace(s)
}
