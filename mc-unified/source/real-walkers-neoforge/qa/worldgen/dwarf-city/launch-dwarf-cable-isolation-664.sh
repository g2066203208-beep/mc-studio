#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
r=jj-qicheng-villager-town
exec 9>realwalkers-six-x0.lock
flock -w 1200 9
jar=/tmp/godone-cablecar-stage/cablecars-1.1.2.jar
printf "%s  %s\n" e11e7b037ad7fdc172c4cc374b0aa424e0ebe8a79092eedd19c011df0951c4a8 "$jar" | sha256sum -c -
if ! test -f "$r/mods/cablecars-1.1.2.jar"; then cp "$jar" "$r/mods/"; fi
test ! -e "$r/control.running" && test ! -e "$r/control.ready"
test ! -f "$r/.dwarf-cableway"
touch "$r/.dwarf-cableway"
trap 'rm -f "$r/.dwarf-cableway"' EXIT
if [ -f "$r/logs/latest.log" ]; then mv "$r/logs/latest.log" "$r/logs/previous-gallery.log"; fi
export D=664 XAUTHORITY="$PWD/$r/.xauth" DISPLAY=127.0.0.1:664
export LIBGL_ALWAYS_SOFTWARE=1 LP_NUM_THREADS=3
export MESA_GL_VERSION_OVERRIDE=4.6 MESA_GLSL_VERSION_OVERRIDE=460
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dgodone.atlasNationLandmarks=true -Dgodone.dwarfCableIsolation=true -Dvoxy.geometryBufferSizeOverrideMB=48 -Dgodone.dwarfFilm=evidence/dwarf-cable-isolation-664 -XX:ActiveProcessorCount=4"
python - <<'PY'
import os,struct,secrets
with open(os.environ['XAUTHORITY'],'wb') as f:
    f.write(struct.pack('>H',65535))
    for s in (b'',os.environ['D'].encode(),b'MIT-MAGIC-COOKIE-1',secrets.token_bytes(16)):
        f.write(struct.pack('>H',len(s))+s)
PY
LD_PRELOAD="$PWD/toolchain/x11/loopback.so" toolchain/x11/usr/bin/Xvfb ":$D" -auth "$XAUTHORITY" -screen 0 960x540x24 -listen tcp -nolisten unix -nolisten local +extension GLX -noreset >"$r/xvfb.log" 2>&1 &
xp=$!
trap 'kill "$xp" 2>/dev/null || true; rm -f "$r/.dwarf-cableway"' EXIT
cp "$r/config/fml.toml" /tmp/godone-atlas-fml-664.toml
cp "$r/config/voxy-client.toml" /tmp/godone-664-voxy-client.toml
cp "$r/config/voxy-config.json" /tmp/godone-664-voxy-config.json

trap 'cp /tmp/godone-atlas-fml-664.toml "$r/config/fml.toml"; cp /tmp/godone-664-voxy-client.toml "$r/config/voxy-client.toml"; cp /tmp/godone-664-voxy-config.json "$r/config/voxy-config.json"; kill "$xp" 2>/dev/null || true; rm -f "$r/.dwarf-cableway"' EXIT
sed -i -E 's/^(enableRendering[[:space:]]*=).*/\1 false/' "$r/config/voxy-client.toml"
sed -i -E 's/("enable_rendering"[[:space:]]*:[[:space:]]*)true/\1false/i' "$r/config/voxy-config.json"
sed -i -E "s/^(maxThreads[[:space:]]*=).*/\1 1/" "$r/config/fml.toml"
for i in {1..24}; do if xdpyinfo >/dev/null 2>&1; then break; fi; sleep .25; done
xdpyinfo | grep dimensions
export JAVA_HOME="$PWD/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64"
export PATH="$JAVA_HOME/bin:$PATH" GRADLE_USER_HOME="$PWD/.gradle-home"
toolchain/gradle-9.2.1/bin/gradle --offline --console=plain runClient -PrunDir="$r" -PwalkerClientHeap=2900m -PwalkerClientWidth=960 -PwalkerClientHeight=540 -PquickWorld=Qicheng -PqichengUnified >"$r/evidence/dwarf-cable-isolation-664/live.log" 2>&1 &
game=$!
d="$r/evidence/dwarf-cable-isolation-664"
(
  for i in {1..1200}; do
    kill -0 "$game" 2>/dev/null || exit
    if test -s "$d/ready"; then break; fi
    sleep 1
  done
  test -s "$d/ready" || exit
  ffmpeg -nostdin -loglevel warning -f x11grab -framerate 24 -video_size 960x540 -i "$DISPLAY" -an -pix_fmt yuv420p -threads 2 -preset ultrafast -crf 24 -c:v libx264 -profile:v baseline -movflags +faststart "$d/Dwarf-Cable-Isolation-Raw.mp4" >"$d/capture.log" 2>&1 &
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
