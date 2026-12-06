#!/usr/bin/env bash
# Private native Minecraft display relay. Run in a dedicated isolated X session.
set -euo pipefail
: "${DISPLAY:?Run inside an isolated Xvfb or dedicated game display}"
: "${VNC_PASSWORD_FILE:?Set to a private x11vnc password file, created interactively}"
[[ -f "$VNC_PASSWORD_FILE" && ! -L "$VNC_PASSWORD_FILE" && -O "$VNC_PASSWORD_FILE" ]] || { echo 'Invalid password file' >&2; exit 1; }
[[ "$(stat -c '%a' "$VNC_PASSWORD_FILE")" == 600 ]] || { echo 'Password file must have mode 600' >&2; exit 1; }
mode="${1:---view-only}"; shift || true
case "$mode" in --view-only) flags=(-viewonly);; --control) flags=();; *) echo 'Usage: relay.sh [--view-only|--control] -- game command ...' >&2; exit 2;; esac
[[ "${1:-}" == -- ]] && shift
(( $# > 0 )) || { echo 'Missing native game command' >&2; exit 2; }
for cmd in x11vnc websockify; do command -v "$cmd" >/dev/null; done
webroot="${NOVNC_WEBROOT:-/usr/share/novnc}"
[[ -f "$webroot/vnc.html" ]] || { echo 'noVNC web assets not found' >&2; exit 1; }
vp="${VNC_PORT:-5901}"; wp="${NOVNC_PORT:-6080}"
for p in "$vp" "$wp"; do [[ "$p" =~ ^[0-9]{4,5}$ ]] && (( 10#$p >= 1024 && 10#$p <= 65535 )) || exit 2; done
pids=()
cleanup(){ for pid in "${pids[@]}"; do kill "$pid" 2>/dev/null || true; done; wait 2>/dev/null || true; }
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
x11vnc -display "$DISPLAY" -localhost -rfbport "$vp" -rfbauth "$VNC_PASSWORD_FILE" -forever -shared "${flags[@]}" &
pids+=("$!")
sleep 2
kill -0 "${pids[0]}"
websockify --web "$webroot" "127.0.0.1:$wp" "127.0.0.1:$vp" &
pids+=("$!")
sleep 2
kill -0 "${pids[1]}"
echo "Private noVNC relay: loopback port $wp; mode $mode. Configure authenticated HTTPS separately."
"$@" &
pids+=("$!")
# Exit if any required component dies; never leave an unattended relay.
wait -n "${pids[@]}"
