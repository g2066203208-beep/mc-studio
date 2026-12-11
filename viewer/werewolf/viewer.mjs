import * as THREE from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
import {parts,bones,palette} from './model.mjs?v=6';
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
