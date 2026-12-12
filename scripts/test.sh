#!/bin/bash
# Offline test suite (no device). Compiles src/ + tools/ + tests/ into .build/test-out and runs them.
set -eu
cd "$(dirname "$0")/.."
OUT=.build/test-out; rm -rf "$OUT"; mkdir -p "$OUT"
javac -encoding UTF-8 -d "$OUT" src/MapXY.java src/Filter.java src/Capture.java tools/Replay.java tests/RegressionTest.java FilterTest.java handoff/Replay04.java
echo "== FilterTest (v0.4 baseline)";     java -Dstdout.encoding=UTF-8 -cp "$OUT" local.pad.penprobe.FilterTest >/dev/null && echo "PASS"
echo "== RegressionTest";                 java -Dstdout.encoding=UTF-8 -cp "$OUT" local.pad.penprobe.RegressionTest
