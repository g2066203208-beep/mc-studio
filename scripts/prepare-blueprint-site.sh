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
# Keep the clean public route in sync with each ESM imported by the editor and shop.
mkdir -p viewer/minecraft-buildings
cp "$root"/{block-rotation.mjs,shop-core.mjs,shop-ui.js,shop-ui.css} viewer/minecraft-buildings/

cp node_modules/three/build/three.module.js "$root/vendor/"
cp node_modules/three/examples/jsm/controls/OrbitControls.js "$root/vendor/addons/controls/"
cp node_modules/jszip/dist/jszip.min.js "$root/vendor/"
cp node_modules/three/LICENSE "$root/vendor/three-LICENSE.txt"
cp node_modules/jszip/LICENSE.markdown "$root/vendor/jszip-LICENSE.txt"
python3 -m pip install --quiet nbtlib==2.0.4
python3 scripts/build_modern_convenience_store.py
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
    shop_items={f"assets/minecraft/textures/item/{name}.png" for name in ("honey_bottle","cookie","milk_bucket")}
    for path in src.namelist():
        if path in shop_items or path.startswith(("assets/minecraft/models/","assets/minecraft/textures/block/","assets/minecraft/textures/entity/bed/","assets/minecraft/textures/entity/signs/","assets/minecraft/blockstates/")) and not path.endswith("/"):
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
# Construction preview: pin known-good baseline, separate from the public catalog.
preview=viewer/construction-preview
mkdir -p "$preview"
baseline=96080f67bb1a0cd8f988ffbbb525685a15e42072
raw="https://raw.githubusercontent.com/g2066203208-beep/mc-studio/$baseline"
curl -fsSL --retry 3 "$raw/projects/minecraft-buildings/library/aerogarage_residence_v2.nbt" -o "$preview/residence.nbt"
curl -fsSL --retry 3 "$raw/showroom-qa/residence/renovation-report.json" -o "$preview/revision.json"
python3 - <<'PY'
import hashlib,json
from pathlib import Path
root=Path('viewer/aero-world')
p=Path('viewer/construction-preview')
r=json.loads((p/'revision.json').read_text())
assert hashlib.sha256((p/'residence.nbt').read_bytes()).hexdigest()==r['sha256']
source=next(x for x in json.loads((root/'blueprints/catalog.json').read_text()) if x['id']=='townscape')
entry={**source,'id':'residence','name':'方块小镇 · 住宅施工预览','tag':'住宅 · 1区块','count':r['non_air'],'dimensions':r['size'],'revision':r['sha256'],'thumbnail':'residence-cover.webp'}
(p/'residence-cover.webp').write_bytes(Path('viewer/assets/construction/residence-cover.webp').read_bytes())
(p/'catalog.json').write_text(json.dumps([entry],ensure_ascii=False))
html=(root/'workspace.html').read_text().replace('<html lang="zh-CN">','<html lang="zh-CN" data-preview="true">').replace('<head>','<head><base href="../minecraft-buildings/">').replace('<title>我的世界建筑蓝图库</title>','<title>住宅施工预览</title>')
(p/'index.html').write_text(html)
PY

# Separate second construction page, generated from its own native NBT.
python3 - <<'PY'
import hashlib,json,shutil
from pathlib import Path
root=Path('viewer/aero-world')
p=Path('viewer/construction-preview')
r=json.loads(Path('showroom-qa/store/renovation-report.json').read_text())
entry=next(x for x in json.loads((root/'blueprints/catalog.json').read_text()) if x['id']=='modern_convenience_store')
shutil.copyfile(root/'blueprints/modern_convenience_store.nbt',p/'store.nbt')
assert hashlib.sha256((p/'store.nbt').read_bytes()).hexdigest()==r['sha256']
shutil.copyfile(root/'showroom-images/modern_convenience_store-0.webp',p/'store-cover.webp')
shutil.copyfile('showroom-qa/store/renovation-report.json',p/'store-revision.json')
entry.update(revision=r['sha256'],thumbnail='store-cover.webp',file='store.nbt')
entries=json.loads((p/'catalog.json').read_text());entries[0]['file']='residence.nbt';entries.append(entry)
(p/'catalog.json').write_text(json.dumps(entries,ensure_ascii=False))
# Keep prior convenience URL as a redirect, not a second viewer.
legacy=Path('viewer/construction-store');legacy.mkdir(exist_ok=True)
(legacy/'index.html').write_text('<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta http-equiv="refresh" content="0;url=../construction-preview/?id=modern_convenience_store"><title>施工预览</title></html>')
PY
# Remove the internal native fixture only from the public library after regression.
# Refresh the same-origin backups from one immutable revision of the
# unified library. Online previews still follow NBT edits without a deploy.
library_commit="$(git ls-remote origin refs/heads/construction-library | awk 'NR == 1 {print $1}')"
test "${#library_commit}" -eq 40
raw_library="https://raw.githubusercontent.com/g2066203208-beep/mc-studio/$library_commit/blueprints"
curl -fsSL --retry 3 "$raw_library/residence.nbt" -o "$preview/residence.nbt"
curl -fsSL --retry 3 "$raw_library/modern_convenience_store.nbt" -o "$preview/store.nbt"
python3 - <<'PY'
import hashlib,json,nbtlib
from pathlib import Path
p=Path('viewer/construction-preview')
rows=json.loads((p/'catalog.json').read_text())
for row in rows:
    report_file='revision.json' if row['id']=='residence' else 'store-revision.json'
    report=json.loads((p/report_file).read_text())
    filename=p/row['file']; b=filename.read_bytes(); n=nbtlib.load(filename)
    size=list(map(int,n['size'])); pal=n['palette']
    count=sum(str(pal[x['state']]['Name']) not in ('minecraft:air','minecraft:cave_air','minecraft:void_air') for x in n['blocks'])
    sha=hashlib.sha256(b).hexdigest()
    report.update(sha256=sha,non_air=count,size=size)
    row.update(count=count,dimensions=size,revision=sha)
    (p/report_file).write_text(json.dumps(report,ensure_ascii=False))
(p/'catalog.json').write_text(json.dumps(rows,ensure_ascii=False))
PY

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

node "$root/gallery-preview-test.cjs"

node "$root/gallery-mobile-layout-test.cjs"

node "$root/voxel-editor-test.cjs"
