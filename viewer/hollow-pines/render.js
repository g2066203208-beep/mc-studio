/** HOLLOW PINES — real-time Three.js 3D renderer. Original procedural geometry. */
import * as THREE from 'three';
import * as Sim from './shared.js';
import { buildWorld, createSurvivor, createEnemy } from './world3d.js';
import { PixelPipeline } from './pixel-pipeline.js';

const S=.04, TAU=Math.PI*2, clamp=(v,a,b)=>Math.max(a,Math.min(b,v));
const values=v=>Array.isArray(v)?v:Object.values(v||{});
function random(seed=1){let a=seed>>>0;return()=>{a+=0x6D2B79F5;let t=a;t=Math.imul(t^t>>>15,t|1);t^=t+Math.imul(t^t>>>7,t|61);return((t^t>>>14)>>>0)/4294967296;};}
const smooth=(a,b,dt,k=7)=>THREE.MathUtils.lerp(a,b,1-Math.exp(-Math.max(0,dt)*k));
const pbr=(color,roughness=.65,metalness=0)=>new THREE.MeshStandardMaterial({color,roughness,metalness});
function mesh(geo,mat,parent,x=0,y=0,z=0){const m=new THREE.Mesh(geo,mat);m.position.set(x,y,z);m.castShadow=true;m.receiveShadow=true;if(parent)parent.add(m);return m;}
function box(w,h,d,mat,parent,x=0,y=0,z=0){return mesh(new THREE.BoxGeometry(w,h,d),mat,parent,x,y,z);}

// Preserve the desktop composition, but give a tall phone enough horizontal
// space to read the trail. A fixed vertical FOV made portrait a narrow crop.
export function cameraVerticalFov(width,height){
 const aspect=Number(width)/Number(height);
 if(!Number.isFinite(aspect)||aspect<=0)return 38;
 const minHorizontal=28*Math.PI/180;
 return Math.max(38,Math.min(70,2*Math.atan(Math.tan(minHorizontal*.5)/aspect)*180/Math.PI));
}

// A local-only occlusion glyph has a readable CSS size rather than a fixed
// world radius. Use camera-space depth (not Euclidean distance) and the
// actual perspective projection, including zoom and the portrait FOV.
export function localLocatorScale(camera,position,viewportHeight,pixelScale=1){
 const m=camera.matrixWorldInverse.elements,p=camera.projectionMatrix.elements;
 const depth=-(m[2]*position.x+m[6]*position.y+m[10]*position.z+m[14]);
 const diameter=Math.max(18,Math.min(26,9*pixelScale));
 if(!(depth>0&&viewportHeight>0&&p[5]>0))return 1;
 return diameter*2*depth/(.58*p[5]*viewportHeight);
}

// One camera-facing mesh. Four open corners leave the centre unobscured;
// a dark pixel-width rim and warm core read over both sunny soil and dark bark.
export function localLocatorGeometry(){
 const position=[],color=[];
 const rim=new THREE.Color('#17272b'),ink=new THREE.Color('#ffe1a0');
 const quad=(x0,y0,x1,y1,c,sx,sy)=>{
  const left=Math.min(x0*sx,x1*sx),right=Math.max(x0*sx,x1*sx);
  const bottom=Math.min(y0*sy,y1*sy),top=Math.max(y0*sy,y1*sy);
  for(const [x,y] of [[left,bottom],[right,bottom],[right,top],[left,bottom],[right,top],[left,top]]){
   position.push(x,y,0);color.push(c.r,c.g,c.b);
  }
 };
 for(const sx of [-1,1])for(const sy of [-1,1]){
  // Two disjoint strips form each L. The inner ink is surrounded by the rim.
  quad(.10,.18,.29,.29,rim,sx,sy);
  quad(.18,.10,.29,.18,rim,sx,sy);
  quad(.125,.212,.26,.258,ink,sx,sy);
  quad(.212,.125,.258,.212,ink,sx,sy);
 }
 const g=new THREE.BufferGeometry();
 g.setAttribute('position',new THREE.Float32BufferAttribute(position,3));
 g.setAttribute('color',new THREE.Float32BufferAttribute(color,3));
 g.computeBoundingSphere();return g;
}

// Displayed displacement and its matching clock, independent of the smaller
// integration step used to keep the skeletal solver stable on slow frames.
// The short distance/time window removes fixed-step jitter without prescribing
// walking/running speeds or changing the authoritative player position.
export function measureActorMotion(previous,x,y,seconds,reset=false){
 const sample={x,y,speed:0,samples:[],discontinuous:false};
 if(reset||!previous)return sample;
 const distance=Math.hypot(x-previous.x,y-previous.y);
 if(!Number.isFinite(distance)||distance>160||!Number.isFinite(seconds)||seconds<0){sample.discontinuous=true;return sample;}
 // A render between two fixed simulation steps has no new motion sample.
 if(seconds===0)return distance<1e-6?{...previous,x,y}:sample;
 const history=(previous.samples||[]).map(s=>({...s}));history.push({distance,seconds});
 let duration=history.reduce((sum,s)=>sum+s.seconds,0),travel=history.reduce((sum,s)=>sum+s.distance,0);
 // Retain an exact 100 ms window, including only the needed fraction of the
 // oldest interval. A 250 ms slow frame keeps its true distance/time ratio.
 while(history.length&&duration>.1+1e-9){
  const first=history[0],trim=Math.min(first.seconds,duration-.1),fraction=trim/first.seconds;
  travel-=first.distance*fraction;duration-=trim;first.distance*=1-fraction;first.seconds-=trim;
  if(first.seconds<1e-9)history.shift();
 }
 sample.speed=duration>0?Math.max(0,travel/duration):0;sample.samples=history;return sample;
}

