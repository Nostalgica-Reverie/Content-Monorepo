// Package automation runs full automation for every opted-in pack and pushes each version bump.
// Serialized: each bump is pushed to main, which triggers `publish`.
package automation

import (
	"bytes"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strings"

	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/ci"
	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/gitpush"
)

const report = "automate-report.json"

func Main(args []string) (int, error) {
	if len(args) > 0 {
		return 2, ci.UsageError{Msg: "full-auto takes no arguments"}
	}
	out, err := ci.Output(ci.PackwandBin(), "automation", "list-full-auto")
	if err != nil {
		return 1, err
	}
	for _, id := range strings.Fields(out) {
		entry := findPack(id)
		if entry == "" {
			continue
		}
		r, err := automate(entry)
		if err != nil {
			return 1, err
		}
		if r == nil || r["status"] != "ready_to_publish" {
			continue
		}
		message := fmt.Sprintf("release(%s): automated -> %s", str(r["pack_id"]), str(r["new_version"]))
		if code, err := gitpush.CommitAndPush(message, []string{entry}); code != 0 || err != nil {
			return 1, err
		}
	}
	return 0, nil
}

func findPack(id string) string {
	for _, category := range ci.PackCategories {
		entry := filepath.Join(category, id)
		if ci.IsFile(filepath.Join(entry, "manifest.json")) {
			return entry
		}
	}
	return ""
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
