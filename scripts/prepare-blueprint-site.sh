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


# Ship a complete, same-origin construction library even when the browser's
# anonymous GitHub API request is rate limited or unavailable.
snapshot_dir="$(mktemp -d)"
git fetch --no-tags origin "$library_commit"
git archive FETCH_HEAD blueprints | tar -x -C "$snapshot_dir"
python3 - "$snapshot_dir/blueprints" "$library_commit" <<'PY'
import hashlib, json, re, shutil, sys
from pathlib import Path
import nbtlib
source=Path(sys.argv[1])
commit=sys.argv[2]
target=Path('viewer/construction-preview')
catalog=target/'catalog.json'
rows=json.loads(catalog.read_text())
by_id={r['id']:r for r in rows}
files=sorted(p for p in source.glob('*.nbt') if p.is_file() and re.fullmatch(r'[a-z0-9][a-z0-9_-]{0,63}\.nbt',p.name))
ids={p.stem for p in files}
assert len(ids)>=25 and {'residence','modern_convenience_store','yuushya_cinema','yuushya_school_campus'}<=ids, 'Refusing to deploy a partial construction library'
for src in files:
    b=src.read_bytes()
    assert 0<len(b)<=32*1024*1024, src
    n=nbtlib.load(src)
    pal=n['palette']
    count=sum(str(pal[x['state']]['Name']) not in ('minecraft:air','minecraft:cave_air','minecraft:void_air') for x in n['blocks'])
    row=by_id.get(src.stem)
    if row is None:
        row={'id':src.stem,'name':src.stem.replace('_',' '),'tag':'施工蓝图','mods':[],'unresolvedNamespaces':[]}
        rows.append(row)
    name=row.get('file',src.name)
    (target/name).write_bytes(b)
    rev=hashlib.sha256(b).hexdigest()
    row.update(file=name,revision=rev,count=count,dimensions=list(map(int,n['size'])),libraryCommit=commit)
    meta=src.with_suffix('.json')
    if meta.is_file():
        doc=json.loads(meta.read_text())
        for key in ('name','tag'):
            if isinstance(doc.get(key),str) and doc[key].strip():
                row[key]=doc[key].strip()[:100]
    cover=src.with_suffix('.webp')
    if cover.is_file():
        shutil.copyfile(cover,target/cover.name)
        row['thumbnail']=cover.name
assert len(rows)==len(ids)==len({r['id'] for r in rows})
out=target/'catalog.json.tmp'
out.write_text(json.dumps(rows,ensure_ascii=False),encoding='utf-8')
out.replace(catalog)
print('FULL_CONSTRUCTION_SNAPSHOT',commit,len(rows))
PY
rm -r "$snapshot_dir"

