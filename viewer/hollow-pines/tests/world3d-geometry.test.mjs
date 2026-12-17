/** Real geometry/rig checks. This is not a browser render, visual approval or multiplayer test. */
import test from 'node:test';
import assert from 'node:assert/strict';
import { existsSync } from 'node:fs';
import { readFile } from 'node:fs/promises';
const moduleRoot = existsSync(new URL('../shared.js', import.meta.url)) ? '../' : '../dist/';
const threeURL = new URL(moduleRoot + 'vendor/three/three.module.min.js', import.meta.url);
const sharedURL = new URL(moduleRoot + 'shared.js', import.meta.url);
const THREE = await import(threeURL.href);
const simulation = await import(sharedURL.href);
const source = (await readFile(new URL(moduleRoot + 'world3d.js', import.meta.url), 'utf8'))
  .replace("from 'three'", `from '${threeURL.href}'`)
  .replace("from './shared.js'", `from '${sharedURL.href}'`);
const assets = await import(`data:text/javascript;base64,${Buffer.from(source).toString('base64')}`);

test('the procedural environment uses finite real geometry, dynamic world anchors and a working cabin', () => {
  const world = simulation.createWorld(73013);
  const environment = assets.buildWorld(THREE, world);
  const state = simulation.createState(73013);
  const player = simulation.addPlayer(state, 'geometry-qa', 'Geometry QA');
  let meshes = 0, instances = 0;
  environment.group.traverse(object => {
    if (!object.isMesh) return;
    meshes++;
    if (object.isInstancedMesh) instances += object.count;
    assert(object.geometry.attributes.position?.count > 0, 'meshes have vertices');
    for (const value of object.geometry.attributes.position.array) assert(Number.isFinite(value));
  });
  assert(meshes > 30 && instances > world.trees.length, 'world has batched 3D vegetation');
  // The view-only horizon continues the real heightfield in both quality tiers.
  // It must not silently become walkable or part of mouse terrain picking.
  const apron=environment.group.getObjectByName('forest-horizon-apron');
  assert(apron && apron.parent===environment.terrain.parent);
  assert(!environment.terrain.getObjectByName('forest-horizon-apron'));
  const horizon=apron.getObjectByName('horizon-heightfield');
  assert.equal(horizon.castShadow,false);
  assert.equal(horizon.material.map.wrapS,THREE.MirroredRepeatWrapping);
  const halfW=world.width*assets.SCALE/2,halfD=world.height*assets.SCALE/2;
  const down=new THREE.Vector3(0,-1,0);
  for(const software of [false,true]){
    environment.setQuality({software});
    environment.group.updateMatrixWorld(true);
    for(const [x,z] of [[-halfW,-halfD],[-halfW+16,-halfD],[halfW,halfD],[halfW,halfD-8]]){
      const ray=new THREE.Raycaster(new THREE.Vector3(x,30,z),down,0,60);
      const inside=ray.intersectObjects(environment.terrain.children,false);
      const outside=ray.intersectObject(horizon,false);
      assert(inside.length&&outside.length,'seam covered by both actual meshes');
      assert(Math.abs(inside[0].point.y-outside[0].point.y)<1e-4,'no height discontinuity at seam vertex');
    }
    for(const [x,z] of [[-halfW-10,0],[halfW+10,0],[0,-halfD-10],[0,halfD+10],[-halfW-10,-halfD-10]]){
      const ray=new THREE.Raycaster(new THREE.Vector3(x,30,z),down,0,60);
      assert.equal(ray.intersectObjects(environment.terrain.children,false).length,0,'outside remains excluded from terrain aiming');
      assert(ray.intersectObject(horizon,false).length,'view-only ground covers side and corner');
    }
  }
  const woodland=apron.getObjectByName('horizon-woodland');
  assert(woodland && !environment.terrain.getObjectByName('horizon-woodland'));
  const placements=assets.horizonTreePlacements(world,horizon.userData.lowGeometry);
  assert.deepEqual(placements,assets.horizonTreePlacements(world,horizon.userData.lowGeometry));
  assert.notDeepEqual(placements,assets.horizonTreePlacements({...world,seed:42},horizon.userData.lowGeometry));
  assert(placements.length>=40&&placements.length<=128,'bounded, non-empty view-only woodland');
  let trunks=0,crowns=0,triangles=0;
  for(const mesh of woodland.children){
    assert(mesh.isInstancedMesh && !mesh.castShadow && !mesh.receiveShadow);
    assert.equal(mesh.material.stencilWrite,false);
    if(mesh.name==='horizon-trunks')trunks+=mesh.count;
    else if(mesh.name==='horizon-needles')crowns+=mesh.count;
    else assert.fail('unexpected horizon mesh');
    triangles+=mesh.count*(mesh.geometry.index?.count||mesh.geometry.attributes.position.count)/3;
  }
  assert.equal(trunks,placements.length);assert.equal(crowns,placements.length);
  assert(woodland.children.length<=8&&triangles<=128*92,'bounded horizon render budget');
  for(const t of placements){
    assert(Math.max(Math.abs(t.x)-halfW,Math.abs(t.z)-halfD)>=5);
    assert(Math.max(Math.abs(t.x)-halfW,Math.abs(t.z)-halfD)<=25);
    assert(!placements.some(q=>q!==t&&Math.hypot(t.x-q.x,t.z-q.z)<5.6));
  }
  for(const software of [false,true]){
    environment.setQuality({software});environment.group.updateMatrixWorld(true);
    for(const t of placements.filter((_,i)=>i%11===0)){
      const ray=new THREE.Raycaster(new THREE.Vector3(t.x,30,t.z),down,0,60);
      const hit=ray.intersectObject(horizon,false)[0];
      assert(hit&&Math.abs(hit.point.y-t.y)<1e-4,'root anchored on actual high/low shared vertex');
    }
  }
  environment.setQuality({software:false});
  const cabin = environment.cabins[0];
  assert(Math.abs(cabin.deckHeight - world.buildings[0].foundationHeight - .12) < 1e-9);
  // Probe the actual rendered cabin geometry, not just the dimensions of its recipe.
  // At plank centres only wood may be on the walkable deck plane; stone is below it.
  environment.group.updateMatrixWorld(true);
  const W = world.buildings[0].w * assets.SCALE, D = world.buildings[0].h * assets.SCALE;
  const count = Math.ceil(W / .22);
  const deckMeshes = cabin.group.children.filter(o => o.isMesh);
  for (const k of [2, Math.floor(count / 2), count - 3]) {
    const origin = cabin.group.localToWorld(new THREE.Vector3((k + .5) * W / count, .2, D * .37));
    const ray = new THREE.Raycaster(origin, new THREE.Vector3(0,-1,0), 0, .6);
    const hits = ray.intersectObjects(deckMeshes, false);
    const top = hits.filter(h => Math.abs(h.point.y - cabin.deckHeight) < 1e-5);
    assert.equal(new Set(top.map(h => h.object.uuid)).size, 1, 'no coplanar stone and deck top');
    assert(hits.some(h => Math.abs(h.point.y - (cabin.deckHeight - .09)) < 1e-5), 'foundation supports underside of deck');
  }
  const generator = environment.group.getObjectByName('generator');
  assert(Math.abs(generator.position.x - (world.pois.generator.x - world.width / 2) * .04) < 1e-8);
  assert(Math.abs(generator.position.z - (world.pois.generator.y - world.height / 2) * .04) < 1e-8);
  for (let i = 0; i < 120; i++) environment.update(i / 60, 1 / 60, state, player, null);
  assert(cabin.fade < .01, 'roof fades away for an indoor player');
  assert(cabin.wallMeshes.every(mesh => mesh.material.clippingPlanes?.length === 1));
  assert(cabin.door.rotation.y < -1.5, 'open door moves on its hinge');
  state.door.open = false;
  for (let i = 0; i < 120; i++) environment.update(2 + i / 60, 1 / 60, state, { x: 10, y: 10 }, null);
  assert(cabin.fade > .99, 'roof returns outside');
  assert(cabin.wallMeshes.every(mesh => !mesh.material.clippingPlanes));
  assert(Math.abs(cabin.door.rotation.y) < .001, 'closed door returns to its real doorway');
  assert(environment.group.children.some(mesh => mesh.userData.forestCell), 'trees are spatially batched for culling');
  environment.dispose();
});

