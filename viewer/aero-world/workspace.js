import * as THREE from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
const {ModResourceLoader}=await import('./showroom-resources.js'+new URL(import.meta.url).search);
import {readStructure,materials} from './nbt-reader.mjs';
import {PreparedModels,modelKey} from './prepared-models.js';
import {library,hashFile} from './support-library.js';
import {signText} from './special-blocks.js';
import {compile} from './mesh-worker.js';
import {visualPlan} from './structure-render-plan.mjs';
import {rotateState} from './block-rotation.mjs';
const {installVoxelEditor}=await import('./voxel-editor.js'+new URL(import.meta.url).search);
const {installShopUI}=await import('./shop-ui.js'+new URL(import.meta.url).search);
const initialSearch=location.search;
const previewMode=document.documentElement.dataset.preview==='true';
const previewBase='../construction-preview/';
const previewBuffers=new Map();
const previewEntry=id=>entries.find(e=>e.id===id);
const previewPath=id=>previewBase+(previewEntry(id)?.seedFile||previewEntry(id)?.file||id+'.nbt');
const previewApi=previewMode?await import('./preview-session.js'+new URL(import.meta.url).search):null;
const entries=await fetch(previewMode?previewBase+'catalog.json'+new URL(import.meta.url).search:'./blueprints/catalog.json',previewMode?{cache:'no-store'}:undefined).then(r=>{if(!r.ok)throw Error('目录 '+r.status);return r.json();});
if(previewMode)for(const e of entries)e.seedFile=e.file;
const $=id=>document.getElementById(id),canvas=$('canvas'),assets=new ModResourceLoader(),prepared=new PreparedModels(),dataCache=new Map(),shapeCache=new Map();
const renderer=new THREE.WebGLRenderer({canvas,antialias:true,alpha:false});renderer.setPixelRatio(Math.min(devicePixelRatio,matchMedia('(pointer:coarse)').matches?1.35:1.6));renderer.outputColorSpace=THREE.SRGBColorSpace;
const scene=new THREE.Scene();scene.background=new THREE.Color(0xe7eae2);scene.add(new THREE.HemisphereLight(0xffffff,0xa2ad99,1.55));const light=new THREE.DirectionalLight(0xfff4df,2.0);light.position.set(-30,65,-40);scene.add(light);
const camera=new THREE.OrthographicCamera(-10,10,10,-10,.1,1000),controls=new OrbitControls(camera,canvas),root=new THREE.Group();scene.add(root);controls.enableDamping=true;controls.dampingFactor=.12;controls.minZoom=.35;controls.maxZoom=8;controls.maxPolarAngle=Math.PI*.96;
let selected=null,nbt=null,rev=0,frameSize=10,working=false,needsFrame=true,assetQueue=Promise.resolve(),manual=new URLSearchParams(location.search).has('manualAssets');
const play={on:false,serial:0,epoch:0,keys:new Set()};let editor=null,shopUI=null;let report=null,localOverride=false;const perf={builds:0,cacheHits:0,frames:0,archiveLoads:0,compileMs:0,firstReadyMs:0,lastReadyMs:0};let selectStart=performance.now(),activeScene=null,meshBytes=0,frameRequested=false;const scenes=new Map(),MAX_MESH_BYTES=48*1024*1024;let compileWorker=null,compileReject=null;window.__workspace={get state(){return {id:selected?.id,ready:!!report&&!working,report,drawCalls:renderer.info.render.calls,geometry:root.children.length,layer:sectionHeight(),sectionDepth:previewMode?+$('layer').max-sectionHeight():null,performance:{...perf,meshBytes,cacheEntries:scenes.size},triangles:renderer.info.render.triangles,camera:{azimuth:controls.getAzimuthalAngle(),polar:controls.getPolarAngle(),zoom:camera.zoom}}}};

