import * as THREE from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
import {ModResourceLoader} from './showroom-resources.js';
import {readStructure,materials} from './nbt-reader.mjs';
import {PreparedModels,modelKey} from './prepared-models.js';
import {library,hashFile} from './support-library.js';
import {community} from './community-client.js';
import {signText} from './special-blocks.js';
const entries=await fetch('./blueprints/catalog.json').then(r=>{if(!r.ok)throw Error('目录 '+r.status);return r.json();});
const $=id=>document.getElementById(id),canvas=$('canvas'),assets=new ModResourceLoader(),prepared=new PreparedModels(),dataCache=new Map(),shapeCache=new Map();
const renderer=new THREE.WebGLRenderer({canvas,antialias:true,alpha:false});renderer.setPixelRatio(Math.min(devicePixelRatio,1.6));renderer.outputColorSpace=THREE.SRGBColorSpace;
const scene=new THREE.Scene();scene.background=new THREE.Color(0xe7eae2);scene.add(new THREE.HemisphereLight(0xffffff,0xa2ad99,1.55));const light=new THREE.DirectionalLight(0xfff4df,2.0);light.position.set(-30,65,-40);scene.add(light);
const camera=new THREE.OrthographicCamera(-10,10,10,-10,.1,1000),controls=new OrbitControls(camera,canvas),root=new THREE.Group();scene.add(root);controls.enableDamping=true;controls.dampingFactor=.12;controls.minZoom=.35;controls.maxZoom=8;controls.maxPolarAngle=Math.PI*.96;
let selected=null,nbt=null,rev=0,frameSize=10,working=false,needsFrame=true,assetQueue=Promise.resolve(),manual=new URLSearchParams(location.search).has('manualAssets');
let report=null,localOverride=false;window.__workspace={get state(){return {id:selected?.id,ready:!!report&&!working,report,drawCalls:renderer.info.render.calls,geometry:root.children.length,layer:Number($('layer').value)}}};

