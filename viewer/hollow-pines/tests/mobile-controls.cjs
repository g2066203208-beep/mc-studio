/* Real Chromium touch input checks. The viewport/device are emulated; this is
 * not a physical Android/iOS performance or operating-system certification. */
const fs=require('node:fs'),path=require('node:path');
module.exports=async function mobileControls(browser,{boot,check,OUT}){
 const report={scope:'Chromium emulated touch in landscape and portrait. Native pointer dispatch, actual shipped input/simulation. No physical-device performance claim.',browserVersion:browser.version(),viewports:[]};
 const primary=['move-pad','aim-pad','touch-weapon','touch-fire','touch-interact','touch-reload','touch-more'];
 async function layout(page,ids){return page.evaluate(ids=>{
  const rects=ids.map(id=>{const e=document.getElementById(id),r=e.getBoundingClientRect(),hit=document.elementFromPoint(r.left+r.width/2,r.top+r.height/2);return{id,x:r.x,y:r.y,w:r.width,h:r.height,hit:!!hit&&(e===hit||e.contains(hit))};});
  const overlaps=[];for(let i=0;i<rects.length;i++)for(let j=i+1;j<rects.length;j++){const a=rects[i],b=rects[j];if(Math.min(a.x+a.w,b.x+b.w)-Math.max(a.x,b.x)>1&&Math.min(a.y+a.h,b.y+b.h)-Math.max(a.y,b.y)>1)overlaps.push([a.id,b.id]);}
  return{rects,overlaps,viewport:[innerWidth,innerHeight],overflow:document.documentElement.scrollWidth>innerWidth+1};
 },ids);}
 const validLayout=l=>!l.overflow&&!l.overlaps.length&&l.rects.every(r=>r.w>=44&&r.h>=44&&r.x>=0&&r.y>=0&&r.x+r.w<=l.viewport[0]+1&&r.y+r.h<=l.viewport[1]+1&&r.hit);
 const neutral=c=>c.mx===0&&c.my===0&&!c.aim&&!c.firing&&!c.sprint&&!c.stickFire&&!c.pendingFire&&!c.mouseDown&&!c.keys.length;
 for(const viewport of [{width:844,height:390},{width:390,height:844}]){
  const orientation=viewport.width>viewport.height?'landscape':'portrait';
  const context=await browser.newContext({viewport,deviceScaleFactor:1,isMobile:true,hasTouch:true});
  const page=await context.newPage(),entry={orientation,viewport};report.viewports.push(entry);
  try{
   await boot(page);
   // Each actual menu action must scroll into view and receive input. Nothing is
   // hidden just to satisfy a touch-size test, and no real room is created here.
   await page.evaluate(()=>{document.getElementById('menu').scrollTop=0;});
   await page.screenshot({path:path.join(OUT,`mobile-${orientation}-menu-first.png`)});
   entry.menu=[];
   for(const id of ['play-solo','watch-demo','player-name','create-room','room-code','join-room']){
    const loc=page.locator('#'+id);await loc.scrollIntoViewIfNeeded();
    const box=await layout(page,[id]);entry.menu.push(box.rects[0]);
    check(`mobile ${orientation} menu ${id} reachable`,validLayout(box),box);
   }
   await page.screenshot({path:path.join(OUT,`mobile-${orientation}-menu.png`)});
   await page.locator('#play-solo').click();await page.waitForFunction(()=>window.__game.mode==='solo');
   entry.primary=await layout(page,primary);
   check(`mobile ${orientation} primary targets >=44px, disjoint and hit-testable`,validLayout(entry.primary),entry.primary);
   const center=await page.evaluate(()=>{
    const r={x:innerWidth*.38,y:innerHeight*.38,w:innerWidth*.24,h:innerHeight*.24};
    const hits=[];for(const sel of ['.mission','.inventory','.survival-panel','.field-note','#toast','#interaction-hint','.touch-actions','#move-pad','#aim-pad']){
     const e=document.querySelector(sel);if(!e||e.hidden||getComputedStyle(e).display==='none')continue;
     const b=e.getBoundingClientRect();if(Math.min(r.x+r.w,b.right)>Math.max(r.x,b.left)&&Math.min(r.y+r.h,b.bottom)>Math.max(r.y,b.top))hits.push(sel);
    }return{region:r,overlappingHUD:hits};
   });
   check(`mobile ${orientation} default center unobstructed by HUD`,center.overlappingHUD.length===0,center);
   await page.locator('#touch-more').click();await page.waitForFunction(()=>window.__game.controls().kitOpen);
   entry.equipment=await layout(page,[...primary,'touch-med','touch-light','touch-sprint','touch-map']);
   check(`mobile ${orientation} expanded equipment is accessible`,validLayout(entry.equipment),entry.equipment);
   await page.screenshot({path:path.join(OUT,`mobile-${orientation}-equipment.png`)});
   const wasLit=await page.evaluate(()=>window.__game.state.players[window.__game.playerId].light);
   await page.locator('#touch-light').click();await page.waitForFunction(v=>window.__game.state.players[window.__game.playerId].light!==v,wasLit,{timeout:15000});
   check(`mobile ${orientation} equipment toggles actual flashlight`,true);
   await page.locator('#touch-map').click();await page.waitForFunction(()=>window.__game.controls().mapOpen);
   check(`mobile ${orientation} map opens and clears controls`,await page.evaluate(()=>document.getElementById('map-panel').hidden===false)&&neutral(await page.evaluate(()=>window.__game.controls())));
   await page.locator('#map-close').click();
   await page.waitForFunction(()=>!window.__game.controls().mapOpen);
   const boxes={};for(const id of ['move-pad','aim-pad','touch-fire'])boxes[id]=await page.locator('#'+id).boundingBox();
   const point=(id,x,y)=>({id,x,y,radiusX:5,radiusY:5});
   const mb=boxes['move-pad'],ab=boxes['aim-pad'],fb=boxes['touch-fire'];
   const move=point(11,mb.x+mb.width/2,mb.y+mb.height/2),aim=point(12,ab.x+ab.width/2,ab.y+ab.height/2),fire=point(13,fb.x+fb.width/2,fb.y+fb.height/2);
   const cdp=await context.newCDPSession(page);
   const dispatch=(type,touchPoints)=>cdp.send('Input.dispatchTouchEvent',{type,touchPoints});
   const start=await page.evaluate(()=>{const g=window.__game;return{...g.state.players[g.playerId],time:g.state.time};});
   await dispatch('touchStart',[move]);await dispatch('touchStart',[move,aim]);
   move.x+=mb.width*.27;aim.y-=ab.height*.28;
   await dispatch('touchMove',[move,aim]);
   await page.waitForFunction(()=>{const c=window.__game.controls();return c.mx>.2&&c.aim;},null,{timeout:10000});
   await page.waitForFunction(p=>{const g=window.__game,a=g.state.players[g.playerId];return Math.hypot(a.x-p.x,a.y-p.y)>12;},start,{timeout:15000});
   const two=await page.evaluate(()=>{const g=window.__game;return{controls:g.controls(),player:{...g.state.players[g.playerId]}};});
   check(`mobile ${orientation} move and aim independently without firing`,two.player.ammo===start.ammo&&!two.controls.firing&&!two.controls.stickFire&&two.controls.aim&&two.controls.mx>.2,{distance:Math.hypot(two.player.x-start.x,two.player.y-start.y),controls:two.controls,ammo:two.player.ammo});
   await dispatch('touchStart',[move,aim,fire]);
   await page.waitForFunction(n=>{const g=window.__game;return g.state.players[g.playerId].ammo<n;},start.ammo,{timeout:15000});
   const three=await page.evaluate(()=>window.__game.controls());
   check(`mobile ${orientation} third finger attacks while move and aim stay active`,three.mx>.2&&three.aim&&three.firing,three);
   // Native Chromium's touchEnd list names the released pointers.
   // Using [move,aim] here previously released the sticks rather than fire.
   await dispatch('touchEnd',[fire]);
   const fireReleased=await page.evaluate(()=>window.__game.controls());entry.fireReleased=fireReleased;
   check(`mobile ${orientation} releasing attack preserves other two pointers`,!fireReleased.firing&&fireReleased.mx>.2&&fireReleased.aim,fireReleased);
   await dispatch('touchCancel',[]);
   const cancelled=await page.evaluate(()=>window.__game.controls());
   check(`mobile ${orientation} native touch cancel clears held controls`,neutral(cancelled),cancelled);
   const stopped=await page.evaluate(()=>{const g=window.__game;return{...g.state.players[g.playerId],time:g.state.time};});
   await page.waitForFunction(t=>window.__game.state.time>t+.3,stopped.time,{timeout:15000});
   const settled=await page.evaluate(()=>{const g=window.__game;return{...g.state.players[g.playerId]};});
   check(`mobile ${orientation} cancelled movement remains stopped`,Math.hypot(settled.x-stopped.x,settled.y-stopped.y)<.05,{distance:Math.hypot(settled.x-stopped.x,settled.y-stopped.y)});
   // Isolate the application's blur handler. This is not an OS/background test.
   await dispatch('touchStart',[move]);await dispatch('touchMove',[move]);
   await page.evaluate(()=>window.dispatchEvent(new Event('blur')));
   check(`mobile ${orientation} blur handler clears held inputs`,neutral(await page.evaluate(()=>window.__game.controls())));
   await dispatch('touchCancel',[]);
   await page.locator('#touch-reload').click();
   await page.waitForFunction(()=>{const g=window.__game,p=g.state.players[g.playerId];return p.ammo===2&&p.reload===0;},null,{timeout:30000});
   // Two-thumb use: release the silent aim stick to reach Attack without
   // losing heading, then drag that same Attack finger to turn while moving.
   await dispatch('touchStart',[move]);await dispatch('touchStart',[move,aim]);await dispatch('touchMove',[move,aim]);
   await page.waitForFunction(()=>{const g=window.__game,c=g.controls();return c.aim&&c.mx>.2;},null,{timeout:10000});
   const aimStartTime=await page.evaluate(()=>window.__game.state.time);
   await page.waitForFunction(t=>window.__game.state.time>t+.15,aimStartTime,{timeout:15000});
   const heldHeading=await page.evaluate(()=>{const g=window.__game;return{angle:g.state.players[g.playerId].angle,time:g.state.time};});
   await dispatch('touchEnd',[aim]);
   await page.waitForFunction(t=>window.__game.state.time>t+.15,heldHeading.time,{timeout:15000});
   const retained=await page.evaluate(()=>{const g=window.__game;return{angle:g.state.players[g.playerId].angle,controls:g.controls()};});
   const angleDifference=(a,b)=>Math.abs(Math.atan2(Math.sin(a-b),Math.cos(a-b)));
   check(`mobile ${orientation} releasing aim preserves heading while moving`,retained.controls.aimLatched&&!retained.controls.aim&&retained.controls.mx>.2&&angleDifference(retained.angle,heldHeading.angle)<.02,retained);
   await dispatch('touchStart',[move,fire]);
   const dragged={...fire,x:fire.x+25,y:fire.y+20};await dispatch('touchMove',[move,dragged]);
   await page.waitForFunction(a=>{const g=window.__game,p=g.state.players[g.playerId],c=g.controls();return c.fireAiming&&c.firing&&c.mx>.2&&Math.abs(Math.atan2(Math.sin(p.angle-a),Math.cos(p.angle-a)))>.4&&p.ammo<2;},heldHeading.angle,{timeout:15000});
   const twinThumb=await page.evaluate(()=>{const g=window.__game;return{controls:g.controls(),player:{...g.state.players[g.playerId]}};});
   check(`mobile ${orientation} two fingers move aim and attack together`,twinThumb.controls.fireAiming&&twinThumb.controls.firing&&twinThumb.controls.mx>.2,twinThumb);
   await dispatch('touchEnd',[dragged]);
   const releasedDrag=await page.evaluate(()=>window.__game.controls());
   check(`mobile ${orientation} attack-drag release preserves movement and clears firing`,releasedDrag.mx>.2&&!releasedDrag.fireAiming&&!releasedDrag.firing,releasedDrag);
   await dispatch('touchCancel',[]);
   await page.locator('#touch-reload').click();
   await page.waitForFunction(()=>{const g=window.__game,p=g.state.players[g.playerId];return p.ammo===2&&p.reload===0;},null,{timeout:30000});
   await page.touchscreen.tap(fire.x,fire.y);
   await page.waitForFunction(()=>{const g=window.__game;return g.state.players[g.playerId].ammo===1;},null,{timeout:15000});
   const tappedAt=await page.evaluate(()=>window.__game.state.time);
   await page.waitForFunction(t=>window.__game.state.time>t+1,tappedAt,{timeout:15000});
   const tapResult=await page.evaluate(()=>{const g=window.__game;return{ammo:g.state.players[g.playerId].ammo,controls:g.controls()};});
   check(`mobile ${orientation} short fire tap is latched once with no stuck firing`,tapResult.ammo===1&&neutral(tapResult.controls),tapResult);
   await page.locator('#pause-toggle').click();await page.waitForFunction(()=>window.__game.inspect().paused);
   await page.keyboard.press('KeyM');
   check(`mobile ${orientation} map cannot open behind pause overlay`,!await page.evaluate(()=>window.__game.controls().mapOpen));
   await page.locator('#resume').click();
   check(`mobile ${orientation} resume restores only game controls`,await page.locator('#touch-controls').isVisible()&&!await page.evaluate(()=>window.__game.controls().mapOpen));
   await page.screenshot({path:path.join(OUT,`mobile-${orientation}.png`)});
   entry.final=await page.evaluate(()=>({inspection:window.__game.inspect(),renderer:window.__game.renderer.stats,controls:window.__game.controls()}));
   entry.passed=true;
  }catch(error){entry.failure=error.stack;await page.screenshot({path:path.join(OUT,`mobile-${orientation}-failure.png`)}).catch(()=>{});throw error;}
  finally{await context.close();fs.writeFileSync(path.join(OUT,'mobile-controls-report.json'),JSON.stringify(report,null,2));}
 }
};
