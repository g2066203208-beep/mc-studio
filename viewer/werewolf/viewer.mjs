import * as THREE from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
import {parts,bones,palette} from './model.mjs?v=6';
if(new URLSearchParams(location.search).get('character')==='warden'){if(new URLSearchParams(location.search).get('legacy')==='1')initWardenLegacy();else initWarden();}else{
const S=1024,atlas=document.createElement('canvas');atlas.width=atlas.height=S;
const ctx=atlas.getContext('2d',{alpha:false});ctx.fillStyle='#181e26';ctx.fillRect(0,0,S,S);
const F=Math.floor, R=Math.round;
// Original painted pixel motifs. Each contour is deliberately authored on a 32-unit
// composition grid and rasterized at native texel density. No noise, strokes around
// cuboid edges, canvas gradients, antialiased strokes or repeated border patterns.
const paintRamps={
 fur:['#292631','#393845','#484a59','#5c6371','#737f8a','#929da2','#b9bec0'],
 dark:['#191923','#282a38','#363d4b','#495464','#606f7d','#82919c','#a8b0b1'],
 mane:['#242330','#333643','#454e5b','#5a6876','#71818e','#97a5ad','#c2c6c6'],
 silver:['#434452','#5b6471','#78838c','#929ea4','#b0bab9','#cbd1cb','#e4e3d8'],
 cream:['#64555c','#82706d','#a18b80','#bfa99a','#d8c6af','#ecdec7','#fff0d8'],
 muzzle:['#49434e','#625c67','#827c82','#a59e9a','#c0b8aa','#ded3bd','#f1e5d2'],
 nose:['#14121e','#1d202c','#2b303d','#3c4553','#5a6775','#85939e','#b0bdc5'],
 ear:['#47313e','#67414c','#8b555e','#ad6c70','#c98d88','#e6ac9c','#f6c7ad'],
 cloth:['#141823','#202633','#2c3847','#3a495b','#4a5e6f','#657b88','#91a1a3'],
 lining:['#2d1928','#492a3b','#66384b','#87495a','#a8616c','#ca8587','#e8aba1'],
 leather:['#30232a','#493239','#654549','#856051','#ac8260','#cba479','#e9c698'],
 metal:['#46333c','#685145','#8d714e','#b19560','#d5b679','#eed5a0','#fff1c9'],
 claw:['#67575a','#897667','#b09b81','#cbb89b','#e6d4b5','#f7e6cb','#fff8e7'],
 red:['#3d2031','#5b2b3d','#80404d','#a45460','#bd6b72','#d98b87','#f1b0a0'],
 eye:['#191b2c','#3a2933','#6e4336','#ac7439','#dfaa52','#f4d083','#fff2ca'],
 black:['#17121f','#201a29','#2c2535','#3b3344','#504758','#706575','#968d95']
};
const furKinds=new Set(['fur','dark','mane','silver','cream','muzzle']);
function patch(w,h,mat,face,detail,name){
 const a=document.createElement('canvas');a.width=w;a.height=h;const c=a.getContext('2d',{alpha:false});
 const ramp=paintRamps[mat],data=c.createImageData(w,h);
 const rgb=ramp.map(s=>[parseInt(s.slice(1,3),16),parseInt(s.slice(3,5),16),parseInt(s.slice(5,7),16)]);
 const neutral=face===0?2:face===1?4:face===3?3:face===5?3:3;
 const grid=new Uint8Array(w*h);grid.fill(neutral);
 // Hard, pixel-quantized polygons sampled at the centers of actual texels.
 const P=(tone,...pts)=>{for(let yy=0;yy<h;yy++)for(let xx=0;xx<w;xx++){
   const x=(xx+.5)*32/w,y=(yy+.5)*32/h;let inside=false;
   for(let i=0,j=pts.length-2;i<pts.length;j=i,i+=2){
     const ax=pts[i],ay=pts[i+1],bx=pts[j],by=pts[j+1];
     if((ay>y)!==(by>y)&&x<(bx-ax)*(y-ay)/(by-ay)+ax)inside=!inside;
   }
   if(inside)grid[yy*w+xx]=Math.max(0,Math.min(6,tone));
 }};
 const band=(tone,x,y,ww,hh)=>P(tone,x,y,x+ww,y,x+ww,y+hh,x,y+hh);
 const fur=(isLight=false)=>{
   const b=neutral,hi=Math.min(5,b+1),lo=Math.max(0,b-1);
   // Asymmetric broad masses; no equal-width strips at the edge.
   P(lo,14,32,19,23,22,20,20,15,25,11,32,13,32,32);
   P(Math.max(0,lo-1),25,32,26,26,29,24,28,21,32,18,32,32);
   P(hi,0,0,20,0,22,4,16,5,15,10,10,9,8,15,3,13,0,17);
   P(hi,0,20,5,17,9,18,10,21,15,21,12,25,8,24,6,30,0,30);
   P(Math.min(6,hi+1),4,1,12,1,13,4,9,4,8,7,4,7);
   if(w>=15&&h>=15){
      P(b,13,12,17,9,21,10,20,13,17,13,16,16,12,16);
      P(hi,17,17,20,14,23,15,22,18,19,18,18,21,15,21);
      P(lo,4,27,8,25,10,27,12,27,10,31,4,32);
   }
 };
 const hair=()=>{
   // Unequal clumps, tapered tips, a staggered broad shine. Avoid comb-like equal stripes.
   P(1,0,0,11,0,10,8,5,16,4,26,0,32);
   P(2,17,0,32,0,32,32,25,32,27,18,22,13,23,7);
   P(4,3,3,12,0,19,0,19,5,15,9,12,10,12,15,8,17,5,25,4,22,6,14);
   P(5,6,6,12,3,18,3,18,6,13,9,9,10,9,13,6,14);
   P(3,17,10,23,6,27,8,27,14,22,18,22,24,17,32,14,32,16,22,18,19);
   P(4,20,11,24,9,26,12,23,15,20,17);
   P(2,8,19,12,14,16,13,14,20,10,24,8,32,5,32);
   P(1,16,32,20,26,24,24,24,32);
 };
 if(furKinds.has(mat)){
   if(detail==='hair'||name.includes('hair')||name.includes('lock'))hair();
   else if(detail==='face'&&face===2){
      grid.fill(2);
      P(4,0,0,22,0,25,4,20,7,17,11,13,9,9,12,3,10,0,14);
      P(3,24,0,32,0,32,15,28,13,25,9,20,7);
      P(1,0,14,6,13,11,16,13,17,13,21,7,20,3,23,0,22);
      P(1,32,13,27,12,23,15,19,17,20,21,26,20,29,23,32,22);
      P(3,12,15,16,11,20,15,21,22,18,24,14,24,11,21);
      P(4,0,23,4,21,7,24,12,25,13,29,17,30,16,32,0,32);
      P(3,32,23,27,21,24,24,19,25,18,29,16,32,32,32);
      P(5,3,24,6,23,8,26,11,27,10,29,6,28,4,26);
      P(0,12,23,16,24,20,23,19,26,13,26);
   }else if(detail==='snout'||name.includes('muzzle')||name==='jaw'){
      P(4,0,0,25,0,30,5,26,12,14,14,7,10,0,15);
      P(5,6,1,22,1,23,6,17,8,9,7);
      P(2,0,21,9,22,14,25,20,23,27,20,32,19,32,32,0,32);
      if(face===2&&w>=12&&h>=7&&name!=='jaw'){band(1,5,18,3,3);band(2,11,21,2,2);band(1,24,19,3,3);}
   }else if(detail==='blaze'){
      grid.fill(2);
      P(4,0,0,32,0,28,8,30,13,23,17,25,21,17,28,14,32,10,25,7,24,8,19,0,15);
      P(5,4,0,22,0,23,4,18,8,17,13,12,12,11,17,7,11,3,9);
      P(3,16,15,21,13,24,17,22,21,17,24,15,29,10,24,13,21);
   }else{
      fur();
      if(name.includes('paw')||name.includes('palm')||name.includes('finger')){
       P(1,0,19,8,18,11,22,16,23,20,20,26,22,32,18,32,32,0,32);
       P(4,4,5,13,3,16,8,13,12,7,11,4,15);
       if(w>9&&h>12)P(3,19,5,25,6,26,12,22,14,19,11);
      }
   }
 }else if(mat==='cloth'||mat==='lining'){
   grid.fill(neutral);
   // Cloth folds have a large plane and a narrow cast shadow, not outlines.
   P(1,0,0,5,0,8,7,7,18,11,26,9,32,0,32);
   P(2,22,0,32,0,32,32,24,32,26,24,22,17,25,8);
   P(4,6,0,23,0,21,7,17,9,13,15,11,12,12,7);
   P(4,11,19,17,14,21,16,19,20,15,23,12,28,9,28);
   P(1,15,32,19,25,22,26,20,32);
   if(name.includes('vest')&&face===2&&w>=7&&h>=16){
      // Deliberate seam broken by shaped hem and a small tailored pocket.
      P(1,9,20,25,19,26,25,24,29,11,28);
      P(3,9,19,25,18,25,21,9,22);
      P(4,10,19,24,18,24,19,10,20);
      band(5,21,20,3,2);
   }
   if(name.includes('trousers')&&face===2){P(1,12,0,19,0,21,12,18,20,17,32,13,32,14,19);P(3,3,5,10,5,12,14,7,19,4,15);}
 }else if(mat==='leather'){
   grid.fill(2);P(3,0,1,32,0,32,12,23,10,15,13,6,10,0,13);P(1,0,22,10,24,18,20,26,23,32,19,32,32,0,32);
   if(w>=10&&h>=3){for(let x=3;x<30;x+=7)band(5,x,6,3,3);}
   if(name.includes('wrap')&&h>7)P(4,0,13,9,12,23,6,32,4,32,7,23,10,8,16,0,17);
 }else if(mat==='red'){
   grid.fill(2);
   P(1,0,21,6,17,12,19,17,15,25,16,32,10,32,32,0,32);
   P(3,0,3,11,0,32,0,32,9,24,9,17,14,9,10,4,14,0,12);
   P(4,5,3,13,1,25,1,23,4,16,7,9,5,5,8);
   if(h>10)P(0,12,26,20,21,25,24,25,27,18,29,13,32,8,32);
 }else if(mat==='metal'){
   grid.fill(2);P(5,0,0,32,0,32,6,6,6,6,25,0,25);P(0,5,26,26,26,26,6,32,6,32,32,5,32);
   if(detail==='buckle'){P(1,7,8,26,8,26,25,7,25);P(4,15,9,18,9,18,25,15,25);}
 }else if(mat==='claw'){
   grid.fill(2);P(4,0,0,23,0,26,9,21,16,17,22,9,32,0,32);P(6,3,0,14,0,15,6,8,11,5,16,3,16);
   P(1,26,8,32,5,32,32,12,32,19,22,23,19);
 }else if(mat==='nose'){
   grid.fill(1);P(3,2,1,30,1,30,9,23,14,9,13,2,10);P(5,7,3,19,3,18,7,7,7);P(0,0,17,11,16,15,22,20,17,32,14,32,32,0,32);
 }else if(mat==='ear'){
   grid.fill(2);P(0,0,0,10,0,7,11,12,24,16,32,0,32);P(3,14,0,26,4,25,13,19,21,14,24,10,14);
   P(4,15,5,22,6,20,13,16,15);P(1,24,20,32,8,32,32,13,32);
 }
 // Darker underside tint via the selected face plane, not a drawn border.
 for(let i=0;i<grid.length;i++){let n=grid[i];if(furKinds.has(mat)&&!['face','snout','blaze','hair'].includes(detail))n=Math.max(neutral-1,Math.min(neutral+1,n));if(face===0)n=Math.max(0,n-1);else if(face===1)n=Math.min(6,n+1);let color=rgb[n];data.data[i*4]=color[0];data.data[i*4+1]=color[1];data.data[i*4+2]=color[2];data.data[i*4+3]=255;}
 c.putImageData(data,0,0);return a;
}
const faces=[[[0,3,2,1],[0,0,-1]],[[4,5,6,7],[0,0,1]],[[0,1,5,4],[0,-1,0]],[[3,7,6,2],[0,1,0]],[[0,4,7,3],[-1,0,0]],[[1,2,6,5],[1,0,0]]];
const corners=[[-1,-1,-1],[1,-1,-1],[1,1,-1],[-1,1,-1],[-1,-1,1],[1,-1,1],[1,1,1],[-1,1,1]];
const coord=([x,y,z])=>new THREE.Vector3(x/16,z/16,-y/16);
const texture=new THREE.CanvasTexture(atlas);texture.colorSpace=THREE.SRGBColorSpace;texture.magFilter=THREE.NearestFilter;texture.minFilter=THREE.NearestFilter;texture.generateMipmaps=false;
const material=new THREE.MeshLambertMaterial({map:texture});
const rawMaterial=new THREE.MeshBasicMaterial({map:texture});
const group=new THREE.Group(), joints={};
// Convert source XYZ (height Z) to Three.js basis, keeping editable rotations as transforms.
const basis=new THREE.Matrix4().makeRotationX(-Math.PI/2),basisInv=basis.clone().invert();
function rotationFor(r){return new THREE.Quaternion().setFromRotationMatrix(basis.clone().multiply(new THREE.Matrix4().makeRotationFromEuler(new THREE.Euler(...r.map(x=>x*Math.PI/180),'ZYX'))).multiply(basisInv));}
for(const [name,[parent,pivot]] of Object.entries(bones)){
 const node=new THREE.Group();node.name=name;node.position.copy(coord(pivot));if(parent){node.position.sub(coord(bones[parent][1]));joints[parent].add(node)}else group.add(node);joints[name]=node;
}
let cx=1,cy=1,row=0;
const eyePatches=[],namedMeshes={};
for(const p of parts){
 const local=corners.map(c=>new THREE.Vector3(...c.map((v,i)=>v*p.s[i]/2)));
 const pos=[],norm=[],uv=[],idx=[];
 for(let fi=0;fi<faces.length;fi++){
  const [ids,n]=faces[fi];const q=ids.map(i=>local[i]);const w=Math.max(2,R(q[0].distanceTo(q[1])*4)),h=Math.max(2,R(q[0].distanceTo(q[3])*4));
  if(cx+w+2>=S){cx=1;cy+=row+2;row=0}if(cy+h+2>=S)throw Error('atlas overflow');
  if(p.detail.startsWith('eye')&&fi===2)eyePatches.push({x:cx,y:cy,w,h,side:p.detail==='eyeL'?-1:1});
  const img=patch(w,h,p.mat,fi,p.detail,p.name);ctx.drawImage(img,cx,cy);ctx.drawImage(img,0,0,1,h,cx-1,cy,1,h);ctx.drawImage(img,w-1,0,1,h,cx+w,cy,1,h);ctx.drawImage(img,0,0,w,1,cx,cy-1,w,1);ctx.drawImage(img,0,h-1,w,1,cx,cy+h,w,1);
  const start=pos.length/3;const normal=new THREE.Vector3(...n);const n2=[normal.x,normal.z,-normal.y];
  const t=[[cx+.01,cy+h-.01],[cx+w-.01,cy+h-.01],[cx+w-.01,cy+.01],[cx+.01,cy+.01]];
  for(let j=0;j<4;j++){pos.push(q[j].x/16,q[j].z/16,-q[j].y/16);norm.push(...n2);uv.push(t[j][0]/S,1-t[j][1]/S);}
  idx.push(start,start+1,start+2,start,start+2,start+3);cx+=w+3;row=Math.max(row,h);
 }
 const g=new THREE.BufferGeometry();g.setAttribute('position',new THREE.Float32BufferAttribute(pos,3));g.setAttribute('normal',new THREE.Float32BufferAttribute(norm,3));g.setAttribute('uv',new THREE.Float32BufferAttribute(uv,2));g.setIndex(idx);
 const mesh=new THREE.Mesh(g,material);mesh.name=p.name;namedMeshes[p.name]=mesh;mesh.quaternion.copy(rotationFor(p.rot));mesh.userData.part=p;mesh.position.copy(coord(p.c).sub(coord(bones[p.bone][1])));joints[p.bone].add(mesh);
}
// Exact planar clipping against sibling oriented boxes. Keep UVs and normals on the
// surviving polygons; do not offset vertices or hide whole meshes. The raw mesh stays
// available for editing. Coplanar faces use deterministic ownership.
const rawGeometry=new Map(Object.values(namedMeshes).map(o=>[o.name,o.geometry]));
const clipStats={sourceTriangles:0,visibleTriangles:0,removedPolygons:0};
const eps=1e-7;
const splitPoly=(poly,axis,sign,limit)=>{
 const inside=[],outside=[];
 for(let i=0;i<poly.length;i++){
  const a=poly[i],b=poly[(i+1)%poly.length],da=sign*a.q.getComponent(axis)-limit,db=sign*b.q.getComponent(axis)-limit;
  const ia=da<=eps,ib=db<=eps;
  (ia?inside:outside).push(a);
  if(ia!==ib){const f=da/(da-db),p={p:a.p.clone().lerp(b.p,f),q:a.q.clone().lerp(b.q,f),uv:a.uv.clone().lerp(b.uv,f)};inside.push(p);outside.push(p);}
 }
 return [inside,outside];
};
function removeOccluded(mesh,others){
 const original=rawGeometry.get(mesh.name),p=original.attributes.position,n=original.attributes.normal,u=original.attributes.uv;
 const P=[],N=[],U=[],I=[];
 mesh.updateMatrix();const matrix=mesh.matrix.clone();
 const boxes=others.filter(o=>o!==mesh).map(o=>{o.updateMatrix();const inv=o.matrix.clone().invert().multiply(matrix);return {o,inv,half:[o.userData.part.s[0]/32,o.userData.part.s[2]/32,o.userData.part.s[1]/32]};});
 for(let face=0;face<6;face++){
  const k=face*4,normal=new THREE.Vector3().fromBufferAttribute(n,k);
  let polys=[[0,1,2,3].map(i=>({p:new THREE.Vector3().fromBufferAttribute(p,k+i),uv:new THREE.Vector2().fromBufferAttribute(u,k+i)}))];
  for(const {o,inv,half} of boxes){
   const next=[];
   for(const poly of polys){
    let remaining=poly.map(a=>({...a,q:a.p.clone().applyMatrix4(inv)}));
    // If all vertices are on the same outer plane, keep the higher-priority face.
    const coplanar=[0,1,2].some(ax=>[-1,1].some(sign=>remaining.every(a=>Math.abs(sign*a.q.getComponent(ax)-half[ax])<eps)&&normal.clone().transformDirection(inv).getComponent(ax)*sign>.9999));
    if(coplanar&&mesh.id>o.id){next.push(poly);continue;}
    for(let axis=0;axis<3&&remaining.length>=3;axis++)for(const sign of [-1,1]){
      if(remaining.length<3)break;
      const [inside,outside]=splitPoly(remaining,axis,sign,half[axis]);if(outside.length>=3)next.push(outside);remaining=inside;
    }
    if(remaining.length>=3)clipStats.removedPolygons++;
   }
   polys=next;if(!polys.length)break;
  }
  for(const poly of polys){for(let i=1;i+1<poly.length;i++){
    const a=poly[0],b=poly[i],c=poly[i+1];if(b.p.clone().sub(a.p).cross(c.p.clone().sub(a.p)).lengthSq()<1e-17)continue;
    for(const q of [a,b,c]){I.push(P.length/3);P.push(...q.p.toArray());N.push(...normal.toArray());U.push(...q.uv.toArray());}
  }}
 }
 const g=new THREE.BufferGeometry();g.setAttribute('position',new THREE.Float32BufferAttribute(P,3));g.setAttribute('normal',new THREE.Float32BufferAttribute(N,3));g.setAttribute('uv',new THREE.Float32BufferAttribute(U,2));g.setIndex(I);return g;
}
function rebuildBone(parent){const siblings=parent.children.filter(o=>o.userData.part);for(const mesh of siblings){
 const old=mesh.geometry;mesh.geometry=removeOccluded(mesh,siblings);if(old!==rawGeometry.get(mesh.name))old.dispose();
}}
for(const j of Object.values(joints))rebuildBone(j);
clipStats.sourceTriangles=parts.length*12;clipStats.visibleTriangles=Object.values(namedMeshes).reduce((sum,o)=>sum+o.geometry.index.count/3,0);
console.log('CUBOID_SURFACE_CLIP',clipStats);
texture.needsUpdate=true;
const canvas=document.querySelector('#canvas'),stage=document.querySelector('#stage'),renderer=new THREE.WebGLRenderer({canvas,alpha:true,antialias:true,preserveDrawingBuffer:true});
renderer.setPixelRatio(Math.min(devicePixelRatio,1.8));renderer.outputColorSpace=THREE.SRGBColorSpace;
const scene=new THREE.Scene();scene.add(group);scene.add(new THREE.HemisphereLight(0xeaf2ff,0x777b8a,1.45));const key=new THREE.DirectionalLight(0xfff0dc,1.5);key.position.set(-3,5,4);scene.add(key);const rim=new THREE.DirectionalLight(0xa6badc,.8);rim.position.set(3,3,-4);scene.add(rim);
const shade=document.createElement('canvas');shade.width=128;shade.height=128;const sc=shade.getContext('2d'),grad=sc.createRadialGradient(64,64,0,64,64,64);grad.addColorStop(0,'rgba(0,0,0,.35)');grad.addColorStop(1,'rgba(0,0,0,0)');sc.fillStyle=grad;sc.fillRect(0,0,128,128);const shadow=new THREE.Mesh(new THREE.PlaneGeometry(2.4,2.4),new THREE.MeshBasicMaterial({map:new THREE.CanvasTexture(shade),transparent:true,depthWrite:false}));shadow.rotation.x=-Math.PI/2;shadow.position.y=-.025;scene.add(shadow);
const camera=new THREE.OrthographicCamera(-1.6,1.6,1.6,-1.6,.01,100);
const controls=new OrbitControls(camera,canvas);controls.enableDamping=true;controls.enablePan=false;controls.minZoom=.55;controls.maxZoom=3.4;controls.minPolarAngle=.2;controls.maxPolarAngle=Math.PI*.83;controls.autoRotateSpeed=.7;
const target=new THREE.Vector3(0,1.14,0),views={three:[24,6],front:[0,0],side:[90,0],back:[180,0]};
let current='three';
function view(n,reset=false){current=n;const [a,e]=views[n].map(x=>x*Math.PI/180);camera.position.copy(target).add(new THREE.Vector3(Math.sin(a)*Math.cos(e),Math.sin(e),Math.cos(a)*Math.cos(e)).multiplyScalar(6));controls.target.copy(target);if(reset){camera.zoom=1;camera.updateProjectionMatrix()}controls.update();document.querySelectorAll('[data-view]').forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.view===n)));}
function size(){const w=stage.clientWidth,h=stage.clientHeight,aspect=w/h;const half=Math.max(1.31,1.0/aspect);camera.left=-half*aspect;camera.right=half*aspect;camera.top=half;camera.bottom=-half;camera.updateProjectionMatrix();renderer.setSize(w,h,false);}
new ResizeObserver(size).observe(stage);size();view('three',true);
document.querySelectorAll('[data-view]').forEach(b=>b.onclick=()=>{controls.autoRotate=false;document.querySelector('#rotate').setAttribute('aria-pressed','false');view(b.dataset.view,true);});
document.querySelector('#rotate').onclick=e=>{controls.autoRotate=!controls.autoRotate;e.target.setAttribute('aria-pressed',String(controls.autoRotate));};
document.querySelector('#reset').onclick=()=>{controls.autoRotate=false;document.querySelector('#rotate').setAttribute('aria-pressed','false');view('three',true)};
document.querySelector('#save').onclick=()=>{renderer.render(scene,camera);const a=document.createElement('a');a.href=canvas.toDataURL('image/png');a.download='werewolf-v2.png';a.click()};
// Independent facial atlas patches, jaw, brows, ear, neck, tail and breathing animation.
const state={expression:'idle',lookX:0,lookY:0,follow:true,manualBlink:0,talking:false,animate:true};
const baseBrow={};for(const s of [-1,1])baseBrow[s]=namedMeshes['brow '+s].quaternion.clone();
let eyeSignature='',blinkValue=0,jawValue=0,lastT=0,elapsed=0;
const pose={idle:{mouth:0,brow:0,squint:0},happy:{mouth:7,brow:5,squint:.27},angry:{mouth:8,brow:-13,squint:.24},surprise:{mouth:23,brow:12,squint:0},sleep:{mouth:1,brow:0,squint:1}};
function drawEyes(gazeX,gazeY,close,expression){
 const key=[Math.round(gazeX*3),Math.round(gazeY*3),Math.round(close*6),expression].join(':');if(key===eyeSignature)return;
 eyeSignature=key;
 for(const q of eyePatches){
   const {x,y,w,h,side}=q,px=Math.min(w-2,Math.max(1,Math.round((w-1)/2+gazeX*Math.max(1,w*.22))));
   const py=Math.min(h-1,Math.max(1,Math.round((h-1)/2+gazeY*Math.max(1,h*.17))));
   const fill=(xx,yy,ww,hh,color)=>{if(ww>0&&hh>0){ctx.fillStyle=color;ctx.fillRect(x+xx,y+yy,ww,hh);}};
   fill(0,0,w,h,'#484a59');
   const edge=(side<0?0:w-1),inner=(side<0?w-1:0);
   if(close>=.87){
      fill(0,Math.round(h*.56),w,1,'#23202f');
      fill(1,Math.round(h*.56)+1,Math.max(1,w-2),1,'#9aa5aa');continue;
   }
   // Actual sculpted eye opening: dark upper lashes, warm iris, pupil and two distinct catchlights.
   const y0=Math.max(1,Math.floor(h*.20)),y1=h-2;
   fill(1,y0,w-2,Math.max(1,y1-y0+1),'#342b37');
   fill(1,y0+1,w-2,Math.max(1,y1-y0-1),'#d8c5b4');
   const iw=Math.max(3,Math.min(w-2,Math.round(w*.58))),ix=Math.max(1,Math.min(w-1-iw,px-Math.floor(iw/2)));
   fill(ix,y0+1,iw,Math.max(1,y1-y0-1),'#704237');
   fill(ix,Math.max(y0+2,py),iw,Math.max(1,y1-Math.max(y0+2,py)),'#c78d45');
   fill(ix+1,Math.max(y0+2,y1-2),Math.max(1,iw-2),1,'#e9bb63');
   fill(Math.max(1,Math.min(w-2,px)),y0+1,1,Math.max(1,y1-y0-1),'#241d2b');
   fill(Math.max(1,px-1),y0+1,1,1,'#fff0cb');
   if(h>=6)fill(Math.min(w-2,px+1),y1-1,1,1,'#ffe19b');
   fill(edge,y0,1,2,'#201f2e');fill(inner,y0+1,1,1,'#3d3540');
   fill(1,y1,w-2,1,'#574a51');
   const lid=Math.round(close*(h-1));if(lid>0){fill(0,0,w,lid,'#56606c');fill(1,lid-1,w-2,1,'#292633');}
   if(expression==='angry'&&h>=5)fill(side<0?w-3:0,y0+1,3,1,'#292633');
 }
 texture.needsUpdate=true;
}
function setExpression(n){if(!pose[n])return;state.expression=n;document.querySelectorAll('[data-expr]').forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.expr===n)));}
function blink(){state.manualBlink=elapsed+.28;}
function track(e){if(!state.follow)return;const r=canvas.getBoundingClientRect();state.lookX=THREE.MathUtils.clamp((e.clientX-r.left-r.width/2)/(r.width*.4),-1,1);state.lookY=THREE.MathUtils.clamp((e.clientY-r.top-r.height*.28)/(r.height*.4),-1,1);}
canvas.addEventListener('pointermove',track);canvas.addEventListener('pointerleave',()=>{state.lookX=0;state.lookY=0;});
document.querySelectorAll('[data-expr]').forEach(b=>b.onclick=()=>setExpression(b.dataset.expr));
document.querySelector('#blink').onclick=blink;
document.querySelector('#talk').onclick=e=>{state.talking=!state.talking;e.target.setAttribute('aria-pressed',String(state.talking));};
document.querySelector('#follow').onclick=e=>{state.follow=!state.follow;if(!state.follow)state.lookX=state.lookY=0;e.target.setAttribute('aria-pressed',String(state.follow));};
document.querySelector('#motion').onclick=e=>{state.animate=!state.animate;e.target.setAttribute('aria-pressed',String(state.animate));};
function tick(t){
 const dt=lastT?Math.min(.05,(t-lastT)/1000):.016;lastT=t;elapsed+=dt;const p=pose[state.expression],f=state.animate?elapsed:0;
 const cycle=elapsed%4.65,auto=cycle>4.37?Math.sin((cycle-4.37)/.28*Math.PI):0;
 const manual=state.manualBlink>elapsed?Math.sin((state.manualBlink-elapsed)/.28*Math.PI):0;
 blinkValue=Math.max(p.squint,state.animate?auto:0,manual);
 let gx=state.lookX,gy=state.lookY;
 if(state.animate&&Math.abs(gx)+Math.abs(gy)<.01){gx=.42*Math.sin(f*.91);gy=.13*Math.sin(f*.57);}
 drawEyes(gx,gy,blinkValue,state.expression);
 const targetJaw=p.mouth+(state.talking?Math.abs(Math.sin(elapsed*10.8))*(9+4*Math.sin(elapsed*3.7)):0);
 jawValue=THREE.MathUtils.lerp(jawValue,targetJaw,Math.min(1,dt*17));joints.jaw.rotation.x=jawValue*Math.PI/180;
 for(const s of [-1,1]){
   const brow=namedMeshes['brow '+s];brow.quaternion.copy(baseBrow[s]);brow.rotateZ(s*p.brow*Math.PI/180);
   joints['ear_'+s].rotation.z=state.animate?Math.sin(f*1.5+s)*.038+(state.expression==='angry'?s*.09:0):0;
   joints['arm_'+s].rotation.z=state.animate?s*Math.sin(f*1.7)*.009:0;
 }
 joints.body.scale.set(1,1,1); // Avoid nonuniform scaling of rotated child limbs.
 joints.body.rotation.x=state.animate?.003*Math.sin(f*2.1):0;
 joints.head.rotation.y=state.animate?gx*.025+.028*Math.sin(f*.8):0;
 joints.head.rotation.x=state.animate?gy*.015:0;
 for(let i=0;i<4;i++)joints['tail_'+i].rotation.y=state.animate?Math.sin(f*2.2-i*.65)*(.06+i*.018):0;
 joints.scarf.rotation.x=state.animate?.025*Math.sin(f*1.8):0;
 controls.update();renderer.render(scene,camera);
}
renderer.setAnimationLoop(tick);
document.querySelector('#status').textContent='V6 · 实体表面裁剪 / 独立骨骼';
let raw=false;
document.querySelector('#raw').onclick=e=>{raw=!raw;e.target.setAttribute('aria-pressed',String(raw));for(const mesh of Object.values(namedMeshes))mesh.material=raw?rawMaterial:material;};
document.querySelector('#atlas-save').onclick=()=>{const a=document.createElement('a');a.href=atlas.toDataURL('image/png');a.download='werewolf-v5-atlas.png';a.click()};
document.querySelector('#closeup').onclick=()=>{view('three',true);controls.target.set(0,1.91,.10);camera.position.set(2.3,2.05,5.7);camera.zoom=2.6;camera.updateProjectionMatrix();controls.update();};
const select=document.querySelector('#part-select'), sliders=[...document.querySelectorAll('[data-axis]')];
const defaultRot=new Map(parts.map(p=>[p.name,[...p.rot]]));
for(const p of parts){const o=document.createElement('option');o.value=p.name;o.textContent=p.name;select.append(o);}
let helper=null,selected=null;
function pickPart(name){selected=namedMeshes[name];if(!selected)return;select.value=name;sliders.forEach((s,i)=>{s.value=selected.userData.part.rot[i];s.nextElementSibling.value=s.value+'°';});if(helper){helper.removeFromParent();helper.geometry.dispose();helper.material.dispose();}helper=new THREE.BoxHelper(selected,0xe8c694);scene.add(helper);}
function setPartRotation(i,value){if(!selected)return;const p=selected.userData.part;p.rot[i]=Number(value);selected.quaternion.copy(rotationFor(p.rot));rebuildBone(selected.parent);if(p.name.startsWith('brow '))baseBrow[p.name.endsWith('-1')?-1:1]=selected.quaternion.clone();if(helper)helper.update();}
select.onchange=()=>pickPart(select.value);
sliders.forEach((s,i)=>s.oninput=()=>{s.nextElementSibling.value=s.value+'°';setPartRotation(i,s.value)});
document.querySelector('#part-reset').onclick=()=>{if(selected){const r=defaultRot.get(selected.name);r.forEach((v,i)=>setPartRotation(i,v));pickPart(selected.name);}};
document.querySelector('#part-hide').onclick=()=>{if(helper){helper.removeFromParent();helper.geometry.dispose();helper.material.dispose();helper=null;}selected=null;select.value='';};
const ray=new THREE.Raycaster();let down=null;
canvas.addEventListener('pointerdown',e=>{down=[e.clientX,e.clientY];});
canvas.addEventListener('pointerup',e=>{if(!document.querySelector('#editor').open||!down||Math.hypot(e.clientX-down[0],e.clientY-down[1])>5)return;const r=canvas.getBoundingClientRect();ray.setFromCamera(new THREE.Vector2(2*(e.clientX-r.left)/r.width-1,1-2*(e.clientY-r.top)/r.height),camera);const hit=ray.intersectObject(group,true).find(x=>x.object.userData.part);if(hit)pickPart(hit.object.name);});
renderer.setAnimationLoop(t=>{tick(t);if(helper){helper.update();renderer.render(scene,camera);}});
window.partEditor={pickPart,setPartRotation,namedMeshes};

