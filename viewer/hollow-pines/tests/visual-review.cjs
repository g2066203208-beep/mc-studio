/* Real Chromium captures from the shipped game renderer. This is an art-review
 * fixture, not evidence of a completed survival run or hardware performance. */
const fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {chromium}=require('playwright-core');
const URL=process.env.HOLLOW_PINES_URL||'http://127.0.0.1:8772/hollow-pines/';
const OUT=process.env.HOLLOW_PINES_QA||'hollow-pines-qa';
fs.mkdirSync(path.join(OUT,'motion'),{recursive:true});
const report={scope:'Actual WebGL captures, controlled art-review state. Not a campaign or subjective art pass.',source:process.env.GITHUB_SHA,environment:'GitHub Actions Chromium SwiftShader',captures:[],motion:[],errors:[]};
const launch={headless:true,args:['--no-sandbox','--disable-dev-shm-usage','--use-gl=angle','--use-angle=swiftshader','--enable-unsafe-swiftshader','--disable-background-timer-throttling']};
if(process.env.CHROME_BIN)launch.executablePath=process.env.CHROME_BIN;
(async()=>{
 const browser=await chromium.launch(launch);
 try{
  const context=await browser.newContext({viewport:{width:1440,height:900},deviceScaleFactor:1});
  let page=await context.newPage();page.on('pageerror',e=>report.errors.push(e.message));page.on('console',m=>{if(m.type()==='error'&&/shader error|validate_status|gl_invalid/i.test(m.text()))report.errors.push(m.text());});
  await page.goto(URL+'?solo=1&seed=73013',{waitUntil:'networkidle'});
  await page.waitForFunction(()=>window.__game?.renderer?.stats?.pipeline==='pixel-lightness-depth-v1',null,{timeout:60000});
  await page.evaluate(()=>{const g=window.__game;g.pause();g.state.time=0;g.renderer.setQuality('balanced');});
  await page.waitForFunction(()=>{const r=window.__game.renderer;return r.stats.tier==='balanced'&&r.environment.cabins.every(c=>c.fade<.01);},null,{timeout:60000});
  const settle=()=>page.evaluate(async()=>{for(let i=0;i<3;i++)await new Promise(requestAnimationFrame);});
  await settle();
  async function capture(file){
   const frame=await page.evaluate(()=>{const g=window.__game,c=g.renderer.camera3D;return{png:g.capture(),state:{time:g.state.time,seed:g.world.seed,player:g.state.players[g.playerId],cycle:g.state.cycle},renderer:{...g.renderer.stats},view:{...g.renderer.view},camera:c.position.toArray(),cameraProjection:{vertical:c.fov,horizontal:2*Math.atan(Math.tan(c.fov*Math.PI/360)*c.aspect)*180/Math.PI},pose:g.renderer.actors.get(g.playerId)?.group.userData.pose,kinematics:g.renderer.actors.get(g.playerId)?.group.userData.motion};});
   const bytes=Buffer.from(frame.png.split(',')[1],'base64');assert(bytes.length>10000,'Actual rendered image must be nonempty');
   fs.writeFileSync(path.join(OUT,file),bytes);delete frame.png;report.captures.push({file,...frame});return frame;
  }
  for(const hour of [15,23]){
   await page.evaluate(hour=>{const g=window.__game;g.state.time=0;g.state.cycle={...g.state.cycle,startHour:hour};},hour);
   await page.waitForFunction(hour=>hour===15?window.__game.renderer.stats.environment.daylight>.99:window.__game.renderer.stats.environment.daylight<.04,hour,{timeout:60000});
   await settle();await capture(hour===15?'pixel-day.png':'pixel-night.png');
  }
  // Isolate shadow artefacts at the same frozen daylight position.
  await page.evaluate(()=>{const g=window.__game;g.state.cycle.startHour=15;});
  await page.waitForFunction(()=>window.__game.renderer.stats.environment.daylight>.99,null,{timeout:60000});
  await page.evaluate(()=>{const r=window.__game.renderer;r.gpu.shadowMap.enabled=false;r.scene.traverse(o=>{if(o.isMesh){const ms=Array.isArray(o.material)?o.material:[o.material];for(const m of ms)m.needsUpdate=true;}});});
  await settle();await capture('pixel-day-shadow-diagnostic.png');
  await page.evaluate(()=>{const r=window.__game.renderer;r.gpu.shadowMap.enabled=true;r.gpu.shadowMap.needsUpdate=true;r.view.targetDistance=13;r.view.targetPitch=.82;});
  await page.waitForFunction(()=>Math.abs(window.__game.renderer.view.distance-13)<.03,null,{timeout:20000});
  await settle();await capture('survivor-closeup.png');
  // Find a clear straight path for a controlled motion review. Teleport only
  // places this labelled art fixture; motion itself uses normal game controls.
  const placement=await page.evaluate(async()=>{
   const Sim=await import('./shared.js'),g=window.__game,b=g.renderer.cameraBasis.right;
   const cabin=g.world.buildings[0];
   // The previous collision-free outdoor path ran behind canopies. Keep this
   // animation fixture in the actual cutaway cabin, with a clear full body.
   for(const ox of [0,-20,20])for(const oy of [0,-15,15]){
    const x=g.world.spawn.x-b.x*95+ox,y=g.world.spawn.y-b.y*95+oy;
    let clear=true;for(let d=0;d<=210;d+=10){const xx=x+b.x*d,yy=y+b.y*d;
     if(xx<cabin.x+24||xx>cabin.x+cabin.w-24||yy<cabin.y+24||yy>cabin.y+cabin.h-24||Sim.collides(g.world,xx,yy,14,g.state.door)){clear=false;break;}}
    if(clear&&g.teleport(x,y))return{x,y,walkDirection:b,length:210,scope:'Unoccluded indoor animation review fixture'};
   }throw new Error('No collision-free indoor motion review corridor');
  });
  report.motionPlacement=placement;await settle();
  await page.waitForFunction(()=>{const g=window.__game,p=g.state.players[g.playerId],r=g.renderer;return Math.hypot(r.camera.x-p.x-Math.cos(p.angle||0)*14,r.camera.y-p.y-Math.sin(p.angle||0)*14)<.3&&r.focus.distanceTo(r.desiredFocus)<.02;},null,{timeout:30000});
  await page.evaluate(()=>window.__game.resume());
  // Sample every actual rendered frame in-page. Repeated protocol round trips
  // skipped most axe phases in the first run and walking hit a wall; do not use
  // that old sequence as an animation pass. No pose/cooldown is directly set.
  async function motion(action,count){
   const frames=await page.evaluate(async({action,count})=>{
    const frames=[],g=window.__game;let previous=-1;
    const began=g.state.time,duration=action==='walk'?1.2:1.4;
    for(let attempts=0;(frames.length<count||g.state.time-began<duration)&&attempts<count*40;attempts++){
     await new Promise(requestAnimationFrame);
     if(g.state.time===previous)continue;previous=g.state.time;
     const p=g.state.players[g.playerId];
     frames.push({png:g.capture(),time:g.state.time,action,player:{...p},pose:g.renderer.actors.get(g.playerId)?.group.userData.pose,kinematics:g.renderer.actors.get(g.playerId)?.group.userData.motion,renderer:{...g.renderer.stats},wallTime:performance.now()});
    }return frames;
   },{action,count});
   assert(frames.length>=count,'Capture actual distinct rendered simulation states');
   for(let i=0;i<frames.length;i++){
    const frame=frames[i],file='motion/'+action+'-'+String(i).padStart(2,'0')+'.png';
    fs.writeFileSync(path.join(OUT,file),Buffer.from(frame.png.split(',')[1],'base64'));delete frame.png;report.motion.push({file,...frame});
   }return frames;
  }
  await page.keyboard.down('KeyD');const walk=await motion('walk',6);await page.keyboard.up('KeyD');
  assert(Math.hypot(walk.at(-1).player.x-walk[0].player.x,walk.at(-1).player.y-walk[0].player.y)>25,'Motion review must actually walk, not push into one wall');
  const axePlacement=await page.evaluate(()=>{const g=window.__game;g.pause();if(!g.teleport(g.world.spawn.x,g.world.spawn.y))throw new Error('Cabin axe fixture not walkable');return{x:g.world.spawn.x,y:g.world.spawn.y,scope:'Same real renderer, separate clear-view axe fixture'};});
  report.axePlacement=axePlacement;await settle();
  await page.waitForFunction(()=>{const g=window.__game,p=g.state.players[g.playerId],r=g.renderer;return Math.hypot(r.camera.x-p.x-Math.cos(p.angle||0)*14,r.camera.y-p.y-Math.sin(p.angle||0)*14)<.3&&r.environment.cabins.every(c=>c.fade<.01);},null,{timeout:30000});
  await page.evaluate(()=>window.__game.resume());
  await page.keyboard.press('Digit2');
  await page.waitForFunction(()=>window.__game.state.players[window.__game.playerId].weapon==='axe',null,{timeout:15000});
  await page.keyboard.down('Space');const axe=await motion('axe',16);await page.keyboard.up('Space');
  assert(walk.every(f=>f.pose?.solver==='analytic-two-bone-arms-and-legs'),'Actual rig pose must be recorded');
  assert(axe.some(f=>f.pose?.action==='axe-strike'),'Actual axe animation must be observed');
  report.motionCoverage={walkDistance:Math.hypot(walk.at(-1).player.x-walk[0].player.x,walk.at(-1).player.y-walk[0].player.y),axeCooldownRange:[Math.min(...axe.map(f=>f.player.cooldown)),Math.max(...axe.map(f=>f.player.cooldown))],poses:[...new Set(axe.map(f=>f.pose?.action))],scope:'Actual render frames; timing retained per frame, no smooth-FPS claim.'};
  assert(axe.some(f=>f.player.cooldown>.35)&&axe.some(f=>f.player.cooldown<.25),'Capture early and late real axe phases');
  // Real WebGL diagnostic using the production pixel pipeline and actual
  // stencil materials. Flat planes are labelled diagnostic geometry, not art.
  // It proves a foreground leaf hides a nearer hostile/trunk, even with the
  // local player behind it, and that stencil is cleared between frames.
  report.stencilDiagnostic=await page.evaluate(async()=>{
   const THREE=await import('three'),{PixelPipeline}=await import('./pixel-pipeline.js');
   const g=window.__game,r=g.renderer,scene=new THREE.Scene(),cam=new THREE.PerspectiveCamera(38,1,.15,140);
   scene.background=new THREE.Color(0x101010);scene.add(new THREE.AmbientLight(0xffffff,2));
   let leaf,local;r.environment.group.traverse(o=>{if(o.isMesh&&o.material.userData.canopyLeaf)leaf=o.material;});
   g.renderer.actors.get(g.playerId).group.traverse(o=>{if(o.isMesh&&o.material.stencilWrite)local=o.material;});
   if(!leaf||!local)throw Error('Missing runtime stencil materials');
   const actorMat=local.clone();actorMat.map=null;actorMat.color.setHex(0xeeb94d);
   const hostileMat=new THREE.MeshBasicMaterial({color:0xff00ff}),trunkMat=new THREE.MeshBasicMaterial({color:0x432618});
   const geometry=new THREE.PlaneGeometry(2,2);
   function plane(mat,z,order){const m=new THREE.Mesh(geometry,mat);m.position.z=z;m.renderOrder=order;scene.add(m);return m;}
   const leaves=plane(leaf,-3,20),actor=plane(actorMat,-5,10),hostile=plane(hostileMat,-4,0),trunk=plane(trunkMat,-4,0);
   const pp=new PixelPipeline(r.gpu,scene,cam);pp.setSize(96,96);pp.uniforms.pixelStyle.value=0;pp.uniforms.vignette.value=0;
   const oldLeaf=leaf.stencilWrite,oldShadow=r.gpu.shadowMap.needsUpdate,oldAuto=r.gpu.shadowMap.autoUpdate;
   const sample=document.createElement('canvas');sample.width=sample.height=1;const ctx=sample.getContext('2d',{willReadFrequently:true});
   const draw=(enabled,h=false,t=false,a=true,l=true,hostileZ=-4)=>{
    leaf.stencilWrite=enabled;hostile.visible=h;hostile.position.z=hostileZ;trunk.visible=t;actor.visible=a;leaves.visible=l;
    pp.render();ctx.drawImage(r.canvas,Math.floor(r.canvas.width/2),Math.floor(r.canvas.height/2),1,1,0,0,1,1);
    return Array.from(ctx.getImageData(0,0,1,1).data.slice(0,3));
   };
   const same=(a,b)=>a.every((v,i)=>v===b[i]);
   try{
    r.gpu.shadowMap.autoUpdate=false;r.gpu.shadowMap.needsUpdate=false;
    const actorOnly=draw(false,false,false,true,false),leafOnly=draw(false,false,false,false,true);
    const enemyOnly=draw(false,true,false,false,false),trunkOnly=draw(false,false,true,false,false);
    const masked=draw(true),unmasked=draw(false);
    const nearerEnemy=draw(true,true),nearerTrunk=draw(true,false,true),farEnemy=draw(true,true,false,true,true,-6);
    const afterActorLeaves=draw(true,false,false,false,true);
    const visibleEnemy=draw(true,true,false,true,false);
    const result={actorOnly,leafOnly,enemyOnly,trunkOnly,masked,unmasked,nearerEnemy,nearerTrunk,farEnemy,afterActorLeaves,visibleEnemy,
     pass:!same(actorOnly,leafOnly)&&!same(enemyOnly,leafOnly)&&same(masked,actorOnly)&&same(unmasked,leafOnly)&&same(nearerEnemy,leafOnly)&&same(nearerTrunk,leafOnly)&&same(farEnemy,actorOnly)&&same(afterActorLeaves,leafOnly)&&same(visibleEnemy,enemyOnly),
     scope:'Actual WebGL production materials/order and packed depth-stencil target; flat blocker geometry, center pixel, not game art or performance'};
    return result;
   }finally{leaf.stencilWrite=oldLeaf;r.gpu.shadowMap.needsUpdate=oldShadow;r.gpu.shadowMap.autoUpdate=oldAuto;pp.dispose();geometry.dispose();actorMat.dispose();hostileMat.dispose();trunkMat.dispose();r.pipeline.render();}
  });
  assert(report.stencilDiagnostic.pass,'Actual WebGL stencil: reveal only player pixels, preserve occluding hostile/trunk, clear between frames');
  // Compare real outdoor foliage with the new camera-only mask disabled/enabled.
  await page.evaluate(()=>window.__game.pause());
  const outdoor=await page.evaluate(async()=>{
   const Sim=await import('./shared.js'),THREE=await import('three'),g=window.__game,r=g.renderer,v=r.view;
   const leaves=[];r.environment.group.traverse(o=>{if(o.isInstancedMesh&&o.material.userData.canopyLeaf)leaves.push(o);});
   const dirX=Math.sin(v.yaw),dirZ=Math.cos(v.yaw),distance=v.distance,horizontal=Math.cos(v.pitch)*distance;
   const ray=new THREE.Raycaster();r.scene.updateMatrixWorld(true);
   for(const t of g.world.trees){
    if(t.variant===4)continue;
    for(const d of [75,100,125]){
     const x=t.x-dirX*d,y=t.y-dirZ*d;
     if(x<50||y<50||x>g.world.width-50||y>g.world.height-50||Sim.collides(g.world,x,y,14,g.state.door)||g.world.buildings.some(b=>x>b.x-80&&x<b.x+b.w+80&&y>b.y-80&&y<b.y+b.h+80))continue;
     const p=new THREE.Vector3((x-g.world.width/2)*.04,Sim.terrainHeight(g.world,x,y)+.98,(y-g.world.height/2)*.04);
     const origin=p.clone().add(new THREE.Vector3(dirX*horizontal,Math.sin(v.pitch)*distance-.58,dirZ*horizontal));
     ray.set(origin,p.clone().sub(origin).normalize());ray.far=origin.distanceTo(p)-.3;
     const hit=ray.intersectObjects(leaves,false)[0];
     if(hit&&g.teleport(x,y)){g.state.cycle.startHour=15;g.state.time=0;r.environment.canopy.enabled=false;return{x,y,tree:{x:t.x,y:t.y},hitDistance:hit.distance,scope:'Outdoor ray-intersecting real foliage fixture; no collision or model override'};}
    }
   }
   return null;
  });
  report.outdoorPlacement=outdoor;
  if(outdoor){
   await page.waitForFunction(()=>{const g=window.__game,p=g.state.players[g.playerId],r=g.renderer;return Math.hypot(r.camera.x-p.x-Math.cos(p.angle||0)*14,r.camera.y-p.y-Math.sin(p.angle||0)*14)<.3&&r.focus.distanceTo(r.desiredFocus)<.02;},null,{timeout:30000});
   async function frameTimes(){return page.evaluate(async()=>{const times=[];let prev=await new Promise(requestAnimationFrame);for(let i=0;i<12;i++){const t=await new Promise(requestAnimationFrame);times.push(t-prev);prev=t;}return times;});}
   await settle();await capture('outdoor-canopy-before.png');const before=await frameTimes();
   await page.evaluate(()=>window.__game.renderer.environment.canopy.enabled=true);
   await settle();await capture('outdoor-canopy-after.png');const after=await frameTimes();
   report.canopyFrameTimes={before,after,scope:'Same fixture/quality/resolution, 12 actual RAF intervals each; SwiftShader only; not a hardware performance gate'};
   assert(await page.evaluate(()=>window.__game.renderer.environment.canopy.active===true),'Local stencil enabled');
   // Place an existing real enemy model at controlled offsets along the
   // camera/player sightline. Freeze the actual scene between renders. An
   // unlit magenta ID material is used ONLY for a diagnostic count; normal
   // screenshots below retain the game's original materials and lighting.
   const negative=await page.evaluate(async()=>{
    const THREE=await import('three'),g=window.__game,r=g.renderer,actor=r.actors.get(g.playerId)?.group,enemy=[...r.enemies.values()][0]?.group;
    if(!actor||!enemy)return {status:'INCONCLUSIVE',reason:'No real actor or resident enemy group'};
    const leaves=[];r.environment.group.traverse(o=>{if(o.isMesh&&o.material.userData.canopyLeaf)leaves.push(o);});
    const leaf=leaves[0]?.material;if(!leaf)return {status:'INCONCLUSIVE',reason:'No leaf material'};
    const old={position:enemy.position.clone(),visible:enemy.visible,leaf:leaf.stencilWrite,shadow:r.gpu.shadowMap.needsUpdate,auto:r.gpu.shadowMap.autoUpdate,
      pixel:r.pipeline.uniforms.pixelStyle.value,vignette:r.pipeline.uniforms.vignette.value,hurt:r.pipeline.uniforms.hurt.value};
    const original=new Map();enemy.traverse(o=>{if(o.isMesh)original.set(o,o.material);});
    const id=new THREE.MeshBasicMaterial({color:new THREE.Color(.65,0,.65),fog:false,toneMapped:false});
    const canvas=document.createElement('canvas');canvas.width=r.canvas.width;canvas.height=r.canvas.height;
    const ctx=canvas.getContext('2d',{willReadFrequently:true});
    const cameraDirection=r.camera3D.position.clone().sub(actor.position);cameraDirection.y=0;cameraDirection.normalize();
    const right=new THREE.Vector3(cameraDirection.z,0,-cameraDirection.x),results=[],leafVisibility=leaves.map(o=>o.visible);
    function pixels(mask,hideLeaves=false){
     leaf.stencilWrite=mask;leaves.forEach((o,i)=>o.visible=!hideLeaves&&leafVisibility[i]);
     r.pipeline.render();ctx.drawImage(r.canvas,0,0);const data=ctx.getImageData(0,0,canvas.width,canvas.height).data;
     const set=new Set();for(let i=0;i<data.length;i+=4)if(data[i]>145&&data[i+1]<85&&data[i+2]>145&&Math.abs(data[i]-data[i+2])<12)set.add(i/4);return set;
    }
    try{
     r.gpu.shadowMap.needsUpdate=false;r.gpu.shadowMap.autoUpdate=false;
     r.pipeline.uniforms.pixelStyle.value=0;r.pipeline.uniforms.vignette.value=0;r.pipeline.uniforms.hurt.value=0;
     enemy.visible=true;for(const o of original.keys())o.material=id;
     for(const [forward,side] of [[.6,0],[.8,.5],[1.4,-.4],[-.7,.55]]){
      enemy.position.copy(actor.position).addScaledVector(cameraDirection,forward).addScaledVector(right,side);
      enemy.updateMatrixWorld(true);
      const clear=pixels(false,true),off=pixels(false),on=pixels(true);
      results.push({forward,side,uncovered:clear.size,off:off.size,on:on.size,newEnemyPixels:[...on].filter(i=>!off.has(i)).length,occludedByLeaves:[...clear].filter(i=>!off.has(i)).length});
     }
     const covered=results.some(v=>v.occludedByLeaves>10),leak=results.some(v=>v.newEnemyPixels>0);
     return {status:leak?'FAIL':covered?'PASS':'INCONCLUSIVE',results,scope:'Actual resident enemy geometry in frozen outdoor world, diagnostic ID pixels; no gameplay teleport or visual acceptance claim'};
    }finally{
     for(const [o,m]of original)o.material=m;id.dispose();enemy.position.copy(old.position);enemy.visible=old.visible;enemy.updateMatrixWorld(true);
     leaves.forEach((o,i)=>o.visible=leafVisibility[i]);leaf.stencilWrite=old.leaf;r.pipeline.uniforms.pixelStyle.value=old.pixel;r.pipeline.uniforms.vignette.value=old.vignette;r.pipeline.uniforms.hurt.value=old.hurt;r.gpu.shadowMap.needsUpdate=old.shadow;r.gpu.shadowMap.autoUpdate=old.auto;r.pipeline.render();
    }
   });
   report.outdoorEnemyOcclusion=negative;
   assert.equal(negative.status,'PASS','Player cutaway needs a genuinely occluded hostile negative case with no new hostile ID pixels');
   // Real night and phone-sized viewport comparisons at the same world point.
   // This is viewport emulation; dedicated native touch tests remain separate.
   async function pair(prefix){
    await page.evaluate(()=>window.__game.renderer.environment.canopy.enabled=false);await settle();
    const off=await capture(prefix+'-off.png');
    
    await page.evaluate(()=>window.__game.renderer.environment.canopy.enabled=true);await settle();
    const on=await capture(prefix+'-on.png');
    
    assert.equal(on.state.seed,off.state.seed);assert.equal(on.state.time,off.state.time);
    assert.equal(on.renderer.tier,off.renderer.tier);assert.deepEqual(on.renderer.resolution,off.renderer.resolution);
    assert(Math.hypot(...on.camera.map((n,i)=>n-off.camera[i]))<.05,'Camera must settle for the before/after pair');
    assert(Math.abs(on.renderer.environment.daylight-off.renderer.environment.daylight)<.015,'Lighting must settle for the before/after pair');
   }
   await page.evaluate(()=>{window.__game.state.cycle.startHour=23;});
   await page.waitForFunction(()=>window.__game.renderer.stats.environment.daylight<.04,null,{timeout:60000});
   await pair('outdoor-night');
   // Dedicated coarse-pointer contexts: resizing a desktop context is NOT a phone.
    // Freeze only the canvas pairs via the real pause API; take HUD screenshots
    // during actual resumed play, with the pause overlay absent.
    const desktop=page,fixture=await desktop.evaluate(()=>{const g=window.__game;return{angle:g.state.players[g.playerId].angle,view:{...g.renderer.view}};});
    report.phoneCanopy=[];
    for(const [width,height,orientation] of [[844,390,'landscape'],[390,844,'portrait']]){
     const mobile=await browser.newContext({viewport:{width,height},deviceScaleFactor:1,isMobile:true,hasTouch:true});
     try{
      page=await mobile.newPage();page.on('pageerror',e=>report.errors.push(e.message));page.on('console',m=>{if(m.type()==='error'&&/shader error|validate_status|gl_invalid/i.test(m.text()))report.errors.push(m.text());});
      await page.goto(URL+'?solo=1&seed=73013',{waitUntil:'networkidle'});
      await page.waitForFunction(()=>window.__game?.mode==='solo'&&window.__game.renderer.stats?.pipeline==='pixel-lightness-depth-v1',null,{timeout:60000});
      await page.evaluate(({outdoor,fixture})=>{
       const g=window.__game;g.pause();g.state.cycle.startHour=15;g.state.time=0;
       if(!g.teleport(outdoor.x,outdoor.y))throw Error('Phone outdoor fixture not walkable');
       g.state.players[g.playerId].angle=fixture.angle;
       Object.assign(g.renderer.view,{targetDistance:fixture.view.targetDistance,targetPitch:fixture.view.targetPitch,targetYaw:fixture.view.targetYaw});
       const select=document.getElementById('quality-select');select.value='low';if(select.value!=='low')throw Error('Missing explicit low quality menu option');select.dispatchEvent(new Event('change',{bubbles:true}));
      },{outdoor,fixture});
      await page.waitForFunction(()=>{const g=window.__game,r=g.renderer,p=g.state.players[g.playerId],v=r.view;return matchMedia('(pointer: coarse)').matches&&r.stats.environment.daylight>.99&&r.stats.quality==='low'&&r.stats.tier==='low'&&r.stats.pixel===true&&r.focus.distanceTo(r.desiredFocus)<.02&&Math.hypot(r.camera.x-p.x-Math.cos(p.angle||0)*14,r.camera.y-p.y-Math.sin(p.angle||0)*14)<.3&&Math.abs(v.distance-v.targetDistance)<.03&&Math.abs(v.pitch-v.targetPitch)<.005&&Math.abs(v.yaw-v.targetYaw)<.005;},null,{timeout:60000});
      const prefix='outdoor-'+orientation+'-low';await settle();await pair(prefix);
      const hud=[];
      for(const enabled of [false,true]){
       await page.evaluate(({enabled,outdoor})=>{const g=window.__game;g.pause();g.state.time=0;g.teleport(outdoor.x,outdoor.y);g.renderer.environment.canopy.enabled=enabled;},{enabled,outdoor});
       await settle();await page.evaluate(()=>window.__game.resume());
       await page.waitForFunction(enabled=>{const g=window.__game;return !g.inspect().paused&&g.renderer.environment.canopy.active===enabled&&matchMedia('(pointer: coarse)').matches;},enabled,{timeout:30000});
       assert(await page.locator('#touch-controls').isVisible(),'Actual touch controls must be visible in outdoor HUD capture');
       assert(!await page.locator('#pause-menu').isVisible(),'Pause overlay must not cover the outdoor HUD capture');
       const file=prefix+(enabled?'-on-ui.png':'-off-ui.png');
       await page.screenshot({path:path.join(OUT,file)});
       const status=await page.evaluate(()=>{const g=window.__game;return{paused:g.inspect().paused,time:g.state.time,coarse:matchMedia('(pointer: coarse)').matches,viewport:[innerWidth,innerHeight],tier:g.renderer.stats.tier};});
       assert(!status.paused&&status.coarse);hud.push({file,...status});
       await page.evaluate(()=>window.__game.pause());
      }
      const quality=await page.evaluate(()=>localStorage.getItem('hollow-pines-quality'));assert.equal(quality,'low','Explicit low setting persists');
      const framing=await page.evaluate(()=>{const c=window.__game.renderer.camera3D;return{vertical:c.fov,horizontal:2*Math.atan(Math.tan(c.fov*Math.PI/360)*c.aspect)*180/Math.PI};});
      assert(orientation==='portrait'?framing.horizontal>=27.99:framing.vertical===38,'Responsive field of view preserves readable portrait space and the landscape composition');
      report.phoneCanopy.push({orientation,quality,hud,framing,scope:'Real coarse-pointer Chromium contexts; measured responsive camera, exact frozen canvas pairs and separately resumed HUD captures (simulation time recorded, not frozen)'});
     }finally{await mobile.close();page=desktop;}
    }
    report.explicitLowQuality={mode:'low',scope:'Actual settings handler and storage verified in both independent coarse-pointer contexts'};
   }else {report.canopyReview='INCONCLUSIVE: no candidate center ray hit a leaf; no outdoor before/after claim';assert.fail(report.canopyReview);}
  // Reuse the exact prior 8842fad review placement and lens for a truthful
  // cross-version art comparison, even if the newly shaped foliage changes
  // which tree the automatic occlusion fixture finds first.
  await page.bringToFront();
  await page.evaluate(()=>{
   const g=window.__game;g.pause();g.state.time=0;
   if(!g.teleport(1174.2660103382802,133.91356152417626))throw Error('Fixed prior art-review point is no longer walkable');
   Object.assign(g.state.players[g.playerId],{angle:.52,weapon:'axe',cooldown:0});
   Object.assign(g.renderer.view,{targetYaw:-.52,targetPitch:.82,targetDistance:13});
   g.renderer.environment.canopy.enabled=true;g.renderer.setQuality('balanced');
  });
  await page.waitForFunction(()=>{const r=window.__game.renderer,v=r.view;return r.stats.tier==='balanced'&&r.focus.distanceTo(r.desiredFocus)<.02&&Math.abs(v.distance-13)<.03&&Math.abs(v.pitch-.82)<.005;},null,{timeout:60000});
  for(const hour of [15,23]){
   await page.evaluate(h=>{const g=window.__game;g.state.cycle.startHour=h;g.renderer.restoreState(g.state,g.playerId);},hour);
   await page.waitForFunction(h=>window.__game.renderer.stats.environment.daylight===(h===15?1:0),hour,{timeout:60000});
   await settle();await capture(hour===15?'forest-review-day.png':'forest-review-night.png');
   if(hour===15){
    await page.evaluate(()=>{window.__game.renderer.pipeline.uniforms.shadowHuePreservation.value=0;});
    await settle();await capture('forest-review-day-neutral-diagnostic.png');
    await page.evaluate(()=>{window.__game.renderer.pipeline.uniforms.shadowHuePreservation.value=1;});
   }
  }
  report.fixedForestReview={baseline:'8842fad851b9021e5d8d469b57f189dcb26fafd1',position:[1174.2660103382802,133.91356152417626],seed:73013,quality:'balanced',scope:'Actual game meshes; labelled paused day/night art fixture using the previous review placement/lens with fully settled daylight 1/0. Prior baseline night capture retained a 0.02 daylight transition. Not a completed campaign.'};
  assert.equal(report.errors.length,0,'No WebGL review page or shader errors');
  await context.close();
 }finally{fs.writeFileSync(path.join(OUT,'visual-review.json'),JSON.stringify(report,null,2));await browser.close();}
})().catch(e=>{report.failure=e.stack;fs.writeFileSync(path.join(OUT,'visual-review.json'),JSON.stringify(report,null,2));console.error(e);process.exitCode=1;});
