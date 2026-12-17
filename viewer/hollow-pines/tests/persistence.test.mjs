import test from 'node:test';
import assert from 'node:assert/strict';
import * as Sim from '../shared.js';
import {SAVE_KEY,BACKUP_KEY,createSoloRecord,decodeSoloRecord,readSoloSave,writeSoloSave,validateSoloState} from '../persistence.js';

class MemoryStorage {
  constructor(){this.data=new Map();this.fail=null;}
  getItem(key){if(this.fail==='read')throw new Error('Denied');return this.data.get(key)??null;}
  setItem(key,value){if(this.fail===key)throw Object.assign(new Error('Full'),{name:'QuotaExceededError'});this.data.set(key,String(value));}
}
function game(seed=73013){const state=Sim.createState(seed);Sim.addPlayer(state,'local','巡林员');return{state,playerId:'local',mode:'solo',runId:'test-run-'+seed,savedAt:1800000000000};}
function recordAtCheckpoint(){
  const g=game(42),s=g.state,p=s.players.local,w=Sim.getWorld(s);
  // Exercise the actual collection / combat / reload rules before the checkpoint.
  p.x=w.anchors.ammo.x;p.y=w.anchors.ammo.y;
  Sim.step(s,{local:{interact:true}},1/60);
  Sim.step(s,{local:{fire:true,angle:0}},1/60);
  Sim.step(s,{local:{reload:true}},1/60);
  s.cycle.startHour=23;s.time=130;s.progress.generator=true;s.progress.radio=true;s.phase='signal';s.progress.signal=12.75;
  s.door={open:false,hp:101};s.waveTimer=4.5;
  s.enemies[0].destination={x:p.x+120,y:p.y};s.enemies[0].directedUntil=165;s.enemies[0].notice=.75;s.enemies[0].alert=4;
  return g;
}

test('full single-player checkpoint retains loot, RNG, threat, doors, day cycle and in-flight actions',()=>{
  const g=recordAtCheckpoint(),original=structuredClone(g.state),r=createSoloRecord(g),decoded=decodeSoloRecord(JSON.stringify(r));
  assert.equal(decoded.status,'ready');
  const restored=decoded.record.state;original.players.local._buttons={};
  assert.deepEqual(restored,original);
  assert.equal(restored.loot.find(l=>l.id==='ammo-start').taken,true);
  assert.equal(restored.players.local.ammo,1);assert.equal(restored.players.local.reserve,26);
  assert(restored.players.local.reload>1.7);assert(restored.noise.length>0);assert(restored.projectiles.length>0);
  assert.equal(restored.progress.signal,12.75);assert.equal(restored.door.open,false);assert.equal(restored.door.hp,101);
  assert.equal(restored.enemies[0].directedUntil,165);assert.equal(restored.enemies.length,g.state.enemies.length);
  assert.deepEqual(Sim.environmentAt(restored),Sim.environmentAt(original));
  // Real simulation on both sides must produce exactly the same subsequent world.
  for(let i=0;i<900;i++){
    const input={local:{mx:i<40?.2:0,my:0,fire:i%100===0,angle:0,reload:i%100===2}};
    Sim.step(original,input,1/60);Sim.step(restored,input,1/60);
  }
  assert.deepEqual(restored,original);
});

test('release does not replay held input or grant new arrival immunity',()=>{
  const g=game();g.state.players.local._buttons={interact:true,reload:true,useMed:true,flashlight:true};g.state.players.local.safeUntil=12;g.state.time=100;
  const r=decodeSoloRecord(JSON.stringify(createSoloRecord(g))).record;
  assert.deepEqual(r.state.players.local._buttons,{});assert.equal(r.state.players.local.safeUntil,12);assert.equal(r.state.time,100);
  assert.deepEqual(g.state.players.local._buttons,{interact:true,reload:true,useMed:true,flashlight:true},'saving does not mutate the running world');
});

test('ended runs retain their ending; loading is not resurrection or a fresh population',()=>{
  for(const phase of ['won','lost']){
    const g=game();g.state.phase=phase;g.state.players.local.extracted=phase==='won';g.state.players.local.downed=phase==='lost';
    if(phase==='lost'){g.state.players.local.alive=false;g.state.players.local.hp=0;}
    else g.state.progress.extracted=['local'];
    const r=decodeSoloRecord(JSON.stringify(createSoloRecord(g))).record;
    Sim.step(r.state,{local:{fire:true,mx:1}},.1);assert.deepEqual(r.state,g.state);
  }
});

