import * as THREE from 'three';
// Vanilla block entities use texture atlases instead of block JSON geometry.
// Build their static surfaces from the original entity texture, not block substitutes.
const dirs={north:0,east:-Math.PI/2,south:Math.PI,west:Math.PI/2};
const FACE={north:[[1,0,0],[0,0,0],[1,1,0],[0,1,0]],south:[[0,0,1],[1,0,1],[0,1,1],[1,1,1]],east:[[1,0,1],[1,0,0],[1,1,1],[1,1,0]],west:[[0,0,0],[0,0,1],[0,1,0],[0,1,1]],up:[[0,1,1],[1,1,1],[0,1,0],[1,1,0]],down:[[0,0,0],[1,0,0],[0,0,1],[1,0,1]]};
function box(group,from,to,tex,rects){
 const material=new THREE.MeshStandardMaterial({map:tex,roughness:.94,alphaTest:.1,side:THREE.DoubleSide});
 for(const [face,pts] of Object.entries(FACE)){
  const rect=rects[face];if(!rect)continue;
  const p=pts.map(v=>v.map((n,i)=>(n?to[i]:from[i])/16-.5));
  const [u0,v0,u1,v1,rotate=0]=rect,tw=tex.image.width,th=tex.image.height;
  let uv=[[u0/tw,1-v1/th],[u1/tw,1-v1/th],[u0/tw,1-v0/th],[u1/tw,1-v0/th]];if(rotate)uv=[uv[2],uv[0],uv[3],uv[1]];
  const order=[0,1,2,1,3,2],g=new THREE.BufferGeometry();
  g.setAttribute('position',new THREE.Float32BufferAttribute(order.flatMap(i=>p[i]),3));g.setAttribute('uv',new THREE.Float32BufferAttribute(order.flatMap(i=>uv[i]),2));g.computeVertexNormals();group.add(new THREE.Mesh(g,material));
 }
}
function unwrap(u,v,w,h,d){return {west:[u,v+d,u+d,v+d+h],north:[u+d,v+d,u+d+w,v+d+h],east:[u+d+w,v+d,u+d+w+d,v+d+h],south:[u+d+w+d,v+d,u+d+w+d+w,v+d+h],up:[u+d,v,u+d+w,v+d],down:[u+d+w,v,u+d+w+w,v+d]};}
function bedRect(v){return {up:[6,v+6,22,v+22],down:[28,v+6,44,v+22],north:[6,v,22,v+6],south:[22,v,38,v+6],west:[0,v+6,6,v+22,1],east:[22,v+6,28,v+22,1]};}
export async function specialShape(loader,id,state){
 if(/^minecraft:[a-z_]+_bed$/.test(id)){
  const color=id.slice(10,-4),tex=await loader.texture('minecraft:entity/bed/'+color,'minecraft');if(!tex)return null;
  const g=new THREE.Group(),head=state.part==='head';
  // The 16 x 16 x 6 bed halves use the original 64 x 64 bed entity atlas.
  // Head faces north in the local coordinate system.
  box(g,[0,3,0],[16,9,16],tex,bedRect(head?0:22));
  for(const x of [0,13]){const z=head?0:13;box(g,[x,0,z],[x+3,3,z+3],tex,unwrap(50,head?0:6,3,3,3));}
  g.rotation.y=dirs[state.facing]??0;g.userData.special='bed-static';return g;
 }
 const sign=id.match(/^minecraft:([a-z_]+)_wall_sign$/);
 if(sign){
  const tex=await loader.texture('minecraft:entity/signs/'+sign[1],'minecraft');if(!tex)return null;
  const g=new THREE.Group();box(g,[0,4,13.7],[16,12,15.1],tex,unwrap(0,0,24,12,2));g.rotation.y=dirs[state.facing]??0;g.userData.special='wall-sign-static';return g;
 }
 return null;
}
function component(raw){if(typeof raw!=='string')return raw?.text||'';try{const p=JSON.parse(raw);const flatten=x=>typeof x==='string'?x:Array.isArray(x)?x.map(flatten).join(''):x&&typeof x==='object'?(x.text||'')+(x.extra||[]).map(flatten).join(''):'';return flatten(p);}catch{return raw;}}
export function signText(nbt,state){
 const lines=nbt?.front_text?.messages;if(!Array.isArray(lines))return null;
 const text=lines.map(component);if(!text.some(Boolean))return null;
 const canvas=document.createElement('canvas');canvas.width=256;canvas.height=128;const c=canvas.getContext('2d');c.clearRect(0,0,256,128);c.textAlign='center';c.textBaseline='middle';c.font='20px monospace';const colors={black:'#201b16',white:'#eeeeee',red:'#a32323',blue:'#303c94',green:'#386d29',yellow:'#d8b632',brown:'#633b28'};c.fillStyle=colors[nbt.front_text.color]||'#201b16';text.slice(0,4).forEach((s,i)=>c.fillText(s,128,23+i*27,244));
 const tex=new THREE.CanvasTexture(canvas);tex.colorSpace=THREE.SRGBColorSpace;tex.magFilter=THREE.NearestFilter;const g=new THREE.Group(),plane=new THREE.Mesh(new THREE.PlaneGeometry(.96,.47).toNonIndexed(),new THREE.MeshBasicMaterial({map:tex,transparent:true,depthWrite:false,side:THREE.DoubleSide}));plane.position.set(0,0,13.65/16-.5);plane.rotation.y=Math.PI;g.rotation.y=dirs[state.facing]??0;g.add(plane);return g;
}
