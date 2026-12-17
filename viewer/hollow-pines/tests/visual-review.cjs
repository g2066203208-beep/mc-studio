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
  const page=await context.newPage();page.on('pageerror',e=>report.errors.push(e.message));
  await page.goto(URL+'?solo=1&seed=73013',{waitUntil:'networkidle'});
  await page.waitForFunction(()=>window.__game?.renderer?.stats?.pipeline==='pixel-lightness-depth-v1',null,{timeout:60000});
  await page.evaluate(()=>{const g=window.__game;g.pause();g.state.time=0;g.renderer.setQuality('balanced');});
  await page.waitForFunction(()=>{const r=window.__game.renderer;return r.stats.tier==='balanced'&&r.environment.cabins.every(c=>c.fade<.01);},null,{timeout:60000});
  const settle=()=>page.evaluate(async()=>{for(let i=0;i<3;i++)await new Promise(requestAnimationFrame);});
  await settle();
  async function capture(file){
   const frame=await page.evaluate(()=>{const g=window.__game;return{png:g.capture(),state:{time:g.state.time,seed:g.world.seed,player:g.state.players[g.playerId],cycle:g.state.cycle},renderer:{...g.renderer.stats},view:{...g.renderer.view},camera:g.renderer.camera3D.position.toArray(),pose:g.renderer.actors.get(g.playerId)?.group.userData.pose,kinematics:g.renderer.actors.get(g.playerId)?.group.userData.motion};});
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
  assert.equal(report.errors.length,0,'No WebGL review page errors');
  await context.close();
 }finally{fs.writeFileSync(path.join(OUT,'visual-review.json'),JSON.stringify(report,null,2));await browser.close();}
})().catch(e=>{report.failure=e.stack;fs.writeFileSync(path.join(OUT,'visual-review.json'),JSON.stringify(report,null,2));console.error(e);process.exitCode=1;});
