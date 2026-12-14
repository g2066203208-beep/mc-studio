#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
r=jj-qicheng-villager-town
# This script is a draft; do not invoke until the root coordinates the sole client.
exec 9>realwalkers-six-x0.lock
flock -w 1200 9
test -f "$r/saves/Qicheng/level.dat"
test ! -e "$r/control.ready" && test ! -e "$r/control.running"
test ! -f "$r/.dwarf-cable-north-survey" && test ! -f "$r/.dwarf-below-valley-pilot"
mode="${1:-draft}"
case "$mode" in
  topo)
    test ! -f "$r/evidence/dwarf-cable-north.tsv" && test ! -f "$r/evidence/dwarf-cable-north.partial.tsv"
    arm="$r/.dwarf-cable-north-survey"
    flags="-Dgodone.dwarfCableRouteSurvey=true"
    ;;
  section)
    section="${2:-0}"; [[ "$section" =~ ^[0-2]$ ]]
    out="$r/evidence/dwarf-below-valley-pilot/section-$section"
    test ! -e "$out.result" && test ! -e "$out.partial.tsv" && test ! -e "$out.tsv" && test ! -e "$out.partial.result"
    if ((section>0)); then grep -xq 'PASS_SECTION_ONLY' "$r/evidence/dwarf-below-valley-pilot/section-$((section-1)).result"; fi
    PYTHONDONTWRITEBYTECODE=1 python "$r/planning/dwarf_valley_topo_extension_audit.py" "$r/evidence/dwarf-cable-north.tsv" > "$r/evidence/dwarf-cable-north-audit.json"
    python - "$r/evidence/dwarf-cable-north-audit.json" <<'PYINNER'
import json,sys
r=json.load(open(sys.argv[1]))
if r['roofGuardRejectedByAnyExtensionColumn']:
    raise SystemExit('Lower SE valley terrain rejects the proposed roof; recalibrate before any native chunk request')
PYINNER
    mkdir -p "$r/evidence/dwarf-below-valley-pilot"
    python "$r/planning/dwarf_native_region_budget.py" "$r/saves/Qicheng" "$section" > "$out.before.json"
    arm="$r/.dwarf-below-valley-pilot"
    flags="-Dgodone.dwarfBelowValleyPilot=true -Dgodone.dwarfBelowValleyPilotSection=$section"
    ;;
  *) echo "Specify topo, or section 0/1/2 after topo and explicit coordination"; exit 2;;
esac
touch "$arm"
export D=660 XAUTHORITY="$PWD/$r/.xauth" DISPLAY=127.0.0.1:660
export LIBGL_ALWAYS_SOFTWARE=1 LP_NUM_THREADS=3
export MESA_GL_VERSION_OVERRIDE=4.6 MESA_GLSL_VERSION_OVERRIDE=460
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dgodone.atlasNationLandmarks=true $flags -Dgodone.dwarfBelowValleyProofClose=true -XX:ActiveProcessorCount=4"
fml=$(mktemp /tmp/godone-dwarf-fml-660.XXXXXX)
cp "$r/config/fml.toml" "$fml"
xp=''
cleanup() {
  local code=$?
  if [ "$mode" = section ]; then
    python "$r/planning/dwarf_native_region_budget.py" "$r/saves/Qicheng" "$section" > "$out.after.json" || code=$?
  fi
  cp "$fml" "$r/config/fml.toml"
  rm -f "$fml" "$arm"
  if [ -n "$xp" ]; then kill "$xp" 2>/dev/null || true; fi
  exit "$code"
}
trap cleanup EXIT
sed -i -E "s/^(maxThreads[[:space:]]*=).*/\1 1/" "$r/config/fml.toml"
python - <<'PY'
import os,struct,secrets
with open(os.environ['XAUTHORITY'],'wb') as f:
    f.write(struct.pack('>H',65535))
    for s in (b'',os.environ['D'].encode(),b'MIT-MAGIC-COOKIE-1',secrets.token_bytes(16)):
        f.write(struct.pack('>H',len(s))+s)
PY
LD_PRELOAD="$PWD/toolchain/x11/loopback.so" toolchain/x11/usr/bin/Xvfb ":$D" -auth "$XAUTHORITY" -screen 0 960x540x24 -listen tcp -nolisten unix -nolisten local +extension GLX -noreset >"$r/evidence/dwarf-cable-north-"$mode"-xvfb.log" 2>&1 &
xp=$!
for i in {1..24}; do if xdpyinfo >/dev/null 2>&1; then break; fi; sleep .25; done
xdpyinfo | grep dimensions
export JAVA_HOME="$PWD/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64"
export PATH="$JAVA_HOME/bin:$PATH" GRADLE_USER_HOME="$PWD/.gradle-home"
toolchain/gradle-9.2.1/bin/gradle --offline --console=plain runClient -PrunDir="$r" -PwalkerClientHeap=4600m -PwalkerClientWidth=960 -PwalkerClientHeight=540 -PquickWorld=Qicheng -PqichengUnified >"$r/evidence/dwarf-cable-north-"$mode"-"${section:-survey}"-gradle.log" 2>&1
