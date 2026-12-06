const {chromium}=require('playwright-core'),fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
(async()=>{const browser=await chromium.launch({channel:'chrome',headless:true,args:['--no-sandbox','--use-angle=swiftshader','--enable-unsafe-swiftshader']});try{
const page=await browser.newPage({viewport:{width:1600,height:1000},deviceScaleFactor:1});const errors=[];page.on('pageerror',e=>errors.push(e.message));
await page.goto('http://127.0.0.1:8765/aero-world/workspace.html');await page.waitForFunction(()=>window.__workspace?.state.ready);
const catalog=await page.evaluate(()=>fetch('./blueprints/catalog.json').then(r=>r.json()));const root='viewer/aero-world/showroom-images';fs.mkdirSync(root,{recursive:true});
await page.addStyleTag({content:'#stage{width:768px!important;height:576px!important;flex:none!important;border:0!important;box-shadow:none!important}.viewer{align-items:flex-start}#loading{display:none!important}'});
for(const e of catalog){if(e.id==='townscape')continue;
await page.locator('[data-id="'+e.id+'"]').click();await page.waitForFunction(id=>window.__workspace?.state.id===id&&window.__workspace.state.ready,idArg(e.id));
if(e.mods?.length){await page.locator('#modFiles').setInputFiles(e.mods.map(m=>path.join(process.env.ORIGINAL_JARS,m.file)));await page.waitForFunction(()=>window.__workspace.state.ready&&window.__workspace.state.report.missing===0,null,{timeout:120000});}
await page.locator('#viewToggle').click();await page.locator('#reset').click();await page.locator('#viewClose').click();await page.waitForTimeout(180);const r=await page.evaluate(()=>window.__workspace.state);assert.equal(r.report.missing,0);const box=await page.locator('#canvas').boundingBox();assert.equal(box.width,768);assert.equal(box.height,576);
await page.locator('#canvas').screenshot({path:root+'/'+e.id+'-0.png'});console.log('COVER_REAL_NBT',e.id,JSON.stringify(r.camera));}
assert.deepEqual(errors,[]);console.log('PASS unified real 3D covers');
}finally{await browser.close();}})().catch(e=>{console.error(e);process.exitCode=1});function idArg(id){return id}