# Reproduce the reported failure: deny the live GitHub directory and verify that
# both the list and selector still offer the entire packaged snapshot.
node <<'JS'
const {chromium}=require('playwright-core');
const assert=require('node:assert/strict');
const expected=require('./viewer/construction-preview/catalog.json');
(async()=>{
 let p;
 const browser=await chromium.launch({channel:'chrome',headless:true,args:['--no-sandbox','--use-angle=swiftshader','--enable-unsafe-swiftshader']});
 try {
  p=await browser.newPage();
  const base='http://127.0.0.1:8765';
  await p.route(base+'/minecraft-buildings/**',async r=>r.fulfill({response:await r.fetch({url:r.request().url().replace('/minecraft-buildings/','/aero-world/')})}));
  await p.route('https://api.github.com/**',r=>r.fulfill({status:429,headers:{'access-control-allow-origin':'*'},body:'{}'}));
  await p.route('https://raw.githubusercontent.com/**',r=>r.abort());
  await p.goto(base+'/construction-preview/?id=yuushya_cinema');
  await p.waitForFunction(({count})=>document.querySelectorAll('#constructionPicker option').length===count&&document.querySelector('#meta')?.textContent.includes('方块'),{count:expected.length},{timeout:30000});
  assert.equal(await p.locator('#buildings .building').count(),expected.length);
  assert.match(await p.locator('#name').textContent(),/电影院/);
  assert.ok(expected.length>=25);
  const category=p.getByLabel('建筑分类');
  await category.selectOption('transport');
  const roads=await p.locator('#buildings .building').evaluateAll(bs=>bs.map(b=>b.dataset.id));
  assert.deepEqual(roads.sort(),expected.filter(e=>e.id.startsWith('road_')||e.id==='yuushya_large_parking').map(e=>e.id).sort());
  await category.selectOption('leisure');
  await p.locator('#search').fill('电影');
  assert.deepEqual(await p.locator('#buildings .building').evaluateAll(bs=>bs.map(b=>b.dataset.id)),['yuushya_cinema']);
  await category.selectOption('food');
  assert.equal(await p.locator('#buildings .building').count(),0);
  await p.locator('#search').fill('');
  await category.selectOption('all');
  assert.equal(await p.locator('#buildings .building').count(),expected.length);
  console.log('CONSTRUCTION_API_UNAVAILABLE_OK',expected.length);
  console.log('CONSTRUCTION_CATEGORY_AND_SEARCH_OK',roads.length);
  await p.setViewportSize({width:390,height:844});
  await p.goto(base+'/construction-preview/');
  const catalog=p.locator('#visualCatalog[open]');
  await catalog.waitFor();
  await p.waitForFunction(n=>document.querySelectorAll('#visualCatalog .mc-catalog-card').length===n,expected.length);
  assert.ok(await catalog.evaluate(el=>el.scrollWidth<=el.clientWidth+1));
  assert.equal(new URL(p.url()).searchParams.has('id'),false);
  await catalog.locator('.mc-catalog-tabs [data-category=leisure]').click();
  await catalog.getByRole('searchbox',{name:'在蓝图库中搜索'}).fill('电影');
  await catalog.getByRole('combobox',{name:'蓝图占地'}).selectOption('large');
  const match=catalog.locator('.mc-catalog-card');
  assert.equal(await match.count(),1);
  assert.equal(await match.getAttribute('data-id'),'yuushya_cinema');
  await p.waitForFunction(()=>{const i=document.querySelector('#visualCatalog .mc-catalog-card img');return i?.complete&&i.naturalWidth>0});
  await match.click();
  assert.equal(await p.locator('#visualCatalog[open]').count(),0);
  assert.match(await p.locator('#name').textContent(),/电影院/);
  console.log('VISUAL_CATALOG_MOBILE_OK',expected.length);
  await p.setViewportSize({width:1440,height:900});
  await p.goto(base+'/construction-preview/?mode=world');
  const state=()=>p.evaluate(()=>window.__worldPlanner.state);
  await p.waitForFunction(()=>window.__worldPlanner?.state.on&&!window.__worldPlanner.state.pending);
  await p.locator('#worldTemplate').selectOption('yuushya_school_campus');
  const plot=async(x,z)=>p.evaluate(([x,z])=>window.__worldPlanner.screen(x,z),[x,z]);
  const p0=await plot(3,3);
  await p.mouse.move(p0.x,p0.y);
  await p.waitForFunction(()=>window.__worldPlanner.state.ghost);
  assert.deepEqual((await state()).footprint,[5,4]);
  await p.keyboard.press('e');
  assert.deepEqual((await state()).footprint,[4,5]);
  await p.keyboard.press('q');
  assert.deepEqual((await state()).footprint,[5,4]);
  await p.mouse.click(p0.x,p0.y);
  await p.waitForFunction(()=>window.__worldPlanner.state.cells.length===1&&!window.__worldPlanner.state.pending,null,{timeout:90000});
  assert.deepEqual((await state()).cells[0].d,[80,13,64]);
  const p1=await plot(4,3);
  await p.mouse.move(p1.x,p1.y);
  await p.waitForFunction(()=>window.__worldPlanner.state.draft?.blocked);
  await p.mouse.click(p1.x,p1.y);
  assert.equal((await state()).cells.length,1);
  await p.keyboard.press('Escape');
  const placed=(await state()).cells[0];
  // Rendering a large Mod template changes the viewport width; project the current ground position again.
  const pick=await plot(placed.x+1,placed.z+1);
  await p.mouse.move(pick.x,pick.y);
  await p.waitForFunction(([x,z])=>{const q=window.__worldPlanner.state.hover;return q?.x===x&&q?.z===z;},[placed.x+1,placed.z+1]);
  await p.mouse.click(pick.x,pick.y);
  assert.equal(await p.locator('#worldRemove').isEnabled(),true,'Clicking inside the placed footprint should select the whole school');
  await p.keyboard.press('Delete');
  await p.waitForFunction(()=>window.__worldPlanner.state.cells.length===0&&!window.__worldPlanner.state.pending);
  await p.keyboard.press('Control+z');
  await p.waitForFunction(()=>window.__worldPlanner.state.cells.length===1&&!window.__worldPlanner.state.pending,null,{timeout:90000});
  const x0=(await state()).target[0];
  for(let i=0;i<9;i++)await p.keyboard.press('d');
  assert.ok((await state()).target[0]>x0+128);
  await p.reload();
  await p.waitForFunction(()=>window.__worldPlanner?.state.cells.length===1&&!window.__worldPlanner.state.pending,null,{timeout:90000});
  assert.deepEqual((await state()).cells[0].d,[80,13,64]);
  console.log('WORLD_GHOST_MULTI_CHUNK_SHORTCUTS_OK');


 } finally {if(p)await p.unrouteAll({behavior:'ignoreErrors'});await browser.close();}
})().catch(e=>{console.error(e);process.exitCode=1});
JS
