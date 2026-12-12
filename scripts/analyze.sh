#!/bin/bash
# Replay one capture through the shipped Filter and a small parameter sweep. Usage: bash scripts/analyze.sh captures/x.tsv
set -eu
cd "$(dirname "$0")/.."
OUT=.build/test-out; bash scripts/test.sh >/dev/null
F="$1"
R="java -Dstdout.encoding=UTF-8 -cp $OUT local.pad.penprobe.Replay"
echo "### shipped parameters (should match the device record)"; $R "$F" --quiet
for b in 0 48 96; do echo "### bridge-ms=$b"; $R "$F" --bridge-ms $b --quiet | sed -n '1,2p;4,4p'; done
for j in 40 56 80; do echo "### join-px=$j"; $R "$F" --join-px $j --quiet | sed -n '1,1p;3,4p'; done
for m in 8 10 12; do echo "### large-major=$m"; $R "$F" --large-major $m --quiet | sed -n '1,1p;3,4p'; done
echo "### kernel clock"; $R "$F" --clock kernel --quiet | sed -n '1,1p;3,4p'