export class Renderer{
 constructor(canvas,world){
  this.canvas=canvas;this.world=world;this.clock=0;this.windClock=0;this.pixelStyle=true;this.width=1;this.height=1;this.firstFrame=true;this.lastPositions=new Map();
  this.atmosphere={hour:15,day:1,phase:'day',daylight:1,twilight:0,night:0,rain:0,wind:.3,threat:0};
  this.camera={x:world.spawn?.x??world.width/2,y:world.spawn?.y??world.height/2};
  // The default is a playable view, not a whole-cabin architectural overview.
  // At the desktop pixel grid a standing survivor now occupies about 40 pixels.
  this.view={yaw:-.52,pitch:.86,distance:18,targetYaw:-.52,targetPitch:.86,targetDistance:18};
  this.scene=new THREE.Scene();this.scene.background=new THREE.Color('#172328');this.scene.fog=new THREE.FogExp2('#283539',.022);
  this.gpu=new THREE.WebGLRenderer({canvas,antialias:false,alpha:false,powerPreference:'high-performance',stencil:false,preserveDrawingBuffer:true});
  this.gpu.setPixelRatio(Math.min(devicePixelRatio||1,1.5));this.gpu.outputColorSpace=THREE.SRGBColorSpace;
  // Colour is composed once in PixelPipeline, identically on every quality tier.
  this.gpu.toneMapping=THREE.NoToneMapping;this.gpu.toneMappingExposure=1;
  this.gpu.shadowMap.enabled=true;this.gpu.shadowMap.type=THREE.BasicShadowMap;this.gpu.shadowMap.autoUpdate=true;
  this.gpu.localClippingEnabled=true;
  const gl=this.gpu.getContext(),debug=gl.getExtension('WEBGL_debug_renderer_info');this.hardware=debug?gl.getParameter(debug.UNMASKED_RENDERER_WEBGL):'';this.software=/swiftshader|llvmpipe|softpipe|software/i.test(this.hardware);
  this.quality='auto';this.qualityTier='low';this.realFrameCount=0;this.fastFrameSeconds=0;this.lastShadowAt=0;this.lastQualityChange=performance.now();
  this.gpu.info.autoReset=false;
  this.camera3D=new THREE.PerspectiveCamera(38,1,.15,140);this.focus=new THREE.Vector3();this.desiredFocus=new THREE.Vector3();this.renderFocus=new THREE.Vector3();this.screenRight=new THREE.Vector3();this.screenUp=new THREE.Vector3();
  this.raycaster=new THREE.Raycaster();this.pointer=new THREE.Vector2();this.aimPlane=new THREE.Plane(new THREE.Vector3(0,1,0),0);this.rayResult=new THREE.Vector3();
  this.actors=new Map();this.enemies=new Map();this.lootMeshes=new Map();this.flareMeshes=new Map();this.staticLights=[];this.torches=new Map();
  this.effectGroup=new THREE.Group();this.scene.add(this.effectGroup);this.fxPools=[];this.lastHp=100;this.hurt=0;this.shake=0;
  this._environmentLighting();
  this.environment=buildWorld(THREE,world);this.scene.add(this.environment.group);
  this.terrain=this.environment.terrain;
  this._lamps();this._weather();this._createLocalMarker();this._post();this._applyQuality();this.resize();
  this._onContextLost=e=>{e.preventDefault();this.contextLost=true;};this._onContextRestored=()=>{this.contextLost=false;this.resize();};
  canvas.addEventListener('webglcontextlost',this._onContextLost);canvas.addEventListener('webglcontextrestored',this._onContextRestored);
  if(canvas.style){canvas.style.imageRendering=this.pixelStyle?'pixelated':'auto';canvas.style.width='100%';canvas.style.height='100%';}
 }
 _height(x,y){return Sim.terrainHeight?Sim.terrainHeight(this.world,x,y):0;}
 _ground(x,y){
  for(const b of this.world.buildings||[])if(x>b.x+4&&x<b.x+b.w-4&&y>b.y+4&&y<b.y+b.h-4)return (b.foundationHeight??this._height(b.x+b.w/2,b.y+b.h/2))+.13;
  return this._height(x,y);
 }
 _point(x,y,height=0,out=new THREE.Vector3()){return out.set((x-this.world.width/2)*S,this._ground(x,y)+height,(y-this.world.height/2)*S);}
 _environmentLighting(){
  // Broad cool skylight in shade, restrained warm sunlight on the lit planes.
  // Generated pixel albedo colours remain the source of the material palette.
  this.hemi=new THREE.HemisphereLight('#c7e4ed','#998267',1.1);this.scene.add(this.hemi);
  this.ambient=new THREE.AmbientLight('#aac7d7',.10);this.scene.add(this.ambient);
  this.moon=new THREE.DirectionalLight('#ffe7bd',2.25);this.moon.position.set(-18,35,-13);this.moon.castShadow=true;
  Object.assign(this.moon.shadow.camera,{left:-14,right:14,top:14,bottom:-14,near:.5,far:95});
  this.moon.shadow.mapSize.set(1024,1024);this.moon.shadow.bias=-.00032;this.moon.shadow.normalBias=.085;this.moon.shadow.radius=1;
  this.scene.add(this.moon,this.moon.target);
  this.lightOffset=new THREE.Vector3(-18,35,-13);this.lightTarget=new THREE.Vector3();
  this.atmosphereColors={
   daySky:new THREE.Color('#c4e4ed'),nightSky:new THREE.Color('#101b2b'),duskSky:new THREE.Color('#8f7289'),
   dayFog:new THREE.Color('#ccdfdc'),nightFog:new THREE.Color('#1b3046'),duskFog:new THREE.Color('#827789'),
   daySun:new THREE.Color('#ffe7bd'),nightSun:new THREE.Color('#8faed4'),duskSun:new THREE.Color('#ffc28d'),
   dayFill:new THREE.Color('#c5e3f1'),nightFill:new THREE.Color('#799ac5'),
   dayGround:new THREE.Color('#a18d70'),nightGround:new THREE.Color('#22394b')
  };
  // No photographic sky reflection: it flattened pixel hues and created plastic
  // highlights. Dynamic direct/hemisphere illumination still follows the cycle.
  this.scene.environment=null;
 }
 // A depth-buffer-tested HUD locator for the LOCAL survivor only. Never reveals threats.
 // Render only the part behind solid world geometry, without modifying the forest or its shadows.
 _createLocalMarker(){
  const geometry=localLocatorGeometry();
  const material=new THREE.MeshBasicMaterial({color:0xffffff,vertexColors:true,transparent:true,opacity:.86,depthTest:true,depthFunc:THREE.GreaterDepth,depthWrite:false,fog:false,toneMapped:false});
  const marker=new THREE.Mesh(geometry,material);marker.name='local-occlusion-locator';marker.renderOrder=1000;marker.visible=false;marker.castShadow=false;marker.receiveShadow=false;
  this.localMarker=marker;this.scene.add(marker);
 }
 _updateLocalMarker(state,localId,options){
  const player=values(state.players).find(p=>p.id===localId);
  const actor=this.actors.get(localId),marker=this.localMarker;
  marker.visible=!!(player&&actor&&localId!=='preview'&&!options.demo&&!player.extracted&&player.alive!==false);
  if(!marker.visible)return;
  marker.position.copy(actor.group.position);marker.position.y+=1.87;
  marker.quaternion.copy(this.camera3D.quaternion);
  marker.scale.setScalar(localLocatorScale(this.camera3D,marker.position,this.height,this.pixelScale));
 }
 _lamps(){
  const w=this.world,b=w.buildings[0],base=b.foundationHeight??this._height(b.x+b.w/2,b.y+b.h/2);
  const positions=[{x:b.x+23,y:b.y+90,height:2.05,intensity:46,color:'#ffdfb5'}, {x:b.x+b.w-30,y:b.y+50,height:2.05,intensity:32,color:'#ffd5a6'}, {x:b.x+b.w-36,y:b.y+b.h-45,height:.6,intensity:9,color:'#f68b42'}];
  for(let i=0;i<positions.length;i++){
   const p=positions[i],l=new THREE.PointLight(p.color,p.intensity,i===2?5:12,2);this._point(p.x,p.y,p.height,l.position);l.position.y=base+p.height;
   // Interior lamps deliberately avoid six cube-shadow renders per frame.
   l.castShadow=false;
   this.scene.add(l);this.staticLights.push({light:l,base:p.intensity,phase:i*1.7,type:'cabin'});
  }
  for(const p of w.props||[]){
   if(p.type==='campfire'){const l=new THREE.PointLight('#ffb56d',24,10,2);this._point(p.x,p.y,.55,l.position);this.scene.add(l);this.staticLights.push({light:l,base:24,phase:2.4,type:'fire'});}
   if(p.type==='generator'){const l=new THREE.PointLight('#e9cb83',2,4,2);this._point(p.x,p.y,1,l.position);this.scene.add(l);this.staticLights.push({light:l,base:5,phase:1,type:'generator'});}
  }
  this.muzzleLight=new THREE.PointLight('#ffda9c',0,7,2);this.scene.add(this.muzzleLight);
  this.flareLights=Array.from({length:4},()=>{const l=new THREE.PointLight('#ff8c52',0,12,2);l.visible=false;this.scene.add(l);return l;});
 }
 _post(){
  this.pipeline=new PixelPipeline(this.gpu,this.scene,this.camera3D);
  this.grade=this.pipeline;
 }
 resize(){
  const r=this.canvas.getBoundingClientRect();
  const w=Math.max(320,Math.round(r.width||innerWidth)),h=Math.max(240,Math.round(r.height||innerHeight));
  this.width=w;this.height=h;
  // An integer CSS scale is shared by every quality tier. Automatic performance
  // changes never silently remove the pixel style or change its visual density.
  // A short landscape phone must not collapse the survivor into < 20 pixels.
  // Keep at least 320 internal rows where the physical viewport permits it;
  // a one-CSS-pixel grid on a short screen still uses the same pixel pipeline.
  this.pixelScale=this.pixelStyle?Math.max(1,Math.min(Math.max(2,Math.round(w/640)),Math.floor(h/320))):1;
  let renderW,renderH;
  if(this.pixelStyle){renderW=Math.max(160,Math.floor(w/this.pixelScale));renderH=Math.max(120,Math.floor(h/this.pixelScale));}
  else{const ratio=this.qualityTier==='low'?Math.min(1,960/w):Math.min(devicePixelRatio||1,1.25);renderW=Math.round(w*ratio);renderH=Math.round(h*ratio);}
  this.internalWidth=renderW;this.internalHeight=renderH;
  this.gpu.setPixelRatio(1);this.gpu.setSize(renderW,renderH,false);
  this.camera3D.aspect=w/h;this.camera3D.fov=cameraVerticalFov(w,h);this.camera3D.updateProjectionMatrix();
  this.pipeline.setSize(renderW,renderH);
  this.mistMaterial?.uniforms.pixelRatio&&(this.mistMaterial.uniforms.pixelRatio.value=renderH/h);
 }
 setPixelStyle(enabled=true){
  this.pixelStyle=!!enabled;this.canvas.style.imageRendering=this.pixelStyle?'pixelated':'auto';
  this.grade.uniforms.pixelStyle.value=this.pixelStyle?1:0;this.resize();
 }
 setQuality(mode='auto'){
  if(mode==='mobile')mode='balanced';if(!['auto','high','balanced','low'].includes(mode))return;
  this.quality=mode;this.qualityTier=mode==='auto'?'low':mode;this.fastFrameSeconds=0;this.lastQualityChange=performance.now();this._applyQuality();this.resize();
 }
 _applyQuality(){
  const high=this.qualityTier==='high',low=this.qualityTier==='low';
  this.mist.visible=!low;this.rain.geometry.setDrawRange(0,low?400:high?1600:1000);
  this.scene.environment=null;this.moon.castShadow=!low||this.atmosphere.daylight>.1;
  this.environment?.setQuality?.({software:low,tier:this.qualityTier});
  // Hard-edged real shadows fit the pixel grid. A conservative normal offset
  // reduces self-shadowing without detaching the cabin and survivor shadows.
  this.gpu.shadowMap.type=THREE.BasicShadowMap;
  this.grade.uniforms.pixelStyle.value=this.pixelStyle?1:0;
  this.gpu.shadowMap.autoUpdate=false;this.gpu.shadowMap.needsUpdate=true;
  this.shadowInterval=high?1000/10:low?250:160;
  const size=high?2048:1024;
  if(this.moon.shadow.mapSize.x!==size){this.moon.shadow.map?.dispose();this.moon.shadow.map=null;this.moon.shadow.mapSize.set(size,size);}
  for(const t of this.torches.values()){
   const sz=high?1024:512;
   if(t.spot.shadow.mapSize.x!==sz){t.spot.shadow.map?.dispose();t.spot.shadow.map=null;t.spot.shadow.mapSize.set(sz,sz);}
   t.halo.visible=!low;
  }
 }
 setWorld(world){
  if(!world||world===this.world)return;
  this._disposeScene();this.scene.clear();this.world=world;
  this.actors.clear();this.enemies.clear();this.lootMeshes.clear();this.flareMeshes.clear();this.torches.clear();this.lastPositions.clear();this.staticLights=[];this.fxPools=[];this.tracers=null;
  this.effectGroup=new THREE.Group();this.scene.add(this.effectGroup);this._environmentLighting();this.environment=buildWorld(THREE,world);this.scene.add(this.environment.group);this.terrain=this.environment.terrain;
  this._lamps();this._weather();this._createLocalMarker();this._applyQuality();this.shadowStructure=null;this.motionTime=null;this.motionMode=null;this.camera={x:world.spawn?.x??world.width/2,y:world.spawn?.y??world.height/2};this._point(this.camera.x,this.camera.y,.4,this.focus);this.desiredFocus.copy(this.focus);this.firstFrame=true;this.hurt=0;this.shake=0;this.lastHp=100;
 }
 // Loading a checkpoint is a discontinuity, not a sunrise or player movement.
 // Establish the saved night, position and health before the player can resume.
 // The ordinary render loop still smooths subsequent live weather/day cycles.
 restoreState(state,localId){
  const p=values(state.players).find(p=>p.id===localId);
  if(!p)throw new Error('Saved survivor is missing.');
  Object.assign(this.atmosphere,Sim.environmentAt(state));
  this._atmosphere(state,0);this.lightOffset.copy(this.lightTarget);
  this.camera.x=p.x+Math.cos(p.angle||0)*14;this.camera.y=p.y+Math.sin(p.angle||0)*14;
  this._point(this.camera.x,this.camera.y,.4,this.focus);this.desiredFocus.copy(this.focus);this.renderFocus.copy(this.focus);
  this.firstFrame=true;this.lastPositions.clear();this.motionTime=null;this.motionMode=null;
  this.lastHp=p.hp;this.hurt=0;this.shake=0;
  this.environment.update?.(this.windClock,2,state,p,this.camera3D);
  this.shadowStructure=null;this.gpu.shadowMap.needsUpdate=true;
 }
 _disposeScene(){
  this.environment?.dispose?.();for(const a of this.actors.values())a.dispose?.();for(const a of this.enemies.values())a.dispose?.();
  const geometries=new Set(),materials=new Set(),textures=new Set();
  this.scene.traverse(o=>{if(o.geometry)geometries.add(o.geometry);for(const m of(Array.isArray(o.material)?o.material:[o.material]))if(m){materials.add(m);for(const v of Object.values(m))if(v?.isTexture)textures.add(v);}if(o.shadow)o.shadow.dispose?.();});
  for(const t of textures)t.dispose();for(const m of materials)m.dispose();for(const g of geometries)g.dispose();
 }
 orbit(dx,dy){this.view.targetYaw-=dx*.006;this.view.targetPitch=clamp(this.view.targetPitch+dy*.004,.55,1.25);}
 zoomBy(delta){this.view.targetDistance=clamp(this.view.targetDistance*Math.exp(delta*.001),12,34);}
 getCameraBasis(){const a=this.view.yaw;return{right:{x:Math.cos(a),y:-Math.sin(a)},forward:{x:-Math.sin(a),y:-Math.cos(a)},down:{x:Math.sin(a),y:Math.cos(a)},yaw:a};}
 get cameraBasis(){return this.getCameraBasis();}
 screenDeltaToWorld(x,y){const a=this.view.yaw;return{x:x*Math.cos(a)+y*Math.sin(a),y:-x*Math.sin(a)+y*Math.cos(a)};}
 screenToWorld(x,y){
  const r=this.canvas.getBoundingClientRect();this.pointer.set((x-r.left)/r.width*2-1,-(y-r.top)/r.height*2+1);this.raycaster.setFromCamera(this.pointer,this.camera3D);
  const surfaces=this.environment?.aimSurfaces||(this.terrain?[this.terrain]:[]),hits=surfaces.length?this.raycaster.intersectObjects(surfaces,true):[];
  let q=hits[0]?.point;
  if(!q){this.aimPlane.constant=-this.focus.y;q=this.raycaster.ray.intersectPlane(this.aimPlane,this.rayResult);if(!q)return{x:this.camera.x,y:this.camera.y};}
  return{x:clamp(q.x/S+this.world.width/2,0,this.world.width),y:clamp(q.z/S+this.world.height/2,0,this.world.height)};
 }
 worldToScreen(x,y){const p=this._point(x,y,.1).project(this.camera3D);return{x:(p.x*.5+.5)*this.width,y:(-.5*p.y+.5)*this.height,visible:p.z<1};}
 _atmosphere(state,dt){
  const target=Sim.environmentAt?Sim.environmentAt(state):{hour:15,day:1,phase:'day',daylight:1,twilight:0,night:0,rain:0,wind:.3,threat:0};
  const e=this.atmosphere,c=this.atmosphereColors,blend=1-Math.exp(-dt*.85);
  for(const key of['daylight','twilight','night','rain','wind','threat'])e[key]=THREE.MathUtils.lerp(e[key],clamp(Number(target[key])||0,0,1),blend);
  e.hour=Number.isFinite(target.hour)?target.hour:15;e.day=target.day??1;e.phase=target.phase||'day';
  const d=e.daylight,n=e.night,tw=e.twilight;
  this.scene.background.copy(c.nightSky).lerp(c.daySky,d).lerp(c.duskSky,tw*.65);
  this.scene.fog.color.copy(c.nightFog).lerp(c.dayFog,d).lerp(c.duskFog,tw*.45);
  // A light daytime aerial perspective separates distant trees. Keep nearby
  // materials and all night/rain coefficients intact; this uses existing fog.
  this.scene.fog.density=.009*d+.021*n+.013*tw+e.rain*.006+n*e.threat*.002;
  this.hemi.color.copy(c.nightFill).lerp(c.dayFill,d);this.hemi.groundColor.copy(c.nightGround).lerp(c.dayGround,d);this.hemi.intensity=.66*n+1.28*d+.94*tw;
  this.ambient.color.copy(c.nightFill).lerp(c.dayFill,d);this.ambient.intensity=.08+.035*d;
  this.moon.color.copy(c.nightSun).lerp(c.daySun,d).lerp(c.duskSun,tw*.65);
  this.moon.intensity=(.49*n+2.30*d+1.25*tw)*(1-e.rain*.32);
  this.grade.uniforms.toneMappingExposure.value=.97+.15*n-.025*tw;
  this.grade.uniforms.daylight.value=d;
  // A continuous solar trajectory. Night's moon arrives through a slow, low-intensity handover.
  const angle=(e.hour-6)/24*TAU,sunX=Math.cos(angle)*31,sunY=Math.max(8,Math.sin(angle)*40),moonX=-Math.cos(angle)*26,moonY=Math.max(12,-Math.sin(angle)*33);
  this.lightTarget.set(THREE.MathUtils.lerp(moonX,sunX,d),THREE.MathUtils.lerp(moonY,sunY,d),THREE.MathUtils.lerp(18,-17,d));this.lightOffset.lerp(this.lightTarget,1-Math.exp(-dt*.6));
  const low=this.qualityTier==='low',cast=!low||d>.12;
  if(this.moon.castShadow!==cast){this.moon.castShadow=cast;this.gpu.shadowMap.needsUpdate=true;}
  const span=low?12:15,lightDistance=this.lightOffset.length();
  Object.assign(this.moon.shadow.camera,{left:-span,right:span,top:span,bottom:-span,near:Math.max(.5,lightDistance-31),far:lightDistance+31});this.moon.shadow.camera.updateProjectionMatrix();
  this.rain.visible=e.rain>.035;this.splashes.visible=e.rain>.06;this.mist.visible=!low&&(n>.05||e.rain>.12);
  this.rainMaterial.uniforms.rain.value=e.rain;this.rainMaterial.uniforms.wind.value=e.wind;
  this.splashes.material.opacity=.13*e.rain;this.mistMaterial.uniforms.density.value=.009+.025*n+.014*e.rain;this.mistMaterial.uniforms.color.value.copy(c.nightFill).lerp(c.dayFog,d);
  this.grade.uniforms.vignette.value=.028+.13*n+.035*n*e.threat;
  this.windClock+=dt*(.16+e.wind*1.5);
 }
 _weather(){
  const R=random(this.world.seed+78),count=1100,positions=new Float32Array(count*6),data=new Float32Array(count*8),ends=new Float32Array(count*2);
  for(let i=0;i<count;i++){const a=[(R()-.5)*42,R()*18,(R()-.5)*42,8+R()*6];for(let j=0;j<2;j++){data.set(a,(i*2+j)*4);ends[i*2+j]=j;}}
  const geo=new THREE.BufferGeometry();geo.setAttribute('position',new THREE.BufferAttribute(positions,3));geo.setAttribute('aRain',new THREE.BufferAttribute(data,4));geo.setAttribute('aEnd',new THREE.BufferAttribute(ends,1));
  const b=this.world.buildings[0],rect=new THREE.Vector4((b.x-this.world.width/2)*S,(b.y-this.world.height/2)*S,(b.x+b.w-this.world.width/2)*S,(b.y+b.h-this.world.height/2)*S);
  this.rainMaterial=new THREE.ShaderMaterial({transparent:true,depthWrite:false,blending:THREE.NormalBlending,uniforms:{time:{value:0},center:{value:new THREE.Vector3()},cabin:{value:rect},rain:{value:0},wind:{value:.3}},
   vertexShader:`attribute vec4 aRain;attribute float aEnd;uniform float time;uniform float rain;uniform float wind;uniform vec3 center;varying float vAlpha;varying vec3 vWorld;void main(){vec3 p=vec3(aRain.x,mod(aRain.y-time*aRain.w,18.),aRain.z);p.x+=(sin(time*.35)*.3+p.y*.17)*wind;p.y+=aEnd*.26;p+=center;vWorld=p;vAlpha=(.17+.13*aEnd)*(1.-smoothstep(13.,23.,length(aRain.xz)))*rain;gl_Position=projectionMatrix*viewMatrix*vec4(p,1.);}`,
   fragmentShader:`uniform vec4 cabin;varying float vAlpha;varying vec3 vWorld;void main(){if(vWorld.x>cabin.x&&vWorld.x<cabin.z&&vWorld.z>cabin.y&&vWorld.z<cabin.w)discard;gl_FragColor=vec4(.52,.63,.68,vAlpha);}`});
  this.rain=new THREE.LineSegments(geo,this.rainMaterial);this.rain.frustumCulled=false;this.rain.renderOrder=9;this.scene.add(this.rain);
  this.splashes=new THREE.InstancedMesh(new THREE.RingGeometry(.17,.19,16),new THREE.MeshBasicMaterial({color:'#849fa6',transparent:true,opacity:.13,depthWrite:false,side:THREE.DoubleSide}),45);this.splashes.frustumCulled=false;this.scene.add(this.splashes);this.splashSeeds=Array.from({length:45},()=>[R(),R(),R()]);this._dummy=new THREE.Object3D();
  // Physical 3D dust volumes drift through camera-space fog; no scenery images.
  const fg=new THREE.BufferGeometry(),fp=new Float32Array(100*3),fs=new Float32Array(100);for(let i=0;i<100;i++){fp[i*3]=(R()-.5)*100;fp[i*3+1]=.3+R()*2;fp[i*3+2]=(R()-.5)*78;fs[i]=2+R()*5;}fg.setAttribute('position',new THREE.BufferAttribute(fp,3));fg.setAttribute('aSize',new THREE.BufferAttribute(fs,1));
  this.mistMaterial=new THREE.ShaderMaterial({transparent:true,depthWrite:false,uniforms:{time:{value:0},pixelRatio:{value:this.gpu.getPixelRatio()},density:{value:.025},color:{value:new THREE.Color('#849ca5')}},
   vertexShader:`attribute float aSize;uniform float time;uniform float pixelRatio;uniform float density;varying float vAlpha;void main(){vec3 p=position;p.x+=sin(time*.07+p.z*.11)*1.6;p.z+=cos(time*.08+p.x*.08);vec4 mv=modelViewMatrix*vec4(p,1.);gl_Position=projectionMatrix*mv;gl_PointSize=aSize*250.*pixelRatio/max(1.,-mv.z);vAlpha=density;}`,
   fragmentShader:`uniform vec3 color;varying float vAlpha;void main(){vec2 p=gl_PointCoord-.5;float f=max(0.,1.-length(p)*2.);gl_FragColor=vec4(color,f*f*vAlpha);}`});
  this.mist=new THREE.Points(fg,this.mistMaterial);this.scene.add(this.mist);
 }
 _torch(id,isLocal){
  const spot=new THREE.SpotLight('#e5e1cf',150,25,.40,.55,2);spot.castShadow=isLocal&&this.atmosphere.night>.2;const size=this.qualityTier==='high'?1024:512;spot.shadow.mapSize.set(size,size);spot.shadow.bias=-.0003;spot.shadow.normalBias=.065;spot.shadow.camera.near=.15;spot.shadow.focus=1;
  this.scene.add(spot,spot.target);const halo=new THREE.PointLight('#afc4c8',1.4,3.8,2);halo.visible=this.qualityTier!=='low';this.scene.add(halo);const record={spot,halo,local:isLocal};this.torches.set(id,record);return record;
 }
 _updateActors(state,localId,dt,motionDt,motionReset=false){
  const present=new Set();
  for(const p of values(state.players)){
   present.add(p.id);let actor=this.actors.get(p.id);if(!actor){actor=createSurvivor(THREE,p,p.id===localId);this.actors.set(p.id,actor);this.scene.add(actor.group);}
   const movement=measureActorMotion(this.lastPositions.get('p'+p.id),p.x,p.y,motionDt,motionReset),speed=movement.speed;this.lastPositions.set('p'+p.id,movement);
   this._point(p.x,p.y,0,actor.group.position);actor.group.rotation.y=Math.PI/2-(p.angle||0);actor.update?.({...p,_renderSpeed:speed,_renderMoving:speed>2},dt,this.clock);
   actor.group.userData.motion={speed,seconds:motionDt,clock:this.motionClock,discontinuous:movement.discontinuous};
   actor.group.visible=!p.extracted;
   const t=this.torches.get(p.id)||this._torch(p.id,p.id===localId),live=p.alive!==false&&p.hp>0;
   const angle=p.angle||0,dx=Math.cos(angle),dz=Math.sin(angle),pos=actor.group.position;
   t.spot.position.set(pos.x+dx*.38,pos.y+1.23,pos.z+dz*.38);t.spot.target.position.set(pos.x+dx*12,pos.y-.5,pos.z+dz*12);
   const dark=this.atmosphere.night,torchOn=p.light!==false&&live;t.spot.intensity=torchOn?145*(.045+.955*dark):0;t.spot.visible=torchOn;
   const shadow=t.local&&dark>.2;if(t.spot.castShadow!==shadow){t.spot.castShadow=shadow;this.gpu.shadowMap.needsUpdate=true;}
   t.halo.position.copy(pos).y+=1.3;t.halo.intensity=live?1.8*(.15+.85*dark):0;
  }
  for(const[id,a]of this.actors)if(!present.has(id)){this.scene.remove(a.group);a.dispose?.();this.actors.delete(id);this.lastPositions.delete('p'+id);const t=this.torches.get(id);if(t){this.scene.remove(t.spot,t.spot.target,t.halo);t.spot.dispose?.();this.torches.delete(id);}}
  const enemies=new Set();for(const e of values(state.enemies)){
   enemies.add(e.id);let a=this.enemies.get(e.id);if(!a){a=createEnemy(THREE,e);this.enemies.set(e.id,a);this.scene.add(a.group);}
   const movement=measureActorMotion(this.lastPositions.get('e'+e.id),e.x,e.y,motionDt,motionReset),speed=movement.speed;this.lastPositions.set('e'+e.id,movement);
   this._point(e.x,e.y,0,a.group.position);a.group.rotation.y=Math.PI/2-(e.angle||0);a.update?.({...e,_renderSpeed:speed,_renderMoving:speed>2},dt,this.clock);
  }
  for(const[id,a]of this.enemies)if(!enemies.has(id)){this.scene.remove(a.group);a.dispose?.();this.enemies.delete(id);this.lastPositions.delete('e'+id);}
 }
 _loot(l){
  const group=new THREE.Group(),metal=pbr('#746749',.35,.6),rubber=pbr('#202d29',.8),ivory=pbr('#bfb7a0',.72),red=pbr('#853f2e',.66),type=l.type;
  if(type==='fuel'){
   box(.34,.46,.20,metal,group,0,.24,0);box(.20,.065,.16,metal,group,0,.53,0);box(.085,.075,.08,rubber,group,.11,.52,0);
   const strap=box(.035,.37,.214,pbr('#b59e66',.45,.6),group,0,.24,0);strap.rotation.z=.6;
  }else if(type==='medkit'){
   box(.42,.22,.28,ivory,group,0,.13,0);box(.11,.014,.21,red,group,0,.248,0);box(.30,.014,.07,red,group,0,.25,0);
  }else if(type==='fuse'){
   box(.38,.10,.25,rubber,group,0,.07,0);for(let i=0;i<3;i++){const cy=mesh(new THREE.CylinderGeometry(.032,.032,.19,8),ivory,group,-.11+i*.11,.14,0);cy.rotation.x=Math.PI/2;}
  }else if(type==='flare'){
   for(let i=0;i<2;i++){const tube=mesh(new THREE.CylinderGeometry(.035,.035,.30,10),red,group,-.07+i*.14,.065,0);tube.rotation.z=Math.PI/2;}
  }else{box(.38,.15,.24,metal,group,0,.10,0);for(let i=0;i<4;i++)mesh(new THREE.CylinderGeometry(.025,.025,.13,8),pbr('#b3985f',.3,.7),group,-.12+i*.08,.21,0);}
  this._point(l.x,l.y,.025,group.position);this.scene.add(group);this.lootMeshes.set(l.id,group);return group;
 }
 _updateLoot(state){for(const l of values(state.loot)){const g=this.lootMeshes.get(l.id)||this._loot(l);g.visible=!l.taken;}}
 _effects(state,dt){
  // Reuse a bounded pool. Transient effects always follow authoritative simulation events.
  let n=0;const use=(kind)=>{let o=this.fxPools[n++];if(!o){const group=new THREE.Group(),m=pbr('#dca26b',.3,.4);o={group,kind:'',mesh:mesh(new THREE.SphereGeometry(.04,6,4),m,group)};this.effectGroup.add(group);this.fxPools.push(o);}o.group.visible=true;o.mesh.material.emissive.set('#000000');o.mesh.material.emissiveIntensity=0;return o;};
  this.muzzleLight.intensity=0;
  for(const f of state.fx||[]){
   const q=clamp(f.life/(f.maxLife||.35),0,1),t=1-q;if(['blood','kill','wood','hit'].includes(f.type)){
    const R=random((f.id||1)*771);for(let k=0;k<7;k++){const o=use('particle'),a=R()*TAU,rad=(.25+R()*.65)*t;this._point(f.x,f.y,.35+Math.sin(t*Math.PI)*.7,o.group.position);o.group.position.x+=Math.cos(a)*rad;o.group.position.z+=Math.sin(a)*rad;o.mesh.scale.setScalar(.5+q*1.1);o.mesh.material.color.set(f.type==='wood'?'#9b8055':'#75392c');}
   }else if(f.type==='muzzle'){
    this._point(f.x,f.y,1.2,this.muzzleLight.position);this.muzzleLight.intensity=35*q;// No forced camera shock, including weapon fire.
    const o=use('muzzle');o.group.position.copy(this.muzzleLight.position);o.mesh.scale.set(2.8*q,1.1*q,2.8*q);o.mesh.material.color.set('#ffcf80');o.mesh.material.emissive.set('#ffb85c');o.mesh.material.emissiveIntensity=3;
   }
  }
  for(let i=n;i<this.fxPools.length;i++){this.fxPools[i].group.visible=false;this.fxPools[i].mesh.material.emissive.set('#000000');this.fxPools[i].mesh.material.emissiveIntensity=0;}
  const ps=state.projectiles||[];if(!this.tracers){const geometry=new THREE.BufferGeometry();geometry.setAttribute('position',new THREE.BufferAttribute(new Float32Array(80*6),3));this.tracers=new THREE.LineSegments(geometry,new THREE.LineBasicMaterial({color:'#e6c892',transparent:true,opacity:.7}));this.tracers.frustumCulled=false;this.scene.add(this.tracers);}
  const pos=this.tracers.geometry.attributes.position.array;let count=0;for(const p of ps.slice(0,80)){const a=this._point(p.x,p.y,1.1),b=this._point(p.x2,p.y2,.8);pos.set([a.x,a.y,a.z,b.x,b.y,b.z],count*6);count++;}this.tracers.geometry.setDrawRange(0,count*2);this.tracers.geometry.attributes.position.needsUpdate=true;
  const flareIds=new Set();
  for(const f of state.flares||[]){
   flareIds.add(f.id);let g=this.flareMeshes.get(f.id);
   if(!g){g=new THREE.Group();const tube=mesh(new THREE.CylinderGeometry(.027,.027,.30,8),pbr('#9b442d',.6),g,0,.04,0);tube.rotation.z=Math.PI/2;
    const ember=mesh(new THREE.SphereGeometry(.032,7,5),new THREE.MeshBasicMaterial({color:'#ffd4a0'}),g,.16,.05,0);g.userData.ember=ember;g.userData.sparks=[];
    for(let k=0;k<6;k++){const s=mesh(new THREE.SphereGeometry(.008,4,3),new THREE.MeshBasicMaterial({color:'#e79a54',transparent:true}),g);s.castShadow=false;g.userData.sparks.push(s);}
    this.flareMeshes.set(f.id,g);this.scene.add(g);}
   this._point(f.x,f.y,.02,g.position);g.userData.ember.scale.setScalar(1+.25*Math.sin(this.clock*29));
   for(let k=0;k<g.userData.sparks.length;k++){const q=(this.clock*(.7+k*.04)+k/6)%1,s=g.userData.sparks[k];s.position.set(.16+Math.sin(q*7+k)*q*.18,q*.75,.08*Math.cos(q*5+k));s.material.opacity=(1-q)*Math.min(1,f.life/2);}
  }
  for(const[id,g]of this.flareMeshes)if(!flareIds.has(id)){this.scene.remove(g);g.traverse(o=>{o.geometry?.dispose();o.material?.dispose();});this.flareMeshes.delete(id);}
  for(let i=0;i<4;i++){const f=state.flares?.[i],l=this.flareLights[i];l.visible=!!f;l.intensity=f?23*Math.min(1,f.life/2)*(1+.08*Math.sin(this.clock*20+i)):0;if(f)this._point(f.x,f.y,.3,l.position);}
 }
 _updateWeather(dt){
  this.rainMaterial.uniforms.time.value=this.clock;this.rainMaterial.uniforms.center.value.copy(this.focus);this.rainMaterial.uniforms.center.value.y-=2;
  this.mistMaterial.uniforms.time.value=this.windClock;const b=this.world.buildings[0];if(!this.splashes.visible)return;
  for(let i=0;i<this.splashSeeds.length;i++){
   const seed=this.splashSeeds[i],phase=(this.clock*.7+seed[2])%1,x=this.camera.x+(seed[0]-.5)*800,y=this.camera.y+(seed[1]-.5)*600;
   this._point(x,y,.028,this._dummy.position);this._dummy.rotation.set(-Math.PI/2,0,0);const inside=x>b.x&&x<b.x+b.w&&y>b.y&&y<b.y+b.h;
   this._dummy.scale.setScalar(inside?.00001:phase*1.8+.05);this._dummy.updateMatrix();this.splashes.setMatrixAt(i,this._dummy.matrix);
  }this.splashes.instanceMatrix.needsUpdate=true;
 }
 render(state={},localId,dt=1/60,options={}){
  if(this.contextLost)return;const now=performance.now(),realDt=this.lastRenderedAt?(now-this.lastRenderedAt)/1000:1/60;this.lastRenderedAt=now;this.realFrameCount++;
  // client supplies an explicit mode: solo/demo positions advance in fixed
  // simulation steps; online positions continue interpolating between snapshots.
  // Snapshot state.time therefore cannot time online displayed displacement.
  const mode=options.mode||'preview',simulationClock=mode==='solo'||mode==='demo',simulationTime=Number.isFinite(state.time)?state.time:null;
  const motionReset=mode!==this.motionMode||(simulationTime!==null&&this.motionTime!==null&&this.motionTime!==undefined&&simulationTime<this.motionTime-1e-6)||(simulationClock&&!!options.paused);
  const motionDt=simulationClock&&simulationTime!==null&&this.motionTime!==null&&this.motionTime!==undefined?Math.max(0,simulationTime-this.motionTime):Math.max(0,realDt);
  this.motionClock=simulationClock?'simulation':'presentation';this.motionMode=mode;this.motionTime=simulationTime;
  if(motionReset)this.lastPositions.clear();
  if(this.realFrameCount>2)this.meanFrameTime=this.meanFrameTime?this.meanFrameTime*.85+realDt*.15:realDt;
  if(this.quality==='auto'&&this.realFrameCount>3&&document.visibilityState==='visible'){
   const frame=this.meanFrameTime||realDt;this.fastFrameSeconds=frame<1/45?this.fastFrameSeconds+Math.min(realDt,.1):0;
   if(now-this.lastQualityChange>3000){let next=this.qualityTier;
    if(frame>.055&&next!=='low')next=next==='high'?'balanced':'low';
    else if(this.fastFrameSeconds>3&&next!=='high'&&!this.software)next=next==='low'?'balanced':'high';
    if(next!==this.qualityTier){this.qualityTier=next;this._applyQuality();this.resize();this.lastQualityChange=now;this.fastFrameSeconds=0;}
   }
  }
  dt=clamp(dt||1/60,0,.1);this.clock+=dt;this.hurt=Math.max(0,this.hurt-dt*.65);this.shake=Math.max(0,this.shake-dt*.2);this._atmosphere(state,dt);
  const players=values(state.players),p=players.find(p=>p.id===localId)||players[0]||{id:'preview',x:this.world.spawn.x,y:this.world.spawn.y,angle:1.4,hp:100,light:true};
  if(p.hp<this.lastHp)this.hurt=Math.max(this.hurt,.18);this.lastHp=p.hp;
  let x=options.camera?.x??p.x,y=options.camera?.y??p.y;if(!options.camera){x+=Math.cos(p.angle||0)*14;y+=Math.sin(p.angle||0)*14;}
  if(this.firstFrame){this.camera.x=x;this.camera.y=y;this.firstFrame=false;}else{this.camera.x=smooth(this.camera.x,x,dt,5);this.camera.y=smooth(this.camera.y,y,dt,5);}
  this._point(this.camera.x,this.camera.y,.4,this.desiredFocus);this.focus.lerp(this.desiredFocus,1-Math.exp(-dt*6));if(this.clock<.1)this.focus.copy(this.desiredFocus);
  const v=this.view;v.yaw=smooth(v.yaw,v.targetYaw,dt,9);v.pitch=smooth(v.pitch,v.targetPitch,dt,9);v.distance=smooth(v.distance,v.targetDistance/(options.zoom||1),dt,7);
  const horizontal=Math.cos(v.pitch)*v.distance;
  const rf=this.renderFocus.copy(this.focus);
  if(this.pixelStyle){
   // Snap translation at the focus plane to whole internal pixels. Perspective
   // parallax remains real, so this is not claimed as globally pixel-perfect.
   const step=2*v.distance*Math.tan(THREE.MathUtils.degToRad(this.camera3D.fov)*.5)/this.internalHeight;
   this.screenRight.set(Math.cos(v.yaw),0,-Math.sin(v.yaw));
   this.screenUp.set(-Math.sin(v.yaw)*Math.sin(v.pitch),Math.cos(v.pitch),-Math.cos(v.yaw)*Math.sin(v.pitch));
   const x=rf.dot(this.screenRight),y=rf.dot(this.screenUp);
   rf.addScaledVector(this.screenRight,Math.round(x/step)*step-x).addScaledVector(this.screenUp,Math.round(y/step)*step-y);
  }
  this.camera3D.position.set(rf.x+Math.sin(v.yaw)*horizontal,rf.y+Math.sin(v.pitch)*v.distance,rf.z+Math.cos(v.yaw)*horizontal);
  this.camera3D.lookAt(rf);this.camera3D.updateMatrixWorld();
  this.moon.position.copy(this.focus).add(this.lightOffset);this.moon.target.position.copy(this.focus);
  const lightBudget=this.qualityTier==='low'?2:3;
  const nearest=[...this.staticLights].sort((a,b)=>a.light.position.distanceToSquared(this.focus)-b.light.position.distanceToSquared(this.focus));
  const activeLights=new Set(nearest.slice(0,lightBudget));
  for(const l of this.staticLights){l.light.visible=activeLights.has(l)&&l.light.position.distanceToSquared(this.focus)<(this.qualityTier==='low'?144:400);let k=l.type==='generator'?(state.progress?.generator?1:.12):1;const daylightScale=.32+.68*this.atmosphere.night;l.light.intensity=l.base*k*daylightScale*(1+.008*Math.sin(this.clock*.8+l.phase)+.006*Math.sin(this.clock*1.7+l.phase));}
  this.environment.update?.(this.windClock,dt,state,p,mode==='menu'||mode==='preview'?null:this.camera3D);
  // Roof cutaways and doors change the occluders immediately. Refresh their
  // shadow map in this frame instead of leaving a hidden roof's tile lattice
  // on the floor until the performance-throttled shadow refresh is due.
  const shadowStructure=(this.environment.cabins||[]).map(c=>`${c.roof.visible?1:0}:${c.roofMeshes.some(m=>m.castShadow)?1:0}:${c.cutaway?1:0}:${c.door.visible?1:0}:${Math.round(c.door.rotation.y*12)}`).join('|');
  if(shadowStructure!==this.shadowStructure){this.shadowStructure=shadowStructure;this.gpu.shadowMap.needsUpdate=true;this.lastShadowAt=now;}
  this._updateActors(state,localId,dt,motionDt,motionReset);this._updateLocalMarker(state,localId,options);this._updateLoot(state);this._effects(state,dt);this._updateWeather(dt);
  this.muzzleLight.visible=this.muzzleLight.intensity>0;this.grade.uniforms.time.value=this.clock;this.grade.uniforms.hurt.value=this.hurt;
  const interval=Math.max(this.shadowInterval,(this.meanFrameTime||.016)*1000*2.4);if(now-this.lastShadowAt>interval){this.gpu.shadowMap.needsUpdate=true;this.lastShadowAt=now;}
  this.gpu.info.reset();this.pipeline.render();
  this.stats={fps:Math.round(10/(this.meanFrameTime||realDt))/10,frameMs:Math.round((this.meanFrameTime||realDt)*1000),drawCalls:this.gpu.info.render.calls,triangles:this.gpu.info.render.triangles,geometries:this.gpu.info.memory.geometries,textures:this.gpu.info.memory.textures,resolution:[this.canvas.width,this.canvas.height],renderer:'Three.js / WebGL2',pipeline:'pixel-lightness-depth-v1',scenePasses:1,compositePasses:1,pixelScale:this.pixelScale,quality:this.quality,tier:this.qualityTier,pixel:this.pixelStyle,software:this.software,environment:{hour:Number(this.atmosphere.hour.toFixed(2)),phase:this.atmosphere.phase,daylight:Number(this.atmosphere.daylight.toFixed(3)),rain:Number(this.atmosphere.rain.toFixed(3)),threat:Number(this.atmosphere.threat.toFixed(3))}};
  this.canvas.dataset.fps=String(this.stats.fps);this.canvas.dataset.quality=this.qualityTier;
 }
 destroy(){
  this.canvas.removeEventListener('webglcontextlost',this._onContextLost);this.canvas.removeEventListener('webglcontextrestored',this._onContextRestored);this._disposeScene();this.pipeline.dispose();this.gpu.dispose();
 }
 dispose(){this.destroy();}
}
export default Renderer;
