{
  description = "MonoHelper CI tools";
  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";
  outputs = { self, nixpkgs }:
    let
      forAllSystems = f: nixpkgs.lib.genAttrs [ "x86_64-linux" "aarch64-linux" ]
        (system: f nixpkgs.legacyPackages.${system});
    in {
      packages = forAllSystems (pkgs: {
        default = pkgs.writeShellApplication {
          name = "monohelper";
          runtimeInputs = [ pkgs.python3 ];
          text = ''exec python3 ${./.}/main.py "$@"'';
        };
      });
      checks = forAllSystems (pkgs: {
        default = pkgs.runCommand "monohelper-tests" { nativeBuildInputs = [ pkgs.python3 pkgs.git ]; } ''
          cd ${./.}
          python3 -B -m unittest
          touch "$out"
        '';
      });
      devShells = forAllSystems (pkgs: {
        default = pkgs.mkShell { packages = [ pkgs.uv pkgs.python3 pkgs.ruff ]; };
      });
    };
}
