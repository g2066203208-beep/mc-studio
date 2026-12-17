/** Hollow Pines — original runtime 3D forest, architecture, props and articulated actors.
 * World-space metres = (simulation coordinate - half world extent) * 0.04.
 * Authored procedural pixel ramps and closed three-dimensional foliage; no photographic texture overrides.
 */
import * as THREE from 'three';
import * as SIM from './shared.js';
export const SCALE = .04;
const PI=Math.PI,TAU=PI*2,clamp=(v,a,b)=>Math.max(a,Math.min(b,v));
const Y_AXIS=new THREE.Vector3(0,1,0),TEMP=new THREE.Object3D();
const QUALITY={software:false};
const LAMBERT_PROXIES=new Map();
const GEO={box:new THREE.BoxGeometry(1,1,1),sphere:new THREE.SphereGeometry(1,12,8),ico:new THREE.IcosahedronGeometry(1,1),cylinder:new THREE.CylinderGeometry(1,1,1,8),cone:new THREE.CylinderGeometry(.05,1,1,7),plane:new THREE.PlaneGeometry(1,1)};
function random(seed=73013){let a=seed>>>0;return()=>{a+=0x6D2B79F5;let t=a;t=Math.imul(t^t>>>15,t|1);t^=t+Math.imul(t^t>>>7,t|61);return((t^t>>>14)>>>0)/4294967296;};}
function hash(x,y,s=0){let a=(Math.imul(x|0,374761393)+Math.imul(y|0,668265263)+s)|0;a=Math.imul(a^(a>>>13),1274126177);return((a^(a>>>16))>>>0)/4294967295;}
function smoothNoise(x,y,s=0){const ix=Math.floor(x),iy=Math.floor(y),fx=x-ix,fy=y-iy,u=fx*fx*(3-2*fx),v=fy*fy*(3-2*fy);return THREE.MathUtils.lerp(THREE.MathUtils.lerp(hash(ix,iy,s),hash(ix+1,iy,s),u),THREE.MathUtils.lerp(hash(ix,iy+1,s),hash(ix+1,iy+1,s),u),v);}
function noise(x,y,s=0){return smoothNoise(x,y,s)*.52+smoothNoise(x*2.07,y*2.07,s+2)*.28+smoothNoise(x*4.13,y*4.13,s+3)*.14+smoothNoise(x*9.7,y*9.7,s+7)*.06;}
function position(world,x,y){return new THREE.Vector3((x-world.width/2)*SCALE,height(world,x,y),(y-world.height/2)*SCALE);}
function height(world,x,y){return typeof SIM.terrainHeight==='function'?SIM.terrainHeight(world,x,y):0;}
function insideBuilding(world,x,y,pad=0){return (world.buildings||[]).find(b=>x>b.x-pad&&x<b.x+b.w+pad&&y>b.y-pad&&y<b.y+b.h+pad);}
function propsHeight(world,x,y){const b=insideBuilding(world,x,y);return b?(b.foundationHeight??height(world,b.x+b.w/2,b.y+b.h/2))+.12:height(world,x,y);}
function pathDistance(world,x,y){let d=999;for(const path of world.paths||[])for(let i=1;i<path.points.length;i++){const aa=path.points[i-1],bb=path.points[i],a=Array.isArray(aa)?{x:aa[0],y:aa[1]}:aa,b=Array.isArray(bb)?{x:bb[0],y:bb[1]}:bb;const dx=b.x-a.x,dy=b.y-a.y,t=clamp(((x-a.x)*dx+(y-a.y)*dy)/(dx*dx+dy*dy||1),0,1);d=Math.min(d,Math.hypot(x-a.x-t*dx,y-a.y-t*dy)-path.width*.5);}return d;}
function matrix(x,y,z,sx=1,sy=1,sz=1,rx=0,ry=0,rz=0){TEMP.position.set(x,y,z);TEMP.rotation.set(rx,ry,rz);TEMP.scale.set(sx,sy,sz);TEMP.updateMatrix();return TEMP.matrix.clone();}
function transformed(geo,m){const g=geo.clone().applyMatrix4(m);if(g.index){const n=g.toNonIndexed();g.dispose();return n;}return g;}
function merge(parts){
 if(!parts.length)return new THREE.BufferGeometry();
 const keys=['position','normal','uv'];if(parts.some(g=>g.attributes.color))keys.push('color');
 const total=parts.reduce((n,g)=>n+g.attributes.position.count,0),out=new THREE.BufferGeometry();
 for(const key of keys){const size=key==='uv'?2:3,arr=new Float32Array(total*size);if(key==='color')arr.fill(1);let offset=0;for(const g of parts){const a=g.attributes[key];if(a)arr.set(a.array,offset);offset+=g.attributes.position.count*size;}out.setAttribute(key,new THREE.BufferAttribute(arr,size));}
 out.computeBoundingSphere();for(const g of parts)g.dispose();return out;
}
class Batch{
 constructor(parent){this.parent=parent;this.parts=new Map();}
 add(geo,material,x,y,z,sx=1,sy=1,sz=1,rx=0,ry=0,rz=0){const list=this.parts.get(material)||[];list.push(transformed(geo,matrix(x,y,z,sx,sy,sz,rx,ry,rz)));this.parts.set(material,list);}
 box(mat,x,y,z,w,h,d,rx=0,ry=0,rz=0){this.add(GEO.box,mat,x,y,z,w,h,d,rx,ry,rz);}
 sphere(mat,x,y,z,w,h,d){this.add(GEO.sphere,mat,x,y,z,w,h,d);}
 beam(mat,a,b,r1=.05,r2=r1,segments=7){const av=new THREE.Vector3(...a),bv=new THREE.Vector3(...b),delta=bv.clone().sub(av),len=delta.length();const geo=new THREE.CylinderGeometry(r2,r1,len,segments),q=new THREE.Quaternion().setFromUnitVectors(Y_AXIS,delta.normalize()),m=new THREE.Matrix4().compose(av.add(bv).multiplyScalar(.5),q,new THREE.Vector3(1,1,1));const list=this.parts.get(mat)||[];list.push(transformed(geo,m));geo.dispose();this.parts.set(mat,list);}
 finish(shadows=false){const meshes=[];for(const[mat,list]of this.parts){const mesh=new THREE.Mesh(merge(list),mat);mesh.castShadow=shadows;mesh.receiveShadow=true;this.parent.add(mesh);meshes.push(mesh);}this.parts.clear();return meshes;}
}
// Original limited-ramp pixel surfaces. No photographic scans or per-texel white noise.
// Each texture uses stable clusters, and nearest sampling preserves their authored pixel edges.
function dataTexture(data,size,srgb=false){const texture=new THREE.DataTexture(data,size,size,THREE.RGBAFormat);texture.wrapS=texture.wrapT=THREE.RepeatWrapping;texture.magFilter=texture.minFilter=THREE.NearestFilter;texture.generateMipmaps=false;texture.anisotropy=1;if(srgb)texture.colorSpace=THREE.SRGBColorSpace;texture.needsUpdate=true;return texture;}
function generatedSurface(kind,base,size=32){
 const values=kind==='wood'?[.90,.955,1,1.035]:[.72,.89,1,1.12];
 const diff=new Uint8Array(size*size*4),baseColor=new THREE.Color(base),ramp=values.map((v,i)=>baseColor.clone().multiplyScalar(v).lerp(new THREE.Color(i===0?0x334956:0xf8d99a),kind==='wood'?0:i===0?.1:i===3?.06:0).convertLinearToSRGB());
 for(let y=0;y<size;y++)for(let x=0;x<size;x++){
  const cx=Math.floor(x/4),cy=Math.floor(y/3),cluster=hash(cx,cy,31);let band=2;
  if(kind==='wood'){
   // The plank geometry supplies the seams. Two quiet, long grain strokes avoid
   // the repeated horizontal dashes that aliased across every plank in CI.
   const line=9+Math.floor(smoothNoise(0,y/12,91)*3);
   band=x===line&&y>3&&y<24?1:x===23&&y>17&&y<29?1:2;
   if(x===line+1&&y>8&&y<17)band=3;
  }else if(kind==='bark'){
   const ridge=(x+Math.floor(y/11)%2)%8;band=ridge<2?0:ridge<4?1:ridge===7?3:2;
   if(cy%7===3&&cx%3===1)band=1;
  }else if(kind==='birch'){
   band=2;const notch=(Math.floor(y/5)*11+7)%27;
   if(y%5===0&&x>=notch&&x<notch+3)band=0;
   else if(x%11<2)band=1;else if(x%11===8)band=3;
  }else if(kind==='cloth'){
   band=(cy%6===0&&cx%4<2)?1:cluster>.87?3:2;
  }else if(kind==='metal'){
   band=x<2||y>29?0:x===3||y===2?3:cluster>.9?1:2;
  }else{
   band=cluster<.13?1:cluster>.84?3:2;
   if((cx+cy)%11===0&&x%4<2&&y%3<2)band=0;
  }
  const c=ramp[band],i=(y*size+x)*4;diff.set([clamp(Math.round(c.r*255),0,255),clamp(Math.round(c.g*255),0,255),clamp(Math.round(c.b*255),0,255),255],i);
 }
 return{map:dataTexture(diff,size,true)};
}
let MATERIALS;
function materials(){
 if(MATERIALS)return MATERIALS;
 const clean=options=>{const{metalness,roughness,normalScale,...rest}=options;return rest;};
 const surface=(kind,color,options={})=>new THREE.MeshLambertMaterial({...generatedSurface(kind,color),color:0xffffff,...clean(options)});
 const plain=(color,options={})=>new THREE.MeshLambertMaterial({color,...clean(options)});
 MATERIALS={
 soil:surface('stone',0xd5d5a8),bark:surface('bark',0x856549),birch:surface('birch',0xd8dcc8),
 wood:surface('wood',0xac784d),woodLight:surface('wood',0xd8ab6c),roof:surface('wood',0x516b66),
 stone:surface('stone',0x83938b),moss:surface('stone',0x507c50),cloth:surface('cloth',0x6d9085),
 rust:surface('metal',0xae6246),iron:surface('metal',0x465966),paint:surface('metal',0x79a09c),
 brass:plain(0xd5ad62),black:plain(0x27333c),rubber:surface('cloth',0x38404a),
 glass:plain(0xa5d6cc,{transparent:true,opacity:.27,depthWrite:false}),paper:surface('cloth',0xeee0b3),
 red:surface('metal',0xb85f4b),bone:surface('stone',0xbbc5a2),
 ember:plain(0xe99b50,{emissive:0xee9a40,emissiveIntensity:.9}),
 lamp:plain(0xffe3ac,{emissive:0xffb961,emissiveIntensity:1.8}),
 screen:plain(0x4d9b89,{emissive:0x67bc99,emissiveIntensity:.6}),
 wet:plain(0x709e9b,{transparent:true,opacity:.45,depthWrite:false})
 };
 return MATERIALS;
}
function windMaterial(mat,strength=.08){const m=mat.clone(),uniform={value:0};m.onBeforeCompile=shader=>{shader.uniforms.uForestTime=uniform;shader.vertexShader=shader.vertexShader.replace('#include <common>','#include <common>\nuniform float uForestTime;').replace('#include <begin_vertex>',`#include <begin_vertex>
 vec3 wp=position;
 #ifdef USE_INSTANCING
 wp=(instanceMatrix*vec4(position,1.)).xyz;
 #endif
 float windH=max(0.,position.y);
 float sway=sin(uForestTime*1.13+wp.x*.37+wp.z*.22)+.4*sin(uForestTime*2.03+wp.z*.83);
 transformed.x+=sway*${strength.toFixed(4)}*min(1.5,windH*.19+.15);
 transformed.z+=cos(uForestTime*.91+wp.x*.32)*${(strength*.55).toFixed(4)}*min(1.5,windH*.19+.15);`);};m.customProgramCacheKey=()=>`forestwind-${strength}`;m.userData.windUniform=uniform;return m;}