test('menu, demo, network snapshots and multiple players cannot replace a solo save',()=>{
  const storage=new MemoryStorage(),g=game();const first=writeSoloSave(storage,g,null);assert(first.ok);
  for(const mode of ['menu','demo','online'])assert.equal(writeSoloSave(storage,{...g,mode},first.raw).status,'not-solo');
  const snapshot=Sim.snapshot(g.state);assert.equal(validateSoloState(snapshot),false,'network snapshots lack authoritative RNG/noise/buttons');
  assert.equal(writeSoloSave(storage,{...g,state:snapshot},first.raw).status,'invalid-state');
  const multi=structuredClone(g.state);Sim.addPlayer(multi,'guest','同伴');assert.equal(writeSoloSave(storage,{...g,state:multi},first.raw).status,'invalid-state');
  const preview=Sim.createState();Sim.addPlayer(preview,'preview','预览');assert.equal(writeSoloSave(storage,{...g,state:preview,playerId:'preview'},first.raw).status,'invalid-state');
  assert.equal(storage.getItem(SAVE_KEY),first.raw);
});

test('atomic primary writes keep the old good save when quota is exceeded',()=>{
  const storage=new MemoryStorage(),g=game(),first=writeSoloSave(storage,g,null);assert(first.ok);
  Sim.step(g.state,{local:{mx:1}},.1);storage.fail=SAVE_KEY;
  const failed=writeSoloSave(storage,g,first.raw);assert.equal(failed.status,'quota');assert.equal(failed.ok,false);
  assert.equal(storage.getItem(SAVE_KEY),first.raw);assert.equal(readSoloSave(storage).record.state.time,0);
  storage.fail=null;assert(writeSoloSave(storage,g,first.raw).ok);
});

test('backup failure is explicit but a successfully committed primary remains usable',()=>{
  const storage=new MemoryStorage(),g=game(),first=writeSoloSave(storage,g,null);assert(first.ok);
  Sim.step(g.state,{},.1);storage.fail=BACKUP_KEY;const second=writeSoloSave(storage,g,first.raw);
  assert(second.ok);assert.equal(second.backup,false);assert.equal(readSoloSave(storage).record.state.time,.1);
});

test('a damaged primary offers a validated previous checkpoint without deleting either record',()=>{
  const storage=new MemoryStorage(),g=game(),first=writeSoloSave(storage,g,null);assert(first.ok);
  Sim.step(g.state,{},.1);const second=writeSoloSave(storage,g,first.raw);assert(second.ok);
  storage.setItem(SAVE_KEY,'{"interrupted":');const saved=readSoloSave(storage);
  assert.equal(saved.status,'recovered');assert.equal(saved.source,'backup');assert.equal(saved.currentStatus,'invalid');assert.equal(saved.record.state.time,0);
  assert.equal(storage.getItem(SAVE_KEY),'{"interrupted":');assert.equal(storage.getItem(BACKUP_KEY),first.raw);
  const restored=writeSoloSave(storage,{...g,state:saved.record.state},saved.raw);assert(restored.ok);assert.equal(readSoloSave(storage).status,'ready');
});

test('unsupported versions, malformed state, invalid data and corrupt checksums are reported',()=>{
  const good=createSoloRecord(game());
  for(const version of [0,2])assert.equal(decodeSoloRecord(JSON.stringify({...good,version})).status,'unsupported');
  assert.equal(decodeSoloRecord(JSON.stringify({...good,state:{...good.state,version:2}})).status,'unsupported');
  assert.equal(decodeSoloRecord('{invalid').status,'invalid');assert.equal(decodeSoloRecord('x'.repeat(2*1024*1024+1)).status,'invalid');
  const changed=structuredClone(good);changed.state.players.local.reserve++;assert.equal(decodeSoloRecord(JSON.stringify(changed)).status,'invalid');
  for(const mutate of [s=>delete s.rng,s=>s.players.local.hp=NaN,s=>s.noise=null,s=>s.players.local.weapon='missing',s=>s.enemies[0].destination='bad',s=>s.loot[0].taken='false',s=>s.players.local._buttons=null]){
    const g=game();mutate(g.state);assert.equal(validateSoloState(g.state),false);assert.throws(()=>createSoloRecord(g));
  }
  const unsafe=JSON.parse(JSON.stringify(good.state).replace('"door":{','"door":{"__proto__":{},'));assert.equal(validateSoloState(unsafe),false);
});

test('unavailable storage never throws or falsely claims a successful save',()=>{
  assert.equal(readSoloSave(null).status,'unavailable');assert.equal(writeSoloSave(null,game(),null).status,'unavailable');
  const storage=new MemoryStorage();storage.fail='read';assert.equal(readSoloSave(storage).status,'unavailable');assert.equal(writeSoloSave(storage,game(),null).status,'unavailable');
});

test('two pages cannot silently overwrite each other after their last known revision',()=>{
  const storage=new MemoryStorage(),a=game(73013),b=game(42),first=writeSoloSave(storage,a,null);assert(first.ok);
  const replacement=writeSoloSave(storage,b,first.raw);assert(replacement.ok);
  const stale=writeSoloSave(storage,a,first.raw);assert.equal(stale.status,'conflict');assert.equal(stale.ok,false);
  assert.equal(readSoloSave(storage).record.runId,b.runId);assert.equal(storage.getItem(SAVE_KEY),replacement.raw);
});
