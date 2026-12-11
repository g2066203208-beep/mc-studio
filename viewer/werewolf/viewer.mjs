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
  const [ids,n]=faces[fi];const q=ids.map(i=>local[i]);const w=Math.max(2,R(q[0].distanceTo(q[1])*2)),h=Math.max(2,R(q[0].distanceTo(q[3])*2));
  if(cx+w+2>=S){cx=1;cy+=row+2;row=0}if(cy+h+2>=S)throw Error('atlas overflow');
  if(p.detail.startsWith('eye')&&fi===2)eyePatches.push({x:cx,y:cy,w,h,side:p.detail==='eyeL'?-1:1});
  const img=patch(w,h,p.mat,fi,p.detail);ctx.drawImage(img,cx,cy);ctx.drawImage(img,0,0,1,h,cx-1,cy,1,h);ctx.drawImage(img,w-1,0,1,h,cx+w,cy,1,h);ctx.drawImage(img,0,0,w,1,cx,cy-1,w,1);ctx.drawImage(img,0,h-1,w,1,cx,cy+h,w,1);
  const start=pos.length/3;const normal=new THREE.Vector3(...n);const n2=[normal.x,normal.z,-normal.y];
  const t=[[cx+.01,cy+h-.01],[cx+w-.01,cy+h-.01],[cx+w-.01,cy+.01],[cx+.01,cy+.01]];
  for(let j=0;j<4;j++){pos.push(q[j].x/16,q[j].z/16,-q[j].y/16);norm.push(...n2);uv.push(t[j][0]/S,1-t[j][1]/S);}
  idx.push(start,start+1,start+2,start,start+2,start+3);cx+=w+3;row=Math.max(row,h);
 }
 const g=new THREE.BufferGeometry();g.setAttribute('position',new THREE.Float32BufferAttribute(pos,3));g.setAttribute('normal',new THREE.Float32BufferAttribute(norm,3));g.setAttribute('uv',new THREE.Float32BufferAttribute(uv,2));g.setIndex(idx);
 const mesh=new THREE.Mesh(g,material);mesh.name=p.name;namedMeshes[p.name]=mesh;mesh.quaternion.copy(rotationFor(p.rot));mesh.userData.part=p;mesh.position.copy(coord(p.c).sub(coord(bones[p.bone][1])));joints[p.bone].add(mesh);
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
   fill(0,0,w,h,'#39414e');
   if(close>=.87){fill(0,Math.floor(h*.6),w,1,'#242936');if(w>=4)fill(1,Math.floor(h*.6)+1,w-2,1,'#8e9296');continue;}
   fill(0,0,w,h,'#292a32');
   fill(0,1,w,h-1,'#e4d9c7');
   const irisWidth=Math.min(w,Math.max(3,Math.round(w*.60))),left=Math.max(0,Math.min(w-irisWidth,px-Math.floor(irisWidth/2)));
   fill(left,1,irisWidth,h-1,'#af7435');
   fill(left,Math.max(1,py),irisWidth,Math.max(1,h-py),'#e8b350');
   fill(px,1,1,h-1,'#372c30');
   fill(Math.max(0,px-1),1,1,1,'#fff3cf');
   if(h>2)fill(Math.min(w-1,px+1),h-1,1,1,'#fbd77f');
   const lid=Math.round(close*(h-1));fill(0,0,w,lid,'#545d69');if(lid>0)fill(0,lid-1,w,1,'#292a32');
   if(expression==='angry'&&h>=3)fill(side<0?w-1:0,1,1,1,'#292a32');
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
document.querySelector('#status').textContent='V4 · 独立体块三轴旋转';
const select=document.querySelector('#part-select'), sliders=[...document.querySelectorAll('[data-axis]')];
const defaultRot=new Map(parts.map(p=>[p.name,[...p.rot]]));
for(const p of parts){const o=document.createElement('option');o.value=p.name;o.textContent=p.name;select.append(o);}
let helper=null,selected=null;
function pickPart(name){selected=namedMeshes[name];if(!selected)return;select.value=name;sliders.forEach((s,i)=>{s.value=selected.userData.part.rot[i];s.nextElementSibling.value=s.value+'°';});if(helper){helper.removeFromParent();helper.geometry.dispose();helper.material.dispose();}helper=new THREE.BoxHelper(selected,0xe8c694);scene.add(helper);}
function setPartRotation(i,value){if(!selected)return;const p=selected.userData.part;p.rot[i]=Number(value);selected.quaternion.copy(rotationFor(p.rot));if(p.name.startsWith('brow '))baseBrow[p.name.endsWith('-1')?-1:1]=selected.quaternion.clone();if(helper)helper.update();}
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
window.werewolfQA={parts:parts.length,joints:Object.keys(joints).length,view,renderer,scene,camera,controls,state,setExpression,blink,drawEyes,tick,eyes:eyePatches,atlas,get blinkValue(){return blinkValue},get jawValue(){return jawValue},get signature(){return eyeSignature},rig:joints};
