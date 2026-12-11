#!/usr/bin/env bash
# Build optional item registry + accepted Blender assets. Never touches the installed profile.
set -euo pipefail
N="$(cd "$(dirname "$0")/.." && pwd)"
T="$N/runtime"; J="$T/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin"
S="$N/source/real-walkers/aquatic-instruments-runtime"
F="${1:-$T/build/real-walkers-aquatic-orchestra-0.3.0.jar}"
[ ! -f "$N/source/real-walkers/aquatic-instruments-runtime/approved-swim-frames.zip" ] || python3 "$N/source/real-walkers/aquatic-instruments-runtime/export_approved_swim.py"
O="$(mktemp -d)"
trap 'rm -rf -- "$O"' EXIT
CP="$(cat "$T/classpath"):$(paste -sd : "$T/build/moddev/clientLegacyClasspath.txt")"
"$J/javac" --release 21 -proc:none -cp "$CP" -d "$O" "$S/src/dev/realwalkers/aquaticorchestra/"*.java "$S/src/dev/realwalkers/aquaticorchestra/client/"*.java "$S/src/dev/realwalkers/aquaticorchestra/audio/"*.java "$S/src/dev/realwalkers/aquaticorchestra/piano/"*.java "$S/src/dev/realwalkers/aquaticorchestra/guitar/"*.java
"$J/javac" --release 21 -proc:none -cp "$O:$CP" -d "$O/tests" "$S/tests/dev/realwalkers/aquaticorchestra/"*.java
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.ModelParseCheck "$S/resources/assets/aquaticorchestra"
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.PianoChartCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.SaxChartCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.SaxFingeringCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.SaxManualInputCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.TrumpetFingeringCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.TrumpetGuideCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.TrumpetValveRegionsCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.ThereminFieldCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.TromboneSlideCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.HandpanSurfaceCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.CelloBowCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.HarpStringsCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.SamplerGridCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.RecorderFingeringCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.FluteAimCheck
"$J/java" -cp "$O/tests:$O:$CP" dev.realwalkers.aquaticorchestra.ViolinBoardCheck
mkdir -p "$(dirname "$F")"
"$J/jar" --create --file "$O/mod.jar" -C "$O" dev -C "$S/resources" .
AUDIO="${AQUATIC_MINECRAFT_AUDIO:-$N/../deliverables/aquatic-audio-minecraft}"
test -f "$AUDIO/assets/aquaticorchestra/sounds.json"
"$J/jar" --update --file "$O/mod.jar" -C "$AUDIO" assets
python3 "$S/extend_performance_audio.py" "$AUDIO" "$O/staged-audio"
python3 "$S/stage_handpan_notes.py" "$AUDIO" "$O/staged-audio"
python3 "$S/stage_cello_bows.py" "$AUDIO" "$O/staged-audio"
python3 "$S/stage_harp_notes.py" "$AUDIO" "$O/staged-audio"
python3 "$S/stage_sampler_pads.py" "$AUDIO" "$O/staged-audio" "$S/src/dev/realwalkers/aquaticorchestra/SamplerGrid.java"
python3 "$S/stage_recorder_notes.py" "$AUDIO" "$O/staged-audio"
FLUTE_SOURCE="${AQUATIC_FLUTE_SOURCE:-$N/../deliverables/aquatic-audio-sources/iowa-flute-archive}"
if [ -f "$FLUTE_SOURCE/source-audit.json" ]; then
  python3 "$S/stage_flute_notes.py" "$FLUTE_SOURCE" "$O/staged-audio"
fi
VIOLIN_SOURCE="${AQUATIC_VIOLIN_SOURCE:-$N/../deliverables/aquatic-audio-sources/iowa-violin-archive}"
if [ -f "$VIOLIN_SOURCE/source-audit.json" ]; then
  python3 "$S/stage_violin_notes.py" "$VIOLIN_SOURCE" "$O/staged-audio"
fi
PYTHONDONTWRITEBYTECODE=1 python3 "$S/guitar_charts/stage_notes.py" "$AUDIO" "$O/staged-audio"
SAX_SOURCE="${AQUATIC_SAX_SOURCE:-$N/../deliverables/aquatic-audio-sources/mtg-solo-sax-probe}"
if [ -f "$SAX_SOURCE/mtg-source-audit.json" ]; then
  python3 "$S/stage_sax_notes.py" "$SAX_SOURCE" "$O/staged-audio"
fi
TRUMPET_SOURCE="${AQUATIC_TRUMPET_SOURCE:-$N/../deliverables/aquatic-audio-sources/iowa-trumpet-full}"
if [ -f "$TRUMPET_SOURCE/verified.json" ]; then
  python3 "$S/stage_trumpet_notes.py" "$TRUMPET_SOURCE" "$O/staged-audio"
fi
python3 "$S/stage_theremin_tone.py" "$O/staged-audio"
TROMBONE_SOURCE="${AQUATIC_TROMBONE_SOURCE:-$N/../deliverables/aquatic-audio-sources/iowa-tenor-trombone-ff}"
if [ -f "$TROMBONE_SOURCE/verified.json" ]; then
  python3 "$S/stage_trombone_notes.py" "$TROMBONE_SOURCE" "$O/staged-audio"
fi
# The horn bank is opt-in until its manual controller and its live QA pass.
if [[ -n "${AQUATIC_HORN_SOURCE:-}" ]]; then
  python3 "$S/stage_horn_notes.py" "$AQUATIC_HORN_SOURCE" "$O/staged-audio"
fi
"$J/jar" --update --file "$O/mod.jar" -C "$O/staged-audio" assets
install -m 0644 "$O/mod.jar" "$F"
"$J/jar" tf "$F" | grep -Fx "aquaticorchestra-performance.client.mixins.json"
"$J/java" -cp "$O/tests:$F:$CP" dev.realwalkers.aquaticorchestra.piano.GrandCaseCheck
echo "$F"
