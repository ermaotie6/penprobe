#!/usr/bin/env bash
# Compatibility entry point; see README.md for prerequisites.
set -euo pipefail
exec bash "$(dirname "$0")/scripts/build.sh" "$@"
