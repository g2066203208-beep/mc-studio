/** Hollow Pines — deterministic shared world and authoritative survival simulation. */
export const SEED=73013;
export const WORLD_SCALE=.04;
const TAU=Math.PI*2,clamp=(v,a,b)=>Math.max(a,Math.min(b,v)),dist=(a,b)=>Math.hypot(a.x-b.x,a.y-b.y);
export function rng(seed=SEED){let a=seed>>>0;return()=>{a+=0x6D2B79F5;let t=a;t=Math.imul(t^t>>>15,t|1);t^=t+Math.imul(t^t>>>7,t|61);return((t^t>>>14)>>>0)/4294967296;};}
function segDistance(p,a,b){const dx=b.x-a.x,dy=b.y-a.y,t=clamp(((p.x-a.x)*dx+(p.y-a.y)*dy)/(dx*dx+dy*dy||1),0,1);return Math.hypot(p.x-a.x-t*dx,p.y-a.y-t*dy);}
const smooth=v=>{v=clamp(v,0,1);return v*v*(3-2*v);};
const DEFAULT_CYCLE=Object.freeze({secondsPerDay:720,startHour:15,weatherPeriod:240});
function cycleSettings(value={}){const finite=(v,fallback)=>Number.isFinite(Number(v))?Number(v):fallback;return{secondsPerDay:clamp(finite(value.secondsPerDay,720),60,86400),startHour:((finite(value.startHour,15)%24)+24)%24,weatherPeriod:clamp(finite(value.weatherPeriod,240),60,3600)};}
function noiseHash(seed,x,y){let n=Math.imul(x^seed,374761393)^Math.imul(y,668265263);n=Math.imul(n^(n>>>13),1274126177);return((n^(n>>>16))>>>0)/4294967295;}
function noise2(seed,x,y){const ix=Math.floor(x),iy=Math.floor(y),u=smooth(x-ix),v=smooth(y-iy),a=noiseHash(seed,ix,iy),b=noiseHash(seed,ix+1,iy),c=noiseHash(seed,ix,iy+1),d=noiseHash(seed,ix+1,iy+1);return(a+(b-a)*u)*(1-v)+(c+(d-c)*u)*v;}
/** Deterministic environment; colour, sound and pacing consume the same continuous weights.
 * state.cycle is carried in authoritative snapshots. No wall clock or random draws occur here.
 * phase is a descriptive label; blend the numeric fields instead of switching effects abruptly.
 */
