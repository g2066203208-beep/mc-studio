/* Real Chromium gameplay and two-context public PeerJS/WebRTC smoke test.
 * An unavailable public signalling/ICE service is INCONCLUSIVE, never a pass.
 * After a real data channel opens, synchronization regressions are fatal.
 */
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const {chromium}=require('playwright-core');
const URL=process.env.HOLLOW_PINES_URL||'http://127.0.0.1:8772/hollow-pines/';
const OUT=process.env.HOLLOW_PINES_QA||'hollow-pines-qa';
fs.mkdirSync(OUT,{recursive:true});
const errors=[],results=[];
let webRTC={status:'NOT_RUN',scope:'Two isolated Chromium contexts, public PeerJS signalling, real WebRTC data channel. Does not establish every cross-device/NAT combination.'};
const check=(name,ok,details={})=>{assert(ok,name);results.push({name,passed:true,...details});};
async function boot(page){
 page.on('pageerror',e=>errors.push(e.message));
 await page.goto(URL,{waitUntil:'networkidle',timeout:45000});
 await page.waitForFunction(()=>window.__game&&document.getElementById('loading').hidden,null,{timeout:30000});
 await page.waitForFunction(()=>window.__game.renderer?.gpu?.info?.render?.triangles>1000,null,{timeout:20000});
 await page.waitForTimeout(350);
 const canvas=await page.evaluate(()=>{const c=document.getElementById('game'),p=document.createElement('canvas');p.width=64;p.height=36;const x=p.getContext('2d');x.drawImage(c,0,0,64,36);const bytes=x.getImageData(0,0,64,36).data,colors=new Set();let lo=255,hi=0;for(let i=0;i<bytes.length;i+=4){colors.add(bytes[i]+','+bytes[i+1]+','+bytes[i+2]);const l=(bytes[i]+bytes[i+1]+bytes[i+2])/3;lo=Math.min(lo,l);hi=Math.max(hi,l);}return{width:c.width,height:c.height,colors:colors.size,range:hi-lo};});
 check('real canvas rendered',canvas.width>100&&canvas.height>100&&canvas.colors>24&&canvas.range>10,canvas);
 const scene=await page.evaluate(()=>{const r=window.__game.renderer;let meshes=0; r.scene?.traverse(o=>{if(o.isMesh)meshes++;});return{webGL:!!r.gpu?.isWebGLRenderer,perspective:!!r.camera3D?.isPerspectiveCamera,meshes,triangles:r.gpu?.info?.render?.triangles||0,terrainVertices:r.terrain?.geometry?.attributes?.position?.count||0};});
 check('actual 3D WebGL geometry and perspective camera',scene.webGL&&scene.perspective&&scene.meshes>20&&scene.triangles>1000,scene);
}
async function rtcDiagnostics(page){
 return await page.evaluate(async()=>{
  const s=window.__game?.network,connections=s?.conn?[s.conn]:Array.from(s?.connections?.values?.()||[]),data=[];
  for(const conn of connections){
   const pc=conn.peerConnection,entry={transport:conn.type,open:!!conn.open,reliable:conn.reliable,connectionState:pc?.connectionState,iceConnectionState:pc?.iceConnectionState,signalingState:pc?.signalingState,iceGatheringState:pc?.iceGatheringState};
   if(pc){try{const reports=await pc.getStats();entry.candidatePairs=[];for(const r of reports.values())if(r.type==='candidate-pair'&&(r.nominated||r.state==='succeeded')){const local=reports.get(r.localCandidateId),remote=reports.get(r.remoteCandidateId);entry.candidatePairs.push({state:r.state,nominated:r.nominated,bytesSent:r.bytesSent,bytesReceived:r.bytesReceived,currentRoundTripTime:r.currentRoundTripTime,localType:local?.candidateType,remoteType:remote?.candidateType,protocol:local?.protocol,relayProtocol:local?.relayProtocol});}}catch(e){entry.statsError=e.message;}}
   data.push(entry);
  }
  return {mode:window.__game?.mode,inspect:window.__game?.inspect?.(),role:s?.role,peerOpen:!!s?.peer?.open,peerDisconnected:!!s?.peer?.disconnected,connections:data,transportAudit:window.__hpWebRTCAudit||null,message:document.getElementById('menu-message')?.textContent,diagnostics:document.getElementById('diagnostics')?.textContent};
 }).catch(e=>({error:e.message}));
}
async function moveTo(page,target){
 await page.bringToFront();
 for(let i=0;i<32;i++){
  const p=await page.evaluate(()=>window.__game.state.players[window.__game.playerId]);
  const dx=target.x-p.x,dy=target.y-p.y,d=Math.hypot(dx,dy);
  if(d<15){await page.evaluate(()=>window.__game.input({mx:0,my:0},.5));await page.waitForTimeout(180);return;}
  await page.evaluate(v=>window.__game.input(v,.28),{mx:dx/d,my:dy/d,angle:Math.atan2(dy,dx)});
  await page.waitForTimeout(160);
 }
 throw new Error('Network player did not reach the supply through actual movement inputs');
}
async function realWebRTC(browser){
 const contexts=[],pages=[];let connected=false,stage='boot';const initialErrorCount=errors.length;
 webRTC={...webRTC,status:'IN_PROGRESS',startedAt:new Date().toISOString()};
 try{
  for(let i=0;i<2;i++){
   const context=await browser.newContext({viewport:{width:1280,height:800},deviceScaleFactor:1});contexts.push(context);const page=await context.newPage();pages.push(page);
   // Observe the native channel without replacing WebRTC or altering any messages.
   // The guest creates the real channel. Latch its open event even if app cleanup
   // subsequently clears network references after a welcome/snapshot regression.
   await page.addInitScript(()=>{
    const audit={opened:false,channels:[]};window.__hpWebRTCAudit=audit;
    const prototype=window.RTCPeerConnection?.prototype;if(!prototype)return;
    const original=prototype.createDataChannel;
    prototype.createDataChannel=function(...args){
     const channel=Reflect.apply(original,this,args),record={label:channel.label,state:channel.readyState,opened:false};audit.channels.push(record);
     const update=()=>{record.state=channel.readyState;if(channel.readyState==='open'){record.opened=true;audit.opened=true;}};
     channel.addEventListener('open',update);channel.addEventListener('close',update);channel.addEventListener('error',update);update();return channel;
    };
   });
   await boot(page);
  }
  const [host,guest]=pages;
  stage='host-controls';
  await host.bringToFront();await host.locator('#player-name').fill('CI 守夜人');await host.locator('#create-room').click();
  stage='host-signalling';
  await host.waitForFunction(()=>window.__game.mode==='online'&&window.__game.network?.code,null,{timeout:20000});
  const room=await host.evaluate(()=>({code:window.__game.network.code,playerId:window.__game.playerId}));
  stage='guest-controls';
  await guest.bringToFront();await guest.locator('#player-name').fill('CI 真实队友');await guest.locator('#room-code').fill(room.code);await guest.locator('#join-room').click();
  stage='guest-transport';
  await guest.waitForFunction(()=>window.__game.mode==='online'&&Object.keys(window.__game.state.players).length===2,null,{timeout:75000});
  stage='synchronization';
  await host.waitForFunction(()=>Object.keys(window.__game.state.players).length===2,null,{timeout:5000});
  connected=true;
  const guestId=await guest.evaluate(()=>window.__game.playerId);
  assert.notEqual(room.playerId,guestId,'Two independently joined clients must have distinct player identities');
  const transport=await rtcDiagnostics(guest);
  assert(transport.connections.some(c=>c.open&&c.connectionState==='connected'),'Guest must have an actual open WebRTC data channel');
  const initial=await guest.evaluate(()=>{const s=window.__game.state;return {p:s.players[window.__game.playerId],loot:s.loot.find(l=>l.id==='ammo-start')};});
  assert(initial.loot&&!initial.loot.taken,'Starting ammo must be unclaimed');
  await moveTo(guest,initial.loot);
  await guest.keyboard.press('KeyE');await guest.waitForFunction(n=>window.__game.state.loot.find(l=>l.id==='ammo-start').taken&&window.__game.state.players[window.__game.playerId].reserve===n,initial.p.reserve+initial.loot.amount,{timeout:15000});
  const first=await guest.evaluate(()=>({player:window.__game.state.players[window.__game.playerId],taken:window.__game.state.loot.find(l=>l.id==='ammo-start').taken}));
  assert(first.taken&&first.player.reserve===initial.p.reserve+initial.loot.amount,'Guest input must collect shared ammo on the host');
  assert(Math.hypot(first.player.x-initial.p.x,first.player.y-initial.p.y)>20,'The remote player must move, not receive a teleported test state');
  const authoritative=await host.evaluate(id=>window.__game.state.players[id],guestId);
  assert(Math.hypot(authoritative.x-first.player.x,authoritative.y-first.player.y)<8,'Host and guest snapshots must converge after remote movement');
  const hostBefore=await host.evaluate(()=>window.__game.state.players[window.__game.playerId].reserve);
  await moveTo(host,initial.loot);await host.keyboard.press('KeyE');await host.waitForTimeout(400);
  const hostAfter=await host.evaluate(()=>window.__game.state.players[window.__game.playerId].reserve);
  assert.equal(hostAfter,hostBefore,'Second player must not duplicate the already claimed supply');
  await host.screenshot({path:path.join(OUT,'coop-host.png')});await guest.screenshot({path:path.join(OUT,'coop-guest.png')});
  webRTC={...webRTC,status:'PASS',realDataChannel:true,distinctPlayerIds:[room.playerId,guestId],remoteMovementDistance:Math.hypot(first.player.x-initial.p.x,first.player.y-initial.p.y),sharedPickupExactlyOnce:true,host:await rtcDiagnostics(host),guest:await rtcDiagnostics(guest)};
  results.push({name:'real two-context public PeerJS WebRTC movement and shared inventory',passed:true});
 }catch(error){
  const host=pages[0]?await rtcDiagnostics(pages[0]):null,guest=pages[1]?await rtcDiagnostics(pages[1]):null;
  const observed=[host,guest].filter(Boolean),transportWasOpen=connected||observed.some(d=>d.transportAudit?.opened||d.connections?.some(c=>c.open));
  const applicationErrors=errors.slice(initialErrorCount),networkStage=stage==='host-signalling'||stage==='guest-transport';
  const timeout=error.name==='TimeoutError'||/Timeout.*exceeded/i.test(error.message);
  const expectedServiceMessage=/信令连接超时|联机信令服务暂不可达|信令连接断开|未能建立 WebRTC 连接|点对点通道建立超时|通道已建立，但房主未及时确认加入|房主没有响应|没有找到这个房间|房间码已被占用|点对点连接已断开|network error|socket error|server error|ICE connection failed/i;
  const explicitServiceFailure=observed.some(d=>expectedServiceMessage.test(d.message||''));
  const pendingExternalTransport=stage==='host-signalling'
   ? host?.role==='host'&&!host.peerOpen
   : stage==='guest-transport'&&guest?.role==='guest'&&(!guest.peerOpen||guest.connections?.some(c=>!c.open&&['new','connecting','failed','disconnected','closed'].includes(c.connectionState)));
  const inconclusive=!transportWasOpen&&applicationErrors.length===0&&networkStage&&timeout&&(explicitServiceFailure||pendingExternalTransport);
  webRTC={...webRTC,status:inconclusive?'INCONCLUSIVE':'FAIL',stage,transportWasOpen,applicationErrors,reason:error.message,host,guest};
  for(let i=0;i<pages.length;i++)await pages[i].screenshot({path:path.join(OUT,`coop-${i?'guest':'host'}-unavailable.png`)}).catch(()=>{});
  if(!inconclusive)throw error;
  console.warn('WebRTC INCONCLUSIVE: '+error.message+' — no multiplayer pass claimed; single-player checks remain independent.');
 }finally{
  fs.writeFileSync(path.join(OUT,'webrtc-report.json'),JSON.stringify(webRTC,null,2));
  for(const page of pages)await page.evaluate(()=>window.__game?.stop()).catch(()=>{});
  for(const context of contexts)await context.close();
 }
}
(async()=>{
 const launch={headless:true,args:['--no-sandbox','--disable-dev-shm-usage','--disable-background-timer-throttling','--disable-renderer-backgrounding','--use-gl=angle','--use-angle=swiftshader','--enable-unsafe-swiftshader']};if(process.env.CHROME_BIN)launch.executablePath=process.env.CHROME_BIN;
 const browser=await chromium.launch(launch);
 try{
  const desktop=await browser.newContext({viewport:{width:1440,height:900},deviceScaleFactor:1});const page=await desktop.newPage();await boot(page);
  await page.screenshot({path:path.join(OUT,'desktop-menu.png')});
  // Real WebGL depth test using the actual production locator geometry/material. Isolated
  // framebuffer avoids altering the game scene or assuming a fixed procedural occluder.
  const locator=await page.evaluate(async()=>{
   const THREE=await import('three'),r=window.__game.renderer,gpu=r.gpu,marker=r.localMarker;
   const scene=new THREE.Scene();scene.background=new THREE.Color(0x000000);
   const camera=new THREE.OrthographicCamera(-1,1,1,-1,.1,10);camera.position.z=4;camera.lookAt(0,0,0);camera.updateMatrixWorld(true);
   const ring=new THREE.Mesh(marker.geometry,marker.material);ring.renderOrder=marker.renderOrder;scene.add(ring);
   const wall=new THREE.Mesh(new THREE.PlaneGeometry(2,2),new THREE.MeshBasicMaterial({color:0x111111}));wall.position.z=1;scene.add(wall);
   const target=new THREE.WebGLRenderTarget(64,64),previous=gpu.getRenderTarget(),shadowDirty=gpu.shadowMap.needsUpdate;
   const capture=(occluded,show)=>{wall.visible=occluded;ring.visible=show;gpu.setRenderTarget(target);gpu.clear();gpu.render(scene,camera);const data=new Uint8Array(64*64*4);gpu.readRenderTargetPixels(target,0,0,64,64,data);return data;};
   const changes=(a,b)=>{let n=0;for(let i=0;i<a.length;i+=4)if(Math.abs(a[i]-b[i])+Math.abs(a[i+1]-b[i+1])+Math.abs(a[i+2]-b[i+2])>12)n++;return n;};
   try{return{clear:changes(capture(false,false),capture(false,true)),occluded:changes(capture(true,false),capture(true,true)),menuHidden:!marker.visible};}
   finally{gpu.setRenderTarget(previous);gpu.shadowMap.needsUpdate=shadowDirty;target.dispose();wall.geometry.dispose();wall.material.dispose();}
  });
  check('local survivor locator draws only behind real depth occlusion, hidden in menu',locator.clear===0&&locator.occluded>10&&locator.menuHidden,locator);
  const day=await page.evaluate(()=>({environment:window.__game.renderer.stats.environment,renderer:window.__game.renderer.stats,cycle:window.__game.state.cycle}));
  check('warm default day is the real shared environment',day.environment?.daylight>.9&&day.environment?.rain<.01,day);
  await page.locator('[data-preview-hour="23"]').click();
  await page.waitForFunction(()=>window.__game.renderer.stats.environment?.daylight<.04,null,{timeout:45000});
  const night=await page.evaluate(()=>({environment:window.__game.renderer.stats.environment,cycle:window.__game.state.cycle}));
  check('labelled preview continuously reaches the real night renderer',night.environment?.phase==='night'&&night.cycle.startHour===23,night);
  await page.screenshot({path:path.join(OUT,'desktop-night-preview.png')});
  await page.locator('[data-preview-hour="15"]').click();
  await page.waitForFunction(()=>window.__game.renderer.stats.environment?.daylight>.95,null,{timeout:45000});
  await page.locator('#pixel-toggle').click();
  check('pixel toggle preserves real 3D',await page.evaluate(()=>!window.__game.renderer.pixelStyle&&window.__game.renderer.camera3D.isPerspectiveCamera));
  await page.locator('#pixel-toggle').click();
  const original=await page.evaluate(()=>({seed:window.__game.world.seed,cabin:window.__game.world.pois.cabin,firstTree:window.__game.world.trees[0]}));
  await page.locator('#world-seed').fill('42');await page.locator('#world-seed').press('Tab');await page.waitForFunction(()=>window.__game.world.seed===42);await page.waitForTimeout(300);
  const changed=await page.evaluate(()=>({seed:window.__game.world.seed,cabin:window.__game.world.pois.cabin,firstTree:window.__game.world.trees[0],renderSeed:window.__game.renderer.world.seed}));
  check('seed UI regenerates the rendered geometry and simulation world',original.seed!==changed.seed&&JSON.stringify(original.cabin)!==JSON.stringify(changed.cabin)&&JSON.stringify(original.firstTree)!==JSON.stringify(changed.firstTree)&&changed.renderSeed===42,{original,changed});
  await page.screenshot({path:path.join(OUT,'procedural-seed-42.png')});
  await page.locator('#play-solo').click();await page.waitForFunction(()=>window.__game.mode==='solo');
  const desktopHud=await page.evaluate(()=>({objective:parseFloat(getComputedStyle(document.querySelector('.mission p')).fontSize),hints:parseFloat(getComputedStyle(document.querySelector('.controls-hint')).fontSize),inventory:parseFloat(getComputedStyle(document.querySelector('.item-slot>span')).fontSize)}));
  check('desktop objective and field HUD readable in CSS pixels',desktopHud.objective>=14&&desktopHud.hints>=12&&desktopHud.inventory>=12,desktopHud);
  const start=await page.evaluate(()=>window.__game.inspect().players[0]);
  await page.keyboard.down('KeyD');try{await page.waitForFunction(x=>window.__game.inspect().players[0].x>x+20,start.x,{timeout:15000});}finally{await page.keyboard.up('KeyD');}
  const moved=await page.evaluate(()=>window.__game.inspect().players[0]);check('keyboard moves actual player',moved.x>start.x+20,{distance:moved.x-start.x});
  const lit=await page.evaluate(()=>window.__game.state.players[window.__game.playerId].light);
  await page.keyboard.press('KeyF');await page.waitForFunction(lit=>window.__game.state.players[window.__game.playerId].light!==lit,lit,{timeout:15000});check('flashlight toggles',await page.evaluate(()=>window.__game.state.players[window.__game.playerId].light)!==lit);
  const toggledAt=await page.evaluate(()=>window.__game.state.time);
  await page.waitForFunction(t=>window.__game.state.time>t+.035,toggledAt,{timeout:15000});
  await page.keyboard.press('KeyF');await page.waitForFunction(lit=>window.__game.state.players[window.__game.playerId].light===lit,lit,{timeout:15000});
  check('supply location walkable',await page.evaluate(()=>{const l=window.__game.state.loot.find(l=>l.id==='ammo-start');return window.__game.teleport(l.x,l.y);}));
  const before=await page.evaluate(()=>window.__game.state.players[window.__game.playerId].reserve);
  await page.keyboard.press('KeyE');await page.waitForFunction(n=>window.__game.state.players[window.__game.playerId].reserve===n+8,before,{timeout:15000});
  check('keyboard E picks real shared loot',await page.evaluate(()=>window.__game.state.players[window.__game.playerId].reserve)===before+8);
  // Send a short press without requiring a rendered frame between down/up.
  await page.keyboard.press('Space');
  await page.waitForFunction(()=>window.__game.state.players[window.__game.playerId].ammo===1,null,{timeout:15000});
  check('short keyboard fire tap consumes exactly one shell',await page.evaluate(()=>window.__game.state.players[window.__game.playerId].ammo)===1);
  const reloadStart=await page.evaluate(()=>{const g=window.__game,p=g.state.players[g.playerId];return{time:g.state.time,reserve:p.reserve,wall:performance.now()};});
  await page.keyboard.press('KeyR');
  await page.waitForFunction(()=>window.__game.state.players[window.__game.playerId].reload>0,null,{timeout:15000});
  await page.waitForFunction(()=>{const g=window.__game,p=g.state.players[g.playerId];return p.ammo===2&&p.reload===0;},null,{timeout:30000});
  const reloadEnd=await page.evaluate(()=>{const g=window.__game,p=g.state.players[g.playerId];return{time:g.state.time,reserve:p.reserve,wall:performance.now()};});
  check('reload starts and completes after real simulation time with ammo conservation',reloadEnd.reserve===reloadStart.reserve-1&&reloadEnd.time-reloadStart.time>=1.75,{simulationSeconds:reloadEnd.time-reloadStart.time,wallSeconds:(reloadEnd.wall-reloadStart.wall)/1000});
  await page.keyboard.press('Escape');await page.waitForTimeout(100);const paused=await page.evaluate(()=>window.__game.inspect());await page.waitForTimeout(180);const after=await page.evaluate(()=>window.__game.inspect());check('solo pause freezes simulation',paused.paused&&after.time-paused.time<.05);await page.keyboard.press('Escape');
  await page.screenshot({path:path.join(OUT,'desktop-survival.png')});
  await desktop.close();
  const mobile=await browser.newContext({viewport:{width:844,height:390},deviceScaleFactor:1,isMobile:true,hasTouch:true});const m=await mobile.newPage();await boot(m);await m.locator('#play-solo').click();await m.waitForFunction(()=>window.__game.mode==='solo');
  check('mobile controls visible',await m.locator('#move-pad').isVisible()&&await m.locator('#touch-fire').isVisible());
  const touchLayout=await m.evaluate(()=>{
   const ids=['touch-fire','touch-interact','touch-reload','touch-med','touch-light','touch-sprint','move-pad','aim-pad'];
   const rects=ids.map(id=>{const e=document.getElementById(id),r=e.getBoundingClientRect(),hit=document.elementFromPoint(r.left+r.width/2,r.top+r.height/2);return{id,x:r.left,y:r.top,w:r.width,h:r.height,hit:e.contains(hit)};});
   const overlaps=[];for(let i=0;i<rects.length;i++)for(let j=i+1;j<rects.length;j++){const a=rects[i],b=rects[j];if(Math.min(a.x+a.w,b.x+b.w)-Math.max(a.x,b.x)>1&&Math.min(a.y+a.h,b.y+b.h)-Math.max(a.y,b.y)>1)overlaps.push([a.id,b.id]);}
   return{rects,overlaps,viewport:[innerWidth,innerHeight]};
  });
  check('mobile touch targets at least 44 CSS px, inside viewport, no overlaps and hit-testable',touchLayout.overlaps.length===0&&touchLayout.rects.every(r=>r.w>=44&&r.h>=44&&r.x>=0&&r.y>=0&&r.x+r.w<=touchLayout.viewport[0]+1&&r.y+r.h<=touchLayout.viewport[1]+1&&r.hit),touchLayout);
  const box=await m.locator('#move-pad').boundingBox();const cx=box.x+box.width/2,cy=box.y+box.height/2;
  const mobileStart=await m.evaluate(()=>window.__game.inspect().players[0]);const cdp=await mobile.newCDPSession(m);
  await cdp.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:[{x:cx,y:cy,id:1,radiusX:4,radiusY:4}]});
  await cdp.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:[{x:cx+box.width*.32,y:cy,id:1,radiusX:4,radiusY:4}]});
  try{await m.waitForFunction(x=>window.__game.inspect().players[0].x>x+15,mobileStart.x,{timeout:15000});}finally{await cdp.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});}
  const mobileAfter=await m.evaluate(()=>window.__game.inspect().players[0]);check('actual touch joystick moves player',mobileAfter.x>mobileStart.x+15,{distance:mobileAfter.x-mobileStart.x});
  await m.screenshot({path:path.join(OUT,'mobile-landscape.png')});await mobile.close();
  await realWebRTC(browser);
  check('no uncaught browser errors',errors.length===0,{errors});
  fs.writeFileSync(path.join(OUT,'browser-report.json'),JSON.stringify({url:URL,externalWebRTC:webRTC,checks:results,errors},null,2));console.log(JSON.stringify({browserChecks:results.length,webRTC:webRTC.status,errors}));
 }finally{await browser.close();}
})().catch(e=>{fs.writeFileSync(path.join(OUT,'browser-failure.json'),JSON.stringify({error:e.stack,checks:results,errors},null,2));console.error(e);process.exitCode=1;});
