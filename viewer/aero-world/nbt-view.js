import * as THREE from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
import {ModResourceLoader} from './showroom-resources.js';
import {readStructure} from './nbt-reader.mjs';
import {loadPack} from './pack-loader.js';
const $=id=>document.getElementById(id),assets=new ModResourceLoader(),canvas=document.querySelector('canvas'),renderer=new THREE.WebGLRenderer({canvas,antialias:true});
renderer.setPixelRatio(Math.min(devicePixelRatio,1.5));renderer.outputColorSpace=THREE.SRGBColorSpace;
const scene=new THREE.Scene();scene.background=new THREE.Color(0xe3e5dc);scene.add(new THREE.HemisphereLight(0xffffff,0x888b75,1.8));const sun=new THREE.DirectionalLight(0xfff2d9,2.0);sun.position.set(-20,40,-20);scene.add(sun);
const camera=new THREE.PerspectiveCamera(45,1,.1,500),controls=new OrbitControls(camera,canvas),root=new THREE.Group();scene.add(root);controls.enableDamping=true;let nbt=null,rev=0,loading=false;const cache=new Map(),missingGeo=new THREE.BoxGeometry(.94,.94,.94),missingMat=new THREE.MeshBasicMaterial({color:0xdd4499,wireframe:true});
function reset(){if(!nbt)return;const [x,y,z]=nbt.dimensions;const size=Math.max(x,y,z);controls.target.set((x-1)/2,(y-1)/2,(z-1)/2);camera.position.copy(controls.target).add(new THREE.Vector3(1,.8,-1).multiplyScalar(size*1.2));controls.update();}
function resize(){renderer.setSize(canvas.clientWidth,canvas.clientHeight,false);camera.aspect=canvas.clientWidth/Math.max(1,canvas.clientHeight);camera.updateProjectionMatrix();}new ResizeObserver(resize).observe(canvas);
async function draw(){if(!nbt)return;const r=++rev,groups=new Map();for(const c of nbt.blocks){if(c.pos[1]>+$('layer').value)continue;const k=c.id+'|'+JSON.stringify(c.state);if(!groups.has(k))groups.set(k,[]);groups.get(k).push(c);}
 const next=new THREE.Group(),a=new THREE.Matrix4(),b=new THREE.Matrix4();let missing=0;const missingIds={};let textured=0;
 for(const [k,cs] of groups){if(!cache.has(k))cache.set(k,assets.buildShape(cs[0].id,cs[0].state));const model=await cache.get(k);if(r!==rev)return;if(!model){missing+=cs.length;missingIds[cs[0].id]=(missingIds[cs[0].id]||0)+cs.length;const inst=new THREE.InstancedMesh(missingGeo,missingMat,cs.length);cs.forEach((c,i)=>{a.makeTranslation(...c.pos);inst.setMatrixAt(i,a);});next.add(inst);continue;}model.updateMatrixWorld(true);model.traverse(o=>{if(!o.isMesh)return;const inst=new THREE.InstancedMesh(o.geometry,o.material,cs.length);cs.forEach((c,i)=>{a.makeTranslation(...c.pos);b.multiplyMatrices(a,o.matrixWorld);inst.setMatrixAt(i,b);});next.add(inst);if(o.material.map)textured++;});}
 if(r!==rev)return;for(const o of root.children)o.dispose?.();root.clear();for(const o of [...next.children])root.add(o);$('loading').hidden=!!root.children.length;$('loading').textContent='未找到可渲染资源，请导入本地原版 JAR。';$('status').textContent=nbt.blocks.length+' 个方块 · 当前层缺失模型 '+missing+' 个（粉色线框，非真实材质） · 静态结构预览，不执行 Mod 逻辑。';window.__nbtView={count:nbt.blocks.length,missing,missingIds,textured,meshes:root.children.length};}
async function add(files){await assets.addFiles(files);cache.clear();await draw();}
$('jars').onchange=async e=>{try{await add([...e.target.files]);}catch(e){$('status').textContent=e.message;}};
$('pack').onclick=async()=>{if(loading)return;loading=true;$('pack').disabled=true;try{await loadPack(assets,({results,total})=>$('status').textContent='整合包资源 '+results.filter(r=>r.ok).length+'/'+total,new AbortController().signal);cache.clear();await draw();}catch(e){$('status').textContent=e.message;}finally{loading=false;$('pack').disabled=false;}};
$('layer').oninput=()=>draw().catch(e=>$('status').textContent=e.message);$('reset').onclick=reset;
renderer.setAnimationLoop(()=>{controls.update();renderer.render(scene,camera);});
const id=new URLSearchParams(location.search).get('id')||'cottage';if(!['cottage','townhouse','workshop','townscape'].includes(id))throw Error('未知蓝图');
const file='./blueprints/'+id+'.nbt';$('download').href=file;$('download').download=id+'.nbt';$('name').textContent=({cottage:'林间小屋',townhouse:'红砖街区住宅',workshop:'工业街角工坊',townscape:'老公寓与街角便利店'})[id];
async function init(){const r=await fetch(file);if(!r.ok)throw Error('NBT 未发布');nbt=await readStructure(await r.arrayBuffer());$('layer').max=nbt.dimensions[1]-1;$('layer').value=$('layer').max;reset();
 if(new URLSearchParams(location.search).has('manualAssets')){$('loading').textContent='选择本地原始 JAR';return;}
 const manifest=await fetch('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json').then(r=>r.json());const ver=manifest.versions.find(v=>v.id==='1.21.1');const meta=await fetch(ver.url).then(r=>r.json());const c=meta.downloads.client;const bytes=await fetch(c.url).then(r=>{if(!r.ok)throw Error('原版下载失败');return r.arrayBuffer();});const hash=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-1',bytes)),v=>v.toString(16).padStart(2,'0')).join('');if(hash!==c.sha1||bytes.byteLength!==c.size)throw Error('原版文件校验失败');await add([new File([bytes],'minecraft-1.21.1.jar')]);}
init().catch(e=>{$('loading').textContent='原版资源未加载：请导入本地 JAR';$('status').textContent=e.message;});
