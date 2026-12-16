/** Protocol unit tests use an in-memory transport. They are NOT WebRTC evidence. */
import {EventEmitter} from 'node:events';
import assert from 'node:assert/strict';
import {existsSync} from 'node:fs';
const {RoomNetwork}=await import(existsSync(new URL('../network.js',import.meta.url))?'../network.js':'../dist/network.js');
const peers=new Map();let ids=0;
class Link extends EventEmitter{constructor(){super();this.open=false;this.other=null;}send(data){if(!this.open)throw Error('closed');const payload=structuredClone(data);setTimeout(()=>{if(this.other?.open)this.other.emit('data',payload);},0);}close(){if(!this.open)return;this.open=false;this.emit('close');if(this.other?.open){this.other.open=false;this.other.emit('close');}}}
class Peer extends EventEmitter{constructor(id){super();this.id=id||'guest-'+(++ids);this.destroyed=false;this.links=[];if(peers.has(this.id)){setTimeout(()=>this.emit('error',{type:'unavailable-id'}),0);return;}peers.set(this.id,this);setTimeout(()=>this.emit('open',this.id),0);}connect(id){const a=new Link(),b=new Link();a.other=b;b.other=a;this.links.push(a);setTimeout(()=>{const remote=peers.get(id);if(!remote){this.emit('error',{type:'peer-unavailable'});return;}remote.links.push(b);remote.emit('connection',b);a.open=b.open=true;a.emit('open');b.emit('open');},0);return a;}reconnect(){setTimeout(()=>this.emit('open',this.id),0);}destroy(){if(this.destroyed)return;this.destroyed=true;for(const c of this.links)c.close();peers.delete(this.id);this.emit('close');}}
globalThis.Peer=Peer;
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const host=new RoomNetwork(),guest=new RoomNetwork();let guestState;
guest.onState=s=>guestState=s;
const room=await host.host('房主',912345);const joined=await guest.join(room.code,'同伴');assert.notEqual(joined.playerId,room.playerId);assert.equal(host.connections.size,1);assert.equal(Object.keys(host.state.players).length,2);assert.equal(host.state.seed,912345);assert.equal(joined.state.seed,912345,'Guest receives the authoritative procedural world seed');
const p=host.state.players[joined.playerId],startX=p.x;
guest.sendInput({mx:1,my:0,angle:0});await sleep(400);guest.sendInput({mx:0,my:0,angle:0});await sleep(100);assert(p.x>startX+25,'remote movement must be authoritative');assert(Math.abs(guestState.players[joined.playerId].x-p.x)<10);
// A key pulse shorter than the packet interval must still reach the simulation.
guest.sendInput({flashlight:true});guest.sendInput({flashlight:false});await sleep(180);assert.equal(p.light,false,'flashlight pulse retained');
guest.sendInput({weapon:'flare',fire:true});await sleep(160);guest.sendInput({weapon:'flare',fire:false});await sleep(100);assert.equal(p.flares,1);assert.equal(host.state.flares.length,1);
// Both input transitions occur before the next packet or host simulation tick.
// Use the second weapon's cooldown only after the previous flare has expired.
await sleep(1100);
guest.sendInput({weapon:'flare',fire:true});guest.sendInput({weapon:'flare',fire:false});await sleep(180);
assert.equal(p.flares,0,'sub-packet fire tap must reach authority exactly once');
assert.equal(host.state.flares.length,2);
const owner=host.state.players.host;const ammoBefore=owner.ammo;
host.sendInput({weapon:'shotgun',fire:true});host.sendInput({weapon:'shotgun',fire:false});await sleep(180);
assert.equal(owner.ammo,ammoBefore-1,'sub-tick host fire tap must be retained');
const g2=new RoomNetwork(),g3=new RoomNetwork(),g4=new RoomNetwork();await g2.join(room.code,'同伴2');await g3.join(room.code,'同伴3');assert.equal(Object.keys(host.state.players).length,4);await assert.rejects(g4.join(room.code,'第五人'),/满员/);
guest.close();await sleep(30);assert.equal(Object.keys(host.state.players).length,3);g2.close();g3.close();g4.close();host.close();
console.log(JSON.stringify({passed:9,transport:'in-memory mock only',checks:['distinct remote players','authoritative procedural seed','authoritative remote movement','short action pulse','remote flare consumption','sub-packet guest fire','sub-tick host fire','four-player capacity','disconnect cleanup']}));

