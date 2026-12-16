/** PeerJS WebRTC room transport. One actual connected player hosts the simulation. */
import {createState,addPlayer,step,snapshot,SEED} from './shared.js';
const CONNECT_MS=45000,HANDSHAKE_MS=12000;
const PROTOCOL='hollow-pines-v3-diurnal',PREFIX='hollow-pines-',ACTIONS=['interact','reload','useMed','flashlight'];
const safeName=n=>String(n||'守夜人').replace(/[<>\x00-\x1f]/g,'').trim().slice(0,18)||'守夜人';
const safeInput=i=>({mx:Math.max(-1,Math.min(1,Number(i?.mx)||0)),my:Math.max(-1,Math.min(1,Number(i?.my)||0)),angle:Number.isFinite(i?.angle)?i.angle:0,sprint:!!i?.sprint,fire:!!i?.fire,interact:!!i?.interact,reload:!!i?.reload,useMed:!!i?.useMed,flashlight:!!i?.flashlight,weapon:['shotgun','axe','flare',1,2,3].includes(i?.weapon)?i.weapon:undefined});
function randomCode(n=6){const alphabet='ABCDEFGHJKLMNPQRSTUVWXYZ23456789',bytes=new Uint8Array(n);crypto.getRandomValues(bytes);return Array.from(bytes,b=>alphabet[b%alphabet.length]).join('');}
function readableError(e){const t=e?.type||'';if(t==='peer-unavailable')return '没有找到这个房间。请确认房主仍在线，且房间码正确。';if(t==='unavailable-id')return '房间码已被占用，请重新创建房间。';if(t==='network'||t==='server-error'||t==='socket-error'||t==='socket-closed')return '联机信令服务暂不可达。请检查网络，或先玩单人模式。';if(t==='webrtc')return '两台设备未能建立 WebRTC 连接。该网络可能限制了点对点连接。';return e?.message||'连接中断，请重试。';}
export class RoomNetwork{
 constructor({onState=()=>{},onStatus=()=>{},onPeers=()=>{},onPeer=()=>{},onError=()=>{}}={}){this.onState=onState;this.onStatus=onStatus;this.onPeers=onPeers;this.onPeer=onPeer;this.onError=onError;this.role=null;this.code=null;this.playerId=null;this.state=null;this.peer=null;this.conn=null;this.connections=new Map();this.inputs={};this.pending={};this.tokens=new Map();this.closed=false;this.seq=0;this.lastLocal={};this.localInput={};this._timers=new Set();this._pendingConnections=new Set();this._pendingJoin=null;this._pendingSignal=null;this._resumeToken=randomCode(20);this._lastSnapshot=0;this._lastInputSent=0;this._lastStateAt=0;this._hostTickAt=0;this._tickCount=0;}
 status(status,text,extra={}){this.onStatus({status,text,role:this.role,code:this.code,playerId:this.playerId,...extra});}
 fail(e){const message=readableError(e);this.status('error',message);this.onError(Object.assign(new Error(message),{cause:e}));}
 timeout(fn,ms){const timer=setTimeout(()=>{this._timers.delete(timer);fn();},ms);this._timers.add(timer);return timer;}
 clearTimer(timer){if(timer!=null){clearTimeout(timer);this._timers.delete(timer);}}
 phaseError(phase,message,type='timeout'){return Object.assign(new Error(message),{phase,type});}
 interval(fn,ms){const timer=setInterval(fn,ms);this._timers.add(timer);return timer;}
 async openPeer(id){
  if(typeof globalThis.Peer!=='function')throw new Error('多人组件未加载。请刷新页面后重试。');
  const peer=new globalThis.Peer(id,{debug:0});this.peer=peer;
  return new Promise((resolve,reject)=>{
   let done=false,timer=null;
   const abort=e=>{if(done)return;done=true;this.clearTimer(timer);this._pendingSignal=null;reject(e);};
   this._pendingSignal=abort;
   timer=this.timeout(()=>abort(this.phaseError('signaling','信令连接超时。该网络暂时无法建立联机房间。')),14000);
   peer.on('open',()=>{if(this.closed)return;if(done){this.status('connected','信令连接已恢复。');return;}done=true;this.clearTimer(timer);this._pendingSignal=null;resolve(peer);});
   peer.on('error',e=>{if(!done){abort(this.phaseError('signaling',readableError(e),e?.type||'peer-error'));}else if(!this.closed){if(this._pendingJoin)this._pendingJoin(this.phaseError('transport',readableError(e),e?.type||'peer-error'));else this.fail(e);}});
   peer.on('disconnected',()=>{if(this.closed)return;this.status('reconnecting','信令连接断开，正在重新连接…');if(!peer.destroyed)try{peer.reconnect();}catch(e){this.fail(e);}});
   peer.on('close',()=>{if(!this.closed){if(!done)abort(this.phaseError('signaling','房间信令已关闭。','closed'));else if(this._pendingJoin)this._pendingJoin(this.phaseError('transport','房间信令已关闭。','closed'));else this.status('disconnected','房间信令已关闭。');}});
  });
 }
 async host(name,seed=SEED){
  this.role='host';this.code=randomCode();this.playerId='host';this.closed=false;this.status('connecting','正在建立多人房间…');
  try{
   await this.openPeer(PREFIX+this.code.toLowerCase());if(this.closed)throw this.phaseError('signaling','已取消创建房间。','cancelled');this.state=createState(Number(seed)>>>0);addPlayer(this.state,this.playerId,safeName(name));this.inputs.host={input:{},at:performance.now()};
   this.peer.on('connection',c=>this.accept(c));this._hostTickAt=performance.now();this._lastSnapshot=this._hostTickAt;this.interval(()=>this.hostTick(),1000/30);
   this.status('connected','房间已建立。把房间码告诉同伴。');this.notifyPeers();this.onState(snapshot(this.state));return {code:this.code,playerId:this.playerId,state:snapshot(this.state)};
  }catch(e){this.close();throw e;}
 }
 async join(code,name){
  this.role='guest';this.code=String(code||'').replace(/[^A-Za-z0-9]/g,'').toUpperCase().slice(0,6);if(this.code.length!==6)throw new Error('请输入 6 位房间码。');this.closed=false;this.status('connecting','正在联系房主…');
  try{
   await this.openPeer();if(this.closed)throw this.phaseError('signaling','已取消加入房间。','cancelled');const conn=this.peer.connect(PREFIX+this.code.toLowerCase(),{reliable:true,serialization:'json',metadata:{protocol:PROTOCOL,name:safeName(name),token:this._resumeToken}});this.conn=conn;
   return await new Promise((resolve,reject)=>{
    let joined=false,settled=false,opened=false,timer=null;
    const abort=e=>{
     if(settled)return;settled=true;this.clearTimer(timer);this._pendingJoin=null;
     reject(e);if(!this.closed){this.status('error',e.message,{phase:e.phase||'handshake',errorType:e.type||'connection-error'});this.close();}
    };
    this._pendingJoin=e=>{if(opened&&e.phase==='transport')e.phase='handshake';abort(e);};
    timer=this.timeout(()=>abort(this.phaseError('transport','点对点通道建立超时（45 秒）。请检查网络后重试。')),CONNECT_MS);
    const onOpen=()=>{
     if(settled||opened||this.closed)return;opened=true;this.clearTimer(timer);
     timer=this.timeout(()=>abort(this.phaseError('handshake','通道已建立，但房主未及时确认加入。')),HANDSHAKE_MS);
     this.status('syncing','已连接，正在接收林地状态…',{phase:'handshake'});
     try{conn.send({type:'hello',protocol:PROTOCOL,name:safeName(name),token:this._resumeToken});}catch(e){abort(this.phaseError('handshake',readableError(e),'send-error'));}
    };
    conn.on('open',onOpen);
    conn.on('data',data=>{
     if(this.closed||!data||typeof data!=='object')return;
     if(data.type==='welcome'){
      if(settled||!opened)return;
      if(data.protocol!==PROTOCOL){abort(this.phaseError('handshake','双方游戏版本不一致，请刷新后重试。','protocol'));return;}
      joined=settled=true;this.clearTimer(timer);this._pendingJoin=null;this.playerId=data.playerId;this.state=data.state;this._lastStateAt=performance.now();this.onState(data.state);this.handlePeers(data.peers||[]);this.status('connected','已进入房间。与同伴一起行动。',{phase:'ready'});this.interval(()=>this.guestTick(),1000/15);resolve({code:this.code,playerId:this.playerId,state:this.state});
     }else if(data.type==='reject'&&!joined){abort(this.phaseError('handshake',data.reason||'房主拒绝了连接。','rejected'));}
     else if(joined&&data.type==='state'){
      this.state=data.state;this._lastStateAt=performance.now();this.onState(this.state);if(data.peers)this.handlePeers(data.peers);
     }else if(joined&&data.type==='ping')conn.send({type:'pong',time:data.time});
     else if(joined&&data.type==='closing'){this.status('host-left','房主离开了房间。此局已结束。');this.onError(new Error('房主离开了房间。可以重新创建或加入房间。'));this.close();}
    });
    conn.on('close',()=>{if(!this.closed){const e=this.phaseError(opened?'handshake':'transport','与房主的点对点连接已断开。','closed');if(!joined)abort(e);else{this.fail(e);this.close();}}});
    conn.on('error',e=>{if(!joined)abort(this.phaseError(opened?'handshake':'transport',readableError(e),e?.type||'connection-error'));else if(!this.closed){this.fail(e);this.close();}});
    if(conn.open)onOpen();
   });
  }catch(e){this.close();throw e;}
 }
 accept(conn){
  if(this.closed||this.role!=='host')return conn.close();
  let welcomed=false,playerId=null,ended=false,opened=false,deadline=null;
  this._pendingConnections.add(conn);
  const clearPending=()=>{this.clearTimer(deadline);this._pendingConnections.delete(conn);};
  const removePlayer=()=>{if(playerId&&this.connections.get(playerId)===conn){this.connections.delete(playerId);delete this.inputs[playerId];delete this.pending[playerId];const p=this.state?.players[playerId];if(p){this.onPeer({type:'left',playerId,name:p.name});delete this.state.players[playerId];}this.notifyPeers();this.broadcastState();}};
  const terminate=(phase,reason)=>{
   if(ended)return;ended=true;clearPending();
   this.onPeer({type:'connection-ended',phase,reason});
   try{conn.close();}catch{}removePlayer();
  };
  const onOpen=()=>{
   if(ended||welcomed||opened||this.closed)return;opened=true;this.clearTimer(deadline);
   deadline=this.timeout(()=>terminate('handshake','hello-timeout'),HANDSHAKE_MS);
   this.onPeer({type:'connection-stage',phase:'handshake'});
  };
  deadline=this.timeout(()=>terminate('transport','open-timeout'),CONNECT_MS);
  conn.on('open',onOpen);
  this.onPeer({type:'connection-stage',phase:'transport'});
  let rejecting=false;
  const rejectHello=(reason,message)=>{rejecting=true;clearPending();this._pendingConnections.add(conn);try{conn.send({type:'reject',reason:message});}catch{terminate('handshake',reason);return;}if(!ended)deadline=this.timeout(()=>terminate('handshake',reason),150);};
  const hello=data=>{
   if(ended||rejecting||welcomed||this.closed||!conn.open||data?.type!=='hello')return;
   if(data.protocol!==PROTOCOL)return rejectHello('protocol','双方游戏版本不一致，请刷新后重试。');
   if(this.connections.size>=3)return rejectHello('room-full','房间已经满员，最多 4 位守夜人。');
   if(this.state.phase==='won'||this.state.phase==='lost')return rejectHello('game-ended','这一局已经结束，请房主创建新房间。');
   welcomed=true;clearPending();playerId='p-'+randomCode(8).toLowerCase();
   this.connections.set(playerId,conn);const p=addPlayer(this.state,playerId,safeName(data.name));this.inputs[playerId]={input:{},at:performance.now(),seq:-1};this.pending[playerId]={};
   try{conn.send({type:'welcome',protocol:PROTOCOL,playerId,code:this.code,state:snapshot(this.state),peers:this.peerList()});}catch{terminate('handshake','welcome-send-error');return;}this.notifyPeers();this.broadcastState();this.onPeer({type:'joined',playerId,name:p.name});
  };
  conn.on('data',data=>{
   if(!data||typeof data!=='object')return;if(data.type==='hello')return hello(data);
   if(ended||this.closed||!welcomed||!playerId)return;
   if(data.type==='input'){
    const old=this.inputs[playerId];const seq=Number(data.seq)||0;if(seq<=old.seq)return;
    const input=safeInput(data.input);this.inputs[playerId]={input,at:performance.now(),seq};const pend=this.pending[playerId]||(this.pending[playerId]={});for(const key of ACTIONS)if(input[key])pend[key]=true;if(input.fire)pend.fire=true;
   }else if(data.type==='ping'){conn.send({type:'pong',time:data.time});}
   else if(data.type==='leave'){conn.close();}
  });
  conn.on('close',()=>{ended=true;clearPending();removePlayer();});
  conn.on('error',()=>terminate(welcomed?'ready':opened?'handshake':'transport','connection-error'));
  if(conn.open)onOpen();
 }
 sendInput(input){
  if(this.closed)return;const clean=safeInput(input),pend=this.pending[this.playerId||'local']||(this.pending[this.playerId||'local']={});
  for(const key of ACTIONS)if(clean[key]&&!this.lastLocal[key])pend[key]=true;
  if(clean.fire&&!this.lastLocal.fire)pend.fire=true;
  this.lastLocal=clean;this.localInput=clean;
  if(this.role==='host'&&this.state)this.inputs.host={input:clean,at:performance.now()};
 }
 hostTick(){
  if(this.closed||!this.state)return;const now=performance.now(),elapsed=Math.min(.2,(now-this._hostTickAt)/1000);this._hostTickAt=now;
  const ticks=Math.max(1,Math.ceil(elapsed/(1/30))),dt=elapsed/ticks;
  for(let n=0;n<ticks;n++){
   const inputs={};for(const id of Object.keys(this.state.players)){
    const r=this.inputs[id],fresh=r&&now-r.at<650,base=fresh?r.input:{};const i={...base};for(const k of ACTIONS)i[k]=n===0&&!!this.pending[id]?.[k];i.fire=Boolean(base.fire||(fresh&&n===0&&this.pending[id]?.fire));inputs[id]=i;
   }
   step(this.state,inputs,dt);
   if(n===0)for(const id of Object.keys(this.pending))this.pending[id]={};
  }
  this._tickCount++;
  // The owner receives the same authoritative state as peers; never client-predicted enemies.
  this.onState(snapshot(this.state));
  if(now-this._lastSnapshot>=1000/12){this.broadcastState();this._lastSnapshot=now;}
 }
 guestTick(){
  if(this.closed||!this.conn?.open||!this.playerId)return;const input={...this.localInput};for(const key of ACTIONS)input[key]=!!this.pending[this.playerId]?.[key];input.fire=Boolean(input.fire||this.pending[this.playerId]?.fire);this.pending[this.playerId]={};
  this.conn.send({type:'input',seq:++this.seq,input});
  const stale=performance.now()-this._lastStateAt;
  if(stale>15000){this.fail(new Error('房主超过 15 秒没有回应。'));this.close();}
  else if(stale>3000)this.status('reconnecting','正在等待房主状态…');
 }
 broadcastState(){if(this.closed||!this.state)return;const data={type:'state',state:snapshot(this.state),peers:this.peerList()};for(const c of this.connections.values())if(c.open)try{c.send(data);}catch{}}
 peerList(){return Object.values(this.state?.players||{}).map(p=>({id:p.id,name:p.name,host:p.id==='host',hp:p.hp,downed:p.downed,extracted:p.extracted}));}
 handlePeers(list){this.onPeers(list);}
 notifyPeers(){this.handlePeers(this.peerList());}
 update(){} // SetInterval owns the authoritative online simulation; local rendering stays RAF.
 close(){
  if(this.closed)return;this.closed=true;this._pendingSignal?.(this.phaseError('signaling','已取消信令连接。','cancelled'));this._pendingJoin?.(this.phaseError('transport','已取消加入房间。','cancelled'));for(const c of this._pendingConnections)try{c.close();}catch{}this._pendingConnections.clear();for(const t of this._timers){clearInterval(t);clearTimeout(t);}this._timers.clear();
  if(this.role==='host')for(const c of this.connections.values()){if(c.open)try{c.send({type:'closing'});}catch{}try{c.close();}catch{}}
  else if(this.conn){if(this.conn.open)try{this.conn.send({type:'leave'});}catch{}try{this.conn.close();}catch{}}
  this.connections.clear();try{this.peer?.destroy();}catch{}this.status('closed','已退出联机房间。');
 }
}
export const CoopSession=RoomNetwork;
