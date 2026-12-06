import * as THREE from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
import {ModResourceLoader} from './showroom-resources.js';
import {readStructure,materials} from './nbt-reader.mjs';
import {PreparedModels,modelKey} from './prepared-models.js';
const entries=await fetch('./blueprints/catalog.json').then(r=>{if(!r.ok)throw Error('目录 '+r.status);return r.json();});
const $=id=>document.getElementById(id),canvas=$('canvas'),assets=new ModResourceLoader(),prepared=new PreparedModels(),dataCache=new Map(),shapeCache=new Map();
const renderer=new THREE.WebGLRenderer({canvas,antialias:true,alpha:false});renderer.setPixelRatio(Math.min(devicePixelRatio,1.6));renderer.outputColorSpace=THREE.SRGBColorSpace;
const scene=new THREE.Scene();scene.background=new THREE.Color(0xe7eae2);scene.add(new THREE.HemisphereLight(0xffffff,0xa2ad99,1.55));const light=new THREE.DirectionalLight(0xfff4df,2.0);light.position.set(-30,65,-40);scene.add(light);
const camera=new THREE.OrthographicCamera(-10,10,10,-10,.1,1000),controls=new OrbitControls(camera,canvas),root=new THREE.Group();scene.add(root);controls.enableDamping=true;controls.dampingFactor=.12;controls.minZoom=.35;controls.maxZoom=8;controls.maxPolarAngle=Math.PI*.96;
let selected=null,nbt=null,rev=0,frameSize=10,working=false,needsFrame=true,assetQueue=Promise.resolve(),manual=new URLSearchParams(location.search).has('manualAssets');
let report=null,localOverride=false;window.__workspace={get state(){return {id:selected?.id,ready:!!report&&!working,report,drawCalls:renderer.info.render.calls,geometry:root.children.length,layer:Number($('layer').value)}}};

