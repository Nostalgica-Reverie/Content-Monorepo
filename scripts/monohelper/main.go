// MonoHelper runs the monorepo's CI steps: LFS fetches, tool downloads, builds, boot tests,
// publishing and automated commits. Each subcommand keeps the flags of the script it replaces.
package main

import (
	"errors"
	"fmt"
	"os"
	"sort"

	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/automation"
	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/boottest"
	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/build"
	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/ci"
	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/gitpush"
	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/lfs"
	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/prepush"
	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/publish"
	"github.com/Nostalgica-Reverie/Content-Monorepo/scripts/monohelper/internal/release"
)

var commands = map[string]struct {
	run     func([]string) (int, error)
	summary string
}{
	"lfs-pull":        {lfs.Main, "fetch Git LFS objects (--changed [N] [--tag T] | --all)"},
	"fetch-packwand":  {release.PackwandMain, "fetch the pinned Packwand CLI into packwand-bin"},
	"build":           {build.Main, "lint | validate | build what the push changed (ci-plan)"},
	"boot-test":       {boottest.Main, "boot-test built modpacks (dependency check, server, then client under Xvfb)"},
	"dep-check":       {boottest.DepCheckMain, "check built modpacks' mod dependencies on each side, without booting"},
	"publish":         {publish.Main, "publish every planned modpack variant"},
	"commit-and-push": {gitpush.Main, "commit paths and push to the default branch"},
	"pre-push":        {prepush.Main, "preview what CI will do with <base> [head] (the pre-push hook)"},
	"ci-tag":          {gitpush.TagMain, "mark HEAD as where a workflow last finished (push to main only)"},
	"open-pr":         {gitpush.PullRequestMain, "commit paths to a branch and open (or update) its pull request"},
	"full-auto":       {automation.Main, "run full automation for opted-in packs"},
}

func main() {
	if len(os.Args) < 2 || os.Args[1] == "-h" || os.Args[1] == "--help" || os.Args[1] == "help" {
		usage()
		if len(os.Args) < 2 {
			os.Exit(2)
		}
		return
	}
	cmd, ok := commands[os.Args[1]]
	if !ok {
		fmt.Fprintf(os.Stderr, "monohelper: unknown command %q\n\n", os.Args[1])
		usage()
		os.Exit(2)
	}
	ci.Init()
	code, err := cmd.run(os.Args[2:])
	if err != nil {
		fmt.Fprintf(os.Stderr, "monohelper %s: %v\n", os.Args[1], err)
		var usageErr ci.UsageError
		if errors.As(err, &usageErr) {
			code = 2
		} else if code == 0 {
			code = 1
		}
	}
	os.Exit(code)
}

func usage() {
	fmt.Fprintln(os.Stderr, "usage: monohelper <command> [arguments]\n\ncommands:")
	names := make([]string, 0, len(commands))
	for name := range commands {
		names = append(names, name)
	}
	sort.Strings(names)
	for _, name := range names {
		fmt.Fprintf(os.Stderr, "  %-16s %s\n", name, commands[name].summary)
	}
}