export function environmentAt(state){
 const seed=Number(state?.seed??SEED)>>>0,cycle=cycleSettings({...getWorld(seed).cycle,...state?.cycle}),time=Math.max(0,Number.isFinite(state?.time)?state.time:0);
 const totalHours=cycle.startHour+time/cycle.secondsPerDay*24,hour=totalHours%24,day=Math.floor(totalHours/24)+1;
 const morning=smooth((hour-5.5)/2),evening=1-smooth((hour-17)/2.5),daylight=morning*evening,night=1-daylight;
 const twilight=Math.max(4*morning*(1-morning),4*evening*(1-evening));
 const phase=hour>=7.5&&hour<17?'day':hour>=17&&hour<19.5?'dusk':hour>=5.5&&hour<7.5?'dawn':'night';
 const weatherTime=(time+noiseHash(seed^17003,7,11)*540)/cycle.weatherPeriod,front=noise2(seed^48271,weatherTime,2.37);
 // A dry, gentle opening; later weather fronts remain continuous across midnight.
 const rain=smooth((front-.46)/.38)*smooth((time-90)/100)*(.18+.68*night);
 const wind=clamp(.1+.18*noise2(seed^701,weatherTime*.73,8.1)+.22*night+.35*rain,0,1);
 const threat=clamp(.04*daylight+.85*night+.12*twilight+.12*rain,0,1);
 return{hour,day,phase,daylight,twilight,night,rain,wind,threat};
}
function naturalHeight(world,x,y){const t=world.terrain,f=t.frequency;return t.base+(noise2(world.seed^851,x*f,y*f)-.5)*t.amplitude+(noise2(world.seed^7519,x*f*2.17,y*f*2.17)-.5)*1.3+(noise2(world.seed^2869,x*f*6.1,y*f*6.1)-.5)*.18;}
function terrainBase(world,x,y){let height=naturalHeight(world,x,y);for(const c of world.clearings){const d=Math.hypot(x-c.x,y-c.y),blend=1-smooth((d-c.innerRadius)/(c.outerRadius-c.innerRadius));if(blend>0)height+= (c.level-height)*blend;}return height;}
function pathSurface(world,x,y){let best=Infinity,height=0,width=0;for(const path of world.paths)for(let i=1;i<path.points.length;i++){const a=path.points[i-1],b=path.points[i],dx=b.x-a.x,dy=b.y-a.y,t=clamp(((x-a.x)*dx+(y-a.y)*dy)/(dx*dx+dy*dy||1),0,1),d=Math.hypot(x-a.x-dx*t,y-a.y-dy*t),relative=d-path.width*.5;if(relative<best){best=relative;height=a.height+(b.height-a.height)*t;width=path.width;}}return{distance:best,height,width,mask:1-smooth((best+6)/22)};}
/** Shared elevation in METRES. x/y arguments remain simulation map units (25 units = 1 metre). */
export function terrainHeight(world,x,y){
 let h=terrainBase(world,x,y);const p=pathSurface(world,x,y),blend=(1-smooth((p.distance+4)/35))*.7;if(blend>0)h+=(p.height-h)*blend;
 const c=world.buildings[0];if(c){const dx=Math.max(c.x-x,0,x-c.x-c.w),dy=Math.max(c.y-y,0,y-c.y-c.h),blend=1-smooth((Math.hypot(dx,dy)-12)/65);if(blend>0)h+=(c.foundationHeight-h)*blend;}return h;
}
/** Runtime shader/material inputs; all masks are derived from the generated paths and clearings. */
export function terrainSample(world,x,y){const height=terrainHeight(world,x,y),path=pathSurface(world,x,y);let clearingMask=0;for(const c of world.clearings)clearingMask=Math.max(clearingMask,1-smooth((Math.hypot(x-c.x,y-c.y)-c.innerRadius)/(c.outerRadius-c.innerRadius)));const e=8,dx=(terrainHeight(world,x+e,y)-terrainHeight(world,x-e,y))/(2*e*WORLD_SCALE),dy=(terrainHeight(world,x,y+e)-terrainHeight(world,x,y-e))/(2*e*WORLD_SCALE);return{height,pathMask:path.mask,clearingMask,slope:Math.hypot(dx,dy),gradientX:dx,gradientY:dy};}
export function createWorld(seed=SEED){
 seed=Number(seed)>>>0;const random=rng(seed),world={width:2400,height:1800,scale:WORLD_SCALE,seed,cycle:{...DEFAULT_CYCLE},encounters:{population:18,openingGrace:45,arrivalProtection:12,initialDistance:620,activationDistance:520,walkAccelerationSeconds:1.8,noRuntimeSpawns:true},spawn:{},pois:{},anchors:{},buildings:[],obstacles:[],walls:[],paths:[],props:[],trees:[],lights:[],clearings:[],terrain:{base:.8,frequency:.0018+random()*.0005,amplitude:4.3+random()*1.4}};
 const cx=Math.round(1130+random()*180),cy=Math.round(760+random()*170),cw=272+Math.floor(random()*5)*8,ch=220+Math.floor(random()*4)*8;
 const cabin={id:'cabin',type:'cabin',x:cx-cw/2,y:cy-ch/2,w:cw,h:ch,roofColor:'#494743',foundationHeight:naturalHeight(world,cx,cy)};const bx=cabin.x,by=cabin.y,ex=bx+cw,ey=by+ch;
 cabin.door={id:'cabin-door',x:cx-30,y:ey-12,w:60,h:12};world.buildings.push(cabin);world.cabinDoor={x:cx,y:ey-6};
 const radial=(label,angle,radius)=>({x:Math.round(clamp(cx+Math.cos(angle)*radius,165,world.width-165)),y:Math.round(clamp(cy+Math.sin(angle)*radius,150,world.height-150)),label});
 const pois=world.pois={cabin:{x:cx,y:cy,label:'守林人小屋'},camp:radial('废弃营地',3.55+random()*.4,620+random()*130),wreck:radial('翻覆货车',.35+random()*.35,570+random()*130),shrine:radial('无名祭坛',-.9+random()*.32,650+random()*110),extraction:radial('旧林道出口',2.45+random()*.25,820+random()*140),generator:{x:bx-44,y:cy+25,label:'发电机'},radio:{x:ex-78,y:by+36,label:'短波电台'}};
 world.spawn={x:cx,y:cy+13};world.spawns=Array.from({length:4},(_,i)=>({x:cx-20+(i%2)*40,y:cy+13+Math.floor(i/2)*40}));
 world.anchors={hold:{x:cx-35,y:cy+42},generator:{x:pois.generator.x,y:pois.generator.y+30},radio:{x:pois.radio.x,y:by+64},doorInside:{x:cx,y:ey-43},doorOutside:{x:cx,y:ey+49},ammo:{x:bx+66,y:ey-44},medical:{x:cx-20,y:by+48}};
 for(const [key,r]of[['cabin',Math.max(cw,ch)*.72],['camp',145],['wreck',155],['shrine',110],['extraction',130]]){const p=pois[key];world.clearings.push({x:p.x,y:p.y,r,innerRadius:r*.72,outerRadius:r+65,level:key==='cabin'?cabin.foundationHeight:naturalHeight(world,p.x,p.y),type:key});}
 const path=(width,anchors)=>{const points=[];for(let i=1;i<anchors.length;i++){const a=anchors[i-1],b=anchors[i],dx=b.x-a.x,dy=b.y-a.y,len=Math.hypot(dx,dy),steps=Math.max(1,Math.ceil(len/140)),bend=(random()-.5)*Math.min(90,len*.19);if(!points.length)points.push({...a});for(let j=1;j<=steps;j++){const t=j/steps,off=Math.sin(t*Math.PI)*bend;points.push({x:a.x+dx*t-dy/(len||1)*off,y:a.y+dy*t+dx/(len||1)*off});}}for(const p of points)p.height=terrainBase(world,p.x,p.y);world.paths.push({id:'path-'+world.paths.length,width,points});};
 const south=world.anchors.doorOutside,leftSouth={x:bx-84,y:ey+58},rightSouth={x:ex+83,y:ey+64},west={x:bx-89,y:cy+12},east={x:ex+92,y:cy-22};
 path(64+random()*12,[south,leftSouth,pois.extraction,{x:30,y:clamp(pois.extraction.y+85,30,1770)}]);
 path(44+random()*10,[south,leftSouth,west,pois.camp]);
 path(62+random()*8,[south,rightSouth,pois.wreck,{x:2370,y:clamp(pois.wreck.y+70,30,1770)}]);
 path(34+random()*10,[south,rightSouth,east,{x:ex+65,y:by-75},pois.shrine]);
 path(35,[west,world.anchors.generator]);
 const rect=(id,type,x,y,w,h)=>world.obstacles.push({id,type,x,y,w,h,solid:true});
 rect('wall-n','wall',bx,by,cw,12);rect('wall-w','wall',bx,by,12,ch);rect('wall-e','wall',ex-12,by,12,ch);rect('wall-s1','wall',bx,ey-12,cx-30-bx,12);rect('wall-s2','wall',cx+30,ey-12,ex-cx-30,12);
 const furniture=[{id:'table',type:'table',x:ex-113,y:by+16,w:80,h:28},{id:'bed',type:'bed',x:bx+24,y:by+24,w:70,h:38},{id:'stove',type:'stove',x:ex-46,y:ey-65,w:28,h:30},{id:'shelf',type:'shelf',x:bx+19,y:ey-72,w:34,h:45}];for(const f of furniture){rect(f.id,'furniture',f.x,f.y,f.w,f.h);world.props.push({...f,x:f.x+f.w/2,y:f.y+f.h/2});}
 const c=pois.camp,v=pois.wreck;rect('wreck','car',v.x-27,v.y-37,115,51);rect('camp-crate','crate',c.x-43,c.y-27,31,28);rect('tent','tent',c.x+32,c.y-75,93,67);
 world.walls=[{x1:bx,y1:by,x2:ex,y2:by},{x1:bx,y1:by,x2:bx,y2:ey},{x1:ex,y1:by,x2:ex,y2:ey},{x1:bx,y1:ey,x2:cx-30,y2:ey},{x1:cx+30,y1:ey,x2:ex,y2:ey}];
 world.props.push({id:'generator',type:'generator',...pois.generator},{id:'radio',type:'radio',...pois.radio},{id:'rug',type:'rug',x:cx,y:cy},{id:'chair',type:'chair',x:ex-86,y:by+80},{id:'camp-fire',type:'campfire',x:c.x,y:c.y+27},{id:'tent',type:'tent',x:c.x+78.5,y:c.y-41.5,w:93,h:67},{id:'crate',type:'crate',x:c.x-27.5,y:c.y-13,w:31,h:28},{id:'wreck-truck',type:'truck',x:v.x+30.5,y:v.y-11.5,w:115,h:51,angle:0},{id:'tire-a',type:'tire',x:v.x-55,y:v.y+38},{id:'tire-b',type:'tire',x:v.x+106,y:v.y-40},{id:'shrine',type:'shrine',...pois.shrine},{id:'exit',type:'gate',...pois.extraction},{id:'sign',type:'sign',x:bx-60,y:ey+104},{id:'barrel',type:'barrel',x:bx-31,y:by+62},{id:'well',type:'well',x:ex+73,y:ey-27},{id:'woodpile',type:'woodpile',x:ex+28,y:ey+23});
 for(const p of world.props){const radius={generator:17,barrel:11,well:20,woodpile:17,shrine:19,tire:8}[p.type];if(radius)world.obstacles.push({id:p.id,type:p.type,x:p.x,y:p.y,r:radius,solid:true});}
 const reserves=world.clearings;
 for(let i=0;i<980;i++){
  const p={x:35+random()*2330,y:35+random()*1730};
  if(reserves.some(c=>dist(c,p)<c.r))continue;
  if(world.paths.some(a=>a.points.some((v,j)=>j&&segDistance(p,a.points[j-1],v)<a.width*.5+25)))continue;
  if(world.trees.some(t=>dist(t,p)<40))continue;
  const t={id:'tree-'+i,x:Math.round(p.x),y:Math.round(p.y),r:9+Math.round(random()*5),canopy:40+random()*35,variant:Math.floor(random()*5)};world.trees.push(t);world.obstacles.push({...t,type:'tree',solid:true});
 }
 for(let i=0;i<42;i++){
  const p={x:60+random()*2280,y:70+random()*1660};
  if(reserves.some(c=>dist(c,p)<c.r+20)||world.paths.some(a=>a.points.some((v,j)=>j&&segDistance(p,a.points[j-1],v)<a.width*.5+25)))continue;
  const r=13+random()*15;world.obstacles.push({id:'rock-'+i,type:'rock',x:p.x,y:p.y,r,solid:true});world.props.push({id:'rock-'+i,type:'rock',x:p.x,y:p.y,r});
 }
 world.lights=[{...pois.cabin,r:230,color:'#e4ae60',type:'cabin'},{x:ex-32,y:ey-50,r:125,color:'#db693d',type:'stove'},{x:c.x,y:c.y+27,r:125,color:'#ad552c',type:'campfire'},{...pois.generator,r:70,color:'#e7c878',type:'generator'},{...pois.shrine,r:83,color:'#6e8d88',type:'shrine'}];
 for(const item of [...world.props,...world.trees,...world.lights])item.elevation=terrainHeight(world,item.x,item.y);
 return world;
}
export const WORLD=createWorld();const worldCache=new Map([[SEED,WORLD]]);
export const POIS=WORLD.pois;
export const getWorld=s=>{const seed=typeof s==='number'?s>>>0:(s.seed>>>0);if(!worldCache.has(seed))worldCache.set(seed,createWorld(seed));return worldCache.get(seed);};
function event(s,type,text,x,y){s.eventId++;s.events.push({id:s.eventId,t:s.time,type,text,x,y});if(s.events.length>14)s.events.shift();}
function effect(s,type,o={}){s.fxId++;s.fx.push({id:s.fxId,type,life:.35,maxLife:.35,...o});}
function rand(s){s.rng=(Math.imul(1664525,s.rng)+1013904223)>>>0;return s.rng/4294967296;}
function makeEnemy(s,x,y,type='stalker'){return{id:'e'+(++s.enemyId),type,x,y,hp:type==='crawler'?42:65,maxHp:type==='crawler'?42:65,angle:0,attackCd:0,alert:0,target:null,wander:rand(s)*TAU,wanderTime:rand(s)*4,stun:0,alive:true,resident:true,notice:0,speed:0,directedUntil:0};}
export function createState(seed=SEED,options={}){
 seed=Number(seed)>>>0;const w=getWorld(seed),c=w.pois.camp,v=w.pois.wreck,h=w.pois.shrine,a=w.anchors;
 const s={version:3,seed,cycle:cycleSettings({...w.cycle,...options.cycle}),time:0,phase:'explore',rng:seed,eventId:0,fxId:0,enemyId:0,players:{},enemies:[],loot:[],projectiles:[],fx:[],flares:[],events:[],progress:{fuel:0,fuse:0,generator:false,radio:false,signal:0,extract:0,extracted:[]},door:{open:true,hp:140},waveTimer:65,noise:[],stats:{kills:0,shots:0,damageTaken:0}};
 s.loot=[{id:'fuel-camp',type:'fuel',x:c.x-44,y:c.y+27,amount:1,label:'发电机燃油'},{id:'fuse-wreck',type:'fuse',x:v.x-49,y:v.y-11,amount:1,label:'电台保险丝'},{id:'ammo-start',type:'ammo',...a.ammo,amount:8,label:'霰弹 ×8'},{id:'med-start',type:'medkit',...a.medical,amount:1,label:'急救包'},{id:'ammo-camp',type:'ammo',x:c.x+30,y:c.y+47,amount:8,label:'霰弹 ×8'},{id:'med-camp',type:'medkit',x:c.x+69,y:c.y+18,amount:1,label:'急救包'},{id:'flare-wreck',type:'flare',x:v.x+43,y:v.y+41,amount:2,label:'信号棒 ×2'},{id:'med-wreck',type:'medkit',x:v.x+106,y:v.y+28,amount:1,label:'急救包'},{id:'ammo-shrine',type:'ammo',x:h.x-30,y:h.y+47,amount:10,label:'霰弹 ×10'}].map(l=>({...l,taken:false,elevation:terrainHeight(w,l.x,l.y)}));
 // A finite population exists from world creation. Later encounters only wake and move
 // these residents: no runtime materialisation, teleporting, jump events or proximity spawns.
 const clusters=[c,v,h,w.pois.extraction];for(let i=0;i<w.encounters.population;i++){const center=clusters[i%clusters.length];for(let attempt=0;attempt<70;attempt++){const angle=rand(s)*TAU,r=120+rand(s)*190,p={x:clamp(center.x+Math.cos(angle)*r,40,w.width-40),y:clamp(center.y+Math.sin(angle)*r,40,w.height-40)};if(w.spawns.every(spawn=>dist(p,spawn)>=w.encounters.initialDistance)&&s.enemies.every(e=>dist(e,p)>58)&&!collides(w,p.x,p.y,14,s.door)){s.enemies.push({...makeEnemy(s,p.x,p.y,i%4===2?'crawler':'stalker'),elevation:terrainHeight(w,p.x,p.y)});break;}}}
 event(s,'story','阳光穿过松针。趁天还亮，整理物资，找到回去的路。',w.spawn.x,w.spawn.y);return s;
}
export function addPlayer(s,id,name='守夜人'){
 if(s.players[id])return s.players[id];const index=Object.keys(s.players).length,w=getWorld(s),spawn=w.spawns[index%4],p={id,name:String(name).replace(/[<>\x00-\x1f]/g,'').slice(0,18)||'守夜人',...spawn,elevation:terrainHeight(w,spawn.x,spawn.y),angle:1.55,hp:100,maxHp:100,stamina:100,maxStamina:100,ammo:2,maxAmmo:2,reserve:18,medkits:2,flares:2,light:true,weapon:'shotgun',alive:true,downed:false,reviveProgress:0,reload:0,cooldown:0,hurt:0,step:0,score:0,_buttons:{},lastSeen:s.time,safeUntil:s.time+w.encounters.arrivalProtection,extracted:false};
 s.players[id]=p;event(s,'join',p.name+' 进入了林地',p.x,p.y);return p;
}
export function collides(world,x,y,r=10,door=null){
 if(x<r||y<r||x>world.width-r||y>world.height-r)return true;
 for(const o of world.obstacles){if(!o.solid)continue;if(o.r){if(Math.hypot(x-o.x,y-o.y)<r+o.r)return true;}else{const nx=clamp(x,o.x,o.x+o.w),ny=clamp(y,o.y,o.y+o.h);if(Math.hypot(x-nx,y-ny)<r)return true;}}
 if(door&&!door.open&&door.hp>0){const o=world.buildings[0].door;if(Math.hypot(x-clamp(x,o.x,o.x+o.w),y-clamp(y,o.y,o.y+o.h))<r)return true;}return false;
}
function move(world,p,dx,dy,door){let steps=Math.max(1,Math.ceil(Math.max(Math.abs(dx),Math.abs(dy))/6));for(let i=0;i<steps;i++){const nx=p.x+dx/steps,ny=p.y+dy/steps;if(!collides(world,nx,p.y,10,door))p.x=nx;if(!collides(world,p.x,ny,10,door))p.y=ny;}}
function blockedPoint(world,x,y,door,ignoreTrees=false){
 for(const o of world.obstacles){if(ignoreTrees&&o.type==='tree')continue;if(o.r){if(Math.hypot(x-o.x,y-o.y)<o.r)return true;}else if(x>=o.x&&x<=o.x+o.w&&y>=o.y&&y<=o.y+o.h)return true;}
 if(door&&!door.open&&door.hp>0){const d=world.buildings[0].door;if(x>=d.x&&x<=d.x+d.w&&y>=d.y&&y<=d.y+d.h)return true;}return false;
}
function clearRay(world,a,b,door,ignoreTrees=false){
 const length=dist(a,b),n=Math.max(1,Math.ceil(length/12));for(let i=1;i<n;i++){if(blockedPoint(world,a.x+(b.x-a.x)*i/n,a.y+(b.y-a.y)*i/n,door,ignoreTrees))return false;}return true;
}
function nearThing(s,p){
 const w=getWorld(s),candidates=[];
 for(const l of s.loot)if(!l.taken)candidates.push({type:'loot',id:l.id,x:l.x,y:l.y,priority:0,text:'拾取 '+l.label});
 for(const other of Object.values(s.players))if(other.id!==p.id&&other.downed)candidates.push({type:'revive',id:other.id,x:other.x,y:other.y,priority:-1,text:'扶起 '+other.name});
 candidates.push({type:'generator',...w.pois.generator,priority:1,text:s.progress.generator?'发电机运转中':s.progress.fuel?'为发电机加油':'需要营地里的燃油'});
 candidates.push({type:'radio',...w.pois.radio,priority:1,text:s.progress.radio?'电台正在发送信号':!s.progress.generator?'先启动屋外发电机':!s.progress.fuse?'需要货车上的保险丝':'更换保险丝，发送求救信号'});
 candidates.push({type:'door',...w.cabinDoor,priority:2,text:s.door.hp<=0?'门已损毁':s.door.open?'关门':'开门'});
 candidates.push({type:'extract',...w.pois.extraction,priority:1,text:s.progress.signal>=60?'离开这片森林':'等待电台完成求救信号'});
 return candidates.filter(c=>dist(p,c)<(c.type==='extract'?85:c.type==='radio'?66:64)).sort((a,b)=>(a.priority-b.priority)||dist(p,a)-dist(p,b))[0]||null;
}
export function getInteractionHint(s,id){const p=s.players[id];if(!p||p.downed||p.extracted)return null;return nearThing(s,p);}
export function interact(s,id){
 const p=s.players[id];if(!p||!p.alive||p.extracted)return;const t=nearThing(s,p);if(!t)return;
 if(t.type==='loot'){
  const l=s.loot.find(a=>a.id===t.id);if(!l||l.taken)return;l.taken=true;
  if(l.type==='fuel'||l.type==='fuse')s.progress[l.type]+=l.amount;else if(l.type==='ammo')p.reserve+=l.amount;else if(l.type==='medkit')p.medkits+=l.amount;else if(l.type==='flare')p.flares+=l.amount;
  event(s,'loot',p.name+' 找到了 '+l.label,l.x,l.y);effect(s,'pickup',{x:l.x,y:l.y,life:.6,maxLife:.6});
 }else if(t.type==='generator'){
  if(s.progress.generator)return;if(!s.progress.fuel){event(s,'hint','燃油在西北方废弃营地。',t.x,t.y);return;}s.progress.fuel--;s.progress.generator=true;event(s,'objective','发电机启动了。去屋内修好短波电台。',t.x,t.y);
 }else if(t.type==='radio'){
  if(s.progress.radio)return;if(!s.progress.generator){event(s,'hint','电台没有电。先启动屋外发电机。',t.x,t.y);return;}if(!s.progress.fuse){event(s,'hint','保险丝烧毁了。搜寻东南方翻覆货车。',t.x,t.y);return;}
  s.progress.fuse--;s.progress.radio=true;s.phase='signal';s.waveTimer=Math.min(s.waveTimer,9);event(s,'objective','信号正在穿过浓雾。撑住 60 秒。',t.x,t.y);
 }else if(t.type==='door'){
  if(s.door.hp<=0)return;s.door.open=!s.door.open;event(s,'door',s.door.open?'木门被推开。':'你关上了木门。',t.x,t.y);
 }else if(t.type==='revive'){
  const o=s.players[t.id];if(o&&o.downed){o.downed=false;o.alive=true;o.hp=40;o.hurt=2;o.safeUntil=s.time+4;event(s,'revive',p.name+' 扶起了 '+o.name,o.x,o.y);}
 }else if(t.type==='extract'){
  if(s.progress.signal<60){event(s,'hint','尚未收到救援回应。',t.x,t.y);return;}p.extracted=true;s.progress.extracted.push(p.id);event(s,'extract',p.name+' 已经撤离。',p.x,p.y);
  if(Object.values(s.players).every(a=>a.extracted||a.downed)){s.phase='won';event(s,'win','你们循着旧林道，平安走出了森林。',p.x,p.y);}
 }
}
export function getObjective(s){
 const POIS=getWorld(s).pois;
 if(s.phase==='won')return {title:'你们走出了森林',detail:'林道尽头，有人在等你们。',stage:5};
 if(s.phase==='lost')return {title:'森林吞没了信号',detail:'所有守夜人已倒下。重新开始。',stage:-1};
 if(s.progress.signal>=60)return {title:'前往旧林道撤离',detail:'西南方出口 · 所有仍能行动的同伴一起撤离',target:POIS.extraction,stage:4};
 if(s.progress.radio)return {title:'守住求救信号',detail:`电台发送中 · ${Math.max(0,Math.ceil(60-s.progress.signal))} 秒`,target:POIS.radio,stage:3};
 if(!s.progress.fuel&&!s.progress.generator)return {title:'搜寻燃油与保险丝',detail:'燃油在西北营地 · 保险丝在东南货车',target:POIS.camp,stage:0};
 if(!s.progress.fuse)return {title:'在翻覆货车找到保险丝',detail:'沿东南林道搜寻货车旁的工具箱',target:POIS.wreck,stage:1};
 if(!s.progress.generator)return {title:'启动小屋外的发电机',detail:'靠近发电机，按 E 加油',target:POIS.generator,stage:2};
 return {title:'修复并启动短波电台',detail:'返回小屋，在电台旁按 E',target:POIS.radio,stage:2};
}
function damageEnemy(s,e,n,p){if(!e.alive)return;e.hp-=n;e.stun=.25;e.alert=8;e.provokedUntil=s.time+12;e.target=p.id;effect(s,'blood',{x:e.x,y:e.y,life:.65,maxLife:.65,angle:p.angle});if(e.hp<=0){e.hp=0;e.alive=false;e.deadAt=s.time;p.score++;s.stats.kills++;effect(s,'kill',{x:e.x,y:e.y,life:.9,maxLife:.9});}}
function shoot(s,p,w){
 if(p.cooldown>0||p.reload>0)return;
 if(p.weapon==='flare'){if(p.flares<=0){p.cooldown=.5;return;}p.flares--;p.cooldown=1;s.flares.push({id:'f'+(++s.fxId),x:p.x+Math.cos(p.angle)*40,y:p.y+Math.sin(p.angle)*40,life:30,maxLife:30});effect(s,'flare',{x:p.x,y:p.y,life:.5});return;}
 if(p.weapon==='axe'){
  p.cooldown=.62;s.noise.push({x:p.x,y:p.y,r:180,life:1,kind:'axe'});effect(s,'slash',{x:p.x,y:p.y,angle:p.angle,life:.22,maxLife:.22});
  for(const e of s.enemies){if(!e.alive||dist(p,e)>62)continue;let da=Math.atan2(e.y-p.y,e.x-p.x)-p.angle;da=Math.atan2(Math.sin(da),Math.cos(da));if(Math.abs(da)<1.1&&clearRay(w,p,e,s.door))damageEnemy(s,e,36,p);}return;
 }
 if(p.ammo<=0){if(p.reserve>0)p.reload=1.8;else effect(s,'empty',{x:p.x,y:p.y,life:.2});p.cooldown=.4;return;}
 p.ammo--;p.cooldown=.68;s.stats.shots++;s.noise.push({x:p.x,y:p.y,r:550,life:2,kind:'shot'});effect(s,'muzzle',{x:p.x+Math.cos(p.angle)*19,y:p.y+Math.sin(p.angle)*19,angle:p.angle,life:.13,maxLife:.13});
 for(let i=0;i<5;i++){
  const a=p.angle+(i-2)*.055+(rand(s)-.5)*.04,len=360,end={x:p.x+Math.cos(a)*len,y:p.y+Math.sin(a)*len};
  let candidates=s.enemies.filter(e=>e.alive).map(e=>{const along=(e.x-p.x)*Math.cos(a)+(e.y-p.y)*Math.sin(a),side=Math.abs((e.x-p.x)*Math.sin(a)-(e.y-p.y)*Math.cos(a));return {e,along,side};}).filter(v=>v.along>0&&v.along<len&&v.side<15&&clearRay(w,p,v.e,s.door)).sort((a,b)=>a.along-b.along);
  if(candidates.length){const e=candidates[0].e;damageEnemy(s,e,17,p);end.x=e.x;end.y=e.y;}
  else {for(let q=12;q<len;q+=8){const point={x:p.x+Math.cos(a)*q,y:p.y+Math.sin(a)*q};if(blockedPoint(w,point.x,point.y,s.door)){end.x=point.x;end.y=point.y;break;}}}
  s.projectiles.push({id:++s.fxId,x:p.x,y:p.y,x2:end.x,y2:end.y,angle:a,life:.09,maxLife:.09});
 }
}
function hurt(s,p,n){if(p.hurt>0||p.downed||p.extracted||s.time<(p.safeUntil||0))return;p.hp=Math.max(0,p.hp-n);p.hurt=.85;s.stats.damageTaken+=n;effect(s,'hit',{x:p.x,y:p.y,life:.35,maxLife:.35});if(p.hp<=0){p.alive=false;p.downed=true;event(s,'down',p.name+' 倒下了。靠近后按 E 救援。',p.x,p.y);}}
function steerEnemy(w,e,target,s,dt,speed){
 const acceleration=1-Math.exp(-dt/w.encounters.walkAccelerationSeconds);e.speed=(e.speed||0)+(speed-(e.speed||0))*acceleration;
 let a=Math.atan2(target.y-e.y,target.x-e.x),moveDist=e.speed*dt;
 const options=[a,a+.55,a-.55,a+1.05,a-1.05,a+1.55,a-1.55];let moved=false;
 for(const q of options){let nx=e.x+Math.cos(q)*moveDist,ny=e.y+Math.sin(q)*moveDist;if(!collides(w,nx,ny,10,s.door)){e.x=nx;e.y=ny;e.angle=q;moved=true;break;}}
 if(!moved)e.wander+=dt;e.elevation=terrainHeight(w,e.x,e.y);
}
export function step(s,inputs={},dt=1/60){
 dt=clamp(Number(dt)||0,0,.1);if(s.phase==='won'||s.phase==='lost')return s;s.time+=dt;const w=getWorld(s),players=Object.values(s.players),environment=environmentAt(s),aggression=smooth((s.time-w.encounters.openingGrace)/30)*smooth((environment.night-.1)/.55);
 for(const p of players){
  const input=inputs[p.id]||{},pressed=k=>!!input[k]&&!p._buttons[k];p.lastSeen=s.time;
  p.hurt=Math.max(0,p.hurt-dt);p.cooldown=Math.max(0,p.cooldown-dt);
  if(!p.alive||p.extracted){p._buttons={interact:!!input.interact,reload:!!input.reload,useMed:!!input.useMed,flashlight:!!input.flashlight};continue;}
  if(Number.isFinite(input.angle))p.angle=input.angle;
  const weapons={1:'shotgun',2:'axe',3:'flare'};const weapon=weapons[input.weapon]||input.weapon;if(['shotgun','axe','flare'].includes(weapon))p.weapon=weapon;
  if(pressed('flashlight'))p.light=!p.light;
  if(pressed('interact'))interact(s,p.id);
  if(pressed('useMed')&&p.medkits>0&&p.hp<100){p.medkits--;p.hp=Math.min(100,p.hp+55);effect(s,'heal',{x:p.x,y:p.y,life:.8,maxLife:.8});event(s,'heal',p.name+' 使用了急救包',p.x,p.y);}
  if(pressed('reload')&&p.ammo<2&&p.reserve>0&&p.reload<=0)p.reload=1.8;
  if(p.reload>0){p.reload=Math.max(0,p.reload-dt);if(p.reload===0){const n=Math.min(2-p.ammo,p.reserve);p.ammo+=n;p.reserve-=n;}}
  let mx=clamp(Number(input.mx)||0,-1,1),my=clamp(Number(input.my)||0,-1,1),length=Math.hypot(mx,my);if(length>1){mx/=length;my/=length;}
  const moving=length>.1,sprinting=moving&&input.sprint&&p.stamina>3;let speed=sprinting?164:104;
  if(sprinting)p.stamina=Math.max(0,p.stamina-29*dt);else p.stamina=Math.min(100,p.stamina+18*dt);
  if(moving){const elevation=terrainHeight(w,p.x,p.y),rise=terrainHeight(w,p.x+mx*12,p.y+my*12)-elevation,grade=rise/(12*WORLD_SCALE);speed*=clamp(1-grade*.45,.65,1.05);move(w,p,mx*speed*dt,my*speed*dt,s.door);p.step+=dt*(sprinting?14:9);if(sprinting&&s.time%1<dt)s.noise.push({x:p.x,y:p.y,r:210,life:1,kind:'footstep'});}p.elevation=terrainHeight(w,p.x,p.y);
  if(input.fire)shoot(s,p,w);
  p._buttons={interact:!!input.interact,reload:!!input.reload,useMed:!!input.useMed,flashlight:!!input.flashlight};
 }
 const living=players.filter(p=>p.alive&&!p.extracted);
 for(const e of s.enemies){
  if(!e.alive)continue;e.attackCd=Math.max(0,e.attackCd-dt);e.stun=Math.max(0,e.stun-dt);if(e.stun>0)continue;e.alert=Math.max(0,e.alert-dt);
  const candidate=aggression>.01?living.filter(p=>dist(e,p)<(115+215*environment.night)*(p.light?1:.68)&&clearRay(w,e,p,s.door)).sort((a,b)=>dist(e,a)-dist(e,b))[0]:null;
  e.notice=clamp((e.notice||0)+(candidate?dt*(.55+environment.threat)*aggression:-dt*.4),0,1);
  let target=candidate&&e.notice>=1?candidate:null;
  if(!target&&e.target&&s.players[e.target]?.alive&&e.alert>0&&(e.provokedUntil>s.time||aggression>.1))target=s.players[e.target];
  if(target){e.alert=7;e.target=target.id;}else {e.target=null;target=s.noise.filter(n=>dist(e,n)<n.r&&(aggression>.2||n.kind==='shot')).sort((a,b)=>dist(e,a)-dist(e,b))[0];if(!target&&e.directedUntil>s.time&&aggression>.1)target=e.destination;}
  const flare=s.flares.find(f=>dist(e,f)<125);
  if(flare){target={x:e.x+(e.x-flare.x),y:e.y+(e.y-flare.y)};e.alert=0;}
  if(target){const dd=dist(e,target);let navigation=target;
   const cabin=w.buildings[0],bx=cabin.x,by=cabin.y,ex=bx+cabin.w,ey=by+cabin.h,door=w.cabinDoor;
   const targetInside=target.x>bx&&target.x<ex&&target.y>by&&target.y<ey,enemyInside=e.x>bx+12&&e.x<ex-12&&e.y>by+12&&e.y<ey-12;
   if(targetInside&&!enemyInside){
    if(e.y<ey+40&&(e.x<door.x-50||e.x>door.x+50))navigation={x:e.x<door.x?bx-35:ex+34,y:ey+50};
    else navigation={x:door.x,y:e.y>ey+20?ey+15:ey-40};
   }
   if(dd>22)steerEnemy(w,e,navigation,s,dt,(e.type==='crawler'?66:49)*(.8+.2*environment.threat));
   const canStrike=target.id&&s.players[target.id]&&dd<28&&e.attackCd<=0;e.attackWindup=canStrike?(e.attackWindup||0)+dt:0;
   if(e.attackWindup>=.8){hurt(s,target,e.type==='crawler'?15:20);e.attackWindup=0;e.attackCd=1.6;effect(s,'enemyAttack',{x:e.x,y:e.y,angle:e.angle,life:.3,maxLife:.3});}
   if(!s.door.open&&s.door.hp>0&&dist(e,{x:door.x,y:ey+5})<53&&e.attackCd<=0){s.door.hp=Math.max(0,s.door.hp-13);e.attackCd=1.3;effect(s,'wood',{...door,life:.4});if(s.door.hp<=0){s.door.open=true;event(s,'danger','木门被撞碎了。',door.x,door.y);}}
  }else {e.attackWindup=0;e.wanderTime-=dt;if(e.wanderTime<=0){e.wander=rand(s)*TAU;e.wanderTime=3+rand(s)*5;}const t={x:e.x+Math.cos(e.wander)*50,y:e.y+Math.sin(e.wander)*50};steerEnemy(w,e,t,s,dt,(e.type==='crawler'?9:6)*(.5+.5*environment.night));}
 }
 if(s.progress.radio&&s.progress.signal<60){s.progress.signal=Math.min(60,s.progress.signal+dt);if(s.progress.signal===60){s.phase='extract';event(s,'objective','收到回应。向旧林道出口撤离！',w.pois.extraction.x,w.pois.extraction.y);}}
 s.waveTimer-=dt;
 if(s.waveTimer<=0&&living.length){
  s.waveTimer=30-14*environment.threat+rand(s)*8;
  if(aggression>.15){
   const center=s.progress.radio?w.anchors.doorOutside:living[Math.floor(rand(s)*living.length)];
   const eligible=s.enemies.filter(e=>e.alive&&e.alert<=0&&e.directedUntil<=s.time&&living.every(p=>dist(e,p)>=w.encounters.activationDistance)).sort((a,b)=>dist(a,center)-dist(b,center));
   const count=Math.min(eligible.length,s.progress.radio?Math.min(3,1+living.length):1);
   for(const e of eligible.slice(0,count)){e.destination={x:center.x,y:center.y};e.directedUntil=s.time+35+environment.threat*20;}
  }
 }
 for(const list of [s.fx,s.projectiles,s.flares,s.noise]){for(const a of list)a.life-=dt;for(let i=list.length-1;i>=0;i--)if(list[i].life<=0)list.splice(i,1);}
 if(s.enemies.length>45)s.enemies=s.enemies.filter(e=>e.alive||s.time-e.deadAt<50);
 if(players.length&&players.every(p=>p.downed||p.extracted)&&players.some(p=>p.extracted)&&s.phase!=='won'){s.phase='won';event(s,'win','你们循着旧林道，平安走出了森林。',w.pois.extraction.x,w.pois.extraction.y);}
 if(players.length&&players.every(p=>p.downed||p.extracted)&&!players.some(p=>p.extracted)){s.phase='lost';event(s,'lost','最后一点光熄灭了。',w.spawn.x,w.spawn.y);}
 return s;
}
export function snapshot(s){const copy=JSON.parse(JSON.stringify(s));delete copy.rng;delete copy.noise;for(const p of Object.values(copy.players))delete p._buttons;return copy;}
export function quickDemoInput(s,id){
 // Explicit cinematic automation for previews; never used to impersonate online players.
 const p=s.players[id];if(!p)return{};const t=s.time,w=getWorld(s);const targets=[w.anchors.doorInside,w.anchors.doorOutside,w.anchors.generator,w.pois.camp];const goal=targets[Math.min(targets.length-1,Math.floor(t/5))],dx=goal.x-p.x,dy=goal.y-p.y,dd=Math.hypot(dx,dy);
 const enemy=s.enemies.filter(e=>e.alive&&dist(p,e)<270).sort((a,b)=>dist(p,a)-dist(p,b))[0];return {mx:dd>14?dx/dd:0,my:dd>14?dy/dd:0,angle:enemy?Math.atan2(enemy.y-p.y,enemy.x-p.x):.5+Math.sin(t*.25)*1.2,fire:!!enemy,reload:p.ammo===0};
}
