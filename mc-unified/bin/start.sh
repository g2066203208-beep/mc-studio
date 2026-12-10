#!/usr/bin/env bash
set -euo pipefail
B="$(cd "$(dirname "$0")/.." && pwd)"
T="$B/runtime"
R="$B/instance"
mkdir -p "$R/logs" "$T/screen-cache"
exec 9>"$T/current.lock"
flock -n 9 || { echo 'NeoForge already running'; exit 1; }
export MC_DISPLAY_NUMBER="${MC_DISPLAY_NUMBER:-177}"
export DISPLAY="127.0.0.1:$MC_DISPLAY_NUMBER" LIBGL_ALWAYS_SOFTWARE=1 LP_NUM_THREADS=4 ALSOFT_DRIVERS="${ALSOFT_DRIVERS:-null}"
export LD_PRELOAD="$T/toolchain/x11/loopback.so"
export XDG_CACHE_HOME="$T/screen-cache"
export XAUTHORITY="$(mktemp "$T/auth.XXXXXXXX")"
python - <<'PY'
import os,struct,secrets
with open(os.environ['XAUTHORITY'],'wb') as f:
 f.write(struct.pack('>H',65535))
 for s in (b'',os.environ['MC_DISPLAY_NUMBER'].encode(),b'MIT-MAGIC-COOKIE-1',secrets.token_bytes(16)):
  f.write(struct.pack('>H',len(s))+s)
PY
"$T/toolchain/x11/usr/bin/Xvfb" ":${MC_DISPLAY_NUMBER}" -auth "$XAUTHORITY" -screen 0 1280x720x24 -listen tcp -nolisten unix -nolisten local +extension GLX -noreset >"$R/logs/display.log" 2>&1 &
xp=$!
trap 'kill "$xp" 2>/dev/null || :; rm -f "$XAUTHORITY"' EXIT
for _ in {1..30}; do if xdpyinfo >/dev/null 2>&1; then break; fi; sleep .2; done
xdpyinfo >/dev/null
cd "$R"
exec_console="$R/logs/console.log"
"$T/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin/java" @"$T/build/moddev/clientRunVmArgs.txt" -cp "$(cat "$T/classpath")" @"$T/program-args" "$@" >"$exec_console" 2>&1
