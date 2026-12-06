#!/usr/bin/env bash
set -euo pipefail
# Original archives remain in the CI temp directory. Only geometry and texture
# data used by the published structures are exported; no complete JAR is served.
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
node scripts/build-blueprint-mods.mjs
cp asset-report/{asset-audit.json,blockstate-ids.json} "$root/prepared/"
node "$root/showroom-render-test.cjs"
cp projects/aerogarage-townscape/evidence/front-before-after.jpg "$root/showroom-images/townscape.jpg"
python3 - <<'PY'
from pathlib import Path
from PIL import Image
for p in Path('viewer/aero-world/showroom-images').glob('*.png'):
    Image.open(p).convert('RGB').save(p.with_suffix('.webp'),quality=90,method=6)
    p.unlink()
PY
node "$root/workspace-test.cjs"