test('survivor and creature rigs animate finite joints while renderer retains root transforms', () => {
  for (const kind of ['survivor', 'stalker', 'crawler']) {
    const actor = assets.buildActor(kind);
    actor.group.position.set(5, 2, 7);
    actor.group.rotation.y = 1.2;
    for (let frame = 0; frame < 90; frame++) {
      actor.update({ id: 'rig-qa', alive: true, _renderMoving: true, _renderSpeed: 104, weapon: frame < 30 ? 'shotgun' : frame < 60 ? 'axe' : 'flare', cooldown: .35 }, 1 / 60, frame / 60);
      actor.group.traverse(object => {
        assert(object.position.toArray().every(Number.isFinite));
        assert(object.rotation.toArray().slice(0, 3).every(Number.isFinite));
      });
    }
    assert.deepEqual(actor.group.position.toArray(), [5, 2, 7]);
    assert.equal(actor.group.rotation.y, 1.2);
    if (kind === 'survivor') {
      assert.equal(actor.flare.visible, true);
      assert.equal(actor.shotgun.visible, false);
      assert.equal(actor.axe.visible, false);
    }
    actor.dispose();
  }
});

test('tree LOD preserves deterministic branch anchors, finite surfaces and the pine leader', () => {
  for (const seed of [73013, 42, 912345]) for (let variant = 0; variant < 3; variant++) {
    const high = assets.buildTreePrototype(seed, variant);
    const low = assets.buildTreePrototype(seed, variant, true);
    const repeat = assets.buildTreePrototype(seed, variant);
    for (const name of ['bark', 'foliage']) {
      const hp = high[name].attributes.position, lp = low[name].attributes.position;
      if (!hp) { assert.equal(variant, 2); assert.equal(name, 'foliage'); continue; }
      assert(lp.count <= hp.count);
      assert.deepEqual(hp.array, repeat[name].attributes.position.array);
      for (const g of [high[name], low[name]]) {
        assert.equal(g.attributes.position.count % 3, 0);
        assert.equal(g.attributes.normal.count, g.attributes.position.count);
        assert.equal(g.attributes.uv.count, g.attributes.position.count);
        assert(g.attributes.position.array.every(Number.isFinite));
      }
    }
    if (variant === 0) {
      assert(low.foliage.attributes.position.count < high.foliage.attributes.position.count);
      high.foliage.computeBoundingBox(); low.foliage.computeBoundingBox();
      assert(Math.abs(high.foliage.boundingBox.max.y - low.foliage.boundingBox.max.y) < 1e-5, 'leader tip survives LOD');
    }
    for (const p of [high, low, repeat]) { p.bark.dispose(); p.foliage.dispose(); }
  }
});