export function needleTexture(){
 const size=32,pixels=new Uint8Array(size*size*4);
 // Original directional needle packets: cool recesses, mossy body and muted
 // warm growing tips. The texture is opaque; no alpha cards or extra passes.
 const palette=[0x304c43,0x496d52,0x66865a,0x83995e,0xa5af75].map(c=>new THREE.Color(c).convertLinearToSRGB());
 for(let y=0;y<size;y++)for(let x=0;x<size;x++){
  const flank=Math.abs(y-15.5),side=y<16?0:1;
  const n=smoothNoise(x/9,y/7,347)*.72+smoothNoise(x/4,y/4,151)*.28;
  let band=n<.29?0:n<.48?1:n>.72?3:2;
  // Short, staggered packets project from the woody axis instead of
  // painting random green blotches over a broad leaf.
  const packetX=x-Math.floor(flank*.55)+side*3;
  const packet=Math.floor(packetX/8),phase=packetX-packet*8;
  const width=5+Math.floor(hash(packet,side,149)*6);
  const start=2+Math.floor(hash(packet,side,193)*3);
  if(flank>=start&&flank<start+width){
   if(phase===0||phase===1)band=Math.max(0,band-1);
   if(phase===2||phase===3)band=Math.min(3,band+1);
   if(phase===4&&flank>start+width-3&&hash(packet,side,283)>.54)band=4;
  }
  if(flank<1.6&&x<25)band=Math.min(band,1);
  const c=palette[band],i=(y*size+x)*4;pixels.set([c.r*255,c.g*255,c.b*255,255],i);
 }
 return dataTexture(pixels,size,true);
}
// Draw opaque terrain, structures and hostile actors first; then mark only
// depth-passing local survivor fragments in stencil bit 0. Draw leaves last,
// testing that bit. This preserves every non-player pixel (including enemies)
// and never reveals a player through a nearer opaque trunk, wall or creature.
// Shadows use the original foliage geometry and its regular shadow materials.
const LOCAL_SURVIVOR_ORDER=10,CANOPY_LEAF_ORDER=20;
function leafMaterial(){
 const m=windMaterial(new THREE.MeshLambertMaterial({map:needleTexture(),color:0xffffff,vertexColors:true,side:THREE.FrontSide}),.045);
 m.userData.canopyLeaf=true;
 m.stencilWrite=false;m.stencilRef=1;m.stencilFunc=THREE.NotEqualStencilFunc;
 m.stencilFuncMask=1;m.stencilWriteMask=0;
 m.stencilFail=m.stencilZFail=m.stencilZPass=THREE.KeepStencilOp;
 return m;
}
function markLocalSurvivor(actor){
 // Some weapon/accessory materials are shared with buildings and enemies.
 // Never put a stencil write on the global material: clone only shared ones.
 const shared=new Set(Object.values(materials())),clones=new Map();
 actor.group.traverse(o=>{
  if(!o.isMesh||o.material.transparent||!o.material.depthWrite)return;
  let m=o.material;
  if(shared.has(m)){if(!clones.has(m))clones.set(m,m.clone());m=clones.get(m);o.material=m;}
  o.renderOrder=LOCAL_SURVIVOR_ORDER;
  m.stencilWrite=true;m.stencilRef=1;m.stencilFunc=THREE.AlwaysStencilFunc;
  m.stencilFuncMask=1;m.stencilWriteMask=1;
  m.stencilFail=m.stencilZFail=THREE.KeepStencilOp;m.stencilZPass=THREE.ReplaceStencilOp;
 });
}
// Each bough is two staggered, closed needle packets on one woody axis.
// This replaces the single broad polygon leaf seen in the actual forest review.
// Both tiers share the same extrema; high adds inward notches, not a larger
// silhouette. The texture repeats per packet instead of stretching across a bough.
function needleFan(seed,lod=false){
 const r=random(seed),positions=[],uv=[],colors=[];
 const shoulder=.96+r()*.08,skew=(r()-.5)*.05;
 const topTint=new THREE.Color(0xe8eedc),sideTint=new THREE.Color(0xd3e3d4),shadeTint=new THREE.Color(0xb2cac1);
 const packets=[
  {rim:[[.04,-.02],[.37,-.36],[.82,-.14],[.38,.055]],center:[.40,-.12],crest:.30,belly:-.24},
  {rim:[[.48,.045],[.89,-.045],[1.32,.05],[.93,.35]],center:[.91,.12],crest:.27,belly:-.23}
 ];
 const mix=(a,b,t)=>a.map((x,i)=>x+(b[i]-x)*t);
 for(const packet of packets){
  const rim=packet.rim.map(([x,z])=>[x,-.045-Math.max(0,x-.65)*.11,z*shoulder+skew]);
  const [cx,cz]=packet.center,top=[cx,packet.crest,cz*shoulder+skew],bottom=[cx,packet.belly,cz*shoulder+skew];
  const hub=mix(top,bottom,.5);
  // Interior notches lie inside the shared hull, so switching tier cannot
  // change the packet's outer bounds or expose a different tree silhouette.
  const notch=(a,b)=>mix(mix(a,b,.55),hub,.20);
  const contour=lod?rim:[rim[0],rim[1],notch(rim[1],rim[2]),rim[2],notch(rim[2],rim[3]),rim[3]];
  const x0=rim[0][0],x1=rim[2][0],z0=Math.min(...rim.map(p=>p[2])),z1=Math.max(...rim.map(p=>p[2]));
  const tri=(a,b,c,color)=>{
   for(const p of [a,b,c]){
    positions.push(...p);uv.push((p[0]-x0)/(x1-x0),(p[2]-z0)/(z1-z0));colors.push(color.r,color.g,color.b);
   }
  };
  for(let j=0;j<contour.length;j++){
   const a=contour[j],b=contour[(j+1)%contour.length];
   tri(top,b,a,j<contour.length/2?topTint:sideTint);
   tri(bottom,a,b,shadeTint);
  }
 }
 const geo=new THREE.BufferGeometry();geo.setAttribute('position',new THREE.Float32BufferAttribute(positions,3));geo.setAttribute('uv',new THREE.Float32BufferAttribute(uv,2));geo.setAttribute('color',new THREE.Float32BufferAttribute(colors,3));geo.computeVertexNormals();geo.computeBoundingSphere();return geo;
}
function broadleafCluster(seed,lod=false){
 const g=new THREE.IcosahedronGeometry(1,lod?0:1),p=g.attributes.position,colors=new Float32Array(p.count*3),c=new THREE.Color();
 for(let i=0;i<p.count;i++){const x=p.getX(i),y=p.getY(i),z=p.getZ(i),n=.87+smoothNoise(x*3+2,y*3+z,seed)*.18;p.setXYZ(i,x*n,y*n,z*n);c.set(y>.18?0xe4e9a3:y<-.2?0x8eae87:0xc1d08d);colors.set(c.toArray(),i*3);}
 g.setAttribute('color',new THREE.BufferAttribute(colors,3));g.computeVertexNormals();g.computeBoundingSphere();return g;
}
export function buildTreePrototype(seed,variant,lod=false){
 const r=random(seed),wood=[],leaves=[],root=[],H=variant===2?7.15:variant===1?7.8:7.35,rad=variant===1?.18:.25;
 const append=(arr,g,m)=>arr.push(transformed(g,m));
 const beam=(arr,a,b,r1,r2)=>{const av=new THREE.Vector3(...a),bv=new THREE.Vector3(...b),d=bv.clone().sub(av),g=new THREE.CylinderGeometry(r2,r1,d.length(),5,1,true),q=new THREE.Quaternion().setFromUnitVectors(Y_AXIS,d.normalize());append(arr,g,new THREE.Matrix4().compose(av.add(bv).multiplyScalar(.5),q,new THREE.Vector3(1,1,1)));g.dispose();};
 const lean=(r()-.5)*.4;beam(wood,[0,0,0],[lean,H,0],rad,.035);
 for(let j=0;j<5;j++){const a=j/5*TAU+r()*.2;if(!lod||j%2===0)beam(root,[0,.27,0],[Math.cos(a)*.63,.015,Math.sin(a)*.63],.13,.02);}
 if(variant===0){
  const fan=needleFan(seed,lod),layers=5;
  for(let layer=0;layer<layers;layer++){
   // Open the playable ground below the crown. Preserve the leader and
   // the tree's solid trunk/collision; shorten the longest lower branches.
   const t=layer/(layers-1),y=3.52+t*2.83+(r()-.5)*.14,reach=Math.pow(1-t,.78)*1.36+.38,offset=layer*2.399+r()*.35;
   for(let j=0;j<4;j++){
    const a=offset+j*TAU/4+(r()-.5)*.23,L=reach*(.90+r()*.20),pitch=-.035+(r()-.5)*.10,width=.93+r()*.16;
    // Raised live branches leave a readable trunk beneath five open whorls.
    // A bough's length/width is about 2:1, rather than the old 9:1 sprays.
    if(!lod||j%2===0)beam(wood,[lean*t,y,0],[Math.cos(a)*L*.82,y-.12,Math.sin(a)*L*.82],.045*(1-t)+.012,.008);
    // Keep the shorter upper whorls compact in every dimension. A fixed
    // vertical floor made the two short packets tall, knife-like solids.
    // The same length-dependent cap in both LODs preserves their outline.
    const packetHeight=Math.min(.72+L*.14,.95*L);
    if(!lod||layer===0||layer===layers-1||j!==1)append(leaves,fan,matrix(lean*t+Math.cos(a)*.10,y,Math.sin(a)*.10,L/1.32,packetHeight,L*.47*width,0,-a,pitch));
   }
  }
  // One compact vertical crown joins the final whorl to the living leader.
  const leader=needleFan(seed+99,true);append(leaves,leader,matrix(lean,H-.96,0,.80,.70,.58,0,.2,PI/2));leader.dispose();fan.dispose();
 }else if(variant===1){
  const clump=broadleafCluster(seed,lod);
  for(let j=0;j<9;j++){
   const t=j/8,a=j*2.399+r()*.4,y=3.15+t*3.8,L=1.1+(1-t)*.55+r()*.35,xx=Math.cos(a)*L,zz=Math.sin(a)*L,sy=.57+r()*.16;
   beam(wood,[lean*t,y-.35,0],[xx,y+.5,zz],.055*(1-t)+.014,.01);
   append(leaves,clump,matrix(xx*.88,y+.2,zz*.88,.85+r()*.3,sy,.70+r()*.2,0,a,0));
  }
  append(leaves,clump,matrix(lean,H-.1,0,.78,.72,.7));clump.dispose();
 }else{
  for(let j=0;j<9;j++){const t=j/9,a=j*2.4+r()*.4,y=1.6+t*4.9,L=.6+r()*1.1;const end=[Math.cos(a)*L,y+.18,Math.sin(a)*L];if(lod&&j%2)continue;beam(wood,[lean*t,y,0],end,.07*(1-t)+.014,.016);beam(wood,end,[end[0]*1.13,end[1]+.33,end[2]*1.08],.016,.004);}
 }
 return{bark:merge([...wood,...root]),foliage:merge(leaves)};
}
function instance(parent,geo,mat,placements,shadows=false){if(!placements.length){geo.dispose();return null;}const m=new THREE.InstancedMesh(geo,mat,placements.length);placements.forEach((p,i)=>{m.setMatrixAt(i,p.matrix);if(p.color)m.setColorAt(i,new THREE.Color(p.color));});m.instanceMatrix.needsUpdate=true;if(m.instanceColor)m.instanceColor.needsUpdate=true;m.castShadow=shadows;m.receiveShadow=true;m.computeBoundingSphere();parent.add(m);return m;}
function chunkedInstances(parent,geo,mat,placements,shadows=false,range=36){
 const cells=new Map(),size=18;
 for(const p of placements){const x=p.matrix.elements[12],z=p.matrix.elements[14],key=Math.floor(x/size)+','+Math.floor(z/size);if(!cells.has(key))cells.set(key,[]);cells.get(key).push(p);}
 const meshes=[];for(const [key,items]of cells){const [x,z]=key.split(',').map(Number),m=instance(parent,geo,mat,items,shadows);m.userData.forestCell={x:(x+.5)*size,z:(z+.5)*size,range,lowRange:range>=40?28:range>=35?26:range===22?17:range===25?19:18};m.userData.nativeGeometry=geo;m.userData.nativeMaterial=mat;m.userData.nativeCount=m.count;m.userData.role='vegetation';meshes.push(m);}return meshes;
}
// Scatter only on vertices shared by the high and low horizon meshes. This
// keeps the roots planted on the actual rendered heightfield at either tier.
// The apron is view-only; it never mutates the authority's tree or obstacle list.
export function horizonTreePlacements(world,geometry){
 const p=geometry.attributes.position,hw=world.width*SCALE/2,hd=world.height*SCALE/2;
 const candidates=new Map(),seed=world.seed+831;
 for(let i=0;i<p.count;i++){
  const x=p.getX(i),y=p.getY(i),z=p.getZ(i),outside=Math.max(Math.abs(x)-hw,Math.abs(z)-hd);
  if(outside<5||outside>25)continue;
  const ix=Math.round(x*1000),iz=Math.round(z*1000),key=ix+','+iz;
  if(!candidates.has(key))candidates.set(key,{x,y,z,ix,iz,order:hash(ix,iz,seed)});
 }
 const result=[],cells=new Map(),spacing=5.6;
 for(const v of [...candidates.values()].sort((a,b)=>a.order-b.order||a.ix-b.ix||a.iz-b.iz)){
  const cx=Math.floor(v.x/spacing),cz=Math.floor(v.z/spacing);
  let close=false;
  for(let dx=-1;dx<=1;dx++)for(let dz=-1;dz<=1;dz++)for(const q of cells.get((cx+dx)+','+(cz+dz))||[]){
   if(Math.hypot(v.x-q.x,v.z-q.z)<spacing)close=true;
  }
  if(close)continue;
  const key=cx+','+cz,list=cells.get(key)||[];list.push(v);cells.set(key,list);
  result.push({x:v.x,y:v.y,z:v.z,scale:.76+hash(v.ix,v.iz,seed+91)*.44,
   yaw:hash(v.ix,v.iz,seed+193)*TAU,tint:Math.floor(hash(v.ix,v.iz,seed+271)*4)});
  if(result.length>=128)break;
 }
 return result;
}
// A closed, low-cost spruce silhouette: six downturned branches in each of
// three whorls, rather than billboard trees or an opaque green wall.
function horizonNeedles(){
 const points=[],uv=[],colors=[],tints=[0x9dae87,0xd8e5be,0xb0c6a8].map(c=>new THREE.Color(c));
 const emit=(a,b,c,tint,coords)=>{
  for(const [i,v] of [a,b,c].entries()){points.push(...v);uv.push(...coords[i]);colors.push(tint.r,tint.g,tint.b);}
 };
 for(let layer=0;layer<3;layer++){
  const y=3.15+layer*1.12,reach=1.38-layer*.36,angle=layer*.61;
  const rim=Array.from({length:12},(_,i)=>{
   const a=angle+i*TAU/12,tip=i%2===0,r=reach*(tip?1:.51);
   return [Math.cos(a)*r,y+(tip?-.24:.08),Math.sin(a)*r];
  });
  const top=[0,y+1.13,0],bottom=[0,y-.39,0];
  for(let i=0;i<12;i++){
   const j=(i+1)%12,a=rim[i],b=rim[j],u=i%2===0?[1,.5]:[.46,.14],v=j%2===0?[1,.5]:[.46,.86];
   emit(top,b,a,tints[layer%2+1],[[0,.5],v,u]);
   emit(bottom,a,b,tints[0],[[0,.5],u,v]);
  }
 }
 const geo=new THREE.BufferGeometry();
 geo.setAttribute('position',new THREE.Float32BufferAttribute(points,3));
 geo.setAttribute('uv',new THREE.Float32BufferAttribute(uv,2));
 geo.setAttribute('color',new THREE.Float32BufferAttribute(colors,3));
 geo.computeVertexNormals();geo.computeBoundingSphere();return geo;
}
function makeHorizonForest(group,world,mats,needleMap){
 const apron=group.getObjectByName('forest-horizon-apron'),ground=apron?.getObjectByName('horizon-heightfield');
 if(!ground)return;
 const placements=horizonTreePlacements(world,ground.userData.lowGeometry);
 if(!placements.length)return;
 const forest=new THREE.Group();forest.name='horizon-woodland';apron.add(forest);
 const trunk=new THREE.CylinderGeometry(.045,.19,6.8,5,1);
 trunk.translate(0,3.0,0); // foot extends below the shared terrain vertex
 const needles=horizonNeedles(),leaf=new THREE.MeshLambertMaterial({map:needleMap,color:0xffffff,vertexColors:true});
 const tints=[0xffffff,0xe3e8cb,0xc5d8d2,0xd9e1c5],sectors=[[],[],[],[]];
 for(const t of placements){
  const m=matrix(t.x,t.y,t.z,t.scale,t.scale,t.scale,0,t.yaw,0);
  sectors[(t.x>=0?1:0)+(t.z>=0?2:0)].push({matrix:m,color:tints[t.tint]});
 }
 // Only four spatial batches of each material. No shadow caster, no stencil
 // override and no distance-pop toggle; ordinary frustum culling handles them.
 for(const items of sectors){
  if(!items.length)continue;
  const bark=instance(forest,trunk,mats.bark,items.map(t=>({matrix:t.matrix})),false);
  const crown=instance(forest,needles,leaf,items,false);
  bark.name='horizon-trunks';crown.name='horizon-needles';
  bark.receiveShadow=crown.receiveShadow=false;
 }
}
function makeForest(group,world,mats,wind){
 const leaf=leafMaterial();wind.push(leaf.userData.windUniform);const types=[[],[],[]],r=random(world.seed+73),tints=[0xffffff,0xf0eee0,0xd3e6df,0xe5e9d5];
 for(const t of world.trees||[]){const kind=t.variant===4?2:t.variant===3?1:0,scale=.78+r()*.43,p=position(world,t.x,t.y);types[kind].push({matrix:matrix(p.x,p.y,p.z,scale,scale*(.9+r()*.2),scale,0,r()*TAU,0),color:tints[Math.floor(r()*tints.length)]});}
 for(let variant=0;variant<3;variant++){
  const p=buildTreePrototype(world.seed+variant*109,variant),low=buildTreePrototype(world.seed+variant*109,variant,true),trunks=types[variant].map(t=>({matrix:t.matrix}));
  for(const m of chunkedInstances(group,p.bark,variant===1?mats.birch:mats.bark,trunks,true,42))m.userData.lowGeometry=low.bark;
  if(variant!==2){for(const m of chunkedInstances(group,p.foliage,leaf,types[variant],true,36)){m.userData.lowGeometry=low.foliage;m.renderOrder=CANOPY_LEAF_ORDER;}}else{p.foliage.dispose();low.foliage.dispose();}
 }
 makeHorizonForest(group,world,mats,leaf.map);
 return leaf;
}
// Jittered, coherent motifs in the 1024px atlas, not a parity/checkerboard.
// Two small stamps per 8x8 region; each 2x2 macro tile retains >=2 base texels.
export function terrainDetailMask(px,py,seed,set){
 const cx=Math.floor(px/4),cy=Math.floor(py/4),lx=(px-cx*4)*2,ly=(py-cy*4)*2;
 const h=hash(cx,cy,seed+701+set*83),v=hash(cx,cy,seed+947+set*31);
 const flip=h<.5,ax=1+Math.floor(v*3),ay=1+Math.floor(hash(cx,cy,seed+1097)*3);
 const bx=5+Math.floor(hash(cx,cy,seed+1511)*2),by=5+Math.floor(hash(cx,cy,seed+1811)*2);
 const slope=[0,.5,-.5,1,-1][Math.min(4,Math.floor(h*5))];
 const slope2=[-1,-.5,.5,1][Math.min(3,Math.floor(v*4))];
 let mask=0,count=0;
 const start=Math.min(3,Math.floor(hash(px,py,seed+2027)*4));
 for(let k=0;k<4;k++){
  const i=(start+k)&3,x=lx+(i&1),y=ly+(i>>1);
  const u=x-ax,w=y-(flip?7-ay:ay),p=x-bx,q=y-(flip?7-by:by);
  let hit;
  if(set===3){
   // Broken, tilted needles of varying direction, rather than alternating rows.
   hit=(Math.abs(u)<=2&&w===Math.round(slope*u))||(Math.abs(p)<=2&&q===Math.round(slope2*p));
  }else if(set===1||set===4){
   // Small irregular gravel clusters, a second isolated grain on some stamps.
   hit=Math.abs(u)+Math.abs(w)<=1||(v>.28&&p===0&&Math.abs(q)<=1);
  }else{
   // Moss/grass fragments have asymmetric, short connected silhouettes.
   hit=(Math.abs(u)<=1&&Math.abs(w)<=1&&!(u===1&&w===1))||
       (h>.25&&Math.abs(p)+Math.abs(q)<=1);
  }
  if(hit&&count<2){mask|=1<<i;count++;}
 }
 return mask;
}
export function terrainPalette(world,{detail=false}={}){
 const size=512,scale=detail?2:1,atlasSize=size*scale,data=new Uint8Array(atlasSize*atlasSize*4),litter=new Float32Array(size*size);
 // Original dry-needle aprons around actual trunks. Stamp bounded local areas once;
 // no new geometry, lights, per-frame CPU work, or tree-by-texel global search.
 const sx=size/world.width,sy=size/world.height;
 for(const t of world.trees||[]){
  const radius=(t.variant===3?29:43)+hash(Math.floor(t.x),Math.floor(t.y),world.seed)*18;
  const cx=t.x*sx,cy=(world.height-t.y)*sy,rx=radius*sx,ry=radius*sy;
  for(let py=Math.max(0,Math.floor(cy-ry));py<Math.min(size,Math.ceil(cy+ry));py++)for(let px=Math.max(0,Math.floor(cx-rx));px<Math.min(size,Math.ceil(cx+rx));px++){
   const d=Math.hypot((px+.5-cx)/rx,(py+.5-cy)/ry);if(d>=1)continue;
   const ragged=.82+.24*smoothNoise(px/3,py/3,world.seed+163);
   litter[py*size+px]=Math.max(litter[py*size+px],clamp((1-d)*ragged*2.2,0,1));
  }
 }
 const grass=[0x75815a,0x859365,0x99a36f,0xb1b580],road=[0xa68a69,0xb79b77,0xc6aa82,0xd4b78c],moss=[0x536b59,0x637b62,0x758b6d,0x8b9d79],needles=[0x7d624d,0x927252,0xa68860,0xbba072],shoulder=[0x81735a,0x978361,0xaa956b,0xc3ac7c];
 const rgb=c=>{const k=new THREE.Color(c).convertLinearToSRGB();return[k.r*255,k.g*255,k.b*255,255];},palettes=[grass,road,moss,needles,shoulder].map(p=>p.map(rgb));
 for(let py=0;py<size;py++)for(let px=0;px<size;px++){
  const x=(px+.5)/size*world.width,y=(1-(py+.5)/size)*world.height,hit=pathDistance(world,x,y),n=smoothNoise(x/135,y/135,world.seed+9),i=py*size+px;
  const wx=px+(smoothNoise(px/29,py/29,world.seed+137)-.5)*9,wy=py+(smoothNoise(px/31,py/31,world.seed+211)-.5)*9;
  const broad=smoothNoise(wx/23,wy/23,world.seed+71),patch=smoothNoise(wx/5,wy/5,world.seed+29),grain=smoothNoise(wx/1.6,wy/1.6,world.seed+97),cluster=patch*.52+broad*.32+grain*.16;
  const border=hit+(smoothNoise(px/4,py/4,world.seed)*2-1)*4;
  // Road always wins over litter. Edge blends are discrete joined color clusters,
  // not random isolated speckles. Damp hollows stay cooler than dry needle beds.
  const dry=litter[i]>.36||(n>.60&&broad>.58&&patch>.47);
  const set=border<0?1:border<11?4:dry?3:n<.42?2:0;
  let band=cluster<.32?0:cluster<.50?1:cluster<.67?2:3;
  if(set===1&&border<-8&&band===0)band=1;
  if(set===3&&litter[i]>.75&&band>0)band--;
  if(!detail){data.set(palettes[set][band],i*4);continue;}
  const mask=terrainDetailMask(px,py,world.seed,set);
  const packet=hash(Math.floor(px/4),Math.floor(py/4),world.seed+317+set*19);
  const minBand=set===1&&border<-8?1:0;
  const alternate=band===minBand?band+1:band===3?band-1:band+(packet<.24?1:-1);
  for(let dy=0;dy<2;dy++)for(let dx=0;dx<2;dx++){
   const shade=(mask&(1<<(dy*2+dx)))?Math.max(minBand,alternate):band;
   data.set(palettes[set][shade],((py*2+dy)*atlasSize+px*2+dx)*4);
  }
 }
 const map=dataTexture(data,atlasSize,true);map.wrapS=map.wrapT=THREE.ClampToEdgeWrapping;return map;
}
function groundMesh(group,world,mats){
 const terrain=new THREE.Group();terrain.name='terrain-raycast-chunks';group.add(terrain);
 const width=world.width*SCALE,depth=world.height*SCALE,size=16,terrainMaterial=new THREE.MeshLambertMaterial({map:terrainPalette(world,{detail:true}),color:0xffffff});
 function chunk(cx,cz,w,d,segments){const geo=new THREE.PlaneGeometry(w,d,segments,segments);geo.rotateX(-PI/2);const p=geo.attributes.position,normals=new Float32Array(p.count*3),colors=new Float32Array(p.count*3),color=new THREE.Color(),normal=new THREE.Vector3();
  for(let i=0;i<p.count;i++){const wx=p.getX(i)+cx,wz=p.getZ(i)+cz,x=wx/SCALE+world.width/2,y=wz/SCALE+world.height/2,hit=pathDistance(world,x,y),n=noise(x/120,y/120,world.seed);p.setXYZ(i,wx,height(world,x,y),wz);color.setRGB(.29+n*.22,.40+n*.22,.27+n*.19);const path=clamp(1-hit/27,0,1);color.lerp(new THREE.Color(.48,.39,.28),path*.72);if(insideBuilding(world,x,y))color.setRGB(.29,.31,.25);colors.set([color.r,color.g,color.b],i*3);const e=5;normal.set((height(world,x-e,y)-height(world,x+e,y))/(2*e*SCALE),1,(height(world,x,y-e)-height(world,x,y+e))/(2*e*SCALE)).normalize();normals.set(normal.toArray(),i*3);geo.attributes.uv.setXY(i,(wx+width/2)/width,(depth/2-wz)/depth);}
  geo.setAttribute('color',new THREE.BufferAttribute(colors,3));geo.setAttribute('normal',new THREE.BufferAttribute(normals,3));geo.computeBoundingSphere();return geo;
 }
 for(let x=-width/2;x<width/2-.01;x+=size)for(let z=-depth/2;z<depth/2-.01;z+=size){const w=Math.min(size,width/2-x),d=Math.min(size,depth/2-z),cx=x+w/2,cz=z+d/2,geo=chunk(cx,cz,w,d,12),low=chunk(cx,cz,w,d,6),mesh=new THREE.Mesh(geo,terrainMaterial);mesh.receiveShadow=true;mesh.userData.role='terrain';mesh.userData.nativeGeometry=geo;mesh.userData.lowGeometry=low;mesh.userData.nativeMaterial=terrainMaterial;terrain.add(mesh);}
 // The playable heightfield used to end abruptly within the camera frustum,
 // exposing bright sky below the forest. Continue the same seeded elevation
 // outside the simulation rectangle; this decorative terrain is deliberately
 // a sibling of the raycast group, so it cannot extend movement or aiming.
 const apron=new THREE.Group();apron.name='forest-horizon-apron';group.add(apron);
 const pad=48;
 // Reflect edge texels beyond the map instead of smearing one border pixel.
 // Interior UVs remain unchanged; the same material and elevation meet at the seam.
 terrainMaterial.map.wrapS=terrainMaterial.map.wrapT=THREE.MirroredRepeatWrapping;
 terrainMaterial.map.needsUpdate=true;
 const edges=extent=>{const a=[-extent/2];for(let v=-extent/2+size;v<extent/2-.01;v+=size)a.push(v);a.push(extent/2);return [a[0]-pad,...a,a[a.length-1]+pad];};
 const xs=edges(width),zs=edges(depth),highParts=[],lowParts=[];
 for(let i=0;i<xs.length-1;i++)for(let j=0;j<zs.length-1;j++){
  if(i>0&&i<xs.length-2&&j>0&&j<zs.length-2)continue;
  const w=xs[i+1]-xs[i],d=zs[j+1]-zs[j],cx=xs[i]+w/2,cz=zs[j]+d/2;
  for(const [parts,segments] of [[highParts,12],[lowParts,6]]){
   const geo=chunk(cx,cz,w,d,segments),unindexed=geo.toNonIndexed();geo.dispose();parts.push(unindexed);
  }
 }
 const high=merge(highParts),low=merge(lowParts),backdrop=new THREE.Mesh(high,terrainMaterial);
 backdrop.name='horizon-heightfield';backdrop.receiveShadow=true;backdrop.castShadow=false;
 backdrop.userData.nativeGeometry=high;backdrop.userData.lowGeometry=low;apron.add(backdrop);
 return terrain;
}
// Decorative deadfall, aligned to both triangulated terrain LODs. A branch
// remains a small ground object; it never becomes a collider or runtime spawn.
export function renderedTerrainHeight(world,x,y,segments){
 const axis=(p,extent)=>{
  const metre=clamp(p,0,extent)*SCALE,total=extent*SCALE;
  const start=Math.min(Math.floor(metre/16)*16,Math.floor((total-1e-7)/16)*16);
  const step=Math.min(16,total-start)/segments,i=Math.min(segments-1,Math.floor((metre-start)/step));
  return [(start+i*step)/SCALE,(start+(i+1)*step)/SCALE,clamp((metre-start-i*step)/step,0,1)];
 };
 const [x0,x1,u]=axis(x,world.width),[y0,y1,v]=axis(y,world.height);
 const a=height(world,x0,y0),b=height(world,x1,y0),c=height(world,x0,y1),d=height(world,x1,y1);
 return u+v<=1?a+(b-a)*u+(c-a)*v:d+(c-d)*(1-u)+(b-d)*(1-v);
}
export function forestDebrisPlacements(world){
 const items=[],r=random(world.seed+98231);
 for(const tree of world.trees||[]){
  const angle=r()*TAU,distance=36+r()*26,yaw=r()*TAU,length=.95+r()*.62;
  if(r()>.55)continue;
  const x=tree.x+Math.cos(angle)*distance,y=tree.y+Math.sin(angle)*distance;
  const dx=Math.cos(yaw)*length/(2*SCALE),dy=Math.sin(yaw)*length/(2*SCALE),margin=length/(2*SCALE)+12;
  if(x<margin||y<margin||x>world.width-margin||y>world.height-margin||insideBuilding(world,x,y,margin)||pathDistance(world,x,y)<margin)continue;
  if((world.clearings||[]).some(c=>Math.hypot(x-c.x,y-c.y)<c.r+margin))continue;
  if((world.trees||[]).some(t=>Math.hypot(x-t.x,y-t.y)<t.r+margin)||items.some(t=>Math.hypot(x-t.x,y-t.y)<45))continue;
  const samples=[[-1],[0],[1]].map(([t])=>{
   const xx=x+dx*t,yy=y+dy*t;
   return [renderedTerrainHeight(world,xx,yy,12),renderedTerrainHeight(world,xx,yy,6)];
  });
  // Reject a steep or non-planar patch rather than showing hovering litter
  // when switching quality. The thick end stays partially embedded.
  if(samples.some(([a,b])=>Math.abs(a-b)>.075))continue;
  const [a,c,b]=samples.map(s=>(s[0]+s[1])*.5);
  if(Math.abs(b-a)>.22*length||Math.abs(c-(a+b)*.5)>.035)continue;
  items.push({x,y,yaw,length,base:(a+b)*.5+.038,rise:b-a,shade:r()});
  if(items.length===180)break;
 }
 return items;
}
function makeForestDebris(group,world,mats){
 const items=forestDebrisPlacements(world);if(!items.length)return;
 const parts=[];
 const beam=(a,b,r1,r2)=>{
  const av=new THREE.Vector3(...a),bv=new THREE.Vector3(...b),delta=bv.clone().sub(av);
  const g=new THREE.CylinderGeometry(r2,r1,delta.length(),5,1,false);
  const q=new THREE.Quaternion().setFromUnitVectors(Y_AXIS,delta.normalize());
  parts.push(transformed(g,new THREE.Matrix4().compose(av.add(bv).multiplyScalar(.5),q,new THREE.Vector3(1,1,1))));g.dispose();
 };
 beam([-.5,0,0],[.5,0,0],.073,.032);
 beam([-.12,0,0],[.14,.045,.22],.037,.012);
 beam([.08,0,0],[.31,.042,-.17],.031,.010);
 const geometry=merge(parts),axis=new THREE.Vector3(1,0,0);
 const placements=items.map(t=>{
  const direction=new THREE.Vector3(Math.cos(t.yaw)*t.length,t.rise,Math.sin(t.yaw)*t.length);
  const q=new THREE.Quaternion().setFromUnitVectors(axis,direction.clone().normalize());
  return{matrix:new THREE.Matrix4().compose(new THREE.Vector3((t.x-world.width/2)*SCALE,t.base,(t.y-world.height/2)*SCALE),q,new THREE.Vector3(direction.length(),1,1)),color:t.shade<.35?0xd6c9b3:t.shade<.7?0xf1e7d5:0xffffff};
 });
 // One additional instanced draw, no shadow pass, same geometry at both tiers.
 const mesh=instance(group,geometry,mats.bark,placements,false);mesh.name='forest-deadfall';mesh.receiveShadow=true;
}
function vegetation(group,world,mats,wind){const r=random(world.seed+441),grass=[],ferns=[],pebbles=[],twigs=[],puddles=[];const blades=[];for(let j=0;j<7;j++){const a=j*2.4,x=Math.cos(a)*.1,z=Math.sin(a)*.1,h=.17+r()*.24,w=.025+r()*.022;const geom=new THREE.BufferGeometry();geom.setAttribute('position',new THREE.Float32BufferAttribute([x-w,0,z,x+w,0,z,x+Math.sin(a)*.15,h,z+Math.cos(a)*.12],3));geom.setAttribute('uv',new THREE.Float32BufferAttribute([0,0,1,0,.5,1],2));geom.computeVertexNormals();blades.push(geom);}const grassGeo=merge(blades),grassMat=windMaterial(new THREE.MeshLambertMaterial({color:0x87aa60,side:THREE.DoubleSide}),.07);wind.push(grassMat.userData.windUniform);const fernParts=[];for(let stem=0;stem<6;stem++){const a=stem*TAU/6,len=.36+r()*.24;for(let i=1;i<12;i++){const t=i/12,xx=Math.sin(a)*len*t,zz=Math.cos(a)*len*t,yy=Math.sin(t*PI*.78)*.3,w=(1-t)*.15;for(const side of[-1,1]){const geo=new THREE.BufferGeometry(),dx=Math.cos(a)*w*side,dz=-Math.sin(a)*w*side;geo.setAttribute('position',new THREE.Float32BufferAttribute([xx,yy,zz,xx+dx+Math.sin(a)*.035,yy-.015,zz+dz+Math.cos(a)*.035,xx+Math.sin(a)*.035,yy+.012,zz+Math.cos(a)*.035],3));geo.setAttribute('uv',new THREE.Float32BufferAttribute([0,0,1,0,.5,1],2));geo.computeVertexNormals();fernParts.push(geo);}}}const fernGeo=merge(fernParts),fernMat=windMaterial(new THREE.MeshLambertMaterial({color:0x75a573,side:THREE.DoubleSide}),.035);wind.push(fernMat.userData.windUniform);
 for(let i=0;i<7200;i++){const x=20+r()*(world.width-40),y=20+r()*(world.height-40),path=pathDistance(world,x,y),b=insideBuilding(world,x,y,15);if(b||path<-7||r()>.64||noise(x/95,y/95,world.seed)<.38)continue;const p=position(world,x,y),s=.45+r()*.8;grass.push({matrix:matrix(p.x,p.y,p.z,s,s,s,0,r()*TAU,0),color:new THREE.Color([0xf3e5a7,0xc1dea0,0xa0cba2,0xe0dda0][Math.floor(r()*4)])});if(i%8===0&&path>12)ferns.push({matrix:matrix(p.x,p.y+.015,p.z,.65+r()*.6,.8+r()*.4,.65+r()*.6,0,r()*TAU,0)});if(i%15===0)pebbles.push({matrix:matrix(p.x,p.y-.015,p.z,.1+r()*.14,.07+r()*.1,.1+r()*.2,0,r()*TAU,0)});}
 for(let i=0;i<100;i++){const x=r()*world.width,y=r()*world.height;if(insideBuilding(world,x,y,10)||pathDistance(world,x,y)>35)continue;const p=position(world,x,y);puddles.push({matrix:matrix(p.x,p.y+.014,p.z,.35+r()*.8,1,.2+r()*.45,0,r()*TAU,0)});}for(const m of chunkedInstances(group,grassGeo,grassMat,grass,false,22))m.userData.lowDensity=.38;for(const m of chunkedInstances(group,fernGeo,fernMat,ferns,false,25))m.userData.lowDensity=.35;for(const m of chunkedInstances(group,GEO.ico.clone(),mats.stone,pebbles,false,24))m.userData.lowDensity=.4;const puddle=new THREE.CircleGeometry(1,15);puddle.rotateX(-PI/2);chunkedInstances(group,puddle,mats.wet,puddles,false,26);}
