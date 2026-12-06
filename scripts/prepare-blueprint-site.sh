#!/usr/bin/env bash
set -euo pipefail
# Original Mod archives remain in CI temp. The public site ships only vanilla resources,
# required-Mod metadata, original NBT files and the rendering code.
root=viewer/aero-world
original="$RUNNER_TEMP/blueprint-original-jars"
python3 scripts/aeroworld-audit-assets.py --out asset-report --jars "$original"
npm install --no-save playwright-core@1.51.1 three@0.164.1 jszip@3.10.1
python3 -m pip install --quiet Pillow
mkdir -p "$root/vendor/addons/controls" "$root/showroom-images"
cp node_modules/three/build/three.module.js "$root/vendor/"
cp node_modules/three/examples/jsm/controls/OrbitControls.js "$root/vendor/addons/controls/"
cp node_modules/jszip/dist/jszip.min.js "$root/vendor/"
cp node_modules/three/LICENSE "$root/vendor/three-LICENSE.txt"
cp node_modules/jszip/LICENSE.markdown "$root/vendor/jszip-LICENSE.txt"
node scripts/build-nbt-library.mjs
node scripts/test-nbt-library.mjs
python3 -m http.server 8765 --directory viewer >/tmp/workspace-http.log 2>&1 &
server=$!
trap 'kill "$server" 2>/dev/null || true' EXIT
export VANILLA_JAR="$original/minecraft-1.21.1.jar"
export ORIGINAL_JARS="$original"
node "$root/prepare-models.cjs"
python3 - "$VANILLA_JAR" "$root/prepared/vanilla.zip" <<'PY'
import sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as src,zipfile.ZipFile(sys.argv[2],"w",zipfile.ZIP_DEFLATED,compresslevel=6) as dst:
    for path in src.namelist():
        if path.startswith(("assets/minecraft/models/","assets/minecraft/textures/block/","assets/minecraft/textures/entity/bed/","assets/minecraft/textures/entity/signs/","assets/minecraft/blockstates/")) and not path.endswith("/"):
            dst.writestr(path,src.read(path))
    assert all(p.startswith("assets/minecraft/") for p in dst.namelist())
print("Vanilla-only JSON and texture archive created; no Mod models, textures or classes")
PY
node scripts/build-blueprint-mods.mjs
cp asset-report/{asset-audit.json,blockstate-ids.json} "$root/prepared/"
node "$root/showroom-render-test.cjs"
node "$root/gallery-cover-test.cjs"
python3 - <<'PY'
from pathlib import Path
from PIL import Image
for p in Path('viewer/aero-world/showroom-images').glob('*.png'):
    Image.open(p).convert('RGB').save(p.with_suffix('.webp'),quality=90,method=6)
    p.unlink()
PY
node "$root/workspace-test.cjs"
# Remove the internal native fixture only from the public library after regression.
python3 - <<'PY'
import json
from pathlib import Path
root=Path("viewer/aero-world")
p=root/"blueprints/catalog.json"
rows=json.loads(p.read_text())
rows=[r for r in rows if r["id"]!="townscape"]
for r in rows:
    r["thumbnail"]=r["id"]+"-0.webp"
    assert (root/"showroom-images"/r["thumbnail"]).is_file()
p.write_text(json.dumps(rows,ensure_ascii=False,indent=2))
(root/"blueprints/townscape.nbt").unlink(missing_ok=True)
for p in (root/"showroom-images").glob("townscape*"): p.unlink()
print("PUBLIC_GALLERY", [r["id"] for r in rows])
PY
node "$root/gallery-public-test.cjs"