// Publisher links are exact version URLs from the audited manifest. A download is
// not an installation; only selected, hash-checked files are marked imported.
const verifiedFiles=new Set(),storedFiles=new Map(),pendingDownloads=new Map(),archivePending=new Map();let libraryReady;
let modIndexPromise=null,vanillaPromise=null;
async function vanilla(){return vanillaPromise??=fetch('./prepared/vanilla.zip').then(r=>{if(!r.ok)throw Error('原版资源 '+r.status);return r.blob();}).then(b=>assets.addFiles([new File([b],'vanilla.zip')])).catch(e=>{vanillaPromise=null;throw e;});}
function modIndex(){return modIndexPromise??=fetch('./prepared/mod-downloads.json').then(r=>{if(!r.ok)throw Error('Mod 清单读取失败');return r.json()}).catch(e=>{modIndexPromise=null;throw e;});}
async function loadArchive(file,item){if(verifiedFiles.has(item.file))return;if(archivePending.has(item.file))return archivePending.get(item.file);const task=(async()=>{await vanilla();await assets.addFiles([file]);verifiedFiles.add(item.file);perf.archiveLoads++;shapeCache.clear();})();archivePending.set(item.file,task);try{await task;}finally{archivePending.delete(item.file);}}
async function checkMod(file,item,{persist=true}={}){
 if(await hashFile(file)!==item.sha256||file.size!==item.size)throw Error('版本或校验值不符');
 if(persist){await library.put(item,file);storedFiles.set(item.sha256,item);navigator.storage?.persist?.().catch(()=>{});}
 // Only load archives required by the current building; verified originals stay in IndexedDB.
 if(selected?.mods?.some(m=>m.sha256===item.sha256))await loadArchive(file,item);
 libraryBadge();
}
function libraryBadge(){$('libraryCount').textContent=storedFiles.size;}
async function restoreLibrary(){try{const [index,keys]=await Promise.all([modIndex(),library.keys()]);const byHash=new Map(index.jars.map(m=>[m.sha256,m]));for(const hash of keys){const item=byHash.get(hash);if(item)storedFiles.set(hash,item);}}catch(e){$('assetStatus').textContent='支持库读取失败：'+e.message;}libraryBadge();modPanel();}
async function loadRequired(n,r){await libraryReady;if(r!==rev)return;const required=selected?.mods||[];for(const item of required){if(r!==rev)return;if(!storedFiles.has(item.sha256)||verifiedFiles.has(item.file))continue;const row=await library.get(item.sha256);if(!row){storedFiles.delete(item.sha256);continue;}try{const file=new File([row.blob],item.file);if(await hashFile(file)!==item.sha256||file.size!==item.size)throw Error('校验失败');await loadArchive(file,item);}catch(e){storedFiles.delete(item.sha256);await library.remove(item.sha256);console.warn('Local resource failed verification',item.file,e);}}libraryBadge();}
async function downloadMod(m){if(storedFiles.has(m.sha256))return;if(pendingDownloads.has(m.sha256))return pendingDownloads.get(m.sha256);
 const task=(async()=>{const response=await fetch(m.download,{credentials:'omit',signal:AbortSignal.timeout(120000)});if(!response.ok)throw Error('HTTP '+response.status);
 const file=new File([await response.blob()],m.file,{type:'application/java-archive'});await checkMod(file,m);})();
 pendingDownloads.set(m.sha256,task);modPanel();try{await task;}finally{pendingDownloads.delete(m.sha256);modPanel();}
}
async function officialDownload(event,m){if(event.ctrlKey||event.metaKey||event.shiftKey||event.altKey)return;event.preventDefault();
 if(storedFiles.has(m.sha256)||pendingDownloads.has(m.sha256))return;
 $('importStatus').textContent=m.name+' · 下载中';
 try{await downloadMod(m);$('importStatus').textContent=m.name+' · 已加入支持库';if(nbt&&!working)await render(++rev);modPanel();if($('libraryDialog').open)showLibrary();}
 catch(e){$('importStatus').replaceChildren(document.createTextNode('未能加入支持库：'+e.message+'。'));const fallback=document.createElement('a');fallback.href=m.download;fallback.textContent='官方下载原文件';fallback.download=m.file;fallback.rel='noopener';$('importStatus').append(fallback);}
}
function modPanel(){
 const scroll=$('modList').scrollTop;
 const mods=selected?.mods||[],unresolved=selected?.unresolvedNamespaces||[];
 $('modCount').textContent=mods.length;$('modPanel').classList.toggle('no-mods',!mods.length&&!unresolved.length);
 $('modSummary').textContent=mods.length?'Java 1.21.1 · NeoForge 21.1.268':unresolved.length?'存在未识别 Mod':'无需 Mod';
 $('downloadAll').hidden=!mods.some(m=>!storedFiles.has(m.sha256));$('importMod').hidden=!mods.length;$('modList').replaceChildren();
 for(const m of mods){
  const d=document.createElement('article');d.className='mod-card';d.dataset.file=m.file;
  const title=document.createElement('h3');title.textContent=m.name==='Yuushya'?'方块小镇 · Yuushya':m.name==='Create'?'机械动力 · Create':m.name;
  const meta=document.createElement('p');meta.className='mod-meta';meta.textContent=m.version+' · '+(m.size/1048576).toFixed(1)+' MB'+(m.direct?' · '+m.blocks+' 方块':' · 前置依赖');
  const state=document.createElement('div');state.className='mod-state';
  const missing=Object.entries(report?.missingIds||{}).some(([id])=>m.namespaces.includes(id.split(':')[0]));
  state.classList.toggle('warn',!storedFiles.has(m.sha256)||missing);state.textContent=!storedFiles.has(m.sha256)?'未下载':missing?'部分模型不支持':m.direct?'本地资源已读取':'前置已下载';
  if(storedFiles.has(m.sha256))state.textContent+=' · 支持库已保存';
  const actions=document.createElement('div');actions.className='mod-actions';
  const get=document.createElement('a');get.className='get-mod';get.href=m.download;get.download=m.file;get.rel='noopener';get.textContent=storedFiles.has(m.sha256)?'已入库':pendingDownloads.has(m.sha256)?'下载中…':'下载支持库';get.setAttribute('aria-label',m.name+' 下载支持库');if(storedFiles.has(m.sha256)||pendingDownloads.has(m.sha256)){get.setAttribute('aria-disabled','true');get.classList.toggle('stored',storedFiles.has(m.sha256));}
  get.addEventListener('click',e=>officialDownload(e,m));actions.append(get);
  const url=m.homepage||m.page;
  if(url){const link=document.createElement('a');link.href=url;link.target='_blank';link.rel='noopener noreferrer';link.textContent='主页 ↗';actions.append(link);}
  d.append(title,meta,state,actions);$('modList').append(d);
 }
 if(unresolved.length){const d=document.createElement('p');d.className='mod-note';d.textContent='未知资源：'+unresolved.join('、');$('modList').append(d);}
 $('modList').scrollTop=scroll;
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
function cancelCompile(){if(compileWorker){compileWorker.terminate();compileWorker=null;compileReject?.(new DOMException('Cancelled','AbortError'));compileReject=null;}}
function disposeScene(entry){if(!entry)return;entry.group.traverse(o=>{if(o.userData.owned)o.geometry?.dispose();if(o.userData.ownMaterial){o.material?.map?.dispose();o.material?.dispose();}if(o.isInstancedMesh)o.dispose?.();});meshBytes-=entry.bytes;}
function prune(){for(const [k,e] of scenes){if(scenes.size<=3&&meshBytes<=MAX_MESH_BYTES)break;if(e===activeScene)continue;scenes.delete(k);disposeScene(e);}}
function clear(){cancelCompile();root.clear();activeScene=null;report=null;shopUI?.sync();requestFrame();}
function requestFrame(){if(frameRequested||document.hidden)return;frameRequested=true;requestAnimationFrame(()=>{frameRequested=false;if(document.hidden)return;if(!play.on)controls.update();renderer.render(scene,play.on?play.camera:camera);perf.frames++;});}
document.addEventListener('visibilitychange',()=>{if(!document.hidden)requestFrame();});
function resize(){const w=Math.max(1,canvas.clientWidth),h=Math.max(1,canvas.clientHeight),a=w/h;renderer.setSize(w,h,false);camera.left=-frameSize*a;camera.right=frameSize*a;camera.top=frameSize;camera.bottom=-frameSize;camera.updateProjectionMatrix();if(play.camera){play.camera.aspect=a;play.camera.updateProjectionMatrix();}requestFrame();}
new ResizeObserver(()=>{resize();if(nbt&&!play.on)fit(false)}).observe(canvas);
function highestLayer(model){return (model?.blocks||[]).reduce((top,block)=>Math.max(top,block.pos[1]),0);}
function sectionHeight(){const slider=$('layer');return +slider.value;}
function fullSection(){const slider=$('layer');return slider.value===slider.max;}
function syncLayerLabel(){
 const slider=$('layer'),label=$('layerValue');
 if(previewMode){
  label.textContent=fullSection()?'最高点 · 全部':'Y='+slider.value;
  slider.setAttribute('aria-valuetext',label.textContent+'，Y='+sectionHeight());
 }else label.textContent=(fullSection()?'全部 · ':'')+'Y='+slider.value;
}
function setLayerBounds(model,next){const slider=$('layer');slider.max=highestLayer(model);slider.value=next==null?slider.max:Math.min(next,+slider.max);syncLayerLabel();}
function fit(reset=true,direction=[1,.76,-1.2]){if(!nbt)return;const [x,y,z]=nbt.dimensions,center=new THREE.Vector3((x-1)/2,(sectionHeight())/2,(z-1)/2),d=reset?new THREE.Vector3(...direction):camera.position.clone().sub(controls.target);d.normalize();controls.target.copy(center);camera.position.copy(center).addScaledVector(d,Math.max(x,y,z)*3+12);camera.lookAt(center);camera.updateMatrixWorld(true);let halfX=0,halfY=0;const vector=new THREE.Vector3();for(const xx of [-.6,x-.4])for(const yy of [-.6,sectionHeight()+.6])for(const zz of [-.6,z-.4]){vector.set(xx,yy,zz).applyMatrix4(camera.matrixWorldInverse);halfX=Math.max(halfX,Math.abs(vector.x));halfY=Math.max(halfY,Math.abs(vector.y));}const a=Math.max(.1,canvas.clientWidth/Math.max(1,canvas.clientHeight));frameSize=Math.max(halfY,halfX/a)*(a<.9?1.085:1.12);camera.zoom=1;resize();controls.update();requestFrame();}
controls.addEventListener('change',requestFrame);
requestFrame();
function busy(msg){working=true;$('loading').hidden=false;$('loadText').textContent=msg;$('retry').hidden=true;$('loading').querySelector('.spinner').hidden=false;$('warning').hidden=true;}
function fail(e){console.error('WORKSPACE_RENDER_FAILURE',e);working=false;$('loading').hidden=false;$('loadText').textContent=previewMode&&!nbt?'蓝图暂未同步':'材质加载失败';$('loading').querySelector('.spinner').hidden=true;$('retry').hidden=false;$('assetStatus').textContent=String(e.message||e);}

const catalogCategories=[
 ['all','全部'],
 ['housing','住宅'],
 ['food','餐饮零售'],
 ['leisure','文化休闲'],
 ['public','公共服务'],
 ['business','商务商业'],
 ['transport','道路交通'],
 ['other','其他'],
];
const catalogCategoryIds={
 housing:new Set(['brick_timber_home','residence','side_courtyard_home']),
 food:new Set(['corner_tavern','modern_convenience_store','senluo_kitchen','yuushya_corner_cafe','yuushya_modern_bakery']),
 leisure:new Set(['yuushya_cinema','yuushya_city_park','yuushya_concert_hall']),
 public:new Set(['yuushya_city_hall','yuushya_fire_station','yuushya_general_hospital','yuushya_police_station','yuushya_school_campus']),
 business:new Set(['yuushya_bank','yuushya_car_dealership','yuushya_office_tower']),
 transport:new Set(['yuushya_large_parking']),
};
function catalogCategory(entry){
 if(entry.id.startsWith('road_'))return 'transport';
 for(const [id,set] of Object.entries(catalogCategoryIds))if(set.has(entry.id))return id;
 const name=String(entry.name||'');
 if(/隧道|车站|停车|路口|公路/.test(name))return 'transport';
 if(/住宅|公寓|小宅|别墅/.test(name))return 'housing';
 if(/咖啡|酒馆|厨房|餐厅|面包|便利店|零售/.test(name))return 'food';
 if(/影院|电影院|体育|公园|音乐|剧院|画室|美术|博物/.test(name))return 'leisure';
 if(/医院|消防|学校|警察|市政|图书馆/.test(name))return 'public';
 if(/银行|办公|展厅|商场|商务/.test(name))return 'business';
 return 'other';
}
function catalogMatches(entry,category,q){
 const group=catalogCategory(entry);
 return (category==='all'||category===group)&&[entry.name,entry.tag,entry.id,catalogCategories.find(([k])=>k===group)?.[1]].some(s=>String(s||'').toLowerCase().includes(q));
}
let activeCatalogCategory='all', catalogCategorySelect=null;
if(previewMode){
 const label=document.createElement('label');label.htmlFor='catalogCategory';label.textContent='建筑分类';
 label.style.cssText='display:grid;gap:5px;font-size:12px;font-weight:700;color:inherit';
 catalogCategorySelect=document.createElement('select');catalogCategorySelect.id='catalogCategory';
 catalogCategorySelect.style.cssText='width:100%;min-width:0;min-height:36px;padding:4px 7px;color:#2c3929;background:#eeeee2;border:2px solid #a8b29c;font:inherit';
 label.append(catalogCategorySelect);$('search').insertAdjacentElement('afterend',label);
 catalogCategorySelect.addEventListener('change',()=>{activeCatalogCategory=catalogCategorySelect.value;list();$('buildings').scrollTop=0;});
}
function refreshCatalogCategories(){
 if(!catalogCategorySelect)return;
 const counts=new Map([['all',entries.length]]);
 for(const e of entries){const k=catalogCategory(e);counts.set(k,(counts.get(k)||0)+1);}
 if(!counts.has(activeCatalogCategory))activeCatalogCategory='all';
 catalogCategorySelect.replaceChildren(...catalogCategories.filter(([id])=>id==='all'||counts.has(id)).map(([id,name])=>{
  const o=document.createElement('option');o.value=id;o.textContent=name+'（'+(counts.get(id)||0)+'）';return o;
 }));
 catalogCategorySelect.value=activeCatalogCategory;
}

let visualCatalog=null,visualCategory='all',visualSearch=null,visualSize=null,visualCards=null,visualTabs=null,visualStatus=null;
function visualCover(e){
 return e.thumbnail ? previewBase+e.thumbnail+new URL(import.meta.url).search : (e.remote?.cover||'');
}
function renderVisualCatalog(){
 if(!visualCatalog?.open)return;
 const q=visualSearch.value.trim().toLowerCase();
 const counts=new Map([['all',entries.length]]);
 for(const e of entries){const k=catalogCategory(e);counts.set(k,(counts.get(k)||0)+1);}
 if(!counts.has(visualCategory))visualCategory='all';
 const active=visualTabs.contains(document.activeElement)?document.activeElement.dataset.category:null;
 visualTabs.replaceChildren(...catalogCategories.filter(([k])=>counts.has(k)).map(([k,label])=>{
  const b=document.createElement('button');b.type='button';b.dataset.category=k;
  b.setAttribute('aria-pressed',String(k===visualCategory));
  b.textContent=label+' '+counts.get(k);
  b.onclick=()=>{visualCategory=k;renderVisualCatalog();visualCards.scrollTop=0;};
  return b;
 }));
 if(active)Array.from(visualTabs.children).find(b=>b.dataset.category===active)?.focus({preventScroll:true});
 const size=visualSize.value;
 const found=entries.filter(e=>catalogMatches(e,visualCategory,q)&&(!size||e.dimensions?.length===3&&(size==='small'?e.dimensions[0]<=16&&e.dimensions[2]<=16:e.dimensions[0]>16||e.dimensions[2]>16)));
 visualStatus.textContent='显示 '+found.length+' / '+entries.length+' 项';
 visualCards.replaceChildren(...found.map(e=>{
  const b=document.createElement('button');b.type='button';b.className='mc-catalog-card';b.dataset.id=e.id;
  const thumb=document.createElement('span');thumb.className='mc-catalog-thumb';
  const src=visualCover(e), live=e.remote?.cover;
  if(src){const img=new Image();img.alt='';img.loading='lazy';img.decoding='async';img.src=src;
   img.onerror=()=>{if(live&&img.src!==live)img.src=live;else img.remove();};thumb.append(img);}
  const info=document.createElement('span');info.className='mc-catalog-copy';
  const kind=document.createElement('small');kind.textContent=catalogCategories.find(([k])=>k===catalogCategory(e))?.[1]||'其他';
  const name=document.createElement('strong');name.textContent=e.name;
  const meta=document.createElement('span');
  meta.textContent=[e.dimensions?.join(' × '),Number.isInteger(e.count)?e.count.toLocaleString('zh-CN')+' 方块':null].filter(Boolean).join(' · ');
  info.append(kind,name,meta);b.append(thumb,info);
  b.onclick=()=>{visualCatalog.close();closeDirectory();void select(e.id);};
  return b;
 }));
 if(!found.length){const empty=document.createElement('p');empty.textContent='没有匹配的蓝图。可以清空搜索或放宽尺寸。';visualCards.append(empty);}
}
function openVisualCatalog(){
 if(!visualCatalog.open){visualCatalog.showModal();renderVisualCatalog();}
}
if(previewMode){
 const css=document.createElement('style');css.textContent=`
 .mc-catalog{box-sizing:border-box;width:min(1120px,96vw);max-width:none;max-height:92dvh;padding:0;border:2px solid #7e8e74;background:#eeefe5;color:#203125;border-radius:14px;box-shadow:0 18px 70px #14201899}
 .mc-catalog[open]{display:flex;flex-direction:column}.mc-catalog::backdrop{background:#172116b3}
 .mc-catalog-head{padding:20px 22px 12px;background:#e2e9d9;border-bottom:1px solid #bbc7b4}
 .mc-catalog-title{display:flex;gap:12px;align-items:center;justify-content:space-between}.mc-catalog-title h2{margin:0;font-size:clamp(19px,4vw,29px)}
 .mc-catalog-controls{display:flex;flex-wrap:wrap;gap:8px;margin:12px 0}
 .mc-catalog-controls input,.mc-catalog-controls select{box-sizing:border-box;min-height:38px;border:1px solid #8a9b80;background:#f7f8f1;color:#203125;padding:6px 9px}
 .mc-catalog-controls input{flex:1;min-width:130px}
 .mc-catalog-tabs{display:flex;flex-wrap:wrap;gap:5px}.mc-catalog-tabs button,.mc-catalog-close{font:inherit;font-size:13px;min-height:34px;padding:5px 9px;border:1px solid #839678;background:#f3f7ef;color:#253726;border-radius:6px;cursor:pointer}
 .mc-catalog-tabs [aria-pressed=true]{background:#355b3d;color:white;border-color:#354d38}
 .mc-catalog-status{margin:8px 0 0;color:#3e5240;font-size:12px}
 .mc-catalog-grid{overflow:auto;overscroll-behavior:contain;min-height:0;padding:15px 20px;display:grid;grid-template-columns:repeat(auto-fill,minmax(min(100%,215px),1fr));gap:12px;align-content:start}
 .mc-catalog-card{display:grid;min-width:0;padding:0;text-align:left;border:1px solid #acb8a4;background:#fafbf6;color:#203125;border-radius:8px;overflow:hidden;cursor:pointer;box-shadow:none;white-space:normal}
 .mc-catalog-card:hover,.mc-catalog-card:focus-visible{outline:2px solid #54754e;outline-offset:1px}
 .mc-catalog-thumb{display:grid;place-items:center;width:100%;aspect-ratio:16/10;background:#dce4d6;overflow:hidden}
 .mc-catalog-thumb img{width:100%;height:100%;object-fit:contain}
 .mc-catalog-copy{padding:9px 10px;display:grid;gap:3px;line-height:1.3}.mc-catalog-copy strong{font-size:15px}.mc-catalog-copy span{color:#4c5c4d;font-size:12px}.mc-catalog-copy small{color:#416344;font-size:11px}
 @media(max-width:1049px){#directoryToggle{display:none}}
 @media(max-width:600px){.mc-catalog{width:100vw;max-height:96dvh;border-radius:8px}.mc-catalog-head{padding:12px}.mc-catalog-grid{grid-template-columns:repeat(2,minmax(0,1fr));padding:8px;gap:7px}.mc-catalog-copy{padding:6px}.mc-catalog-copy strong{font-size:13px}}
 `;
 document.head.append(css);
 visualCatalog=document.createElement('dialog');visualCatalog.className='mc-catalog';visualCatalog.id='visualCatalog';visualCatalog.setAttribute('aria-labelledby','visualCatalogTitle');
 visualCatalog.innerHTML='<header class="mc-catalog-head"><div class="mc-catalog-title"><h2 id="visualCatalogTitle">施工蓝图库</h2><button type="button" class="mc-catalog-close">返回模型</button></div><div class="mc-catalog-controls"><input type="search" aria-label="在蓝图库中搜索" placeholder="搜索建筑，例如电影院"><select aria-label="蓝图占地"><option value="">所有占地</option><option value="small">单区块（≤16×16）</option><option value="large">多区块</option></select></div><nav class="mc-catalog-tabs" aria-label="浏览蓝图分类"></nav><p class="mc-catalog-status" role="status"></p></header><section class="mc-catalog-grid" aria-label="蓝图缩略图"></section>';
 document.body.append(visualCatalog);
 visualSearch=visualCatalog.querySelector('input');visualSize=visualCatalog.querySelector('select');visualTabs=visualCatalog.querySelector('nav');visualStatus=visualCatalog.querySelector('.mc-catalog-status');visualCards=visualCatalog.querySelector('.mc-catalog-grid');
 visualSearch.oninput=()=>{renderVisualCatalog();visualCards.scrollTop=0;};visualSize.onchange=visualSearch.oninput;
 visualCatalog.querySelector('.mc-catalog-close').onclick=()=>visualCatalog.close();
 const launch=document.createElement('button');launch.id='visualCatalogOpen';launch.type='button';launch.className='top-btn';launch.textContent='蓝图库';launch.onclick=openVisualCatalog;
 $('directoryToggle').insertAdjacentElement('afterend',launch);
 const entry=new URLSearchParams(initialSearch);
 if(entry.get('view')==='catalog'||(!entry.has('id')&&!entry.has('mode')&&entry.get('view')!=='model'))openVisualCatalog();
}

function list(){refreshCatalogCategories();renderVisualCatalog();const q=$('search').value.trim().toLowerCase();const found=entries.filter(e=>catalogMatches(e,activeCatalogCategory,q));$('buildings').replaceChildren(...found.map(e=>{const b=document.createElement('button');b.className='building'+(e.id===selected?.id?' selected':'');b.dataset.id=e.id;b.setAttribute('aria-pressed',String(e.id===selected?.id));const img=new Image();img.className='thumb';img.alt='';if(!previewMode)img.src='./showroom-images/'+e.thumbnail;else if(e.remote?.cover){img.src=e.remote.cover;img.referrerPolicy='no-referrer';}else if(e.thumbnail)img.src=previewBase+e.thumbnail+new URL(import.meta.url).search;else img.hidden=true;img.loading=previewMode?'eager':'lazy';img.decoding='async';img.onerror=()=>{img.style.visibility='hidden'};const text=document.createElement('span');text.className='item-copy';const title=document.createElement('strong');title.textContent=e.name;const meta=document.createElement('small');meta.textContent=e.tag+' · '+(Number.isInteger(e.count)?e.count.toLocaleString('zh-CN')+' 块':'待读取');text.append(title,meta);b.append(img,text);b.onclick=()=>{select(e.id).then(()=>{if(previewMode)window.__pollConstruction?.();});closeDirectory();};return b;}));if(!found.length){const msg=document.createElement('p');msg.textContent='这个分类下没有匹配的蓝图';msg.setAttribute('role','status');$('buildings').append(msg);}}
function mark(){for(const b of $('buildings').children){const on=b.dataset.id===selected?.id;b.classList.toggle('selected',on);b.setAttribute('aria-pressed',String(on))}}
function materialList(){if(!nbt)return;$('materials').replaceChildren(...materials(nbt.blocks).map(({id,count})=>{const d=document.createElement('div');d.className='material-row';const a=document.createElement('span'),b=document.createElement('b');a.textContent=id;b.textContent=count.toLocaleString('zh-CN');d.append(a,b);return d;}));}
function panel(open){if(open)viewPanel(false);$('materialsPanel').hidden=!open;$('materialsButton').setAttribute('aria-expanded',String(open));if(open)materialList();}
// Resolve resource requirements for any new building from the existing audited Mod manifest.
let ownerIndex;
async function previewMetadata(structure){
 const [{jars},owners]=await Promise.all([modIndex(),ownerIndex??=fetch('./prepared/namespace-owners.json').then(r=>r.ok?r.json():{}).catch(()=>({}))]);
 const counts={};for(const b of structure.blocks){const ns=b.id.split(':')[0];if(ns!=='minecraft')counts[ns]=(counts[ns]||0)+1;}
 const files=new Map(),unresolvedNamespaces=[];
 for(const b of structure.blocks)for(const line of b.nbt?.RequestData?.encoded_request?.ordered_stacks?.entries??[]){const ns=line.item_stack?.id?.split(':')[0];if(ns&&ns!=='minecraft'&&!Object.hasOwn(counts,ns))counts[ns]=0;}
 for(const [ns,count] of Object.entries(counts)){
  const candidates=(owners[ns]||[]).map(f=>jars.find(j=>j.file===f)).filter(Boolean);
  const j=candidates.find(x=>x.ids.includes(ns))||candidates[0]||jars.find(x=>x.ids.includes(ns));
  if(!j){unresolvedNamespaces.push(ns);continue;}
  const row=files.get(j.file)||{...j,direct:true,blocks:0,namespaces:[]};row.blocks+=count;row.namespaces.push(ns);files.set(j.file,row);
 }
 const byProject=new Map(jars.filter(j=>j.page?.includes('modrinth.com/mod/')).map(j=>[j.page.split('/mod/')[1].split('/')[0],j]));
 const queue=[...files.values()];for(let i=0;i<queue.length;i++){const dependencies=[...(queue[i].requires||[]).map(req=>jars.find(x=>x.ids.includes(req))),...(queue[i].publisherRequires||[]).map(req=>byProject.get(req))];for(const j of dependencies){if(!j||files.has(j.file))continue;const row={...j,direct:false,blocks:0,namespaces:[]};files.set(j.file,row);queue.push(row);}}
 return {count:structure.blocks.length,dimensions:structure.dimensions,mods:[...files.values()].sort((a,b)=>Number(b.direct)-Number(a.direct)||b.blocks-a.blocks),unresolvedNamespaces};
}
function keepPreviewDownload(buffer,id,revision){
 const old=previewBuffers.get(id);if(old)URL.revokeObjectURL(old.url);
 const url=URL.createObjectURL(new Blob([buffer],{type:'application/octet-stream'}));previewBuffers.set(id,{url,revision});if(selected?.id===id)$('download').href=url;
}
async function readRemote(row){
 const buffer=row.directBuffer??await previewApi.verifiedRevision(row),structure=await readStructure(buffer);
 if(!structure.dimensions.every(v=>Number.isInteger(v)&&v>0&&v<=512)||structure.dimensions.reduce((a,b)=>a*b,1)>4000000)throw Error('建筑尺寸超出预览限制');
 const meta=await previewMetadata(structure);return {buffer,structure,meta};
}
function data(id){
 if(!dataCache.has(id)){
  const e=entries.find(x=>x.id===id);
  const remote=e?.remote;
  const seed=async()=>{const r=await fetch(previewMode?previewPath(id)+new URL(import.meta.url).search:'./blueprints/'+id+'.nbt');if(!r.ok)throw Error('NBT '+r.status);const structure=await readStructure(await r.arrayBuffer());if(previewMode){Object.assign(e,await previewMetadata(structure));e.usingSeed=true;}return structure;};
  const task=previewMode&&remote?readRemote(remote).then(({buffer,structure,meta})=>{
   if(e.remote?.revision!==remote.revision)throw Error('施工版本已变化，请重试');Object.assign(e,meta,{revision:remote.revision,usingSeed:false});keepPreviewDownload(buffer,id,remote.revision);return structure;
  }).catch(err=>{if(!e.seedFile)throw err;return seed().then(n=>{e.seedReason=String(err.message||err);return n;}); }):previewMode?previewApi.latestKnownFile(id).then(async row=>{
   const {buffer,structure,meta}=await readRemote(row);Object.assign(e,meta,{revision:row.revision,usingSeed:false});keepPreviewDownload(buffer,id,row.revision);return structure;
  }).catch(seed):seed();
  dataCache.set(id,task.catch(e=>{dataCache.delete(id);throw e}));
 }return dataCache.get(id);
}
async function resources(n,r){await Promise.all([prepared.load(),loadRequired(n,r)]);}
function batchKey(m){return [m.map?.uuid,m.color?.getHex(),m.transparent,m.alphaTest,m.side].join('|');}
function sceneKey(){return selected.id+'|'+(previewMode||world.on?selected.revision:'')+(play.on?'|play:'+play.epoch+':'+play.serial:'')+'|'+(selected.mods?.length?assets.generation:0)+'|'+(editor?.dirty?editor.version:0);}
function applyLayer(entry,limit){for(const mesh of entry.meshes){mesh.geometry.setDrawRange(0,mesh.userData.ends[Math.min(limit,mesh.userData.ends.length-1)]||0);}
 if(entry.missingMesh)entry.missingMesh.count=entry.missEnds[limit]||0;for(const x of entry.signs)x.visible=x.userData.layer<=limit;
 const shown=entry.countEnds[limit]||0,missingIds={},missing=entry.missEnds[limit]||0;for(let i=0;i<missing;i++){const id=entry.miss[i].id;missingIds[id]=(missingIds[id]||0)+1;}
 report={count:entry.count,shown,missing,missingIds,textured:entry.meshes.length,visualRepairs:entry.repairs};$('warning').hidden=!missing;$('warning').textContent=missing+' 方块待加载';$('assetStatus').textContent=missing?'缺失 '+missing+' 块：'+Object.keys(missingIds).join('、'):'材质已载入';requestFrame();}
function present(entry,k){root.clear();activeScene=entry;root.add(entry.group);scenes.delete(k);scenes.set(k,entry);applyLayer(entry,sectionHeight());prune();renderer.render(scene,play.on?play.camera:camera);perf.frames++;$('loading').hidden=true;working=false;modPanel();shopUI?.sync();perf.lastReadyMs=performance.now()-selectStart;if(!perf.firstReadyMs)perf.firstReadyMs=performance.now();requestFrame();}
function workerCompile(groups,height){cancelCompile();return new Promise((resolve,reject)=>{
 let w;try{w=new Worker(new URL('./mesh-worker.js',import.meta.url),{type:'module'});}catch(e){try{resolve(compile(groups,height));}catch(err){reject(err);}return;}
 compileWorker=w;compileReject=reject;let timeout;
 function finish(){clearTimeout(timeout);w.terminate();if(compileWorker===w){compileWorker=null;compileReject=null;}}
 function fallback(){finish();try{resolve(compile(groups,height));}catch(e){reject(e);}}
 w.onmessage=e=>{if(e.data.error){fallback();return;}finish();resolve(e.data);};w.onerror=e=>{e.preventDefault();fallback();};
 timeout=setTimeout(fallback,12000);try{w.postMessage({groups,height,id:1});}catch(e){fallback();}
 });}
const templateCache=new WeakMap();
function laundryNameplate(){
 const panel=document.createElement('canvas');panel.width=384;panel.height=176;
 const ctx=panel.getContext('2d');ctx.textAlign='center';ctx.textBaseline='middle';
 ctx.font='600 105px "Noto Sans CJK SC", "Microsoft YaHei", sans-serif';ctx.fillStyle='#f6f2e7';ctx.fillText('洗衣间',192,89,350);
 const tex=new THREE.CanvasTexture(panel);tex.colorSpace=THREE.SRGBColorSpace;
 const m=new THREE.Mesh(new THREE.PlaneGeometry(.90,.413),new THREE.MeshBasicMaterial({map:tex,transparent:true,depthWrite:false,polygonOffset:true,polygonOffsetFactor:-2}));
 m.position.z=-.243;const group=new THREE.Group();group.add(m);return group;
}
function laundryPlacard(){
 const icon=document.createElement('canvas');icon.width=icon.height=96;const g=icon.getContext('2d');
 g.lineWidth=5;g.strokeStyle='#f3f4ed';g.beginPath();g.roundRect(21,12,54,72,6);g.stroke();
 g.beginPath();g.moveTo(22,31);g.lineTo(74,31);g.moveTo(31,22);g.lineTo(36,22);g.stroke();
 g.beginPath();g.arc(48,56,15,0,Math.PI*2);g.stroke();
 g.lineWidth=3;g.beginPath();g.moveTo(37,57);g.quadraticCurveTo(43,51,49,56);g.quadraticCurveTo(55,61,59,56);g.stroke();
 const tex=new THREE.CanvasTexture(icon);tex.colorSpace=THREE.SRGBColorSpace;const m=new THREE.Mesh(new THREE.PlaneGeometry(.54,.54),new THREE.MeshBasicMaterial({map:tex,transparent:true,depthWrite:false,polygonOffset:true,polygonOffsetFactor:-2}));
 m.position.z=-.264;const group=new THREE.Group();group.add(m);return group;
}
// Mimic Create's table-cloth item pass using the actual configured item
// models and archive textures. Never replace merchandise with text or cubes.
async function pressingTubContents(block){
 if(block.id!=='kaleidoscope_tavern:pressing_tub'||block.state.tilt==='true')return null;
 const item=block.nbt?.items?.Items?.find(x=>x.Slot===0);
 if(!item||!/^kaleidoscope_tavern:(?:grape|ice_grape|gold_grape|green_grape)$/.test(item.id)||!item.count)return null;
 const ns='kaleidoscope_tavern',id=item.id.split(':')[1];
 const orig=await assets.model(ns+':item/'+id);let ref=orig?.textures?.layer0;
 for(let i=0;i<8&&ref?.startsWith('#');i++)ref=orig.textures[ref.slice(1)];
 const tex=ref&&await assets.texture(ref,ns);if(!tex)return null;
 const group=new THREE.Group(),arr=[[-.16,-.12],[.12,-.15],[-.14,.12],[.15,.14],[0,0]];
 for(let i=0;i<Math.min(arr.length,item.count);i++){
  const mat=new THREE.MeshStandardMaterial({map:tex,alphaTest:.5,side:THREE.DoubleSide,roughness:1});
  const mesh=new THREE.Mesh(new THREE.PlaneGeometry(.25,.25),mat);mesh.rotation.x=-Math.PI/2;
  mesh.rotateZ(i*.63);mesh.position.set(arr[i][0],-.18+i*.006,arr[i][1]);group.add(mesh);
 }
 return group;
}
async function shopDisplay(block){
 if(!previewMode||!block.id.startsWith('create:')||!block.id.endsWith('_table_cloth'))return null;
 const order=block.nbt?.RequestData;
 if(!order?.is_valid)return null;
 const entries=order.encoded_request?.ordered_stacks?.entries;
 if(!Array.isArray(entries)||!entries.length)return null;
 if(!await assets.model('create:block/light_gray_table_cloth'))return null;
 const group=new THREE.Group();
 for(const [i,line] of entries.slice(0,4).entries()){
  const id=line.item_stack?.id;if(typeof id!=='string'||!id.includes(':'))continue;
  const [ns,item]=id.split(':');
  if(ns==='minecraft')await vanilla().catch(()=>{});
  const actual=await assets.model(ns+':item/'+item);
  const spacing=entries.length===1?.48:.28;
  if(ns==='yuushya'&&actual?.elements?.length){
   const state={facing:'north',...(item==='snack'?{form:'0'}:{})};
   const shape=await assets.buildShape(id,state);
   if(shape){
    const box=new THREE.Box3().setFromObject(shape),size=box.getSize(new THREE.Vector3()),middle=box.getCenter(new THREE.Vector3());
    if(!box.isEmpty()&&Math.max(size.x,size.y,size.z)>0){
     const scale=Math.min(1,spacing/Math.max(size.x,size.z),.54/size.y);
     shape.scale.setScalar(scale);shape.position.set(-middle.x*scale,-.3125-box.min.y*scale,-middle.z*scale);
     shape.rotation.y=0;
     if(entries.length>1){const a=i*Math.PI*2/Math.min(entries.length,4)+Math.PI/4;shape.position.x+=Math.cos(a)*.23;shape.position.z+=Math.sin(a)*.23;}
     shape.traverse(o=>{if(o.isMesh){o.geometry=o.geometry.clone();o.material=Array.isArray(o.material)?o.material.map(m=>m.clone()):o.material.clone();}});
     group.add(shape);continue;
    }
   }
  }
  let ref=actual?.textures?.layer0;
  for(let j=0;j<8&&ref?.startsWith('#');j++)ref=actual.textures[ref.slice(1)];
  const texture=ref?await assets.texture(ref,ns):null;
  if(!texture)continue;
  const side=entries.length===1?.46:.29;
  const geo=new THREE.PlaneGeometry(side,side),mat=new THREE.MeshStandardMaterial({map:texture,alphaTest:.5,side:THREE.DoubleSide,roughness:1});
  const mesh=new THREE.Mesh(geo,mat);mesh.rotation.x=-Math.PI/2;
  const angle=i*Math.PI*2/Math.min(entries.length,4)+Math.PI/4;
  const offset=entries.length===1?0:.23;
  mesh.position.set(Math.cos(angle)*offset,-.3125,Math.sin(angle)*offset);
  mesh.userData.owned=true;mesh.userData.ownMaterial=true;group.add(mesh);
 }
 return group.children.length?group:null;
}
function template(shape){if(templateCache.has(shape))return templateCache.get(shape);shape.updateMatrixWorld(true);const parts=[];shape.traverse(o=>{if(!o.isMesh)return;const g=o.geometry,p=g.getAttribute('position'),u=g.getAttribute('uv'),n=g.getAttribute('normal'),position=new Float32Array(p.count*3),normal=new Float32Array(p.count*3),uv=new Float32Array(p.count*2),v=new THREE.Vector3(),nv=new THREE.Vector3(),nm=new THREE.Matrix3().getNormalMatrix(o.matrixWorld);
 for(let i=0;i<p.count;i++){v.fromBufferAttribute(p,i).applyMatrix4(o.matrixWorld);nv.fromBufferAttribute(n,i).applyMatrix3(nm).normalize();v.toArray(position,i*3);nv.toArray(normal,i*3);uv[i*2]=u.getX(i);uv[i*2+1]=u.getY(i);}parts.push({mat:o.material,position,normal,uv});});templateCache.set(shape,parts);return parts;}
async function render(r){if(!nbt||r!==rev)return;const n=nbt,k=sceneKey();if(scenes.has(k)){perf.cacheHits++;present(scenes.get(k),k);return;}const begin=performance.now(),height=n.dimensions[1],groups=new Map(),materialsByKey=new Map(),mats=[],jobs=[],miss=[],countEnds=new Uint32Array(height),missEnds=new Uint32Array(height);
 const plan=visualPlan(n.blocks);for(const c of plan.blocks){countEnds[c.pos[1]]++;if(c.visualCompanion&&verifiedFiles.has((selected.mods||[]).find(m=>m.namespaces.includes('yuushya'))?.file))continue;const key=modelKey(c);if(!groups.has(key))groups.set(key,[]);groups.get(key).push(c);}
 let lastYield=performance.now();
 for(const [key,cs] of groups){if(r!==rev)return;if(!shapeCache.has(key))shapeCache.set(key,cs[0].id.startsWith('minecraft:')?((previewMode||play.on||world.on)?prepared.shape(key).then(async shape=>{if(shape)return shape;await vanilla();return assets.buildShape(cs[0].id,cs[0].state);}):prepared.shape(key)):assets.buildShape(cs[0].id,cs[0].state));const shape=await shapeCache.get(key);if(r!==rev)return;if(!shape){miss.push(...cs);continue;}
 const parts=template(shape).map(p=>{const mk=batchKey(p.mat);if(!materialsByKey.has(mk)){materialsByKey.set(mk,mats.length);mats.push(p.mat);}return {material:materialsByKey.get(mk),position:p.position,normal:p.normal,uv:p.uv};});jobs.push({parts,coords:Int32Array.from(cs.flatMap(c=>c.pos))});if(performance.now()-lastYield>9){await new Promise(resolve=>setTimeout(resolve,0));lastYield=performance.now();}}
 let result;try{result=await workerCompile(jobs,height);}catch(e){if(r!==rev||e.name==='AbortError')return;throw e;}if(r!==rev)return;
 const group=new THREE.Group(),meshes=[],signs=[];for(const b of result.batches){const g=new THREE.BufferGeometry();g.setAttribute('position',new THREE.BufferAttribute(b.pos,3));g.setAttribute('normal',new THREE.BufferAttribute(b.norm,3));g.setAttribute('uv',new THREE.BufferAttribute(b.uv,2));g.computeBoundingSphere();const mesh=new THREE.Mesh(g,mats[b.material]);mesh.userData.owned=true;mesh.userData.ends=b.ends;mesh.userData.owners=b.owners;mesh.userData.owners=b.owners;group.add(mesh);meshes.push(mesh);}
 miss.sort((a,b)=>a.pos[1]-b.pos[1]);for(const c of miss)missEnds[c.pos[1]]++;for(let y=1;y<height;y++){countEnds[y]+=countEnds[y-1];missEnds[y]+=missEnds[y-1];}
 let missingMesh=null;if(miss.length){missingMesh=new THREE.InstancedMesh(missingGeo,missingMat,miss.length);const matrix=new THREE.Matrix4();miss.forEach((c,i)=>{matrix.makeTranslation(...c.pos);missingMesh.setMatrixAt(i,matrix)});group.add(missingMesh);}
 for(const c of n.blocks){const t=c.id.endsWith('_wall_sign')?signText(c.nbt,c.state):previewMode&&c.id==='yuushya:board_black_framed_acrylic'&&c.pos[0]===14&&c.pos[1]===2&&c.pos[2]===15&&c.state.facing==='south'?laundryNameplate(): previewMode&&c.id==='createdeco:gray_placard'&&c.state.facing==='south'&&c.nbt?.Item?.id==='yuushya:washing_machine'?laundryPlacard():(await pressingTubContents(c)||await shopDisplay(c));if(t){t.position.set(...c.pos);t.userData.layer=c.pos[1];t.userData.pickPos=c.pos;t.traverse(o=>{if(o.isMesh){o.userData.owned=true;o.userData.ownMaterial=true;}});group.add(t);signs.push(t);}}
 const entry={group,meshes,missingMesh,miss,missEnds,countEnds,count:n.blocks.length,signs,repairs:plan.repairs.filter(c=>!miss.some(m=>m.pos.join(',')===c.pos.join(','))),bytes:result.bytes+miss.length*64};meshBytes+=entry.bytes;perf.builds++;perf.compileMs=performance.now()-begin;present(entry,k);}
async function select(id){if(play.on)return;if(world.on)return exitWorld(id);const e=entries.find(x=>x.id===id);if(!e)return;const r=++rev;editor?.close();selectStart=performance.now();if(previewMode){const note=$('previewRevision');if(note)note.textContent='施工预览 · '+e.revision.slice(0,8);const picker=$('constructionPicker');if(picker)picker.value=id;}if($('modPanel').classList.contains('expanded'))setModsOpen(false);selected=e;nbt=null;clear();viewPanel(false);updateFeed();$('importStatus').textContent='';modPanel();busy('读取蓝图');mark();panel(false);$('name').textContent=e.name;$('tag').textContent=e.tag;$('meta').textContent='';$('download').href=previewMode?(previewBuffers.get(id)?.url||previewPath(id)):'./blueprints/'+id+'.nbt';$('download').download=id+'.nbt';try{if(!visualCatalog?.open)history.replaceState(null,'',location.pathname+'?id='+id+(manual?'&manualAssets=1':''))}catch{}try{let n=await data(id);if(r!==rev)return;if(editor){n=await editor.load(id,n);if(r!==rev)return;if(editor.dirty){const meta=await previewMetadata(n);if(r!==rev)return;e.mods=meta.mods;e.unresolvedNamespaces=meta.unresolvedNamespaces;}}nbt=n;if(previewMode){modPanel();$('previewRevision').textContent=editor?.dirty?'编辑修改 · 尚未发布':e.usingSeed?'暂用网站备份 · '+e.revision.slice(0,8):'施工预览 · '+e.revision.slice(0,8);list();}$('meta').textContent=nbt.dimensions.join(' × ')+'  ·  '+nbt.blocks.length.toLocaleString('zh-CN')+' 方块';setLayerBounds(nbt);fit();$('loadText').textContent='加载材质';await resources(nbt,r);if(r!==rev)return;await render(r);if(r===rev&&!previewMode){const i=entries.indexOf(e);for(const adjacent of [entries[i-1],entries[i+1]])if(adjacent) data(adjacent.id).catch(()=>{});}}catch(e){if(r===rev)fail(e);}}
$('search').oninput=list;$('materialsButton').onclick=()=>panel($('materialsPanel').hidden);$('materialsClose').onclick=()=>panel(false);$('settings').onclick=()=>$('resourceDialog').showModal();$('settingsClose').onclick=()=>$('resourceDialog').close();$('retryAssets').onclick=()=>{manual=false;shapeCache.clear();prepared.reset();$('resourceDialog').close();select(selected.id)};$('retry').onclick=()=>{if(manual)$('resourceDialog').showModal();else if(world.on)void redrawWorld(false);else select(selected.id)};
$('jars').onchange=async e=>{if(!e.target.files.length)return;const r=++rev;busy('读取本地材质');$('resourceDialog').close();try{await assets.addFiles([...e.target.files]);shapeCache.clear();manual=true;if(r===rev)await render(r);}catch(e){if(r===rev)fail(e);}};
$('layer').oninput=()=>{syncLayerLabel();if(activeScene&&!working)applyLayer(activeScene,sectionHeight());if(world.on)syncWorldMarkers();editor?.layer();};$('reset').onclick=()=>fit();$('front').onclick=()=>fit(true,[0,.08,-1]);$('top').onclick=()=>fit(true,[.0001,1,-.0001]);

function updateFeed(){if(!selected)return;const i=entries.indexOf(selected);$('feedIndex').textContent=(i+1)+'/'+entries.length;$('prevBuilding').disabled=i<=0;$('nextBuilding').disabled=i>=entries.length-1;}
function step(d){if(!selected||world.on)return;const i=entries.indexOf(selected)+d;if(i>=0&&i<entries.length){select(entries[i].id);canvas.animate([{transform:'translateY('+(d*30)+'px)',opacity:.65},{transform:'translateY(0)',opacity:1}],{duration:210,easing:'cubic-bezier(.2,.75,.2,1)'});const b=[...$('buildings').children].find(b=>b.dataset.id===entries[i].id);b?.scrollIntoView({block:'nearest',inline:'nearest'});}}
$('prevBuilding').onclick=()=>step(-1);$('nextBuilding').onclick=()=>step(1);
document.addEventListener('keydown',e=>{if(e.target.matches('input,textarea,button,a')||document.querySelector('dialog[open]'))return;if(e.key==='ArrowDown'||e.key==='ArrowUp'){e.preventDefault();step(e.key==='ArrowDown'?1:-1);}});
// Canvas gestures are exclusively OrbitControls: one finger rotates both axes,
// two fingers zoom/pan, wheel zooms. Feed gestures never intercept the canvas.
controls.touches.ONE=THREE.TOUCH.ROTATE;controls.touches.TWO=THREE.TOUCH.DOLLY_PAN;
controls.maxPolarAngle=Math.PI-.01;controls.minPolarAngle=.01;
let wheelAt=0;
// The entire dock is a swipe surface, including button backgrounds. The layer
// slider remains a dedicated horizontal control. A drag cancels the ensuing click.
for(const zone of [$('feedDock'),document.querySelector('.mod-heading')]){
 let swipe=null,suppressClick=false;
 zone.addEventListener('pointerdown',e=>{if(e.pointerType!=='touch'||e.target.closest('input,textarea,select')||($('modPanel').classList.contains('expanded')&&zone!==$('feedDock'))||previewMode)return;swipe={id:e.pointerId,x:e.clientX,y:e.clientY,drag:false};suppressClick=false;});
 zone.addEventListener('pointermove',e=>{if(!swipe||swipe.id!==e.pointerId)return;const dx=e.clientX-swipe.x,dy=e.clientY-swipe.y;if(Math.abs(dy)>10&&Math.abs(dy)>Math.abs(dx)*1.2){swipe.drag=true;zone.setPointerCapture(e.pointerId);zone.style.transform='translateY('+Math.max(-14,Math.min(14,dy*.10))+'px)';}});
 const end=e=>{if(!swipe||swipe.id!==e.pointerId)return;const dx=e.clientX-swipe.x,dy=e.clientY-swipe.y;const drag=swipe.drag;swipe=null;zone.style.transform='';if(drag){suppressClick=true;if(e.type!=='pointercancel'&&Math.abs(dy)>30&&Math.abs(dy)>Math.abs(dx)*1.2)step(dy<0?1:-1);}};
 zone.addEventListener('pointerup',end);zone.addEventListener('pointercancel',end);zone.addEventListener('click',e=>{if(suppressClick){suppressClick=false;e.preventDefault();e.stopImmediatePropagation();}},true);
 zone.addEventListener('wheel',e=>{if(previewMode||($('modPanel').classList.contains('expanded')&&zone!==$('feedDock'))||Math.abs(e.deltaY)<20||e.ctrlKey||e.shiftKey||e.target.closest('input'))return;e.preventDefault();if(performance.now()-wheelAt>350){wheelAt=performance.now();step(e.deltaY>0?1:-1);}},{passive:false});
}
function showLibrary(){const rows=[...storedFiles.values()];$('librarySummary').textContent=rows.length+' 个资源 · '+(rows.reduce((n,r)=>n+r.size,0)/1048576).toFixed(1)+' MB';$('libraryList').replaceChildren();if(!rows.length){const p=document.createElement('p');p.className='empty-state';p.textContent='暂无支持资源';$('libraryList').append(p);}for(const m of rows){const row=document.createElement('div');row.className='library-row';const text=document.createElement('div'),name=document.createElement('b'),meta=document.createElement('small');name.textContent=m.name;meta.textContent=m.version+' · '+(m.size/1048576).toFixed(1)+' MB';text.append(name,meta);const remove=document.createElement('button');remove.textContent='移除';remove.onclick=async()=>{await library.remove(m.sha256);storedFiles.delete(m.sha256);verifiedFiles.delete(m.file);assets.archives=assets.archives.filter(a=>a.name.split('!/')[0]!==m.file);assets.rebuildIndex();assets.generation++;assets.jsonCache.clear();assets.modelCache.clear();assets.shapeCache.clear();assets.textureCache.clear();shapeCache.clear();libraryBadge();showLibrary();modPanel();if(nbt&&!working)await render(++rev);};row.append(text,remove);$('libraryList').append(row);}}
$('libraryOpen').onclick=()=>{showLibrary();$('libraryDialog').showModal();};$('libraryClose').onclick=()=>$('libraryDialog').close();
function setModsOpen(on){$('modPanel').classList.toggle('expanded',on);$('modToggle').textContent=on?'收起':'查看资源';$('modToggle').setAttribute('aria-expanded',String(on));if(on){viewPanel(false);panel(false);closeDirectory();}document.body.classList.toggle('resources-open',on);}
$('modToggle').onclick=()=>setModsOpen(!$('modPanel').classList.contains('expanded'));
document.addEventListener('keydown',e=>{if(e.key==='Escape'&&$('modPanel').classList.contains('expanded'))setModsOpen(false);});


$('downloadAll').onclick=async()=>{const mods=selected?.mods||[];const button=$('downloadAll');button.disabled=true;let failed=[];for(const m of mods){if(storedFiles.has(m.sha256))continue;$('importStatus').textContent='下载 '+m.name;try{await downloadMod(m);}catch(e){failed.push(m.name+'：'+e.message);}}button.disabled=false;$('importStatus').textContent=failed.length?failed.join('；'):'所需资源已加入支持库';if(nbt&&!working)await render(++rev);modPanel();};
function viewPanel(open){$('viewPanel').hidden=!open;$('viewToggle').setAttribute('aria-expanded',String(open));}
$('viewToggle').onclick=()=>viewPanel($('viewPanel').hidden);$('viewClose').onclick=()=>viewPanel(false);
function closeDirectory(){document.body.classList.remove('directory-open');$('directoryToggle').setAttribute('aria-expanded','false');}
$('directoryToggle').onclick=()=>{const open=document.body.classList.toggle('directory-open');$('directoryToggle').setAttribute('aria-expanded',String(open));};
$('directoryClose').onclick=closeDirectory;


const WORLD_GRID=33,WORLD_VIEW=7,WORLD_CHUNK=16,WORLD_KEY='mc-studio-world-composer-v1',WORLD_MAX=160,WORLD_LIMIT=1000000,WORLD_BLOCK_LIMIT=320000;
const world={on:false,last:'',cells:[],version:0,focus:null,pending:false,ui:null,move:null,drag:null,armed:false,rotation:0,history:[],draftVersion:0,previewModels:new Map(),previewPending:new Map(),previousLeft:null};
function footprint(d,r=0){
 const w=Math.ceil((d?.[0]||16)/16),z=Math.ceil((d?.[2]||16)/16);
 return r%2===0?[w,z]:[z,w];
}
function plotInside(p,c,d=c.d){
 const [w,h]=footprint(d,c.r);return p.x>=c.x&&p.x<c.x+w&&p.z>=c.z&&p.z<c.z+h;
}
function plotsOverlap(a,b){
 const [aw,ah]=footprint(a.d,a.r),[bw,bh]=footprint(b.d,b.r);
 return a.x<b.x+bw&&a.x+aw>b.x&&a.z<b.z+bh&&a.z+ah>b.z;
}
function validPlot(p){return p&&Number.isInteger(p.x)&&Number.isInteger(p.z)&&Math.abs(p.x)<=WORLD_LIMIT&&Math.abs(p.z)<=WORLD_LIMIT;}
function normalizeWorld(value){
 if(!Array.isArray(value))return [];
 const result=[],seen=new Set();
 for(const q of value){
  if(!q||typeof q.id!=='string'||!/^[a-z0-9][a-z0-9_-]{0,63}$/.test(q.id)||!validPlot(q)||!Number.isInteger(q.r)||q.r<0||q.r>3)continue;
  const identity=q.x+','+q.z;if(seen.has(identity))continue;seen.add(identity);
  const d=Array.isArray(q.d)&&q.d.length===3&&q.d.every(n=>Number.isInteger(n)&&n>0&&n<=512)?q.d:undefined;
  result.push({id:q.id,x:q.x,z:q.z,r:q.r,...(d?{d}:{}),...(Number.isInteger(q.blocks)&&q.blocks>=0?{blocks:q.blocks}:{})});if(result.length===WORLD_MAX)break;
 }
 return result;
}
const structuralGrade={corner_tavern:5};
function combineWorld(cells,structures){
 const usable=cells.map(c=>[c,structures.get(c.id)]).filter(([,s])=>!!s);
 const yBase=Math.max(0,...usable.map(([c])=>structuralGrade[c.id]||0));
 const out={dimensions:[WORLD_VIEW*WORLD_CHUNK,1,WORLD_VIEW*WORLD_CHUNK],blocks:[],dataVersion:3955,entityCount:0,blockEntityCount:0};
 for(const [c,s] of usable){
  const [w,h,d]=s.dimensions,dy=yBase-(structuralGrade[c.id]||0);
  out.dimensions[1]=Math.max(out.dimensions[1],dy+h);
  for(const b of s.blocks){
   const [a,y,t]=b.pos;const [x,z]=[[a,t],[d-1-t,a],[w-1-a,d-1-t],[t,w-1-a]][c.r];
   const st=c.r?{...(rotateState(b.state,c.r)||b.state)}:b.state;
   if(c.r){
    const dirs=['north','east','south','west'],old=b.state||{};
    for(let i=0;i<4;i++)if(Object.hasOwn(old,dirs[i]))delete st[dirs[i]];
    for(let i=0;i<4;i++)if(Object.hasOwn(old,dirs[i]))st[dirs[(i+c.r)%4]]=old[dirs[i]];
   }
   out.blocks.push({...b,state:st,pos:[c.x*16+x,dy+y,c.z*16+z]});
   if(b.nbt)out.blockEntityCount++;
  }
 }
 return {out,usable:usable.length,yBase};
}
let worldStage=null;
function plotAt(x,z){
 const p={x:Math.floor((x+.5)/16),z:Math.floor((z+.5)/16)};
 return validPlot(p)?p:null;
}
function cellAt(p){return p&&world.cells.find(c=>plotInside(p,c));}
function worldEntry(id){return entries.find(e=>e.id===id);}
function worldDimensions(id){return world.previewModels.get(id)?.dimensions||worldEntry(id)?.dimensions;}
function loadWorldTemplate(id){
 if(!id||world.previewModels.has(id))return Promise.resolve(world.previewModels.get(id));
 if(world.previewPending.has(id))return world.previewPending.get(id);
 const promise=data(id).then(n=>{if(world.previewModels.size>=12)world.previewModels.delete(world.previewModels.keys().next().value);world.previewModels.set(id,n);return n;}).finally(()=>world.previewPending.delete(id));
 world.previewPending.set(id,promise); return promise;
}
function warmWorldTemplate(id){
 if(id)void loadWorldTemplate(id).then(()=>{if(world.on)syncWorldMarkers();}).catch(()=>{if(world.on&&world.ui.picker.value===id)world.ui.status.textContent='模板读取失败，请重新选择。';});
}
function worldDraft(p,id,drop=false){
 if(!p)return null;
 const moving=world.move;
 if(!moving&&!drop&&!world.armed)return null;
 const chosen= moving?.id||id||world.ui?.picker.value;
 const d=moving?.d||worldDimensions(chosen),r=world.rotation;
 return chosen?{id:chosen,x:p.x,z:p.z,r,d}:null;
}
function worldConflict(candidate,ignore){
 if(!candidate?.d)return false;
 const [w,h]=footprint(candidate.d,candidate.r);
 return !validPlot(candidate)||!validPlot({x:candidate.x+w-1,z:candidate.z+h-1})||world.cells.some(c=>c!==ignore&&plotsOverlap(candidate,c));
}
function rememberWorld(){
 world.history.push({cells:world.cells.map(c=>({...c})),focus:world.focus?{...world.focus}:null});
 if(world.history.length>25)world.history.shift();
}
function undoWorld(){
 if(world.pending||!world.history.length)return;
 const snap=world.history.pop();world.cells=snap.cells;world.focus=snap.focus;world.move=null;world.armed=false;world.draftVersion++;
 void redrawWorld(true);
}
async function chooseWorldPlot(p,id=world.ui?.picker.value,drop=false){
 if(!p||!world.on||world.pending)return;
 const moving=world.move,occupied=cellAt(p),candidate=worldDraft(p,id,drop);
 if(occupied&&!moving&&!drop&&!world.armed){
  world.focus={x:occupied.x,z:occupied.z};refreshWorldUI();
  world.ui.status.textContent=(worldEntry(occupied.id)?.name||occupied.id)+' · '+occupied.r*90+'°';return;
 }
 if(!candidate){world.focus=null;refreshWorldUI();world.ui.status.textContent='点已有建筑选择，或先选一个待放模板。';return;}
 if(!moving&&world.cells.length>=WORLD_MAX){world.ui.status.textContent='这一布局已达到浏览器安全容量。';return;}
 const epoch=++world.draftVersion;
 try{
  const model=await loadWorldTemplate(candidate.id);if(!world.on||epoch!==world.draftVersion||world.pending)return;
  candidate.d=model.dimensions;
  if(worldConflict(candidate,moving)){world.ui.status.textContent='占地和现有建筑重叠，未放置。移动到绿色位置再试。';syncWorldMarkers();return;}
  const loadedTotal=world.cells.filter(c=>c!==moving).reduce((n,c)=>n+(c.blocks||worldEntry(c.id)?.count||0),0);
  if(loadedTotal+model.blocks.length>WORLD_BLOCK_LIMIT){world.ui.status.textContent='这一布局已达到浏览器方块预算，未放置。';return;}
  rememberWorld();
  const cell={...candidate,blocks:model.blocks.length};
  if(moving)Object.assign(moving,cell);else world.cells.push(cell);
  world.focus={x:cell.x,z:cell.z};world.move=null;
  if(matchMedia('(max-width:720px)').matches)closeDirectory();
  await redrawWorld(true);
 }catch(e){if(world.on&&epoch===world.draftVersion)world.ui.status.textContent='模板没有加载，未占地：'+e.message;}
}
function stopWorldPlacement(){
 world.move=null;world.armed=false;world.drag=null;world.draftVersion++;refreshWorldUI();
}
function rotateWorld(d){
 if(!world.on||world.pending)return;
 if(world.armed||world.move||world.drag){
  world.rotation=(world.rotation+d+4)%4;world.draftVersion++;syncWorldMarkers();return;
 }
 const c=cellAt(world.focus);if(!c)return;
 const next={...c,r:(c.r+d+4)%4};
 if(worldConflict(next,c)){world.ui.status.textContent='旋转后占地重叠，未旋转。';return;}
 rememberWorld();c.r=next.r;void redrawWorld(true);
}
function removeWorld(){
 if(world.pending)return;
 const c=cellAt(world.focus);if(!c)return;
 rememberWorld();world.cells=world.cells.filter(e=>e!==c);world.focus=null;world.move=null;world.armed=false;world.draftVersion++;
 void redrawWorld(true);
}
function installWorldStage(){
 const span=WORLD_CHUNK*WORLD_GRID;
 const grid=new THREE.GridHelper(span,WORLD_GRID,0x6f857b,0x9cb1a3);
 grid.material.transparent=true;grid.material.opacity=.72;
 const bed=new THREE.Mesh(new THREE.PlaneGeometry(span,span),new THREE.MeshBasicMaterial({color:0xdce5d8}));
 bed.rotation.x=-Math.PI/2;
 const marker=(c,a)=>{const g=new THREE.Group(),plane=new THREE.Mesh(new THREE.PlaneGeometry(15.8,15.8),new THREE.MeshBasicMaterial({color:c,transparent:true,opacity:a,depthWrite:false,polygonOffset:true,polygonOffsetFactor:-3,side:THREE.DoubleSide}));plane.rotation.x=-Math.PI/2;g.add(plane);
 const edge=new THREE.LineLoop(new THREE.BufferGeometry().setFromPoints([[-7.8,0,-7.8],[7.8,0,-7.8],[7.8,0,7.8],[-7.8,0,7.8]].map(p=>new THREE.Vector3(...p))),new THREE.LineBasicMaterial({color:c,depthWrite:false}));g.add(edge);return g;};
 const hover=marker(0x4b8066,.15),active=marker(0x2f6954,.21);
 const group=new THREE.Group();group.visible=false;group.add(bed,grid,hover,active);scene.add(group);
 const ghost=new THREE.Group();ghost.visible=false;group.add(ghost);
 const ray=new THREE.Raycaster(),ndc=new THREE.Vector2(),floor=new THREE.Plane(new THREE.Vector3(0,1,0),-.5),point=new THREE.Vector3();
 const hit=(e,models=false)=>{
  const r=canvas.getBoundingClientRect();
  if(!r.width||!r.height)return null;
  ndc.set((e.clientX-r.left)/r.width*2-1,1-(e.clientY-r.top)/r.height*2);
  camera.updateMatrixWorld();ray.setFromCamera(ndc,camera);
  if(models&&activeScene&&!world.armed){
   const b=ray.intersectObjects(activeScene.meshes,false)[0];
   if(b){const p=plotAt(b.point.x,b.point.z);if(cellAt(p))return p;}
  }
  floor.constant=-(worldStage.grade+.5);
  return ray.ray.intersectPlane(floor,point)?plotAt(point.x,point.z):null;
 };
 let start=null,pointerCount=0,hoverRAF=0,lastMove=null,keyboardPlot={x:3,z:3};
 function moveHover(e){
  lastMove=e;
  if(hoverRAF)return;
  hoverRAF=requestAnimationFrame(()=>{hoverRAF=0;if(!world.on)return;worldStage.over=hit(lastMove);syncWorldMarkers();});
 }
 canvas.addEventListener('pointerdown',e=>{if(!world.on||e.button!==0)return;pointerCount++;
  if(pointerCount>1){start=null;return;}
  start={id:e.pointerId,x:e.clientX,y:e.clientY};});
 canvas.addEventListener('pointermove',e=>{if(!world.on)return;if(e.pointerType!=='touch'&&pointerCount===0)moveHover(e);
  if(start&&Math.hypot(e.clientX-start.x,e.clientY-start.y)>7)start=null;});
 canvas.addEventListener('pointerup',e=>{if(!world.on)return;pointerCount=Math.max(0,pointerCount-1);
  if(start?.id!==e.pointerId)return;const was=start;start=null;
  if(!world.pending&&Math.hypot(e.clientX-was.x,e.clientY-was.y)<=7){const p=hit(e,!world.move);if(e.pointerType==='touch'&&(world.armed||world.move)&&p&&(worldStage.over?.x!==p.x||worldStage.over?.z!==p.z)){worldStage.over=p;syncWorldMarkers();}else void chooseWorldPlot(p);}});
 canvas.addEventListener('pointercancel',()=>{pointerCount=Math.max(0,pointerCount-1);start=null;});
 canvas.addEventListener('pointerleave',()=>{if(!world.on)return;worldStage.over=null;syncWorldMarkers();});
 canvas.addEventListener('dragover',e=>{if(!world.on||!world.drag)return;e.preventDefault();e.dataTransfer.dropEffect='copy';moveHover(e);});
 canvas.addEventListener('drop',e=>{if(!world.on||!world.drag)return;e.preventDefault();const id=world.drag;world.drag=null;worldStage.over=null;chooseWorldPlot(hit(e),id,true);syncWorldMarkers();});
 canvas.addEventListener('keydown',e=>{if(!world.on)return;
  const step={ArrowLeft:[-1,0],ArrowRight:[1,0],ArrowUp:[0,-1],ArrowDown:[0,1]}[e.key];
  if(step){e.preventDefault();e.stopPropagation();keyboardPlot={x:Math.max(-WORLD_LIMIT,Math.min(WORLD_LIMIT,keyboardPlot.x+step[0])),z:Math.max(-WORLD_LIMIT,Math.min(WORLD_LIMIT,keyboardPlot.z+step[1]))};worldStage.over=keyboardPlot;syncWorldMarkers();}
  else if(e.key==='Enter'||e.key===' '){e.preventDefault();e.stopPropagation();void chooseWorldPlot(worldStage.over||keyboardPlot);}
 });
 worldStage={group,grid,bed,hover,active,ghost,over:null,grade:0,ghostKey:'',span};
 controls.addEventListener('change',()=>{if(world.on){if(lastMove&&pointerCount===0&&worldStage.over)worldStage.over=hit(lastMove);syncWorldMarkers();}});
 document.addEventListener('keydown',e=>{
  if(!world.on||e.defaultPrevented||e.target?.closest?.('input,textarea,select,[contenteditable],dialog[open]'))return;
  const k=e.key.toLowerCase();
  if((e.ctrlKey||e.metaKey)&&k==='z'){e.preventDefault();undoWorld();return;}
  if(e.ctrlKey||e.metaKey||e.altKey)return;
  if(k==='q'||k==='e'){e.preventDefault();rotateWorld(k==='q'?-1:1);}
  else if(k==='delete'||k==='backspace'){e.preventDefault();removeWorld();}
  else if(k==='escape'){e.preventDefault();stopWorldPlacement();}
  else if(k==='m'&&!world.pending){e.preventDefault();world.ui.move.click();}
  else if(['w','a','s','d'].includes(k)){
   e.preventDefault();const delta={w:[0,-16],a:[-16,0],s:[0,16],d:[16,0]}[k];
   controls.target.x+=delta[0];controls.target.z+=delta[1];camera.position.x+=delta[0];camera.position.z+=delta[1];controls.update();syncWorldMarkers();
  }
 });
 window.__worldPlanner={screen(x,z){const rect=canvas.getBoundingClientRect(),p=new THREE.Vector3(x*16+7.5,worldStage.grade+.5,z*16+7.5).project(camera);return{x:rect.left+(p.x+1)*rect.width/2,y:rect.top+(1-p.y)*rect.height/2};},get state(){const p=worldStage.over,c=worldDraft(p,world.drag,!!world.drag);return {on:world.on,pending:world.pending,cells:world.cells.map(x=>({...x})),hover:p,draft:c?{...c,blocked:worldConflict(c,world.move)}:null,ghost:worldStage.ghost.visible,target:[controls.target.x,controls.target.z],footprint:c?footprint(c.d,c.r):null};}};
}

function setWorldGhost(draft,blocked){
 const w=worldStage,model=draft&&world.previewModels.get(draft.id),g=w.ghost;
 const key=model?draft.id+'|'+draft.r:'';
 if(w.ghostKey!==key){
  for(const mesh of g.children){mesh.geometry.dispose();mesh.material.dispose();}
  g.clear();w.ghostKey=key;
  if(model){
   const [sx,,sz]=model.dimensions,solid=new Set(model.blocks.map(b=>b.pos.join(',')));
   const edge=model.blocks.filter(b=>{const [x,y,z]=b.pos;return !solid.has([x,y+1,z].join(','))||!solid.has([x-1,y,z].join(','))||!solid.has([x+1,y,z].join(','))||!solid.has([x,y,z-1].join(','))||!solid.has([x,y,z+1].join(','));});
   const stride=Math.max(1,Math.ceil(edge.length/2300)),points=edge.filter((_,i)=>i%stride===0);
   if(points.length){
    const mesh=new THREE.InstancedMesh(new THREE.BoxGeometry(.94,.94,.94),new THREE.MeshBasicMaterial({color:0x70d49a,transparent:true,opacity:.31,depthWrite:false}),points.length),m=new THREE.Matrix4();
    points.forEach((b,i)=>{const [x,y,z]=b.pos,[a,c]=[[x,z],[sz-1-z,x],[sx-1-x,sz-1-z],[z,sx-1-x]][draft.r];m.makeTranslation(a,y,c);mesh.setMatrixAt(i,m);});
    mesh.instanceMatrix.needsUpdate=true;mesh.computeBoundingSphere();g.add(mesh);
   }
  }
 }
 g.visible=!!(draft&&model&&g.children.length);
 if(g.visible){g.position.set(draft.x*16,w.grade-(structuralGrade[draft.id]||0),draft.z*16);g.children[0].material.color.setHex(blocked?0xe96369:0x70d49a);}
}
function syncWorldMarkers(){
 if(!worldStage)return;if(play.on){worldStage.group.visible=false;return;}
 const w=worldStage,visible=world.on;
 w.group.visible=visible&&sectionHeight()>=w.grade;
 const near=plotAt(controls.target.x,controls.target.z);
 const gx=(near?.x||0)*16+7.5,gz=(near?.z||0)*16+7.5;
 w.grid.position.set(gx,w.grade+.53,gz);w.bed.position.set(gx,w.grade+.49,gz);
 const draft=visible?worldDraft(w.over,world.drag,!!world.drag):null,blocked=worldConflict(draft,world.move);
 const selectedCell=cellAt(world.focus);
 for(const [mesh,p,d,r,color] of [[w.hover,w.over,draft?.d,draft?.r,blocked?0xd45051:0x4b8066],[w.active,selectedCell,selectedCell?.d,selectedCell?.r,0x2f6954]]){
  mesh.visible=visible&&!!p;if(!p)continue;
  const [ww,dd]=footprint(d,r);
  mesh.scale.set(ww,1,dd);mesh.position.set(p.x*16+ww*8-.5,w.grade+.56,p.z*16+dd*8-.5);
  for(const child of mesh.children)child.material.color.setHex(color);
 }
 setWorldGhost(draft,blocked);
 if(world.ui&&visible){
  const p=w.over||world.focus;
  if(draft){const [aw,ah]=footprint(draft.d,draft.r);world.ui.hint.textContent=(worldEntry(draft.id)?.name||draft.id)+' · '+aw+'×'+ah+' 区块 · '+draft.r*90+'° · '+(blocked?'占地冲突':draft.d?'点击放置':'读取占地');}
  else world.ui.hint.textContent=p?'区块 '+(p.x+1)+'，'+(p.z+1)+(cellAt(p)?' · 点击选中（Delete 删除）':' · 选择待放模板'):'左键拖动旋转 · 右键平移 · 滚轮缩放 · 点击放置';
 }
 requestFrame();
}
function installWorldComposer(){
 const el=(tag,attrs={})=>Object.assign(document.createElement(tag),attrs),button=(id,txt)=>el('button',{id,textContent:txt,type:'button'});
 const toggle=button('worldToggle','大世界');toggle.className='world-toggle';$('search').after(toggle);
 const catalogWorld=button('visualCatalogWorld','进入大世界');catalogWorld.className='mc-catalog-close';visualCatalog?.querySelector('.mc-catalog-controls')?.append(catalogWorld);catalogWorld.onclick=()=>{visualCatalog.close();void openWorld();};
 const style=el('style',{textContent:`
.world-toggle,.world-dock-open,.world-head button,.world-actions button{font:inherit;font-weight:650;border:1px solid #8d9a83;background:#e5eadc;color:#334634;padding:6px 8px;min-height:34px;cursor:pointer}
.world-toggle{width:100%;margin:5px 0}
.world-composer{padding:8px 3px;color:#2b3930;min-width:0;overflow:auto}.world-composer small{display:block;font-size:11px;margin:6px 0}
.world-head,.world-actions{display:flex;gap:4px;align-items:center;justify-content:space-between;margin-bottom:7px}.world-head button,.world-actions button{font-size:11px;padding:3px 4px;min-height:30px}
.world-composer label{display:block;font-size:12px}.world-composer select{font:inherit;display:block;width:100%;min-width:0;background:#f7f8f2;border:1px solid #8d9a83;padding:6px;margin:3px 0}
.world-status{font-size:12px;line-height:1.45;min-height:20px}
.world-tile-card{border:1px solid #b3c2b4;background:#e6ede0;padding:9px;margin:8px 0;display:grid;gap:7px;cursor:grab;color:#315946;user-select:none}
.world-tile-card:active{cursor:grabbing}.world-tile-card img{width:100%;max-height:95px;object-fit:contain;background:#e4e9de}.world-tile-card img[hidden]{display:none}.world-tile-card b{font-size:12px}.world-tile-card small{margin:0}
.world-composer-active #stage{position:relative}.world-composer-active #canvas{cursor:crosshair}.world-stage-hint{position:absolute;z-index:2;top:8px;left:10px;max-width:calc(100% - 155px);pointer-events:none;color:#284333;background:#f3f5ebee;padding:6px 9px;border:1px solid #b3c5b4;font-size:12px}
.world-stage-hint[hidden]{display:none}.world-actions{flex-wrap:wrap;justify-content:flex-start}.world-actions button{flex:1 0 45%}
.world-composer-active #buildings,.world-composer-active label:has(#catalogCategory),.world-composer-active #search,.world-composer-active #editPanel,.world-composer-active #constructionPicker,.world-composer-active #previewRefresh,.world-composer-active #download,.world-composer-active #editToggle{display:none!important}.world-dock-open{display:none}.world-composer-active .world-dock-open{margin-bottom:5px}
@media(max-width:1049px){.world-composer-active .world-dock-open{display:block;width:100%}}
`});document.head.append(style);
 const panel=el('section',{id:'worldComposer',className:'world-composer',hidden:true});panel.setAttribute('aria-label','大世界拼装');
 const header=el('div',{className:'world-head'}),heading=el('strong',{textContent:'大世界拼装'}),exit=button('worldExit','返回蓝图库');header.append(heading,exit);
 const label=el('label',{textContent:'建筑或道路模板'}),picker=el('select',{id:'worldTemplate'});picker.setAttribute('aria-label','建筑或道路模板');label.append(picker);
 const chip=el('div',{className:'world-tile-card',draggable:true}),chipImage=new Image(),chipTitle=el('b'),chipHelp=el('small',{textContent:'点此进入摆放，或拖到地面。'});chipImage.alt='';chipImage.draggable=false;chip.append(chipImage,chipTitle,chipHelp);
 const actions=el('div',{className:'world-actions'}),left=button('worldLeft','↶ 左转'),right=button('worldRight','↷ 右转'),move=button('worldMove','移动'),remove=button('worldRemove','删除'),stop=button('worldStop','停止摆放'),undo=button('worldUndo','撤销');actions.append(left,right,move,remove,stop,undo);
 const status=el('div',{id:'worldStatus',className:'world-status'});status.setAttribute('role','status');
 panel.append(header,label,chip,el('small',{textContent:'每格 16×16。左键拖动旋转、右键拖动平移、滚轮缩放、WASD 平移、Q/E 转向、M 移动、Delete 删除、Ctrl+Z 撤销、Esc 停放。布局保存在当前浏览器。'}),actions,status);
 $('buildings').before(panel);
 const mobile=button('worldDockOpen','选择模板');mobile.className='world-dock-open';mobile.hidden=true;$('feedDock').prepend(mobile);
 const hint=el('div',{className:'world-stage-hint',hidden:true});hint.setAttribute('aria-live','off');$('stage').append(hint);
 world.ui={toggle,panel,header,exit,picker,chip,chipImage,chipTitle,left,right,move,remove,stop,undo,status,mobile,hint};
 installWorldStage();
 chip.addEventListener('dragstart',e=>{if(!picker.value||world.pending){e.preventDefault();return;}world.drag=picker.value;world.rotation=0;warmWorldTemplate(world.drag);e.dataTransfer.effectAllowed='copy';e.dataTransfer.setData('text/plain',picker.value);});
 chip.addEventListener('dragend',()=>{world.drag=null;worldStage.over=null;syncWorldMarkers();});
 const arm=()=>{world.move=null;world.focus=null;world.armed=!!picker.value;world.rotation=0;world.draftVersion++;warmWorldTemplate(picker.value);refreshWorldUI();closeDirectory();canvas.focus({preventScroll:true});};
 picker.onchange=arm;chip.onclick=arm;stop.onclick=()=>{stopWorldPlacement();closeDirectory();canvas.focus({preventScroll:true});};undo.onclick=undoWorld;
 try{world.cells=normalizeWorld(JSON.parse(localStorage.getItem(WORLD_KEY)||'[]'));}catch{}
 toggle.onclick=()=>void openWorld();
 exit.onclick=()=>void exitWorld();
 mobile.onclick=()=>{$('directoryToggle').click();};
 left.onclick=()=>rotateWorld(-1);right.onclick=()=>rotateWorld(1);
 move.onclick=()=>{const moving=world.move?null:cellAt(world.focus);world.move=moving;world.armed=false;world.rotation=moving?.r||0;world.draftVersion++;if(moving)warmWorldTemplate(moving.id);refreshWorldUI();status.textContent=moving?'鼠标预览新占地，点绿色区块确定。':'已取消移动。';closeDirectory();canvas.focus({preventScroll:true});};
 remove.onclick=removeWorld;
 refreshWorldUI();
}
function refreshWorldUI(){
 if(!world.ui)return;
 const {picker,left,right,move,remove,stop,undo,chipImage,chipTitle}=world.ui,value=picker.value;
 picker.replaceChildren(...entries.map(e=>{const o=document.createElement('option');o.value=e.id;o.textContent=e.name;return o;}));
 if(entries.some(e=>e.id===value))picker.value=value;
 const entry=entries.find(e=>e.id===picker.value);
 const cover=entry?.remote?.cover||(entry?.thumbnail?(previewMode?previewBase:'./showroom-images/')+entry.thumbnail+new URL(import.meta.url).search:'');
 chipTitle.textContent=entry?.name||'选择模板';chipImage.hidden=!cover;
 if(cover&&chipImage.getAttribute('src')!==cover)chipImage.src=cover;
 const selectedCell=cellAt(world.focus);
 const can=!!selectedCell&&!world.pending,placing=!!(world.armed||world.move);left.disabled=right.disabled=world.pending||!(can||placing);move.disabled=remove.disabled=!can;stop.disabled=!placing;undo.disabled=world.pending||!world.history.length;
 move.textContent=world.move?'取消移动':'移动';
 syncWorldMarkers();
}
async function openWorld(){
 if(!world.ui||world.pending||play.on)return;
 if(!world.on){world.last=selected?.id||entries[0]?.id||'';world.on=true;world.fitPending=true;world.previousLeft=controls.mouseButtons.LEFT;controls.mouseButtons.LEFT=THREE.MOUSE.ROTATE;visualCatalog?.close();editor?.close();document.body.classList.add('world-composer-active');canvas.tabIndex=0;canvas.setAttribute('aria-label','大世界地面网格；方向键移动光标，回车放置');closeDirectory();
  const ui=world.ui;ui.panel.hidden=false;ui.toggle.hidden=true;ui.mobile.hidden=false;ui.hint.hidden=false;
  for(const id of ['download','editToggle','constructionPicker','previewRefresh'])if($(id))$(id).hidden=true;
  try{history.replaceState(null,'',location.pathname+'?mode=world')}catch{}
 }
 await redrawWorld(false);
}
async function exitWorld(id){
 if(!world.on||play.on)return;
 world.on=false;world.pending=false;world.drag=null;world.move=null;world.armed=false;world.draftVersion++;if(world.previousLeft!==null)controls.mouseButtons.LEFT=world.previousLeft;worldStage.over=null;document.body.classList.remove('world-composer-active');canvas.removeAttribute('tabindex');canvas.setAttribute('aria-label','建筑三维模型');syncWorldMarkers();
 const ui=world.ui;ui.panel.hidden=true;ui.toggle.hidden=false;ui.mobile.hidden=true;ui.hint.hidden=true;
 closeDirectory();
 for(const id of ['download','editToggle','constructionPicker','previewRefresh'])if($(id))$(id).hidden=false;
 const target=entries.find(e=>e.id===(id||world.last))||entries[0];if(target)await select(target.id);
}
async function redrawWorld(save){
 if(!world.on||world.pending||play.on)return;
 const {status}=world.ui;world.pending=true;refreshWorldUI();
 let saved=true;if(save)try{localStorage.setItem(WORLD_KEY,JSON.stringify(world.cells));}catch{saved=false;}
 const r=++rev;selectStart=performance.now();
 try{
  if(!world.cells.length){
   worldStage.grade=0;nbt={dimensions:[WORLD_VIEW*16,1,WORLD_VIEW*16],blocks:[]};clear();working=false;selected={id:'world-assembly',revision:'empty',name:'大世界拼装',mods:[]};
   $('loading').hidden=true;$('warning').hidden=true;$('assetStatus').textContent='';modPanel();
   $('name').textContent='大世界拼装';$('tag').textContent='选择模板，点空白区块放置';$('meta').textContent='0 个模板';$('previewRevision').textContent='浏览器拼装';
   $('layer').max=0;$('layer').value=0;syncLayerLabel();if(world.fitPending){fit(true,[1,1.55,-1.55]);world.fitPending=false;}syncWorldMarkers();status.textContent='选择一个模板，移动鼠标查看占地。';return;
  }
  status.textContent='正在拼装…';busy('正在合并蓝图');
  const models=new Map();await Promise.all([...new Set(world.cells.map(x=>x.id))].map(async id=>{if(entries.some(e=>e.id===id))try{models.set(id,await data(id));}catch{}}));if(r!==rev||!world.on)return;
  for(const c of world.cells){const n=models.get(c.id);if(n){c.d=n.dimensions;c.blocks=n.blocks.length;}}
  const {out,usable,yBase}=combineWorld(world.cells,models),meta=await previewMetadata(out);if(r!==rev||!world.on)return;
  selected={id:'world-assembly',revision:String(++world.version),name:'大世界拼装',mods:meta.mods,unresolvedNamespaces:meta.unresolvedNamespaces};
  nbt=out;clear();$('name').textContent='大世界拼装';$('tag').textContent='原版模板 · 16×16 区块拼装';$('meta').textContent=usable+' 个模板 · '+out.blocks.length.toLocaleString('zh-CN')+' 方块';$('previewRevision').textContent='浏览器拼装';
  setLayerBounds(out);const rise=yBase-worldStage.grade;worldStage.grade=yBase;if(world.fitPending){fit(true,[1,1.55,-1.55]);world.fitPending=false;}else if(rise){camera.position.y+=rise;controls.target.y+=rise;controls.update();}syncWorldMarkers();await resources(out,r);if(r!==rev||!world.on)return;await render(r);
  if(r===rev&&world.on)status.textContent=usable+' 个模板'+(usable<world.cells.length?'；另有 '+(world.cells.length-usable)+' 个模板未读取':'')+(saved?'':'；当前浏览器未能保存');
 }catch(e){if(r===rev&&world.on){status.textContent='拼装暂未完成：'+e.message;fail(e);}}
 finally{if(r===rev&&world.on){world.pending=false;refreshWorldUI();}}
}

if(previewMode){
 $('editToggle').hidden=false;
 shopUI=installShopUI({camera,canvas,structure:()=>nbt,id:()=>selected?.id,active:()=>activeScene,busy:()=>working,editing:()=>editor?.enabled,layer:sectionHeight});
 editor=installVoxelEditor({scene,camera,canvas,assets,requestFrame,loadVanilla:vanilla,structure:()=>nbt,id:()=>selected?.id,revision:()=>selected?.revision,download:()=>$('download').href,active:()=>activeScene,busy:()=>working,syncPublic:()=>window.__pollConstruction?.(true),layer:sectionHeight,reveal:y=>{if(y>sectionHeight()){$('layer').value=y;$('layer').dispatchEvent(new Event('input'));}},reload:()=>select(selected.id),
 replace:async n=>{
  const entry=selected,r=++rev;working=true;try{
   const meta=await previewMetadata(n);if(r!==rev)return;
   const previousLayer=fullSection()?null:+$('layer').value;
   nbt=n;setLayerBounds(n,previousLayer);entry.mods=meta.mods;entry.unresolvedNamespaces=meta.unresolvedNamespaces;
   $('meta').textContent=n.dimensions.join(' × ')+'  ·  '+n.blocks.length.toLocaleString('zh-CN')+' 方块';
   $('previewRevision').textContent=editor.dirty?'编辑修改 · 尚未发布':'施工预览 · '+entry.revision.slice(0,8);
   await resources(n,r);await render(r);
  }catch(e){if(r===rev){working=false;fail(e);}throw e;}
 }});
}
$('total').textContent=entries.length;list();libraryReady=restoreLibrary();prepared.load().catch(()=>{});
const requestedId=new URLSearchParams(location.search).get('id')||(location.pathname.includes('/construction-store/')?'modern_convenience_store':null);
const firstEntry=entries.find(e=>e.id===requestedId)||entries[0];
if(!previewMode){const note=document.createElement('span');note.id='previewRevision';note.hidden=true;$('feedDock').append(note);installWorldComposer();select(firstEntry?.id).then(()=>{if(new URLSearchParams(initialSearch).get('mode')==='world')return openWorld();});}

if(previewMode){
 const note=document.createElement('span');note.id='previewRevision';note.className='preview-revision';note.textContent='正在读取施工目录';
 const refresh=document.createElement('button');refresh.id='previewRefresh';refresh.textContent='刷新版本';refresh.className='preview-refresh';
 $('feedIndex').hidden=true;$('prevBuilding').hidden=true;$('nextBuilding').hidden=true;document.querySelector('.feed-nav').append(note,refresh);
 const picker=document.createElement('select');picker.id='constructionPicker';picker.setAttribute('aria-label','选择施工建筑');picker.style.cssText='width:100%;min-width:0;min-height:36px;margin:0 0 6px;padding:5px 8px;border:1px solid #a4afa1;background:#f7f8f2;color:#28312d;font:inherit';$('feedDock').prepend(picker);
 let polling=false;
 function refreshDirectory(){
  $('total').textContent=entries.length;list();picker.replaceChildren(...entries.map(e=>{const o=document.createElement('option');o.value=e.id;o.textContent=e.name;return o;}));picker.value=selected?.id||requestedId||entries[0]?.id||'';picker.disabled=!entries.length;refreshWorldUI();
 }
 function reconcile(rows){
  const old=new Map(entries.map(e=>[e.id,e])),next=[];
  for(const row of rows){
   const e=old.get(row.id)||{id:row.id,name:row.id.replaceAll('_',' '),tag:'施工蓝图',count:null,mods:[],unresolvedNamespaces:[],thumbnail:'',revision:row.revision};
   if(e!==selected&&e.remote?.revision!==row.revision){dataCache.delete(e.id);const d=previewBuffers.get(e.id);if(d){URL.revokeObjectURL(d.url);previewBuffers.delete(e.id);}}
   e.remote=row;e.directOnly=false;if(row.name)e.name=row.name;if(row.tag)e.tag=row.tag;if(e===selected){$('name').textContent=e.name;$('tag').textContent=e.tag;}next.push(e);
  }
  entries.splice(0,entries.length,...next);refreshDirectory();
 }
 async function requestedEntry(){
  if(!requestedId)return entries[0];
  let entry=entries.find(e=>e.id===requestedId);
  if(entry)return entry;
  const row=await previewApi.latestKnownFile(requestedId);
  entry={id:row.id,name:row.name||row.id.replaceAll('_',' '),tag:row.tag||'施工蓝图',count:null,mods:[],unresolvedNamespaces:[],thumbnail:'',revision:row.revision,remote:row,directOnly:true};
  entries.push(entry);refreshDirectory();return entry;
 }
 async function poll(force=false){if(play.on)return;
  if(polling||document.hidden||working||world.on)return;
  polling=true;refresh.disabled=true;
  const entry=selected,startingRev=rev;
  try{
   try{const rows=await previewApi.latestCatalog(force);reconcile(rows);}
   catch(error){
    if(!entry){const first=await requestedEntry();if(first)await select(first.id);return;}
    if(editor?.enabled||editor?.dirty)throw error;
    const row=await previewApi.latestKnownFile(entry.id);
    if(selected!==entry||rev!==startingRev)return;
    entry.remote=row;
   }
   if(!entry){const first=await requestedEntry();if(first)await select(first.id);else note.textContent='施工目录为空';return;}
   if(!entries.includes(entry)){
    if(!entry.directOnly){note.textContent='此建筑已从目录移除，当前预览暂保留';return;}
    entry.remote=await previewApi.latestKnownFile(entry.id);entries.push(entry);refreshDirectory();
   }
   if(selected!==entry||rev!==startingRev)return;
   if(!nbt){await select(entry.id);return;}
   if(editor?.dirty||editor?.enabled){note.textContent=editor.dirty?'编辑修改 · 尚未发布':'编辑中 · 已暂停模型更新';return;}
   const row=entry.remote;
   if(!entry.usingSeed&&row.revision===entry.revision){note.textContent='施工预览 · '+row.revision.slice(0,8);return;}
   const {buffer,structure:updated,meta}=await readRemote(row);
   if(selected!==entry||rev!==startingRev||working||document.hidden||editor?.dirty||editor?.enabled)return;
   const old=nbt,oldFields={revision:entry.revision,count:entry.count,dimensions:entry.dimensions,mods:entry.mods,unresolvedNamespaces:entry.unresolvedNamespaces,usingSeed:entry.usingSeed},oldLayer=+$('layer').value,oldMax=+$('layer').max;
   const wasFull=fullSection(),r=++rev;working=true;
   try{
    nbt=updated;Object.assign(entry,meta,{revision:row.revision,usingSeed:false});modPanel();
    setLayerBounds(updated,wasFull?null:oldLayer);
    await resources(updated,r);await render(r);if(r!==rev)return;
    dataCache.set(entry.id,Promise.resolve(updated));keepPreviewDownload(buffer,entry.id,row.revision);
    $('meta').textContent=updated.dimensions.join(' × ')+'  ·  '+updated.blocks.length.toLocaleString('zh-CN')+' 方块';syncLayerLabel();
    refreshDirectory();note.textContent='施工预览 · '+row.revision.slice(0,8);
   }catch(err){if(selected!==entry||r!==rev)return;nbt=old;Object.assign(entry,oldFields);$('layer').max=oldMax;$('layer').value=oldLayer;syncLayerLabel();working=false;throw err;}
  }catch(e){note.textContent='保留当前版本 · '+e.message;}finally{polling=false;refresh.disabled=false;}
 }
 async function initialPreview(){
  // The cached deployment is an offline fallback only. Directory discovery is authoritative.
  refreshDirectory();refresh.disabled=true;
  try{const rows=await previewApi.latestCatalog();reconcile(rows);}catch(e){refreshDirectory();note.textContent='使用网站备份目录 · '+e.message;}
  try{const e=await requestedEntry();if(e)await select(e.id);else note.textContent='施工目录为空';}catch(e){note.textContent='未能读取指定蓝图 · '+e.message;fail(e);}finally{refresh.disabled=false;}
 }
 picker.onchange=()=>select(picker.value);
 window.__pollConstruction=force=>poll(!!force);refresh.onclick=()=>poll(true);
 installWorldComposer();
 initialPreview().then(()=>{if(new URLSearchParams(initialSearch).get('mode')==='world')return openWorld();}).catch(fail);setInterval(()=>poll(false),previewApi.interval);
 document.addEventListener('visibilitychange',()=>{if(!document.hidden)poll(false);});
 window.addEventListener('pageshow',event=>{if(event.persisted)poll(false);});
 window.addEventListener('online',()=>poll(false));
}

/* First-person creative sandbox: reuse the current loaded NBT and renderer. */
function installCreative(){
 const P=play,make=(tag,id,t)=>Object.assign(document.createElement(tag),{id,textContent:t||''});
 const start=make('button','creativeStart','▶ 启动 · 创造模式');start.type='button';start.className='creative-launch';$('stage').after(start);
 const hud=make('section','creativeHUD');hud.hidden=true;hud.innerHTML='<div class="creative-top"><strong>创造模式</strong><span id="creativeCoords"></span><button id="creativeFlight">切换行走</button><button id="creativeExport">导出修改</button><button id="creativeExit">退出游玩</button></div><div id="creativeCross">+</div><div id="creativeNotice" role="status"></div><div class="creative-bottom"><div id="creativeHelp">WASD 移动 · 鼠标视角 · 空格上升/跳跃 · Shift下降 · F飞行 · 左键拆除 · 右键放置 · 1–9选材 · Esc释放鼠标</div><div id="creativeHotbar"></div><div id="creativeTouch"><div><button data-key="KeyW">↑</button><button data-key="KeyA">←</button><button data-key="KeyS">↓</button><button data-key="KeyD">→</button></div><div><button data-key="Space">升/跳</button><button data-key="ShiftLeft">降</button><button id="creativeBreak">拆除</button><button id="creativePlace">放置</button></div></div></div>';
 $('stage').append(hud);
 const style=document.createElement('style');style.textContent=`
 .creative-launch{position:absolute;top:24px;right:26px;z-index:7;display:block;width:auto;min-height:36px;margin:0;padding:6px 12px;background:#537b3c;color:white;border:2px solid #314b26;box-shadow:inset 0 2px #8ab365,0 2px #243a1d;font:700 14px system-ui;cursor:pointer} @media(max-width:1049px){.creative-launch{top:8px;right:8px;min-height:34px;font-size:12px;padding:5px 9px}} html[data-preview=true] .creative-launch{top:12px;right:12px} body.creative-playing .creative-launch{display:none}
 body.creative-playing #stage{position:fixed!important;inset:0!important;width:100vw!important;height:100dvh!important;max-height:none!important;z-index:10000!important;background:#87bfdf;border:0!important;box-shadow:none!important}
 body.creative-playing #canvas{width:100%!important;height:100%!important;display:block;touch-action:none;cursor:crosshair}
 body.creative-playing #loading,body.creative-playing .world-stage-hint{display:none!important}
 #creativeHUD{position:absolute;inset:0;pointer-events:none;z-index:5;color:white;font:600 14px system-ui;text-shadow:0 1px 3px #000}#creativeHUD[hidden]{display:none!important}
 #creativeHUD button{pointer-events:auto;border:2px solid #283128;background:#454e40;color:white;min-height:40px;padding:6px 10px;font:inherit;box-shadow:inset 0 2px #788b70;touch-action:none}
 .creative-top{display:flex;align-items:center;gap:8px;flex-wrap:wrap;padding:12px;background:linear-gradient(#19241cc9,transparent)}#creativeCoords{flex:1;min-width:110px}
 #creativeCross{position:absolute;left:50%;top:50%;transform:translate(-50%,-50%);font:30px monospace}
 #creativeNotice{position:absolute;left:50%;top:20%;transform:translateX(-50%);padding:5px 9px;background:#142316a8;text-align:center;max-width:90vw}#creativeNotice:empty{display:none}
 .creative-bottom{position:absolute;bottom:max(12px,env(safe-area-inset-bottom));left:50%;transform:translateX(-50%);width:min(94vw,760px);text-align:center}
 #creativeHelp{font-size:12px;margin-bottom:8px;background:#132119a9;padding:6px}#creativeHotbar{display:flex;justify-content:center;gap:3px;flex-wrap:wrap}
 #creativeHotbar button{flex:1 1 55px;max-width:80px;font-size:11px;min-height:44px;padding:4px}#creativeHotbar button[aria-pressed=true]{border-color:#f8f5c3;background:#658b43}
 #creativeTouch{display:none;justify-content:space-between;gap:8px;margin-top:10px}#creativeTouch div{display:flex;gap:4px;flex-wrap:wrap}
 @media(pointer:coarse){#creativeTouch{display:flex}#creativeHelp{display:none}#creativeHotbar button{min-height:35px;flex-basis:30px}#creativeHUD button{font-size:12px;padding:5px}#creativeTouch button{min-width:40px;min-height:44px}}
 `;document.head.append(style);
 const palette=[['stone','石头'],['oak_planks','橡木'],['glass','玻璃'],['bricks','红砖'],['white_concrete','白混凝土'],['stone_bricks','石砖'],['sea_lantern','海晶灯'],['iron_block','铁块'],['grass_block','草方块']];
 P.camera=new THREE.PerspectiveCamera(75,1,.05,1800);P.camera.rotation.order='YXZ';
 const terrain=new THREE.Mesh(new THREE.PlaneGeometry(1,1),new THREE.MeshStandardMaterial({color:0x779b59,roughness:1}));terrain.rotation.x=-Math.PI/2;terrain.visible=false;scene.add(terrain);
 const outline=new THREE.LineSegments(new THREE.EdgesGeometry(new THREE.BoxGeometry(1.015,1.015,1.015)),new THREE.LineBasicMaterial({color:0xffffff,depthTest:false}));outline.visible=false;outline.renderOrder=999;scene.add(outline);
 const key=p=>p.join(','),v=new THREE.Vector3(),dir=new THREE.Vector3(),eye=1.62,rad=.28;let slot=0,raf=0,last=0,vy=0,grounded=false,touch=null,until=0;
 function say(t){$('creativeNotice').textContent=t;until=performance.now()+3200}
 function pick(i){slot=(i+9)%9;[...$('creativeHotbar').children].forEach((b,j)=>b.setAttribute('aria-pressed',String(j===slot)))}
 palette.forEach(([id,label],i)=>{const b=make('button','creativeSlot'+i,(i+1)+' '+label);b.type='button';b.onclick=()=>pick(i);$('creativeHotbar').append(b)});pick(0);
 function lock(){if(matchMedia('(pointer:fine)').matches&&canvas.requestPointerLock&&document.pointerLockElement!==canvas)try{Promise.resolve(canvas.requestPointerLock()).catch(()=>say('点击场景锁定鼠标，或拖动视角'))}catch{}}
 function solid(p){return P.cells.has(key(p))}
 function collision(p){if(p.y-eye<P.floor-.001)return true;for(let x=Math.floor(p.x-rad+.5);x<=Math.floor(p.x+rad+.5);x++)for(let y=Math.floor(p.y-eye+.5001);y<=Math.floor(p.y+.68);y++)for(let z=Math.floor(p.z-rad+.5);z<=Math.floor(p.z+rad+.5);z++)if(solid([x,y,z])&&p.x+rad>x-.499&&p.x-rad<x+.499&&p.z+rad>z-.499&&p.z-rad<z+.499&&p.y+.18>y-.499&&p.y-eye<y+.499)return true;return false}
 function aim(){P.camera.getWorldDirection(dir);let prev=null;for(let d=.05;d<=7;d+=.075){v.copy(P.camera.position).addScaledVector(dir,d);const p=[Math.floor(v.x+.5),Math.floor(v.y+.5),Math.floor(v.z+.5)];if(solid(p))return {hit:p,place:prev};if(v.y<P.floor)return {hit:null,place:[p[0],Math.ceil(P.floor+.5),p[2]]};prev=p}return null}
 function motion(dt){const p=P.camera.position,k=P.keys,f=+k.has('KeyW')-+k.has('KeyS'),side=+k.has('KeyD')-+k.has('KeyA'),speed=(k.has('ControlLeft')?10:P.fly?7:4.5)*dt/Math.max(1,Math.hypot(f,side));const test=p.clone();test.x+=(-Math.sin(P.yaw)*f+Math.cos(P.yaw)*side)*speed;if(P.fly||!collision(test))p.x=test.x;test.copy(p);test.z+=(-Math.cos(P.yaw)*f-Math.sin(P.yaw)*side)*speed;if(P.fly||!collision(test))p.z=test.z;
 if(P.fly){p.y+=(+k.has('Space')-+(k.has('ShiftLeft')||k.has('ShiftRight')))*speed;vy=0}else{if(k.has('Space')&&grounded){vy=7;grounded=false}vy=Math.max(-20,vy-22*dt);const delta=vy*dt,n=Math.max(1,Math.ceil(Math.abs(delta)/.1));for(let i=0;i<n;i++){test.copy(p);test.y+=delta/n;if(collision(test)){grounded=vy<0;vy=0;break}p.y=test.y;grounded=false}}
 p.x=THREE.MathUtils.clamp(p.x,P.bounds[0]-128,P.bounds[1]+128);p.z=THREE.MathUtils.clamp(p.z,P.bounds[2]-128,P.bounds[3]+128);p.y=THREE.MathUtils.clamp(p.y,P.floor+eye,Math.max(128,nbt.dimensions[1]+48))}
 function frame(t){if(!P.on)return;motion(Math.min(.12,Math.max(0,(t-last)/1000||0)));last=t;P.camera.rotation.set(P.pitch,P.yaw,0,'YXZ');P.camera.updateMatrixWorld(true);const a=aim();outline.visible=!!a?.hit;if(a?.hit)outline.position.set(...a.hit);renderer.render(scene,P.camera);perf.frames++;const p=P.camera.position;$('creativeCoords').textContent='X '+p.x.toFixed(1)+' Y '+p.y.toFixed(1)+' Z '+p.z.toFixed(1)+(P.fly?' · 飞行':' · 行走');if(t>until)$('creativeNotice').textContent='';raf=requestAnimationFrame(frame)}
 function flight(){if(P.busy)return;P.fly=!P.fly;vy=0;if(!P.fly&&collision(P.camera.position)){P.fly=true;return say('请先飞到空处')}$('creativeFlight').textContent=P.fly?'切换行走':'切换飞行'}
 async function edit(place){if(!P.on||P.busy)return;const a=aim(),pos=place?a?.place:a?.hit;if(!pos)return say('靠近并瞄准方块');if(pos[1]<0||pos[1]>255)return say('超出建造高度');const k=key(pos),old=P.cells.get(k);if(place){if(old)return;P.cells.set(k,{id:'minecraft:'+palette[slot][0],state:{},pos});if(!P.fly&&collision(P.camera.position)){P.cells.delete(k);return say('不能在身体内放置')}}else P.cells.delete(k);
 const before=nbt;P.busy=true;nbt={...nbt,dimensions:[...nbt.dimensions],blocks:[...P.cells.values()]};nbt.dimensions[1]=Math.max(nbt.dimensions[1],pos[1]+1);P.serial++;setLayerBounds(nbt);try{await render(++rev);P.changes.set(k,{pos,block:P.cells.get(k)||null});say(place?'已放置 '+palette[slot][1]:'已拆除方块')}catch(e){nbt=before;if(old)P.cells.set(k,old);else P.cells.delete(k);P.serial++;setLayerBounds(nbt);await render(++rev).catch(()=>{});say('修改未应用：'+e.message)}finally{P.busy=false}}
 start.onclick=()=>{if(P.on||working||world.pending||!nbt)return;editor?.close();if(world.on)stopWorldPlacement();P.original={nbt,layer:sectionHeight(),background:scene.background,aria:canvas.getAttribute('aria-label'),tab:canvas.getAttribute('tabindex')};P.changes=new Map();P.epoch++;P.serial=0;P.on=true;P.fly=true;P.yaw=0;P.pitch=-.12;P.keys.clear();vy=0;grounded=false;P.cells=new Map(nbt.blocks.map(b=>[key(b.pos),b]));
 let minX=0,maxX=nbt.dimensions[0]-1,minZ=0,maxZ=nbt.dimensions[2]-1;if(world.on&&nbt.blocks.length){minX=Infinity;maxX=-Infinity;minZ=Infinity;maxZ=-Infinity;for(const b of nbt.blocks){minX=Math.min(minX,b.pos[0]);maxX=Math.max(maxX,b.pos[0]);minZ=Math.min(minZ,b.pos[2]);maxZ=Math.max(maxZ,b.pos[2])}}
 P.bounds=[minX,maxX,minZ,maxZ];P.floor=world.on?(worldStage?.grade||0)+.49:-.5;P.camera.position.set((minX+maxX)/2,P.floor+eye+2,maxZ+7);terrain.position.set((minX+maxX)/2,P.floor,(minZ+maxZ)/2);terrain.scale.set(Math.max(300,maxX-minX+256),Math.max(300,maxZ-minZ+256),1);terrain.visible=true;scene.background=new THREE.Color(0x91c7ec);controls.enabled=false;document.body.classList.add('creative-playing');hud.hidden=false;canvas.setAttribute('aria-label','第一人称创造模式');$('creativeFlight').textContent='切换行走';$('layer').value=$('layer').max;syncLayerLabel();if(activeScene)applyLayer(activeScene,sectionHeight());if(worldStage)worldStage.group.visible=false;resize();canvas.tabIndex=0;canvas.focus({preventScroll:true});say('点击场景锁定鼠标 · WASD 移动 · 修改不影响原始蓝图');last=performance.now();raf=requestAnimationFrame(frame)};
 $('creativeExit').onclick=async()=>{if(!P.on||P.busy)return;P.on=false;cancelAnimationFrame(raf);P.keys.clear();if(document.pointerLockElement===canvas)document.exitPointerLock();terrain.visible=outline.visible=false;scene.background=P.original.background;nbt=P.original.nbt;hud.hidden=true;document.body.classList.remove('creative-playing');controls.enabled=true;canvas.setAttribute('aria-label',P.original.aria||'建筑三维模型');if(P.original.tab===null)canvas.removeAttribute('tabindex');else canvas.setAttribute('tabindex',P.original.tab);setLayerBounds(nbt,P.original.layer);if(world.on)syncWorldMarkers();resize();if(P.serial)await render(++rev).catch(fail);else if(activeScene)applyLayer(activeScene,sectionHeight());requestFrame()};
 $('creativeFlight').onclick=flight;$('creativeExport').onclick=()=>{const a=document.createElement('a'),url=URL.createObjectURL(new Blob([JSON.stringify({id:selected.id,revision:selected.revision,changes:[...P.changes.values()]},null,2)],{type:'application/json'}));a.href=url;a.download='creative-'+selected.id+'.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000)};
 document.addEventListener('keydown',e=>{if(!P.on)return;if(e.target.closest?.('#creativeHUD button')&&['Enter',' '].includes(e.key))return;e.stopImmediatePropagation();if(e.code==='Escape'){P.keys.clear();return}if(/^Digit[1-9]$/.test(e.code)){pick(+e.code.slice(-1)-1);return}if(e.code==='KeyF'&&!e.repeat){flight();return}P.keys.add(e.code);if(['KeyW','KeyA','KeyS','KeyD','Space','ShiftLeft','ShiftRight','ControlLeft'].includes(e.code))e.preventDefault()},true);
 document.addEventListener('keyup',e=>{if(P.on){P.keys.delete(e.code);e.stopImmediatePropagation()}},true);window.addEventListener('blur',()=>P.keys.clear());document.addEventListener('pointerlockchange',()=>{if(P.on&&document.pointerLockElement!==canvas){say('鼠标已释放，点击场景继续或退出游玩')}});
 function look(dx,dy){P.yaw-=dx*.003;P.pitch=THREE.MathUtils.clamp(P.pitch-dy*.003,-1.53,1.53)}
 document.addEventListener('mousemove',e=>{if(P.on&&document.pointerLockElement===canvas)look(e.movementX,e.movementY)});
 canvas.addEventListener('pointerdown',e=>{if(!P.on)return;e.stopImmediatePropagation();if(e.pointerType==='touch'){touch=[e.clientX,e.clientY];canvas.setPointerCapture(e.pointerId);return}if(document.pointerLockElement!==canvas){canvas.focus({preventScroll:true});lock();touch=[e.clientX,e.clientY];return}if(e.button===0)void edit(false);if(e.button===2)void edit(true)},true);
 canvas.addEventListener('pointermove',e=>{if(!P.on)return;e.stopImmediatePropagation();if(touch&&document.pointerLockElement!==canvas){look(e.clientX-touch[0],e.clientY-touch[1]);touch=[e.clientX,e.clientY]}},true);
 for(const type of ['pointerup','pointercancel'])canvas.addEventListener(type,e=>{if(P.on){touch=null;e.stopImmediatePropagation()}},true);
 canvas.addEventListener('contextmenu',e=>{if(P.on){e.preventDefault();e.stopImmediatePropagation()}},true);canvas.addEventListener('wheel',e=>{if(P.on){e.preventDefault();e.stopImmediatePropagation();pick(slot+(e.deltaY>0?1:-1))}},{capture:true,passive:false});
 for(const b of hud.querySelectorAll('[data-key]')){const k=b.dataset.key;b.addEventListener('pointerdown',e=>{e.preventDefault();b.setPointerCapture(e.pointerId);P.keys.add(k)});for(const type of ['pointerup','pointercancel','lostpointercapture'])b.addEventListener(type,()=>P.keys.delete(k))}
 $('creativeBreak').onclick=()=>void edit(false);$('creativePlace').onclick=()=>void edit(true);
 window.__creative={get state(){return {active:P.on,world:world.on,position:P.camera.position.toArray(),flying:P.fly,keys:[...P.keys],changes:P.changes?.size||0,sourceCount:P.original?.nbt.blocks.length,count:nbt?.blocks.length,busy:!!P.busy}}};
}
installCreative();
