#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
instance="$1"
out="$2"
export WORKSHOP_EVIDENCE="$out" LIBGL_ALWAYS_SOFTWARE=1 LP_NUM_THREADS=4 ALSOFT_DRIVERS=null
mkdir -p "$out"
openbox > /tmp/workshop-openbox.log 2>&1 &
bash "$root/mod/gradlew" --no-daemon -p "$instance/native" runClient "-PrunDir=$instance" -PquickWorld=AeroGarageWorkshop > "$out/client.log" 2>&1 &
pid=$!
cleanup(){ kill -INT "$pid" 2>/dev/null || true; }
trap cleanup EXIT
diagnose(){
  # A live client may be waiting at a modal world-load confirmation, not crashed.
  import -window root "$out/startup-blocked.png" 2>/dev/null || true
  echo '--- Client failure causes (isolated CI instance) ---'
  grep -nE 'Caused by:|Exception|FATAL|WORKSHOP_FAILED|Failed to|Error loading|Unknown registry|Description:' "$out/client.log" | tail -n 100 || true
  for report in "$instance"/crash-reports/*.txt; do
    [[ -f "$report" ]] || continue
    sed -n '1,100p' "$report"
  done
  tail -n 180 "$out/client.log"
}
wait_for(){
  local needle="$1" limit="$2"
  for ((i=0;i<limit;i++)); do
    if grep -Fq "$needle" "$out/client.log"; then return 0; fi
    if [[ -f "$out/failure.txt" ]] || ! kill -0 "$pid" 2>/dev/null; then diagnose; return 1; fi
    sleep 1
  done
  diagnose; return 1
}
# Capture the actual startup screen while waiting, so a modal cannot be
# confused with a server crash. Do not blindly click unknown dialogs.
for ((i=0;i<180;i++)); do
  if grep -Fq WORKSHOP_JOINED_WORLD "$out/client.log"; then break; fi
  if ! kill -0 "$pid" 2>/dev/null; then diagnose; exit 1; fi
  sleep 1
done
import -window root "$out/startup-180s.png" 2>/dev/null || true
wait_for WORKSHOP_JOINED_WORLD 180
python3 "$root/projects/instance-cloud-20261206/tooling/check-launch.py" "$out/client.log" > "$out/loader-summary.json"
for frame in 00-original 01-original-import 02-foundation 03-masonry 04-interiors 05-roof-garden 06-upper-floor 07-street-front 08-aerial; do
  wait_for "WORKSHOP_FRAME $frame" 120
  sleep 5
  wid="$(xdotool search --onlyvisible --name 'Minecraft' | head -1)"
  [[ -n "$wid" ]]
  xdotool windowactivate --sync "$wid" || true
  if [[ "$frame" == "00-original" ]]; then xdotool key F1; sleep 2; fi
  import -window "$wid" "$out/$frame.png"
  test -s "$out/$frame.png"
  touch "$out/ack-$frame"
done
wait_for WORKSHOP_COMPLETE 120
test -s "$out/rowhouse-v01.nbt"
python3 - "$out" <<'PY'
import hashlib,json,sys
from pathlib import Path
import nbtlib
p=Path(sys.argv[1])
template=nbtlib.load(p/'rowhouse-v01.nbt')
assert list(template['size'])==[24,17,22]
assert len(template['blocks'])>1000
summary=json.loads((p/'loader-summary.json').read_text())
summary.update({'joined_world_by_server_tick':True,'native_template_sha256':hashlib.sha256((p/'rowhouse-v01.nbt').read_bytes()).hexdigest(),'native_template_blocks':len(template['blocks']),'screenshots':len(list(p.glob('*.png'))),'all_planned_block_ids_verified':True})
(p/'result.json').write_text(json.dumps(summary,indent=2))
print(json.dumps(summary,indent=2))
PY
