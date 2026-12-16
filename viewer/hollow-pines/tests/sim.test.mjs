import assert from 'node:assert/strict';
import {existsSync} from 'node:fs';
const {createWorld,createState,getWorld,addPlayer,step,interact,getObjective,getInteractionHint,collides,WORLD,snapshot,terrainHeight,terrainSample,environmentAt}=await import(existsSync(new URL('../shared.js',import.meta.url))?'../shared.js':'../dist/shared.js');
let checks=0;function check(name,fn){fn();checks++;console.log('PASS',name);}
const place=(p,target)=>{p.x=target.x;p.y=target.y;};
const seeds=[0,1,42,73013,73014,912345,4294967295];
check('shared environment is deterministic, configurable, normalized and starts in a dry warm afternoon',()=>{
 const state=createState(73013),before=JSON.stringify(state),a=environmentAt(state);assert.equal(a.hour,15);assert.equal(a.day,1);assert.equal(a.phase,'day');assert.equal(a.daylight,1);assert.equal(a.night,0);assert.equal(a.rain,0);assert(a.wind<.3);assert(a.threat<.1);assert.equal(JSON.stringify(state),before,'Reading the environment never consumes RNG or changes state');assert.deepEqual(a,environmentAt(snapshot(state)));
 for(const seed of seeds)for(let time=0;time<=1440;time+=20){const s=createState(seed);s.time=time;const env=environmentAt(s);for(const key of ['daylight','twilight','night','rain','wind','threat'])assert(Number.isFinite(env[key])&&env[key]>=0&&env[key]<=1,key);assert(Math.abs(env.daylight+env.night-1)<1e-12);assert.deepEqual(env,environmentAt({...s}));}
 const custom=createState(42,{cycle:{secondsPerDay:360,startHour:6,weatherPeriod:180}});assert.equal(environmentAt(custom).phase,'dawn');custom.time=180;assert.equal(environmentAt(custom).hour,18);assert.equal(environmentAt(custom).phase,'dusk');assert.deepEqual(snapshot(custom).cycle,custom.cycle);
 assert(environmentAt({...state,cycle:{...state.cycle,startHour:23}}).threat>.8);
});
check('daylight and weather remain continuous at dusk, midnight, dawn and cycle boundaries',()=>{
 const s=createState();const phases=new Set();for(let time=0;time<=720;time+=5){s.time=time;phases.add(environmentAt(s).phase);}
 assert.deepEqual([...phases].sort(),['dawn','day','dusk','night']);
 for(const time of [60,90,135,270,435,495,720,960,1440]){s.time=time-.001;const a=environmentAt(s);s.time=time+.001;const b=environmentAt(s);for(const key of ['daylight','twilight','night','rain','wind','threat'])assert(Math.abs(a[key]-b[key])<.001,`${key} must blend continuously at ${time}`);}
 s.time=720;assert.equal(environmentAt(s).hour,15);assert.equal(environmentAt(s).day,2);
});
check('procedural worlds are deterministic and change layout with seed',()=>{
 assert.deepEqual(createWorld(73013),createWorld(73013));
 const other=createWorld(73014);assert.notDeepEqual(WORLD.pois,other.pois);assert.notDeepEqual(WORLD.paths,other.paths);assert.notDeepEqual(WORLD.trees,other.trees);
 assert(WORLD.trees.length>100);assert(WORLD.paths.length>=4);
 assert.notEqual(terrainHeight(WORLD,400,400),terrainHeight(other,400,400));
});
check('all generated spawns, supplies and interaction anchors are walkable',()=>{
 for(const seed of seeds){const s=createState(seed),w=getWorld(s);for(let i=0;i<4;i++){const p=addPlayer(s,'p'+i);assert.equal(collides(w,p.x,p.y,10,s.door),false,`seed ${seed} spawn ${i}`);}
 for(const [id,p] of [...Object.entries(w.anchors),...s.loot.map(l=>[l.id,l])])assert.equal(collides(w,p.x,p.y,10,s.door),false,`seed ${seed} anchor ${id}`);}
});
check('shared metre heightfield is continuous, terrain masks finite and cabin foundation flat',()=>{
 for(const seed of seeds){const w=getWorld(seed),c=w.buildings[0];for(const p of [w.spawn,...w.spawns,...Object.values(w.anchors).filter(p=>p.x>c.x&&p.x<c.x+c.w&&p.y>c.y&&p.y<c.y+c.h)])assert(Math.abs(terrainHeight(w,p.x,p.y)-c.foundationHeight)<1e-9);
 let lo=Infinity,hi=-Infinity;for(let y=80;y<w.height;y+=160)for(let x=80;x<w.width;x+=160){const a=terrainSample(w,x,y);assert(Number.isFinite(a.height)&&Number.isFinite(a.slope));assert(a.pathMask>=0&&a.pathMask<=1&&a.clearingMask>=0&&a.clearingMask<=1);assert(Math.abs(terrainHeight(w,x+.01,y)-a.height)<.01,'No terrain step at sample');lo=Math.min(lo,a.height);hi=Math.max(hi,a.height);}assert(hi-lo>1,'Generated terrain must have real elevation variation');}
});
check('diagonal movement is normalized; sprint spends stamina',()=>{const a=createState(),b=createState();a.enemies=[];b.enemies=[];const p=addPlayer(a,'p'),q=addPlayer(b,'q');const x=p.x,y=p.y;for(let i=0;i<15;i++){step(a,{p:{mx:1,my:1}},1/60);step(b,{q:{mx:1,my:0,sprint:true}},1/60);}assert(Math.hypot(p.x-x,p.y-y)<27);assert(q.stamina<100);assert(q.x-x>p.x-x);assert.equal(p.elevation,terrainHeight(WORLD,p.x,p.y));});
check('generated cabin walls stop movement',()=>{const s=createState();s.enemies=[];const p=addPlayer(s,'p'),c=WORLD.buildings[0];p.x=c.x+c.w-34;p.y=c.y+c.h*.5;for(let i=0;i<120;i++)step(s,{p:{mx:1}},1/60);assert(p.x<c.x+c.w-20);});
check('action rising edges toggle light only once',()=>{const s=createState();s.enemies=[];const p=addPlayer(s,'p');for(let i=0;i<10;i++)step(s,{p:{flashlight:true}},1/60);assert.equal(p.light,false);step(s,{p:{}},1/60);step(s,{p:{flashlight:true}},1/60);assert.equal(p.light,true);});
check('fuel/fuse objectives use each state seed and the complete chain is achievable',()=>{
 for(const seed of [73013,912345]){const s=createState(seed),w=getWorld(s);s.enemies=[];s.waveTimer=9999;const p=addPlayer(s,'p');place(p,s.loot.find(l=>l.id==='fuel-camp'));assert.equal(getInteractionHint(s,'p').id,'fuel-camp');interact(s,'p');assert.equal(s.progress.fuel,1);place(p,s.loot.find(l=>l.id==='fuse-wreck'));interact(s,'p');assert.equal(s.progress.fuse,1);place(p,w.anchors.generator);interact(s,'p');assert(s.progress.generator);place(p,w.anchors.radio);interact(s,'p');assert(s.progress.radio);s.waveTimer=9999;for(let i=0;i<601;i++)step(s,{},.1);assert.equal(s.phase,'extract');assert.deepEqual(getObjective(s).target,w.pois.extraction);place(p,w.pois.extraction);interact(s,'p');assert.equal(s.phase,'won');}
});
check('pickup is shared exactly once',()=>{const s=createState();const p=addPlayer(s,'a'),q=addPlayer(s,'b'),fuel=s.loot.find(l=>l.id==='fuel-camp');place(p,fuel);place(q,fuel);interact(s,'a');interact(s,'b');assert.equal(s.progress.fuel,1);});
check('shotgun hits, consumes shells and reloads with reserve',()=>{const s=createState();const p=addPlayer(s,'p'),c=WORLD.pois.cabin;p.x=c.x-30;p.y=c.y;p.angle=0;s.enemies=[{id:'e-test',type:'stalker',x:p.x+50,y:p.y,hp:65,maxHp:65,alive:true,attackCd:0,stun:0,alert:0,wander:0,wanderTime:1}];step(s,{p:{fire:true,angle:0}},1/60);assert.equal(p.ammo,1);assert.equal(s.enemies[0].alive,false);assert.equal(s.stats.kills,1);step(s,{p:{reload:true}},1/60);for(let i=0;i<120;i++)step(s,{p:{}},1/60);assert.equal(p.ammo,2);assert.equal(p.reserve,17);});
check('fallen teammates can be revived; team must all leave',()=>{const s=createState();s.enemies=[];const p=addPlayer(s,'a'),q=addPlayer(s,'b');q.x=p.x+20;q.y=p.y;q.downed=true;q.alive=false;q.hp=0;interact(s,'a');assert(q.alive);assert.equal(q.hp,40);s.progress.signal=60;place(p,WORLD.pois.extraction);place(q,{x:p.x+45,y:p.y});interact(s,'a');assert.notEqual(s.phase,'won');interact(s,'b');assert.equal(s.phase,'won');});
check('snapshot retains world seed and excludes private simulation bookkeeping',()=>{const s=createState(42);addPlayer(s,'p');const o=snapshot(s);assert.equal(o.seed,42);assert.equal(o.rng,undefined);assert.equal(o.players.p._buttons,undefined);assert(o.loot.length>0);assert.deepEqual(getWorld(o).pois,getWorld(s).pois);});
check('residents begin far from all spawn points and daytime is unprovoked and calm',()=>{
 for(const seed of seeds){const s=createState(seed),w=getWorld(s);assert(s.enemies.length>=12&&s.enemies.length<=w.encounters.population);for(const e of s.enemies){assert(e.resident);for(const p of w.spawns)assert(Math.hypot(e.x-p.x,e.y-p.y)>=w.encounters.initialDistance);}}
 const s=createState(),p=addPlayer(s,'peaceful'),e=s.enemies[0];s.enemies=[e];e.x=p.x+25;e.y=p.y;s.waveTimer=0;
 for(let i=0;i<400;i++)step(s,{},.1);
 assert.equal(p.hp,100);assert.equal(e.target,null);assert.equal(s.enemies.length,1);assert.equal(s.stats.damageTaken,0);
});
check('night director only moves persistent residents, never spawns or teleports close to players',()=>{
 const s=createState(42,{cycle:{startHour:23}}),p=addPlayer(s,'observer');s.time=90;p.hurt=1000;s.progress.radio=true;s.progress.signal=60;s.phase='extract';const ids=s.enemies.map(e=>e.id).sort();let activated=0;
 for(let frame=0;frame<180;frame++){const previous=new Map(s.enemies.map(e=>[e.id,{x:e.x,y:e.y,directedUntil:e.directedUntil}]));s.waveTimer=0;step(s,{},.1);assert.deepEqual(s.enemies.map(e=>e.id).sort(),ids,'No resident may be added during play');for(const e of s.enemies){const old=previous.get(e.id);assert(Math.hypot(e.x-old.x,e.y-old.y)<=6.61,'Residents walk at bounded speed without a teleport/charge');if(e.directedUntil>old.directedUntil){activated++;assert(Math.hypot(e.x-p.x,e.y-p.y)>=getWorld(s).encounters.activationDistance-6.61);}}}
 assert(activated>0,'The night director must actually activate an existing distant resident');
});
check('new arrivals have bounded protection and melee requires a visible windup',()=>{
 const s=createState(73013,{cycle:{startHour:23}});s.time=60;const p=addPlayer(s,'late-arrival'),e=s.enemies[0];s.enemies=[e];s.waveTimer=9999;e.x=p.x+23;e.y=p.y;e.target=p.id;e.alert=30;e.provokedUntil=1000;e.notice=1;
 for(let i=0;i<119;i++)step(s,{},.1);assert.equal(p.hp,100,'Joining near an existing threat must not cause immediate damage');
 for(let i=0;i<30;i++)step(s,{},.1);assert(p.hp<100,'Protection is temporary and normal combat remains real');assert(e.attackWindup>=0);
});
check('generated paths allow travel to every required supply and objective for seven seeds',()=>{
 const gs=20;for(const seed of seeds){const s=createState(seed),w=getWorld(s),cols=Math.ceil(w.width/gs),rows=Math.ceil(w.height/gs),start={x:Math.floor(w.spawn.x/gs),y:Math.floor(w.spawn.y/gs)},queue=[start],seen=new Set([start.y*cols+start.x]);
 const blocked=new Uint8Array(cols*rows);for(let y=0;y<rows;y++)for(let x=0;x<cols;x++)blocked[y*cols+x]=collides(w,x*gs+gs/2,y*gs+gs/2,9,{open:true})?1:0;
 for(let k=0;k<queue.length;k++){const{x,y}=queue[k];for(const[dx,dy]of[[1,0],[-1,0],[0,1],[0,-1]]){const nx=x+dx,ny=y+dy,key=ny*cols+nx;if(nx<0||ny<0||nx>=cols||ny>=rows||seen.has(key)||blocked[key])continue;seen.add(key);queue.push({x:nx,y:ny});}}
 const targets=[...s.loot,...Object.values(w.anchors),w.pois.extraction];for(const target of targets){const tx=Math.floor(target.x/gs),ty=Math.floor(target.y/gs);let reachable=false;for(let dy=-1;dy<=1;dy++)for(let dx=-1;dx<=1;dx++)if(seen.has((ty+dy)*cols+tx+dx))reachable=true;assert(reachable,`seed ${seed} must reach ${target.id||JSON.stringify(target)}`);}}
});
console.log(JSON.stringify({passed:checks,proceduralSeeds:seeds,trees:WORLD.trees.length,obstacles:WORLD.obstacles.length,pois:Object.keys(WORLD.pois).length,heightUnits:'metres'}));
