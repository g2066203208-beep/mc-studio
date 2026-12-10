import * as THREE from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
const $=id=>document.getElementById(id);
const feedMode=document.documentElement.classList.contains("feed");
const canvas=$('model'),renderer=new THREE.WebGLRenderer({canvas,antialias:true,alpha:false});
renderer.setPixelRatio(Math.min(devicePixelRatio,2));renderer.outputColorSpace=THREE.SRGBColorSpace;
const scene=new THREE.Scene();scene.background=new THREE.Color(0x263643);
const camera=new THREE.PerspectiveCamera(34,1,.1,300);
const controls=new OrbitControls(camera,canvas);controls.enableDamping=true;controls.target.set(0,16,0);controls.minDistance=10;controls.maxDistance=120;
camera.position.set(28,23,65);controls.update();if(feedMode){controls.target.set(0,12,0);camera.position.set(0,14,68);controls.update();controls.enablePan=false;}
scene.add(new THREE.HemisphereLight(0xffffff,0x6c8495,2.1));
const floor=new THREE.GridHelper(64,16,0x627a85,0x3b525f);scene.add(floor);
const root=new THREE.Group();scene.add(root);
const atlas=document.createElement('canvas');atlas.width=atlas.height=256;
const ctx=atlas.getContext('2d',{willReadFrequently:true});ctx.imageSmoothingEnabled=false;
const tex=new THREE.CanvasTexture(atlas);tex.magFilter=tex.minFilter=THREE.NearestFilter;tex.generateMipmaps=false;tex.colorSpace=THREE.SRGBColorSpace;
const baseMat=new THREE.MeshBasicMaterial({map:tex,side:THREE.FrontSide});
const outerMat=new THREE.MeshBasicMaterial({map:tex,transparent:true,alphaTest:.05,side:THREE.FrontSide,depthWrite:true});
let outerMeshes=[];
function mesh(x,y,z,w,h,d,uvX,uvY,outer=false){
 const grow=outer?(w===8&&h===8?.5:.25):0;
 const geo=new THREE.BoxGeometry(w+grow*2,h+grow*2,d+grow*2);
 const regions=[[uvX+d+w,uvY+d,d,h],[uvX,uvY+d,d,h],[uvX+d,uvY,w,d],[uvX+d+w,uvY,w,d],[uvX+d,uvY+d,w,h],[uvX+2*d+w,uvY+d,w,h]];
 const uv=geo.attributes.uv;
 for(let f=0;f<6;f++){const [u,v,ww,hh]=regions[f];for(let i=0;i<4;i++){const k=f*4+i,oldU=uv.getX(k),oldV=uv.getY(k);uv.setXY(k,(u+oldU*ww)/64,1-(v+(1-oldV)*hh)/64);}}
 const obj=new THREE.Mesh(geo,outer?outerMat:baseMat);obj.position.set(x,y,z);root.add(obj);if(outer)outerMeshes.push(obj);
}
function model(slim){
 for(const child of [...root.children]){child.geometry.dispose();root.remove(child);}outerMeshes=[];
 const a=slim?3:4,armX=4+a/2;
 for(const [x,y,z,w,h,d,u,v,ou,ov] of [[0,28,0,8,8,8,0,0,32,0],[0,18,0,8,12,4,16,16,16,32],[-armX,18,0,a,12,4,40,16,40,32],[armX,18,0,a,12,4,32,48,48,48],[-2,6,0,4,12,4,0,16,0,32],[2,6,0,4,12,4,16,48,0,48]]){mesh(x,y,z,w,h,d,u,v);mesh(x,y,z,w,h,d,ou,ov,true);}
 outerMeshes.forEach(m=>m.visible=$('outer').checked);
}
let sheet=null,original=null,playing=true,frame=0,last=performance.now(),lastDraw=-1,version=0;
let loadSequence=0,publicMode=false,corpusZip=null,corpusRows=[],localMode=false,localReady=false,localPatches=[],localRow=null;
function ready(){return !!original&&(localMode?localReady:!!sheet);}
function parseCorpus(text){
 const lines=text.split(/\r?\n/);if(lines.shift()!=="LS-CORPUS-1\t60\t240\t15\t4")throw Error("不支持的预览包格式");
 const rows=[];for(const line of lines){if(!line)continue;const a=line.split("\t");
  if(a.length!==4||!/^\d+$/.test(a[0])||+a[0]!==rows.length||!["wide","slim"].includes(a[1])||!(/^[a-zA-Z0-9:_-]{1,100}$/.test(a[2])))throw Error("皮肤目录格式错误");
  const regions=a[3]?a[3].split(";").map(s=>{const v=s.split(",").map(Number);if(v.length!==4||v.some(n=>!Number.isInteger(n))||v[0]<0||v[1]<0||v[2]<1||v[3]<1||v[2]>16||v[3]>16||v[0]+v[2]>64||v[1]+v[3]>64)throw Error("动画区域越界");return v;}):[];
  if(regions.length>64)throw Error("动画区域过多");rows.push({id:+a[0],slim:a[1]==="slim",status:a[2],regions});
  if(rows.length>10000)throw Error("皮肤数量超过上限");
 }if(!rows.length)throw Error("空皮肤包");return rows;
}
function corpusFilter(load=true){
 const kind=$('corpusFilter').value,sel=$('corpusSkin'),before=sel.value;sel.replaceChildren();
 for(const r of corpusRows){if(kind==="animated"&&!r.regions.length||kind==="reviewed"&&!r.status.startsWith("corpus:animate")||kind==="deferred"&&r.regions.length)continue;const opt=new Option("#"+String(r.id).padStart(4,"0")+" · "+(r.slim?"Alex":"Steve")+" · "+(r.regions.length?"动态":"原样"),String(r.id));sel.add(opt);}
 if([...sel.options].some(o=>o.value===before))sel.value=before;
 const empty=!sel.options.length;sel.disabled=empty;$('prevSkin').disabled=empty;$('nextSkin').disabled=empty;
 if(!empty&&load!==false)selectCorpus();
}
async function readPNG(zip,path,w,h){
 if(!zip){const img=await loadImage((new URLSearchParams(location.search).get("review")==="1"?"data/review-v3/":"data/corpus-v1/")+path);if(img.naturalWidth!==w||img.naturalHeight!==h)throw Error("PNG 尺寸错误");return img;}
 const entry=zip.file(path);if(!entry)throw Error("缺少 "+path);const bytes=await entry.async("uint8array");
 if(bytes.length<24||bytes[0]!==137||bytes[1]!==80||bytes[2]!==78||bytes[3]!==71)throw Error("PNG 格式错误");
 const v=new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength);if(v.getUint32(16)!==w||v.getUint32(20)!==h)throw Error("PNG 尺寸错误");
 const url=URL.createObjectURL(new Blob([bytes],{type:"image/png"}));try{return await loadImage(url);}finally{URL.revokeObjectURL(url);}
}
async function selectCorpus(){
 const row=corpusRows[+$('corpusSkin').value];if(!row||(!corpusZip&&!publicMode))return;
 const v=++version;if(feedMode){ctx.clearRect(0,0,256,256);tex.needsUpdate=true;}localMode=true;localReady=false;localRow=row;original=null;sheet=null;localPatches=[];lastDraw=-1;
 model(row.slim);$('status').textContent="加载皮肤 #"+row.id+"…";
 try{const o=await readPNG(corpusZip,"skin/"+row.id+".png",64,64);const parts=await Promise.all(row.regions.map(async ([x,y,w,h],j)=>({x:x*4,y:y*4,w:w*4,h:h*4,img:await readPNG(corpusZip,"patch/"+row.id+"/"+j+".png",w*4*15,h*4*16)})));
 if(v!==version)return;original=o;localPatches=parts;localReady=true;frame=0;lastDraw=-1;
 $('status').textContent="#"+row.id+" · "+(row.regions.length?"真实 Java 动画":"保留原始皮肤");
 $('corpusJump').value=row.id;
 if(publicMode&&feedMode)window.dispatchEvent(new CustomEvent('living-skin-feed-ready',{detail:row.id}));
 $('corpusInfo').textContent=row.status+" · "+row.regions.length+" 个动画区域"+(row.status.startsWith("heuristic:")?"（自动候选）":row.status.startsWith("corpus:animate")?"（人工标注候选）":"");
 }catch(e){if(v===version)$('status').textContent="本地皮肤读取失败："+e.message;}
}
async function installCorpus(data,publicPack=false){
 const ticket=++loadSequence;
 $('corpusCount').textContent=publicPack?"正在加载公开皮肤库…":"正在解包…";
 const zip=await globalThis.JSZip.loadAsync(data);const m=zip.file("manifest.tsv");if(!m)throw Error("预览包缺少目录");
 const rows=parseCorpus(await m.async("string"));
 if(publicPack&&(rows.length!==2985||rows.filter(r=>r.regions.length).length<178||rows.reduce((n,r)=>n+r.regions.length,0)<367))throw Error("公开皮肤库完整性错误");
 if(ticket!==loadSequence)return;
 publicMode=false;corpusZip=zip;showRows(rows);
}
function showRows(rows){
 corpusRows=rows;
 $('corpusCount').textContent=rows.length+" 张 · "+rows.filter(r=>r.regions.length).length+" 张有动画";
 $('corpusFilter').value="all";$('corpusFilter').disabled=false;$('corpusJump').disabled=false;$('corpusJump').max=rows.length-1;$('jumpSkin').disabled=false;corpusFilter(!feedMode||!publicMode);
}
async function loadPublic(){
 const ticket=++loadSequence;
 $('corpusCount').textContent="正在读取公开目录…";
 try{const response=await fetch((new URLSearchParams(location.search).get("review")==="1"?"data/review-v3/":"data/corpus-v1/")+"manifest.tsv?rev=v11");if(!response.ok)throw Error("HTTP "+response.status);
 const rows=parseCorpus(await response.text());
 if(rows.length!==2985||rows.filter(r=>r.regions.length).length<178||rows.reduce((n,r)=>n+r.regions.length,0)<367)throw Error("公开皮肤库完整性错误");
 if(ticket!==loadSequence)return;publicMode=true;corpusZip=null;showRows(rows);
 const requested=new URLSearchParams(location.search).get("skin");if(feedMode){if(Number.isInteger(window.__feedWanted))chooseFeed(window.__feedWanted);}else if(requested!==null&&/^\d+$/.test(requested)&&+requested<rows.length){$('corpusSkin').value=String(+requested);selectCorpus();}
 }catch(e){if(ticket!==loadSequence)return;$('corpusCount').textContent="公开皮肤库读取失败："+e.message+"，请重试。";$('status').textContent="皮肤库加载失败，请重试";}
}
$('publicCorpus').onclick=loadPublic;
function chooseFeed(n){if(!publicMode||!Number.isInteger(n)||n<0||n>=corpusRows.length||!corpusRows[n].regions.length)return;if($('corpusFilter').value!=="all"){$('corpusFilter').value="all";corpusFilter(false);}if(localRow?.id===n&&localMode&&ready()){window.dispatchEvent(new CustomEvent("living-skin-feed-ready",{detail:n}));return;} $('corpusSkin').value=String(n);selectCorpus();}
window.addEventListener("living-skin-feed-select",e=>chooseFeed(e.detail));
window.addEventListener("living-skin-feed-view",e=>{if(feedMode)view(e.detail===-1?-1:1,12,fitDistance());});
window.addEventListener("living-skin-gallery-select",e=>{const n=e.detail;if(!Number.isInteger(n)||n<0||n>=2985)return;if(!publicMode||corpusRows.length!==2985){const url=new URL(location.href);url.searchParams.delete("demo");url.searchParams.set("skin",n);url.hash="preview";location.href=url.href;return;} $('corpusFilter').value="all";corpusFilter();$('corpusSkin').value=String(n);selectCorpus();$('preview').scrollIntoView({block:"start",behavior:"smooth"});});
window.__livingSkinGalleryReady=true;
$('jumpSkin').onclick=()=>{const n=Number($('corpusJump').value);if(!Number.isInteger(n)||n<0||n>=corpusRows.length)return;$('corpusFilter').value="all";corpusFilter();$('corpusSkin').value=String(n);selectCorpus();};
$('corpusJump').onkeydown=e=>{if(e.key==="Enter")$('jumpSkin').click();};
$('corpusFile').onchange=async()=>{const f=$('corpusFile').files[0];if(!f)return;try{
 if(f.size>100*1024*1024)throw Error("ZIP 超过100 MB");
 await installCorpus(f);
 }catch(e){$('corpusCount').textContent="导入失败："+e.message;}};