// Deterministic virtual deadlines: no real 45-second waits, no WebRTC claim.
function clock(){
 let now=0,seq=0;const tasks=new Map();
 return {
  bind(room){
   room.timeout=(fn,ms)=>{const id=++seq;tasks.set(id,{at:now+ms,fn,room});room._timers.add(id);return id;};
   room.clearTimer=id=>{tasks.delete(id);room._timers.delete(id);};
   room.interval=()=>null;
   return room;
  },
  advance(ms){
   const target=now+ms;
   for(;;){
    const next=[...tasks].filter(([,t])=>t.at<=target).sort((a,b)=>a[1].at-b[1].at)[0];
    if(!next)break;
    const [id,t]=next;tasks.delete(id);now=t.at;
    if(t.room._timers.delete(id))t.fn();
   }
   now=target;
  }
 };
}
class ManualLink extends EventEmitter{
 constructor(){super();this.open=false;this.closed=false;this.sent=[];}
 activate(){if(this.closed)return;this.open=true;this.emit('open');}
 send(data){if(!this.open)throw Error('not open');this.sent.push(data);if(this.other?.open)this.other.emit('data',data);}
 close(){if(this.closed)return;this.closed=true;const wasOpen=this.open;this.open=false;
  // PeerJS may not emit close for a channel which never opened.
  if(wasOpen)this.emit('close');if(this.other&&!this.other.closed)this.other.close();}
}
class ManualPeer extends EventEmitter{
 constructor(){super();this.link=new ManualLink();}
 connect(){return this.link;}
 destroy(){this.link.close();this.emit('close');}
}
async function phaseTests(){
 const savedPeer=globalThis.Peer;globalThis.Peer=ManualPeer;
 const flush=async()=>{await Promise.resolve();await Promise.resolve();};
 const setup=async()=>{
  const c=clock(),events=[],h=c.bind(new RoomNetwork({onPeer:e=>events.push(e)})),g=c.bind(new RoomNetwork());
  const hp=h.host('房主',42);h.peer.emit('open');await hp;
  const gp=g.join(h.code,'伙伴');g.peer.emit('open');await flush();
  const a=g.peer.link,b=new ManualLink();a.other=b;b.other=a;h.accept(b);
  return {c,h,g,gp,a,b,events};
 };
 try{
  {
   const {c,h,g,gp,a,b,events}=await setup();
   c.advance(20000);assert.equal(a.closed,false);assert.equal(b.closed,false);
   b.activate();a.activate();const joined=await gp;
   assert.equal(joined.state.seed,42);assert.equal(h.connections.size,1);
   assert.equal(h._pendingConnections.size,0);assert.equal(h._timers.size,0);assert.equal(g._timers.size,0);
   assert(events.some(e=>e.phase==='handshake'));g.close();h.close();
  }
  {
   const {c,h,g,gp,a,b}=await setup();const failure=assert.rejects(gp,e=>e.phase==='transport'&&e.type==='timeout');
   c.advance(45000);await failure;assert(a.closed&&b.closed);assert.equal(g._timers.size,0);h.close();
  }
  {
   const {c,h,g,gp,a,b}=await setup();const failure=assert.rejects(gp,e=>e.phase==='handshake'&&e.type==='timeout');
   c.advance(30000);a.other=null;b.other=null;a.activate();c.advance(12000);
   await failure;assert(a.closed);assert.equal(g._timers.size,0);h.close();
  }
  {
   const c=clock(),events=[],h=c.bind(new RoomNetwork({onPeer:e=>events.push(e)}));
   const hp=h.host('房主',42);h.peer.emit('open');await hp;
   const b=new ManualLink();h.accept(b);c.advance(30000);b.activate();c.advance(11999);
   assert.equal(b.closed,false);c.advance(1);assert(b.closed);
   assert(events.some(e=>e.phase==='handshake'&&e.reason==='hello-timeout'));assert.equal(h._pendingConnections.size,0);assert.equal(h._timers.size,0);h.close();
  }
  {
   const {h,g,gp}=await setup();const failure=assert.rejects(gp,e=>e.type==='peer-unavailable'&&e.phase==='transport');
   g.peer.emit('error',{type:'peer-unavailable'});await failure;assert.equal(g._timers.size,0);h.close();
  }
  {
   const {h,g,gp}=await setup();const failure=assert.rejects(gp,e=>e.type==='cancelled');
   g.close();await failure;assert.equal(g._timers.size,0);h.close();
  }
  {
   const c=clock(),g=c.bind(new RoomNetwork());const gp=g.join('ABCDEF','伙伴');
   const failure=assert.rejects(gp,e=>e.type==='cancelled'&&e.phase==='signaling');
   g.close();await failure;assert.equal(g._timers.size,0);
  }
  {
   const c=clock(),h=c.bind(new RoomNetwork());const hp=h.host('房主',42);h.peer.emit('open');await hp;
   const b=new ManualLink();h.accept(b);h.close();assert(b.closed);assert.equal(h._pendingConnections.size,0);assert.equal(h._timers.size,0);
  }
  console.log(JSON.stringify({passed:8,transport:'manual events / virtual clock only',checks:['20-second delayed channel','transport deadline','guest welcome deadline','host hello deadline','peer error propagation','join cancellation','signaling cancellation','host pending channel cleanup']}));
 }finally{globalThis.Peer=savedPeer;}
}
await phaseTests();
