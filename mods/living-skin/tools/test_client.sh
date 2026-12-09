#!/usr/bin/env bash
# Real client, disposable fixture only. Fail unless actual renderer and F8 editor are witnessed.
set -euo pipefail
cd mods/living-skin
mkdir -p evidence
python3 tools/prepare_client_fixture.py run
openbox >/tmp/living-skin-openbox.log 2>&1 &
bash ../npc/gradlew -p . runClient --no-daemon > evidence/client.log 2>&1 &
pid=$!
cleanup(){ kill -INT "$pid" 2>/dev/null || true; sleep 2; kill "$pid" 2>/dev/null || true; }
trap cleanup EXIT
window=""
for i in $(seq 1 240); do
    kill -0 "$pid" 2>/dev/null || { tail -n 100 evidence/client.log; exit 1; }
    window=$(xdotool search --onlyvisible --name 'Minecraft' 2>/dev/null | head -1 || true)
    if [[ -n "$window" ]] && grep -q 'Reloading ResourceManager' evidence/client.log; then break; fi
    sleep 1
done
test -n "$window"
xdotool windowactivate --sync "$window"
xdotool windowsize "$window" 1280 720
xdotool windowmove "$window" 0 0
sleep 15
import -window root evidence/01-startup.png
# Reuse the existing REME NPC verified first-launch workflow coordinates.
xdotool mousemove --sync 640 670 click 1
sleep 8
import -window root evidence/02-menu.png
xdotool mousemove --sync 642 304 click 1
sleep 9
import -window root evidence/03-create.png
xdotool mousemove --sync 640 425 click 1
sleep 1
xdotool mousemove --sync 400 673 click 1
for i in $(seq 1 150); do
    if grep -q 'LIVING_SKIN_RUNTIME_CHANGED' evidence/client.log; then break; fi
    kill -0 "$pid" 2>/dev/null || exit 1
    sleep 1
done
import -window root evidence/04-world.png
xdotool key F5; sleep 1; xdotool key F5
sleep 5
for i in $(seq 1 12); do import -window root "evidence/05-front-$i.png"; sleep .25; done
xdotool key F8
sleep 4
import -window root evidence/06-editor.png
grep -q 'LIVING_SKIN_RUNTIME_CHANGED' evidence/client.log
grep -q 'LIVING_SKIN_STUDIO_OPEN' evidence/client.log
echo 'REAL_CLIENT_RENDERER_AND_EDITOR_WITNESSED'
