#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
r=jj-qicheng-villager-town
exec 9>realwalkers-six-x0.lock
flock -w 1200 9
test ! -e "$r/control.running" && test ! -e "$r/control.ready"
test ! -f "$r/.godone-intercity-test"
touch "$r/.godone-intercity-test"
trap 'rm -f "$r/.godone-intercity-test"' EXIT
if [ -f "$r/logs/latest.log" ]; then mv "$r/logs/latest.log" "$r/logs/previous-gallery.log"; fi
export D=670 XAUTHORITY="$PWD/$r/.xauth" DISPLAY=127.0.0.1:670
export LIBGL_ALWAYS_SOFTWARE=1 LP_NUM_THREADS=3
export MESA_GL_VERSION_OVERRIDE=4.6 MESA_GLSL_VERSION_OVERRIDE=460
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dgodone.atlasNationLandmarks=true -Dgodone.npcWagon=true -Dgodone.npcWagonStraightProbe=true -Dgodone.npcWagon.resume=true -Dgodone.npcWagon.startIndex=5505 -Dgodone.npcWagon.cart=9a7dca7e-39bf-465f-a684-18db3071adb3 -Dgodone.npcWagon.driver=acb1d2dc-8e20-4e3c-b430-a23dabe93126 -Dvoxy.geometryBufferSizeOverrideMB=64 -Dgodone.dwarfFilm=evidence/godone-native-npc-wagon-670 -XX:ActiveProcessorCount=4"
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
cp "$r/config/fml.toml" /tmp/godone-atlas-fml-670.toml
trap 'cp /tmp/godone-atlas-fml-670.toml "$r/config/fml.toml"; kill "$xp" 2>/dev/null || true; rm -f "$r/.godone-intercity-test"' EXIT
sed -i -E "s/^(maxThreads[[:space:]]*=).*/\1 1/" "$r/config/fml.toml"
for i in {1..24}; do if xdpyinfo >/dev/null 2>&1; then break; fi; sleep .25; done
xdpyinfo | grep dimensions
export JAVA_HOME="$PWD/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64"
export PATH="$JAVA_HOME/bin:$PATH" GRADLE_USER_HOME="$PWD/.gradle-home"
toolchain/gradle-9.2.1/bin/gradle --offline --console=plain runClient -PrunDir="$r" -PwalkerClientHeap=3300m -PwalkerClientWidth=960 -PwalkerClientHeight=540 -PquickWorld=Qicheng -PqichengUnified >"$r/evidence/godone-native-npc-wagon-670/live.log" 2>&1 &
game=$!
d="$r/evidence/godone-native-npc-wagon-670"
(
  for i in {1..1200}; do
    kill -0 "$game" 2>/dev/null || exit
    if test -s "$d/ready"; then break; fi
    sleep 1
  done
  test -s "$d/ready" || exit
  ffmpeg -nostdin -loglevel warning -f x11grab -framerate 24 -video_size 960x540 -i "$DISPLAY" -an -pix_fmt yuv420p -threads 2 -preset ultrafast -crf 24 -c:v libx264 -profile:v baseline -movflags +faststart "$d/Godone-Native-NPC-Wagon-Raw.mp4" >"$d/capture.log" 2>&1 &
  fp=$!
  sleep 1
  if kill -0 "$fp" 2>/dev/null; then touch "$d/recording"; fi
  for i in {1..100}; do
    kill -0 "$game" 2>/dev/null || break
    if test -s "$d/shot-done"; then break; fi
    sleep 1
  done
  kill -INT "$fp" 2>/dev/null || true
  wait "$fp" || true
  touch "$d/capture-done"
)&
wait "$game"
