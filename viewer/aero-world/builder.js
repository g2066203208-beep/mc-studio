import * as THREE from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
import {ModResourceLoader} from './resources.js';
import {loadPack} from './pack-loader.js';
import {evaluate,isKinetic,axisOf} from './kinetics.mjs';
import {World,housePlan,phaseNames,functionText,validateCell} from './builder-core.mjs';
const $=id=>document.getElementById(id),world=new World(),assets=new ModResourceLoader(),plan=housePlan();
const canvas=$('world'),scene=new THREE.Scene(),camera=new THREE.PerspectiveCamera(50,1,.1,250);
scene.background=new THREE.Color(0x8fa9b6);
const renderer=new THREE.WebGLRenderer({canvas,antialias:true});renderer.setPixelRatio(Math.min(devicePixelRatio,1.5));
renderer.outputColorSpace=THREE.SRGBColorSpace;camera.position.set(34,29,36);
const controls=new OrbitControls(camera,canvas);controls.target.set(11,5,9);controls.enableDamping=true;controls.maxDistance=140;controls.minDistance=3;
scene.add(new THREE.HemisphereLight(0xffffff,0x788575,2.1));
const sun=new THREE.DirectionalLight(0xffefcf,2);sun.position.set(-20,40,20);scene.add(sun);
const grid=new THREE.GridHelper(64,64,0x57797e,0x78929a);grid.position.set(31.5,-.51,31.5);scene.add(grid);
const plane=new THREE.Mesh(new THREE.PlaneGeometry(64,64),new THREE.MeshBasicMaterial({color:0x788982,side:THREE.DoubleSide}));plane.rotation.x=-Math.PI/2;plane.position.set(31.5,-.52,31.5);scene.add(plane);
const root=new THREE.Group();scene.add(root);
const missingGeo=new THREE.BoxGeometry(.94,.94,.94),missingMat=new THREE.MeshBasicMaterial({color:0xb9c4c8,wireframe:true});
let mode='place',phase=0,offset=0,playing=false,credit=0,layer=63,dirty=true,busy=false,revision=0;
const status=t=>$('status').textContent=t;
function save(){try{localStorage.setItem('aeroworld-house-v1',JSON.stringify({world:world.export(),phase,offset}));}catch(e){status('浏览器存储空间不足，请导出模板。');}}
function changed(){dirty=true;revision++;updateKinetics();save();$('count').textContent=world.cells.size+' 方块';$('undo').disabled=!world.undoStack.length;$('redo').disabled=!world.redoStack.length;}
function updateProgress(){ $('progress').textContent=phase>=plan.length?'施工完成':phaseNames[phase]+' '+offset+'/'+plan[phase].length; for(const [i,b] of [...$('phases').children].entries())b.textContent=(i<phase?'✓ ':i===phase?'▶ ':'○ ')+phaseNames[i]; }
for(let i=0;i<phaseNames.length;i++){const b=document.createElement('button');b.textContent=phaseNames[i];b.onclick=()=>{playing=false;const p=plan[i];world.apply(p);changed();status('已应用 '+phaseNames[i]+'；自动施工游标未变更');};$('phases').append(b);}
try{const s=JSON.parse(localStorage.getItem('aeroworld-house-v1'));if(s){world.load(s.world);phase=Math.min(plan.length,Math.max(0,Number(s.phase)||0));offset=Math.min(plan[phase]?.length||0,Math.max(0,Number(s.offset)||0));}}catch{}
let kineticOn=false,kineticResult=null;
function updateKinetics(){
 if(!kineticOn)return;
 const blocks=[...world.cells.values()].map(c=>({...c,...c.state,rpm:Number($('rpm').value)})).filter(isKinetic);
 if(blocks.length>1024){kineticResult=null;$('kinStatus').textContent='超过当前1024个机械元件预览上限';return;}
 kineticResult=evaluate(blocks);
 const a=kineticResult.summary;$('kinStatus').textContent='预览：'+a.sources+' 个动力源 · '+a.links+' 条连接 · '+a.powered+' 个有动力元件'+(kineticResult.errors.length?' · 转速冲突/超限，停止旋转':'')+'。未执行原版应力、加工或 Sable。';
}
$('rpm').onchange=updateKinetics;
$('kinToggle').onclick=()=>{kineticOn=!kineticOn;$('kinToggle').textContent=kineticOn?'停止动力预览':'启动动力预览';if(!kineticOn){kineticResult=null;dirty=true;revision++;$('kinStatus').textContent='已停止动力预览';}else updateKinetics();};
$('kinExample').onclick=()=>{playing=false;world.apply([{pos:[24,1,5],id:'create:creative_motor',state:{facing:'east'}},{pos:[25,1,5],id:'create:shaft',state:{axis:'x'}},{pos:[26,1,5],id:'create:cogwheel',state:{axis:'x'}},{pos:[26,2,5],id:'create:cogwheel',state:{axis:'x'}},{pos:[27,2,5],id:'create:shaft',state:{axis:'x'}}]);controls.target.set(25.5,1.5,5);camera.position.set(34,9,14);kineticOn=true;$('kinToggle').textContent='停止动力预览';changed();};
const modelCache=new Map();
async function model(c){
 const k=c.id+'|'+JSON.stringify(Object.entries(c.state).sort());
 if(!modelCache.has(k))modelCache.set(k,assets.buildShape(c.id,c.state).catch(()=>null));
 return modelCache.get(k);
}
async function rebuild(){
 if(busy||!dirty)return;busy=true;dirty=false;const rev=revision,groups=new Map();
 for(const c of world.cells.values()){if(c.pos[1]>layer)continue;const k=c.id+'|'+JSON.stringify(Object.entries(c.state).sort());if(!groups.has(k))groups.set(k,[]);groups.get(k).push(c);}
 const next=new THREE.Group(),m=new THREE.Matrix4(),trans=new THREE.Matrix4();let missing=0;
 try{
 for(const cells of groups.values()){
  const shape=await model(cells[0]);if(rev!==revision){dirty=true;break;}
  const add=(geo,mat,local)=>{const inst=new THREE.InstancedMesh(geo,mat,cells.length);cells.forEach((c,i)=>{trans.makeTranslation(...c.pos);m.multiplyMatrices(trans,local);inst.setMatrixAt(i,m);});inst.instanceMatrix.needsUpdate=true;inst.userData.cells=cells;if(shape&&['create:shaft','create:cogwheel','create:large_cogwheel'].includes(cells[0].id))inst.userData.kineticLocal=local.clone();next.add(inst);};
  if(!shape){missing+=cells.length;add(missingGeo,missingMat,new THREE.Matrix4());}else{shape.updateMatrixWorld(true);shape.traverse(o=>{if(o.isMesh)add(o.geometry,o.material,o.matrixWorld);});}
 }
 if(rev===revision){for(const o of root.children)o.dispose?.();root.clear();for(const o of [...next.children])root.add(o);$('missing').textContent=missing?missing+' 块资源缺失':'可见方块静态模型已解析';}
 else for(const o of next.children)o.dispose?.();
 }finally{busy=false;}
}
let page=0,packController=null;
if(new URLSearchParams(location.search).get('from')==='paperchalk'){$('back').href='https://g2066203208-beep.github.io/paperchalk-world/';$('back').textContent='← 返回恐怖游戏主菜单';}
function invalidateAssets(){modelCache.clear();revision++;dirty=true;palette();}
$('loadPack').onclick=async()=>{
 if(packController)return;playing=false;packController=new AbortController();$('loadPack').disabled=true;$('cancelPack').disabled=false;$('jars').disabled=true;
 try{const out=await loadPack(assets,({results,total,ids})=>{
  const ok=results.filter(x=>x.ok).length;$('packSummary').textContent=ok+'/'+total+' 个原始文件校验通过 · '+ids+' 个资源方块 ID';
  $('packReport').replaceChildren(...results.map(x=>{const p=document.createElement('div');p.textContent=(x.ok?'✓ ':'× ')+x.name+(x.error?' · '+x.error:'');return p;}));
  $('assetStatus').textContent='已处理 '+results.length+'/'+total+' 个原始文件';
 },packController.signal);const ok=out.results.filter(x=>x.ok).length;
 $('assetStatus').textContent=ok===out.results.length?'原版和45个Mod JAR全部校验通过；静态方块资源 '+assets.catalog.size+' 个':'资源不完整：'+ok+'/'+out.results.length+' 个成功，可重新下载或手动导入缺失原件。';
 if(ok===out.results.length)localStorage.setItem('aeroworld-pack-ready','1');
 }catch(e){$('assetStatus').textContent=e.message;}finally{packController=null;$('loadPack').disabled=false;$('cancelPack').disabled=true;$('jars').disabled=false;invalidateAssets();}
};
$('cancelPack').onclick=()=>packController?.abort();
function palette(){const q=$('search').value.toLowerCase();const all=[...new Set([...plan.flat().map(c=>c.id),...assets.catalog])].filter(id=>id!=='minecraft:air').sort(),ns=$('ns').value;const namespaces=[...new Set(all.map(id=>id.split(':')[0]))];$('ns').replaceChildren(new Option('所有命名空间',''),...namespaces.map(x=>new Option(x,x)));$('ns').value=namespaces.includes(ns)?ns:'';const ids=all.filter(id=>id.includes(q)&&(!$('ns').value||id.startsWith($('ns').value+':')));const pages=Math.max(1,Math.ceil(ids.length/100));page=Math.min(page,pages-1);$('paletteCount').textContent=all.length+' 个方块 · 匹配 '+ids.length+' · '+(page+1)+'/'+pages+' 页';$('prev').disabled=page===0;$('next').disabled=page>=pages-1;$('palette').replaceChildren();for(const id of ids.slice(page*100,(page+1)*100)){const b=document.createElement('button');b.textContent=id;b.onclick=async()=>{$('blockId').value=id;await defaults();palette();};if(id===$('blockId').value)b.className='active';$('palette').append(b);}}
async function defaults(){const id=$('blockId').value.trim(),bs=await assets.json(id,'blockstates');const variants=Object.keys(bs?.variants||{});const chosen=variants.find(x=>x==='')??variants[0];$('state').value=JSON.stringify(chosen?Object.fromEntries(chosen.split(',').map(x=>x.split('='))):{});status(bs?'已读取静态变体；不等于原生注册属性校验。':'没有该 ID 的原始 blockstate。');}
$('defaults').onclick=defaults;$('search').oninput=$('ns').onchange=()=>{page=0;palette();};$('prev').onclick=()=>{page--;palette();};$('next').onclick=()=>{page++;palette();};
$('jars').onchange=async e=>{playing=false;const files=[...e.target.files];if(!files.length)return;$('assetStatus').textContent='读取本地原版资源…';try{const n=await assets.addFiles(files);assets.textureCache.clear();modelCache.clear();revision++;dirty=true;palette();$('assetStatus').textContent=n.total+' 个方块 ID · '+n.archives+' 个资源归档（仅本机读取）';}catch(err){$('assetStatus').textContent='导入失败：'+err.message;}e.target.value='';};
function setMode(m){mode=m;for(const x of ['place','erase','pick'])$(x).classList.toggle('primary',x===m);}
for(const x of ['place','erase','pick'])$(x).onclick=()=>{playing=false;setMode(x);};
$('undo').onclick=()=>{playing=false;world.undo();changed();};$('redo').onclick=()=>{playing=false;world.redo();changed();};
$('layer').oninput=e=>{layer=+e.target.value;$('layerLabel').textContent=layer===63?'全部楼层':'Y ≤ '+layer;dirty=true;revision++;};
const ray=new THREE.Raycaster(),pointer=new THREE.Vector2();let down;
canvas.addEventListener('pointerdown',e=>{down=[e.clientX,e.clientY,e.button];});
canvas.addEventListener('pointerup',e=>{
 if(!down||down[2]!==0||Math.hypot(e.clientX-down[0],e.clientY-down[1])>5){down=null;return;}down=null;playing=false;
 const rect=canvas.getBoundingClientRect();pointer.set((e.clientX-rect.left)/rect.width*2-1,-(e.clientY-rect.top)/rect.height*2+1);ray.setFromCamera(pointer,camera);
 const hit=ray.intersectObjects([...root.children,plane],false)[0];if(!hit)return;
 const c=hit.object.userData.cells?.[hit.instanceId];let pos;
 if(c){pos=[...c.pos];if(mode==='pick'){$('blockId').value=c.id;$('state').value=JSON.stringify(c.state);palette();return;}if(mode==='place'){const v=hit.point.clone().sub(new THREE.Vector3(...pos));const a=[Math.abs(v.x),Math.abs(v.y),Math.abs(v.z)];const i=a.indexOf(Math.max(...a));pos[i]+=Math.sign(v.getComponent(i))||1;}}else{if(mode!=='place')return;pos=[Math.round(hit.point.x),0,Math.round(hit.point.z)];}
 try{const cell=validateCell({pos,id:mode==='erase'?'minecraft:air':$('blockId').value.trim(),state:mode==='erase'?{}:JSON.parse($('state').value)});world.apply([cell]);changed();$('coords').textContent=pos.join(', ');}catch(err){status(err.message);}
});
$('play').onclick=()=>{if(phase===plan.length){status('已完成；清空地块可重新开始。');return;}playing=true;};$('pause').onclick=()=>{playing=false;status('已暂停施工');};
$('clear').onclick=()=>{if(confirm('清空此建筑地块？')){playing=false;world.load({schema:1,type:'AEROWORLD_HOUSE_TEMPLATE',blocks:[]});phase=offset=0;changed();updateProgress();}};
function download(blob,name){const url=URL.createObjectURL(blob),a=document.createElement('a');a.href=url;a.download=name;a.click();setTimeout(()=>URL.revokeObjectURL(url),2000);}
$('save').onclick=()=>download(new Blob([JSON.stringify(world.export(),null,2)],{type:'application/json'}),'aeroworld-house.json');
$('mc').onclick=async()=>{try{const zip=new JSZip();zip.file('pack.mcmeta',JSON.stringify({pack:{pack_format:48,description:'AeroWorld house template'}}));zip.file('data/aeroworld/function/build.mcfunction',functionText(world.export()));download(await zip.generateAsync({type:'blob'}),'aeroworld-house-datapack.zip');status('导入隔离世界 datapacks，/reload 后从建筑原点执行 /function aeroworld:build。仅放置方块，不清理空气，不含方块实体 NBT。');}catch(e){status(e.message);}};
$('load').onclick=()=>$('loadFile').click();$('loadFile').onchange=async e=>{try{const f=e.target.files[0];if(!f)return;if(f.size>8000000)throw Error('模板过大');world.load(JSON.parse(await f.text()));playing=false;phase=plan.length;offset=0;changed();updateProgress();}catch(err){status(err.message);}e.target.value='';};
new ResizeObserver(()=>{renderer.setSize(canvas.clientWidth,canvas.clientHeight,false);camera.aspect=canvas.clientWidth/Math.max(1,canvas.clientHeight);camera.updateProjectionMatrix();}).observe(canvas);
const rotationMatrix=new THREE.Matrix4(),translationMatrix=new THREE.Matrix4(),instanceMatrix=new THREE.Matrix4(),axisVectors={x:new THREE.Vector3(1,0,0),y:new THREE.Vector3(0,1,0),z:new THREE.Vector3(0,0,1)};
function animateKinetics(t){
 if(!kineticOn||!kineticResult||kineticResult.errors.length)return;
 for(const inst of root.children){const local=inst.userData.kineticLocal;if(!local)continue;
  const cells=inst.userData.cells;for(let i=0;i<cells.length;i++){const c=cells[i],rpm=kineticResult.rpms[c.pos.join(',')]||0;translationMatrix.makeTranslation(...c.pos);rotationMatrix.makeRotationAxis(axisVectors[axisOf({...c,...c.state})],t/1000*rpm*Math.PI/30);instanceMatrix.multiplyMatrices(translationMatrix,rotationMatrix).multiply(local);inst.setMatrixAt(i,instanceMatrix);}
  inst.instanceMatrix.needsUpdate=true;
 }
}
let last=performance.now(),lastBuild=last;
function frame(t){const dt=Math.min(.1,(t-last)/1000);last=t;
 if(playing){credit+=dt*Number($('speed').value);if(t-lastBuild>130&&credit>=1){lastBuild=t;const batch=[];while(credit>=1&&phase<plan.length){batch.push(plan[phase][offset++]);credit--;if(offset===plan[phase].length){phase++;offset=0;}}if(batch.length){world.apply(batch);changed();updateProgress();}if(phase>=plan.length){playing=false;credit=0;}}}
 void rebuild().catch(e=>status('渲染失败：'+e.message));controls.update();animateKinetics(t);renderer.render(scene,camera);requestAnimationFrame(frame);}
window.__HOUSE_BUILDER__={export:()=>world.export(),getPhase:()=>phase,assets:()=>assets.catalog.size,rendered:()=>root.children.length,kinetics:()=>kineticResult,apply:cells=>{world.apply(cells);changed();}};
palette();changed();updateProgress();requestAnimationFrame(frame);
if(new URLSearchParams(location.search).get('manualAssets')!=='1')$('loadPack').click();
