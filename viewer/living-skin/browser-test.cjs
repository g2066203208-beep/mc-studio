const {chromium}=require('playwright-core'),assert=require('node:assert/strict'),fs=require('node:fs');
(async()=>{const browser=await chromium.launch({channel:'chrome',headless:true,args:['--no-sandbox','--use-angle=swiftshader','--enable-unsafe-swiftshader']});
try{
 const p=await browser.newPage({viewport:{width:1100,height:900}});const errors=[],bad=[];p.on('pageerror',e=>errors.push(e.message));p.on('response',r=>{if(r.status()>=400&&r.url().includes('/living-skin/')&&!r.url().endsWith('favicon.ico'))bad.push(r.url());});
 await p.goto('http://127.0.0.1:8766/living-skin/?demo=1');await p.waitForFunction(()=>window.__livingSkinQA?.().loaded&&window.__livingSkinQA().rendered>0);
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
 await p.goto('http://127.0.0.1:8766/living-skin/?view=lab');
 await p.waitForFunction(()=>window.__livingSkinQA?.().loaded&&window.__livingSkinQA().corpusSize===2985&&window.__livingSkinQA().corpusId===0);
 assert.equal(await p.locator('#corpusSkin option').count(),2985);
 await p.waitForFunction(()=>document.querySelectorAll('#galleryGrid .skin-card').length===48);
 await p.waitForFunction(()=>{const c=document.querySelector('#galleryGrid canvas');return c&&c.getContext('2d').getImageData(0,0,16,32).data.some(n=>n!==0);});
 await p.locator('#galleryNext').click();assert.equal(await p.locator('#galleryGrid .skin-card').first().getAttribute('data-skin-id'),'48');
 await p.locator('#gallerySearch').fill('2984');await p.locator('#galleryGrid .skin-card').click();await p.waitForFunction(()=>window.__livingSkinQA().loaded&&window.__livingSkinQA().corpusId===2984);
 await p.locator('#gallerySearch').fill('0');await p.locator('#galleryGrid .skin-card').click();await p.waitForFunction(()=>window.__livingSkinQA().loaded&&window.__livingSkinQA().corpusId===0);
 await p.locator('#gallerySearch').fill('');await p.locator('#play').click();
 const publicFrames=new Set();for(let t=0;t<240;t+=15){await p.locator('#time').fill(String(t));await p.waitForFunction(n=>window.__livingSkinQA().frame===n,t);publicFrames.add(await get());}
 assert.ok(publicFrames.size>3,'public Java patch changes');
 await p.locator('#corpusFilter').selectOption('animated');assert.ok(await p.locator('#corpusSkin option').count()>=178);
 await p.locator('#corpusJump').fill('2984');await p.locator('#jumpSkin').click();await p.waitForFunction(()=>window.__livingSkinQA().loaded&&window.__livingSkinQA().corpusId===2984);
 assert.equal(await p.locator('#corpusSkin option').count(),2985);await p.screenshot({path:'living-skin-qa/public-last.png'});
 await p.locator('#corpusJump').fill('0');await p.locator('#jumpSkin').click();await p.waitForFunction(()=>window.__livingSkinQA().loaded&&window.__livingSkinQA().corpusId===0);
 await p.screenshot({path:'living-skin-qa/public-corpus.png'});
 console.log('PUBLIC_CORPUS_BROWSER_PASS 2985 entries, at least 178 animated, jump first and last, texture motion');
 await p.setViewportSize({width:390,height:844});await p.waitForTimeout(200);assert.ok(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),'mobile horizontal overflow');await p.screenshot({path:'living-skin-qa/mobile.png',fullPage:true});assert.deepEqual(errors,[]);assert.deepEqual(bad,[]);console.log('LIVING_SKIN_BROWSER_PASS 6 models, actual texture differences, original freeze, outer toggle, mobile and no resource errors');
 const phone=await browser.newContext({viewport:{width:390,height:844},isMobile:true,hasTouch:true,deviceScaleFactor:2,acceptDownloads:true});const f=await phone.newPage();const fe=[];f.on('pageerror',e=>fe.push(e.message));
 await f.goto('http://127.0.0.1:8766/living-skin/');await f.waitForFunction(()=>window.__feedQA?.().eligible.length>1&&window.__livingSkinQA?.().loaded);assert.equal(await f.locator('#feedUI').isVisible(),true);
 const catalog=await f.evaluate(()=>window.__feedQA());const [first,second]=catalog.eligible,last=catalog.eligible.at(-1);assert.ok(catalog.eligible.length>=178&&catalog.eligible.length<=2985);assert.ok(catalog.special.length>0);
 const waitId=id=>f.waitForFunction(n=>window.__feedQA().current===n&&window.__livingSkinQA()?.loaded&&window.__livingSkinQA().corpusId===n,id);
 const client=await phone.newCDPSession(f);async function swipe(selector,up){const r=await f.locator(selector).boundingBox(),x=r.x+r.width*.5,y=r.y+r.height*(up?.75:.25),end=r.y+r.height*(up?.25:.75);await client.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:[{x,y}]});for(let i=1;i<=6;i++)await client.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:[{x,y:y+(end-y)*i/6}]});await client.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});}
 const cam=await f.evaluate(()=>window.__livingSkinQA().camera);await swipe('#model',true);await f.waitForTimeout(400);assert.equal(await f.evaluate(()=>window.__feedQA().current),first);assert.notDeepEqual(await f.evaluate(()=>window.__livingSkinQA().camera),cam);
 async function tapAt(x,y){await client.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:[{x,y}]});await client.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});}
 const tapY=290,leftX=95,rightX=285;
 await tapAt(rightX,tapY);await f.waitForTimeout(400);assert.equal(await f.evaluate(()=>window.__feedQA().current),first,'single tap must not change skin');
 await tapAt(leftX,tapY);await tapAt(leftX,tapY);await tapAt(rightX,tapY);await tapAt(rightX,tapY);await f.waitForTimeout(400);assert.equal(await f.evaluate(()=>window.__feedQA().current),first,'all canvas taps including double taps must leave skin unchanged');
 await swipe('#feedSwipe .swipe-grip',true);await waitId(second);await f.waitForTimeout(350);await f.locator('#feedStar').tap();
 const prePinch=await f.evaluate(()=>window.__livingSkinQA().camera);await client.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:[{x:160,y:330,id:0},{x:230,y:330,id:1}]});await client.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:[{x:120,y:330,id:0},{x:270,y:330,id:1}]});await client.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});await f.waitForTimeout(400);assert.equal(await f.evaluate(()=>window.__feedQA().current),second);assert.notDeepEqual(await f.evaluate(()=>window.__livingSkinQA().camera),prePinch,'pinch zoom must work');
 await swipe('#feedSwipe .swipe-grip',false);await waitId(first);await f.waitForTimeout(350);await f.locator('#feedStar').tap();await f.locator('#feedDown').tap();await waitId(second);await f.waitForTimeout(350);await f.locator('#feedUp').tap();await waitId(first);await f.waitForTimeout(350);
 await f.locator('#feedSaved').tap();assert.equal(await f.locator('#feedStrip button').count(),2);await f.locator('#feedExport').tap();assert.equal(await f.locator('#feedExportText').inputValue(),first+', '+second);const dl=f.waitForEvent('download');await f.locator('#feedDownload').tap();assert.equal((await dl).suggestedFilename(),'living-skin-favorites-corpus-v1.txt');await f.locator('#feedClose').tap();
 await f.reload();await waitId(first);assert.equal(await f.locator('#feedSavedCount').innerText(),'2');await f.locator('#feedSaved').tap();await f.locator('#feedStrip button[data-id="'+second+'"]').tap();await waitId(second);await f.locator('#feedStar').tap();assert.equal(await f.locator('#feedSavedCount').innerText(),'1');
 await f.locator('#feedSpecial').tap();await waitId(catalog.special[0]);assert.ok((await f.evaluate(()=>window.__feedQA().ids)).every(id=>catalog.special.includes(id)));
 await f.locator('#feedJumpOpen').tap();const excluded=Array.from({length:2985},(_,i)=>i).find(id=>!catalog.eligible.includes(id));await f.locator('#feedJumpInput').fill(String(excluded));await f.locator('#feedJumpForm button').tap();assert.equal(await f.locator('#feedPanel').isVisible(),true);await f.locator('#feedJumpInput').fill(String(last));await f.locator('#feedJumpForm button').tap();await waitId(last);assert.equal(await f.locator('#feedDown').isDisabled(),true);
 const zones=await f.evaluate(()=>{const r=document.getElementById('model').getBoundingClientRect(),y=innerHeight*.35;return {rect:[r.x,r.y,r.width,r.height],viewport:[innerWidth,innerHeight],hits:[32,innerWidth/2,innerWidth-32].map(x=>document.elementFromPoint(x,y)?.id)};});assert.deepEqual(zones.rect,[0,0,...zones.viewport]);assert.equal(zones.hits[0],'model');assert.equal(zones.hits[1],'model');const railRect=await f.locator('#feedSwipe').boundingBox();assert.ok(railRect.x>390*.65&&railRect.x+railRect.width<=390);assert.ok(await f.evaluate(()=>{const r=document.querySelector('#feedSwipe').getBoundingClientRect();return !!document.elementFromPoint(r.x+r.width/2,r.y+r.height/2)?.closest('#feedSwipe');}));
 for(const [width,height] of [[320,568],[360,800],[393,852],[430,932]]){await f.setViewportSize({width,height});await f.waitForTimeout(100);assert.ok(await f.evaluate(()=>{const r=document.getElementById('model').getBoundingClientRect();const top=document.getElementById('feedExport').getBoundingClientRect();return r.width===innerWidth&&r.height===innerHeight&&top.right<=innerWidth&&document.documentElement.scrollWidth<=innerWidth;}),'phone viewport '+width+'x'+height);}
 await f.setViewportSize({width:390,height:844});await f.waitForTimeout(150);
 assert.ok(await f.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));await f.screenshot({path:'living-skin-qa/mobile-feed.png'});await f.locator('#feedExport').tap();assert.equal(await f.locator('#feedExportText').inputValue(),String(first));await f.screenshot({path:'living-skin-qa/mobile-export.png'});assert.deepEqual(fe,[]);await phone.close();
 const desk=await browser.newPage({viewport:{width:1280,height:800}});await desk.goto('http://127.0.0.1:8766/living-skin/');await desk.waitForFunction(()=>window.__feedQA?.().eligible.length>20&&window.__livingSkinQA?.().loaded);
 const strip=desk.locator('#feedStrip'),dqa=await desk.evaluate(()=>window.__feedQA());assert.equal(await strip.locator('button').count(),dqa.eligible.length);
 const cameraBefore=await desk.evaluate(()=>window.__livingSkinQA().camera);
 await strip.hover();await desk.mouse.wheel(0,700);await desk.waitForFunction(()=>document.querySelector('#feedStrip').scrollLeft>300);assert.equal(await desk.evaluate(()=>window.__feedQA().current),dqa.current);assert.deepEqual(await desk.evaluate(()=>window.__livingSkinQA().camera),cameraBefore);
 await desk.mouse.wheel(0,-700);await desk.waitForFunction(()=>document.querySelector('#feedStrip').scrollLeft<50);
 await strip.evaluate(el=>el.scrollLeft=el.scrollWidth);const lastDesktop=dqa.eligible.at(-1);await strip.locator('button[data-id="'+lastDesktop+'"]').click();await desk.waitForFunction(n=>window.__feedQA().current===n&&window.__livingSkinQA()?.loaded&&window.__livingSkinQA().corpusId===n,lastDesktop);
 await desk.screenshot({path:'living-skin-qa/desktop-filmstrip.png'});await desk.close();
 const review=await browser.newPage({viewport:{width:1100,height:800}});await review.goto('http://127.0.0.1:8766/living-skin/?view=feed&review=1&v=11');await review.waitForFunction(()=>window.__feedQA?.().eligible.length>=2000&&window.__livingSkinQA?.().loaded,{},{timeout:60000});const reviewCount=await review.evaluate(()=>window.__feedQA().eligible.length);assert.ok(reviewCount>=2000);assert.match(await review.locator('#feedCount').innerText(),/动态草稿/);assert.equal(await review.locator('#feedStrip button').count(),reviewCount);await review.screenshot({path:'living-skin-qa/full-review.png'});await review.close();console.log('FULL_REVIEW_BROWSER_PASS',reviewCount);
console.log('DESKTOP_FILMSTRIP_PASS all eligible skins, bidirectional wheel scrolling, camera isolation, last skin selectable');
 console.log('MOBILE_RIGHT_SINGLE_SWIPE_PASS full viewport WebGL, right swipe and single tap both directions, canvas taps do not navigate, orbit and pinch isolation, favorites and export');
}finally{await browser.close();}})().catch(e=>{console.error(e);process.exit(1);});
