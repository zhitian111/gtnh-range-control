#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
source tools/setup.sh
CP="$API:$D/*:$libs"
classes=$(mktemp -d build/range.XXXXXX)
"$B/javac" --release 8 -Xlint:-options -proc:none -encoding UTF-8 -cp "$CP" -d "$classes" src/rangecontrol/*.java
name=GTNH-RangeControl-1.2.0.jar
"$B/jar" --create --file "build/$name" --date=2026-01-01T00:00:00Z -C "$classes" . -C assets .
unzip -tq "build/$name"
(cd build && sha256sum "$name" | tee RangeControl.sha256)
