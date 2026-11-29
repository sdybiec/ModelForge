#!/usr/bin/env bash
# The scene record.sh records: each command typed out, then run for real in the example project.
set -euo pipefail
cd "$1"

say() { printf '\033[2m# %s\033[0m\n' "$1"; sleep 0.8; }
type_out() { local i; for ((i = 0; i < ${#1}; i++)); do printf '%s' "${1:i:1}"; sleep 0.035; done; sleep 0.4; printf '\n'; }
run() { printf '\033[1;32m$\033[0m '; type_out "$1"; eval "$1"; sleep 1.5; }

say "A model, its genmodel, and a pom.xml with the modelforge-maven-plugin <plugin> entry:"
run "ls model"
say "Build: ModelForge generates the model code, then javac compiles it."
run "mvn compile"
run "ls target/generated-sources/emf/org/example/library"
say "Build again: nothing in the model changed, so nothing is generated."
run "mvn compile"
say "Use it: the example's test saves a library as XMI and loads it back."
run "mvn test"
