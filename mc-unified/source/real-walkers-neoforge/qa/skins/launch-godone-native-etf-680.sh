#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
r=jj-qicheng-villager-town
exec 9>realwalkers-six-x0.lock
flock -w 1200 9
test ! -e "$r/control.running" && test ! -e "$r/control.ready"
test ! -f "$r/.godone-intercity-test"
stage=mc-studio-recovery/mc-unified/source/real-walkers-neoforge/build/godone-authorized-corpus/staged-all
test -s /tmp/Godone-Reviewed-Dynamic-Skins.zip
test -s "$stage/data/godone-source-reviewed-npc-skins.tsv"
export GODONE_SKIN_STAGE="$stage"
python - <<'PYSKIN'
import json,os
from pathlib import Path
from shutil import copyfile
r=Path("jj-qicheng-villager-town")
source=Path(os.environ["GODONE_SKIN_STAGE"])
def atomic_copy(src,dst):
    dst.parent.mkdir(exist_ok=True,parents=True)
    part=dst.with_suffix(dst.suffix+".tmp");copyfile(src,part);part.replace(dst)
asset="Godone-Reviewed-Dynamic-Skins.zip"
atomic_copy(Path("/tmp")/asset,r/"resourcepacks"/asset)
native="Godone-Native-ETF-Eyes.zip"
atomic_copy(Path("/tmp")/native,r/"resourcepacks"/native)
atomic_copy(source/"data/godone-source-reviewed-npc-skins.tsv",r/"saves/Qicheng/data/godone-source-reviewed-npc-skins.tsv")
p=r/"options.txt"; text=p.read_text().splitlines(); mark="file/"+asset
for i,line in enumerate(text):
    if line.startswith("resourcePacks:"):
        packs=json.loads(line.split(":",1)[1])
        if mark not in packs:packs.append(mark)
        if "file/"+native not in packs:packs.append("file/"+native)
        text[i]="resourcePacks:"+json.dumps(packs,ensure_ascii=False,separators=(",",":"))
        break
else:raise RuntimeError("missing resourcePacks option")
tmp=p.with_suffix(".skin.tmp");tmp.write_text("\n".join(text)+"\n");tmp.replace(p)
PYSKIN
touch "$r/.godone-intercity-test"
trap 'rm -f "$r/.godone-intercity-test"' EXIT
if [ -f "$r/logs/latest.log" ]; then mv "$r/logs/latest.log" "$r/logs/previous-gallery.log"; fi
export D=680 XAUTHORITY="$PWD/$r/.xauth" DISPLAY=127.0.0.1:680
export LIBGL_ALWAYS_SOFTWARE=1 LP_NUM_THREADS=3
export MESA_GL_VERSION_OVERRIDE=4.6 MESA_GLSL_VERSION_OVERRIDE=460
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dgodone.atlasNationLandmarks=true -Dgodone.intercityTravelers=true -Dgodone.intercityTrafficProbe=true -Dgodone.skinMotionWitness=true -Dgodone.nativeEtfEyesWitness=true -Dvoxy.geometryBufferSizeOverrideMB=64 -Dgodone.dwarfFilm=evidence/godone-road-skins-680 -XX:ActiveProcessorCount=4"
python - <<'PY'
import os,struct,secrets
with open(os.environ['XAUTHORITY'],'wb') as f:
    f.write(struct.pack('>H',65535))
    for s in (b'',os.environ['D'].encode(),b'MIT-MAGIC-COOKIE-1',secrets.token_bytes(16)):
        f.write(struct.pack('>H',len(s))+s)
PY
LD_PRELOAD="$PWD/toolchain/x11/loopback.so" toolchain/x11/usr/bin/Xvfb ":$D" -auth "$XAUTHORITY" -screen 0 960x540x24 -listen tcp -nolisten unix -nolisten local +extension GLX -noreset >"$r/xvfb.log" 2>&1 &
xp=$!
trap 'kill "$xp" 2>/dev/null || true; rm -f "$r/.godone-intercity-test"' EXIT
cp "$r/config/fml.toml" /tmp/godone-atlas-fml-680.toml
trap 'cp /tmp/godone-atlas-fml-680.toml "$r/config/fml.toml"; kill "$xp" 2>/dev/null || true; rm -f "$r/.godone-intercity-test"' EXIT
sed -i -E "s/^(maxThreads[[:space:]]*=).*/\1 1/" "$r/config/fml.toml"
for i in {1..24}; do if xdpyinfo >/dev/null 2>&1; then break; fi; sleep .25; done
xdpyinfo | grep dimensions
export JAVA_HOME="$PWD/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64"
export PATH="$JAVA_HOME/bin:$PATH" GRADLE_USER_HOME="$PWD/.gradle-home"
mkdir -p "$r/evidence/godone-road-skins-680"
toolchain/gradle-9.2.1/bin/gradle --offline --console=plain runClient -PrunDir="$r" -PwalkerClientHeap=3300m -PwalkerClientWidth=960 -PwalkerClientHeight=540 -PquickWorld=Qicheng -PqichengUnified >"$r/evidence/godone-road-skins-680/live.log" 2>&1 &
game=$!
d="$r/evidence/godone-road-skins-680"
(
  for i in {1..1200}; do
    kill -0 "$game" 2>/dev/null || exit
    if test -s "$d/ready"; then break; fi
    sleep 1
  done
  test -s "$d/ready" || exit
  ffmpeg -nostdin -loglevel warning -f x11grab -framerate 24 -video_size 960x540 -i "$DISPLAY" -an -pix_fmt yuv420p -threads 2 -preset ultrafast -crf 24 -c:v libx264 -profile:v baseline -flush_packets 1 -cluster_time_limit 500 "$d/Godone-Native-ETF-Eyes-Raw.mkv" >"$d/capture.log" 2>&1 &
  fp=$!
  sleep 1
  if kill -0 "$fp" 2>/dev/null; then touch "$d/recording"; fi
  for i in {1..160}; do
    kill -0 "$game" 2>/dev/null || break
    if test -s "$d/shot-done"; then break; fi
    sleep 1
  done
  kill -INT "$fp" 2>/dev/null || true
  wait "$fp" || true
  touch "$d/capture-done"
)&
wait "$game"
