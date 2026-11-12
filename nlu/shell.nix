# Dependencies for the intent-model tools. Start with:  nix-shell nlu/shell.nix
# (untested on NixOS by the author: if a package name differs on your channel, tell Iris what nix says.)
{ pkgs ? import <nixpkgs> {} }:
pkgs.mkShell {
  packages = [
    (pkgs.python3.withPackages (ps: [ ps.numpy ps.scipy ps.scikit-learn ]))
  ];
}
