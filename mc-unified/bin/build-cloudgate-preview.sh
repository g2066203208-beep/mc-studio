#!/usr/bin/env bash
# Build an opt-in portal preview on top of the known unified jar. Does not install it.
set -euo pipefail
N="$(cd "$(dirname "$0")/.." && pwd)"
T="$N/runtime"
J="$T/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin"
S="$N/source/real-walkers/portal-recovery"
if [ "$#" -ne 2 ]; then
 printf 'Usage: %s <known-good Real Walkers jar> <new preview jar outside instance>\n' "$0" >&2
 exit 2
fi
B="$(realpath "$1")"
F="$(realpath -m "$2")"
case "$F" in "$N/instance/"*) echo 'Refusing to build directly into the game instance' >&2; exit 2;; esac
if [[ "$F" == "$B" || -e "$F" || "$F" != *.jar ]]; then echo 'Use a new .jar output distinct from the base' >&2; exit 2; fi
[ -f "$B" ]
O="$(mktemp -d)"
trap 'rm -r "$O"' EXIT
mkdir -p "$O/classes" "$O/tests"
CP="$B:$(cat "$T/classpath"):$(paste -sd : "$T/build/moddev/clientLegacyClasspath.txt")"
mapfile -d '' sources < <(find "$S/src" -name '*.java' -print0 | sort -z)
mapfile -d '' tests < <(find "$S/tests" -name '*.java' -print0 | sort -z)
"$J/javac" -proc:none --release 21 -cp "$CP" -d "$O/classes" "${sources[@]}"
"$J/javac" -proc:none --release 21 -cp "$O/classes:$CP" -d "$O/tests" "${tests[@]}"
"$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.HeavenReturnWindowTest
cp "$B" "$O/preview.jar"
"$J/jar" --update --file "$O/preview.jar" -C "$O/classes" .
"$J/javap" -p -c -classpath "$O/preview.jar" dev.cloudwindow.HeavenReturnScene > "$O/return.txt"
"$J/javap" -p -c -classpath "$O/preview.jar" dev.cloudwindow.SceneClient > "$O/scene.txt"
grep -Fq realwalkers.heaven.viewportReturn "$O/return.txt"
grep -Fq PortalFrameTelemetry.post "$O/scene.txt"
mkdir -p "$(dirname "$F")"
install -m 0644 "$O/preview.jar" "$F"
sha256sum "$B" "$F"