function buildCabin(group,world,b,mats){const cabin=new THREE.Group(),roof=new THREE.Group(),walls=new THREE.Group(),x=(b.x-world.width/2)*SCALE,z=(b.y-world.height/2)*SCALE,W=b.w*SCALE,D=b.h*SCALE,f=(b.foundationHeight??height(world,b.x+b.w/2,b.y+b.h/2))+.12;const batch=new Batch(cabin),wallBatch=new Batch(walls),roofBatch=new Batch(roof);cabin.position.set(x,f,z);group.add(cabin);cabin.add(walls,roof);/* Stone foundation ends at the underside of the 90 mm deck, not its visible top. Keep the deck/actor datum unchanged; overlapping top faces caused depth fighting. */batch.box(mats.stone,W/2,-.295,D/2,W+.12,.41,D+.12);for(let k=0;k<Math.ceil(W/.22);k++)batch.box(k%7===0?mats.woodLight:mats.wood,(k+.5)*W/Math.ceil(W/.22),-.045,D/2,W/Math.ceil(W/.22)-.012,.09,D);const doorX=(b.door.x-b.x)*SCALE,doorW=b.door.w*SCALE,wallH=2.6;const panel=(cx,cz,w,d,window=false,front=false)=>{const side=w<d,span=side?d:w,count=Math.ceil(span/.21);for(let i=0;i<count;i++){const t=(i+.5)*span/count-span/2,xx=cx+(side?0:t),zz=cz+(side?t:0);if(window&&Math.abs(t)<.75){wallBatch.box(mats.wood,xx,.48,zz,side?.15:span/count-.013,.96,side?span/count-.013:.15);wallBatch.box(mats.wood,xx,2.32,zz,side?.15:span/count-.013,.56,side?span/count-.013:.15);}else wallBatch.box(mats.wood,xx,wallH/2,zz,side?.15:span/count-.013,wallH,side?span/count-.013:.15);}if(window){const yy=1.52;wallBatch.box(mats.woodLight,cx,1.02,cz,side?.23:1.65,.12,side?1.65:.23);wallBatch.box(mats.woodLight,cx,2.04,cz,side?.23:1.65,.12,side?1.65:.23);for(const off of[-.79,0,.79])wallBatch.box(mats.woodLight,cx+(side?0:off),yy,cz+(side?off:0),side?.2:.065,1.04,side?.065:.2);wallBatch.box(mats.glass,cx,yy,cz,side?.025:1.5,.9,side?1.5:.025);}};
 panel(W/2,0,W,.18,true);panel(0,D/2,.18,D,true);panel(W,D/2,.18,D,true);panel(doorX/2,D,doorX,.18);panel((doorX+doorW+W)/2,D,W-doorX-doorW,.18);batch.box(mats.woodLight,W/2,2.62,D/2,W+.22,.2,D+.22); // top band replaced by open beams below
 // Remove opaque horizontal band interior: an open timber ring, not a ceiling.
 const ringParts=batch.parts.get(mats.woodLight);ringParts.pop().dispose();
 for(const cx of[0,W])batch.box(mats.woodLight,cx,2.58,D/2,.18,.2,D+.2);for(const zz of[0,D])batch.box(mats.woodLight,W/2,2.58,zz,W+.2,.2,.18);
 for(const [cx,zz]of[[0,0],[W,0],[0,D],[W,D]])batch.box(mats.woodLight,cx,1.32,zz,.24,2.72,.24);
 const door=new THREE.Group();door.position.set(doorX,0,D);const doorBatch=new Batch(door);for(let j=0;j<9;j++)doorBatch.box(mats.woodLight,(j+.5)*doorW/9,1.17,0,doorW/9-.015,2.34,.13);doorBatch.box(mats.iron,doorW*.5,.42,.08,doorW*.9,.09,.04);doorBatch.box(mats.iron,doorW*.5,1.92,.08,doorW*.9,.09,.04);doorBatch.sphere(mats.brass,doorW-.17,1.12,-.11,.05,.05,.05);doorBatch.finish(true);cabin.add(door);batch.box(mats.wood,W/2,-.025,D+.48,3.6,.15,1.1);for(const cx of[doorX-.2,doorX+doorW+.2])batch.box(mats.woodLight,cx,1.26,D+.43,.15,2.65,.15);batch.box(mats.roof,doorX+doorW/2,2.64,D+.38,doorW+.8,.13,1.28,-.05);for(let i=0;i<3;i++)batch.box(mats.stone,doorX+doorW/2,-.08-i*.08,D+.94+i*.22,doorW+.24,.16,.26);
 const rise=1.75,half=W/2+.38,slope=Math.atan2(rise,half),length=Math.hypot(half,rise);for(const sign of[-1,1]){const center=W/2+sign*half/2,rot=-sign*slope;for(let row=0;row<12;row++){const along=(row+.5)/12,xx=W/2+sign*(half*along),yy=2.66+rise*(1-along);for(let col=0;col<Math.ceil((D+.8)/.48);col++)roofBatch.box((col+row)%9===0?mats.moss:mats.roof,xx,yy,-.35+(col+.5)*.48,length/12+.08,.08,.47,0,0,rot);}}
 for(let k=0;k<6;k++){const zz=-.2+k*(D+.4)/5;roofBatch.beam(mats.woodLight,[-.25,2.63,zz],[W/2,4.39,zz],.075);roofBatch.beam(mats.woodLight,[W+.25,2.63,zz],[W/2,4.39,zz],.075);}roofBatch.box(mats.iron,W/2,4.45,D/2,.19,.12,D+.9);const roofMeshes=roofBatch.finish(true);for(const mesh of roofMeshes){mesh.material=mesh.material.clone();mesh.material.transparent=true;mesh.material.opacity=1;}batch.finish(true);const wallMeshes=wallBatch.finish(true);for(const mesh of wallMeshes){mesh.material=mesh.material.clone();mesh.material.clipShadows=false;}return{group:cabin,roof,roofMeshes,wallMeshes,door,bounds:b,deckHeight:f,cutPlanes:[new THREE.Plane(new THREE.Vector3(0,-1,0),f+1.1)],cutaway:false,fade:1};}
