{
  description = "Tools for working on Monorepo3";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";

  outputs =
    { self, nixpkgs }:
    let
      system = "x86_64-linux";
      pkgs = nixpkgs.legacyPackages.${system};

      # MonoHelper holds the only Packwand pin, so CI and this shell always run the same build.
      source = builtins.replaceStrings [ "\n" ] [ " " ] (
        builtins.readFile ./scripts/monohelper/release.py
      );
      pin =
        pattern:
        let
          found = builtins.match ".*${pattern}.*" source;
        in
        if found == null then
          throw "flake.nix: the Packwand pin in scripts/monohelper/release.py has moved"
        else
          builtins.head found;
      version = pin ''"packwand-v([0-9.]+)"'';
      tag = pin ''"PACKWAND_TAG_ID"[^"]*"([0-9a-f]{40})"'';
      sha256 = pin ''"PACKWAND_SHA256"[^"]*"([0-9a-f]{64})"'';

      packwand = pkgs.stdenvNoCC.mkDerivation {
        pname = "packwand";
        inherit version;
        src = pkgs.fetchurl {
          name = "packwand-${version}-linux-x64.tar.gz";
          url = "https://tangled.org/omoso.tngl.sh/packtools/tags/${tag}/download/packwand-cli-linux-x64.tar.gz";
          inherit sha256;
        };
        dontConfigure = true;
        dontBuild = true;
        dontFixup = true;
        installPhase = ''
          mkdir -p "$out"
          cp -a . "$out"
        '';
        doInstallCheck = true;
        installCheckPhase = ''
          HOME=$TMPDIR "$out/bin/packwand" version
        '';
        meta = {
          description = "Manages Minecraft modpacks as packages";
          homepage = "https://tangled.org/omoso.tngl.sh/packtools";
          license = pkgs.lib.licenses.mit;
          mainProgram = "packwand";
          platforms = [ system ];
        };
      };

      monohelper = pkgs.writeShellScriptBin "monohelper" ''
        exec "$(${pkgs.git}/bin/git rev-parse --show-toplevel)/scripts/monohelper/monohelper" "$@"
      '';

      linters = [
        pkgs.python3
        pkgs.ruff
        pkgs.selene
        pkgs.uv
      ];
    in
    {
      packages.${system} = {
        inherit packwand;
        default = packwand;
      };

      devShells.${system} = {
        default = pkgs.mkShellNoCC {
          packages = linters ++ [
            packwand
            monohelper
            pkgs.actionlint
            pkgs.git
            pkgs.git-lfs
            pkgs.jdk25
            pkgs.shellcheck
          ];
          PACKWAND_BIN = "${packwand}/bin/packwand";
        };
        # What the lint workflows use, so they don't download Packwand and Java
        lint = pkgs.mkShellNoCC { packages = linters; };
      };

      checks.${system} = {
        inherit packwand;
        monohelper =
          pkgs.runCommand "monohelper-tests"
            {
              nativeBuildInputs = [
                pkgs.git
                pkgs.python3
              ];
            }
            ''
              cd ${./scripts/monohelper}
              python3 -B -m unittest
              touch "$out"
            '';
      };
    };
}
