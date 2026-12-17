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
  async function capture(file){
   const frame=await page.evaluate(()=>{const g=window.__game;return{png:g.capture(),state:{time:g.state.time,seed:g.world.seed,player:g.state.players[g.playerId],cycle:g.state.cycle},renderer:{...g.renderer.stats},view:{...g.renderer.view},camera:g.renderer.camera3D.position.toArray()};});
   const bytes=Buffer.from(frame.png.split(',')[1],'base64');assert(bytes.length>10000,'Actual rendered image must be nonempty');
   fs.writeFileSync(path.join(OUT,file),bytes);delete frame.png;report.captures.push({file,...frame});return frame;
  }
  for(const hour of [15,23]){
   await page.evaluate(hour=>{const g=window.__game;g.state.time=0;g.state.cycle={...g.state.cycle,startHour:hour};},hour);
   await page.waitForFunction(hour=>hour===15?window.__game.renderer.stats.environment.daylight>.99:window.__game.renderer.stats.environment.daylight<.04,hour,{timeout:60000});
   await capture(hour===15?'pixel-day.png':'pixel-night.png');
  }
  // Isolate shadow artefacts at the same frozen daylight position.
  await page.evaluate(()=>{const g=window.__game;g.state.cycle.startHour=15;});
  await page.waitForFunction(()=>window.__game.renderer.stats.environment.daylight>.99,null,{timeout:60000});
  await page.evaluate(()=>{const r=window.__game.renderer;r.gpu.shadowMap.enabled=false;r.scene.traverse(o=>{if(o.isMesh){const ms=Array.isArray(o.material)?o.material:[o.material];for(const m of ms)m.needsUpdate=true;}});});
  await page.waitForTimeout(600);await capture('pixel-day-shadow-diagnostic.png');
  await page.evaluate(()=>{const r=window.__game.renderer;r.gpu.shadowMap.enabled=true;r.gpu.shadowMap.needsUpdate=true;r.view.targetDistance=13;r.view.targetPitch=.82;});
  await page.waitForFunction(()=>Math.abs(window.__game.renderer.view.distance-13)<.03,null,{timeout:20000});
  await capture('survivor-closeup.png');
  await page.evaluate(()=>window.__game.resume());
  // Inputs are real game controls. Capture actual successive simulation states.
  await page.keyboard.down('KeyS');
  for(let i=0;i<10;i++){
   const time=await page.evaluate(()=>window.__game.state.time);
   await page.waitForFunction(t=>window.__game.state.time>=t+.10,time,{timeout:15000});
   const frame=await capture('motion/walk-'+String(i).padStart(2,'0')+'.png');
   report.motion.push({file:report.captures.at(-1).file,time:frame.state.time,action:'walk',x:frame.state.player.x,y:frame.state.player.y});
  }
  await page.keyboard.up('KeyS');
  await page.locator('[data-weapon="axe"]').click();
  await page.waitForFunction(()=>window.__game.state.players[window.__game.playerId].weapon==='axe',null,{timeout:15000});
  await page.keyboard.press('Space');
  for(let i=0;i<7;i++){
   const time=await page.evaluate(()=>window.__game.state.time);
   const frame=await capture('motion/axe-'+String(i).padStart(2,'0')+'.png');
   report.motion.push({file:report.captures.at(-1).file,time:frame.state.time,action:'axe',cooldown:frame.state.player.cooldown});
   await page.waitForFunction(t=>window.__game.state.time>=t+.065,time,{timeout:15000});
  }
  assert.equal(report.errors.length,0,'No WebGL review page errors');
  await context.close();
 }finally{fs.writeFileSync(path.join(OUT,'visual-review.json'),JSON.stringify(report,null,2));await browser.close();}
})().catch(e=>{report.failure=e.stack;fs.writeFileSync(path.join(OUT,'visual-review.json'),JSON.stringify(report,null,2));console.error(e);process.exitCode=1;});
