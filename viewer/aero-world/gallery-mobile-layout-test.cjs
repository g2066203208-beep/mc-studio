const {chromium}=require('playwright-core'),assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const base='http://127.0.0.1:8765',out='showroom-qa/workspace';
(async()=>{const browser=await chromium.launch({channel:'chrome',headless:true,args:['--no-sandbox','--use-angle=swiftshader','--enable-unsafe-swiftshader']});try{
 const ctx=await browser.newContext({viewport:{width:390,height:844},deviceScaleFactor:1,hasTouch:true});
 const p=await ctx.newPage(),errors=[];p.on('pageerror',e=>errors.push(e.message));
 await p.route(base+'/minecraft-buildings/**',async r=>r.fulfill({response:await r.fetch({url:r.request().url().replace('/minecraft-buildings/','/aero-world/')})}));
 await p.route('https://raw.githubusercontent.com/**',r=>r.abort());await p.route('https://api.github.com/**',r=>r.abort());
 await p.goto(base+'/construction-preview/?view=model');await p.waitForFunction(()=>window.__workspace?.state.ready);
 const e=JSON.parse(fs.readFileSync('viewer/construction-preview/catalog.json'))[0];
 const check=async(label,selector,occlusion=true)=>{const result=await p.evaluate(({selector,occlusion})=>{
  const problems=[],viewport={w:innerWidth,h:innerHeight};const all=[...document.querySelectorAll(selector)];let checked=0;
  for(const el of all){const r=el.getBoundingClientRect(),style=getComputedStyle(el);
   if(!el.getClientRects().length||r.width<1||r.height<1||style.visibility==='hidden')continue;
   if(r.bottom<0||r.top>innerHeight)continue;
   const key=el.id||el.textContent.trim().slice(0,45)||el.className;
   if(r.left<-.5||r.right>innerWidth+.5||r.top<-.5||r.bottom>innerHeight+.5)problems.push({key,kind:'viewport',rect:r.toJSON()});
   if(el.scrollWidth>el.clientWidth+2)problems.push({key,kind:'horizontal content overflow',scroll:el.scrollWidth,width:el.clientWidth});
   if(occlusion&&el.matches('button,a.download,.mod-actions a')&&!el.disabled&&el.getAttribute('aria-disabled')!=='true'){
    const hit=document.elementFromPoint(r.x+r.width/2,r.y+r.height/2);
    if(!el.contains(hit))problems.push({key,kind:'occluded',by:hit?.id||hit?.className});
   }
   checked++;
  }
  if(document.documentElement.scrollWidth>innerWidth+1||document.documentElement.scrollHeight>innerHeight+1)problems.push({kind:'document overflow'});
  return {viewport,checked,problems};
 },{selector,occlusion});console.log('PIXEL_LAYOUT',label,JSON.stringify(result));assert.deepEqual(result.problems,[],label);assert.ok(result.checked>0);};
 for(const [width,height,label] of [[320,568,'320'],[360,640,'360'],[390,844,'390'],[430,932,'430'],[768,1024,'tablet'],[844,390,'landscape'],[1440,900,'desktop']]){
  await p.setViewportSize({width,height});await p.waitForTimeout(180);
  const mobile=width<1050;
  await check(label+'-collapsed','.top button,.brand,.model-head h1,.model-head p,#download,.section-row label,#layer,#layerValue,#viewToggle,#previewRevision,#previewRefresh,.mod-heading b,.mod-heading button');
  const buttons=await p.evaluate(()=>{const r=document.querySelector('#previewRevision').getBoundingClientRect(),b=document.querySelector('#previewRefresh').getBoundingClientRect();return{gap:b.left-r.right,buttonWidth:b.width,buttonHeight:b.height,stage:document.querySelector('#stage').getBoundingClientRect().height,shadow:getComputedStyle(document.querySelector('#previewRefresh')).boxShadow}});
  assert.ok(buttons.gap>=5,label+' revision label overlaps');assert.ok(buttons.buttonWidth>=88,label+' refresh too narrow');assert.ok(buttons.stage>=130,label+' canvas too small');assert.ok(buttons.shadow.includes('0px 3px'),label+' raised button missing');
  await p.screenshot({path:out+'/v6-'+label+'-preview.png'});
  if(mobile)await p.locator('#modToggle').click();
  await p.locator('#modList').waitFor({state:'visible'});
  const geometry=await p.evaluate(()=>{const list=document.querySelector('#modList'),cards=[...list.querySelectorAll('.mod-card')].map(x=>x.getBoundingClientRect().toJSON());return {cards,dir:getComputedStyle(list).flexDirection,scrollWidth:list.scrollWidth,clientWidth:list.clientWidth,scrollHeight:list.scrollHeight,clientHeight:list.clientHeight}});
  if(mobile){const bounds=await p.locator('#modPanel').boundingBox();assert.ok(bounds.width>=width-2&&bounds.height>=height-2,label+' resources not full-screen');}
  assert.equal(geometry.dir,'column');assert.ok(geometry.cards.length>=5);assert.ok(geometry.scrollWidth<=geometry.clientWidth+1);assert.ok(geometry.cards.every((r,i)=>!i||r.y>=geometry.cards[i-1].bottom-1),'Resource cards must be vertical');
  // Test each card after scrolling fully into view, including its actual buttons.
  for(const card of await p.locator('#modList .mod-card').all()){
   await card.scrollIntoViewIfNeeded();const result=await card.evaluate(el=>{const r=el.getBoundingClientRect(),list=el.parentElement.getBoundingClientRect();const problems=[];for(const a of el.querySelectorAll('a')){const b=a.getBoundingClientRect();if(b.left<r.left||b.right>r.right||a.scrollWidth>a.clientWidth+2)problems.push(a.textContent);if(b.top>=list.top&&b.bottom<=list.bottom&&a.getAttribute('aria-disabled')!=='true'){const hit=document.elementFromPoint(b.x+b.width/2,b.y+b.height/2);if(!a.contains(hit))problems.push('blocked '+a.textContent);}}return problems;});assert.deepEqual(result,[],label+' card buttons');
  }
  if(mobile){
   const list=p.locator('#modList');await list.evaluate(el=>el.scrollTop=0);await p.screenshot({path:out+'/v6-'+label+'-resources.png'});
   await list.evaluate(el=>el.scrollTop=el.scrollHeight);const bottom=await list.evaluate(el=>({atEnd:el.scrollTop+el.clientHeight>=el.scrollHeight-2,last:el.lastElementChild.getBoundingClientRect().bottom,limit:el.getBoundingClientRect().bottom}));assert.ok(bottom.atEnd&&bottom.last<=bottom.limit+2);
   await p.screenshot({path:out+'/v6-'+label+'-resources-bottom.png'});
   await p.locator('#modToggle').click();assert.equal(await p.locator('#modList').isVisible(),false);
  }
  await p.locator('#libraryOpen').click();assert.ok(await p.locator('#libraryDialog').isVisible());await check(label+'-library','#libraryDialog .panel-title,#libraryClose,#librarySummary');await p.locator('#libraryClose').click();
 }
 // Stress text wrapping with long real-language strings; keep production model data unchanged.
 await p.setViewportSize({width:320,height:568});await p.evaluate(()=>{document.querySelector('#previewRevision').textContent='保留当前版本 · 网络资源同步失败，请重新检查网络连接后刷新最新施工版本 0123456789abcdef';document.querySelector('#name').textContent='方块小镇 · 极长住宅施工预览名称与独立地块完整展示';});await check('long labels','#previewRevision,#previewRefresh,#name,#download,.model-head p');
 await p.locator('#modToggle').click();await p.evaluate(()=>{const c=document.querySelector('.mod-card');c.querySelector('h3').textContent='Yuushya-ExtremelyLongResourceNameWithoutAnySpaces-方块小镇测试';c.querySelector('.mod-meta').textContent='1.21.1-neoforge-abcdefghijklmnopqrstuvwxyz012345678901234567890 · 123.4 MB';});await p.locator('#modList').evaluate(el=>el.scrollTop=0);await p.screenshot({path:out+'/v6-long-labels.png'});assert.equal(await p.locator('#modList').evaluate(el=>el.scrollWidth<=el.clientWidth+1),true);
 await p.locator('#modToggle').click();await p.reload();await p.waitForFunction(()=>window.__workspace?.state.ready);
 await p.locator('#modFiles').setInputFiles(e.mods.map(m=>path.join(process.env.ORIGINAL_JARS,m.file)));await p.waitForFunction(()=>window.__workspace.state.ready&&window.__workspace.state.report.missing===0,null,{timeout:120000});
 await p.setViewportSize({width:390,height:844});await p.locator('#modToggle').click();await p.screenshot({path:out+'/v6-loaded-resources.png'});assert.equal(await p.locator('.get-mod.stored').count(),e.mods.length);await p.locator('#modToggle').click();await p.screenshot({path:out+'/v6-loaded-preview.png'});
 assert.deepEqual(errors,[]);console.log('PASS responsive pixel UI: seven viewports, no label/button overlaps, real vertical resource list, long labels, stored/missing states and raised buttons');await ctx.close();
}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
