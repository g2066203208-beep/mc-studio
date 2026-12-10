#!/usr/bin/env bash
# Rebuild the shared character profile and current angel/undead consumers. Stop Minecraft first.
set -euo pipefail
N="$(cd "$(dirname "$0")/.." && pwd)"
T="$N/runtime"; J="$T/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin"
F="$N/instance/mods/real-walkers-halo-isolated-preview.jar"
S="$N/source/real-walkers"
SOURCE=("$S/shared-character/src/dev/realwalkers/SharedCharacterProfile.java" "$S/player-angel-recovery/AngelPlayerRanks.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/UndeadSix.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/IntactGhostModel.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/GhostTipProfile.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/NightmareModel.java")
TEST="$S/shared-character/tests/dev/realwalkers/SharedCharacterProfileTest.java"
exec 9>"$T/current.lock"
flock -n 9 || { echo 'Stop the running Minecraft client first' >&2; exit 1; }
O="$(mktemp -d)"
P="$N/instance/mods/.npc-update.tmp"
trap 'rm -rf -- "$O"; rm -f -- "$P"' EXIT
CP="$F:$(find "$N/instance/mods" -maxdepth 1 -name 'better_mob_combat_reimagined*.jar' -print -quit):$(cat "$T/classpath"):$(paste -sd ':' "$T/build/moddev/clientLegacyClasspath.txt")"
"$J/javac" --release 21 -proc:none -cp "$CP" -d "$O" "${SOURCE[@]}" "$TEST"
"$J/java" -cp "$O:$CP" dev.realwalkers.SharedCharacterProfileTest
rm "$O/dev/realwalkers/SharedCharacterProfileTest.class"
cp "$F" "$P"
"$J/jar" uf "$P" -C "$O" dev/realwalkers
"$J/javap" -p -cp "$P" dev.realwalkers.NightmareModel | grep -q shadows
mv -T "$P" "$F"
cd "$N"
find instance/mods instance/resourcepacks instance/shaderpacks -maxdepth 1 -type f -print0 | sort -z | xargs -0 sha256sum > STACK.SHA256
sha256sum -c STACK.SHA256
