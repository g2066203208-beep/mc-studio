#!/usr/bin/env bash
# Build and validate the optional manual drum prototype; do not change the running profile.
set -euo pipefail
N="$(cd "$(dirname "$0")/.." && pwd)"
T="$N/runtime"; J="$T/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin"
S="$N/source/real-walkers/aquatic-drums-runtime"
F="${1:-$T/build/real-walkers-aquatic-drums-0.2.0.jar}"
[ ! -f "$N/source/real-walkers/aquatic-instruments-runtime/approved-swim-frames.zip" ] || python3 "$N/source/real-walkers/aquatic-instruments-runtime/export_approved_swim.py"
O="$(mktemp -d)"
trap 'rm -rf "$O"' EXIT
CP="$(cat "$T/classpath"):$(paste -sd : "$T/build/moddev/clientLegacyClasspath.txt")"
"$J/javac" --release 21 -proc:none -cp "$CP" -d "$O" "$S"/src/dev/realwalkers/aquaticdrums/*.java
python "$S/verify_models.py" "$S/resources/assets/aquaticdrums"
mkdir -p "$(dirname "$F")"
"$J/jar" --create --file "$O/mod.jar" -C "$O" dev -C "$S/resources" .
install -m 0644 "$O/mod.jar" "$F"
echo "$F"