test('canopy stencil isolates local opaque geometry, not shared material or other actors', () => {
 const world=simulation.createWorld(73013),environment=assets.buildWorld(THREE,world),state=simulation.createState(73013);
 const player=simulation.addPlayer(state,'cutaway','Cutaway QA');
 const camera=new THREE.PerspectiveCamera(38,1,.15,140);
 const leaves=[],solids=[];environment.group.traverse(o=>{
  if(!o.isMesh)return;
  if(o.material.userData.canopyLeaf)leaves.push(o);else if(!o.material.transparent)solids.push(o);
 });
 assert(leaves.length>0&&solids.length>0);
 const leaf=leaves[0].material;
 assert(leaves.every(o=>o.material===leaf&&o.renderOrder===20&&o.castShadow));
 assert.equal(leaf.transparent,false);assert.equal(leaf.depthWrite,true);
 assert.equal(leaf.stencilFunc,THREE.NotEqualStencilFunc);assert.equal(leaf.stencilWriteMask,0);
 assert.equal(leaf.stencilZPass,THREE.KeepStencilOp);
 const local=assets.createSurvivor(THREE,player,true),remote=assets.createSurvivor(THREE,player,false),enemy=assets.createEnemy(THREE,{type:'stalker'});
 let localMeshes=0;
 local.group.traverse(o=>{
  if(o.isGroup)assert.equal(o.renderOrder,0,'nested group ordering must not override mesh order');
  if(!o.isMesh)return;localMeshes++;
  assert.equal(o.renderOrder,10);assert.equal(o.material.stencilWrite,true);
  assert.equal(o.material.stencilFunc,THREE.AlwaysStencilFunc);assert.equal(o.material.stencilZPass,THREE.ReplaceStencilOp);
  assert.equal(o.material.stencilZFail,THREE.KeepStencilOp);assert.equal(o.material.stencilWriteMask,1);
 });
 assert(localMeshes>20);
 for(const actor of [remote,enemy])actor.group.traverse(o=>{if(o.isMesh)solids.push(o);});
 assert(solids.every(o=>o.renderOrder<10&&!o.material.stencilWrite),'world and other actors must not mark local stencil');
 environment.setQuality({software:true});assert(leaves.every(o=>o.material===leaf));
 environment.update(0,1/60,state,player,camera);assert.equal(environment.canopy.active,true);assert.equal(leaf.stencilWrite,true);
 environment.canopy.enabled=false;environment.update(0,1/60,state,player,camera);assert.equal(leaf.stencilWrite,false);
 environment.canopy.enabled=true;environment.update(0,1/60,state,player,null);assert.equal(leaf.stencilWrite,false);
 environment.update(0,1/60,state,{...player,extracted:true},camera);assert.equal(leaf.stencilWrite,false);
 local.dispose();remote.dispose();enemy.dispose();environment.dispose();
});

