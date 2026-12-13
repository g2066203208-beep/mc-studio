#!/usr/bin/env bash
# Queue inside the one Qicheng client. Record only after the test camera and terrain are visible.
set -euo pipefail
arm=.qicheng-convoy
camera=.qicheng-convoy.camera
recording=.qicheng-convoy.recording
proof=evidence/qicheng-convoy-proof.txt
raw=$(mktemp evidence/qicheng-convoy-gameplay.XXXXXX.ts)
out="evidence/启程城-带篷车-纯游戏实录-$(date -u +%Y%m%dT%H%M%SZ).mp4"
cap=
cleanup(){
 if [ -n "$cap" ]; then kill -INT "$cap" 2>/dev/null || :; wait "$cap" || :; cap=; fi
 rm -f "$arm" "$camera" "$recording"
}
trap cleanup EXIT
rm -f "$arm" "$camera" "$recording"
touch "$arm"
for i in {1..185}; do
 if [ -s "$camera" ]; then break; fi
 if [ "$proof" -nt "$arm" ] && grep -q '^FAIL' "$proof"; then cat "$proof"; exit 2; fi
 sleep 1
done
test -s "$camera"
ffmpeg -nostdin -hide_banner -y -loglevel warning -f x11grab -framerate 15 -video_size 1280x720 -i "$DISPLAY" \
 -vf scale=960:540 -pix_fmt yuv420p -c:v libx264 -profile:v baseline -preset ultrafast \
 -maxrate 1050k -bufsize 2100k -threads 2 -f mpegts "$raw" >evidence/qicheng-convoy-gameplay-recorder.log 2>&1 &
cap=$!
for i in {1..12}; do
 kill -0 "$cap"
 if [ -s "$raw" ]; then break; fi
 sleep 1
done
test -s "$raw"
touch "$recording"
for i in {1..160}; do
 if [ "$proof" -nt "$recording" ] && grep -qE '^(RESULT|FAIL)' "$proof"; then sleep 3; break; fi
 kill -0 "$cap"
 sleep 1
done
cleanup
ffmpeg -nostdin -y -v error -fflags +discardcorrupt -i "$raw" -c copy -movflags +faststart "$out"
ffmpeg -nostdin -xerror -v error -i "$out" -f null -
rm -f "$raw" # Delete only this run's temporary transport stream after successful decode.
