#!/usr/bin/env bash
set -Eeuo pipefail
mkdir -p artifacts run-server run-client
printf 'eula=true\n' > run-server/eula.txt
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
guiScale:2
renderDistance:5
simulationDistance:5
graphicsMode:0
soundCategory_master:0.0
pauseOnLostFocus:false
EOF
server= client= recording= xvfb=
cleanup() {
  if [[ -n "$recording" ]]; then
    kill -INT "$recording" 2>/dev/null || true
    wait "$recording" || true
  fi
  if [[ -s artifacts/game.mp4 ]]; then
    ffmpeg -hide_banner -loglevel error -y -i artifacts/game.mp4 -vf 'fps=10,scale=800:-1:flags=lanczos' -t 20 artifacts/game.gif || true
  fi
  for pid in "$client" "$server" "$xvfb"; do
    [[ -z "$pid" ]] || kill "$pid" 2>/dev/null || true
  done
}
trap cleanup EXIT
Xvfb :99 -screen 0 1280x720x24 -ac >artifacts/xvfb.log 2>&1 & xvfb=$!
gradle --no-daemon runServer >artifacts/server.log 2>&1 & server=$!
python3 ci/chest_smoke.py wait-server
gradle --no-daemon runClient >artifacts/client.log 2>&1 & client=$!
python3 ci/chest_smoke.py wait-player
python3 ci/chest_smoke.py prepare
# Record the real X11 framebuffer, not an independent reconstruction.
ffmpeg -hide_banner -loglevel warning -y -f x11grab -video_size 1280x720 -framerate 20 -i :99.0 -c:v libx264 -preset ultrafast -pix_fmt yuv420p artifacts/game.mp4 >artifacts/ffmpeg.log 2>&1 & recording=$!
python3 ci/chest_smoke.py interact | tee artifacts/checks.txt
