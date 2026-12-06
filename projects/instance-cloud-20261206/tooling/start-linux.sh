#!/usr/bin/env bash
# Dev client; never copy or require a player's world.
set -euo pipefail
: "${1:?Usage: start-linux.sh NEW_INSTANCE_PATH [optional explicitly selected local test world]}"
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
runtime="$(realpath -- "$1")"
[[ -f "$runtime/native/build.gradle" && -d "$runtime/mods" ]] || { echo 'Run install.py first.' >&2; exit 1; }
args=()
if [[ -n "${2:-}" ]]; then args+=("-PquickWorld=$2"); fi
export LIBGL_ALWAYS_SOFTWARE=1 LP_NUM_THREADS=4 ALSOFT_DRIVERS=null
xvfb-run -a -s '-screen 0 1280x720x24' bash "$root/mod/gradlew" --no-daemon -p "$runtime/native" runClient "-PrunDir=$runtime" "${args[@]}"