// Publisher links are exact version URLs from the audited manifest. A download is
// not an installation; only selected, hash-checked files are marked imported.
const verifiedFiles=new Set(),storedFiles=new Map(),pendingDownloads=new Map();
const social=new Map();let favoritesOnly=false;const favorites=new Set();
const record=id=>social.get(id)||{liked:false,saved:favorites.has(id),likes:null,saves:null,comments:null,shares:null};
let modIndexPromise=null,vanillaPromise=null;
async function vanilla(){return vanillaPromise??=fetch('./prepared/vanilla.zip').then(r=>{if(!r.ok)throw Error('原版资源 '+r.status);return r.blob();}).then(b=>assets.addFiles([new File([b],'vanilla.zip')])).catch(e=>{vanillaPromise=null;throw e;});}
function modIndex(){return modIndexPromise??=fetch('./prepared/mod-downloads.json').then(r=>{if(!r.ok)throw Error('Mod 清单读取失败');return r.json()}).catch(e=>{modIndexPromise=null;throw e;});}
async function checkMod(file,item,{persist=true}={}){
 if(await hashFile(file)!==item.sha256||file.size!==item.size)throw Error('版本或校验值不符');
 if(persist){await library.put(item,file);storedFiles.set(item.sha256,item);try{await navigator.storage?.persist?.();}catch{}}
 if(!verifiedFiles.has(item.file)){await vanilla();await assets.addFiles([file]);verifiedFiles.add(item.file);shapeCache.clear();}
 libraryBadge();
}
function libraryBadge(){$('libraryCount').textContent=storedFiles.size;}
async function restoreLibrary(){try{const index=await modIndex();for(const row of await library.list()){const item=index.jars.find(m=>m.sha256===row.sha256);if(!item)continue;try{await checkMod(new File([row.blob],item.file),item,{persist:false});storedFiles.set(item.sha256,item);}catch(e){console.warn('Stored support archive failed verification',item.file,e);await library.remove(item.sha256);}}}catch(e){$('assetStatus').textContent='支持库读取失败：'+e.message;}libraryBadge();modPanel();}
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
function fit(reset=true,direction=[1,.76,-1.2]){if(!nbt)return;const [x,y,z]=nbt.dimensions,center=new THREE.Vector3((x-1)/2,(Math.min(y-1,+$('layer').value))/2,(z-1)/2),d=reset?new THREE.Vector3(...direction):camera.position.clone().sub(controls.target);d.normalize();controls.target.copy(center);camera.position.copy(center).addScaledVector(d,Math.max(x,y,z)*3+12);camera.lookAt(center);camera.updateMatrixWorld(true);let halfX=0,halfY=0;const vector=new THREE.Vector3();for(const xx of [-.6,x-.4])for(const yy of [-.6,Math.min(y-1,+$('layer').value)+.6])for(const zz of [-.6,z-.4]){vector.set(xx,yy,zz).applyMatrix4(camera.matrixWorldInverse);halfX=Math.max(halfX,Math.abs(vector.x));halfY=Math.max(halfY,Math.abs(vector.y));}const a=Math.max(.1,canvas.clientWidth/Math.max(1,canvas.clientHeight));frameSize=Math.max(halfY,halfX/a)*(a<.9?1.085:1.12);camera.zoom=1;resize();controls.update();needsFrame=true;}
controls.addEventListener('change',()=>needsFrame=true);
renderer.setAnimationLoop(()=>{controls.update();if(needsFrame){renderer.render(scene,camera);needsFrame=false;}});
function busy(msg){working=true;$('loading').hidden=false;$('loadText').textContent=msg;$('retry').hidden=true;$('loading').querySelector('.spinner').hidden=false;$('warning').hidden=true;}
function fail(e){working=false;$('loading').hidden=false;$('loadText').textContent='材质加载失败';$('loading').querySelector('.spinner').hidden=true;$('retry').hidden=false;$('assetStatus').textContent=String(e.message||e);}
function list(){const q=$('search').value.trim().toLowerCase();$('buildings').replaceChildren(...entries.filter(e=>(!favoritesOnly||favorites.has(e.id))&&[e.name,e.tag,e.id].some(s=>s.toLowerCase().includes(q))).map(e=>{const b=document.createElement('button');b.className='building'+(e.id===selected?.id?' selected':'');b.dataset.id=e.id;b.setAttribute('aria-pressed',String(e.id===selected?.id));const img=new Image();img.className='thumb';img.alt='';if(e.namespaces?.some(n=>n!=='minecraft')){img.removeAttribute('src');img.classList.add('mod-thumb');}else img.src='./showroom-images/'+e.thumbnail;img.onerror=()=>{img.style.visibility='hidden'};const text=document.createElement('span');text.className='item-copy';const title=document.createElement('strong');title.textContent=e.name;const meta=document.createElement('small');meta.textContent=e.tag+' · '+e.count.toLocaleString('zh-CN')+' 块';text.append(title,meta);b.append(img,text);b.onclick=()=>{select(e.id);closeDirectory();};return b;}));}
function mark(){for(const b of $('buildings').children){const on=b.dataset.id===selected?.id;b.classList.toggle('selected',on);b.setAttribute('aria-pressed',String(on))}}
function materialList(){if(!nbt)return;$('materials').replaceChildren(...materials(nbt.blocks).map(({id,count})=>{const d=document.createElement('div');d.className='material-row';const a=document.createElement('span'),b=document.createElement('b');a.textContent=id;b.textContent=count.toLocaleString('zh-CN');d.append(a,b);return d;}));}
function panel(open){if(open)viewPanel(false);$('materialsPanel').hidden=!open;$('materialsButton').setAttribute('aria-expanded',String(open));if(open)materialList();}
function data(id){if(!dataCache.has(id))dataCache.set(id,fetch('./blueprints/'+id+'.nbt').then(r=>{if(!r.ok)throw Error('NBT '+r.status);return r.arrayBuffer()}).then(readStructure).catch(e=>{dataCache.delete(id);throw e}));return dataCache.get(id);}
async function resources(n,r){await prepared.load();if(r!==rev)return;}
function batchKey(m){return [m.map?.uuid,m.color?.getHex(),m.transparent,m.alphaTest,m.side].join('|');}
async function render(r){if(!nbt||r!==rev)return;const n=nbt,limit=+$('layer').value;const groups=new Map(),batches=new Map(),missingIds={},miss=[];let shown=0;
for(const c of n.blocks){if(c.pos[1]>limit)continue;shown++;const k=modelKey(c);if(!groups.has(k))groups.set(k,[]);groups.get(k).push(c);}
for(const [key,cs] of groups){if(r!==rev)return;if(!shapeCache.has(key))shapeCache.set(key,cs[0].id.startsWith('minecraft:')?prepared.shape(key):assets.buildShape(cs[0].id,cs[0].state));const shape=await shapeCache.get(key);if(r!==rev)return;if(!shape){missingIds[cs[0].id]=(missingIds[cs[0].id]||0)+cs.length;miss.push(...cs);continue;}shape.updateMatrixWorld(true);shape.traverse(o=>{if(!o.isMesh)return;const g=o.geometry,p=g.getAttribute('position'),uv=g.getAttribute('uv'),norm=g.getAttribute('normal'),key=batchKey(o.material);if(!batches.has(key))batches.set(key,{mat:o.material,p:[],uv:[],norm:[]});const batch=batches.get(key),nmat=new THREE.Matrix3().getNormalMatrix(o.matrixWorld),v=new THREE.Vector3(),nv=new THREE.Vector3();const base=[];for(let i=0;i<p.count;i++){v.fromBufferAttribute(p,i).applyMatrix4(o.matrixWorld);nv.fromBufferAttribute(norm,i).applyMatrix3(nmat).normalize();base.push([v.x,v.y,v.z,nv.x,nv.y,nv.z,uv.getX(i),uv.getY(i)]);}for(const c of cs)for(const v of base){batch.p.push(v[0]+c.pos[0],v[1]+c.pos[1],v[2]+c.pos[2]);batch.norm.push(v[3],v[4],v[5]);batch.uv.push(v[6],v[7]);}});}
if(r!==rev)return;clear();for(const b of batches.values()){const g=new THREE.BufferGeometry();g.setAttribute('position',new THREE.Float32BufferAttribute(b.p,3));g.setAttribute('normal',new THREE.Float32BufferAttribute(b.norm,3));g.setAttribute('uv',new THREE.Float32BufferAttribute(b.uv,2));g.computeBoundingSphere();const mesh=new THREE.Mesh(g,b.mat);mesh.userData.owned=true;root.add(mesh);}if(miss.length){const inst=new THREE.InstancedMesh(missingGeo,missingMat,miss.length),matrix=new THREE.Matrix4();miss.forEach((c,i)=>{matrix.makeTranslation(...c.pos);inst.setMatrixAt(i,matrix)});root.add(inst);}for(const c of n.blocks){if(c.pos[1]>limit||!c.id.endsWith('_wall_sign'))continue;const t=signText(c.nbt,c.state);if(t){t.position.set(...c.pos);root.add(t);}}
report={count:n.blocks.length,shown,missing:miss.length,missingIds,textured:batches.size};$('warning').hidden=!miss.length;$('warning').textContent=miss.length+' 方块待加载';$('assetStatus').textContent=miss.length?'缺失 '+miss.length+' 块：'+Object.keys(missingIds).join('、'):'材质已载入';$('loading').hidden=true;working=false;modPanel();needsFrame=true;}
async function select(id){const e=entries.find(x=>x.id===id);if(!e)return;const r=++rev;selected=e;nbt=null;clear();viewPanel(false);updateSocial();refreshSocial(e.id);$('importStatus').textContent='';modPanel();busy('读取蓝图');mark();panel(false);$('name').textContent=e.name;$('tag').textContent=e.tag;$('meta').textContent='';$('download').href='./blueprints/'+id+'.nbt';$('download').download=id+'.nbt';try{history.replaceState(null,'',location.pathname+'?id='+id+(manual?'&manualAssets=1':''))}catch{}try{const n=await data(id);if(r!==rev)return;nbt=n;$('meta').textContent=n.dimensions.join(' × ')+'  ·  '+n.blocks.length.toLocaleString('zh-CN')+' 方块';$('layer').max=n.dimensions[1]-1;$('layer').value=$('layer').max;$('layerValue').textContent='全部';fit();$('loadText').textContent='加载材质';await resources(n,r);if(r!==rev)return;await render(r);}catch(e){if(r===rev)fail(e);}}
$('search').oninput=list;$('materialsButton').onclick=()=>panel($('materialsPanel').hidden);$('materialsClose').onclick=()=>panel(false);$('settings').onclick=()=>$('resourceDialog').showModal();$('settingsClose').onclick=()=>$('resourceDialog').close();$('retryAssets').onclick=()=>{manual=false;shapeCache.clear();prepared.reset();$('resourceDialog').close();select(selected.id)};$('retry').onclick=()=>{if(manual)$('resourceDialog').showModal();else select(selected.id)};
$('jars').onchange=async e=>{if(!e.target.files.length)return;const r=++rev;busy('读取本地材质');$('resourceDialog').close();try{await assets.addFiles([...e.target.files]);shapeCache.clear();manual=true;if(r===rev)await render(r);}catch(e){if(r===rev)fail(e);}};
let layerTimer;$('layer').oninput=()=>{$('layerValue').textContent=$('layer').value===$('layer').max?'全部':$('layer').value;clearTimeout(layerTimer);if(nbt&&!working)layerTimer=setTimeout(()=>{const r=++rev;render(r).catch(fail)},75)};$('reset').onclick=()=>fit();$('front').onclick=()=>fit(true,[0,.08,-1]);$('top').onclick=()=>fit(true,[.0001,1,-.0001]);