test('pine boughs have closed volume, open lower trunks and matching LOD extents within budget', () => {
 for(const seed of [73013,42,912345]){
  const high=assets.buildTreePrototype(seed,0),low=assets.buildTreePrototype(seed,0,true);
  assert(high.foliage.attributes.position.count/3<=496,'two packets reduce the previous 576-triangle pine foliage budget');
  assert(low.foliage.attributes.position.count/3<=300,'do not exceed the previous mobile leaf budget');
  high.foliage.computeBoundingBox();low.foliage.computeBoundingBox();
  assert(high.foliage.boundingBox.min.y>3.0,'raised live crown leaves a readable lower trunk and more ground sightlines');
  assert(high.foliage.boundingBox.min.distanceTo(low.foliage.boundingBox.min)<1e-5);
  assert(high.foliage.boundingBox.max.distanceTo(low.foliage.boundingBox.max)<1e-5);
  for(const p of [high,low]){
   const position=p.foliage.attributes.position;
   const edges=new Map(),vertices=new Map(),parents=[],triangles=[];
   const key=v=>v.toArray().map(x=>x.toFixed(6)).join(',');
   const vertexId=v=>{const k=key(v);if(!vertices.has(k)){const id=vertices.size;vertices.set(k,id);parents.push(id);}return vertices.get(k);};
   const root=id=>{while(parents[id]!==id){parents[id]=parents[parents[id]];id=parents[id];}return id;};
   for(let k=0;k<position.count;k+=3){
    const v=[0,1,2].map(i=>new THREE.Vector3().fromBufferAttribute(position,k+i));
    assert(v[1].clone().sub(v[0]).cross(v[2].clone().sub(v[0])).lengthSq()>1e-12,'nondegenerate triangle');
    const ids=v.map(vertexId);for(let i=1;i<3;i++)parents[root(ids[i])]=root(ids[0]);triangles.push({v,ids});
    for(let i=0;i<3;i++){
     const e=[key(v[i]),key(v[(i+1)%3])].sort().join('|');edges.set(e,(edges.get(e)||0)+1);
    }
   }
   assert([...edges.values()].every(n=>n===2),'each geometric edge has two incident faces');
   const solids=new Map();for(const t of triangles){const id=root(t.ids[0]);if(!solids.has(id))solids.set(id,[]);solids.get(id).push(t.v);}
   assert.equal(solids.size,p===high?42:36,'two separate closed needle packets per retained bough, including leader');
   assert([...solids.values()].every(faces=>faces.length===8||faces.length===12),'bounded packet tessellation');
   // Evaluate actual connected solids instead of relying on a fixed triangle
   // recipe. Volume/(surface area × diameter) rejects thin knife-like fans.
   for(const faces of solids.values()){
    const origin=faces[0][0],points=faces.flat(),box=new THREE.Box3().setFromPoints(points);
    let signedVolume=0,surfaceArea=0,diameter=0;
    for(const [a,b,c]of faces){
     signedVolume+=a.clone().sub(origin).dot(b.clone().sub(origin).cross(c.clone().sub(origin)))/6;
     surfaceArea+=b.clone().sub(a).cross(c.clone().sub(a)).length()/2;
    }
    for(const a of points)for(const b of points)diameter=Math.max(diameter,a.distanceTo(b));
    assert(signedVolume>1e-6,'outward closed faces enclose positive volume');
    const compactness=signedVolume/(surfaceArea*diameter);
    assert(compactness>.025,`each bough has mass rather than a thin leaf cross section: seed=${seed}, tier=${p===high?'high':'low'}, compactness=${compactness}, center=${box.getCenter(new THREE.Vector3()).toArray()}`);
    assert(box.getSize(new THREE.Vector3()).toArray().every(n=>n>0),'real three-dimensional extent');
   }
   p.bark.dispose();p.foliage.dispose();
  }
 }
});