document.querySelector('#count').textContent=parts.length+' 方块';
window.werewolfQA={clipStats,parts:parts.length,joints:Object.keys(joints).length,view,renderer,scene,camera,controls,state,setExpression,blink,drawEyes,tick,eyes:eyePatches,atlas,get blinkValue(){return blinkValue},get jawValue(){return jawValue},get signature(){return eyeSignature},rig:joints};

}

function initWarden() {
 const $=s=>document.querySelector(s), canvas=$('#canvas'), stage=$('#stage');
 document.title='坚守者娘 · MC Studio'; $('h1').innerHTML='坚守者娘 <span style="color:#6cdbdf;font-size:14px">V2</span>';
 $('header p').textContent='独立重建 · 深暗古城守护者 · YSM 风格真实三维体块';
 canvas.setAttribute('aria-label','可交互坚守者娘三维模型');
 const renderer=new THREE.WebGLRenderer({canvas,antialias:true,preserveDrawingBuffer:true,alpha:true});
 renderer.setPixelRatio(Math.min(devicePixelRatio,2));renderer.setClearColor(0x101921,1);renderer.outputColorSpace=THREE.SRGBColorSpace;
 renderer.toneMapping=THREE.ACESFilmicToneMapping;renderer.toneMappingExposure=1.03;
 const scene=new THREE.Scene(), camera=new THREE.OrthographicCamera(-2,2,2,-2,.01,100);
 const controls=new OrbitControls(camera,canvas);controls.enableDamping=true;controls.enablePan=true;controls.minZoom=.65;controls.maxZoom=5;
 const root=new THREE.Group();scene.add(root);
 const light=new THREE.HemisphereLight(0xe6f3ff,0x5c5556,1.25);scene.add(light);
 const key=new THREE.DirectionalLight(0xffefd8,1.85);key.position.set(4,7,5);scene.add(key);
 const rim=new THREE.DirectionalLight(0x8cd1e7,.8);rim.position.set(-4,4,-4);scene.add(rim);
 const P={
 hair:['#10282e','#173b43','#24505a','#32636b','#51828a'],
 hairLight:['#1c3e47','#27535d','#39717b','#4e8d96','#72a5aa'],
 dark:['#191b20','#22272e','#30353b','#42484c','#51595b'],
 navy:['#202a2e','#2a383e','#37474e','#526269','#6a7a7e'],
 cream:['#99804b','#b49a5b','#d2b66f','#e6ce88','#f0dda0'],
 wrap:['#a78b56','#c2a668','#dfc48a','#efdaa7','#f8e6bd'],
 skin:['#b78f72','#d3ae89','#e6c9a4','#f3dfbd','#f8e8cf'],
 stone:['#8c753f','#a78c4a','#c3a661','#dfc481','#edd598'],
 sculk:['#1a3438','#26484d','#365a60','#49757a','#659196'],
 glow:['#318fa7','#4fbdd5','#74d4e5','#a1e8f0','#c9f7f5'],
 leather:['#22282a','#303639','#414748','#575f5e','#737773'],
 black:['#161c21','#22282b','#2c3235','#3d4547','#545b5c']
 };
  const mats={},rawMats={},textures={};let meshCount=0;
 function pixelTexture(name) {
 const c=document.createElement('canvas');c.width=c.height=32;const ctx=c.getContext('2d'),r=P[name];
 const rect=(k,x,y,w,h)=>{ctx.fillStyle=r[k];ctx.fillRect(x,y,w,h);};
 rect(2,0,0,32,32);
 // Designed material-specific pixel clusters, no uniform repeated stripes.
 if(name==='hair'||name==='hairLight'){
 rect(1,0,0,5,32);rect(1,5,21,4,11);rect(3,9,0,5,16);rect(3,14,0,3,10);rect(4,10,4,2,7);rect(1,24,15,8,17);rect(3,20,2,6,5);rect(0,0,28,8,4);
 }else if(name==='cream'||name==='wrap'){
 rect(1,0,0,5,32);rect(3,8,0,11,24);rect(3,19,4,3,17);rect(4,10,0,5,5);rect(1,26,12,6,20);rect(0,29,24,3,8);rect(1,5,27,21,5);
 }else if(name==='stone'||name==='sculk'){
 rect(1,0,22,12,10);rect(1,10,27,7,5);rect(3,3,2,10,7);rect(3,13,5,5,4);rect(4,5,3,5,3);rect(0,25,20,7,12);rect(1,21,11,11,5);rect(3,19,0,13,5);rect(0,12,25,5,3);
 }else if(name==='skin'){
 rect(3,0,0,32,32);rect(2,0,25,32,7);rect(2,0,0,3,32);rect(4,7,1,19,9);
 }else if(name==='glow'){
 rect(2,0,0,32,32);rect(3,0,0,32,3);rect(1,0,29,32,3);
 }else{
 rect(1,0,0,4,32);rect(1,25,19,7,13);rect(3,6,1,16,6);rect(3,6,7,5,12);rect(1,8,28,20,4);
 }
 const t=new THREE.CanvasTexture(c);t.magFilter=t.minFilter=THREE.NearestFilter;t.generateMipmaps=false;t.colorSpace=THREE.SRGBColorSpace;textures[name]=c;return t;
 }
  for(const name of Object.keys(P)){const map=pixelTexture(name);mats[name]=new THREE.MeshStandardMaterial({map,roughness:.93,metalness:0, ...(name==='glow'?{emissive:0x3194a9,emissiveIntensity:.35}: {})});rawMats[name]=new THREE.MeshBasicMaterial({map});}
 const pieces=[],joints={};
 function joint(name,parent,x=0,y=0,z=0){const g=new THREE.Group();g.name=name;g.position.set(x,y,z);parent.add(g);joints[name]=g;return g;}
 function mesh(name,parent,geometry,material,x,y,z,rx=0,ry=0,rz=0){const m=new THREE.Mesh(geometry,mats[material]);m.name=name;m.position.set(x,y,z);m.rotation.set(rx,ry,rz);m.userData={material,baseRotation:m.rotation.toArray().slice(0,3)};parent.add(m);pieces.push(m);meshCount++;return m;}
 const box=(name,g,x,y,z,w,h,d,mat,rx=0,ry=0,rz=0)=>mesh(name,g,new THREE.BoxGeometry(w,h,d),mat,x,y,z,rx,ry,rz);
 const body=joint('torso',root,0,1.85,0), head=joint('head',body,0,.73,0), skirt=joint('skirt',root,0,1.44,0);
 // An independently posed torso and layered chest/waist costume.
 box('bodice',body,0,-.04,0,.52,.63,.32,'dark');
 box('high collar',body,0,.34,.015,.29,.16,.29,'black');
 box('chest bib',body,0,.19,.18,.36,.25,.065,'black',.07,0,0);
 for(const q of [-1,1])box('collar lapel '+q,body,q*.205,.24,.195,.085,.30,.065,'wrap',0,0,q*.18);
 box('neck',body,0,.43,0,.23,.18,.23,'skin');
 box('waist belt',body,0,-.34,0,.57,.13,.36,'black');
 box('belt clasp',body,0,-.33,.2,.12,.12,.045,'glow');
 for(const s of [-1,1]) {
  box('bodice side '+s,body,s*.23,-.06,.02,.12,.57,.32,'navy',0,0,s*.12);
  for(let i=0;i<3;i++)box('rib '+s+' '+i,body,s*(.13+i*.022),-.23+i*.095,.18,.16,.052,.055,i===1?'glow':'wrap',0,0,s*(.28+i*.09));
 }
 box('heart crest',body,0,-.035,.192,.10,.13,.065,'glow');
 // Sculpted bob: broad stepped outline, layered slanted bangs; the source has concealed eyes.
 head.scale.set(1.22,1.16,1.17);
 box('face',head,0,-.035,0,.57,.52,.47,'skin');
 box('chin',head,0,-.275,.014,.46,.08,.42,'skin');
 box('crown inner',head,0,.23,-.035,.62,.27,.60,'hair');
 box('crown top',head,0,.363,-.035,.43,.075,.43,'hairLight');
 box('crown upper rim',head,0,.317,.002,.58,.052,.54,'hair');
 box('nape',head,0,-.06,-.265,.62,.58,.14,'hair');
 const eyes=[],lids=[];
 for(const q of [-1,1]){
  const eye=joint('eye '+q,head,q*.136,-.085,.254);eyes.push(eye);
  box('concealed eye '+q,eye,0,0,0,.11,.031,.018,'glow');
  box('eye dark rim '+q,eye,0,.019,-.001,.12,.014,.019,'black');
  const lid=box('eyelid '+q,head,q*.136,-.085,.271,.12,.036,.014,'hair');lid.visible=false;lids.push(lid);
  box('temple '+q,head,q*.306,.111,-.025,.16,.40,.53,'hair',0,q*.045,q*.12);
  box('flared side bob '+q,head,q*.35,-.073,-.02,.20,.33,.51,'hair',0,q*.065,q*.32);
  box('side bob terminal '+q,head,q*.405,-.207,-.012,.18,.16,.44,'hair',0,q*.06,q*.52);
  box('face framing strand '+q,head,q*.272,-.125,.22,.12,.34,.14,'hair',0,0,q*.31);
  box('nape outer '+q,head,q*.237,-.145,-.26,.20,.38,.18,'hairLight',0,q*.12,q*.20);
  box('nape tip '+q,head,q*.15,-.29,-.24,.18,.15,.13,'hair',0,0,q*.13);
  for(let i=0;i<3;i++)box('crown trim '+q+' '+i,head,q*(.22+i*.045),.30-i*.045,.03,.025,.035,.47-i*.07,'hairLight',0,0,q*.18);
 }
 const bangs=[
 [-.25,.103,.247,.16,.36,.135,-.38],
 [-.127,.135,.273,.174,.39,.14,-.20],
 [.010,.148,.29,.158,.40,.14,-.08],
 [.139,.144,.277,.16,.40,.14,.11],
 [.255,.121,.245,.15,.35,.14,.29]
 ];
 bangs.forEach((a,i)=>{box('fringe sculpt '+i,head,...a.slice(0,6),i===3?'hairLight':'hair',0,0,a[6]);});
 box('fringe central cyan mark',head,-.075,.071,.374,.033,.145,.012,'glow',0,0,-.25);
 box('cyan side sweep upper',head,.282,.08,.34,.061,.195,.035,'glow',0,0,.46);
 box('cyan side sweep lower',head,.35,-.05,.32,.061,.136,.038,'glow',0,0,.91);
 box('small mouth',head,0,-.216,.247,.043,.011,.012,'skin');
 const tendrils=[];
 const cross=[[0,2],[1,2],[2,2],[3,2],[4,2],[2,0],[2,1],[2,3],[2,4],[1,1],[3,1],[1,3],[3,3]].filter(([x,y])=>!(x===2&&y===2));
 for(const q of [-1,1]){
  const horn=joint('sensor '+q,head,q*.26,.29,-.05);tendrils.push(horn);
  box('sensor base '+q,horn,q*.051,.065,0,.095,.23,.12,'hair',0,0,-q*.55);
  const end=joint('sensor crown '+q,horn,q*.14,.205,0);end.rotation.z=-q*.29;
  // Cross-shaped pixel crown with an open square center and discrete projections.
  for(const [x,y] of cross)box('sensor crown pixel '+q+' '+x+' '+y,end,(x-2)*.059,(y-2)*.059,0,.060,.060,.082,'glow');
  box('sensor link '+q,horn,q*.105,.141,0,.067,.12,.085,'glow',0,0,-q*.55);
 }
  // Pleated skirt is tapered solid mesh: each panel has outside, inside and end caps.
 function panel(name,g,a,half,top,bottom,rt,rb,mat,depth=.035){
  const v=[];for(const [y,r] of [[top,rt],[bottom,rb]])for(const rad of [r,r-depth])for(const t of [a-half,a+half])v.push(Math.sin(t)*rad,y,Math.cos(t)*rad);
  const ix=[0,4,5,0,5,1,2,3,7,2,7,6,0,1,3,0,3,2,4,6,7,4,7,5,0,2,6,0,6,4,1,5,7,1,7,3];
  const geo=new THREE.BufferGeometry();geo.setAttribute('position',new THREE.Float32BufferAttribute(v,3));geo.setAttribute('uv',new THREE.Float32BufferAttribute([0,1,1,1,0,1,1,1,0,0,1,0,0,0,1,0],2));geo.setIndex(ix);geo.computeVertexNormals();return mesh(name,g,geo,mat,0,0,0);
 }
 for(let i=0;i<36;i++){
  const a=i*Math.PI*2/36, h=Math.PI/36+.002;
  panel('inner pleat '+i,skirt,a,h,0,-1.23,.30,.77,'cream',.05);
  panel('fold ridge '+i,skirt,a-h*.7,h*.22,-.02,-1.22,.312,.793,'wrap',.012);
  const front=Math.abs(Math.atan2(Math.sin(a),Math.cos(a)));
  if(front>.48){const hem=-.78-(Math.cos(a)<-.25?.11:0);panel('outer skirt '+i,skirt,a,h,.025,hem,.34,.58,'dark',.035);panel('outer fold '+i,skirt,a+h*.45,h*.18,-.02,hem+.015,.352,.598,'navy',.012);}
 }
 for(const s of [-1,1]){
  const leg=joint('boot '+s,root,s*.16,.28,0);
  box('boot shaft '+s,leg,0,.01,0,.23,.42,.26,'dark');
  box('boot toe '+s,leg,0,-.19,.05,.25,.17,.37,'black');
  box('boot trim '+s,leg,0,-.1,.12,.24,.045,.25,'navy');
 }
 const arms=[];
 for(const s of [-1,1]){
  const shoulder=joint('shoulder '+s,body,s*.31,.24,0);shoulder.rotation.z=s*.17;arms.push(shoulder);
  box('upper arm '+s,shoulder,0,-.16,0,.20,.35,.22,'skin');
  box('shoulder seam '+s,shoulder,0,-.04,-.01,.23,.10,.24,'dark');
  const elbow=joint('elbow '+s,shoulder,0,-.32,0);elbow.rotation.x=-.92;elbow.rotation.z=-s*.47;
  box('forearm '+s,elbow,0,-.13,0,.21,.29,.22,'wrap');
  for(let i=0;i<4;i++)box('bandage '+s+' '+i,elbow,0,-.035-i*.06,0,.23,.035,.24,i%2?'cream':'wrap',0,0,s*.1);
  box('hand '+s,elbow,0,-.31,0,.20,.18,.20,'skin');
  box('thumb '+s,elbow,-s*.085,-.28,.07,.08,.13,.09,'skin');
 }
 // Lantern staff and cage, built in 3D on every side, not a sprite.
 const staff=joint('staff',body,.02,-.25,.46);staff.rotation.z=-.96;staff.rotation.x=.10;
 box('staff shaft',staff,0,0,0,.07,1.45,.07,'leather');
 for(const y of [-.63,.62])box('staff ferrule '+y,staff,0,y,0,.10,.13,.10,'stone');
 const lantern=joint('lantern',root,.48,1.02,.52);lantern.scale.set(1.14,1.17,1.12);
 for(let i=0;i<8;i++)box('chain '+i,lantern,.12*(1-i/7),.78-i*.084,0,.041,.087,.051,'black',0,i*Math.PI/2);
 box('lantern cap',lantern,0,.15,0,.33,.075,.33,'black');box('lantern base',lantern,0,-.23,0,.34,.085,.34,'black');
 box('lantern light core',lantern,0,-.04,0,.24,.31,.24,'glow');
 for(const x of [-.15,.15])for(const z of [-.15,.15])box('cage post '+x+' '+z,lantern,x,-.035,z,.045,.36,.045,'dark');
 for(let k=0;k<4;k++){const g=joint('cage face '+k,lantern);g.rotation.y=k*Math.PI/2;for(let i=0;i<3;i++){box('cage motif A '+k+' '+i,g,-.075+i*.075,-.11+i*.085,.145,.047,.10,.025,'black',0,0,-.65);box('cage motif B '+k+' '+i,g,.075-i*.075,-.11+i*.085,.145,.047,.10,.025,'black',0,0,.65);}}
 const lanternLight=new THREE.PointLight(0x58e9ff,.5,2,2);lantern.add(lanternLight);
 // The reference's hovering gauntlets have ochre upper plates and stepped dark lower armor.
 const guardians=[];
 for(const q of [-1,1]){
  const g=joint('floating guardian '+q,root,q*1.24,1.43,q<0?.05:-.025);g.rotation.z=q<0?-.51:.16;g.scale.set(1.07,1.15,1.07);guardians.push(g);
  box('arm dark foundation '+q,g,0,.12,0,.39,1.08,.38,'sculk');
  box('upper golden core '+q,g,0,.48,0,.50,.57,.47,'stone');
  box('upper cap '+q,g,0,.765,0,.42,.09,.41,'cream');
  for(let k=0;k<4;k++){
   const face=joint('arm armor face '+q+' '+k,g);face.rotation.y=k*Math.PI/2;
   for(let i=0;i<3;i++){
    const x=(i-1)*.16, len=[.66,.81,.60][(i+k)%3], top=.76-(i===0?.02:0);
    box('ochre shield '+q+' '+k+' '+i,face,x,top-len/2,.238,.145,len,.065,i===1?'cream':'stone');
    box('dark armor step '+q+' '+k+' '+i,face,x,top-len-.115,.224,.13,.24,.075,'sculk');
    box('armor notch '+q+' '+k+' '+i,face,x+.044,top-len+.06,.277,.053,.10,.025,'dark');
   }
   for(const [x,y] of [[-.14,.60],[.11,.39],[-.065,.12]]) {
    box('cyan star stem '+q+' '+k+' '+y,face,x,y,.283,.047,.135,.028,'glow');
    box('cyan star bar '+q+' '+k+' '+y,face,x,y,.283,.135,.047,.028,'glow');
   }
  }
  box('wrist cuff '+q,g,0,-.26,0,.47,.22,.41,'dark');
  box('palm '+q,g,0,-.415,.025,.45,.26,.40,'glow');
  const fingers=joint('digits '+q,g,0,-.48,.06);
  for(let i=0;i<4;i++){
   const x=(i-1.5)*.111,len=[.235,.265,.25,.20][i];
   box('closed digit '+q+' '+i,fingers,x,-.082,.012,.106,len,.205,'glow',-.1,0,0);
   box('knuckle '+q+' '+i,fingers,x,-.12,.13,.106,.12,.11,'glow',.2,0,0);
   box('digit dark vein '+q+' '+i,fingers,x,-.015,.124,.034,.13,.014,'sculk');
  }
  box('thumb '+q,g,-q*.24,-.39,.13,.14,.24,.20,'glow',-.12,0,-q*.42);
  function loop(name,parent,r,segments){
   for(let i=0;i<segments;i++){const a=i*Math.PI*2/segments,b=(i+1)*Math.PI*2/segments;box(name+' '+i,parent,(Math.sin(a)+Math.sin(b))*r/2,(Math.cos(a)+Math.cos(b))*r/2,0,2*r*Math.sin(Math.PI/segments)+.007,.032,.037,'glow',0,0,-(a+b)/2);}
  }
  const halo=joint('halo '+q,g,0,.94,0);halo.rotation.x=Math.PI*.47;loop('upper floating halo '+q,halo,.33,10);
  const frontRing=joint('forearm rune ring '+q,g,q*.23,.03,.32);frontRing.rotation.y=q*.26;frontRing.rotation.z=q*.2;loop('large rune ring '+q,frontRing,.27,8);loop('inner rune ring '+q,frontRing,.14,8);
 }
  const particles=[];for(let i=0;i<18;i++){const a=i*2.399;const p=box('sculk mote '+i,root,Math.cos(a)*(1.4+(i%3)*.16),.4+(i%9)*.28,Math.sin(a)*.8,.025+(i%3)*.014,.025+(i%3)*.014,.025+(i%3)*.014,'glow');particles.push([p,p.position.y,a]);}
 const ground=new THREE.Mesh(new THREE.CylinderGeometry(1.91,2.03,.095,12),new THREE.MeshStandardMaterial({color:0x1b2c34,roughness:1}));ground.position.y=-.055;scene.add(ground);
 const target=new THREE.Vector3(0,1.65,0), angles={three:[28,9],front:[0,2],side:[90,3],back:[180,3]};
 function view(n,close=false){const [a,e]=angles[n].map(v=>v*Math.PI/180);controls.target.copy(close?new THREE.Vector3(0,2.63,0):target);camera.position.copy(controls.target).add(new THREE.Vector3(Math.sin(a)*Math.cos(e),Math.sin(e),Math.cos(a)*Math.cos(e)).multiplyScalar(8));camera.zoom=close?2.4:1;camera.updateProjectionMatrix();controls.update();document.querySelectorAll('[data-view]').forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.view===n)));}
 function resize(){const w=stage.clientWidth,h=stage.clientHeight,aspect=w/h,half=Math.max(1.83,1.96/aspect);camera.left=-half*aspect;camera.right=half*aspect;camera.top=half;camera.bottom=-half;camera.updateProjectionMatrix();renderer.setSize(w,h,false);}
 new ResizeObserver(resize).observe(stage);resize();view('three');
 let moving=true,raw=false,expression='idle',blinkUntil=0,talk=false,follow=true,gaze=0,selected=null,helper=null,elapsed=0;
 function toggle(id,state){$(id).setAttribute('aria-pressed',String(state));}
 document.querySelectorAll('[data-view]').forEach(b=>b.onclick=()=>view(b.dataset.view));
 $('#rotate').onclick=()=>{controls.autoRotate=!controls.autoRotate;toggle('#rotate',controls.autoRotate);};controls.autoRotateSpeed=.65;
 $('#reset').onclick=()=>view('three');$('#closeup').onclick=()=>view('front',true);
 $('#motion').onclick=()=>{moving=!moving;toggle('#motion',moving);};
 $('#raw').onclick=()=>{raw=!raw;toggle('#raw',raw);for(const p of pieces)p.material=(raw?rawMats:mats)[p.userData.material];};
 $('#save').onclick=()=>{renderer.render(scene,camera);const a=document.createElement('a');a.href=canvas.toDataURL();a.download='warden-v2.png';a.click();};
 $('#atlas-save').onclick=()=>{const c=document.createElement('canvas');c.width=128;c.height=96;const ctx=c.getContext('2d');Object.values(textures).forEach((t,i)=>ctx.drawImage(t,i%4*32,Math.floor(i/4)*32));const a=document.createElement('a');a.href=c.toDataURL();a.download='warden-palette.png';a.click();};
 const actions=$('#editor').previousElementSibling;const extra=document.createElement('button');extra.textContent='巨手显隐';extra.setAttribute('aria-pressed','true');extra.onclick=()=>{guardians.forEach(g=>g.visible=!g.visible);extra.setAttribute('aria-pressed',String(guardians[0].visible));};actions.append(extra);
 document.querySelectorAll('[data-expr]').forEach(b=>b.onclick=()=>{expression=b.dataset.expr;document.querySelectorAll('[data-expr]').forEach(x=>x.setAttribute('aria-pressed',String(x===b)));});
 $('#blink').onclick=()=>blinkUntil=elapsed+.3;$('#talk').onclick=()=>{talk=!talk;toggle('#talk',talk);};$('#follow').onclick=()=>{follow=!follow;toggle('#follow',follow);};
 canvas.addEventListener('pointermove',e=>{const r=canvas.getBoundingClientRect();gaze=THREE.MathUtils.clamp((e.clientX-r.left-r.width/2)/r.width,-.5,.5);});
 const select=$('#part-select'),sliders=[...document.querySelectorAll('[data-axis]')];
 for(let i=0;i<pieces.length;i++){const o=document.createElement('option');o.value=String(i);o.textContent=pieces[i].name;select.append(o);}
 function choose(i){selected=pieces[i];if(!selected)return;select.value=String(i);if(helper){helper.removeFromParent();helper.geometry.dispose();helper.material.dispose();}helper=new THREE.BoxHelper(selected,0x7de6ef);scene.add(helper);sliders.forEach((s,j)=>{s.value=selected.rotation.toArray()[j]*180/Math.PI;s.nextElementSibling.value=Math.round(s.value)+'°';});}
 select.onchange=()=>{if(select.value!=='')choose(Number(select.value));};sliders.forEach((s,i)=>s.oninput=()=>{if(!selected)return;selected.rotation[['x','y','z'][i]]=Number(s.value)*Math.PI/180;s.nextElementSibling.value=s.value+'°';});
 $('#part-reset').onclick=()=>{if(selected){selected.rotation.set(...selected.userData.baseRotation);choose(pieces.indexOf(selected));}};
 $('#part-hide').onclick=()=>{if(helper){helper.removeFromParent();helper.geometry.dispose();helper.material.dispose();helper=null;}selected=null;select.value='';};
 const ray=new THREE.Raycaster();let down=null;canvas.addEventListener('pointerdown',e=>down=[e.clientX,e.clientY]);canvas.addEventListener('pointerup',e=>{if(!$('#editor').open||!down||Math.hypot(e.clientX-down[0],e.clientY-down[1])>5)return;const r=canvas.getBoundingClientRect();ray.setFromCamera(new THREE.Vector2((e.clientX-r.left)/r.width*2-1,1-(e.clientY-r.top)/r.height*2),camera);const hit=ray.intersectObject(root,true).find(h=>pieces.includes(h.object)&&h.object.visible);if(hit)choose(pieces.indexOf(hit.object));});
 $('#count').textContent=meshCount+' 独立网格';document.querySelector('.meta').innerHTML='<span id="count">'+meshCount+' 独立网格</span><span>'+Object.keys(joints).length+' 层级节点</span><span>原创像素材质 · 青色自发光</span><span>提灯 · 百褶裙 · 悬浮巨手</span>';
 $('#status').textContent='真实三维模型 · 坚守者娘 V2';
 const mouth=pieces.find(p=>p.name==='small mouth');
 renderer.setAnimationLoop(ms=>{elapsed=ms/1000;const t=elapsed;
  if(moving){body.rotation.x=Math.sin(t*1.7)*.018;head.rotation.y=(follow?gaze*.25:0)+Math.sin(t*.9)*.035;head.rotation.z=Math.sin(t*1.3)*.025;skirt.rotation.y=Math.sin(t*1.4)*.025;tendrils.forEach((g,i)=>g.rotation.z=Math.sin(t*2+i)*.045);guardians.forEach((g,i)=>{g.position.y=1.43+Math.sin(t*1.7+i*1.8)*.09;g.rotation.z=(i?.16:-.51)+Math.sin(t*.9+i)*.065;});lantern.rotation.z=Math.sin(t*1.4)*.06;lanternLight.intensity=.5+Math.sin(t*3)*.12;particles.forEach(([p,y,a],i)=>{p.position.y=y+Math.sin(t*.8+a)*.15;p.rotation.y=t*.4+i;});}
  else {head.rotation.y=follow?gaze*.25:0;}
  const closed=expression==='sleep'||t<blinkUntil||(moving&&t%5.8>5.62);lids.forEach(l=>l.visible=closed);eyes.forEach(e=>{e.visible=!closed;e.scale.y=expression==='surprise'?1.65:expression==='angry'?.55:1;});mouth.scale.y=talk?1+Math.abs(Math.sin(t*11))*2:expression==='surprise'?3:1;
  controls.update();if(helper)helper.update();renderer.render(scene,camera);
 });
 window.wardenQA={renderer,scene,camera,controls,root,pieces,joints,guardians,view,eyes,lids,lantern,meshCount,get expression(){return expression},get elapsed(){return elapsed}};
}

