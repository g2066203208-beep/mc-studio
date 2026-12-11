set -euo pipefail
Q="${HEAVEN_UI_SCRIPT:-$(dirname "$0")/heaven-ui.py}"
shot(){ ffmpeg -v error -y -f x11grab -video_size 1280x720 -i "$DISPLAY" -frames:v 1 -update 1 "$D/$1.png"; }
python "$Q" key:F5 wait:1.2
python "$Q" key:slash wait:.8 text:qasplitaxis key:Return wait:3
for i in $(seq 1 82); do
  if grep -q 'X0_AXIS_TARGET_READY' "$D/live.log"; then break; fi
  sleep 1
done
grep -q 'X0_AXIS_START' "$D/live.log" || exit 51
grep -q 'PORTAL_DESTINATION_NATIVE finalized target renderer dimension=minecraft:the_nether' "$D/live.log" || exit 52
shot before-flight
ffmpeg -hide_banner -v warning -nostdin -y -thread_queue_size 64 -f x11grab -framerate 30 -video_size 1280x720 -i "$DISPLAY" -t 62 -an -vf format=yuv420p -c:v libx264 -preset ultrafast -crf 25 -threads 2 -movflags +faststart "$D/raw.mp4" > "$D/capture.log" 2>&1 &
rec=$!
trap 'kill -INT "$rec" 2>/dev/null || true; wait "$rec" || true' EXIT
sleep 1
python "$Q" down:w wait:60 up:w
sleep 1
wait "$rec"
trap - EXIT
shot end-flight
rg 'X0_AXIS_|PORTAL_DESTINATION|PORTAL_NATIVE_DRAW_PROOF|PORTAL_NATIVE_DEPTH_SEED|PORTAL_NATIVE_VISIBILITY' "$D/live.log" > "$D/evidence.txt"
