set -euo pipefail
Q="${HEAVEN_UI_SCRIPT:-$(dirname "$0")/heaven-ui.py}"
cmd(){ python "$Q" key:slash wait:.55 "text:$*" key:Return wait:.8; }
photo(){ ffmpeg -v error -y -f x11grab -video_size 1280x720 -i "$DISPLAY" -frames:v 1 -update 1 "$D/$1.png"; }
cmd 'gamemode survival'
cmd 'execute in minecraft:overworld run time set noon'
cmd 'execute in minecraft:overworld run forceload add -80 -80 79 79'
cmd 'execute in angel_cloud_gate:heaven run forceload add -32 -32 31 31'
# Disposable test world: clear the complete swept shaft, not just visible blocks at the mouth.
cmd 'execute in angel_cloud_gate:heaven run fill -20 113 -20 20 130 20 air'
cmd 'execute in angel_cloud_gate:heaven run fill -20 96 -20 20 112 20 air'
# Empty only the assembly lane in the disposable QA save; existing structures restore byte-for-byte.
cmd 'execute in angel_cloud_gate:heaven run fill -12 129 -18 12 139 18 air'
cmd 'execute in angel_cloud_gate:heaven if block 0 127 0 air run setblock 0 127 0 angel_cloud_gate:cloud_pane'
cmd 'execute in minecraft:overworld if block 0 224 0 air run setblock 0 224 0 angel_cloud_gate:cloud_pane'
cmd 'execute in angel_cloud_gate:heaven if block 1 126 0 air run setblock 1 126 0 minecraft:smooth_stone'
cmd 'execute in angel_cloud_gate:heaven run tp @s 1.48 127.4 0.5 90 62'
sleep 4
photo before
python "$Q" mouse:1,2.15 wait:.5
grep -q 'opened via actual survival break.*y=127' "$D/live.log" || exit 41
# Before recording, prepare a physical path and orient the player at the start.
cmd 'fill 13 131 -2 20 136 2 air replace angel_cloud_gate:cloud_block'
cmd 'fill 14 132 -2 24 132 2 minecraft:smooth_stone'
# Start on real dock; a shallower angle clears its front lip rather than pointing at the floor.
cmd 'fill 14 132 -2 15 132 2 minecraft:glass'
cmd 'tp @s 17.9 133 0.5 90 72'
# Remove the temporary glass-breaking step after moving to the dock; it sits under the hull keel.
cmd 'execute in angel_cloud_gate:heaven if block 1 126 0 minecraft:smooth_stone run setblock 1 126 0 minecraft:air'
sleep 1
ffmpeg -hide_banner -v warning -nostdin -y -thread_queue_size 64 -f x11grab -framerate 30 -video_size 1280x720 -i "$DISPLAY" -t 70 -an -vf format=yuv420p -c:v libx264 -preset ultrafast -crf 22 -threads 2 -movflags +faststart "$D/raw.mp4" > "$D/capture.log" 2>&1 &
rec=$!
finish(){
 if kill -0 "$rec" 2>/dev/null; then kill -INT "$rec" 2>/dev/null||true; fi
 wait "$rec"||true
}
trap finish EXIT
sleep .6
python "$Q" down:w wait:.32 up:w wait:3.2
for i in $(seq 1 32); do
    if grep -q 'NATIVE_DETACHED built 100 real chunks' "$D/live.log" && grep -q 'NATIVE_TARGET_CLOUD_DRAW' "$D/live.log"; then break; fi
    sleep .65
done
sleep 2
photo edge-preview || true
# Return the view toward the horizon and stage only the vessel, not the player.
# Turn using pointer input; do not send a teleport packet inside the recorded route.
python "$Q" rel:0,-190 wait:1.2
cmd 'sablerspanlab'
if ! grep -q 'SABLE_SHOWCASE_HULL width=26 length=37' "$D/live.log"; then sleep 2; fi
photo full-vessel || true
grep -q 'SABLE_SHOWCASE_HULL width=26 length=37' "$D/live.log" || exit 42
# Walk from the edge/dock directly onto the hull. The test releases the hull only after 22 native contact ticks.
python "$Q" down:w wait:.61 up:w wait:.2
python "$Q" down:w wait:.19 up:w wait:.8
# Verify independent movement after the native post-transfer contact window, never move on a failed flight.
for i in $(seq 1 26); do
   grep -q 'SABLE_OCCUPIED_POST destination=minecraft:overworld nativeDeckTicks=24/24' "$D/live.log" && break
   sleep .65
done
if grep -q 'SABLE_OCCUPIED_POST destination=minecraft:overworld nativeDeckTicks=24/24' "$D/live.log"; then
    python "$Q" down:w wait:.26 up:w wait:3
fi
sleep 5
photo outcome || true
rg 'SABLE_SHOWCASE|SABLE_RIDER_SPAN_(BEGIN|RELEASE|RESULT|FAIL)|SABLE_OCCUPIED_(TRANSFER|POST)|NATIVE_TARGET_CLOUD_DRAW|opened via actual' "$D/live.log" >"$D/evidence.txt"
# Automation completion is not a successful crossing. No video is called seamless without later human visual review.
if grep -q 'SABLE_RIDER_SPAN_FAIL' "$D/live.log" ||
   ! grep -q 'SABLE_RIDER_SPAN_RESULT.*tailClear=true transferred=true' "$D/live.log" ||
   ! grep -q 'SABLE_OCCUPIED_POST destination=minecraft:overworld nativeDeckTicks=24/24 stillAlive=true' "$D/live.log"; then
  printf 'FAIL: ship tail and 24 consecutive native destination deck ticks are both required.\n' >&2
  exit 43
fi
