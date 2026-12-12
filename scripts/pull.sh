#!/usr/bin/env bash
# Pull complete debug captures locally. Usage: bash scripts/pull.sh SERIAL
set -euo pipefail
cd "$(dirname "$0")/.."
ADB=${ADB:-adb}
S=${1:?Specify the authorized tablet serial (adb devices -l)}
export MSYS_NO_PATHCONV=1
mkdir -p captures
files=$("$ADB" -s "$S" shell 'if [ -d /data/local/tmp/penprobe-debug ]; then ls /data/local/tmp/penprobe-debug; fi' | tr -d '\r')
while IFS= read -r f; do
 [[ $f =~ ^capture-[a-zA-Z0-9.-]+\.tsv$ ]] || continue
 [[ ! -e "captures/$f" ]] || continue
 tmp=$(mktemp captures/.pull.XXXXXX)
 if "$ADB" -s "$S" pull "/data/local/tmp/penprobe-debug/$f" "$tmp" >/dev/null && tail -n 1 "$tmp" | grep -q $'^#end\t'; then
  mv "$tmp" "captures/$f"
  echo "pulled $f"
 else
  rm -f "$tmp"
  echo "skipped $f (unavailable or incomplete)" >&2
 fi
done <<< "$files"
