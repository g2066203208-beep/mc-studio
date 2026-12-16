/** Mocked graph/lifetime QA; not listening or real audio rendering evidence. */
import assert from 'node:assert/strict';
import fs from 'node:fs/promises';
import {existsSync} from 'node:fs';
const moduleRoot=existsSync(new URL('../shared.js',import.meta.url))?'../':'../dist/';
const Sim=await import(moduleRoot+'shared.js');
const {ForestAudio}=await import(moduleRoot+'audio.js');
class Param {constructor(v=0){this.value=v;this.events=[];} record(method,v,t,extra){assert(Number.isFinite(v));assert(Number.isFinite(t));this.events.push({method,v,t,extra});this.value=v;}setTargetAtTime(v,t,s){assert(s>0);this.record('target',v,t,s);}setValueAtTime(v,t){this.record('set',v,t);}exponentialRampToValueAtTime(v,t){assert(v>0);this.record('exponential',v,t);}linearRampToValueAtTime(v,t){this.record('linear',v,t);}cancelAndHoldAtTime(t){this.events.push({method:'hold',t});}cancelScheduledValues(t){this.events.push({method:'cancel',t});}}
class Node {constructor(ctx,type){this.ctx=ctx;this.kind=type;this.connected=new Set();for(const key of['gain','frequency','Q','pan','threshold','knee','ratio','attack','release'])this[key]=new Param();ctx.nodes.add(this);}connect(node){this.connected.add(node);return node;}disconnect(){this.connected.clear();this.disconnected=true;}start(t=0){this.startTime=t;this.ctx.sources.add(this);}stop(t=this.ctx.currentTime){this.stopTime=t;}}
class Context {constructor(){this.currentTime=0;this.sampleRate=8000;this.state='suspended';this.nodes=new Set();this.sources=new Set();this.destination={};}createGain(){return new Node(this,'gain');}createDynamicsCompressor(){return new Node(this,'compressor');}createBiquadFilter(){return new Node(this,'filter');}createStereoPanner(){return new Node(this,'panner');}createOscillator(){return new Node(this,'oscillator');}createBufferSource(){return new Node(this,'buffer-source');}createBuffer(channels,length,sampleRate){const data=new Float32Array(length);return{length,sampleRate,getChannelData(){return data;}};}async resume(){this.state='running';}async close(){this.state='closed';this.advance(10000);}advance(t){this.currentTime=t;for(const source of [...this.sources])if(source.stopTime!=null&&source.stopTime<=t){this.sources.delete(source);source.onended?.();}}}
globalThis.AudioContext=Context;globalThis.localStorage={getItem:()=>null,setItem(){}};
const audio=new ForestAudio();audio.init();assert.equal(audio.master.gain.value,0,'initial master is silent');
await audio.unlock();assert(audio.ready&&audio.ctx.state==='running');
const state=Sim.createState(73013),player=Sim.addPlayer(state,'test','Listener'),world=Sim.getWorld(state);
audio.update(state,player,1/60,world);assert.equal(audio.environment.phase,'day');assert.equal(audio.threatGain.gain.value,0);
audio.elapsed=5;audio.nextBird=0;audio.ctx.advance(.2);audio.update(state,player,.1,world);
assert(audio.voices.size>=2,'day schedules a gentle bird phrase');
for(const voice of audio.voices){assert.equal(voice.kind,'bird');assert(voice.gain.gain.events.some(e=>e.method==='linear'));}
const before=audio.voices.size;for(const name of['howl','growl','alert','scream','stinger','jumpscare','ambush'])audio.effect(name);assert.equal(audio.voices.size,before,'all scare cue names remain silent');
audio.ctx.advance(5);assert.equal(audio.voices.size,0,'completed notes disconnect and leave the voice set');
state.time=210;audio.elapsed=25;audio.nextRustle=0;audio.update(state,player,.1,world);
assert.equal(audio.environment.phase,'night');assert(audio.threatGain.gain.value>0&&audio.threatGain.gain.value<.02);
assert(audio.threatGain.gain.events.at(-1).extra>=4,'night tension takes seconds to ramp');
assert([...audio.voices].some(v=>v.kind==='rustle'),'night schedules only a gradual leaf swell');
const rustle=[...audio.voices].find(v=>v.kind==='rustle');assert(rustle.gain.gain.events.some(e=>e.method==='linear'&&e.t>=audio.ctx.currentTime+1));
audio.effect('shot');const peakEvents=[...audio.voices].flatMap(v=>v.gain.gain.events).filter(e=>e.method==='exponential'||e.method==='linear');assert(peakEvents.every(e=>e.v<=.34));
for(let i=0;i<50;i++)audio.effect('reload');assert(audio.voices.size<=28,'voice cap stays bounded');
audio.setEnabled(false);const mutedCount=audio.voices.size;audio.effect('shot');assert.equal(audio.voices.size,mutedCount);assert.equal(audio.master.gain.value,0);
audio.ctx.advance(6);assert.equal(audio.voices.size,0,'muted temporary voices are cleaned');
audio.reset();audio.setPaused(true);assert(audio.paused);assert.equal(audio.lastPos,null);
const context=audio.ctx;await audio.dispose();assert.equal(audio.ctx,null);assert(!audio.ready);assert.equal(audio.persistentNodes.size,0);assert.equal(audio.loopSources.size,0);assert.equal(audio.voices.size,0);assert.equal(audio.buffers.size,0);assert.equal(context.state,'closed');
for(const node of context.nodes)assert(node.connected.size===0,'all graph connections released');
const client=await fs.readFile(new URL(moduleRoot+'client.js',import.meta.url),'utf8');for(const name of new Set([...client.matchAll(/audio\.(\w+)\(/g)].map(m=>m[1])))assert.equal(typeof ForestAudio.prototype[name],'function','client API '+name);
console.log(JSON.stringify({status:'PASS',kind:'Node mocked WebAudio graph and automation checks',checks:['silent gesture unlock','shared day/night environment','day birds','no scare cues','slow night rustle/tension','bounded voices','mute','reset','all voices/nodes/buffers cleaned','current client API'],caveat:'Not an actual audio render or subjective listening test.'}));
