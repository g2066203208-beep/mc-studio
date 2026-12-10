#!/usr/bin/env bash
# Rebuild rank IV into the one active NPC mod. Stop Minecraft before applying.
set -euo pipefail
N="$(cd "$(dirname "$0")/.." && pwd)"
T="$N/runtime"; J="$T/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin"
F="$N/instance/mods/real-walkers-halo-isolated-preview.jar"
S="$N/source/real-walkers/undead-recovery/fragment-stage/src/dev/realwalkers/UndeadSix.java"
exec 9>"$T/current.lock"
flock -n 9 || { echo 'Stop the running Minecraft client first' >&2; exit 1; }
O="$(mktemp -d)"
P="$N/instance/mods/.npc-update.tmp"
trap 'rm -rf -- "$O"; rm -f -- "$P"' EXIT
CP="$F:$(cat "$T/classpath"):$(paste -sd ':' "$T/build/moddev/clientLegacyClasspath.txt")"
"$J/javac" --release 21 -proc:none -cp "$CP" -d "$O" "$S"
cp "$F" "$P"
"$J/jar" uf "$P" -C "$O" dev/realwalkers
"$J/javap" -p -cp "$P" dev.realwalkers.UndeadSix | grep -q nightmareArmor
mv -T "$P" "$F"
cd "$N"
find instance/mods instance/resourcepacks instance/shaderpacks -maxdepth 1 -type f -print0 | sort -z | xargs -0 sha256sum > STACK.SHA256
sha256sum -c STACK.SHA256
