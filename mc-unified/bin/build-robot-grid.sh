#!/usr/bin/env bash
set -euo pipefail
N="$(cd "$(dirname "$0")/.." && pwd)"
T="$N/runtime"
J="$T/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin"
F="$N/instance/mods/real-walkers-halo-isolated-preview.jar"
O="$(mktemp -d)"
P="$N/instance/mods/.robot-update.tmp"
trap 'rm -rf -- "$O"; rm -f -- "$P"' EXIT
CP="$F:$(cat "$T/classpath"):$(paste -sd ':' "$T/build/moddev/clientLegacyClasspath.txt")"
"$J/javac" --release 21 -proc:none -cp "$CP" -d "$O" "$N/source/real-walkers/robot/src/dev/realwalkers/RobotGrid.java"
"$J/java" -cp "$O:$CP" dev.realwalkers.RobotGrid
exec 9>"$T/current.lock"
flock -n 9 || { echo 'Close Minecraft before installing the robot grid'; exit 1; }
cp "$F" "$P"
"$J/jar" uf "$P" -C "$O" dev/realwalkers
"$J/jar" tf "$P" | grep 'dev/realwalkers/RobotGrid.class'
mv -T "$P" "$F"
cd "$N"
find instance/mods instance/resourcepacks instance/shaderpacks -maxdepth 1 -type f -print0 | sort -z | xargs -0 sha256sum > STACK.SHA256
