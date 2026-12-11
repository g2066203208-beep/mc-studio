#!/usr/bin/env bash
set -euo pipefail
: "${D:?evidence path required}"
mkdir -p "$D"
Q="$PWD/qa/heaven-ui.py"
cmd(){ python3 "$Q" key:slash wait:.35 "text:$*" key:Return wait:.45; }
photo(){ ffmpeg -hide_banner -loglevel error -y -f x11grab -video_size 1280x720 -i "$DISPLAY" -frames:v 1 "$D/$1.png" || true; }
# Capture setup as a separate diagnostic; the actual flight is never edited or accelerated.
rm -f live-qa/heaven-capture-ready live-qa/heaven-capture-ready.client-dimension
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
ffmpeg -hide_banner -loglevel warning -nostdin -y -thread_queue_size 128 -f x11grab -framerate 20 -video_size 1280x720 -i "$DISPLAY" -t 1200 -an -vf format=yuv420p -c:v libx264 -preset ultrafast -crf 23 -threads 2 -movflags +faststart "$D/flight-uncut.mp4" >"$D/capture.log" 2>&1 &
rec=$!
if ! grep -q 'joined the game' "$D/live.log"; then
    sleep 15
    tail -150 "$D/live.log" >&2
    echo 'Client world entry not verified; recording is a failed diagnostic, not flight.' >&2
    exit 11
fi
# Start integrated-server setup only after the real video recorder is live.
sleep 2
kill -0 "$rec"
touch live-qa/heaven-capture-ready
for i in $(seq 1 360); do
    grep -q 'HEAVEN_CAPTURE_BOARDING' "$D/live.log" && break
    if grep -qE 'HEAVEN_CAPTURE_FAIL|SABLE_RIDER_SPAN_FAIL' "$D/live.log"; then break; fi
    sleep 1
done
photo boarding
if ! grep -q 'HEAVEN_CAPTURE_BOARDING' "$D/live.log"; then
    tail -160 "$D/live.log" >&2
    sleep 10
    exit 42
fi
# No edits or restarts: capture full ten-minute physical run or the failure in the same stream.
for i in $(seq 1 1000); do
    if grep -q 'SABLE_ROUND_TRIP_PHYSICAL_COMPLETE' "$D/live.log"; then break; fi
    if grep -qE 'SABLE_(ROUND_TRIP_FAIL|RIDER_SPAN_FAIL)' "$D/live.log"; then sleep 15; break; fi
    kill -0 "$client" 2>/dev/null || break
    sleep 1
done
photo outcome
grep -E 'HEAVEN_CAPTURE|DECK_COMBAT|SABLE_SCENIC_FLIGHT|SABLE_ROUND_TRIP|SABLE_OCCUPIED|NATIVE_SCENE|Iris|Touch.n Motion|FA-Details' "$D/live.log" >"$D/evidence.txt" || true
grep -q 'SABLE_ROUND_TRIP_PHYSICAL_COMPLETE' "$D/live.log" || { tail -160 "$D/live.log" >&2; exit 43; }
# The full requested acceptance must additionally verify actual combat and native rendering.
echo 'Physical round trip alone does not certify NPC combat or seamless visual continuity.' >&2
exit 44
