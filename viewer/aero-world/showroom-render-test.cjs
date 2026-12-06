const {chromium}=require('playwright-core'),fs=require('node:fs'),assert=require('node:assert/strict');
(async()=>{const browser=await chromium.launch({channel:'chrome',headless:true,args:['--no-sandbox','--use-angle=swiftshader','--enable-unsafe-swiftshader','--disable-dev-shm-usage']});
try{
const output='viewer/aero-world/showroom-images';fs.mkdirSync(output,{recursive:true});fs.mkdirSync('showroom-qa',{recursive:true});
const page=await browser.newPage({viewport:{width:900,height:700},deviceScaleFactor:1});
const errors=[];page.on('pageerror',e=>errors.push(e.message));await page.goto('http://127.0.0.1:8765/aero-world/showroom-capture.html');
await page.waitForFunction(()=>!!window.__showroom);
await page.locator('#jar').setInputFiles(process.env.VANILLA_JAR);await page.waitForFunction(()=>window.__assetReady===true,{},{timeout:90000});
const ids=await page.evaluate(()=>window.__showroom.ids),report=[];
for(const id of ids)for(let angle=0;angle<4;angle++){
const result=await page.evaluate(([id,i])=>window.__showroom.draw(id,i),[id,angle]);
report.push({id,angle,...result});console.log(id,angle,JSON.stringify(result));
assert.deepEqual(result.missing,[],'Missing original models: '+id);assert.ok(result.textured>20&&result.textured===result.instances);
await page.screenshot({path:output+'/'+id+'-'+angle+'.png'});
}
fs.writeFileSync('showroom-qa/render-report.json',JSON.stringify(report,null,2));assert.deepEqual(errors,[]);
await page.close();
console.log('PASS original texture renders for all 12 angles');
}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1;});
