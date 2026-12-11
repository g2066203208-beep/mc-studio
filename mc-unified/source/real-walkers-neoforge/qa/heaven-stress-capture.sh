#!/usr/bin/env bash
set -euo pipefail
: "${D:?evidence path required}"
mkdir -p "$D"
Q="$PWD/qa/heaven-ui.py"
cmd(){ python3 "$Q" key:slash wait:.35 "text:$*" key:Return wait:.45; }
photo(){ ffmpeg -hide_banner -loglevel error -y -f x11grab -video_size 1280x720 -i "$DISPLAY" -frames:v 1 "$D/$1.png" || true; }
# Capture setup as a separate diagnostic; the actual flight is never edited or accelerated.
gradle --no-daemon -I qa/source-client.init.gradle -PmodDependenciesDir="$PWD/live-qa/mods" -PqaWideHeaven=true -PqaOccupiedRoundTrip=true runClient >"$D/live.log" 2>&1 &
client=$!
rec=''
cleanup(){ if [[ -n "$rec" ]]; then kill -INT "$rec" 2>/dev/null || true; wait "$rec" || true; fi; kill "$client" 2>/dev/null || true; }
trap cleanup EXIT
for i in $(seq 1 900); do
    if xdotool search --onlyvisible --name 'Minecraft' >/dev/null 2>&1 && grep -Eqi 'Created: .*atlas|Reloading ResourceManager' "$D/live.log"; then break; fi
    kill -0 "$client" 2>/dev/null || { tail -100 "$D/live.log"; exit 10; }
    sleep 1
done
# The previous capture proved the first-run accessibility welcome obscured the title.
# Set the onboarding option before launch; additionally handle the real observed welcome screen.
# Source QA uses the vanilla CreateWorldScreen lifecycle rather than fixed creation coordinates.
for i in $(seq 1 360); do
    grep -q 'joined the game' "$D/live.log" && break
    kill -0 "$client" 2>/dev/null || { tail -120 "$D/live.log"; exit 10; }
    if grep -q 'HEAVEN_QA_SCREEN .*AccessibilityOnboardingScreen' "$D/live.log" && ! grep -q 'HEAVEN_QA_OPEN_FRESH' "$D/live.log" && [[ "$i" -ge 10 ]]; then
        python3 "$Q" click:640,688 wait:1
    fi
    if grep -q 'HEAVEN_QA_SCREEN .*ConfirmScreen.*experimental' "$D/live.log" && ! grep -q 'HEAVEN_QA_ACCEPT_EXPERIMENTAL' "$D/live.log" && (( i % 10 == 0 )); then
        # Actual screenshot verified this is the experimental world warning Yes button.
        python3 "$Q" click:480,332 wait:1
    fi
    if (( i % 30 == 0 )); then photo "startup-$i"; fi
    sleep 1
done
photo entered-world
ffmpeg -hide_banner -loglevel warning -nostdin -y -thread_queue_size 128 -f x11grab -framerate 20 -video_size 1280x720 -i "$DISPLAY" -t 900 -an -vf format=yuv420p -c:v libx264 -preset ultrafast -crf 23 -threads 2 -movflags +faststart "$D/flight-uncut.mp4" >"$D/capture.log" 2>&1 &
rec=$!
if ! grep -q 'joined the game' "$D/live.log"; then
    sleep 15
    tail -150 "$D/live.log" >&2
    echo 'Client world entry not verified; recording is a failed diagnostic, not flight.' >&2
    exit 11
fi
# All setup takes place in the disposable Actions world. Existing physical script originally
# stops after one descent. Retain the manual gate break and real walk onto the hull.
cmd 'angelgate setup'
cmd 'gamemode survival'
cmd 'execute in minecraft:overworld run time set noon'
cmd 'execute in minecraft:overworld run forceload add -80 -80 79 79'
cmd 'execute in angel_cloud_gate:heaven run forceload add -32 -32 31 31'
cmd 'execute in angel_cloud_gate:heaven run fill -20 113 -20 20 130 20 air'
cmd 'execute in angel_cloud_gate:heaven run fill -20 96 -20 20 112 20 air'
cmd 'execute in angel_cloud_gate:heaven run fill -12 129 -18 12 139 18 air'
cmd 'execute in angel_cloud_gate:heaven run setblock 0 127 0 angel_cloud_gate:cloud_pane'
cmd 'execute in minecraft:overworld run setblock 0 224 0 angel_cloud_gate:cloud_pane'
cmd 'execute in angel_cloud_gate:heaven run setblock 1 126 0 minecraft:smooth_stone'
cmd 'execute in angel_cloud_gate:heaven run fill 14 132 -2 24 132 2 minecraft:polished_deepslate'
cmd 'execute in angel_cloud_gate:heaven run tp @s 1.48 127.4 0.5 90 62'
sleep 4
python3 "$Q" mouse:1,2.15 wait:.5
grep -q 'opened via actual survival break.*y=127' "$D/live.log" || { photo gate-failed; exit 41; }
cmd 'tp @s 17.9 133 0.5 90 34'
cmd 'execute in angel_cloud_gate:heaven if block 1 126 0 minecraft:smooth_stone run setblock 1 126 0 minecraft:air'
python3 "$Q" key:F5 wait:1.2
python3 "$Q" down:w wait:.32 up:w wait:3.2
for i in $(seq 1 60); do
    grep -q 'NATIVE_DETACHED built 100 real chunks' "$D/live.log" && break
    sleep 1
done
cmd 'sablerspanlab'
sleep 4
grep -q 'SABLE_SHOWCASE_HULL width=26 length=37' "$D/live.log" || { photo hull-failed; exit 42; }
python3 "$Q" down:w wait:.61 up:w wait:.2 down:w wait:.19 up:w wait:.8
# No edits or restarts: capture full ten-minute physical run or the failure in the same stream.
for i in $(seq 1 780); do
    if grep -q 'SABLE_ROUND_TRIP_PHYSICAL_COMPLETE' "$D/live.log"; then break; fi
    if grep -qE 'SABLE_(ROUND_TRIP_FAIL|RIDER_SPAN_FAIL)' "$D/live.log"; then sleep 15; break; fi
    kill -0 "$client" 2>/dev/null || break
    sleep 1
done
photo outcome
grep -E 'DECK_COMBAT|SABLE_SCENIC_FLIGHT|SABLE_ROUND_TRIP|SABLE_OCCUPIED|NATIVE_SCENE|Iris|Touch.n Motion|FA-Details' "$D/live.log" >"$D/evidence.txt" || true
grep -q 'SABLE_ROUND_TRIP_PHYSICAL_COMPLETE' "$D/live.log" || exit 43
# The full requested acceptance must additionally verify actual combat and native rendering.
echo 'Physical round trip alone does not certify NPC combat or seamless visual continuity.' >&2
exit 44
