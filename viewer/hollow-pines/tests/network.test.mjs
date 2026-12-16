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
const g2=new RoomNetwork(),g3=new RoomNetwork(),g4=new RoomNetwork();await g2.join(room.code,'同伴2');await g3.join(room.code,'同伴3');assert.equal(Object.keys(host.state.players).length,4);await assert.rejects(g4.join(room.code,'第五人'),/满员/);
guest.close();await sleep(30);assert.equal(Object.keys(host.state.players).length,3);g2.close();g3.close();g4.close();host.close();
console.log(JSON.stringify({passed:7,transport:'in-memory mock only',checks:['distinct remote players','authoritative procedural seed','authoritative remote movement','short action pulse','remote flare consumption','four-player capacity','disconnect cleanup']}));