function propGeometry(type,mats,seed=0){const group=new THREE.Group(),batch=new Batch(group),r=random(seed);const box=(m,x,y,z,w,h,d,rx=0,ry=0,rz=0)=>batch.box(mats[m]||m,x,y,z,w,h,d,rx,ry,rz),ball=(m,x,y,z,w,h,d)=>batch.sphere(mats[m]||m,x,y,z,w,h,d),beam=(m,a,b,r1=.04,r2=r1)=>batch.beam(mats[m]||m,a,b,r1,r2);const cyl=(m,x,y,z,rad,h,rx=0,rz=0)=>batch.add(GEO.cylinder,mats[m]||m,x,y,z,rad,h,rad,rx,0,rz);const wheel=(x,y,z,rad=.45)=>{const tor=new THREE.TorusGeometry(rad*.73,rad*.27,7,14);batch.add(tor,mats.rubber,x,y,z,1,1,1,0,PI/2,0);tor.dispose();cyl('iron',x,y,z,rad*.49,.2,0,PI/2);};
 switch(type){
 case'generator':{
 box('iron',0,.17,0,1.4,.18,.9);for(const x of[-.63,.63])for(const z of[-.37,.37])beam('iron',[x,.14,z],[x,.96,z],.045);for(const z of[-.37,.37])for(const y of[.18,.95])beam('iron',[-.63,y,z],[.63,y,z],.045);box('paint',-.2,.6,0,.66,.6,.6);cyl('iron',.38,.54,0,.27,.48,0,PI/2);for(let k=0;k<8;k++)box('black',.638,.36+k*.047,0,.025,.018,.35);box('red',-.22,.99,0,.75,.25,.61);cyl('black',-.22,1.14,0,.075,.06);beam('rust',[-.4,.5,-.28],[-.45,1.4,-.28],.045);cyl('black',-.45,1.4,-.28,.065,.15);box('brass',-.22,.62,.32,.25,.16,.04);box('black',-.22,.62,.345,.17,.09,.025);for(let k=0;k<3;k++)ball('brass',.03+k*.13,.6,.34,.035,.035,.025);break;}
 case'radio':{
 box('paint',0,1.12,0,.92,.44,.44);box('black',-.21,1.13,.228,.38,.3,.02);for(let k=0;k<7;k++)box('iron',-.21,1.01+k*.04,.243,.34,.012,.015);box('screen',.21,1.22,.231,.28,.11,.018);for(const x of[.12,.31])cyl('black',x,1.05,.255,.048,.045,PI/2);beam('iron',[-.32,1.34,0],[-.51,2.35,-.08],.013,.006);box('iron',0,1.42,0,.45,.04,.05);for(const x of[-.22,.22])box('iron',x,1.38,0,.035,.11,.05);break;}
 case'table':box('woodLight',0,.83,0,2.85,.14,1.12);for(const x of[-1.24,1.24])for(const z of[-.43,.43])box('wood',x,.41,z,.14,.82,.14);box('paper',-.66,.914,.1,.52,.012,.35,0,.23);box('black',.91,.965,.2,.17,.12,.15);break;
 case'bed':for(const z of[-.36,.36])beam('iron',[-1.27,.38,z],[1.27,.38,z],.045);for(const x of[-1.25,1.25])for(const z of[-.36,.36])beam('iron',[x,0,z],[x,x<0?.8:.5,z],.035);box('paper',0,.44,0,2.46,.2,.85);box('cloth',.2,.565,0,1.9,.09,.87);ball('paper',-1,.6,0,.32,.09,.32);for(let k=0;k<6;k++)box('wood',.02+k*.3,.616,0,.025,.005,.86);break;
 case'stove':cyl('iron',0,.48,0,.4,.73);for(const x of[-.25,.25])for(const z of[-.25,.25])box('iron',x,.12,z,.07,.3,.07);box('black',0,.44,.38,.43,.38,.06);box('ember',0,.44,.416,.33,.22,.02);for(const x of[-.11,0,.11])box('iron',x,.44,.44,.025,.29,.025);cyl('iron',0,.89,0,.43,.08);cyl('black',-.11,2.02,-.12,.11,2.26);break;
 case'shelf':for(const x of[-.59,.59])box('wood',x,.9,0,.12,1.8,.48);for(const y of[.1,.66,1.22,1.77])box('woodLight',0,y,0,1.24,.08,.5);for(let j=0;j<11;j++){const x=-.48+(j%5)*.23,y=j<5?.85:1.41;cyl(j%2?'rust':'paint',x,y,.04,.075,.26);};break;
 case'chair':box('woodLight',0,.49,0,.56,.09,.55);for(const x of[-.23,.23])for(const z of[-.22,.22])box('wood',x,z<0?.59:.24,z,.065,z<0?1.18:.48,.065);for(const y of[.81,1.04])box('woodLight',0,y,-.23,.49,.13,.06);break;
 case'rug':box('cloth',0,.012,0,2.5,.025,1.9);for(const x of[-1.2,1.2])box('rust',x,.027,0,.055,.004,1.8);for(let j=0;j<9;j++)box('woodLight',0,.028,-.8+j*.2,2.32,.004,.025);break;
 case'crate':for(let j=0;j<5;j++){for(const z of[-.48,.48])box('wood',0,.12+j*.2,z,1.02,.19,.065);for(const x of[-.48,.48])box('wood',x,.12+j*.2,0,.065,.19,.96);}for(const x of[-.35,.35]){box('iron',x,.5,.519,.045,.98,.025);box('iron',x,.5,-.519,.045,.98,.025);}box('woodLight',0,1.02,0,1.05,.08,1.05);break;
 case'barrel':cyl('rust',0,.56,0,.4,1.1);for(const y of[.13,.57,1.02])cyl('iron',0,y,0,.415,.04);cyl('iron',.19,1.12,.1,.055,.025);break;
 case'tire':wheel(0,.28,0,.5);group.rotation.z=PI/2;break;
 case'truck':{
 box('rust',0,.65,0,4.4,.24,1.82);box('paint',-1.3,1.08,0,1.7,.83,1.72);box('paint',-.75,1.62,0,1.38,1.06,1.72);box('glass',-.74,1.85,.878,.95,.42,.025);box('glass',-.74,1.85,-.878,.95,.42,.025);box('glass',-1.47,1.82,0,.025,.45,1.52);box('black',-1.5,1.48,0,.05,.05,1.6);box('iron',-2.21,.81,0,.11,.16,1.9);for(const z of[-.61,.61])box('paper',-2.21,1.14,z,.06,.2,.29);for(const x of[-1.45,1.43])for(const z of[-.96,.96])wheel(x,.53,z,.48);for(const z of[-.85,.85])for(let k=0;k<4;k++)box('wood',1.06,.95+k*.19,z,2.4,.16,.07);for(const x of[.08,1.18,2.21])for(const z of[-.87,.87])box('rust',x,1.19,z,.1,1.15,.08);box('wood',2.22,1.2,0,.1,.9,1.7);for(let k=0;k<4;k++)box('wood',.8+k*.28,1.21,0,.24,.4,1.47,0,(r()-.5)*.3);group.rotation.z=.17;break;}
 case'tent':{
 const shape=new THREE.BufferGeometry();shape.setAttribute('position',new THREE.Float32BufferAttribute([-1.65,0,-1.25,0,1.75,-1.25,-1.65,0,1.25,0,1.75,-1.25,0,1.75,1.25,-1.65,0,1.25,0,1.75,-1.25,1.65,0,-1.25,0,1.75,1.25,1.65,0,-1.25,1.65,0,1.25,0,1.75,1.25],3));shape.setAttribute('uv',new THREE.Float32BufferAttribute([0,0,1,0,0,1,1,0,1,1,0,1,0,0,1,0,0,1,1,0,1,1,0,1],2));shape.computeVertexNormals();const fabric=mats.cloth.clone();fabric.side=THREE.DoubleSide;batch.add(shape,fabric,0,0,0);shape.dispose();for(const z of[-1.25,1.25]){beam('iron',[0,0,z],[0,1.75,z],.025);for(const x of[-1.65,1.65])beam('cloth',[x,.02,z],[x*1.3,.01,z*1.3],.012);}beam('iron',[0,1.75,-1.3],[0,1.75,1.3],.025);box('black',0,.02,0,2.7,.025,2.4);break;}
 case'campfire':for(let i=0;i<11;i++){const a=i*TAU/11;ball('stone',Math.cos(a)*.63,.11,Math.sin(a)*.63,.18,.14,.16);}for(let i=0;i<4;i++){const a=i*PI/4;beam('black',[-Math.cos(a)*.5,.09,-Math.sin(a)*.5],[Math.cos(a)*.5,.12,Math.sin(a)*.5],.08);}for(let i=0;i<8;i++)ball('ember',(r()-.5)*.5,.12,(r()-.5)*.5,.04,.035,.035);break;
 case'well':{const outer=new THREE.TorusGeometry(.76,.18,8,18);batch.add(outer,mats.stone,0,.72,0,1,1,1,PI/2);outer.dispose();for(let k=0;k<3;k++)for(let j=0;j<12;j++){const a=j*TAU/12+(k%2)*.25;box('stone',Math.sin(a)*.75,.13+k*.22,Math.cos(a)*.75,.35,.21,.24,0,a);}for(const x of[-.88,.88])box('wood',x,1.2,0,.13,2.4,.14);beam('wood',[-.95,2.37,0],[.95,2.37,0],.09);beam('cloth',[0,2.34,0],[0,.42,0],.012);cyl('black',0,.3,0,.56,.02);break;}
 case'woodpile':for(let row=0;row<4;row++)for(let i=0;i<6-row;i++){const x=(i-(5-row)/2)*.27;beam('bark',[x,.14+row*.24,-.62],[x,.14+row*.24,.62],.135,.13);cyl('woodLight',x,.14+row*.24,.63,.11,.015,PI/2);}break;
 case'shrine':for(let i=0;i<3;i++)box('stone',0,.15+i*.18,0,1.75-i*.23,.22,1.45-i*.21);box('stone',0,1.15,-.25,.56,1.25,.4);beam('bone',[-.65,1.5,-.25],[.65,1.5,-.25],.09);for(const x of[-.5,.5])cyl('paper',x,.78,.35,.06,.23);break;
 case'gate':for(const x of[-2.6,2.6]){box('wood',x,1.65,0,.24,3.3,.24);for(const z of[-.5,.5])beam('wood',[x,.1,z],[x,2.2,0],.07);}beam('wood',[-2.75,3.19,0],[2.75,3.19,0],.13);box('woodLight',0,2.74,0,2.5,.55,.12);for(const x of[-1.1,-.55,0,.55,1.1])box('black',x,2.75,.07,.23,.06,.01);beam('iron',[-2.6,.9,0],[1.9,.9,0],.045);break;
 case'sign':box('wood',0,.9,0,.14,1.8,.14);box('woodLight',0,1.7,0,1.26,.44,.11);for(let i=0;i<4;i++)box('black',-.42+i*.24,1.73,.061,.13,.035,.008);break;
 case'rock':{const geo=GEO.ico.clone(),a=geo.attributes.position;for(let i=0;i<a.count;i++){const n=.8+hash(i,seed)*.35;a.setXYZ(i,a.getX(i)*n,a.getY(i)*n,a.getZ(i)*n);}geo.computeVertexNormals();batch.add(geo,mats.stone,0,.22,0,1,.65,.85);batch.add(geo,mats.moss,0,.41,0,.89,.41,.78);geo.dispose();break;}
 }
 batch.finish(['generator','truck','tent','gate','shelf','well'].includes(type));return group;}
