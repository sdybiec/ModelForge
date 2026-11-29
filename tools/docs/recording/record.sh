#!/usr/bin/env bash
# Records docs/assets/casts/generation-run.cast: ModelForge generating examples/library-basic, for the docs site's
# asciinema player. Every command in it really runs; only the typing is simulated.
#
#   pip install asciinema==2.4.0
#   tools/docs/recording/record.sh
#
# Needs JDK 17+ and Maven on the PATH, and ModelForge (the release the examples name) resolvable: see
# examples/README.md. The project is copied to /tmp/modelforge-demo/library-basic, so that is the path the recording
# shows, and its build runs once before recording, so the recording shows no downloads.
set -euo pipefail

repo=$(cd "$(dirname "$0")/../../.." && pwd)
demo=/tmp/modelforge-demo/library-basic
cast="$repo/docs/assets/casts/generation-run.cast"

rm -rf "$demo" && mkdir -p "$(dirname "$demo")"
cp -r "$repo/examples/library-basic" "$demo"
rm -rf "$demo/target"
mkdir -p "$demo/.mvn" && echo "--no-transfer-progress" > "$demo/.mvn/maven.config"
(cd "$demo" && mvn -q -B compile >/dev/null && mvn -q -B clean >/dev/null)   # warm the local repository

java_home=$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")
# A clean environment: nothing from this machine (proxy settings, JVM options, a long prompt) in the recording.
env -i HOME="$HOME" PATH="$PATH" JAVA_HOME="$java_home" TERM=xterm-256color LANG=C.UTF-8 SHELL=/bin/bash \
  asciinema rec --overwrite --quiet --cols 112 --rows 30 --idle-time-limit 1.5 \
    --title "ModelForge: generating EMF model code in a Maven build" \
    --command "bash $repo/tools/docs/recording/scene.sh $demo" "$cast"
echo "wrote $cast"