test('seeded forest floor has bounded discrete ramps and local tree litter without erasing roads', async () => {
 const {createHash}=await import('node:crypto');
 const digest=d=>createHash('sha256').update(d).digest('hex');
 const expected={73013:'64df89a568fec3805f47a6381e1e553cbf69ff53968d3723a8b4ac442763ed84',42:'5c2b8eb3a1865c420b588ac912be9c0839a6d05c3fb69f7227433ddd9f55bb96',912345:'ac710f4c46ca53b38658cb1b4a945c29e3c8acf47923092306292d176f0c6a9b'};
 for(const seed of [73013,42,912345]){
  const w=simulation.createWorld(seed),a=assets.terrainPalette(w),b=assets.terrainPalette(w);
  assert.equal(a.image.data.length,512*512*4);assert.equal(a.colorSpace,THREE.SRGBColorSpace);
  assert.equal(a.magFilter,THREE.NearestFilter);assert.equal(a.minFilter,THREE.NearestFilter);
  assert.equal(digest(a.image.data),expected[seed]);assert.equal(digest(b.image.data),expected[seed]);
  const colors=new Set();for(let i=0;i<a.image.data.length;i+=4){assert.equal(a.image.data[i+3],255);colors.add(a.image.data.slice(i,i+3).join(','));}
  assert.equal(colors.size,20);a.dispose();b.dispose();
 }
 const w={seed:42,width:512,height:512,trees:[],paths:[{width:30,points:[[0,256],[512,256]]}]};
 const a=assets.terrainPalette(w),b=assets.terrainPalette({...w,trees:[{x:100,y:100,variant:0},{x:256,y:256,variant:0}]});
 const pixel=(t,x,y)=>Array.from(t.image.data.slice(((511-y)*512+x)*4,((511-y)*512+x)*4+4));
 assert.deepEqual(pixel(a,256,256),pixel(b,256,256),'road wins over tree apron');
 assert.notDeepEqual(pixel(a,100,100),pixel(b,100,100),'actual tree changes local floor');
 assert.deepEqual(pixel(a,480,480),pixel(b,480,480),'distant texel unchanged');
 const c=pixel(b,100,100);assert(c[0]>c[1]&&c[1]>c[2],'warm dry needles');a.dispose();b.dispose();
});


test('directional needle atlas is deterministic, opaque and nearest-sampled', () => {
 const a=assets.needleTexture(),b=assets.needleTexture();
 assert.equal(a.image.width,32);assert.equal(a.image.height,32);
 assert.equal(a.colorSpace,THREE.SRGBColorSpace);
 assert.equal(a.minFilter,THREE.NearestFilter);assert.equal(a.magFilter,THREE.NearestFilter);
 assert.deepEqual(a.image.data,b.image.data);
 const colors=new Set();
 for(let i=0;i<a.image.data.length;i+=4){
  assert.equal(a.image.data[i+3],255);colors.add(a.image.data.slice(i,i+3).join(','));
 }
 assert.equal(colors.size,5,'five discrete recess/body/tip colors');
 a.dispose();b.dispose();
});


