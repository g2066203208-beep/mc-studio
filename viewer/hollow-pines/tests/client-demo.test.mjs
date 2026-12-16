/** Behavioral QA for the actual shipped demo controller, not mocked game progress.
 * Run: node tests/client-demo.test.mjs
 * The narrow extraction isolates browser-free AI routines from client.js.
 */
import assert from 'node:assert/strict';
import fs from 'node:fs';
const moduleRoot = fs.existsSync(new URL('../shared.js', import.meta.url)) ? '../' : '../dist/';
const Sim = await import(moduleRoot + 'shared.js');
const { ForestAudio } = await import(moduleRoot + 'audio.js');

const source = fs.readFileSync(new URL(moduleRoot + 'client.js', import.meta.url), 'utf8');
const demoStartBody=source.slice(source.indexOf('async function startDemo'),source.indexOf('async function returnMenu'));
const demoHourMatch=demoStartBody.match(/startHour\s*:\s*([0-9.]+)/);
assert(demoHourMatch,'The shipped automatic demo must declare its actual cycle start hour');
const demoCycle={startHour:Number(demoHourMatch[1])};
assert.equal(demoCycle.startHour,17.2,'The cinematic demo starts in warm late afternoon, while normal play uses its own defaults');
const start = source.indexOf('const GRID=24');
const end = source.indexOf('function processStateFeedback');
assert(start > 0 && end > start, 'Live demo-controller boundaries must exist');
const neutral = source.split('\n').find(line => line.startsWith('const neutral ='));
assert(neutral, 'Use the live neutral-input function');
const liveController = source.slice(start, end);
const runnerFor = world => new Function('Sim', 'world', 'clamp', `
let state;
const demoBrains = new Map();
${neutral}
${liveController}
return function run(s) {
  state=s;
  const transitions=[],environmentTransitions=[];
  let previous='';
  let previousEnvironment='';
  for (let frame=0; frame<60*180; frame++) {
    const inputs={};
    for(const id of Object.keys(s.players)) inputs[id]=autopilot(id,1/60);
    Sim.step(s,inputs,1/60);
    const environment=Sim.environmentAt(s);
    if(environment.phase!==previousEnvironment){previousEnvironment=environment.phase;environmentTransitions.push({time:Number(s.time.toFixed(2)),hour:Number(environment.hour.toFixed(3)),phase:environment.phase,daylight:Number(environment.daylight.toFixed(4)),night:Number(environment.night.toFixed(4))});}
    const checkpoint=[s.phase,s.progress.fuel,s.progress.fuse,s.progress.generator,s.progress.radio].join(':');
    if(checkpoint!==previous){previous=checkpoint;transitions.push({time:Number(s.time.toFixed(2)),phase:s.phase,progress:JSON.parse(JSON.stringify(s.progress))});}
    if(s.phase==='won'||s.phase==='lost') break;
  }
  return {state:s,transitions,environmentTransitions};
};`)(Sim, world, (v,a,b)=>Math.max(a,Math.min(b,v)));
const game=Sim.createState(Sim.SEED,{cycle:demoCycle});
assert(Sim.environmentAt(game).daylight>.9,'The actual automatic demo opens with warm light');
assert.equal(Sim.environmentAt(Sim.createState()).hour,15,'Normal solo/online state still starts at 15:00');
Sim.addPlayer(game,'demo-guide','余烬 · 演示 AI');
Sim.addPlayer(game,'demo-partner','白桦 · 演示 AI');
const {state,transitions,environmentTransitions}=runnerFor(Sim.WORLD)(game);
if(state.phase!=='won')console.error(JSON.stringify({demoFailure:{seed:state.seed,time:state.time,progress:state.progress,players:Object.values(state.players).map(p=>({id:p.id,x:p.x,y:p.y,hp:p.hp,ammo:p.ammo,reserve:p.reserve})),transitions}},null,2));
assert.equal(state.phase,'won','Demo AI must complete the real survival loop');
assert.equal(state.progress.generator,true);
assert.equal(state.progress.radio,true);
assert.equal(state.progress.signal,60,'The full 60-second defence is simulated');
assert.deepEqual([...state.progress.extracted].sort(),['demo-guide','demo-partner']);
assert(state.time>60&&state.time<180,'Demo advances real time and finishes within three minutes');
assert(state.stats.shots>0,'Demo includes actual combat, not just movement');
assert(environmentTransitions.some(e=>e.phase==='night'),'The real simulation reaches night before the demo ends');
assert.equal(Sim.environmentAt(state).phase,'night');
assert(transitions.some(t=>t.progress.fuel>0),'Fuel is actually collected before consumption');
assert(transitions.some(t=>t.progress.fuse>0),'Fuse is actually collected before consumption');
const seededGame=Sim.createState(42,{cycle:demoCycle});Sim.addPlayer(seededGame,'demo-guide','Seeded guide');Sim.addPlayer(seededGame,'demo-partner','Seeded partner');
const seededResult=runnerFor(Sim.getWorld(seededGame))(seededGame);
assert.equal(seededResult.state.phase,'won','The live demo controller must also finish a different procedural world');
assert.equal(seededResult.state.progress.extracted.length,2);
assert(seededResult.environmentTransitions.some(e=>e.phase==='night'));

// Regression for WORLD.pois being an object, the concrete runtime failure found in browser QA.
globalThis.localStorage={getItem:()=>null,setItem:()=>{}};
const sound = new ForestAudio();
sound.ctx={currentTime:0};sound.ready=true;
let threatSet=false,engineSet=false;
sound.threatGain={gain:{setTargetAtTime(){threatSet=true;}}};
sound.engineGain={gain:{setTargetAtTime(){engineSet=true;}}};
sound.noise=()=>{};sound.tone=()=>{};
const audioState=Sim.createState();Sim.addPlayer(audioState,'listener','Listener');
const listener=audioState.players.listener;
sound.lastPos={x:listener.x-2,y:listener.y};sound.elapsed=2;
assert.doesNotThrow(()=>sound.update(audioState,listener,1/60,Sim.WORLD),'Audio accepts real WORLD props/buildings/POIS schema');
assert(threatSet&&engineSet,'Both ambient buses receive updates');
console.log(JSON.stringify({
  test:'actual shipped client AI + audio world-shape regression',
  result:'PASS',
  demo:{seed:state.seed,cycle:state.cycle,phase:state.phase,seconds:Number(state.time.toFixed(2)),players:state.progress.extracted.length,shots:state.stats.shots,kills:state.stats.kills,transitions,environmentTransitions},
  differentSeedDemo:{seed:seededGame.seed,phase:seededGame.phase,seconds:Number(seededGame.time.toFixed(2)),shots:seededGame.stats.shots,players:seededGame.progress.extracted.length,environmentTransitions:seededResult.environmentTransitions},
  caveat:'Logic QA only. Does not establish visual rendering or cross-device WebRTC compatibility.'
},null,2));
