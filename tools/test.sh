#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
out="build/engine-tests"
mkdir -p "$out"
javac --release 8 -encoding UTF-8 -Xlint:all -d "$out" app/src/{main,test}/java/com/cloudmeadow/game/core/*.java
java -Xmx256m -ea -cp "$out" com.cloudmeadow.game.core.GameChecks "$@"
