const {chromium}=require('playwright-core'),fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
(async()=>{const browser=await chromium.launch({channel:'chrome',headless:true,args:['--no-sandbox','--use-angle=swiftshader','--enable-unsafe-swiftshader']});try{
const page=await browser.newPage({viewport:{width:1600,height:1000},deviceScaleFactor:1});const errors=[];page.on('pageerror',e=>errors.push(e.message));const id='aerogarage_residence_v2',out='showroom-qa/residence';
await page.goto('http://127.0.0.1:8765/aero-world/workspace.html?id='+id);await page.waitForFunction(id=>window.__workspace?.state.id===id&&window.__workspace.state.ready,id,{timeout:60000});
const catalog=await page.evaluate(()=>fetch('./blueprints/catalog.json').then(r=>r.json()));const e=catalog.find(e=>e.id===id);assert.ok(e&&e.mods.length);
await page.locator('#modFiles').setInputFiles(e.mods.map(m=>path.join(process.env.RUNNER_TEMP,'blueprint-original-jars',m.file)));
await page.waitForFunction(()=>window.__workspace?.state.ready&&window.__workspace.state.report.missing===0,null,{timeout:120000});
await page.addStyleTag({content:'#stage{width:960px!important;height:720px!important;flex:none!important;border:0!important;box-shadow:none!important}.viewer{align-items:flex-start}'});
const shot=async(name)=>{await page.waitForTimeout(250);await page.locator('#canvas').screenshot({path:out+'/'+name+'.png'});};
await page.locator('#viewToggle').click();await page.locator('#reset').click();await page.locator('#viewClose').click();await shot('isometric');
await page.locator('#viewToggle').click();await page.locator('#front').click();await page.locator('#viewClose').click();await shot('front');
await page.locator('#viewToggle').click();await page.locator('#reset').click();await page.locator('#viewClose').click();await page.locator('#layer').fill('4');await page.waitForFunction(()=>window.__workspace.state.layer===4&&window.__workspace.state.report.shown<window.__workspace.state.report.count);await shot('stair-section');
await page.locator('#layer').fill('7');await shot('second-floor-section');
await page.locator('#viewToggle').click();await page.locator('#top').click();await page.locator('#viewClose').click();await page.locator('#layer').fill('4');await shot('ground-plan');
// Inspect all elevations and both rear corners, with complete model geometry.
await page.locator('#layer').fill('15');
await page.locator('#viewToggle').click();await page.locator('#reset').click();await page.locator('#viewClose').click();
const canvas=page.locator('#canvas');const bounds=await canvas.boundingBox();
for(let i=1;i<=7;i++){
 await page.mouse.move(bounds.x+bounds.width*.55,bounds.y+bounds.height*.48);
 await page.mouse.down();await page.mouse.move(bounds.x+bounds.width*.55-90,bounds.y+bounds.height*.48,{steps:12});await page.mouse.up();
 await shot('orbit-'+i);
}
await page.locator('#layer').fill('3');await shot('toilet-ground-section');
assert.deepEqual(errors,[]);console.log('PASS actual original-Mod residence renders and floor sections with no missing models');
}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
