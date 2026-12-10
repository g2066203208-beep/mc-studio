#!/usr/bin/env bash
# Compile the recovered wing layer and its motion helpers; update the one installed Real Walkers JAR.
set -euo pipefail
N="$(cd "$(dirname "$0")/.." && pwd)"
T="$N/runtime"; J="$T/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin"
M="$N/instance/mods"; F="$M/real-walkers-halo-isolated-preview.jar"
S="$N/source/real-walkers/angel-wing-recovery"
exec 9>"$T/current.lock"
flock -n 9 || { echo 'Stop Minecraft before replacing its active mod JAR' >&2; exit 1; }
O="$(mktemp -d)"
P="$M/.wing-update.tmp"
trap 'rm -rf -- "$O"; rm -f -- "$P"' EXIT
CP="$(find "$M" -maxdepth 1 -name '*.jar' -type f | sort | paste -sd :):$(cat "$T/classpath"):$(paste -sd : "$T/build/moddev/clientLegacyClasspath.txt")"
"$J/javac" --release 21 -proc:none -cp "$CP" -d "$O" "$S/src/dev/realwalkers/"*.java "$N/source/real-walkers/src/dev/realwalkers/AngelRankHalo.java" "$S/tests/dev/realwalkers/"*.java
mkdir -p "$O/assets/realwalkers/models"
cp "$S/resources/assets/realwalkers/models/angel_wings.bin.gz" "$O/assets/realwalkers/models/angel_wings.bin.gz"
for test in WingIdleTest WingMotionTest; do
  "$J/java" -cp "$O:$CP" "dev.realwalkers.$test"
  rm -- "$O/dev/realwalkers/$test.class"
done
cp "$F" "$P"
"$J/jar" uf "$P" -C "$O" dev/realwalkers -C "$O" assets
"$J/javap" -p -cp "$P" dev.realwalkers.WingCombatSignal | grep -q strength
mv -T "$P" "$F"
cd "$N"
find instance/mods instance/resourcepacks instance/shaderpacks -maxdepth 1 -type f -print0 | sort -z | xargs -0 sha256sum > STACK.SHA256
sha256sum -c STACK.SHA256 >/dev/null
