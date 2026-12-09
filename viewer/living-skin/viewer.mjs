import * as THREE from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
const $=id=>document.getElementById(id);
const canvas=$('model'),renderer=new THREE.WebGLRenderer({canvas,antialias:true,alpha:false});
renderer.setPixelRatio(Math.min(devicePixelRatio,2));renderer.outputColorSpace=THREE.SRGBColorSpace;
const scene=new THREE.Scene();scene.background=new THREE.Color(0x263643);
const camera=new THREE.PerspectiveCamera(34,1,.1,300);
const controls=new OrbitControls(camera,canvas);controls.enableDamping=true;controls.target.set(0,16,0);controls.minDistance=10;controls.maxDistance=120;
camera.position.set(28,23,65);controls.update();
scene.add(new THREE.HemisphereLight(0xffffff,0x6c8495,2.1));
const floor=new THREE.GridHelper(64,16,0x627a85,0x3b525f);scene.add(floor);
const root=new THREE.Group();scene.add(root);
const atlas=document.createElement('canvas');atlas.width=atlas.height=256;
const ctx=atlas.getContext('2d',{willReadFrequently:true});ctx.imageSmoothingEnabled=false;
const tex=new THREE.CanvasTexture(atlas);tex.magFilter=tex.minFilter=THREE.NearestFilter;tex.generateMipmaps=false;tex.colorSpace=THREE.SRGBColorSpace;
const baseMat=new THREE.MeshBasicMaterial({map:tex,side:THREE.FrontSide});
const outerMat=new THREE.MeshBasicMaterial({map:tex,transparent:true,alphaTest:.05,side:THREE.FrontSide,depthWrite:true});
let outerMeshes=[];
function mesh(x,y,z,w,h,d,uvX,uvY,outer=false){
 const grow=outer?(w===8&&h===8?.5:.25):0;
 const geo=new THREE.BoxGeometry(w+grow*2,h+grow*2,d+grow*2);
 const regions=[[uvX+d+w,uvY+d,d,h],[uvX,uvY+d,d,h],[uvX+d,uvY,w,d],[uvX+d+w,uvY,w,d],[uvX+d,uvY+d,w,h],[uvX+2*d+w,uvY+d,w,h]];
 const uv=geo.attributes.uv;
 for(let f=0;f<6;f++){const [u,v,ww,hh]=regions[f];for(let i=0;i<4;i++){const k=f*4+i,oldU=uv.getX(k),oldV=uv.getY(k);uv.setXY(k,(u+oldU*ww)/64,1-(v+(1-oldV)*hh)/64);}}
 const obj=new THREE.Mesh(geo,outer?outerMat:baseMat);obj.position.set(x,y,z);root.add(obj);if(outer)outerMeshes.push(obj);
}
function model(slim){
 for(const child of [...root.children]){child.geometry.dispose();root.remove(child);}outerMeshes=[];
 const a=slim?3:4,armX=4+a/2;
 for(const [x,y,z,w,h,d,u,v,ou,ov] of [[0,28,0,8,8,8,0,0,32,0],[0,18,0,8,12,4,16,16,16,32],[-armX,18,0,a,12,4,40,16,40,32],[armX,18,0,a,12,4,32,48,48,48],[-2,6,0,4,12,4,0,16,0,32],[2,6,0,4,12,4,16,48,0,48]]){mesh(x,y,z,w,h,d,u,v);mesh(x,y,z,w,h,d,ou,ov,true);}
 outerMeshes.forEach(m=>m.visible=$('outer').checked);
}
let sheet=null,original=null,playing=true,frame=0,last=performance.now(),lastDraw=-1,version=0;
function loadImage(path){return new Promise((resolve,reject)=>{const img=new Image();img.onload=()=>resolve(img);img.onerror=reject;img.src=path;});}
async function select(){
 const v=++version,id=$('skin').selectedIndex;sheet=null;original=null;lastDraw=-1;model(id%2===1);
 $('status').textContent='加载 Java 帧序列…';
 try{const [s,o]=await Promise.all([loadImage('data/skin-'+id+'.png'),loadImage('data/original-'+id+'.png')]);if(v!==version)return;sheet=s;original=o;frame=0;$('status').textContent='原版双层 3D · Java 60 FPS';}catch(e){if(v===version)$('status').textContent='动画数据加载失败，请刷新';}
}
function draw(n){
 if(!sheet||!original)return;
 ctx.clearRect(0,0,256,256);
 if($('original').checked)ctx.drawImage(original,0,0,256,256);else ctx.drawImage(sheet,n%15*256,Math.floor(n/15)*256,256,256,0,0,256,256);
 tex.needsUpdate=true;
 const d=$('detail').getContext('2d');d.imageSmoothingEnabled=false;d.clearRect(0,0,256,256);
 const id=$('skin').selectedIndex,xy=id===3?[24,8]:id===2?[40,8]:[8,8];
 d.drawImage(atlas,xy[0]*4,xy[1]*4,32,32,0,0,256,256);
 $('time').value=n;
}
function resize(){const w=canvas.clientWidth,h=canvas.clientHeight;if(w&&h){renderer.setSize(w,h,false);camera.aspect=w/h;camera.updateProjectionMatrix();}}
new ResizeObserver(resize).observe(canvas);resize();
$('skin').onchange=select;$('play').onclick=()=>{playing=!playing;$('play').textContent=playing?'暂停':'播放';};
$('time').oninput=()=>{playing=false;$('play').textContent='播放';frame=+$('time').value;lastDraw=-1;};
$('outer').onchange=()=>outerMeshes.forEach(m=>m.visible=$('outer').checked);
$('original').onchange=()=>lastDraw=-1;
function view(z,y=16,dist=65){controls.target.set(0,y,0);camera.position.set(0,y+2,z*dist);controls.update();}
$('front').onclick=()=>view(1);$('back').onclick=()=>view(-1);$('zoom').onclick=()=>view($('skin').selectedIndex===3?-1:1,28,19);
function loop(now){requestAnimationFrame(loop);let dt=Math.min(.1,(now-last)/1000);last=now;if(playing&&sheet)frame=(frame+dt*60*+$('speed').value)%240;const n=Math.floor(frame);if(n!==lastDraw&&sheet){draw(n);lastDraw=n;}controls.update();renderer.render(scene,camera);}
select();requestAnimationFrame(loop);

// Read-only QA witness: actual mesh and animation state, no fake rendering flags.
window.__livingSkinQA=()=>({meshes:root.children.length,outer:outerMeshes.filter(m=>m.visible).length,loaded:!!sheet&&!!original,frame:lastDraw,skin:$('skin').selectedIndex,rendered:renderer.info.render.triangles,aspect:camera.aspect});
