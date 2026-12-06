const assert=require('node:assert/strict');
const {chromium}=require('playwright-core');
const fs=require('node:fs'),path=require('node:path');
(async()=>{const browser=await chromium.launch({channel:'chrome',headless:true,args:['--no-sandbox','--use-angle=swiftshader','--enable-unsafe-swiftshader','--disable-dev-shm-usage']});
try{const page=await browser.newPage({viewport:{width:1440,height:900}});const errors=[];page.on('pageerror',e=>errors.push(e.message));
await page.goto('http://127.0.0.1:8765/aero-world/builder.html?manualAssets=1');
await page.waitForFunction(()=>!!window.__HOUSE_BUILDER__);
const expected=JSON.parse(fs.readFileSync('asset-report/blockstate-ids.json'));
const jars=fs.readdirSync(process.env.ORIGINAL_JARS).filter(x=>x.endsWith('.jar')).map(x=>path.join(process.env.ORIGINAL_JARS,x));
assert.equal(jars.length,46);
await page.locator('#jars').setInputFiles(jars);
await page.waitForFunction(()=>document.querySelector('#assetStatus').textContent.includes('资源归档'),null,{timeout:180000});
const count=await page.evaluate(()=>window.__HOUSE_BUILDER__.assets());assert.equal(count,expected.length,'Browser nested archive catalog differs from independent audit');
for(const id of ['minecraft:bricks','create:shaft','simulated:swivel_bearing']){
 await page.locator('#search').fill(id);assert.equal(await page.locator('#palette button').filter({hasText:id}).count()>0,true);
}
await page.locator('#search').fill('');
await page.locator('#phases button').first().click();
await page.waitForFunction(()=>document.querySelector('#missing').textContent==='可见方块静态模型已解析',null,{timeout:30000});
await page.locator('#kinExample').click();
assert.equal(await page.evaluate(()=>window.__HOUSE_BUILDER__.kinetics().rpms['27,2,5']),-16);
await page.waitForTimeout(1000);await page.screenshot({path:'asset-report/browser-mechanics.png'});
assert.deepEqual(errors,[]);console.log('PASS full original archive browser import, exact blockstate ID count:',count);
}finally{await browser.close();}})().catch(e=>{console.error(e);process.exitCode=1;});
