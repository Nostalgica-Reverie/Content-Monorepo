// MonoHelper runs the monorepo's CI steps: LFS fetches, tool downloads, builds, boot tests,
// publishing and automated commits. Each subcommand keeps the flags of the script it replaces.
package main

import (
	"errors"
	"fmt"
	"os"
	"sort"

	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/automation"
	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/boottest"
	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/build"
	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/ci"
	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/gitpush"
	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/lfs"
	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/publish"
	"tangled.org/nostalgica.net/monorepo3/scripts/monohelper/internal/release"
)

var commands = map[string]struct {
	run     func([]string) (int, error)
	summary string
}{
	"lfs-pull":        {lfs.Main, "fetch Git LFS objects (--changed [N] | --all)"},
	"fetch-packwand":  {release.PackwandMain, "fetch the pinned Packwand CLI into packwand-bin"},
	"fetch-packeater": {release.PackeaterMain, "fetch packeater-sidecar and install it next to packwand"},
	"build":           {build.Main, "lint | validate | build the packs touched by HEAD"},
	"boot-test":       {boottest.Main, "boot-test built modpacks (server, then client under Xvfb)"},
	"publish":         {publish.Main, "publish every planned pack/mod variant"},
	"commit-and-push": {gitpush.Main, "commit paths and push to the default branch"},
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
