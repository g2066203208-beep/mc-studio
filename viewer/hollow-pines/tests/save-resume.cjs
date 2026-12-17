/* Actual storage + reload + visible controls in a disposable Chromium context.
 * Complements state-format tests; no production/user records are accessed. */
const assert=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path');
module.exports=async function saveResume(page,{check,OUT}){
 const key='hollow-pines-solo-v1',backup='hollow-pines-solo-backup-v1';
 const report={scope:'Real Chromium localStorage, UI confirmation and page reload; isolated test profile, not cross-device/cloud saves.'};
 const raw=()=>page.evaluate(key=>localStorage.getItem(key),key);
 await page.locator('#pause-toggle').click();
 await page.waitForFunction(()=>window.__game.inspect().paused);
 await page.locator('#save-now').click();
 await page.waitForFunction(()=>window.__game.saveInfo().ok&&window.__game.saveInfo().status==='saved');
 await page.locator('#back-menu').click();
 await page.waitForFunction(()=>window.__game.mode==='menu');
 const stored=await raw(),expected=JSON.parse(stored);
 check('single-player saves actual picked-up supplies and ammunition',expected.state.loot.find(l=>l.id==='ammo-start').taken&&expected.state.players.local.ammo===2&&expected.state.players.local.reserve>=18);
 await page.reload({waitUntil:'networkidle'});
 await page.waitForFunction(()=>window.__game?.mode==='menu'&&document.getElementById('loading').hidden,null,{timeout:60000});
 check('saved journey is offered after a real page reload',await page.locator('#continue-solo').isVisible());
 await page.screenshot({path:path.join(OUT,'singleplayer-continue-menu.png')});
 await page.locator('#play-solo').click();
 await page.waitForFunction(()=>!document.getElementById('new-game-confirm').hidden);
 assert.equal(await raw(),stored,'Opening new-game confirmation must preserve the existing record');
 await page.locator('#new-game-cancel').click();
 check('cancelling a new journey preserves the existing save',await raw()===stored&&!await page.locator('#new-game-confirm').isVisible());
 await page.locator('#continue-solo').click();
 await page.waitForFunction(()=>window.__game.mode==='solo'&&window.__game.inspect().paused,null,{timeout:60000});
 const restored=await page.evaluate(()=>JSON.parse(JSON.stringify(window.__game.state)));
 assert.deepEqual(restored,expected.state,'Restore the entire authoritative state, including RNG, enemies, inventory, time and world progress');
 report.saved={time:expected.state.time,seed:expected.state.seed,phase:expected.state.phase,rng:expected.state.rng,enemyCount:expected.state.enemies.length};
 report.restored={time:restored.time,seed:restored.seed,phase:restored.phase,rng:restored.rng,enemyCount:restored.enemies.length};
 check('reload restores the complete single-player state and waits safely for resume',true,report.restored);
 await page.screenshot({path:path.join(OUT,'singleplayer-restored-paused.png')});
 await page.locator('#resume').click();
 await page.waitForFunction(t=>window.__game.state.time>t+.05,expected.state.time,{timeout:15000});
 check('restored journey advances only after pressing resume',await page.evaluate(()=>!window.__game.inspect().paused));
 await page.screenshot({path:path.join(OUT,'singleplayer-restored-gameplay.png')});
 await page.locator('#pause-toggle').click();await page.waitForFunction(()=>window.__game.inspect().paused);
 await page.locator('#back-menu').click();await page.waitForFunction(()=>window.__game.mode==='menu');
 const beforeDemo=await raw();
 await page.locator('#watch-demo').click();await page.waitForFunction(()=>window.__game.mode==='demo'&&window.__game.state.time>.1,null,{timeout:30000});
 await page.evaluate(()=>window.dispatchEvent(new Event('blur')));
 check('AI demonstration and its background event preserve the single-player save',await raw()===beforeDemo);
 // Corrupt only this disposable profile's primary. Its prior valid checkpoint
 // must remain available through the actual menu, rather than crashing boot.
 await page.evaluate(key=>localStorage.setItem(key,'{broken-test-save'),key);
 const validBackup=await page.evaluate(key=>localStorage.getItem(key),backup);
 assert(validBackup,'A previous valid checkpoint must exist before testing recovery');
 await page.reload({waitUntil:'networkidle'});
 await page.waitForFunction(()=>window.__game?.mode==='menu'&&document.getElementById('loading').hidden,null,{timeout:60000});
 check('damaged primary save offers recovery from the last valid backup',await page.locator('#continue-solo').isVisible()&&(await page.locator('#continue-label').innerText()).includes('备份'));
 await page.locator('#continue-solo').click();await page.waitForFunction(()=>window.__game.mode==='solo'&&window.__game.inspect().paused);
 const recovered=await page.evaluate(()=>JSON.parse(JSON.stringify(window.__game.state)));
 assert.deepEqual(recovered,JSON.parse(validBackup).state,'Backup recovery preserves the actual prior world');
 check('backup can be restored through the normal continue control',true,{time:recovered.time,seed:recovered.seed});
 // Controlled night-load fixture: only the cycle hour is changed while paused.
 // This is not a claim that the test played a whole day/night campaign.
 await page.evaluate(()=>{const g=window.__game;g.state.cycle.startHour=23;const result=g.saveSolo();if(!result.ok)throw Error('Night checkpoint failed: '+result.status);});
 await page.reload({waitUntil:'networkidle'});
 await page.waitForFunction(()=>window.__game?.mode==='menu'&&document.getElementById('loading').hidden,null,{timeout:60000});
 await page.locator('#continue-solo').click();
 const nightRestore=await page.evaluate(()=>{const g=window.__game,p=g.state.players[g.playerId],r=g.renderer;return{mode:g.mode,paused:g.inspect().paused,daylight:r.atmosphere.daylight,phase:r.atmosphere.phase,cameraError:Math.hypot(r.camera.x-p.x-Math.cos(p.angle||0)*14,r.camera.y-p.y-Math.sin(p.angle||0)*14),lastHp:r.lastHp,hp:p.hp};});
 check('night save restores its lighting and position immediately before resuming',nightRestore.mode==='solo'&&nightRestore.paused&&nightRestore.daylight<.001&&nightRestore.phase==='night'&&nightRestore.cameraError<.001&&nightRestore.lastHp===nightRestore.hp,nightRestore);
 await page.waitForFunction(()=>window.__game.renderer.stats.environment.daylight<.01,null,{timeout:15000});
 await page.screenshot({path:path.join(OUT,'singleplayer-night-restored.png')});
 report.nightRestore=nightRestore;
 report.passed=true;fs.writeFileSync(path.join(OUT,'save-resume-report.json'),JSON.stringify(report,null,2));
};