// Publisher links are exact version URLs from the audited manifest. A download is
// not an installation; only selected, hash-checked files are marked imported.
const verifiedFiles=new Set();
let modIndexPromise=null;
function modIndex(){return modIndexPromise??=fetch('./prepared/mod-downloads.json').then(r=>{if(!r.ok)throw Error('Mod 清单读取失败');return r.json()}).catch(e=>{modIndexPromise=null;throw e;});}
async function checkMod(file,item){const digest=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',await file.arrayBuffer())),b=>b.toString(16).padStart(2,'0')).join('');if(digest!==item.sha256||file.size!==item.size)throw Error('版本或校验值不符');if(!verifiedFiles.has(item.file)){await assets.addFiles([file]);verifiedFiles.add(item.file);shapeCache.clear();}}
async function officialDownload(event,m){
 if(event.ctrlKey||event.metaKey||event.shiftKey||event.altKey)return;
 event.preventDefault();const button=event.currentTarget;
 if(button.dataset.busy)return;button.dataset.busy='1';button.textContent='下载中…';$('importStatus').textContent=m.name+' · 正在下载官方文件';
 try{
 const response=await fetch(m.download,{credentials:'omit',signal:AbortSignal.timeout(120000)});if(!response.ok)throw Error('HTTP '+response.status);
 const blob=await response.blob(),file=new File([blob],m.file,{type:'application/java-archive'});
 await checkMod(file,m);
 const url=URL.createObjectURL(file),a=document.createElement('a');a.href=url;a.download=m.file;document.body.append(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),60000);
 $('importStatus').textContent=m.name+' · 文件已校验，已读取预览资源。请检查浏览器下载。';
 if(nbt&&!working)await render(++rev);modPanel();
 }catch(e){$('importStatus').replaceChildren(document.createTextNode('浏览器读取失败，可直接下载：'));const fallback=document.createElement('a');fallback.href=m.download;fallback.textContent=m.name+' 官方原文件';fallback.download=m.file;fallback.rel='noopener';$('importStatus').append(fallback);}
 finally{delete button.dataset.busy;button.textContent='官方下载';}
}
function modPanel(){
 const mods=selected?.mods||[],unresolved=selected?.unresolvedNamespaces||[];
 $('modCount').textContent=mods.length;$('modPanel').classList.toggle('no-mods',!mods.length&&!unresolved.length);
 $('modSummary').textContent=mods.length?'Java 1.21.1 · NeoForge 21.1.268':unresolved.length?'存在未识别 Mod':'无需 Mod';
 $('importMod').hidden=!mods.length;$('modList').replaceChildren();
 for(const m of mods){
  const d=document.createElement('article');d.className='mod-card';d.dataset.file=m.file;
  const title=document.createElement('h3');title.textContent=m.name==='Yuushya'?'方块小镇 · Yuushya':m.name==='Create'?'机械动力 · Create':m.name;
  const meta=document.createElement('p');meta.className='mod-meta';meta.textContent=m.version+' · '+(m.size/1048576).toFixed(1)+' MB'+(m.direct?' · '+m.blocks+' 方块':' · 前置依赖');
  const state=document.createElement('div');state.className='mod-state';
  const missing=Object.entries(report?.missingIds||{}).some(([id])=>m.namespaces.includes(id.split(':')[0]));
  state.classList.toggle('warn',missing);state.textContent=missing?'部分模型不支持':m.direct?(report?'预览已内置':'读取预览中'):'游戏前置';
  if(verifiedFiles.has(m.file))state.textContent+=' · 文件已校验';
  const actions=document.createElement('div');actions.className='mod-actions';
  const get=document.createElement('a');get.className='get-mod';get.href=m.download;get.download=m.file;get.rel='noopener';get.textContent='官方下载';get.setAttribute('aria-label',m.name+' 官方下载');
  get.addEventListener('click',e=>officialDownload(e,m));actions.append(get);
  const url=m.homepage||m.page;
  if(url){const link=document.createElement('a');link.href=url;link.target='_blank';link.rel='noopener noreferrer';link.textContent='主页 ↗';actions.append(link);}
  d.append(title,meta,state,actions);$('modList').append(d);
 }
 if(unresolved.length){const d=document.createElement('p');d.className='mod-note';d.textContent='未知资源：'+unresolved.join('、');$('modList').append(d);}
}
$('modFiles').onchange=async e=>{
 const files=[...e.target.files];if(!files.length)return;
 $('importStatus').textContent='校验文件…';
 try{const index=await modIndex();let ok=0;const messages=[];for(const file of files){
 const item=index.jars.find(m=>m.file===file.name)||index.jars.find(m=>m.size===file.size&&m.file.toLowerCase()===file.name.toLowerCase());
 if(!item){messages.push(file.name+'：不在整合包清单');continue;}
 try{await checkMod(file,item);ok++;}catch(err){messages.push(file.name+'：'+err.message);}
 }$('importStatus').textContent='已校验 '+ok+' 个文件'+(messages.length?'；'+messages.join('；'):'');shapeCache.clear();if(nbt&&!working)await render(++rev);modPanel();
 }catch(err){$('importStatus').textContent=err.message;}finally{e.target.value='';}
};

