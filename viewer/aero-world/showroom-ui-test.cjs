const {chromium}=require('playwright-core'),assert=require('node:assert/strict');
(async()=>{const browser=await chromium.launch({channel:'chrome',headless:true,args:['--no-sandbox']});
try{for(const [w,h,label] of [[1440,900,'desktop'],[390,844,'mobile'],[320,640,'small-mobile']]){
const p=await browser.newPage({viewport:{width:w,height:h},isMobile:w<700,hasTouch:w<700,deviceScaleFactor:1,acceptDownloads:true});const errors=[];p.on('pageerror',e=>errors.push(e.message));
await p.goto('http://127.0.0.1:8765/aero-world/builder.html?from=paperchalk');
await p.waitForFunction(()=>document.querySelectorAll('.card').length===4&&[...document.querySelectorAll('.card img')].every(i=>i.complete&&i.naturalWidth>0));
assert.ok(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));await p.screenshot({path:'showroom-qa/'+label+'-catalog.png',fullPage:true});
await p.locator('[data-filter="商业"]').click();assert.equal(await p.locator('.card').count(),1);
await p.locator('.card').click();assert.equal(await p.locator('#detailName').textContent(),'工业街角工坊');
await p.locator('#next').click();await p.waitForFunction(()=>document.querySelector('#hero').complete&&document.querySelector('#hero').naturalWidth>0);
await p.getByRole('button',{name:'室内',exact:true}).click();await p.waitForFunction(()=>document.querySelector('#hero').complete&&document.querySelector('#hero').naturalWidth>0);await p.screenshot({path:'showroom-qa/'+label+'-detail.png'});
const dl=p.waitForEvent('download');await p.locator('#download').click();assert.equal((await dl).suggestedFilename(),'workshop.nbt');
await p.locator('#close').click();await p.locator('[data-filter="all"]').click();await p.locator('#search').fill('老公寓');assert.equal(await p.locator('.card').count(),1);await p.locator('.card').click();await p.waitForFunction(()=>document.querySelector('#structureInfo').textContent.includes('DataVersion'));assert.ok((await p.locator('#structureInfo').textContent()).includes('27 个方块实体'));await p.locator('#close').click();assert.equal(await p.locator('#detail').evaluate(d=>d.open),false);assert.deepEqual(errors,[]);await p.close();
}console.log('PASS desktop and mobile catalog, image angles, filter, details and template download');}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1;});
