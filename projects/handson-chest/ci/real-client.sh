#!/usr/bin/env bash
set -Eeuo pipefail
export MCSTUDIO_UI_TEST=1
mkdir -p artifacts run-server run-client run-observer
printf 'eula=true\n' > run-server/eula.txt
for dir in run-server run-client run-observer; do mkdir -p "$dir/config"; printf 'maxThreads = 1\n' > "$dir/config/fml.toml"; done
cat > run-server/server.properties <<'EOF'
server-ip=127.0.0.1
online-mode=false
enable-rcon=true
rcon.password=local-ci-only
rcon.port=25575
server-port=25565
level-type=minecraft:flat
gamemode=creative
force-gamemode=true
difficulty=peaceful
spawn-protection=0
view-distance=5
simulation-distance=5
EOF
cat > run-client/options.txt <<'EOF'
fullscreen:false
tutorialStep:none
guiScale:2
renderDistance:5
simulationDistance:5
graphicsMode:0
soundCategory_master:0.0
pauseOnLostFocus:false
EOF
cp run-client/options.txt run-observer/options.txt
server= client= observer= recording= recording_observer= xvfb= xvfb_observer=
cleanup() {
  if [[ -n "$recording" ]]; then
    kill -INT "$recording" 2>/dev/null || true
    wait "$recording" || true
  fi
  if [[ -n "$recording_observer" ]]; then
    kill -INT "$recording_observer" 2>/dev/null || true
    wait "$recording_observer" || true
  fi
  # Recipe proof uses native 720p resolution and a frame-adaptive palette; no temporal edits.
  if [[ "${MCSTUDIO_RECIPE_ONLY:-0}" == "1" ]]; then
    for stream in game observer; do
      if [[ -s "artifacts/$stream.mp4" ]]; then
        ffmpeg -hide_banner -loglevel error -y -filter_complex_threads 1 -i "artifacts/$stream.mp4" \
          -filter_complex 'fps=12,split[a][b];[a]palettegen=max_colors=256:stats_mode=diff[p];[b][p]paletteuse=dither=sierra2_4a:diff_mode=rectangle' \
          "artifacts/$stream.gif" || true
      fi
    done
  else
  if [[ -s artifacts/observer.mp4 ]]; then
    ffmpeg -hide_banner -loglevel error -y -i artifacts/observer.mp4 -vf 'fps=10,scale=800:-1:flags=lanczos' artifacts/observer.gif || true
  fi
  if [[ -s artifacts/game.mp4 ]]; then
    ffmpeg -hide_banner -loglevel error -y -i artifacts/game.mp4 -vf 'fps=10,scale=800:-1:flags=lanczos' artifacts/game.gif || true
  fi
  fi
  for pid in "$client" "$observer" "$server" "$xvfb" "$xvfb_observer"; do
    [[ -z "$pid" ]] || kill "$pid" 2>/dev/null || true
  done
}
trap cleanup EXIT
Xvfb :99 -screen 0 1280x720x24 -ac >artifacts/xvfb.log 2>&1 & xvfb=$!
gradle --no-daemon runServer >artifacts/server.log 2>&1 & server=$!
python3 ci/chest_smoke.py wait-server
gradle --no-daemon runClient >artifacts/client.log 2>&1 & client=$!
python3 ci/chest_smoke.py wait-player
Xvfb :98 -screen 0 1280x720x24 -ac >artifacts/observer-xvfb.log 2>&1 & xvfb_observer=$!
DISPLAY=:98 gradle --no-daemon runObserver >artifacts/observer.log 2>&1 & observer=$!
python3 ci/chest_smoke.py wait-observer
python3 ci/chest_smoke.py prepare
ffmpeg -hide_banner -loglevel warning -y -f x11grab -video_size 1280x720 -framerate 20 -i :98.0 -c:v libx264 -preset ultrafast -pix_fmt yuv420p artifacts/observer.mp4 >artifacts/observer-ffmpeg.log 2>&1 & recording_observer=$!
# Record the real X11 framebuffer, not an independent reconstruction.
ffmpeg -hide_banner -loglevel warning -y -f x11grab -video_size 1280x720 -framerate 20 -i :99.0 -c:v libx264 -preset ultrafast -pix_fmt yuv420p artifacts/game.mp4 >artifacts/ffmpeg.log 2>&1 & recording=$!
python3 ci/chest_smoke.py interact | tee artifacts/checks.txt
