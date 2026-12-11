const {chromium}=require('playwright-core');
const fs=require('fs'),assert=require('node:assert/strict');
(async()=>{
 const browser=await chromium.launch({executablePath:process.env.CHROME_BIN||'/usr/bin/google-chrome',headless:true,args:['--no-sandbox','--disable-dev-shm-usage','--enable-webgl','--use-angle=swiftshader','--enable-unsafe-swiftshader']});
 const errors=[];
 fs.mkdirSync('werewolf-qa',{recursive:true});
 for(const [label,viewport] of [['desktop',{width:1280,height:900}],['mobile',{width:390,height:844}]]){
  const page=await browser.newPage({viewport,deviceScaleFactor:1,hasTouch:label==='mobile',isMobile:label==='mobile'});
  page.on('pageerror',e=>{errors.push(e.message);console.error('BROWSER_PAGE_ERROR',e.stack||e.message);});page.on('response',r=>{if(r.status()>=400)errors.push(r.status()+' '+r.url())});
  await page.goto((process.env.WEREWOLF_URL||'http://127.0.0.1:8768/werewolf/'),{waitUntil:'networkidle',timeout:90000});
  try{await page.waitForFunction(()=>window.werewolfQA?.renderer.info.render.triangles>100||document.querySelector('#error')?.textContent,null,{timeout:20000});
  assert(await page.evaluate(()=>!!window.werewolfQA?.renderer.info.render.triangles),'initialization '+await page.locator('#error').textContent());
  }catch(e){await page.screenshot({path:'werewolf-qa/'+label+'-startup-failure.png'});fs.writeFileSync('werewolf-qa/'+label+'-startup-errors.json',JSON.stringify({errors,html:await page.content()},null,2));throw e;}
  const info=await page.evaluate(()=>({parts:werewolfQA.parts,joints:werewolfQA.joints,triangles:werewolfQA.renderer.info.render.triangles,eyes:werewolfQA.eyes.length}));
  assert.equal(info.parts,130);assert.equal(info.joints,26);assert.equal(info.eyes,2);assert(info.triangles>300);const clip=await page.evaluate(()=>werewolfQA.clipStats);assert(clip.removedPolygons>0);console.log('WEREWOLF_CLIP',clip);
  await page.locator('#motion').click();await page.locator('[data-view=front]').click();await page.waitForTimeout(600);
  await page.locator('#canvas').screenshot({path:'werewolf-qa/'+label+'-front.png'});
  const art=await page.evaluate(()=>{const a=werewolfQA.atlas,d=a.getContext('2d').getImageData(0,0,a.width,a.height).data,colors=new Set();for(let i=0;i<d.length;i+=4)colors.add((d[i]<<16)|(d[i+1]<<8)|d[i+2]);return {width:a.width,height:a.height,colors:colors.size,png:a.toDataURL('image/png').split(',')[1]};});
  assert.equal(art.width,1024);assert.equal(art.height,1024);assert(art.colors>=55,'distinct painted ramp tones');
  fs.writeFileSync('werewolf-qa/'+label+'-atlas.png',Buffer.from(art.png,'base64'));
  await page.locator('#closeup').click();await page.waitForTimeout(350);
  await page.screenshot({path:'werewolf-qa/'+label+'-face-closeup.png'});
  await page.locator('#raw').click();await page.waitForTimeout(250);
  await page.screenshot({path:'werewolf-qa/'+label+'-face-unlit.png'});
  await page.locator('#raw').click();await page.locator('[data-view=front]').click();await page.waitForTimeout(250);
  const initial=await page.evaluate(()=>werewolfQA.signature);
  await page.locator('#canvas').hover({position:{x:30,y:70}});await page.waitForTimeout(300);
  assert.notEqual(await page.evaluate(()=>werewolfQA.signature),initial,'gaze pixels change');
  await page.locator('[data-expr=sleep]').click();await page.waitForTimeout(300);
  assert(await page.evaluate(()=>werewolfQA.blinkValue)>.85,'closed eyelids');
  await page.screenshot({path:'werewolf-qa/'+label+'-closed.png'});
  await page.locator('[data-expr=surprise]').click();await page.waitForTimeout(800);
  assert(await page.evaluate(()=>werewolfQA.jawValue)>18,'actual moving jaw');
  await page.screenshot({path:'werewolf-qa/'+label+'-surprise.png'});
  await page.locator('[data-expr=idle]').click();await page.locator('#talk').click();await page.waitForTimeout(150);
  const jaws=[];for(let i=0;i<9;i++){jaws.push(await page.evaluate(()=>werewolfQA.jawValue));await page.waitForTimeout(120);}
  assert(Math.max(...jaws)-Math.min(...jaws)>2,'talk jaw movement');
  await page.locator('#talk').click();await page.locator('[data-view=side]').click();await page.waitForTimeout(300);await page.screenshot({path:'werewolf-qa/'+label+'-side.png'});
  await page.evaluate(()=>{partEditor.pickPart('fringe lock 0');partEditor.setPartRotation(0,20);partEditor.setPartRotation(1,32);partEditor.setPartRotation(2,-17);});
  const rotation=await page.evaluate(()=>partEditor.namedMeshes['fringe lock 0'].userData.part.rot);
  assert.deepEqual(rotation,[20,32,-17]);
  await page.evaluate(()=>document.querySelector('#part-reset').click());
  await page.evaluate(()=>document.querySelector('#part-hide').click());
  await page.locator('[data-view=back]').click();await page.waitForTimeout(300);
  await page.locator('#canvas').screenshot({path:'werewolf-qa/'+label+'-back.png'});const camera=await page.evaluate(()=>werewolfQA.camera.position.z);assert(camera<0,'back view');
  await page.close();console.log('WEREWOLF_BROWSER_PASS',label,info,jaws);

  const warden=await browser.newPage({viewport,deviceScaleFactor:1,hasTouch:label==='mobile',isMobile:label==='mobile'});
  warden.on('pageerror',e=>errors.push(e.message));warden.on('response',r=>{if(r.status()>=400)errors.push(r.status()+' '+r.url())});
  const wardenUrl=new URL(process.env.WEREWOLF_URL||'http://127.0.0.1:8768/werewolf/');wardenUrl.searchParams.set('character','warden');
  await warden.goto(wardenUrl.href,{waitUntil:'networkidle',timeout:90000});
  await warden.waitForFunction(()=>window.wardenQA?.renderer.info.render.triangles>500,null,{timeout:20000});
  const infoW=await warden.evaluate(()=>({meshes:wardenQA.meshCount,joints:Object.keys(wardenQA.joints).length,triangles:wardenQA.renderer.info.render.triangles,guardians:wardenQA.guardians.length}));
  assert(infoW.meshes>300);assert.match(await warden.locator('h1').textContent(),/V2/);assert(await warden.evaluate(()=>wardenQA.pieces.some(p=>p.name.startsWith('sensor crown pixel'))&&wardenQA.pieces.some(p=>p.name.startsWith('ochre shield'))&&wardenQA.pieces.some(p=>p.name==='fringe central cyan mark')));assert(infoW.joints>15);assert(infoW.triangles>1000);assert.equal(infoW.guardians,2);
  await warden.locator('[data-view=front]').click();await warden.waitForTimeout(300);await warden.locator('#canvas').screenshot({path:'werewolf-qa/'+label+'-warden-front.png'});
  const before=await warden.evaluate(()=>wardenQA.guardians[0].position.y);await warden.waitForTimeout(600);assert.notEqual(await warden.evaluate(()=>wardenQA.guardians[0].position.y),before,'guardian animates');
  await warden.locator('[data-view=side]').click();await warden.waitForTimeout(300);await warden.locator('#canvas').screenshot({path:'werewolf-qa/'+label+'-warden-side.png'});
  await warden.locator('[data-view=back]').click();await warden.waitForTimeout(300);assert(await warden.evaluate(()=>wardenQA.camera.position.z)<0);await warden.locator('#canvas').screenshot({path:'werewolf-qa/'+label+'-warden-back.png'});
  await warden.locator('#closeup').click();await warden.locator('[data-expr=sleep]').click();await warden.waitForTimeout(200);assert(await warden.evaluate(()=>wardenQA.lids.every(l=>l.visible)));await warden.locator('#canvas').screenshot({path:'werewolf-qa/'+label+'-warden-face.png'});
  await warden.getByRole('button',{name:'巨手显隐'}).click();assert(await warden.evaluate(()=>wardenQA.guardians.every(g=>!g.visible)));
  await warden.close();console.log('WARDEN_BROWSER_PASS',label,infoW);
  const v3=await browser.newPage({viewport,deviceScaleFactor:1,hasTouch:label==='mobile',isMobile:label==='mobile'});
  v3.on('pageerror',e=>errors.push(e.message));
  await v3.goto(new URL('warden-v3.html',wardenUrl).href,{waitUntil:'networkidle',timeout:90000});
  await v3.waitForFunction(()=>window.modelReady===true&&window.modelTriangles===5844,null,{timeout:20000});
  const cv=v3.locator('#view');await v3.locator('[data-a="0"]').click();await v3.waitForTimeout(250);
  const front=await cv.screenshot({path:'werewolf-qa/'+label+'-warden-v3-front.png'});
  await v3.locator('[data-a="180"]').click();await v3.waitForTimeout(250);
  const back=await cv.screenshot({path:'werewolf-qa/'+label+'-warden-v3-back.png'});
  assert.notEqual(front.toString('base64'),back.toString('base64'),'V3 front and rear mesh must render differently');
  await v3.locator('#head').click();await v3.waitForTimeout(250);await cv.screenshot({path:'werewolf-qa/'+label+'-warden-v3-head.png'});
  await v3.close();console.log('WARDEN_V3_BROWSER_PASS',label,5844);

 }
 await browser.close();assert.deepEqual(errors,[]);
})().catch(e=>{console.error(e);process.exit(1)});
