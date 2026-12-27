// Package ci holds helpers shared by the MonoHelper subcommands.
package ci

import (
	"bytes"
	"errors"
	"flag"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
)

var PackCategories = []string{"modpacks", "datapacks", "resourcepacks"}

// BuildTargets records what `build build` built, for later steps such as boot-test.
const BuildTargets = "build-targets.json"

// UsageError makes main exit 2, as argparse does for bad arguments.
type UsageError struct{ Msg string }

func (e UsageError) Error() string { return e.Msg }

// Init sets up the environment Packwand runs in: an absolute MPM_STORE (it refuses a relative
// one), and none of the background processes it would leave writing to the store while CI saves
// the store's cache.
func Init() {
	if store := os.Getenv("MPM_STORE"); store != "" {
		os.Setenv("MPM_STORE", Resolve(store))
	}
	for _, name := range []string{"MPM_NO_ENGINE", "MPM_NO_FETCH_SEAL", "MPM_NO_EXPORT_SEAL"} {
		if os.Getenv(name) == "" {
			os.Setenv(name, "1")
		}
	}
}

// Resolve makes a path absolute and resolves symlinks where it exists, like Path.resolve().
func Resolve(path string) string {
	abs, err := filepath.Abs(path)
	if err != nil {
		return path
	}
	if real, err := filepath.EvalSymlinks(abs); err == nil {
		return real
	}
	return abs
}

// PackwandBin is the absolute path to the Packwand CLI fetched by fetch-packwand.
func PackwandBin() string {
	bin := os.Getenv("PACKWAND_BIN")
	if bin == "" {
		bin = "packwand-bin/packwand"
	}
	return Resolve(bin)
}

// Run runs a command with inherited stdio and returns an error if it does not exit 0.
func Run(name string, args ...string) error {
	cmd := exec.Command(name, args...)
	cmd.Stdin, cmd.Stdout, cmd.Stderr = os.Stdin, os.Stdout, os.Stderr
	if err := cmd.Run(); err != nil {
		return fmt.Errorf("%s: %w", describe(name, args), err)
	}
	return nil
}

// Output runs a command and returns its stdout; stderr still reaches the log.
func Output(name string, args ...string) (string, error) {
	var out bytes.Buffer
	cmd := exec.Command(name, args...)
	cmd.Stdout, cmd.Stderr = &out, os.Stderr
	if err := cmd.Run(); err != nil {
		return out.String(), fmt.Errorf("%s: %w", describe(name, args), err)
	}
	return out.String(), nil
}

// Succeeds runs a command and reports whether it exited 0.
func Succeeds(name string, args ...string) bool {
	return Run(name, args...) == nil
}

func GitOutput(args ...string) (string, error) {
	out, err := Output("git", args...)
	return strings.TrimSpace(out), err
}

// RequireEnv returns the variable's value, or an error naming it (and the hint) when unset.
func RequireEnv(name, hint string) (string, error) {
	if value := os.Getenv(name); value != "" {
		return value, nil
	}
	msg := name + " is not set"
	if hint != "" {
		msg += "; " + hint
	}
	return "", errors.New(msg)
}

// IsFile reports whether path exists and is a regular file (following symlinks).
func IsFile(path string) bool {
	info, err := os.Stat(path)
	return err == nil && info.Mode().IsRegular()
}

// ParseInterspersed parses flags that may appear between positionals, as argparse allows.
func ParseInterspersed(fs *flag.FlagSet, args []string) ([]string, error) {
	var positionals []string
	for {
		if err := fs.Parse(args); err != nil {
			return nil, UsageError{err.Error()}
		}
		args = fs.Args()
		if len(args) == 0 {
			return positionals, nil
		}
		positionals = append(positionals, args[0])
		args = args[1:]
	}
}

func describe(name string, args []string) string {
	return strings.Join(append([]string{name}, args...), " ")
}
