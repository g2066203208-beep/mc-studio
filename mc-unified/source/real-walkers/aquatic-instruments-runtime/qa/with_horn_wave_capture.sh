#!/usr/bin/env bash
# Route one process's OpenAL mix to lossless PCM, without audio servers or socket setup.
set -euo pipefail
if (($#<2)); then echo "Usage: $0 new-capture-directory command [args...]" >&2; exit 2; fi
out=$1; shift
case "$out" in *$'\n'*|*$'\r'*) exit 2;; esac
umask 077
mkdir -- "$out"  # intentionally fails if the path already exists
out=$(cd -- "$out" && pwd -P)
cat >"$out/openal.conf" <<CONF
[general]
frequency = 48000
channels = stereo
sample-type = int16
[wave]
file = $out/game-openal.wav
CONF
export ALSOFT_CONF="$out/openal.conf" ALSOFT_DRIVERS=wave
echo "OpenAL capture: $out/game-openal.wav" >&2
"$@"
test -s "$out/game-openal.wav"