function applyEnvironmentQuality(group,options={}){
 QUALITY.software=!!options.software;const textures=new Set(),seen=new Set(Object.values(materials())),cache=group.userData.lambertMaterials||(group.userData.lambertMaterials=new Map());
 group.traverse(o=>{if(!o.isMesh)return;const data=o.userData,original=data.nativeMaterial||o.material;
  if(!original.isMeshLambertMaterial&&(data.role||(original.metalness<.2&&original.roughness>.5))){data.nativeMaterial=original;if(QUALITY.software){let replacement=cache.get(original);if(!replacement){replacement=new THREE.MeshLambertMaterial({color:original.color,map:original.map,emissive:original.emissive,emissiveMap:original.emissiveMap,emissiveIntensity:original.emissiveIntensity,clippingPlanes:original.clippingPlanes,clipShadows:original.clipShadows,depthWrite:original.depthWrite,transparent:original.transparent,opacity:original.opacity,alphaTest:original.alphaTest,side:original.side,vertexColors:original.vertexColors,fog:original.fog});replacement.onBeforeCompile=original.onBeforeCompile;replacement.customProgramCacheKey=original.customProgramCacheKey;cache.set(original,replacement);if(!LAMBERT_PROXIES.has(original))LAMBERT_PROXIES.set(original,new Set());LAMBERT_PROXIES.get(original).add(replacement);}replacement.opacity=o.material.opacity;replacement.clippingPlanes=o.material.clippingPlanes;replacement.depthWrite=o.material.depthWrite;o.material=replacement;}else{original.opacity=o.material.opacity;original.clippingPlanes=o.material.clippingPlanes;original.depthWrite=o.material.depthWrite;o.material=original;}}
  if(data.nativeGeometry){const desired=QUALITY.software&&data.lowGeometry?data.lowGeometry:data.nativeGeometry;if(o.geometry!==desired){o.geometry=desired;if(o.isInstancedMesh){o.boundingSphere=null;o.computeBoundingSphere();}}}
  if(o.isInstancedMesh&&data.nativeCount){const count=QUALITY.software&&data.lowDensity?Math.max(1,Math.ceil(data.nativeCount*data.lowDensity)):data.nativeCount;if(count!==o.count){o.count=count;o.boundingSphere=null;o.computeBoundingSphere();}}
  for(const material of(Array.isArray(o.material)?o.material:[o.material]))seen.add(material);
 });
 for(const material of seen)for(const key of['map','normalMap','roughnessMap','metalnessMap','emissiveMap','alphaMap','bumpMap','aoMap'])if(material[key])textures.add(material[key]);
 for(const texture of textures){const value=1;if(texture.anisotropy!==value){texture.anisotropy=value;texture.needsUpdate=true;}}
}
function disposeOwned(group){const protectedGeometry=new Set(Object.values(GEO)),protectedMaterials=new Set(Object.values(materials())),protectedTextures=new Set(),disposeMaterials=new Set(),disposeTextures=new Set(),geometries=new Set();for(const material of protectedMaterials)for(const key of['map','normalMap','roughnessMap','metalnessMap','emissiveMap','alphaMap','bumpMap','aoMap'])if(material[key])protectedTextures.add(material[key]);group.traverse(o=>{for(const geo of[o.geometry,o.userData.nativeGeometry,o.userData.lowGeometry])if(geo&&!protectedGeometry.has(geo))geometries.add(geo);for(const material of[...(o.material?(Array.isArray(o.material)?o.material:[o.material]):[]),o.userData.nativeMaterial])if(material&&!protectedMaterials.has(material))disposeMaterials.add(material);});for(const[source,proxy]of group.userData.lambertMaterials||[]){LAMBERT_PROXIES.get(source)?.delete(proxy);if(LAMBERT_PROXIES.get(source)?.size===0)LAMBERT_PROXIES.delete(source);disposeMaterials.add(proxy);}for(const geo of geometries)geo.dispose();for(const material of disposeMaterials){for(const key of['map','normalMap','roughnessMap','metalnessMap','emissiveMap','alphaMap','bumpMap','aoMap'])if(material[key]&&!protectedTextures.has(material[key]))disposeTextures.add(material[key]);material.dispose();}for(const texture of disposeTextures)texture.dispose();group.removeFromParent();}
export function buildEnvironment(scene,world){const group=new THREE.Group();group.name='runtime-forest';const mats=materials(),wind=[],cabins=[],moving=[];const terrain=groundMesh(group,world,mats),leaf=makeForest(group,world,mats,wind),canopy={enabled:true,active:false};makeForestDebris(group,world,mats);vegetation(group,world,mats,wind);for(const b of world.buildings||[])cabins.push(buildCabin(group,world,b,mats));const staticBatches=new Map();for(let i=0;i<(world.props||[]).length;i++){const p=world.props[i],asset=propGeometry(p.type,mats,world.seed+i*31),v=position(world,p.x,p.y);asset.position.set(v.x,propsHeight(world,p.x,p.y),v.z);asset.rotation.y=-(p.angle||0);if(p.type==='rock'){const size=(p.r||18)*SCALE;asset.scale.set(size,size,size);}asset.name=p.id||p.type;asset.updateMatrixWorld(true);if(['radio','generator'].includes(p.type)){group.add(asset);moving.push({asset,prop:p});}else{const key=Math.floor(v.x/16)+','+Math.floor(v.z/16);if(!staticBatches.has(key))staticBatches.set(key,new Batch(group));const staticBatch=staticBatches.get(key);asset.traverse(obj=>{if(!obj.isMesh)return;const list=staticBatch.parts.get(obj.material)||[];list.push(transformed(obj.geometry,obj.matrixWorld));staticBatch.parts.set(obj.material,list);});asset.traverse(obj=>{if(obj.isMesh)obj.geometry.dispose();});}}for(const batch of staticBatches.values())batch.finish(true);if(scene)scene.add(group);const cells=[];group.traverse(o=>{if(o.userData.forestCell)cells.push(o);});let doorAngle=0;return{group,terrain,cabins,canopy,setQuality:options=>applyEnvironmentQuality(group,options),update(dt,time,state,player,camera){for(const u of wind)u.value=time;const center=player?position(world,player.x,player.y):new THREE.Vector3();canopy.active=!!(canopy.enabled&&player&&player.alive!==false&&!player.extracted&&camera);leaf.stencilWrite=canopy.active;for(const cell of cells){const c=cell.userData.forestCell;cell.visible=Math.hypot(c.x-center.x,c.z-center.z)<(QUALITY.software?c.lowRange:c.range)+12.8;}for(const c of cabins){const b=c.bounds,inside=player&&player.x>b.x-14&&player.x<b.x+b.w+14&&player.y>b.y-14&&player.y<b.y+b.h+22,target=inside?0:1;c.fade=THREE.MathUtils.damp(c.fade,target,6,dt);c.roof.visible=c.fade>.02;for(const mesh of c.roofMeshes){mesh.material.opacity=c.fade;mesh.material.depthWrite=c.fade>.9;mesh.castShadow=c.fade>.6;}if(c.cutaway!==!!inside){c.cutaway=!!inside;for(const mesh of c.wallMeshes){mesh.material.clippingPlanes=inside?c.cutPlanes:null;mesh.material.needsUpdate=true;}}const targetAngle=state?.door?.hp<=0?-1.65:state?.door?.open?-PI*.55:0;c.door.rotation.y=THREE.MathUtils.damp(c.door.rotation.y,targetAngle,9,dt);c.door.visible=state?.door?.hp!==0;}for(const item of moving){if(item.prop.type==='generator'&&state?.progress?.generator)item.asset.rotation.z=Math.sin(time*75)*.0025;}},dispose(){disposeOwned(group);}};}
export function buildWorld(_THREE,world){const env=buildEnvironment(null,world);return{...env,update:(time,dt,state,player,camera)=>env.update(dt,time,state,player,camera)};}
function mesh(parent,geo,mat,x,y,z,sx=1,sy=1,sz=1,rx=0,ry=0,rz=0){const m=new THREE.Mesh(geo,mat);m.position.set(x,y,z);m.scale.set(sx,sy,sz);m.rotation.set(rx,ry,rz);m.castShadow=true;m.receiveShadow=true;parent.add(m);return m;}
function limb(parent,mat,x,y,z,length,radius,endMat=null){const pivot=new THREE.Group();pivot.position.set(x,y,z);parent.add(pivot);mesh(pivot,new THREE.CapsuleGeometry(radius,Math.max(.02,length-radius*2),4,7),mat,0,-length/2,0);if(endMat)mesh(pivot,GEO.sphere,endMat,0,-length,0,radius*.9,radius*.7,radius*.9);return pivot;}
// Analytic two-bone pose: the wrist target is the actual tool grip in torso space.
// The pole is an elbow/knee bend direction; no baked animation clip or motion-capture claim.
function solveTwoBone(upper,lower,target,upperLength,lowerLength,pole,blend=1){
 const a=upper.position.clone(),direction=target.clone().sub(a),d=clamp(direction.length(),.02,upperLength+lowerLength-.002);direction.normalize();
 const bend=pole.clone().addScaledVector(direction,-pole.dot(direction));if(bend.lengthSq()<1e-5)bend.set(1,0,0);bend.normalize();
 const along=(upperLength*upperLength-lowerLength*lowerLength+d*d)/(2*d),away=Math.sqrt(Math.max(0,upperLength*upperLength-along*along));
 const elbow=a.clone().addScaledVector(direction,along).addScaledVector(bend,away),down=new THREE.Vector3(0,-1,0);
 const upperQ=new THREE.Quaternion().setFromUnitVectors(down,elbow.clone().sub(a).normalize());
 const lowerQ=new THREE.Quaternion().setFromUnitVectors(down,target.clone().sub(elbow).normalize().applyQuaternion(upperQ.clone().invert()));
 upper.quaternion.slerp(upperQ,blend);lower.quaternion.slerp(lowerQ,blend);
}
function humanoid(palette={}){const mats=materials(),group=new THREE.Group(),body=new THREE.Group();group.add(body);const coat=new THREE.MeshLambertMaterial({...generatedSurface('cloth',palette.coat||0xe1ab62),color:0xffffff});const pants=new THREE.MeshLambertMaterial({...generatedSurface('cloth',0x3e5669)});const skin=new THREE.MeshLambertMaterial({color:palette.skin||0xe5bc90});const leather=new THREE.MeshLambertMaterial({color:0x416873});const scarf=new THREE.MeshLambertMaterial({color:0xb35d49});const torso=new THREE.Group();torso.position.y=1.11;body.add(torso);const points=[new THREE.Vector2(.29,-.27),new THREE.Vector2(.24,.03),new THREE.Vector2(.29,.27),new THREE.Vector2(.2,.33)];const torsoGeo=new THREE.LatheGeometry(points,8);mesh(torso,torsoGeo,coat,0,0,0,1,1,.74);mesh(torso,GEO.sphere,coat,0,-.26,-.015,.3,.16,.23);mesh(torso,GEO.box,mats.black,0,.03,.2,.025,.5,.018);for(const x of[-.16,.16])mesh(torso,GEO.box,mats.cloth,x,-.03,.19,.12,.15,.035);mesh(torso,GEO.box,mats.brass,0,-.13,.223,.045,.028,.014);mesh(torso,GEO.box,leather,0,.055,-.26,.43,.52,.22);mesh(torso,GEO.box,mats.woodLight,0,.27,-.275,.46,.11,.24);mesh(torso,GEO.box,mats.cloth,0,-.1,-.395,.28,.18,.06);mesh(torso,GEO.box,mats.brass,0,-.09,-.43,.05,.07,.018);for(const x of[-.2,.2])mesh(torso,GEO.box,mats.black,x,.12,.13,.04,.4,.055,0,0,x*.35);mesh(torso,GEO.box,mats.woodLight,0,.09,-.39,.13,.1,.035);const hood=new THREE.Group();hood.position.set(0,.4,0);torso.add(hood);mesh(hood,GEO.ico,skin,0,.04,.025,.195,.235,.185);mesh(hood,GEO.sphere,mats.cloth,0,.19,-.035,.208,.14,.202);mesh(hood,GEO.box,mats.cloth,0,.135,.07,.43,.07,.29);mesh(hood,GEO.box,mats.black,-.068,.047,.193,.027,.033,.013);mesh(hood,GEO.box,mats.black,.068,.047,.193,.027,.033,.013);mesh(hood,GEO.box,skin,0,.008,.203,.043,.043,.027);mesh(hood,GEO.box,scarf,0,-.15,.025,.33,.115,.29);mesh(hood,GEO.box,scarf,-.14,-.285,.17,.105,.29,.05);mesh(hood,GEO.box,mats.brass,.1,.18,.185,.055,.045,.025);const legs=[limb(body,pants,-.135,.87,0,.43,.105),limb(body,pants,.135,.87,0,.43,.105)];const shins=legs.map(l=>limb(l,pants,0,-.42,0,.37,.085));for(const shin of shins){mesh(shin,GEO.sphere,mats.rubber,0,-.4,.062,.11,.09,.18);mesh(shin,GEO.box,mats.black,0,-.47,.075,.21,.04,.32);}const arms=[limb(torso,coat,-.3,.23,0,.34,.095),limb(torso,coat,.3,.23,0,.34,.095)];const forearms=arms.map(l=>limb(l,coat,0,-.33,0,.3,.078,skin));const toolRoot=new THREE.Group();toolRoot.position.set(.1,-.05,.43);torso.add(toolRoot);const shotgun=new THREE.Group();const b=new Batch(shotgun);b.box(mats.wood,0,0,-.15,.09,.13,.46);b.box(mats.iron,0,.025,.23,.09,.09,.68);for(const x of[-.034,.034])b.beam(mats.black,[x,.06,.05],[x,.06,.69],.021);b.box(mats.wood,0,-.015,.22,.13,.08,.25);b.box(mats.iron,0,-.08,-.04,.04,.08,.12);b.finish(true);toolRoot.add(shotgun);const axe=new THREE.Group(),ab=new Batch(axe);ab.beam(mats.wood,[0,-.19,-.08],[0,.28,.42],.025);ab.box(mats.iron,.06,.25,.4,.3,.19,.06,0,0,-.3);ab.finish(true);toolRoot.add(axe);const flare=new THREE.Group();mesh(flare,new THREE.CylinderGeometry(.025,.025,.3,6),mats.red,0,0,.1,1,1,1,PI/2);mesh(flare,GEO.sphere,mats.ember,0,0,.27,.035,.035,.035);toolRoot.add(flare);return{group,body,torso,hood,legs,shins,arms,forearms,toolRoot,shotgun,axe,flare,phase:0,locomotion:0,front:1,side:0,lastX:null,lastY:null,update(p,dt,time){
 const safeDt=clamp(dt,0,.1),speed=Math.max(0,p._renderSpeed??(p._renderMoving?104:0)),move=clamp(speed/104,0,1.55),run=clamp((speed-110)/54,0,1),blend=1-Math.exp(-safeDt*15);
 this.locomotion=THREE.MathUtils.damp(this.locomotion,move,10,safeDt);
 if(this.lastX!==null&&Number.isFinite(p.x)&&Number.isFinite(p.y)){
  const dx=p.x-this.lastX,dz=p.y-this.lastY,d=Math.hypot(dx,dz);
  if(d>.02&&d<60){const angle=p.angle||0;this.front=THREE.MathUtils.damp(this.front,(dx*Math.cos(angle)+dz*Math.sin(angle))/d,10,safeDt);this.side=THREE.MathUtils.damp(this.side,(dx*Math.sin(angle)-dz*Math.cos(angle))/d,10,safeDt);}
 }
 if(Number.isFinite(p.x)){this.lastX=p.x;this.lastY=p.y;}
 const gait=Math.min(1,this.locomotion),frequency=1.65+run*.75;this.phase+=safeDt*TAU*frequency*gait;
 const weight=Math.sin(this.phase),bob=(1-Math.cos(this.phase*2))*.014*gait;
 body.position.set(-weight*.022*gait,bob+Math.sin(time*1.8)*.004*(1-gait),0);
 body.rotation.set(-.045*gait-.07*run,0,-weight*.025*gait);
 torso.rotation.set(.015*Math.sin(time*1.8),-weight*.035*gait,weight*.014*gait);
 const stride=(.21+.12*run)*gait;
 for(let i=0;i<2;i++){
  const f=((this.phase/TAU+i*.5)%1+1)%1,stance=.59;
  let travel,lift;
  if(f<stance){travel=1-2*f/stance;lift=0;}else{const t=(f-stance)/(1-stance),ease=t*t*(3-2*t);travel=-1+2*ease;lift=Math.sin(t*PI)*(.10+.08*run)*gait;}
  const side=i===0?-1:1,target=new THREE.Vector3(side*.135+travel*stride*this.side,.075+lift-bob,travel*stride*this.front);
  solveTwoBone(legs[i],shins[i],target,.42,.40,new THREE.Vector3(side*.04,0,.8),blend);
 }
 const weapon=p.weapon||'shotgun',reload=Math.max(0,p.reload||0),cooldown=Math.max(0,p.cooldown||0),breath=Math.sin(time*1.8)*.004;
 const targetPos=new THREE.Vector3(.10,.075+breath,.20),targetRot=new THREE.Euler(-.045,0,0),rightGrip=new THREE.Vector3(.035,-.075,-.055),leftGrip=new THREE.Vector3(-.025,-.03,.26);
 let action='carry';
 if(weapon==='shotgun'){
  const recoil=reload===0?Math.pow(clamp(cooldown/.68,0,1),9):0;
  targetPos.z-=recoil*.055;targetRot.x-=recoil*.17;torso.rotation.x-=recoil*.035;
  if(reload>0){
   action='reload';const progress=clamp(1-reload/1.8,0,1),shell=(progress*2)%1,reach=Math.sin(PI*clamp(shell/.82,0,1));
   targetPos.y=-.035;targetPos.z=.22;targetRot.set(-.35,-.20,-.12);
   // The support hand travels between belt ammunition and the breech twice.
   leftGrip.set(-.20+.17*reach,-.34+.31*reach,-.12+.15*reach);
  }else if(recoil>.01)action='recoil';
 }else if(weapon==='axe'){
  action=cooldown>0?'axe-strike':'axe-ready';
  const q=clamp(1-cooldown/.62,0,1),attack=cooldown>0;
  const swing=attack?(q<.12?-1.10-.18*(q/.12):q<.34?THREE.MathUtils.lerp(-1.28,.55,(q-.12)/.22):THREE.MathUtils.lerp(.55,-.55,Math.min(1,(q-.34)/.66))):-.55;
  targetPos.set(.08,.13+breath,.24);targetRot.set(swing,attack?-.32+Math.sin(q*PI)*.55:0,attack?.30-Math.sin(q*PI)*.75:.14);
  rightGrip.set(.02,-.13,-.01);leftGrip.set(-.02,.025,.14);torso.rotation.y+=attack?Math.sin(q*PI)*.13:0;
 }else{
  action=cooldown>0?'place-flare':'hold-flare';targetPos.set(.20,.02,.28);targetRot.set(-.25,0,.12);rightGrip.set(0,-.015,.02);leftGrip.set(-.36,-.27,-.15);
 }
 toolRoot.position.lerp(targetPos,blend);toolRoot.quaternion.slerp(new THREE.Quaternion().setFromEuler(targetRot),blend);toolRoot.updateMatrix();
 rightGrip.applyMatrix4(toolRoot.matrix);leftGrip.applyMatrix4(toolRoot.matrix);
 solveTwoBone(arms[1],forearms[1],rightGrip,.33,.30,new THREE.Vector3(.5,-.6,-.45),blend);
 solveTwoBone(arms[0],forearms[0],leftGrip,.33,.30,new THREE.Vector3(-.5,-.5,-.35),blend);
 hood.rotation.set(-.025*run,.025*Math.sin(time*.55),-.015*weight*gait);
 shotgun.visible=weapon==='shotgun';axe.visible=weapon==='axe';flare.visible=weapon==='flare';
 if(p.downed){body.rotation.z=THREE.MathUtils.damp(body.rotation.z,-PI/2,12,safeDt);body.position.y=.25;}
 body.visible=!p.extracted;
 group.userData.pose={action,locomotion:this.locomotion,phase:this.phase,run,grips:{right:rightGrip.toArray(),left:leftGrip.toArray()},solver:'analytic-two-bone-arms-and-legs'};
 }};}

