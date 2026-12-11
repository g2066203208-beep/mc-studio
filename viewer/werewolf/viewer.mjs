import * as THREE from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
import {parts,bones,palette} from './model.mjs';
const S=512,atlas=document.createElement('canvas');atlas.width=atlas.height=S;
const ctx=atlas.getContext('2d',{alpha:false});ctx.fillStyle='#181e26';ctx.fillRect(0,0,S,S);
const F=Math.floor, R=Math.round;
function patch(w,h,mat,face,detail){
 const a=document.createElement('canvas');a.width=w;a.height=h;const c=a.getContext('2d',{alpha:false});const p=palette[mat];
 const rect=(x,y,x2,y2,col)=>{if(x2<x||y2<y)return;c.fillStyle=col;c.fillRect(x,y,x2-x+1,y2-y+1);};
 const line=(x,y,x2,y2,col)=>{let dx=Math.abs(x2-x),sx=x<x2?1:-1,dy=-Math.abs(y2-y),sy=y<y2?1:-1,e=dx+dy;for(;;){rect(x,y,x,y,col);if(x===x2&&y===y2)break;let k=2*e;if(k>=dy){e+=dy;x+=sx}if(k<=dx){e+=dx;y+=sy}}};
 const poly=(pts,col)=>{for(let y=0;y<h;y++)for(let x=0;x<w;x++){let inside=false;for(let i=0,j=pts.length-1;i<pts.length;j=i++){let [xi,yi]=pts[i],[xj,yj]=pts[j];if((yi>y+.5)!==(yj>y+.5)&&x+.5<(xj-xi)*(y+.5-yi)/(yj-yi)+xi)inside=!inside;}if(inside)rect(x,y,x,y,col);}for(let i=0;i<pts.length;i++)line(...pts[i],...pts[(i+1)%pts.length],col);};
 rect(0,0,w-1,h-1,p[2]);
 if(h>=3){rect(0,0,w-1,Math.max(0,F(h/5)-1),p[3]);rect(0,h-Math.max(1,F(h/5)),w-1,h-1,p[1]);}
 if(w>=5&&h>=5&&['fur','mane','silver','dark','cream','muzzle'].includes(mat)){
  if(detail==='hair'){for(let x=1;x<w-1;x+=4){line(x,0,x,Math.max(1,F(h*2/3)),p[3]);line(x+1,F(h/3),x+1,h-1,p[1]);}if(w>7)rect(F(w/4),1,F(w/2),2,p[4]);}
  else{poly([[0,0],[F(w/3),0],[F(w/3),Math.max(1,F(h/4))],[Math.max(0,F(w/3)-1),F(h/4)],[Math.max(0,F(w/3)-1),F(h/2)],[0,F(h/2)]],p[3]);poly([[w-1,h-1],[F(w*2/3),h-1],[F(w*2/3),F(h*2/3)],[Math.min(w-1,F(w*2/3)+1),F(h*2/3)],[Math.min(w-1,F(w*2/3)+1),F(h/2)],[w-1,F(h/2)]],p[1]);if(detail==='fur_tip')poly([[0,h-1],[F(w/2),h-1],[F(w/3),F(h/2)]],p[1]);}
 }
 if(detail.startsWith('eye')&&face===2){rect(0,0,w-1,h-1,'#252330');rect(0,1,w-1,h-1,'#d9cfc0');let i=Math.max(0,F(w/2)-1);rect(i,0,Math.min(w-1,i+2),h-1,'#b87d35');rect(Math.min(w-1,i+1),1,Math.min(w-1,i+1),h-1,'#302331');rect(i,0,i,0,'#fff1b8');if(h>2)rect(Math.min(w-1,i+2),h-1,Math.min(w-1,i+2),h-1,'#ffd66c');}
 if(detail==='face'&&face===2){poly([[0,h-1],[0,F(h/2)],[F(w/4),F(h*2/3)],[F(w/3),h-1]],palette.muzzle[2]);poly([[w-1,h-1],[w-1,F(h/2)],[F(w*3/4),F(h*2/3)],[F(w*2/3),h-1]],palette.muzzle[2]);}
 if(detail==='blaze'&&face===2&&w>3){poly([[0,0],[w-1,0],[w-1,F(h/2)],[F(w/2),h-1],[0,F(h/2)]],p[3]);line(F(w/2),0,F(w/2),F(h/2),p[4]);}
 if(['cloth','jacket','lapel','belt'].includes(detail)&&face>=2){if(w>2){line(0,0,0,h-1,p[0]);line(w-1,0,w-1,h-1,p[1]);}if(h>4)line(1,h-2,Math.max(1,w-2),h-2,p[3]);if(detail==='jacket'&&h>8&&w>3){rect(1,h-5,w-2,h-4,p[1]);rect(1,h-5,1,h-5,palette.metal[2]);}}
 if(detail==='buckle'&&face===2&&w>2&&h>2)rect(1,1,w-2,h-2,palette.leather[1]);
 if(detail==='nose'&&face===2)line(0,0,w-1,0,p[4]);
 if(detail==='fold'&&face===2&&h>2)line(0,h-1,w-1,0,p[1]);return a;
}
const faces=[[[0,3,2,1],[0,0,-1]],[[4,5,6,7],[0,0,1]],[[0,1,5,4],[0,-1,0]],[[3,7,6,2],[0,1,0]],[[0,4,7,3],[-1,0,0]],[[1,2,6,5],[1,0,0]]];
const corners=[[-1,-1,-1],[1,-1,-1],[1,1,-1],[-1,1,-1],[-1,-1,1],[1,-1,1],[1,1,1],[-1,1,1]];
const coord=([x,y,z])=>new THREE.Vector3(x/16,z/16,-y/16);
const texture=new THREE.CanvasTexture(atlas);texture.colorSpace=THREE.SRGBColorSpace;texture.magFilter=THREE.NearestFilter;texture.minFilter=THREE.NearestFilter;texture.generateMipmaps=false;
const material=new THREE.MeshLambertMaterial({map:texture});
const group=new THREE.Group(), joints={};
for(const [name,[parent,pivot]] of Object.entries(bones)){
 const node=new THREE.Group();node.name=name;node.position.copy(coord(pivot));if(parent){node.position.sub(coord(bones[parent][1]));joints[parent].add(node)}else group.add(node);joints[name]=node;
}
let cx=1,cy=1,row=0;
for(const p of parts){
 const rot=new THREE.Matrix4().makeRotationFromEuler(new THREE.Euler(...p.rot.map(v=>v*Math.PI/180),'ZYX'));
 const local=corners.map(c=>new THREE.Vector3(...c.map((v,i)=>v*p.s[i]/2)).applyMatrix4(rot));
 const pos=[],norm=[],uv=[],idx=[];
 for(let fi=0;fi<faces.length;fi++){
  const [ids,n]=faces[fi];const q=ids.map(i=>local[i]);const w=Math.max(2,R(q[0].distanceTo(q[1])*2)),h=Math.max(2,R(q[0].distanceTo(q[3])*2));
  if(cx+w+2>=S){cx=1;cy+=row+2;row=0}if(cy+h+2>=S)throw Error('atlas overflow');
  const img=patch(w,h,p.mat,fi,p.detail);ctx.drawImage(img,cx,cy);ctx.drawImage(img,0,0,1,h,cx-1,cy,1,h);ctx.drawImage(img,w-1,0,1,h,cx+w,cy,1,h);ctx.drawImage(img,0,0,w,1,cx,cy-1,w,1);ctx.drawImage(img,0,h-1,w,1,cx,cy+h,w,1);
  const start=pos.length/3;const normal=new THREE.Vector3(...n).transformDirection(rot);const n2=[normal.x,normal.z,-normal.y];
  const t=[[cx+.01,cy+h-.01],[cx+w-.01,cy+h-.01],[cx+w-.01,cy+.01],[cx+.01,cy+.01]];
  for(let j=0;j<4;j++){pos.push(q[j].x/16,q[j].z/16,-q[j].y/16);norm.push(...n2);uv.push(t[j][0]/S,1-t[j][1]/S);}
  idx.push(start,start+1,start+2,start,start+2,start+3);cx+=w+3;row=Math.max(row,h);
 }
 const g=new THREE.BufferGeometry();g.setAttribute('position',new THREE.Float32BufferAttribute(pos,3));g.setAttribute('normal',new THREE.Float32BufferAttribute(norm,3));g.setAttribute('uv',new THREE.Float32BufferAttribute(uv,2));g.setIndex(idx);
 const mesh=new THREE.Mesh(g,material);mesh.name=p.name;mesh.position.copy(coord(p.c).sub(coord(bones[p.bone][1])));joints[p.bone].add(mesh);
}
texture.needsUpdate=true;
const canvas=document.querySelector('#canvas'),stage=document.querySelector('#stage'),renderer=new THREE.WebGLRenderer({canvas,alpha:true,antialias:true,preserveDrawingBuffer:true});
renderer.setPixelRatio(Math.min(devicePixelRatio,1.8));renderer.outputColorSpace=THREE.SRGBColorSpace;
const scene=new THREE.Scene();scene.add(group);scene.add(new THREE.HemisphereLight(0xeaf2ff,0x777b8a,2.05));const key=new THREE.DirectionalLight(0xfff0dc,2.15);key.position.set(-3,5,4);scene.add(key);const rim=new THREE.DirectionalLight(0xa6badc,1.1);rim.position.set(3,3,-4);scene.add(rim);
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
renderer.setAnimationLoop(()=>{controls.update();renderer.render(scene,camera)});
document.querySelector('#status').textContent='V2 · 实际 3D 网格';
document.querySelector('#count').textContent=parts.length+' 方块';
window.werewolfQA={parts:parts.length,joints:Object.keys(joints).length,view,renderer,scene,camera,controls};