function initWardenLegacy() {
 const $=s=>document.querySelector(s), canvas=$('#canvas'), stage=$('#stage');
 document.title='坚守者娘 · MC Studio'; $('h1').innerHTML='坚守者娘 <span style="color:#6cdbdf;font-size:14px">V1</span>';
 $('header p').textContent='独立重建 · 深暗古城守护者 · YSM 风格真实三维体块';
 canvas.setAttribute('aria-label','可交互坚守者娘三维模型');
 const renderer=new THREE.WebGLRenderer({canvas,antialias:true,preserveDrawingBuffer:true,alpha:true});
 renderer.setPixelRatio(Math.min(devicePixelRatio,2));renderer.setClearColor(0x101921,1);renderer.outputColorSpace=THREE.SRGBColorSpace;
 renderer.toneMapping=THREE.ACESFilmicToneMapping;renderer.toneMappingExposure=1.25;
 const scene=new THREE.Scene(), camera=new THREE.OrthographicCamera(-2,2,2,-2,.01,100);
 const controls=new OrbitControls(camera,canvas);controls.enableDamping=true;controls.enablePan=true;controls.minZoom=.65;controls.maxZoom=5;
 const root=new THREE.Group();scene.add(root);
 const light=new THREE.HemisphereLight(0xd7f7ff,0x4d4b53,2.0);scene.add(light);
 const key=new THREE.DirectionalLight(0xffe5ca,2.4);key.position.set(4,7,5);scene.add(key);
 const rim=new THREE.DirectionalLight(0x65ddea,2.2);rim.position.set(-4,4,-4);scene.add(rim);
 const P={
  hair:['#102d3e','#193c50','#255568','#30768b','#4295a5'],
  dark:['#101c2a','#1c2a3b','#26384c','#354d60','#456376'],
  navy:['#142333','#233849','#2f4558','#3b6174','#4f7b8b'],
  cream:['#a59873','#c0b18b','#d6caa0','#e8dfb7','#f5edcf'],
  wrap:['#8f947a','#aeb49a','#c6cbb2','#d9deca','#edf0d9'],
  skin:['#b58a82','#d4a99e','#e6c2b4','#f5d8c8','#f8e3d5'],
  stone:['#394744','#52615b','#68746b','#7f8c7f','#9caa95'],
  sculk:['#10282e','#173e44','#225359','#29717b','#43a3a7'],
  glow:['#39b5c7','#69e4ea','#a2f7f4','#d7fffb','#f0ffff'],
  leather:['#332d36','#4d4144','#695451','#89695d','#a3856c'],
  black:['#101b26','#162330','#203040','#2e4152','#3b5362']
 };
 const mats={},rawMats={},textures={};let meshCount=0;
 function pixelTexture(name) {
  const c=document.createElement('canvas');c.width=c.height=16;const ctx=c.getContext('2d'),r=P[name];
  ctx.fillStyle=r[2];ctx.fillRect(0,0,16,16);
  // Large authored blocks, vertical fiber/strand shading, no edge outlines.
  for(let i=0;i<4;i++){ctx.fillStyle=r[i%2?3:1];ctx.fillRect(i*4,0,2,16);ctx.fillStyle=r[i%2?2:4];ctx.fillRect(i*4+2,(i*5)%10,1,6);}
  if(name==='sculk'||name==='stone'){for(const [x,y,w,h,k] of [[1,3,4,2,0],[6,8,3,3,1],[12,4,2,4,3],[3,13,4,2,4],[10,12,4,2,1]]){ctx.fillStyle=r[k];ctx.fillRect(x,y,w,h);}}
  if(name==='skin'){ctx.fillStyle=r[2];ctx.fillRect(0,0,16,16);ctx.fillStyle=r[3];ctx.fillRect(2,1,12,12);ctx.fillStyle=r[4];ctx.fillRect(4,2,8,5);}
  if(name==='glow'){ctx.fillStyle=r[2];ctx.fillRect(0,0,16,16);ctx.fillStyle=r[3];ctx.fillRect(2,2,12,12);ctx.fillStyle=r[4];ctx.fillRect(5,4,6,8);}
  const t=new THREE.CanvasTexture(c);t.magFilter=t.minFilter=THREE.NearestFilter;t.generateMipmaps=false;t.colorSpace=THREE.SRGBColorSpace;textures[name]=c;return t;
 }
 for(const name of Object.keys(P)){const map=pixelTexture(name);mats[name]=new THREE.MeshStandardMaterial({map,roughness:.93,metalness:0, ...(name==='glow'?{emissive:0x48cbdc,emissiveIntensity:.85}: {})});rawMats[name]=new THREE.MeshBasicMaterial({map});}
 const pieces=[],joints={};
 function joint(name,parent,x=0,y=0,z=0){const g=new THREE.Group();g.name=name;g.position.set(x,y,z);parent.add(g);joints[name]=g;return g;}
 function mesh(name,parent,geometry,material,x,y,z,rx=0,ry=0,rz=0){const m=new THREE.Mesh(geometry,mats[material]);m.name=name;m.position.set(x,y,z);m.rotation.set(rx,ry,rz);m.userData={material,baseRotation:m.rotation.toArray().slice(0,3)};parent.add(m);pieces.push(m);meshCount++;return m;}
 const box=(name,g,x,y,z,w,h,d,mat,rx=0,ry=0,rz=0)=>mesh(name,g,new THREE.BoxGeometry(w,h,d),mat,x,y,z,rx,ry,rz);
 const body=joint('torso',root,0,1.85,0), head=joint('head',body,0,.73,0), skirt=joint('skirt',root,0,1.44,0);
 // An independently posed torso and layered chest/waist costume.
 box('bodice',body,0,-.04,0,.52,.63,.32,'dark');
 box('high collar',body,0,.34,.015,.28,.16,.29,'black');
 box('neck',body,0,.43,0,.23,.18,.23,'skin');
 box('waist belt',body,0,-.34,0,.57,.13,.36,'black');
 box('belt clasp',body,0,-.33,.2,.12,.12,.045,'glow');
 for(const s of [-1,1]) {
  box('bodice side '+s,body,s*.23,-.06,.02,.12,.57,.32,'navy',0,0,s*.12);
  for(let i=0;i<3;i++)box('rib '+s+' '+i,body,s*(.13+i*.022),-.23+i*.095,.18,.16,.052,.055,i===1?'glow':'wrap',0,0,s*(.28+i*.09));
 }
 box('heart crest',body,0,-.035,.192,.10,.13,.065,'glow');
 // Head: a full cuboid face, side/back locks and individual asymmetric bangs.
 box('face',head,0,0,0,.59,.57,.52,'skin');
 box('chin',head,0,-.255,.023,.49,.10,.47,'skin');
 box('hair cap',head,0,.265,-.025,.68,.20,.61,'hair');
 box('hair back',head,0,-.015,-.255,.67,.58,.19,'hair');
 box('dark eye veil',head,0,.024,.273,.50,.15,.025,'dark');
 const eyes=[],lids=[];
 for(const s of [-1,1]){
  const eye=joint('eye '+s,head,s*.14,.024,.294);eyes.push(eye);
  box('eye luminous slit '+s,eye,0,0,0,.13,.042,.026,'glow');
  box('eye outer corner '+s,eye,s*.052,.019,0,.032,.033,.028,'glow');
  const lid=box('eyelid '+s,head,s*.14,.024,.318,.14,.055,.018,'dark');lid.visible=false;lids.push(lid);
  box('cheek side lock '+s,head,s*.322,-.085,.04,.13,.48,.45,'hair',0,s*.14,s*.20);
  box('side lock highlight '+s,head,s*.382,-.07,.11,.045,.32,.19,'sculk',0,s*.14,s*.20);
  box('back layered lock '+s,head,s*.24,-.17,-.27,.24,.42,.20,'hair',0,s*.12,s*.16);
  box('hair tip '+s,head,s*.39,-.27,-.055,.14,.19,.24,'navy',0,0,s*.28);
 }
 const bang=[[-.25,.17,.291,.14,.30,.13,-.24],[-.13,.20,.317,.14,.34,.13,-.10],[0,.20,.325,.13,.32,.13,.06],[.125,.17,.314,.13,.39,.13,.17],[.25,.16,.28,.14,.34,.15,.26]];
 bang.forEach((a,i)=>{box('fringe '+i,head,...a.slice(0,6),'hair',0,0,a[6]);box('fringe glint '+i,head,a[0]+.025,a[1]+.02,a[2]+a[5]/2+.004,.035,a[4]*.65,.015,i%2?'sculk':'navy',0,0,a[6]);});
 box('small mouth',head,0,-.168,.266,.067,.018,.018,'leather');
 const tendrils=[];
 for(const s of [-1,1]){
  const horn=joint('sensor '+s,head,s*.31,.20,-.035);tendrils.push(horn);
  const cells=[[0,0],[1,0],[1,1],[2,1],[2,2],[3,2],[3,3],[4,3],[4,4],[3,4],[2,4],[3,5],[4,5],[5,4],[5,3]];
  for(const [i,j] of cells)box('sensor cell '+s+' '+i+' '+j,horn,s*(i*.075),j*.076,.0,.081,.081,.13,j>2?'glow':'sculk');
  box('sensor root '+s,horn,s*.04,-.03,0,.15,.17,.15,'navy',0,0,-s*.24);
 }
 // Pleated skirt is tapered solid mesh: each panel has outside, inside and end caps.
 function panel(name,g,a,half,top,bottom,rt,rb,mat,depth=.035){
  const v=[];for(const [y,r] of [[top,rt],[bottom,rb]])for(const rad of [r,r-depth])for(const t of [a-half,a+half])v.push(Math.sin(t)*rad,y,Math.cos(t)*rad);
  const ix=[0,4,5,0,5,1,2,3,7,2,7,6,0,1,3,0,3,2,4,6,7,4,7,5,0,2,6,0,6,4,1,5,7,1,7,3];
  const geo=new THREE.BufferGeometry();geo.setAttribute('position',new THREE.Float32BufferAttribute(v,3));geo.setAttribute('uv',new THREE.Float32BufferAttribute([0,1,1,1,0,1,1,1,0,0,1,0,0,0,1,0],2));geo.setIndex(ix);geo.computeVertexNormals();return mesh(name,g,geo,mat,0,0,0);
 }
 for(let i=0;i<28;i++){
  const a=i*Math.PI*2/28, h=Math.PI/28+.004;
  panel('inner pleat '+i,skirt,a,h,0,-1.21,.36,.79,'cream',.05);
  panel('fold ridge '+i,skirt,a-h*.7,h*.22,-.02,-1.20,.377,.813,'wrap',.018);
  const front=Math.abs(Math.atan2(Math.sin(a),Math.cos(a)));
  if(front>.40){panel('outer skirt '+i,skirt,a,h,.025,-.79,.405,.66,'dark',.035);panel('outer fold '+i,skirt,a+h*.45,h*.25,-.02,-.76,.42,.68,'navy',.018);}
 }
 for(const s of [-1,1]){
  const leg=joint('boot '+s,root,s*.16,.28,0);
  box('boot shaft '+s,leg,0,.01,0,.23,.42,.26,'dark');
  box('boot toe '+s,leg,0,-.19,.05,.25,.17,.37,'black');
  box('boot trim '+s,leg,0,-.1,.12,.24,.045,.25,'navy');
 }
 const arms=[];
 for(const s of [-1,1]){
  const shoulder=joint('shoulder '+s,body,s*.31,.24,0);shoulder.rotation.z=s*.17;arms.push(shoulder);
  box('upper arm '+s,shoulder,0,-.16,0,.20,.35,.22,'skin');
  box('shoulder seam '+s,shoulder,0,-.04,-.01,.23,.10,.24,'dark');
  const elbow=joint('elbow '+s,shoulder,0,-.32,0);elbow.rotation.x=-.92;elbow.rotation.z=-s*.47;
  box('forearm '+s,elbow,0,-.13,0,.21,.29,.22,'wrap');
  for(let i=0;i<4;i++)box('bandage '+s+' '+i,elbow,0,-.035-i*.06,0,.23,.035,.24,i%2?'cream':'wrap',0,0,s*.1);
  box('hand '+s,elbow,0,-.31,0,.20,.18,.20,'skin');
  box('thumb '+s,elbow,-s*.085,-.28,.07,.08,.13,.09,'skin');
 }
 // Lantern staff and cage, built in 3D on every side, not a sprite.
 const staff=joint('staff',body,.02,-.25,.46);staff.rotation.z=-.96;staff.rotation.x=.10;
 box('staff shaft',staff,0,0,0,.07,1.45,.07,'leather');
 for(const y of [-.63,.62])box('staff ferrule '+y,staff,0,y,0,.10,.13,.10,'stone');
 const lantern=joint('lantern',root,.67,1.04,.48);
 for(let i=0;i<10;i++)box('chain '+i,lantern,-.06*(1-i/9),.96-i*.08,0,.045,.09,.06,'stone',0,i*Math.PI/2);
 box('lantern cap',lantern,0,.15,0,.33,.075,.33,'black');box('lantern base',lantern,0,-.23,0,.34,.085,.34,'black');
 box('lantern light core',lantern,0,-.04,0,.24,.31,.24,'glow');
 for(const x of [-.15,.15])for(const z of [-.15,.15])box('cage post '+x+' '+z,lantern,x,-.035,z,.045,.36,.045,'dark');
 for(let k=0;k<4;k++){const g=joint('cage face '+k,lantern);g.rotation.y=k*Math.PI/2;for(let i=0;i<3;i++){box('cage motif A '+k+' '+i,g,-.075+i*.075,-.11+i*.085,.145,.047,.10,.025,'black',0,0,-.65);box('cage motif B '+k+' '+i,g,.075-i*.075,-.11+i*.085,.145,.047,.10,.025,'black',0,0,.65);}}
 const lanternLight=new THREE.PointLight(0x58e9ff,.5,2,2);lantern.add(lanternLight);
 // Floating Warden guardians: articulated stone forearms, four fingers, thumb and halo.
 const guardians=[];
 for(const s of [-1,1]){
  const g=joint('floating guardian '+s,root,s*1.16,1.43,-.03);g.rotation.z=-s*.10;guardians.push(g);
  box('forearm core '+s,g,0,.24,0,.47,.91,.42,'sculk');
  box('wrist '+s,g,0,-.22,0,.49,.18,.45,'sculk');
  for(let i=0;i<4;i++){
   const x=(i-1.5)*.115;
   box('stone plate '+s+' '+i,g,x,.34,.23,.10,.62,.11,'stone',0,0,(i-1.5)*.025);
   box('ivory plate '+s+' '+i,g,x,.56,.245,.105,.32,.12,'cream');
   box('plate edge '+s+' '+i,g,x,.69,.17,.10,.17,.17,'wrap');
  }
  box('palm '+s,g,0,-.39,.03,.49,.27,.42,'glow');
  const fingers=joint('digits '+s,g,0,-.47,.06);
  for(let i=0;i<4;i++){let x=(i-1.5)*.12;box('finger '+s+' '+i,fingers,x,-.14,.0,.10,.28+(i===1?.04:0),.17,'glow');box('digit stripe '+s+' '+i,fingers,x,-.08,.09,.05,.16,.025,'sculk');}
  box('thumb '+s,g,-s*.28,-.38,.07,.17,.27,.20,'glow',0,0,-s*.35);
  for(const [x,y] of [[-.14,.55],[.12,.29],[-.05,.03]]){
   box('rune vertical '+s+' '+y,g,x,y,.30,.05,.13,.03,'glow');box('rune horizontal '+s+' '+y,g,x,y,.30,.13,.05,.03,'glow');
  }
  const ring=joint('halo '+s,g,0,.89,0);for(let i=0;i<12;i++){let a=i*Math.PI/6;box('halo segment '+s+' '+i,ring,Math.sin(a)*.35,0,Math.cos(a)*.35,.185,.035,.045,'glow',0,a,0);}
  const frontRing=joint('forearm rune ring '+s,g,s*.24,.09,.31);frontRing.rotation.z=.1;for(let i=0;i<8;i++){let a=i*Math.PI/4;box('ring segment '+s+' '+i,frontRing,Math.sin(a)*.20,Math.cos(a)*.20,0,.16,.035,.035,'glow',0,0,-a);}
 }
 const particles=[];for(let i=0;i<18;i++){const a=i*2.399;const p=box('sculk mote '+i,root,Math.cos(a)*(1.4+(i%3)*.16),.4+(i%9)*.28,Math.sin(a)*.8,.025+(i%3)*.014,.025+(i%3)*.014,.025+(i%3)*.014,'glow');particles.push([p,p.position.y,a]);}
 const ground=new THREE.Mesh(new THREE.CylinderGeometry(1.91,2.03,.095,12),new THREE.MeshStandardMaterial({color:0x1b2c34,roughness:1}));ground.position.y=-.055;scene.add(ground);
 const target=new THREE.Vector3(0,1.65,0), angles={three:[28,9],front:[0,2],side:[90,3],back:[180,3]};
 function view(n,close=false){const [a,e]=angles[n].map(v=>v*Math.PI/180);controls.target.copy(close?new THREE.Vector3(0,2.63,0):target);camera.position.copy(controls.target).add(new THREE.Vector3(Math.sin(a)*Math.cos(e),Math.sin(e),Math.cos(a)*Math.cos(e)).multiplyScalar(8));camera.zoom=close?2.4:1;camera.updateProjectionMatrix();controls.update();document.querySelectorAll('[data-view]').forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.view===n)));}
 function resize(){const w=stage.clientWidth,h=stage.clientHeight,aspect=w/h,half=Math.max(1.83,1.96/aspect);camera.left=-half*aspect;camera.right=half*aspect;camera.top=half;camera.bottom=-half;camera.updateProjectionMatrix();renderer.setSize(w,h,false);}
 new ResizeObserver(resize).observe(stage);resize();view('three');
 let moving=true,raw=false,expression='idle',blinkUntil=0,talk=false,follow=true,gaze=0,selected=null,helper=null,elapsed=0;
 function toggle(id,state){$(id).setAttribute('aria-pressed',String(state));}
 document.querySelectorAll('[data-view]').forEach(b=>b.onclick=()=>view(b.dataset.view));
 $('#rotate').onclick=()=>{controls.autoRotate=!controls.autoRotate;toggle('#rotate',controls.autoRotate);};controls.autoRotateSpeed=.65;
 $('#reset').onclick=()=>view('three');$('#closeup').onclick=()=>view('front',true);
 $('#motion').onclick=()=>{moving=!moving;toggle('#motion',moving);};
 $('#raw').onclick=()=>{raw=!raw;toggle('#raw',raw);for(const p of pieces)p.material=(raw?rawMats:mats)[p.userData.material];};
 $('#save').onclick=()=>{renderer.render(scene,camera);const a=document.createElement('a');a.href=canvas.toDataURL();a.download='warden-v1.png';a.click();};
 $('#atlas-save').onclick=()=>{const c=document.createElement('canvas');c.width=64;c.height=48;const ctx=c.getContext('2d');Object.values(textures).forEach((t,i)=>ctx.drawImage(t,i%4*16,Math.floor(i/4)*16));const a=document.createElement('a');a.href=c.toDataURL();a.download='warden-palette.png';a.click();};
 const actions=$('#editor').previousElementSibling;const extra=document.createElement('button');extra.textContent='巨手显隐';extra.setAttribute('aria-pressed','true');extra.onclick=()=>{guardians.forEach(g=>g.visible=!g.visible);extra.setAttribute('aria-pressed',String(guardians[0].visible));};actions.append(extra);
 document.querySelectorAll('[data-expr]').forEach(b=>b.onclick=()=>{expression=b.dataset.expr;document.querySelectorAll('[data-expr]').forEach(x=>x.setAttribute('aria-pressed',String(x===b)));});
 $('#blink').onclick=()=>blinkUntil=elapsed+.3;$('#talk').onclick=()=>{talk=!talk;toggle('#talk',talk);};$('#follow').onclick=()=>{follow=!follow;toggle('#follow',follow);};
 canvas.addEventListener('pointermove',e=>{const r=canvas.getBoundingClientRect();gaze=THREE.MathUtils.clamp((e.clientX-r.left-r.width/2)/r.width,-.5,.5);});
 const select=$('#part-select'),sliders=[...document.querySelectorAll('[data-axis]')];
 for(let i=0;i<pieces.length;i++){const o=document.createElement('option');o.value=String(i);o.textContent=pieces[i].name;select.append(o);}
 function choose(i){selected=pieces[i];if(!selected)return;select.value=String(i);if(helper){helper.removeFromParent();helper.geometry.dispose();helper.material.dispose();}helper=new THREE.BoxHelper(selected,0x7de6ef);scene.add(helper);sliders.forEach((s,j)=>{s.value=selected.rotation.toArray()[j]*180/Math.PI;s.nextElementSibling.value=Math.round(s.value)+'°';});}
 select.onchange=()=>{if(select.value!=='')choose(Number(select.value));};sliders.forEach((s,i)=>s.oninput=()=>{if(!selected)return;selected.rotation[['x','y','z'][i]]=Number(s.value)*Math.PI/180;s.nextElementSibling.value=s.value+'°';});
 $('#part-reset').onclick=()=>{if(selected){selected.rotation.set(...selected.userData.baseRotation);choose(pieces.indexOf(selected));}};
 $('#part-hide').onclick=()=>{if(helper){helper.removeFromParent();helper.geometry.dispose();helper.material.dispose();helper=null;}selected=null;select.value='';};
 const ray=new THREE.Raycaster();let down=null;canvas.addEventListener('pointerdown',e=>down=[e.clientX,e.clientY]);canvas.addEventListener('pointerup',e=>{if(!$('#editor').open||!down||Math.hypot(e.clientX-down[0],e.clientY-down[1])>5)return;const r=canvas.getBoundingClientRect();ray.setFromCamera(new THREE.Vector2((e.clientX-r.left)/r.width*2-1,1-(e.clientY-r.top)/r.height*2),camera);const hit=ray.intersectObject(root,true).find(h=>pieces.includes(h.object)&&h.object.visible);if(hit)choose(pieces.indexOf(hit.object));});
 $('#count').textContent=meshCount+' 独立网格';document.querySelector('.meta').innerHTML='<span id="count">'+meshCount+' 独立网格</span><span>'+Object.keys(joints).length+' 层级节点</span><span>原创像素材质 · 青色自发光</span><span>提灯 · 百褶裙 · 悬浮巨手</span>';
 $('#status').textContent='真实三维模型 · 坚守者娘 V1';
 const mouth=pieces.find(p=>p.name==='small mouth');
 renderer.setAnimationLoop(ms=>{elapsed=ms/1000;const t=elapsed;
  if(moving){body.rotation.x=Math.sin(t*1.7)*.018;head.rotation.y=(follow?gaze*.25:0)+Math.sin(t*.9)*.035;head.rotation.z=Math.sin(t*1.3)*.025;skirt.rotation.y=Math.sin(t*1.4)*.025;tendrils.forEach((g,i)=>g.rotation.z=Math.sin(t*2+i)*.045);guardians.forEach((g,i)=>{g.position.y=1.43+Math.sin(t*1.7+i*1.8)*.09;g.rotation.z=(i?-.10:.10)+Math.sin(t*.9+i)*.08;});lantern.rotation.z=Math.sin(t*1.4)*.06;lanternLight.intensity=.5+Math.sin(t*3)*.12;particles.forEach(([p,y,a],i)=>{p.position.y=y+Math.sin(t*.8+a)*.15;p.rotation.y=t*.4+i;});}
  else {head.rotation.y=follow?gaze*.25:0;}
  const closed=expression==='sleep'||t<blinkUntil||(moving&&t%5.8>5.62);lids.forEach(l=>l.visible=closed);eyes.forEach(e=>{e.visible=!closed;e.scale.y=expression==='surprise'?1.65:expression==='angry'?.55:1;});mouth.scale.y=talk?1+Math.abs(Math.sin(t*11))*2:expression==='surprise'?3:1;
  controls.update();if(helper)helper.update();renderer.render(scene,camera);
 });
 window.wardenQA={renderer,scene,camera,controls,root,pieces,joints,guardians,view,eyes,lids,lantern,meshCount,get expression(){return expression},get elapsed(){return elapsed}};
}