function updateSocial(){if(!selected)return;const r=record(selected.id);$('like').setAttribute('aria-pressed',String(r.liked));$('save').setAttribute('aria-pressed',String(r.saved));$('likeCount').textContent=r.likes??'—';$('saveCount').textContent=r.saves??'—';$('commentCount').textContent=r.comments??'—';$('shareCount').textContent=r.shares??'—';const i=entries.indexOf(selected);$('feedIndex').textContent=(i+1)+'/'+entries.length;$('prevBuilding').disabled=i<=0;$('nextBuilding').disabled=i>=entries.length-1;}
function status(msg){$('communityStatus').textContent=msg;}
function receive(r){social.set(r.id,r);if(r.saved)favorites.add(r.id);else favorites.delete(r.id);if(selected?.id===r.id)updateSocial();}
async function refreshSocial(id=selected?.id){if(!id)return;try{receive(await community.state(id));status('社区在线');}catch(e){status(e.message);}}
let reactionBusy=false;
async function react(kind){if(!selected||reactionBusy)return;reactionBusy=true;const id=selected.id;try{const r=await community.state(id);receive(await community.react(id,kind,!(kind==='like'?r.liked:r.saved)));status('社区在线');if(favoritesOnly)list();}catch(e){status(e.message);}finally{reactionBusy=false;}}
$('like').onclick=()=>react('like');$('save').onclick=()=>react('save');
async function tabs(saved){if(saved){try{const r=await community.favorites();favorites.clear();r.ids.forEach(id=>favorites.add(id));status('社区在线');}catch(e){status(e.message);return;}}favoritesOnly=saved;$('allTab').setAttribute('aria-pressed',String(!saved));$('savedTab').setAttribute('aria-pressed',String(saved));list();}
$('allTab').onclick=()=>tabs(false);$('savedTab').onclick=()=>tabs(true);
$('share').onclick=async()=>{if(!selected)return;const e=selected,url=new URL(location.href);url.search='?id='+encodeURIComponent(e.id);url.hash='';try{if(navigator.share)await navigator.share({title:e.name+' · 建筑蓝图库',url:url.href});else await navigator.clipboard.writeText(url.href);status('已分享蓝图链接');try{receive(await community.share(e.id));}catch(err){status('链接已分享 · 计数未同步：'+err.message);}}catch(err){if(err.name!=='AbortError')status('分享失败：'+err.message);}};
function step(d){if(!selected)return;const i=entries.indexOf(selected)+d;if(i>=0&&i<entries.length){select(entries[i].id);canvas.animate([{transform:'translateY('+(d*30)+'px)',opacity:.65},{transform:'translateY(0)',opacity:1}],{duration:210,easing:'cubic-bezier(.2,.75,.2,1)'});const b=[...$('buildings').children].find(b=>b.dataset.id===entries[i].id);b?.scrollIntoView({block:'nearest',inline:'nearest'});}}
$('prevBuilding').onclick=()=>step(-1);$('nextBuilding').onclick=()=>step(1);
document.addEventListener('keydown',e=>{if(e.target.matches('input,textarea,button,a')||document.querySelector('dialog[open]'))return;if(e.key==='ArrowDown'||e.key==='ArrowUp'){e.preventDefault();step(e.key==='ArrowDown'?1:-1);}});
controls.touches.ONE=THREE.TOUCH.ROTATE;controls.touches.TWO=THREE.TOUCH.DOLLY_PAN;controls.maxPolarAngle=Math.PI-.01;
let wheelAt=0;for(const zone of document.querySelectorAll('.model-head,.feed-actions,.feed-note')){let start=null;zone.addEventListener('pointerdown',e=>{if(e.pointerType==='touch'&&!e.target.closest('button,a,input')){start={id:e.pointerId,x:e.clientX,y:e.clientY};zone.setPointerCapture(e.pointerId);}});zone.addEventListener('pointerup',e=>{if(!start||start.id!==e.pointerId)return;const dx=e.clientX-start.x,dy=e.clientY-start.y;start=null;if(Math.abs(dy)>32&&Math.abs(dy)>Math.abs(dx)*1.2)step(dy<0?1:-1);});zone.addEventListener('pointercancel',()=>start=null);zone.addEventListener('wheel',e=>{if(Math.abs(e.deltaY)>20&&!e.ctrlKey){e.preventDefault();if(performance.now()-wheelAt>350){wheelAt=performance.now();step(e.deltaY>0?1:-1);}}},{passive:false});}
let discussionKind='comment',discussionId=null,discussionTimer=null,discussionLoading=false,discussionSignature='';
async function comments(){if(!discussionId||discussionLoading||!$('commentsDialog').open)return;const id=discussionId,k=discussionKind;discussionLoading=true;try{const {messages}=await community.messages(id,k);if(id!==discussionId||k!==discussionKind||!$('commentsDialog').open)return;$('discussionStatus').textContent=k==='chat'?'聊天室 · 每3秒同步':'公开评论';const signature=JSON.stringify(messages);if(signature===discussionSignature)return;discussionSignature=signature;const list=$('commentsList'),atBottom=list.scrollHeight-list.scrollTop-list.clientHeight<50;list.replaceChildren();if(!messages.length){const p=document.createElement('p');p.className='empty-state';p.textContent=k==='chat'?'暂无聊天':'暂无评论';list.append(p);}for(const c of messages){const row=document.createElement('div');row.className='comment-row';const b=document.createElement('button');b.textContent=c.mine?'删除':'举报';b.onclick=async()=>{try{if(c.mine){await community.remove(c.id);await comments();refreshSocial(id);}else{await community.report(c.id);b.disabled=true;b.textContent='已举报';}}catch(e){$('discussionStatus').textContent=e.message;}};const text=document.createElement('div');text.textContent=c.text;const date=document.createElement('small');date.textContent=c.name+' · '+new Date(c.at).toLocaleString('zh-CN');row.append(b,text,date);list.append(row);}if(atBottom)list.scrollTop=list.scrollHeight;}catch(e){$('discussionStatus').textContent=e.message;}finally{discussionLoading=false;}}
function openDiscussion(k){if(!selected)return;discussionKind=k;discussionId=selected.id;discussionSignature='';$('commentsList').replaceChildren();$('discussionTitle').textContent=(k==='chat'?'聊天室':'评论')+' · '+selected.name;$('discussionStatus').textContent='连接服务器';$('commentInput').placeholder=k==='chat'?'发送消息…':'说说这栋建筑…';$('commentsDialog').showModal();comments();clearInterval(discussionTimer);discussionTimer=setInterval(()=>{if(!document.hidden)comments()},k==='chat'?3000:10000);}
$('commentOpen').onclick=()=>openDiscussion('comment');$('chatOpen').onclick=()=>openDiscussion('chat');$('commentsClose').onclick=()=>$('commentsDialog').close();$('commentsDialog').addEventListener('close',()=>{clearInterval(discussionTimer);discussionId=null;});$('commentForm').onsubmit=async e=>{e.preventDefault();const input=$('commentInput'),text=input.value.trim(),button=e.currentTarget.querySelector('button');if(!text||!discussionId||button.disabled)return;button.disabled=true;try{await community.send(discussionId,discussionKind,text);input.value='';await comments();refreshSocial(discussionId);}catch(err){$('discussionStatus').textContent=err.message;}finally{button.disabled=false;}};
setInterval(()=>{if(!document.hidden)refreshSocial()},15000);
function showLibrary(){const rows=[...storedFiles.values()];$('librarySummary').textContent=rows.length+' 个资源 · '+(rows.reduce((n,r)=>n+r.size,0)/1048576).toFixed(1)+' MB';$('libraryList').replaceChildren();if(!rows.length){const p=document.createElement('p');p.className='empty-state';p.textContent='暂无支持资源';$('libraryList').append(p);}for(const m of rows){const row=document.createElement('div');row.className='library-row';const text=document.createElement('div'),name=document.createElement('b'),meta=document.createElement('small');name.textContent=m.name;meta.textContent=m.version+' · '+(m.size/1048576).toFixed(1)+' MB';text.append(name,meta);const remove=document.createElement('button');remove.textContent='移除';remove.onclick=async()=>{await library.remove(m.sha256);storedFiles.delete(m.sha256);verifiedFiles.delete(m.file);assets.archives=assets.archives.filter(a=>a.name.split('!/')[0]!==m.file);assets.jsonCache.clear();assets.modelCache.clear();assets.shapeCache.clear();assets.textureCache.clear();shapeCache.clear();libraryBadge();showLibrary();modPanel();if(nbt&&!working)await render(++rev);};row.append(text,remove);$('libraryList').append(row);}}
$('libraryOpen').onclick=()=>{showLibrary();$('libraryDialog').showModal();};$('libraryClose').onclick=()=>$('libraryDialog').close();
$('modToggle').onclick=()=>{const on=$('modPanel').classList.toggle('expanded');$('modToggle').textContent=on?'收起':'查看资源';$('modToggle').setAttribute('aria-expanded',String(on));};