const missingMat=new THREE.MeshBasicMaterial({color:0xb95d88,wireframe:true}),missingGeo=new THREE.BoxGeometry(.93,.93,.93);
function clear(){for(const o of root.children){if(o.userData.owned)o.geometry.dispose();else o.dispose?.()}root.clear();report=null;needsFrame=true;}
function resize(){const w=Math.max(1,canvas.clientWidth),h=Math.max(1,canvas.clientHeight),a=w/h;renderer.setSize(w,h,false);camera.left=-frameSize*a;camera.right=frameSize*a;camera.top=frameSize;camera.bottom=-frameSize;camera.updateProjectionMatrix();needsFrame=true;}
new ResizeObserver(()=>{resize();if(nbt)fit(false)}).observe(canvas);
function fit(reset=true,direction=[1,.76,-1.2]){if(!nbt)return;const [x,y,z]=nbt.dimensions,center=new THREE.Vector3((x-1)/2,(Math.min(y-1,+$('layer').value))/2,(z-1)/2),d=reset?new THREE.Vector3(...direction):camera.position.clone().sub(controls.target);d.normalize();controls.target.copy(center);camera.position.copy(center).addScaledVector(d,Math.max(x,y,z)*3+12);camera.lookAt(center);camera.updateMatrixWorld(true);let halfX=0,halfY=0;const vector=new THREE.Vector3();for(const xx of [-.6,x-.4])for(const yy of [-.6,Math.min(y-1,+$('layer').value)+.6])for(const zz of [-.6,z-.4]){vector.set(xx,yy,zz).applyMatrix4(camera.matrixWorldInverse);halfX=Math.max(halfX,Math.abs(vector.x));halfY=Math.max(halfY,Math.abs(vector.y));}const a=Math.max(.1,canvas.clientWidth/Math.max(1,canvas.clientHeight));frameSize=Math.max(halfY,halfX/a)*1.16;camera.zoom=1;resize();controls.update();needsFrame=true;}
controls.addEventListener('change',()=>needsFrame=true);
renderer.setAnimationLoop(()=>{controls.update();if(needsFrame){renderer.render(scene,camera);needsFrame=false;}});
function busy(msg){working=true;$('loading').hidden=false;$('loadText').textContent=msg;$('retry').hidden=true;$('loading').querySelector('.spinner').hidden=false;$('warning').hidden=true;}
function fail(e){working=false;$('loading').hidden=false;$('loadText').textContent='材质加载失败';$('loading').querySelector('.spinner').hidden=true;$('retry').hidden=false;$('assetStatus').textContent=String(e.message||e);}
function list(){const q=$('search').value.trim().toLowerCase();$('buildings').replaceChildren(...entries.filter(e=>[e.name,e.tag,e.id].some(s=>s.toLowerCase().includes(q))).map(e=>{const b=document.createElement('button');b.className='building'+(e.id===selected?.id?' selected':'');b.dataset.id=e.id;b.setAttribute('aria-pressed',String(e.id===selected?.id));const img=new Image();img.className='thumb';img.alt='';img.src='./showroom-images/'+e.thumbnail;img.onerror=()=>{img.style.visibility='hidden'};const text=document.createElement('span');text.className='item-copy';const title=document.createElement('strong');title.textContent=e.name;const meta=document.createElement('small');meta.textContent=e.tag+' · '+e.count.toLocaleString('zh-CN')+' 块';text.append(title,meta);b.append(img,text);b.onclick=()=>select(e.id);return b;}));}
function mark(){for(const b of $('buildings').children){const on=b.dataset.id===selected?.id;b.classList.toggle('selected',on);b.setAttribute('aria-pressed',String(on))}}
function materialList(){if(!nbt)return;$('materials').replaceChildren(...materials(nbt.blocks).map(({id,count})=>{const d=document.createElement('div');d.className='material-row';const a=document.createElement('span'),b=document.createElement('b');a.textContent=id;b.textContent=count.toLocaleString('zh-CN');d.append(a,b);return d;}));}
function panel(open){$('materialsPanel').hidden=!open;$('materialsButton').setAttribute('aria-expanded',String(open));if(open)materialList();}
function data(id){if(!dataCache.has(id))dataCache.set(id,fetch('./blueprints/'+id+'.nbt').then(r=>{if(!r.ok)throw Error('NBT '+r.status);return r.arrayBuffer()}).then(readStructure).catch(e=>{dataCache.delete(id);throw e}));return dataCache.get(id);}
async function resources(n,r){if(manual){if(!assets.archives.length)throw Error('请选择本地原始 JAR');return;}await prepared.load();if(r!==rev)return;}
function batchKey(m){return [m.map?.uuid,m.color?.getHex(),m.transparent,m.alphaTest,m.side].join('|');}
async function render(r){if(!nbt||r!==rev)return;const n=nbt,limit=+$('layer').value;const groups=new Map(),batches=new Map(),missingIds={},miss=[];let shown=0;
for(const c of n.blocks){if(c.pos[1]>limit)continue;shown++;const k=modelKey(c);if(!groups.has(k))groups.set(k,[]);groups.get(k).push(c);}
for(const [key,cs] of groups){if(r!==rev)return;if(!shapeCache.has(key))shapeCache.set(key,manual?assets.buildShape(cs[0].id,cs[0].state):prepared.shape(key).then(shape=>shape||assets.buildShape(cs[0].id,cs[0].state)));const shape=await shapeCache.get(key);if(r!==rev)return;if(!shape){missingIds[cs[0].id]=(missingIds[cs[0].id]||0)+cs.length;miss.push(...cs);continue;}shape.updateMatrixWorld(true);shape.traverse(o=>{if(!o.isMesh)return;const g=o.geometry,p=g.getAttribute('position'),uv=g.getAttribute('uv'),norm=g.getAttribute('normal'),key=batchKey(o.material);if(!batches.has(key))batches.set(key,{mat:o.material,p:[],uv:[],norm:[]});const batch=batches.get(key),nmat=new THREE.Matrix3().getNormalMatrix(o.matrixWorld),v=new THREE.Vector3(),nv=new THREE.Vector3();const base=[];for(let i=0;i<p.count;i++){v.fromBufferAttribute(p,i).applyMatrix4(o.matrixWorld);nv.fromBufferAttribute(norm,i).applyMatrix3(nmat).normalize();base.push([v.x,v.y,v.z,nv.x,nv.y,nv.z,uv.getX(i),uv.getY(i)]);}for(const c of cs)for(const v of base){batch.p.push(v[0]+c.pos[0],v[1]+c.pos[1],v[2]+c.pos[2]);batch.norm.push(v[3],v[4],v[5]);batch.uv.push(v[6],v[7]);}});}
if(r!==rev)return;clear();for(const b of batches.values()){const g=new THREE.BufferGeometry();g.setAttribute('position',new THREE.Float32BufferAttribute(b.p,3));g.setAttribute('normal',new THREE.Float32BufferAttribute(b.norm,3));g.setAttribute('uv',new THREE.Float32BufferAttribute(b.uv,2));g.computeBoundingSphere();const mesh=new THREE.Mesh(g,b.mat);mesh.userData.owned=true;root.add(mesh);}if(miss.length){const inst=new THREE.InstancedMesh(missingGeo,missingMat,miss.length),matrix=new THREE.Matrix4();miss.forEach((c,i)=>{matrix.makeTranslation(...c.pos);inst.setMatrixAt(i,matrix)});root.add(inst);}report={count:n.blocks.length,shown,missing:miss.length,missingIds,textured:batches.size};$('warning').hidden=!miss.length;$('warning').textContent=miss.length+' 个特殊方块未渲染';$('assetStatus').textContent=miss.length?'缺失 '+miss.length+' 块：'+Object.keys(missingIds).join('、'):'材质已载入';$('loading').hidden=true;working=false;modPanel();needsFrame=true;}
async function select(id){const e=entries.find(x=>x.id===id);if(!e)return;const r=++rev;selected=e;nbt=null;clear();$('importStatus').textContent='';modPanel();busy('读取蓝图');mark();panel(false);$('name').textContent=e.name;$('tag').textContent=e.tag;$('meta').textContent='';$('download').href='./blueprints/'+id+'.nbt';$('download').download=id+'.nbt';try{history.replaceState(null,'',location.pathname+'?id='+id+(manual?'&manualAssets=1':''))}catch{}try{const n=await data(id);if(r!==rev)return;nbt=n;$('meta').textContent=n.dimensions.join(' × ')+'  ·  '+n.blocks.length.toLocaleString('zh-CN')+' 方块';$('layer').max=n.dimensions[1]-1;$('layer').value=$('layer').max;$('layerValue').textContent='全部';fit();$('loadText').textContent='加载材质';await resources(n,r);if(r!==rev)return;await render(r);}catch(e){if(r===rev)fail(e);}}
$('search').oninput=list;$('materialsButton').onclick=()=>panel($('materialsPanel').hidden);$('materialsClose').onclick=()=>panel(false);$('settings').onclick=()=>$('resourceDialog').showModal();$('settingsClose').onclick=()=>$('resourceDialog').close();$('retryAssets').onclick=()=>{manual=false;shapeCache.clear();prepared.reset();$('resourceDialog').close();select(selected.id)};$('retry').onclick=()=>{if(manual)$('resourceDialog').showModal();else select(selected.id)};
$('jars').onchange=async e=>{if(!e.target.files.length)return;const r=++rev;busy('读取本地材质');$('resourceDialog').close();try{await assets.addFiles([...e.target.files]);shapeCache.clear();manual=true;if(r===rev)await render(r);}catch(e){if(r===rev)fail(e);}};
let layerTimer;$('layer').oninput=()=>{$('layerValue').textContent=$('layer').value===$('layer').max?'全部':$('layer').value;clearTimeout(layerTimer);if(nbt&&!working)layerTimer=setTimeout(()=>{const r=++rev;render(r).catch(fail)},75)};$('reset').onclick=()=>fit();$('front').onclick=()=>fit(true,[0,.08,-1]);$('top').onclick=()=>fit(true,[.0001,1,-.0001]);
$('total').textContent=entries.length;list();select(entries.some(e=>e.id===new URLSearchParams(location.search).get('id'))?new URLSearchParams(location.search).get('id'):'cottage');
