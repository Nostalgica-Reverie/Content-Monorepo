package boottest

import (
	"encoding/json"
	"io"
	"math"
	"runtime/debug"
)

// reportSchema names the --json format. Each result is shaped like a Packwand verify-report/1 rung
// entry (status, inputs, evidence.log_excerpts, duration_ms), but keeps boot-test's own statuses:
// the consumer maps pass/fail/skip, and Cause, onto its own.
const reportSchema = "boot-test/1"

// Excerpt is a failed game's log tail or one of its crash reports.
type Excerpt struct {
	Source string `json:"source"` // log | crash-report | dep-check
	Path   string `json:"path"`   // the log file; a crash report relative to the instance
	Text   string `json:"text"`
}

type report struct {
	Schema  string         `json:"schema"`
	Harness reportHarness  `json:"harness"`
	Results []reportResult `json:"results"`
}

type reportHarness struct {
	Name    string `json:"name"`
	Version string `json:"version"`
}

type reportResult struct {
	Pack  string `json:"pack"`
	Stage string `json:"stage"`          // deps | server | client | setup | -
	Rung  string `json:"rung,omitempty"` // V5 for the server, V6 for the client
	// pass | fail | skip. A fail's cause is "game" when the game itself failed, "pack" when the
	// dependency check failed it, "harness" when boot-test could not run it (no Java or Xvfb, a
	// download, a panic).
	Status     string            `json:"status"`
	Outcome    string            `json:"outcome"` // see outcome()
	Cause      string            `json:"cause,omitempty"`
	Detail     string            `json:"detail"`
	Seconds    float64           `json:"seconds"`
	DurationMS int64             `json:"duration_ms"`
	Inputs     map[string]string `json:"inputs"`
	Evidence   reportEvidence    `json:"evidence"`
}

type reportEvidence struct {
	LogExcerpts []Excerpt `json:"log_excerpts"`
}

var stageRungs = map[string]string{"server": "V5", "client": "V6"}

func writeReport(w io.Writer, results []Result) error {
	r := report{
		Schema:  reportSchema,
		Harness: reportHarness{Name: "monohelper boot-test", Version: harnessVersion()},
		Results: make([]reportResult, 0, len(results)),
	}
	for _, res := range results {
		inputs := res.Inputs
		if inputs == nil {
			inputs = map[string]string{}
		}
		excerpts := res.Excerpts
		if excerpts == nil {
			excerpts = []Excerpt{}
		}
		r.Results = append(r.Results, reportResult{
			Pack:       res.Pack,
			Stage:      res.Stage,
			Rung:       stageRungs[res.Stage],
			Status:     res.Status,
			Outcome:    res.outcome(),
			Cause:      res.Cause,
			Detail:     res.Detail,
			Seconds:    res.Seconds,
			DurationMS: int64(math.Round(res.Seconds * 1000)),
			Inputs:     inputs,
			Evidence:   reportEvidence{LogExcerpts: excerpts},
		})
	}
	enc := json.NewEncoder(w)
	enc.SetEscapeHTML(false)
	return enc.Encode(r)
}

// harnessVersion is the module version plus, for a build from a checkout, the commit it was built
// from: "(devel)+8c2162af1a2b", with "-dirty" for uncommitted changes.
func harnessVersion() string {
	info, ok := debug.ReadBuildInfo()
	if !ok {
		return "unknown"
	}
	version := info.Main.Version
	if version == "" {
		version = "(devel)"
	}
	var revision string
	var modified bool
	for _, s := range info.Settings {
		switch s.Key {
		case "vcs.revision":
			revision = s.Value
		case "vcs.modified":
			modified = s.Value == "true"
		}
	}
	if revision != "" {
		if len(revision) > 12 {
			revision = revision[:12]
		}
		version += "+" + revision
		if modified {
			version += "-dirty"
		}
	}
	return version
}
