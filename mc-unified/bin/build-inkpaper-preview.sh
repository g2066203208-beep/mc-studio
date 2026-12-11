#!/usr/bin/env bash
# Compile and test opt-in paper preview; never modifies the live game instance.
set -euo pipefail
N="$(cd "$(dirname "$0")/.." && pwd)"
T="$N/runtime"
S="$N/source/real-walkers/inkpaper-runtime"
J="$T/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin"
if [ "$#" != 2 ]; then printf 'Usage: %s <base.jar> <new-preview.jar outside instance>\n' "$0" >&2; exit 2; fi
B="$(realpath "$1")"; F="$(realpath -m "$2")"
case "$F" in "$N/instance/"*) exit 2;; esac
[[ "$F" == *.jar && ! -e "$F" && -f "$B" ]] || exit 2
D="$(mktemp -d)";trap 'rm -rf "$D"' EXIT
C="$B:$(cat "$T/classpath"):$(paste -sd : "$T/build/moddev/clientLegacyClasspath.txt")"
mkdir -p "$D/classes" "$D/tests"
mapfile -d '' src < <(find "$S/src" -name '*.java' -print0 |sort -z)
mapfile -d '' tst < <(find "$S/tests" -name '*.java' -print0 |sort -z)
"$J/javac" -proc:none --release 21 -cp "$C" -d "$D/classes" "${src[@]}"
"$J/javac" -proc:none --release 21 -cp "$D/classes:$C" -d "$D/tests" "${tst[@]}"
for t in WallWalkCheck PaperSkinCheck PaperCameraCheck PaperCreaseCheck PaperGaitCheck PaperCanvasLatchCheck PaperStrokeCheck PaperFrameRouteCheck PaperDomainLayoutCheck PaperFrameRegistryCheck; do
  "$J/java" -cp "$D/tests:$D/classes:$C" dev.realwalkers.inkpaper.$t
done
cp "$B" "$D/preview.jar"
python - "$B" "$D/classes/realwalkers.client.mixins.json" <<'PY'
import json,sys,zipfile
from pathlib import Path
with zipfile.ZipFile(sys.argv[1]) as z: cfg=json.loads(z.read('realwalkers.client.mixins.json'))
assert cfg['package']=='dev.realwalkers.mixin'
if 'PaperShadowMixin' not in cfg['client']: cfg['client'].append('PaperShadowMixin')
if 'PaperStarCaptureMixin' not in cfg['client']: cfg['client'].append('PaperStarCaptureMixin')
Path(sys.argv[2]).write_text(json.dumps(cfg,indent=2)+'\n')
PY
python "$S/emit_paint_assets.py" "$B" "$D/classes"
if [ -d "$S/resources" ]; then cp -a "$S/resources/." "$D/classes/"; fi
"$J/jar" --update --file "$D/preview.jar" -C "$D/classes" .
install -m644 "$D/preview.jar" "$F"
sha256sum "$F"