$('downloadAll').onclick=async()=>{const mods=selected?.mods||[];const button=$('downloadAll');button.disabled=true;let failed=[];for(const m of mods){if(storedFiles.has(m.sha256))continue;$('importStatus').textContent='下载 '+m.name;try{await downloadMod(m);}catch(e){failed.push(m.name+'：'+e.message);}}button.disabled=false;$('importStatus').textContent=failed.length?failed.join('；'):'所需资源已加入支持库';if(nbt&&!working)await render(++rev);modPanel();};
function viewPanel(open){$('viewPanel').hidden=!open;$('viewToggle').setAttribute('aria-expanded',String(open));}
$('viewToggle').onclick=()=>viewPanel($('viewPanel').hidden);$('viewClose').onclick=()=>viewPanel(false);
function closeDirectory(){document.body.classList.remove('directory-open');$('directoryToggle').setAttribute('aria-expanded','false');}
$('directoryToggle').onclick=()=>{const open=document.body.classList.toggle('directory-open');$('directoryToggle').setAttribute('aria-expanded',String(open));};
$('directoryClose').onclick=closeDirectory;

$('total').textContent=entries.length;list();await restoreLibrary();select(entries.some(e=>e.id===new URLSearchParams(location.search).get('id'))?new URLSearchParams(location.search).get('id'):'cottage');