function creature(kind,palette={}){const mats=materials(),group=new THREE.Group(),body=new THREE.Group();group.add(body);const skin=mats.bone.clone();skin.color.set(kind==='crawler'?0x70786d:0x71776a);const dark=mats.cloth.clone();dark.color.set(0x3a443d);const crawler=kind==='crawler',bodyY=crawler?.53:1.3;body.position.y=bodyY;mesh(body,GEO.sphere,skin,0,0,0,crawler?.3:.23,crawler?.24:.48,crawler?.55:.23);mesh(body,GEO.sphere,dark,0,.08,-.1,.24,crawler?.23:.43,.19);for(let i=0;i<5;i++)mesh(body,GEO.sphere,mats.bone,0,crawler?.2:.35-i*.13,crawler?-.28+i*.13:-.23,.055,.055,.07);const head=new THREE.Group();head.position.set(0,crawler?.06:.5,crawler?.49:.13);body.add(head);mesh(head,GEO.sphere,skin,0,0,0,.17,.22,.2);mesh(head,GEO.sphere,mats.black,0,-.055,.168,.115,.095,.04);mesh(head,GEO.sphere,mats.black,-.065,.045,.172,.04,.035,.025);mesh(head,GEO.sphere,mats.black,.065,.045,.172,.04,.035,.025);for(const x of[-.062,-.02,.02,.062])mesh(head,GEO.cone,mats.bone,x,-.027,.196,.014,.06,.012,0,0,PI);const limbs=[],lower=[];const pairs=crawler?3:2;for(let pair=0;pair<pairs;pair++)for(const side of[-1,1]){const z=crawler?-.32+pair*.34:0,y=crawler?0:pair===0?.33:-.34,x=side*(crawler?.26:pair===0?.25:.13),len=crawler?.4:pair===0?.64:.52;const l=limb(body,skin,x,y,z,len,crawler?.052:pair===0?.066:.075);l.rotation.z=side*(crawler?1.15:pair===0?.3:0);const knee=limb(l,skin,0,-len,0,crawler?.45:pair===0?.6:.5,.043);mesh(knee,GEO.sphere,mats.black,0,-(crawler?.44:.5),.06,.06,.045,.12);for(let claw=0;claw<3;claw++)mesh(knee,GEO.cone,mats.black,(claw-1)*.034,-(crawler?.44:.5),.14,.012,.13,.012,PI/2);limbs.push(l);lower.push(knee);}return{group,body,head,limbs,lower,phase:0,update(p,dt,time){const speed=p._renderSpeed??(p.alive?35:0),amount=clamp(speed/60,0,1.4);this.phase+=dt*(6+amount*5);body.position.y=bodyY+Math.sin(this.phase*2)*.025*amount;head.rotation.z=Math.sin(time*1.6+(String(p.id).length))*.11;head.rotation.x=-.1+Math.sin(time*.85)*.06;for(let i=0;i<limbs.length;i++){const swing=Math.sin(this.phase+i*PI+(i>1?PI*.6:0));limbs[i].rotation.x=swing*(crawler?.62:.5)*amount+(crawler?.2:i<2?-.15:0);lower[i].rotation.x=(crawler?-.8:0)+Math.max(0,-swing)*.65*amount;}if(p.attackCd>1){body.rotation.x=-.26;head.rotation.x=-.3;}else body.rotation.x=crawler?.1:.08;if(p.alive===false){body.rotation.z=PI/2;body.position.y=.16;}else body.rotation.z=Math.sin(this.phase)*.03;}};}
export function buildActor(kind='survivor',palette={}){const actor=kind==='survivor'||kind==='player'||kind==='human'?humanoid(palette):creature(kind,palette);actor.group.name=`actor-${kind}`;actor.dispose=()=>disposeOwned(actor.group);return actor;}
export function createSurvivor(_THREE,p={},isLocal=false){const actor=buildActor('survivor',{coat:isLocal?0xf0d59b:0x91c7c4});if(isLocal)markLocalSurvivor(actor);return actor;}
export function createEnemy(_THREE,e={}){return buildActor(e.type||'stalker');}