test('two-scale ground atlas preserves macro classes and adds bounded connected pixel detail', () => {
 const w=simulation.createWorld(73013),base=assets.terrainPalette(w),fine=assets.terrainPalette(w,{detail:true}),repeat=assets.terrainPalette(w,{detail:true});
 assert.equal(fine.image.width,1024);assert.equal(fine.image.height,1024);
 assert.equal(fine.minFilter,THREE.NearestFilter);assert.equal(fine.magFilter,THREE.NearestFilter);
 assert.equal(fine.colorSpace,THREE.SRGBColorSpace);assert.deepEqual(fine.image.data,repeat.image.data);
 const a=base.image.data,b=fine.image.data;
 const colors=new Set(),key=(data,i)=>data.slice(i,i+4).join(',');
 for(let i=0;i<a.length;i+=4)colors.add(key(a,i));
 let changed=0;
 for(let y=0;y<512;y++)for(let x=0;x<512;x++){
  const k=key(a,(y*512+x)*4);let same=0;
  for(let dy=0;dy<2;dy++)for(let dx=0;dx<2;dx++){
   const i=((y*2+dy)*1024+x*2+dx)*4,q=key(b,i);
   assert.equal(b[i+3],255);assert(colors.has(q),'only the authored finite terrain palette');
   if(q===k)same++;else changed++;
  }
  assert(same>=2,'each microtile retains at least half of its original macro color');
 }
 assert(changed>b.length/4*.05&&changed<b.length/4*.35,'visible detail without pervasive speckle');
 base.dispose();fine.dispose();repeat.dispose();
});


test('irregular micro-stamps do not reproduce a mandatory checkerboard parity', () => {
 for(const seed of [73013,42,912345])for(let set=0;set<5;set++){
  const counts=[0,0,0,0],masks=new Set();let marked=0;
  for(let y=0;y<64;y++)for(let x=0;x<64;x++){
   const m=assets.terrainDetailMask(x,y,seed,set);masks.add(m);
   assert.equal(m,assets.terrainDetailMask(x,y,seed,set));
   let n=0;for(let i=0;i<4;i++)if(m&(1<<i)){counts[i]++;n++;marked++;}
   assert(n<=2);
  }
  assert(masks.size>=8 && marked>64*64*4*.06 && marked<64*64*4*.35);
  assert(Math.max(...counts)/Math.min(...counts)<1.6,'no dominant globally repeated subpixel corner');
 }
});

test('deadfall is deterministic small real geometry, anchored across both terrain LODs, outside paths', () => {
 const w=simulation.createWorld(73013),items=assets.forestDebrisPlacements(w);
 assert.deepEqual(items,assets.forestDebrisPlacements(w));
 assert(items.length>=20&&items.length<=180);
 const e=assets.buildWorld(THREE,w),mesh=e.group.getObjectByName('forest-deadfall');
 assert(mesh?.isInstancedMesh&&!mesh.castShadow&&mesh.receiveShadow);
 assert.equal(mesh.count,items.length);
 assert(mesh.geometry.attributes.position.count/3<=60);
 for(const low of [false,true]){
  e.setQuality({software:low});e.group.updateMatrixWorld(true);
  const ray=new THREE.Raycaster(),matrix=new THREE.Matrix4(),down=new THREE.Vector3(0,-1,0);
  for(let i=0;i<items.length;i+=5){
   const t=items[i];mesh.getMatrixAt(i,matrix);
   for(const side of [-.5,0,.5]){
    const p=new THREE.Vector3(side,0,0).applyMatrix4(matrix);
    ray.set(new THREE.Vector3(p.x,30,p.z),down);
    const hit=ray.intersectObjects(e.terrain.children,false)[0];
    assert(hit&&Math.abs(p.y-hit.point.y)<.13,'no large floating or buried branch at either LOD');
    const x=p.x/assets.SCALE+w.width/2,y=p.z/assets.SCALE+w.height/2;
    assert(Math.abs(hit.point.y-assets.renderedTerrainHeight(w,x,y,low?6:12))<1e-4,'analytic triangle interpolation matches actual raycast');
    assert(simulation.terrainSample(w,x,y).pathMask<.6,'clear trail centre');
   }
  }
 }
 assert.equal(mesh.count,items.length);
 assert(!w.obstacles.some(o=>o.id==='forest-deadfall'));
 e.dispose();
});
