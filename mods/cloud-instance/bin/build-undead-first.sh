#!/usr/bin/env bash
set -euo pipefail
U="$(cd "$(dirname "$0")/.." && pwd)"
S="$U/source/real-walkers/undead-recovery/random-wounds"
J="$U/runtime/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin"
F="$U/instance/mods/real-walkers-halo-isolated-preview.jar"
exec 9>"$U/runtime/current.lock"
flock -n 9 || { echo 'Stop Minecraft before updating the installed JAR'; exit 1; }
O="$(mktemp -d)"
P="$U/instance/mods/.first-stage-wounds.tmp"
trap 'rm -rf -- "$O"; rm -f -- "$P"' EXIT
CP="$F:$(cat "$U/runtime/classpath"):$(paste -sd : "$U/runtime/build/moddev/clientLegacyClasspath.txt")"
"$J/javac" --release 21 -proc:none -cp "$CP" -d "$O" "$S/WoundLayout.java" "$S/WoundFixture.java" "$S/ProceduralWounds.java"
"$J/java" -cp "$O" dev.realwalkers.WoundFixture
rm "$O/dev/realwalkers/WoundFixture.class"
cp "$F" "$P"
"$J/jar" uf "$P" -C "$O" dev/realwalkers
mv -T "$P" "$F"
cd "$U"
find instance/mods instance/resourcepacks instance/shaderpacks -maxdepth 1 -type f -print0 | sort -z | xargs -0 sha256sum >STACK.SHA256
