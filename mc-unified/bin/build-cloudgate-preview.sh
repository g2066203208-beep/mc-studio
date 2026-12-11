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
sources+=("$N/source/real-walkers/player-angel-recovery/HeavenDownlink.java")
mapfile -d '' tests < <(find "$S/tests" -name '*.java' -print0 | sort -z)
"$J/javac" -proc:none --release 21 -cp "$CP" -d "$O/classes" "${sources[@]}"
"$J/javac" -proc:none --release 21 -cp "$O/classes:$CP" -d "$O/tests" "${tests[@]}"
"$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.HeavenReturnWindowTest
"$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.HeavenAperturePriorityTest
"$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.SableAttachmentGuardTest
"$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.SablePlotDraftCheck
"$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.ShipPortalFitCheck
"$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.ShipPortalSpanCheck
"$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.ShipPortalMeshCheck
"$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.ShipPortalBakedRendererCheck
"$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.ShipRiderMotionCheck
"$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.PortalFrameTelemetryCheck
"$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.PortalStressWindowCheck
"$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.PortalTerrainContactsCheck
 "$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.ShipPortalAxisStopCheck
 "$J/java" -cp "$O/tests:$O/classes:$CP" dev.cloudwindow.DeckSeamContinuityCheck
cp "$B" "$O/preview.jar"
python3 - "$B" "$O/classes" <<'PYJSON'
import json,sys,zipfile
from pathlib import Path
with zipfile.ZipFile(sys.argv[1]) as base:
    config=json.loads(base.read("realwalkers.client.mixins.json"))
assert config["package"]=="dev.realwalkers.mixin"
common=config.setdefault("mixins",[])
for mixin in ("NativeCloudAperturePriorityMixin","NativeCloudTransportTraceMixin","NativeCloudSableGuardMixin"):
    if mixin not in common:common.append(mixin)
for mixin in ("IrisPortalTimingMixin","SodiumPortalTimingMixin","IrisPortalReuseMixin","IrisFrameTimingMixin"):
    if mixin not in config["client"]:config["client"].append(mixin)
(Path(sys.argv[2])/"realwalkers.client.mixins.json").write_text(json.dumps(config,indent=2)+"\n")
PYJSON
"$J/jar" --update --file "$O/preview.jar" -C "$O/classes" .
"$J/javap" -p -c -classpath "$O/preview.jar" dev.cloudwindow.HeavenReturnScene > "$O/return.txt"
"$J/javap" -p -c -classpath "$O/preview.jar" dev.cloudwindow.SceneClient > "$O/scene.txt"
grep -Fq realwalkers.heaven.viewportReturn "$O/return.txt"
grep -Fq PortalFrameTelemetry.post "$O/scene.txt"
mkdir -p "$(dirname "$F")"
install -m 0644 "$O/preview.jar" "$F"
sha256sum "$B" "$F"
