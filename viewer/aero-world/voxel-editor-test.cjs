const {chromium}=require('playwright-core'),assert=require('node:assert/strict'),fs=require('node:fs'),crypto=require('node:crypto');
(async()=>{const browser=await chromium.launch({channel:'chrome',headless:true,args:['--no-sandbox','--use-angle=swiftshader','--enable-unsafe-swiftshader']});try{
 const p=await browser.newPage({viewport:{width:390,height:844},deviceScaleFactor:1,acceptDownloads:true});const errors=[];p.on('pageerror',e=>errors.push(e.message));
 const base='http://127.0.0.1:8765',bytes=fs.readFileSync('viewer/aero-world/blueprints/cottage.nbt'),sha=crypto.createHash('sha1').update('blob '+bytes.length+'\0').update(bytes).digest('hex'),head={'access-control-allow-origin':'*'};
 await p.route(base+'/minecraft-buildings/**',async r=>r.fulfill({response:await r.fetch({url:r.request().url().replace('/minecraft-buildings/','/aero-world/')})})); 
 await p.route('https://api.github.com/**',r=>r.fulfill({status:200,headers:head,json:[{name:'editor_fixture.nbt',type:'file',size:bytes.length,sha}]}));
 await p.route('https://raw.githubusercontent.com/**',r=>r.fulfill({status:200,headers:head,body:bytes}));
 await p.goto(base+'/construction-preview/?id=editor_fixture');await p.waitForFunction(()=>window.__workspace?.state.ready&&window.__workspace.state.id==='editor_fixture');const initial=await p.evaluate(()=>window.__workspace.state.report.count);
 await p.locator('#editToggle').click();await p.locator('#editSearch').fill('minecraft:stone');await p.waitForFunction(()=>document.querySelectorAll('#editResults button').length>0);await p.locator('#editResults button').filter({hasText:/minecraft:stone$/}).click();
 await p.waitForFunction(()=>document.querySelector('#editMaterial').textContent.includes('石头'));
 // Real screen-space picks; top view exposes a valid occupied roof or floor face.
 await p.locator('#editClose').click();await p.locator('#viewToggle').click();await p.locator('#top').click();await p.locator('#viewClose').click();await p.locator('#editToggle').click();
 const box=await p.locator('#canvas').boundingBox();let found=false;
 for(let yy=.2;yy<.48&&!found;yy+=.06)for(let xx=.25;xx<.78&&!found;xx+=.06){await p.mouse.click(box.x+box.width*xx,box.y+box.height*yy);if(await p.locator('#editDig').isEnabled())found=true;}
 assert.ok(found,'Actual rendered block must be pickable');await p.locator('#editDig').click();await p.waitForFunction(n=>window.__workspace.state.ready&&window.__workspace.state.report.count===n-1,initial);
 await p.locator('#editUndo').click();await p.waitForFunction(n=>window.__workspace.state.ready&&window.__workspace.state.report.count===n,initial);await p.locator('#editRedo').click();await p.waitForFunction(n=>window.__workspace.state.ready&&window.__workspace.state.report.count===n-1,initial);
 const dl=p.waitForEvent('download');await p.locator('#editExport').click();const result=await dl;assert.equal(result.suggestedFilename(),'editor_fixture-draft.nbt');await result.saveAs('showroom-qa/workspace/editor-fixture-draft.nbt');const {readStructure}=await import('./nbt-reader.mjs');assert.equal((await readStructure(fs.readFileSync('showroom-qa/workspace/editor-fixture-draft.nbt'))).blocks.length,initial-1);
 await p.reload();await p.waitForFunction(n=>window.__workspace?.state.ready&&window.__workspace.state.report.count===n-1,initial);await p.locator('#editToggle').click();await p.screenshot({path:'showroom-qa/workspace/editor-mobile.png'});
 assert.deepEqual(errors,[]);console.log('PASS real screen-space selection, dig, undo, redo, NBT export and persisted local draft');
}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
