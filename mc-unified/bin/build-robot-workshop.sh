#!/usr/bin/env bash
set -euo pipefail
N="$(cd "$(dirname "$0")/.." && pwd)"
T="$N/runtime"; J="$T/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin"
F="$N/instance/mods/real-walkers-halo-isolated-preview.jar"
D="$N/source/real-walkers/robot/workshop"; O="$(mktemp -d)"
P="$N/instance/mods/.robot-workshop.tmp"
trap 'rm -rf -- "$O"; rm -f -- "$P"' EXIT
CREATE="$(find "$N/instance/mods" -maxdepth 1 -name "create-1.21.1-*.jar" -print -quit)"
python - "$CREATE" "$O/ponder.jar" <<'PY_PONDER'
from pathlib import Path
from zipfile import ZipFile
import sys
with ZipFile(sys.argv[1]) as archive:
    path=next(n for n in archive.namelist() if n.startswith("META-INF/jarjar/ponder-") and n.endswith(".jar"))
    Path(sys.argv[2]).write_bytes(archive.read(path))
PY_PONDER
CP="$CREATE:$O/ponder.jar:$(find "$T/.gradle-home/caches/modules-2/files-2.1/io.github.llamalad7" -name "mixinextras-neoforge*.jar" -print -quit):$F:$(cat "$T/classpath"):$(paste -sd ':' "$T/build/moddev/clientLegacyClasspath.txt")"
"$J/javac" --release 21 -proc:none -cp "$CP" -d "$O" "$D/src/dev/realwalkers/"*.java "$D/src/dev/realwalkers/mixin/"*.java "$N/source/real-walkers/angel-wing-recovery/src/dev/realwalkers/AngelHaloLight.java"
"$J/java" -cp "$O:$CP" dev.realwalkers.RobotWorkshop
"$J/java" -cp "$O:$CP" dev.realwalkers.RobotAssembly
"$J/java" -cp "$O:$CP" dev.realwalkers.RobotDrilling
exec 9>"$T/current.lock"
flock -n 9 || { echo 'Close Minecraft before installing the workshop'; exit 1; }
cp "$F" "$P"
python - "$P" "$O" <<'PATCHJSON'
import json,sys,zipfile,pathlib
jar,build=sys.argv[1:]
name="realwalkers.client.mixins.json"
with zipfile.ZipFile(jar) as f: spec=json.loads(f.read(name))
# Retire the brief "visual-only status" preview: effects keep vanilla behavior.
obsolete={"AngelEffectExecutionMixin","AngelEffectAttributeMixin"}
spec["mixins"]=[m for m in spec.get("mixins", []) if m not in obsolete]
for group,mods in {"mixins":["RobotBlockCollisionMixin","RobotEmptyTargetMixin","RobotFoodMixin","RobotContainerValidityMixin","RobotWorkbenchValidityMixin","RobotItemCombinerValidityMixin","AngelGateSpeciesMixin","AngelGateTravelMixin"],"client":["RobotBodyRenderMixin","RobotRealCameraMixin","RobotFirstPersonRenderMixin","AngelIrisHandLightMixin","HeavenClientDuskMixin","HeavenIrisTimeMixin"]}.items():
    for m in mods:
        if m not in spec.setdefault(group,[]): spec[group].append(m)
pathlib.Path(build,name).write_text(json.dumps(spec,indent=2)+"\n")
meta="META-INF/neoforge.mods.toml"
with zipfile.ZipFile(jar) as f: content=f.read(meta).decode()
if 'modId="create"' not in content:
    content+='\n[[dependencies.realwalkers]]\nmodId="create"\ntype="required"\nversionRange="[6.0.10,6.1)"\nordering="AFTER"\nside="BOTH"\n'
pathlib.Path(build,meta).parent.mkdir(exist_ok=True)
pathlib.Path(build,meta).write_text(content)

PATCHJSON
"$J/jar" uf "$P" -C "$O" dev/realwalkers -C "$O" realwalkers.client.mixins.json -C "$O" META-INF/neoforge.mods.toml -C "$D/resources" data
"$J/jar" tf "$P" | grep 'robot_workshop.json'
mv -T "$P" "$F"
cd "$N"
find instance/mods instance/resourcepacks instance/shaderpacks -maxdepth 1 -type f -print0 | sort -z | xargs -0 sha256sum > STACK.SHA256
