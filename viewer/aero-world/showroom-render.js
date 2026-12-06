import * as THREE from 'three';
import {ModResourceLoader} from './showroom-resources.js';
import {catalog} from './showroom-catalog.mjs';
import {readStructure} from './nbt-reader.mjs';
const assets=new ModResourceLoader(),canvas=document.querySelector('#stage'),renderer=new THREE.WebGLRenderer({canvas,antialias:true,preserveDrawingBuffer:true});
renderer.setPixelRatio(1);renderer.outputColorSpace=THREE.SRGBColorSpace;
renderer.shadowMap.enabled=true;renderer.shadowMap.type=THREE.PCFSoftShadowMap;
const scene=new THREE.Scene();scene.background=new THREE.Color(0xe3e5dc);
const camera=new THREE.OrthographicCamera(-15,15,12,-12,.1,200);
scene.add(new THREE.HemisphereLight(0xf8fbff,0x919681,1.65));
const sun=new THREE.DirectionalLight(0xffefd3,2.2);sun.position.set(-22,37,-26);sun.castShadow=true;sun.shadow.mapSize.set(2048,2048);Object.assign(sun.shadow.camera,{left:-30,right:30,top:30,bottom:-30,near:.5,far:100});sun.shadow.normalBias=.035;sun.shadow.bias=-.00015;scene.add(sun);scene.add(sun.target);
const ground=new THREE.Mesh(new THREE.PlaneGeometry(200,200),new THREE.MeshStandardMaterial({color:0xdaddd2,roughness:1}));ground.rotation.x=-Math.PI/2;ground.position.y=-.58;ground.receiveShadow=true;scene.add(ground);
const root=new THREE.Group();scene.add(root);
let ready=false;
document.querySelector('#jar').addEventListener('change',async e=>{try{await assets.addFiles([...e.target.files]);ready=true;window.__assetReady=true;}catch(err){window.__assetError=err.message;}});
const modelCache=new Map();
async function model(c){const k=c.id+'|'+JSON.stringify(c.state);if(!modelCache.has(k))modelCache.set(k,assets.buildShape(c.id,c.state));return modelCache.get(k);}
function size(){renderer.setSize(innerWidth,innerHeight,false);}
function setCamera(h,view){
 const [x,y,z]=h.dimensions;const target=new THREE.Vector3(x/2-.5,view===2?2.4:y*.44,z/2-.5);const vectors=[[1,.75,-1],[-1,.7,1],[1,1.8,-.9],[.1,2,-.15]];
 const direction=new THREE.Vector3(...vectors[view]).normalize();camera.position.copy(target).addScaledVector(direction,55);camera.lookAt(target);
 camera.updateMatrixWorld(true);const box=new THREE.Box3().setFromObject(root);const lo=box.min,hi=box.max;let dx=0,dy=0;for(const a of [lo.x,hi.x])for(const b of [lo.y,hi.y])for(const c of [lo.z,hi.z]){const p=new THREE.Vector3(a,b,c).applyMatrix4(camera.matrixWorldInverse);dx=Math.max(dx,Math.abs(p.x));dy=Math.max(dy,Math.abs(p.y));}const aspect=innerWidth/innerHeight;const extent=Math.max(dy,dx/aspect)*1.10;camera.left=-extent*aspect;camera.right=extent*aspect;camera.top=extent;camera.bottom=-extent;camera.updateProjectionMatrix();sun.target.position.copy(target);sun.position.copy(target).add(new THREE.Vector3(-22,37,-26));
}
async function draw(id,view=0){
 if(!ready)throw Error('Original asset archive not loaded');
 const entry=catalog.find(x=>x.id===id);if(!entry)throw Error('Unknown model');const nbt=await readStructure(await fetch('./blueprints/'+id+'.nbt').then(r=>{if(!r.ok)throw Error('NBT unavailable');return r.arrayBuffer();}));const h={...entry,dimensions:nbt.dimensions,data:{blocks:nbt.blocks}};
 for(const o of root.children)o.dispose?.();root.clear();
 const cells=h.data.blocks.filter(c=>view!==2||c.pos[1]<=4),groups=new Map(),missing=new Set();
 for(const c of cells){const k=c.id+'|'+JSON.stringify(c.state);if(!groups.has(k))groups.set(k,[]);groups.get(k).push(c);}
 const a=new THREE.Matrix4(),b=new THREE.Matrix4();
 for(const cs of groups.values()){
  const shape=await model(cs[0]);if(!shape){missing.add(cs[0].id+' '+JSON.stringify(cs[0].state));continue;}
  shape.updateMatrixWorld(true);
  shape.traverse(o=>{if(!o.isMesh)return;
   const inst=new THREE.InstancedMesh(o.geometry,o.material,cs.length);
   cs.forEach((c,i)=>{a.makeTranslation(...c.pos);b.multiplyMatrices(a,o.matrixWorld);inst.setMatrixAt(i,b);});
   inst.instanceMatrix.needsUpdate=true;inst.castShadow=!o.material.transparent;inst.receiveShadow=true;root.add(inst);
  });
 }
 size();setCamera(h,view);renderer.render(scene,camera);renderer.render(scene,camera);
 return {count:cells.length,missing:[...missing],instances:root.children.length,textured:root.children.filter(o=>!!o.material.map).length};
}
window.__showroom={draw,ids:catalog.map(h=>h.id)};