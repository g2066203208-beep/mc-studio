import * as T from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
import {SLOTS,SCHEMA,parseLibrary,snapDelta,presetFor,readPreset,withPart} from './data.mjs?v=slots3';
const el=id=>document.getElementById(id);
const view=el('view'), slot=el('slot'),part=el('part'),suit=el('suit'), status=el('asset-status'), error=el('error');
let library=[],choices={},active=new Map(),stage,scene,camera,driver,orb,markers,spinMaterial;
const v=([x,y,z])=>new T.Vector3(x,z,y);
const lift=new T.Vector3(0,1.06,0);
function box(id,name,slot,color,w,h,d,x=0,y=0,z=0){
 const a=SLOTS[slot][1];
 const r=[w/2,d/2,h/2],offset=[x,y,z];
 const vertices=[[-1,-1,-1],[1,-1,-1],[1,1,-1],[-1,1,-1],[-1,-1,1],[1,-1,1],[1,1,1],[-1,1,1]].map(p=>p.map((n,i)=>a[i]+offset[i]+n*r[i]));
 return {id,name,suit:'内置练习件',slot,anchor:a,color,vertices,faces:[[3,2,1,0],[4,5,6,7],[0,1,5,4],[1,2,6,5],[2,3,7,6],[3,0,4,7]]};
}
const samples=parseLibrary({schema:SCHEMA,parts:[
 box('demo-head','练习铁盔','head.base','#7b949a',.55,.50,.54,0,0,.25),box('demo-crown','练习头顶饰','head.top','#c69a66',.15,.12,.13,0,.10,.035),box('demo-hat','练习帽檐','head.hat','#c5a16d',.75,.075,.65),box('demo-a','铆接胸片','torso.chest','#699c9d',.48,.37,.08),box('demo-b','青铜胸片','torso.chest','#c69a66',.48,.37,.08),box('demo-l','左护肩','shoulder.L','#7fada5',.31,.17,.37,-.024,0,-.06),box('demo-r','右护肩','shoulder.R','#7fada5',.31,.17,.37,.024,0,-.06),box('demo-cloak','蓝布后披风','cape.back','#507da1',.57,1,.065,0,-.025,-.52),box('demo-drape','灰布前垂片','drape.front','#91a5b4',.32,.53,.045,0,0,-.26)
]});
library=samples.slice();
function setError(msg){error.hidden=!msg;error.textContent=msg||''}
const materials=new Map(),tex=new Map();
function mat(texture,color){
 const k=texture||'color:'+(color||'#97adb6');let m=materials.get(k);if(m)return m;
 if(texture){let t=tex.get(texture);if(!t){t=new T.TextureLoader().load(texture);t.magFilter=T.NearestFilter;t.minFilter=T.NearestFilter;t.colorSpace=T.SRGBColorSpace;tex.set(texture,t);}
 m=new T.MeshStandardMaterial({map:t,alphaTest:.5,side:T.DoubleSide,roughness:.87,metalness:.02});}
 else m=new T.MeshStandardMaterial({side:T.DoubleSide,color:color||'#97adb6',roughness:.78});
 materials.set(k,m);return m;
}
function geo(raw,anchor){
 const faces=raw.faces, vertices=raw.vertices, uv=raw.uv,a=[],t=[],groups=[],mats=[];
 let offset=0;
 for(let fi=0;fi<faces.length;fi++){
  const face=faces[fi],mid=mat(raw.texturesByFace?.[fi]||raw.texture,raw.color);
  let mi=mats.indexOf(mid);if(mi<0){mi=mats.length;mats.push(mid)}
  const first=offset;
  for(let j=1;j<face.length-1;j++){
    for(const k of [0,j,j+1]){
      const x=vertices[face[k]],b=[x[0]-anchor[0],x[1]-anchor[1],x[2]-anchor[2]],n=v(b);
      a.push(n.x,n.y,n.z);const p=uv?.[fi]?.[k];t.push(p?.[0]??0,p?.[1]??0);offset++;
    }
  }
  const prev=groups.at(-1);
  if(prev&&prev.mi===mi)prev.count+=offset-first;else groups.push({start:first,count:offset-first,mi});
 }
 const g=new T.BufferGeometry();g.setAttribute('position',new T.Float32BufferAttribute(a,3));g.setAttribute('uv',new T.Float32BufferAttribute(t,2));g.computeVertexNormals();
 for(const group of groups)g.addGroup(group.start,group.count,group.mi);
 return new T.Mesh(g,mats);
}
function avatar(){
 const base=new T.Group(), m=new T.MeshStandardMaterial({color:'#293d4c',roughness:1}), detail=new T.MeshStandardMaterial({color:'#538390'});
 const put=(p,s,z=m)=>{const b=new T.Mesh(new T.BoxGeometry(...s),z);b.position.copy(v(p));base.add(b);};
 put([0,0,1.76],[.5,.5,.5]);put([0,0,1.13],[.49,.75,.245]);
 for(const s of [-1,1]){put([s*.373,0,1.125],[.245,.74,.245]);put([s*.12,0,.375],[.238,.75,.24]);put([s*.10,.252,1.78],[.085,.045,.01],detail)}
 scene.add(base);
}
function init(){
 scene=new T.Scene();scene.background=new T.Color('#142132');
 camera=new T.PerspectiveCamera(35,1,.025,60);
 driver=new T.WebGLRenderer({antialias:true,alpha:false});driver.outputColorSpace=T.SRGBColorSpace;driver.setPixelRatio(Math.min(devicePixelRatio||1,2));view.append(driver.domElement);
 orb=new OrbitControls(camera,driver.domElement);orb.target.copy(lift);orb.enableDamping=true;orb.minDistance=1.4;orb.maxDistance=12;
 scene.add(new T.HemisphereLight('#e2f2fb','#637282',2.4));
 const sun=new T.DirectionalLight('#fff6e4',1.85);sun.position.set(4,6,3);scene.add(sun);
 const grid=new T.GridHelper(9,36,'#37516e','#21364a');grid.position.y=-.018;scene.add(grid);
 stage=new T.Group();scene.add(stage);avatar();
 markers=new T.Group();markers.visible=false;scene.add(markers);spinMaterial=new T.MeshBasicMaterial({color:'#85ecf2'});
 for(const [k,data] of Object.entries(SLOTS)){const m=new T.Mesh(new T.SphereGeometry(.025,10,8),spinMaterial);m.position.copy(v(data[1]));m.name=k;markers.add(m)}
 new ResizeObserver(()=>{const w=view.clientWidth,h=view.clientHeight;if(!w||!h)return;camera.aspect=w/h;camera.updateProjectionMatrix();driver.setSize(w,h,false);}).observe(view);
 const update=()=>{orb.update();driver.render(scene,camera);requestAnimationFrame(update)};update();
 setView('front');
}
function setView(k){if(!camera)return; const coords=k==='rear'?[.06,1.43,-4.9]:k==='side'?[4.9,1.42,.03]:[.10,1.43,4.9];camera.position.set(...coords);orb.target.copy(lift);orb.update()}
function options(select,arr){
 select.replaceChildren(...arr.map(([key,n])=>{const o=document.createElement('option');o.value=key;o.textContent=n;return o}));
}
function refreshSuits(){
 const old=suit.value, suits=[...new Set(library.map(x=>x.suit))].sort();
 options(suit,[['','全部套装'],...suits.map(k=>[k,k])]);suit.value=suits.includes(old)?old:'';
}
function refreshParts(){
 const val=choices[slot.value]||'';
 const found=library.filter(p=>p.slot===slot.value&&(!suit.value||p.suit===suit.value||p.id===val));
 options(part,[['','不装备'],...found.map(p=>[p.id,p.name])]);part.value=val;
 el('mounted').replaceChildren(...Object.entries(choices).flatMap(([s,id])=>{
  const p=library.find(x=>x.id===id);if(!p)return [];const row=document.createElement('div');row.textContent=SLOTS[s][0]+'：'+p.name;return [row];
 }));
}
function draw(){
 if(!stage)return;
 for(const [s,g] of active){if(choices[s]!==g.userData.id){stage.remove(g);g.traverse(o=>o.geometry?.dispose());active.delete(s)}}
 for(const [s,id] of Object.entries(choices)){if(active.has(s))continue;const p=library.find(x=>x.id===id);if(!p)continue;
  const g=new T.Group();g.userData.id=p.id;const target=SLOTS[s][1];g.position.copy(v(target));g.userData.delta=snapDelta(target,p.anchor);
  for(const m of p.meshes)g.add(geo(m,p.anchor));stage.add(g);active.set(s,g);
 }
 stage.userData.mounted=[...active.keys()];document.body.dataset.mounted=String(active.size);
}
function update(){refreshParts();draw()}
function load(file,max){if(!file||file.size>max)throw Error('文件过大或未选择文件');return file.text().then(JSON.parse)}
el('library').addEventListener('change',async e=>{
 try{const p=parseLibrary(await load(e.target.files[0],64*1024*1024));const map=new Map(library.map(x=>[x.id,x]));for(const a of p)map.set(a.id,a);
  library=[...map.values()];const n=new Set(p.map(q=>q.suit)).size;status.textContent='本机已导入 '+n+' 套、'+p.length+' 组选件。文件没有上传。';refreshSuits();update();setError('');
 }catch(e){setError(e.message)}finally{el('library').value=''}
});
el('preset').addEventListener('change',async e=>{
 try{choices=readPreset(await load(e.target.files[0],128*1024),library);update();setError('');}
 catch(e){setError(e.message)}finally{el('preset').value=''}
});
el('export').onclick=()=>{const url=URL.createObjectURL(new Blob([JSON.stringify(presetFor(choices),null,2)],{type:'application/json'}));
 const a=document.createElement('a');a.href=url;a.download='Godone-盔甲搭配.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000)};
el('clear').onclick=()=>{choices={};update()};
options(slot,Object.entries(SLOTS).map(([id,value])=>[id,value[0]]));refreshSuits();
slot.onchange=refreshParts;suit.onchange=refreshParts;
part.onchange=()=>{try{choices=withPart(choices,slot.value,library.find(x=>x.id===part.value),library);update();setError('')}catch(e){refreshParts();setError(e.message)}};
for(const a of document.querySelectorAll('[data-view]'))a.onclick=()=>setView(a.dataset.view);
el('points').onclick=e=>{if(markers){markers.visible=!markers.visible;e.currentTarget.setAttribute('aria-pressed',String(markers.visible))}};
try{init()}catch(ex){setError('当前设备未能初始化 WebGL：'+ex.message);}
choices={ 'head.base':'demo-head','torso.chest':'demo-a','shoulder.L':'demo-l','shoulder.R':'demo-r','cape.back':'demo-cloak' };update();
