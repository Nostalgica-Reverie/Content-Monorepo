package boottest

import (
	"os"
	"slices"
	"testing"
)

func TestHeadlessEnvForcesSDLOntoEGLUnlessSet(t *testing.T) {
	t.Setenv("SDL_VIDEO_FORCE_EGL", "") // restores the variable after the test
	os.Unsetenv("SDL_VIDEO_FORCE_EGL")
	if env := headlessEnv(":7"); !slices.Contains(env, "SDL_VIDEO_FORCE_EGL=1") {
		t.Errorf("SDL_VIDEO_FORCE_EGL isn't 1 by default: %v", env)
	}
	t.Setenv("SDL_VIDEO_FORCE_EGL", "0")
	if env := headlessEnv(":7"); !slices.Contains(env, "SDL_VIDEO_FORCE_EGL=0") {
		t.Errorf("an explicit SDL_VIDEO_FORCE_EGL was replaced: %v", env)
	}
}
