// Package automation runs full automation for every opted-in pack and pushes each version bump.
// Serialized: each bump is pushed to main, which triggers `publish`. Which packs opted in is the
// workspace's full-auto script's answer (.packwandcs/luau/full-auto.luau).
package automation

import (
	"bytes"
	"encoding/json"
	"errors"
	"fmt"
	"os"

	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/ci"
	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/gitpush"
)

const report = "automate-report.json"

func Main(args []string) (int, error) {
	if len(args) > 0 {
		return 2, ci.UsageError{Msg: "full-auto takes no arguments"}
	}
	data, err := ci.RunScript(ci.PackwandBin(), "full-auto")
	if err != nil {
		return 1, err
	}
	var packs []struct {
		ID        string `json:"id"`
		Directory string `json:"directory"`
	}
	if err := json.Unmarshal(data, &packs); err != nil {
		return 1, fmt.Errorf("parsing the full-auto data: %w", err)
	}
	for _, pack := range packs {
		r, err := automate(pack.Directory)
		if err != nil {
			return 1, err
		}
		if r == nil || r["status"] != "ready_to_publish" {
			continue
		}
		message := fmt.Sprintf("release(%s): automated -> %s", str(r["pack_id"]), str(r["new_version"]))
		if code, err := gitpush.CommitAndPush(message, []string{pack.Directory}); code != 0 || err != nil {
			return 1, err
		}
	}
	return 0, nil
}

// automate runs automation for one pack and returns its report, or nil if none was written.
func automate(entry string) (map[string]any, error) {
	if err := ci.Run(ci.PackwandBin(), "automation", "run", entry, "--report", report); err != nil {
		fmt.Fprintf(os.Stderr, "automation failed for %s\n", entry)
	}
	data, err := os.ReadFile(report)
	if errors.Is(err, os.ErrNotExist) {
		return nil, nil
	}
	defer os.Remove(report)
	if err != nil {
		return nil, err
	}
	var r map[string]any
	if err := json.Unmarshal(data, &r); err != nil {
		return nil, fmt.Errorf("%s: %w", report, err)
	}
	var pretty bytes.Buffer
	if json.Indent(&pretty, bytes.TrimSpace(data), "", "  ") == nil {
		fmt.Println(pretty.String())
	}
	return r, nil
}

// str formats a report value the way a Python f-string would for strings and numbers.
func str(v any) string {
	if s, ok := v.(string); ok {
		return s
	}
	b, _ := json.Marshal(v)
	return string(b)
}
