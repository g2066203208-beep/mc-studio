#!/usr/bin/env bash
# Use --check to compile and test without touching the running instance.
set -euo pipefail
N="$(cd "$(dirname "$0")/.." && pwd)"
T="$N/runtime"; J="$T/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin"
F="$N/instance/mods/real-walkers-halo-isolated-preview.jar"
S="$N/source/real-walkers"
SOURCE=("$S/portal-recovery/src/dev/cloudwindow/HeavenReturnWindow.java" "$S/portal-recovery/src/dev/cloudwindow/SceneClient.java" "$S/portal-recovery/src/dev/cloudwindow/RenderHandoffLease.java" "$S/portal-recovery/src/dev/cloudwindow/PortalFrameTelemetry.java" "$S/portal-recovery/src/dev/cloudwindow/HeavenReturnScene.java" "$S/portal-recovery/src/dev/cloudwindow/DetachedDestination.java" "$S/player-angel-recovery/AngelElytraStartMixin.java" "$S/player-angel-recovery/AngelElytraKeepMixin.java" "$S/player-angel-recovery/AngelElytraInputMixin.java" "$S/shared-character/src/dev/realwalkers/SharedCharacterProfile.java" "$S/player-angel-recovery/AngelPlayerRanks.java" "$S/player-angel-recovery/AngelSurvivalHud.java" "$S/player-angel-recovery/HeavenDownlink.java" "$S/player-angel-recovery/HeavenFloorRepair.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/UndeadSix.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/IntactGhostModel.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/GhostTipProfile.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/NightmareModel.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/FerrymanLayer.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/FerrymanSoftCloth.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/ReaperFog.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/NightmareMesh.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/PlayerNightmareState.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/PlayerNightmareRender.java" "$S/undead-recovery/fragment-stage/src/dev/realwalkers/mixin/NightmarePlayerModelMixin.java")
TEST="$S/shared-character/tests/dev/realwalkers/SharedCharacterProfileTest.java"
LOD_TEST="$S/undead-recovery/fragment-stage/test/dev/realwalkers/NightmareMeshLodTest.java"
CHECK="${1:-}"
case "$CHECK" in
  --check) ;;
  '') exec 9>"$T/current.lock"; flock -n 9 || { echo 'Stop the running Minecraft client first' >&2; exit 1; };;
  *) echo 'Usage: build-nightmare.sh [--check]' >&2; exit 2;;
esac
O="$(mktemp -d)"
P="$N/instance/mods/.npc-update.tmp"
trap 'rm -rf -- "$O"; if [[ "$CHECK" != --check ]]; then rm -f -- "$P"; fi' EXIT
CP="$(find "$N/instance/mods" -maxdepth 1 -name 'touch_n_motion*.jar' -print -quit):$(find "$N/instance/mods" -maxdepth 1 -name 'entity_model_features*.jar' -print -quit):$(find "$T/.gradle-home/caches/modules-2/files-2.1/io.github.llamalad7" -name "mixinextras-neoforge*.jar" -print -quit):$F:$(find "$N/instance/mods" -maxdepth 1 -name 'better_mob_combat_reimagined*.jar' -print -quit):$(cat "$T/classpath"):$(paste -sd ':' "$T/build/moddev/clientLegacyClasspath.txt")"
"$J/javac" --release 21 -proc:none -cp "$CP" -d "$O" "${SOURCE[@]}" "$TEST" "$LOD_TEST"
"$J/java" -cp "$O:$CP" dev.realwalkers.SharedCharacterProfileTest
"$J/java" -cp "$O:$S/undead-recovery/fragment-stage/assets:$CP" dev.realwalkers.NightmareMeshLodTest
if [[ "$CHECK" == --check ]]; then exit 0; fi
rm "$O/dev/realwalkers/SharedCharacterProfileTest.class" "$O/dev/realwalkers/NightmareMeshLodTest.class"
cp "$F" "$P"
python - "$P" "$O" <<'PYCFG'
import json, sys, zipfile
from pathlib import Path
jar,root=sys.argv[1:]
name="realwalkers.client.mixins.json"
with zipfile.ZipFile(jar) as z:
    settings=json.loads(z.read(name))
if "NightmarePlayerModelMixin" not in settings["client"]:settings["client"].append("NightmarePlayerModelMixin")
for group, names in {"mixins":["AngelElytraStartMixin","AngelElytraKeepMixin"],"client":["AngelElytraInputMixin"]}.items():
    for mixin in names:
        if mixin not in settings.setdefault(group,[]):settings[group].append(mixin)
Path(root,name).write_text(json.dumps(settings,indent=2))
PYCFG
"$J/jar" uf "$P" -C "$O" dev/realwalkers -C "$O" dev/cloudwindow -C "$O" realwalkers.client.mixins.json -C "$S/undead-recovery/fragment-stage/assets" assets
"$J/javap" -p -cp "$P" dev.realwalkers.NightmareModel | grep -q shadows
mv -T "$P" "$F"
cd "$N"
find instance/mods instance/resourcepacks instance/shaderpacks -maxdepth 1 -type f -print0 | sort -z | xargs -0 sha256sum > STACK.SHA256
sha256sum -c STACK.SHA256
