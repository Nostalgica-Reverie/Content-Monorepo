{
  # For local development and `nix flake check` only; CI builds MonoHelper from the checkout
  # with `go build`, so a tool change and the workflow using it land in one commit.
  # Evaluate from a GIT_LFS_SKIP_SMUDGE=1 clone: a flake in a subdirectory copies the whole
  # repository into the store, and a smudged worktree holds every LFS binary.
  description = "MonoHelper: the monorepo's CI steps";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";

  outputs =
    { self, nixpkgs }:
    let
      systems = [
        "x86_64-linux"
        "aarch64-linux"
      ];
      forAllSystems = f: nixpkgs.lib.genAttrs systems (system: f nixpkgs.legacyPackages.${system});
    in
    {
      packages = forAllSystems (pkgs: {
        default = pkgs.buildGoModule {
          pname = "monohelper";
          version = self.shortRev or self.dirtyShortRev or "dev";
          src = ./.;
          # Standard library only.
          vendorHash = null;
          env.CGO_ENABLED = "0";
          ldflags = [ "-s" "-w" ];
          meta.mainProgram = "monohelper";
        };
      });

      # buildGoModule runs `go test ./...` in its check phase.
      checks = forAllSystems (pkgs: {
        default = self.packages.${pkgs.stdenv.hostPlatform.system}.default;
      });

      devShells = forAllSystems (pkgs: {
        default = pkgs.mkShell {
          packages = [
            pkgs.go
            pkgs.gopls
          ];
        };
      });
    };
}
