#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
source tools/setup.sh
cp="build/GTNH-RangeControl-1.4.0.jar:$API:$D/*:$libs"
"$B/javac" --release 8 -proc:none -Xlint:-options -cp "$cp" -d build/group-tests tests/GroupingTest.java
"$B/java" -cp "build/group-tests:$cp" rangecontrol.GroupingTest