$('corpusFilter').onchange=corpusFilter;$('corpusSkin').onchange=selectCorpus;
for(const [id,dir] of [["prevSkin",-1],["nextSkin",1]])$(id).onclick=()=>{const s=$('corpusSkin');if(s.options.length){s.selectedIndex=(s.selectedIndex+dir+s.options.length)%s.options.length;selectCorpus();}};
$('demoMode').onclick=()=>select();
function loadImage(path){return new Promise((resolve,reject)=>{const img=new Image();img.onload=()=>resolve(img);img.onerror=reject;img.src=path;});}
async function select(){
 const v=++version,id=$('skin').selectedIndex;localMode=false;localReady=false;localRow=null;localPatches=[];sheet=null;original=null;lastDraw=-1;model(id%2===1);
 $('status').textContent='加载 Java 帧序列…';
 try{const [s,o]=await Promise.all([loadImage('data/skin-'+id+'.png'),loadImage('data/original-'+id+'.png')]);if(v!==version)return;sheet=s;original=o;frame=0;$('status').textContent='原版双层 3D · Java 60 FPS';}catch(e){if(v===version)$('status').textContent='动画数据加载失败，请刷新';}
}
function draw(n){
 if(!ready())return;
 ctx.clearRect(0,0,256,256);
 if(localMode){ctx.drawImage(original,0,0,256,256);if(!$('original').checked)for(const p of localPatches){ctx.clearRect(p.x,p.y,p.w,p.h);ctx.drawImage(p.img,n%15*p.w,Math.floor(n/15)*p.h,p.w,p.h,p.x,p.y,p.w,p.h);}}
 else if($('original').checked)ctx.drawImage(original,0,0,256,256);else ctx.drawImage(sheet,n%15*256,Math.floor(n/15)*256,256,256,0,0,256,256);
 tex.needsUpdate=true;
 const d=$('detail').getContext('2d');d.imageSmoothingEnabled=false;d.clearRect(0,0,256,256);
 const id=$('skin').selectedIndex,xy=localMode?[8,8]:id===3?[24,8]:id===2?[40,8]:[8,8];
 d.drawImage(atlas,xy[0]*4,xy[1]*4,32,32,0,0,256,256);
 $('time').value=n;
}
let feedFit=false;function fitDistance(){return Math.min(112,Math.max(68,10.2/(Math.tan(THREE.MathUtils.degToRad(camera.fov/2))*Math.max(.15,camera.aspect))));}function resize(){const w=canvas.clientWidth,h=canvas.clientHeight;if(w&&h){renderer.setSize(w,h,false);camera.aspect=w/h;camera.updateProjectionMatrix();if(feedMode&&!feedFit){feedFit=true;view(1,12,fitDistance());}}}
new ResizeObserver(resize).observe(canvas);resize();
$('skin').onchange=select;$('play').onclick=()=>{playing=!playing;$('play').textContent=playing?'暂停':'播放';};
$('time').oninput=()=>{playing=false;$('play').textContent='播放';frame=+$('time').value;lastDraw=-1;};
$('outer').onchange=()=>outerMeshes.forEach(m=>m.visible=$('outer').checked);
$('original').onchange=()=>lastDraw=-1;
function view(z,y=16,dist=65){controls.target.set(0,y,0);camera.position.set(0,y+2,z*dist);controls.update();}
$('front').onclick=()=>view(1);$('back').onclick=()=>view(-1);$('zoom').onclick=()=>view(!localMode&&$('skin').selectedIndex===3?-1:1,28,19);
function loop(now){requestAnimationFrame(loop);let dt=Math.min(.1,(now-last)/1000);last=now;if(playing&&ready())frame=(frame+dt*60*+$('speed').value)%240;const n=Math.floor(frame);if(n!==lastDraw&&ready()){draw(n);lastDraw=n;}controls.update();renderer.render(scene,camera);}
if(new URLSearchParams(location.search).get('demo')==='1')select();else loadPublic();requestAnimationFrame(loop);

// Read-only QA witness: actual mesh and animation state, no fake rendering flags.
window.__livingSkinQA=()=>({meshes:root.children.length,outer:outerMeshes.filter(m=>m.visible).length,loaded:ready(),local:localMode,corpusSize:corpusRows.length,corpusId:localRow?.id??null,patches:localPatches.length,frame:lastDraw,skin:$('skin').selectedIndex,rendered:renderer.info.render.triangles,aspect:camera.aspect,camera:camera.position.toArray()});
