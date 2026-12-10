#!/usr/bin/env bash
# Build an optional client add-on. Does not touch the installed instance.
set -euo pipefail
N="$(cd "$(dirname "$0")/.." && pwd)"
T="$N/runtime"; J="$T/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin"
S="$N/source/real-walkers/aquatic-runtime"
F="${1:-$N/runtime/build/real-walkers-aquatic-look-0.4.0.jar}"
O="$(mktemp -d)"
trap 'rm -rf -- "$O"' EXIT
CP="$(cat "$T/classpath"):$(paste -sd : "$T/build/moddev/clientLegacyClasspath.txt")"
"$J/javac" --release 21 -proc:none -cp "$CP" -d "$O" "$S/src/dev/realwalkers/aquaticlook/"*.java
test -s "$S/resources/assets/aquaticlook/models/recovery-tier04.bin"
test -s "$S/resources/assets/aquaticlook/models/colossi-tier06.bin"
for tier in 01 02 05; do test -s "$S/resources/assets/aquaticlook/models/approved-tier$tier.bin"; done
mkdir -p "$(dirname "$F")"
"$J/jar" --create --file "$O/mod.jar" -C "$O" dev -C "$S/resources" .
install -m 0644 "$O/mod.jar" "$F"
"$J/jar" tf "$F" | grep -Fqx assets/aquaticlook/models/original-tier03.bin
ls -l "$F"
