const { chromium } = require('playwright-core');
(async()=>{
 const url=process.argv[2]||'http://127.0.0.1:8791/ellen-fbx/';
 const browser=await chromium.launch({executablePath:process.env.CHROME_BIN||'/usr/bin/google-chrome',headless:true,args:['--no-sandbox','--disable-dev-shm-usage','--use-gl=angle','--use-angle=swiftshader','--enable-webgl','--ignore-gpu-blocklist']});
 const page=await browser.newPage({viewport:{width:1440,height:960},deviceScaleFactor:1});
 const errors=[];page.on('pageerror',e=>errors.push(e.message));
 page.on('console',m=>{if(m.type()==='error')errors.push(m.text())});
 const response=await page.goto(url,{waitUntil:'networkidle',timeout:90000});
 if(!response||response.status()!==200)throw new Error('Ellen route HTTP status '+(response&&response.status()));
 await page.waitForFunction(()=>window.__ellenViewerReady===true,null,{timeout:30000});
 const result=await page.evaluate(()=>{
  const canvas=document.querySelector('#view');
  const gl=canvas&&(canvas.getContext('webgl2')||canvas.getContext('webgl'));
  return {title:document.title,canvas:!!canvas,canvasSize:[canvas?.clientWidth,canvas?.clientHeight],webgl:!!gl,overlayVisible:!document.querySelector('#overlay').classList.contains('hidden'),fileInput:document.querySelector('#file')?.accept,chooseButton:!!document.querySelector('#choose'),status:document.querySelector('#status')?.textContent};
 });
 if(!result.canvas||!result.webgl||result.canvasSize.some(n=>!n)||!result.overlayVisible||!result.fileInput.includes('.fbx'))throw new Error('Viewer smoke assertions failed: '+JSON.stringify(result));
 if(errors.length)throw new Error('Browser console errors: '+errors.join(' | '));
 await page.screenshot({path:process.env.ELLEN_SCREENSHOT||'/tmp/ellen-desktop.png',fullPage:true});
 await page.setViewportSize({width:390,height:844});
 await page.screenshot({path:'/tmp/ellen-mobile.png',fullPage:true});
 const mobile=await page.evaluate(()=>({width:innerWidth,scroll:document.documentElement.scrollWidth,canvas:document.querySelector('#view').clientWidth}));
 if(mobile.scroll>mobile.width||mobile.canvas<300)throw new Error('Mobile overflow '+JSON.stringify(mobile));
 console.log('ELLEN_BROWSER_SMOKE_PASS',JSON.stringify(result));
 await browser.close();
})().catch(e=>{console.error(e);process.exit(1)});
