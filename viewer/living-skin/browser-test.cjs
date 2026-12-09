const {chromium}=require('playwright-core'),assert=require('node:assert/strict'),fs=require('node:fs');
(async()=>{const browser=await chromium.launch({channel:'chrome',headless:true,args:['--no-sandbox','--use-angle=swiftshader','--enable-unsafe-swiftshader']});
try{
 const p=await browser.newPage({viewport:{width:1100,height:900}});const errors=[],bad=[];p.on('pageerror',e=>errors.push(e.message));p.on('response',r=>{if(r.status()>=400&&r.url().includes('/living-skin/')&&!r.url().endsWith('favicon.ico'))bad.push(r.url());});
 await p.goto('http://127.0.0.1:8766/living-skin/');await p.waitForFunction(()=>window.__livingSkinQA?.().loaded&&window.__livingSkinQA().rendered>0);
 await p.locator('#play').click();const get=()=>p.evaluate(()=>document.querySelector('#detail').toDataURL());
 const frames=new Set();for(let t=0;t<240;t+=15){await p.locator('#time').fill(String(t));await p.waitForFunction(n=>window.__livingSkinQA().frame===n,t);frames.add(await get());}
 assert.ok(frames.size>3,'animated face must actually change');
 let st=await p.evaluate(()=>window.__livingSkinQA());assert.equal(st.meshes,12);assert.equal(st.outer,6);assert.ok(st.rendered>0);
 await p.locator('#outer').uncheck();await p.waitForFunction(()=>window.__livingSkinQA().outer===0);await p.locator('#outer').check();
 await p.locator('#original').check();await p.waitForTimeout(100);const original=await get();await p.locator('#time').fill('123');await p.waitForTimeout(100);assert.equal(await get(),original,'original mode must stay unchanged');
 await p.locator('#original').uncheck();fs.mkdirSync('living-skin-qa',{recursive:true});
 for(let i=0;i<6;i++){await p.locator('#skin').selectOption({index:i});await p.waitForFunction(n=>window.__livingSkinQA().loaded&&window.__livingSkinQA().skin===n,i);await p.locator(i===3?'#back':'#front').click();await p.locator('#time').fill('50');await p.waitForTimeout(200);await p.screenshot({path:'living-skin-qa/model-'+i+'.png'});}
 await p.locator('#corpusFile').setInputFiles('/tmp/living-skin-fixture-preview.zip');
 await p.waitForFunction(()=>window.__livingSkinQA?.().local&&window.__livingSkinQA().loaded&&window.__livingSkinQA().corpusSize===2);
 assert.equal((await p.evaluate(()=>window.__livingSkinQA())).patches,2);
 const localFrames=new Set();for(let t=0;t<240;t+=15){await p.locator('#time').fill(String(t));await p.waitForFunction(n=>window.__livingSkinQA().frame===n,t);localFrames.add(await get());}
 assert.ok(localFrames.size>3,'local Java patches must animate');
 await p.locator('#nextSkin').click();await p.waitForFunction(()=>window.__livingSkinQA().loaded&&window.__livingSkinQA().corpusId===1);assert.equal((await p.evaluate(()=>window.__livingSkinQA())).patches,0);
 await p.locator('#corpusFilter').selectOption('animated');await p.waitForFunction(()=>window.__livingSkinQA().loaded&&window.__livingSkinQA().corpusId===0);
 await p.screenshot({path:'living-skin-qa/local-import.png'});
 await p.locator('#demoMode').click();await p.waitForFunction(()=>window.__livingSkinQA().loaded&&!window.__livingSkinQA().local);
 console.log('LIVING_SKIN_LOCAL_IMPORT_PASS actual Java patches, original-only fallback, filter, demo restore');
 await p.setViewportSize({width:390,height:844});await p.waitForTimeout(200);assert.ok(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),'mobile horizontal overflow');await p.screenshot({path:'living-skin-qa/mobile.png',fullPage:true});assert.deepEqual(errors,[]);assert.deepEqual(bad,[]);console.log('LIVING_SKIN_BROWSER_PASS 6 models, actual texture differences, original freeze, outer toggle, mobile and no resource errors');
}finally{await browser.close();}})().catch(e=>{console.error(e);process.exit(1);});
