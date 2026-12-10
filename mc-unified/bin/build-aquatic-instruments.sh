#!/usr/bin/env bash
# Build optional item registry + accepted Blender assets. Never touches the installed profile.
set -euo pipefail
N="$(cd "$(dirname "$0")/.." && pwd)"
T="$N/runtime"; J="$T/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin"
S="$N/source/real-walkers/aquatic-instruments-runtime"
F="${1:-$T/build/real-walkers-aquatic-orchestra-0.1.0.jar}"
O="$(mktemp -d)"
trap 'rm -rf -- "$O"' EXIT
CP="$(cat "$T/classpath"):$(paste -sd : "$T/build/moddev/clientLegacyClasspath.txt")"
"$J/javac" --release 21 -proc:none -cp "$CP" -d "$O" "$S/src/dev/realwalkers/aquaticorchestra/"*.java
"$J/javac" --release 21 -proc:none -cp "$O:$CP" -d "$O/tests" "$S/tests/dev/realwalkers/aquaticorchestra/"*.java
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.ModelParseCheck "$S/resources/assets/aquaticorchestra"
mkdir -p "$(dirname "$F")"
"$J/jar" --create --file "$O/mod.jar" -C "$O" dev -C "$S/resources" .
install -m 0644 "$O/mod.jar" "$F"
echo "$F"
