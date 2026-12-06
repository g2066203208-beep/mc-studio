const {chromium}=require('playwright-core'),fs=require('node:fs'),path=require('node:path'),crypto=require('node:crypto'),assert=require('node:assert/strict');
const dir=process.env.BLUEPRINT_DIR,rows=fs.readdirSync(dir).filter(f=>/^[a-z0-9][a-z0-9_-]*\.nbt$/.test(f)).map(name=>{const bytes=fs.readFileSync(path.join(dir,name));return {name,type:'file',size:bytes.length,sha:crypto.createHash('sha1').update('blob '+bytes.length+'\0').update(bytes).digest('hex')}});
(async()=>{const browser=await chromium.launch({channel:'chrome',headless:true,args:['--no-sandbox','--use-angle=swiftshader','--enable-unsafe-swiftshader']});try{
const p=await browser.newPage({viewport:{width:1600,height:1000},deviceScaleFactor:1});const errors=[];p.on('pageerror',e=>errors.push(e.message));
const head={'access-control-allow-origin':'*'};await p.route('https://api.github.com/**',r=>r.fulfill({status:200,headers:head,json:rows}));
await p.route('https://raw.githubusercontent.com/g2066203208-beep/mc-studio/construction-library/blueprints/**',r=>{const name=new URL(r.request().url()).pathname.split('/').pop();const row=rows.find(x=>x.name===name);return row?r.fulfill({status:200,headers:head,body:fs.readFileSync(path.join(dir,name))}):r.abort();});
await p.goto('https://g2066203208-beep.github.io/mc-studio/construction-preview/?id=residence',{waitUntil:'domcontentloaded'});await p.waitForFunction(()=>window.__workspace?.state.ready,null,{timeout:90000});
await p.addStyleTag({content:'#stage{width:768px!important;height:576px!important;flex:none!important;border:0!important;box-shadow:none!important}.viewer{align-items:flex-start}#loading{display:none!important}'});
const selected=process.env.COVER_IDS?new Set(process.env.COVER_IDS.split(',')):null;
for(const row of rows){const id=row.name.slice(0,-4);if(selected&&!selected.has(id))continue;
 await p.locator('#constructionPicker').selectOption(id);await p.waitForFunction(id=>window.__workspace?.state.id===id&&window.__workspace.state.ready,id,{timeout:90000});
 const names=await p.evaluate(()=>[...document.querySelectorAll('#modList .mod-card')].map(c=>c.dataset.file).filter(Boolean));
 // Load pinned originals through the existing support library uploader.
 const lock=JSON.parse(fs.readFileSync('viewer/aero-world/pack-lock.json'));
 const jars=lock.jars.filter(j=>j.mods.some(m=>['yuushya','kaleidoscope_cookery','kaleidoscope_tavern','create','createdeco','farmersdelight','copycats','framedblocks','aeronautics','simulated','offroad'].includes(m))).map(j=>path.join(process.env.ORIGINAL_JARS,j.name)).filter(f=>fs.existsSync(f));
 // Use the full locked library when required, while each scene loads only its required files.
 const all=fs.readdirSync(process.env.ORIGINAL_JARS).filter(n=>n.endsWith('.jar')&&!n.startsWith('minecraft-')).map(n=>path.join(process.env.ORIGINAL_JARS,n));
 await p.locator('#modFiles').setInputFiles(all);await p.waitForFunction(()=>window.__workspace.state.ready&&window.__workspace.state.report.missing===0,null,{timeout:180000});
 await p.locator('#viewToggle').click();await p.locator('#reset').click();await p.locator('#viewClose').click();await p.waitForTimeout(300);
 await p.locator('#canvas').screenshot({path:path.join(dir,id+'.png')});const count=await p.evaluate(()=>window.__workspace.state.report.count);const file=path.join(dir,id+'.json');let meta={};if(fs.existsSync(file))meta=JSON.parse(fs.readFileSync(file));meta.coverRevision=row.sha;meta.count=count;fs.writeFileSync(file,JSON.stringify(meta,null,2));
 if(id==='small_restaurant'){await p.locator('#layer').fill('3');await p.waitForTimeout(150);await p.locator('#canvas').screenshot({path:'showroom-qa/restaurant/interior.png'});await p.locator('#viewToggle').click();await p.locator('#top').click();await p.locator('#viewClose').click();await p.waitForTimeout(150);await p.locator('#canvas').screenshot({path:'showroom-qa/restaurant/plan.png'});}
 console.log('COVER_EXACT_NBT',id,row.sha,count);
}
assert.deepEqual(errors,[]);
}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
