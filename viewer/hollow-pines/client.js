import * as Sim from './shared.js';
import { Renderer } from './render.js';
import { ForestAudio } from './audio.js';
import { SAVE_KEY, BACKUP_KEY, readSoloSave, writeSoloSave } from './persistence.js';

const $ = id => document.getElementById(id);
const canvas = $('game');
if (!canvas) throw new Error('Missing game canvas');
// Browsers may deny localStorage (privacy settings, quota or embedded pages).
// Preferences can fall back; failed game saves must remain visible to the player.
const browserStorage = () => { try { return window.localStorage; } catch (_) { return null; } };
const preference = (key, fallback = null) => { try { return browserStorage()?.getItem(key) ?? fallback; } catch (_) { return fallback; } };
const savePreference = (key, value) => { try { browserStorage()?.setItem(key, String(value)); } catch (_) {} };
const seedNumber = value => { const n=Number(value);if(Number.isFinite(n)&&n>0)return Math.floor(n)>>>0;let h=2166136261;for(const c of String(value||'forest'))h=Math.imul(h^c.charCodeAt(0),16777619);return h>>>0; };
const startSeed=seedNumber(new URLSearchParams(location.search).get('seed')||preference('hollow-pines-seed')||Sim.SEED||73013);
let world=Sim.createWorld(startSeed);
let renderer=new Renderer(canvas,world);
const audio = new ForestAudio();
const clamp = (n, a, b) => Math.max(a, Math.min(b, n));
const cleanName = text => String(text || '守夜人').replace(/[<>\x00-\x1f]/g, '').trim().slice(0, 18) || '守夜人';
const weaponNames = {shotgun: '双管猎枪', axe: '伐木斧', flare: '信号棒'};
const neutral = () => ({mx: 0, my: 0, angle: 1.55, sprint: false, fire: false, interact: false, reload: false, useMed: false, flashlight: false});
let state, localId = 'preview', mode = 'menu', paused = false, session = null;
let connectionStatus = 'offline', roomCode = '', peerInfo = [], connecting = false, localIsHost = false;
let keys = new Set(), pulses = {}, selectedWeapon = null, mouse = {x: 0, y: 0, active: false, down: false};
let touch = {mx: 0, my: 0, angle: 1.55, aim: false, aimLatched: false, aimAngle: 1.55, fireAiming: false, fireAngle: 1.55, firing: false, sprint: false, stickFire: false};
const controlResetters = new Map(), controlPointers = new Map();
let mousePointer = null, orbitPointer = null, orbitLast = null;
let kitOpen = false, settingsOpen = false, objectiveOpen = false;
let lastFrame = performance.now(), accumulator = 0, hudClock = 0, lastSnapshotAt = 0;
let toastTimer = 0, eventSeen = new Set(), fxSeen = new Set(), playerMemory = new Map(), smoothPlayers = new Map();
let endShown = false, endAt = 0, mapOpen = false, debugInput = null, debugUntil = 0, cameraOverride = null;
let connectGeneration = 0, damageFlash = 0, peerListStamp = '', hintsMuted = false;
let previewHour = 15;
let activeRunId = null, expectedSaveRaw = null, nextSaveAt = 0, saveStatus = {ok: true, status: 'idle'};
let pendingNewGame = null, confirmFocus = null, lastSaveNotice = '';
const demoBrains = new Map();
const diagnosticEnabled=new URLSearchParams(location.search).get('diagnostics')==='1';
const diagnosticLog=[];let diagnosticPanel=null,diagnosticClock=0,diagnosticStats='',diagnosticStatsAt=0,diagnosticConnectionKey='';
const narrowScreen = () => matchMedia('(pointer: coarse)').matches || innerWidth < 760;

function text(id, value) { const e = $(id); if (e) e.textContent = String(value); }
function show(id, visible = true) { const e = $(id); if (e) { e.hidden = !visible; e.classList.toggle('is-hidden', !visible); } }
function status(message, type = '') {
  const e = $('net-status');
  if (e) { e.textContent = message; e.dataset.status = type; }
}
function toast(message, duration = 3200) {
  if (!message) return;
  const e = $('toast');
  if (e) { e.textContent = message; e.hidden = false; e.classList.add('visible'); clearTimeout(toastTimer); toastTimer = setTimeout(() => { e.classList.remove('visible'); e.hidden = true; }, duration); }
}
function visibleError(message) { status(message, 'error'); toast(message, 6500); text('menu-message', message); show('menu-message', true); }
function selectedSeed(){const value=$('world-seed')?.value||world.seed;const seed=seedNumber(value);savePreference('hollow-pines-seed',seed);return seed;}
function syncWorld(seed){if(world.seed===seed)return;world=Sim.createWorld(seed);navigationGrid=null;demoBrains.clear();if(renderer.setWorld)renderer.setWorld(world);else{renderer.dispose?.();renderer=new Renderer(canvas,world);}if($('world-seed'))$('world-seed').value=String(seed);}
function inputName() {
  const n = cleanName($('player-name')?.value || preference('hollow-pines-name') || '守夜人');
  savePreference('hollow-pines-name', n); return n;
}
function setBusy(busy) {
  connecting = busy;
  ['play-solo', 'continue-solo', 'create-room', 'join-room', 'watch-demo'].forEach(id => { const e = $(id); if (e) { e.disabled = busy; e.setAttribute('aria-busy', String(busy)); } });
}
function clearControls() {
  const facing=player()?.angle;
  if(touch.aimLatched&&Number.isFinite(facing))touch.aimAngle=facing;
  keys.clear(); pulses = {}; mouse.down = false; mouse.active = false;
  touch.mx = touch.my = 0; touch.aim = touch.fireAiming = touch.firing = touch.sprint = touch.stickFire = false;
  for (const reset of controlResetters.values()) reset();
  for (const pointer of [mousePointer, orbitPointer]) {
    if (pointer != null && canvas.hasPointerCapture?.(pointer)) { try { canvas.releasePointerCapture(pointer); } catch (_) {} }
  }
  mousePointer = orbitPointer = orbitLast = null;
  ['move-stick','aim-stick'].forEach(id => { const e = $(id); if (e) e.style.transform = 'translate(0px, 0px)'; });
}
function stopActiveInput() {
  clearControls();
  // Network ticks may continue while rendering is suspended. Clear the transport's
  // cached input at the event boundary, rather than waiting for the next frame.
  if(session)session.sendInput({...neutral(),angle:player()?.angle??1.55});
}
function toggleKit(force) {
  const next = force == null ? !kitOpen : Boolean(force);
  kitOpen = next && mode !== 'menu' && !paused && !endShown && narrowScreen();
  document.body.classList.toggle('kit-open', kitOpen); show('touch-utilities', kitOpen);
  const b=$('touch-more'); if(b){b.textContent=kitOpen?'收起':'装备';b.setAttribute('aria-expanded',String(kitOpen));}
  if(!kitOpen)controlResetters.get('touch-sprint')?.();
}
function toggleSettings(force) {
  settingsOpen=force==null?!settingsOpen:Boolean(force);
  document.body.classList.toggle('settings-open',settingsOpen);
  $('settings-toggle')?.setAttribute('aria-expanded',String(settingsOpen));
}
function toggleObjective(force) {
  objectiveOpen=force==null?!objectiveOpen:Boolean(force);
  document.body.classList.toggle('objective-open',objectiveOpen);
  const b=$('objective-toggle');if(b){b.textContent=objectiveOpen?'⌃':'⌄';b.setAttribute('aria-expanded',String(objectiveOpen));b.setAttribute('aria-label',objectiveOpen?'收起任务详情':'展开任务详情');}
}
function syncInputLayout() {
  const compact=narrowScreen();document.body.classList.toggle('compact-ui',compact);
  if(!compact){toggleKit(false);toggleSettings(false);toggleObjective(false);}
}

function saveFailureMessage(reason) {
  if(reason==='conflict')return '另一标签页更新了记录，本页未覆盖它。请保留本页，或返回菜单读取最新记录。';
  if(reason==='quota')return '浏览器存储空间不足，本次未保存。原有记录仍保留；可重试或继续留在本页。';
  if(reason==='invalid-state'||reason==='too-large')return '本次记录未通过完整性检查，未覆盖已有存档。请保留本页并重试。';
  return '浏览器不允许保存，本次进度仅留在页面中。离开或刷新可能丢失进度。';
}
function savedDate(value) {
  try { return new Intl.DateTimeFormat('zh-CN',{month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit',hour12:false}).format(new Date(value)); }
  catch (_) { return '日期不可用'; }
}
function refreshSaveMenu() {
  const saved=readSoloSave(browserStorage()),r=saved.record;
  show('continue-card',Boolean(r));show('export-save',Boolean(saved.raw));
  if(r){
    const e=Sim.environmentAt(r.state),finished=['won','lost'].includes(r.state.phase);
    text('continue-label',saved.source==='backup'?'恢复上次备份':finished?'查看上次旅程':'继续生存');
    text('save-progress',`${Sim.getObjective(r.state).title} · 第 ${e.day} 天 ${String(Math.floor(e.hour)).padStart(2,'0')}:${String(Math.floor(e.hour%1*60)).padStart(2,'0')}`);
    text('save-date',`${savedDate(r.savedAt)} 保存 · 林区 ${r.state.seed}`);
  }
  const note=saved.status==='unavailable'?'浏览器存储不可用。仍可游玩，但刷新后无法恢复。'
    :saved.status==='recovered'?'主记录无法读取。可恢复下方标注时间的备份；恢复后会替换主记录。'
    :saved.status==='unsupported'?'这份存档来自其他版本，暂时无法读取。可先导出保留，再开始新旅程。'
    :saved.status==='invalid'?'这份记录已损坏，未找到可用备份。可导出保留，或确认后开始新旅程。'
    :'记录保存在此浏览器；联机与 AI 演示不覆盖单人旅程。';
  text('save-note',note);$('save-note')?.classList.toggle('save-warning',['unavailable','invalid','unsupported','recovered'].includes(saved.status));
  const label=$('play-solo')?.querySelector('span'),detail=$('play-solo')?.querySelector('small');
  if(label)label.textContent=saved.raw||r?'开始新的旅程':'进入森林';
  if(detail)detail.textContent=saved.raw||r?'新的单人生存':'单人生存';
  return saved;
}
function checkpointSolo(reason='auto') {
  if(mode!=='solo'||!activeRunId)return {ok:true,status:'not-solo'};
  const result=writeSoloSave(browserStorage(),{state,playerId:localId,mode,runId:activeRunId},expectedSaveRaw);
  saveStatus=result;nextSaveAt=performance.now()+10000;
  if(result.ok){
    expectedSaveRaw=result.raw;lastSaveNotice='';
    text('pause-save-status',`已保存 · ${savedDate(result.record.savedAt)} · 刷新后可从首页继续。`);
    $('pause-save-status')?.classList.remove('save-warning');show('leave-unsaved',false);show('end-leave-unsaved',false);
    if(reason==='manual')toast('当前旅程已保存。');
  }else{
    const message=saveFailureMessage(result.status);text('pause-save-status',message);$('pause-save-status')?.classList.add('save-warning');show('leave-unsaved',true);show('end-leave-unsaved',true);
    if(lastSaveNotice!==result.status||reason==='manual'||reason==='exit'){toast(message,7000);lastSaveNotice=result.status;}
  }
  return result;
}
function requestNewGame() {
  confirmFocus=document.activeElement;pendingNewGame={mode,paused};
  if(mode==='solo'&&!endShown)setPaused(true);
  stopActiveInput();show('new-game-confirm',true);
  text('new-game-detail','新的单人旅程会替换本浏览器中的当前记录。想回到原来的林区，请取消后选择「继续生存」。');
  $('new-game-cancel')?.focus();
}
function cancelNewGame() {
  const previous=pendingNewGame;pendingNewGame=null;show('new-game-confirm',false);
  if(previous&&previous.mode===mode&&!previous.paused&&!endShown)setPaused(false);
  confirmFocus?.focus?.();confirmFocus=null;
}
function exportSavedGame() {
  const saved=readSoloSave(browserStorage());if(!saved.raw)return;
  const url=URL.createObjectURL(new Blob([saved.raw],{type:'application/json'})),a=document.createElement('a');
  a.href=url;a.download='hollow-pines-solo-backup.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
}

function resetTracking() {
  eventSeen.clear(); fxSeen.clear(); playerMemory.clear(); smoothPlayers.clear(); demoBrains.clear();
  accumulator = 0; damageFlash = 0; hudClock = 1; endShown = false; endAt = 0; peerListStamp = ''; hintsMuted = false;
  audio.reset(); clearControls(); touch.aimLatched=false; touch.aimAngle=player()?.angle??1.55; toggleKit(false); toggleSettings(false); toggleObjective(false); clearTimeout(toastTimer); show('toast',false); selectedWeapon=null; show('end-screen', false); show('pause-menu', false); show('menu-message', false);
}
function makePreview() {
  syncWorld(selectedSeed()); state = Sim.createState(world.seed);
  state.cycle={...state.cycle,startHour:previewHour};
  Sim.addPlayer(state, 'preview', '守夜人');
  state.players.preview.angle = 1.2;
  localId = 'preview'; mode = 'menu'; paused = false;
  activeRunId=null;pendingNewGame=null;show('new-game-confirm',false);
  state.events.forEach(e => eventSeen.add(e.id));
  show('menu', true); show('hud', false); show('touch-controls', false); show('pause-menu', false); show('end-screen', false);
  show('room-badge', false); show('map-panel', false); mapOpen = false;
  document.body.dataset.mode = 'menu'; document.body.classList.remove('is-playing', 'map-open');
}

async function stopSession() {
  connectGeneration++;
  if (session) { try { session.close(); } catch (_) {} session = null; }
  peerInfo = []; roomCode = ''; connectionStatus = 'offline';
  setBusy(false);
}
function beginGame(nextMode) {
  mode = nextMode; paused = false; document.body.dataset.mode = mode;
  if(mode!=='solo')activeRunId=null;
  pendingNewGame=null;show('new-game-confirm',false);
  document.body.classList.add('is-playing');
  resetTracking(); show('menu', false); show('hud', true); show('pause-menu', false);
  syncInputLayout(); show('touch-controls', narrowScreen()); show('room-badge', mode === 'online' || mode === 'demo');
  show('demo-label', mode === 'demo'); show('copy-room', mode === 'online');
  show('map-panel', false); mapOpen = false; document.body.classList.remove('map-open');
  audio.setPaused(false); audio.unlock();
  renderer.resize?.();
  text('menu-message', '');
}
async function startSolo(options={}) {
  const saved=readSoloSave(browserStorage());
  if(options.replace!==true&&(saved.raw||saved.record)){requestNewGame();return false;}
  await stopSession();
  localId = 'local'; syncWorld(selectedSeed()); state = Sim.createState(world.seed); Sim.addPlayer(state, localId, inputName());
  activeRunId=crypto.randomUUID?.()||`solo-${Date.now()}-${crypto.getRandomValues(new Uint32Array(1))[0]}`;
  expectedSaveRaw=saved.raw;
  beginGame('solo'); status('独行模式 · 本地生存', 'solo');
  const savedStart=checkpointSolo('start');
  if(savedStart.ok)toast('先检查小屋物资。旅程会自动保存，刷新后可继续。', 5200);
  return true;
}
async function continueSolo() {
  const saved=refreshSaveMenu();if(!saved.record){visibleError('没有可继续的单人记录。');return false;}
  await stopSession();
  const r=saved.record;localId=r.playerId;syncWorld(r.state.seed);state=r.state;
  activeRunId=r.runId;expectedSaveRaw=saved.raw;
  beginGame('solo');
  renderer.restoreState(state,localId);
  // Avoid replaying old pickups, enemy warnings or gunshots after a refresh.
  state.events.forEach(e=>eventSeen.add(e.id));state.fx.forEach(f=>fxSeen.add(f.id));
  const p=player();playerMemory.set(p.id,{hp:p.hp,reload:p.reload,light:p.light});
  touch.aimAngle=p.angle;touch.aimLatched=true;
  savePreference('hollow-pines-seed',state.seed);status('独行模式 · 旅程已恢复','solo');
  if(['won','lost'].includes(state.phase))checkpointSolo('restore');
  else {
    setPaused(true);
    text('pause-detail',saved.source==='backup'?'已恢复备份。时间与威胁停留在记录时刻，准备好后继续。':'已回到离开时的林区。时间没有流逝，准备好后继续。');
  }
  updateHUD();
  return true;
}
async function startDemo() {
  if(mode==='solo'&&!checkpointSolo('switch').ok){setPaused(true);return false;}
  await stopSession();
  localId = 'demo-guide'; syncWorld(selectedSeed()); state = Sim.createState(world.seed,{cycle:{startHour:17.2}});
  Sim.addPlayer(state, localId, '余烬 · 演示 AI'); Sim.addPlayer(state, 'demo-partner', '白桦 · 演示 AI');
  beginGame('demo'); status('自动演示 · 两名 AI 守夜人', 'demo');
  text('room-code-display', '演示 AI'); text('demo-label', '自动演示 · AI 同伴');
  toast('AI 自动演示 · 从暮色走入深夜。真实联机请创建或加入房间。', 6200);
}
async function returnMenu(options={}) {
  if(mode==='solo'&&options.discard!==true&&!checkpointSolo('exit').ok){setPaused(true);return false;}
  await stopSession(); resetTracking(); makePreview(); audio.setPaused(true);
  status('可离线独行 · 在线联机需网络连接', 'offline');
  refreshSaveMenu();return true;
}
function setPaused(value) {
  if (mode === 'menu' || endShown) return;
  paused = Boolean(value); clearControls(); toggleKit(false); toggleSettings(false); if(paused && mapOpen)toggleMap(false); audio.setPaused(paused);
  show('pause-menu', paused); show('touch-controls', !paused && !mapOpen && !endShown && narrowScreen());
  text('pause-detail', mode === 'online' ? '联机房间仍在运行。你的角色会停在原地。' : '时间已暂停。稍作呼吸，再继续前行。');
  text('restart',mode==='online'?'退出房间并返回大厅':'重新开始本局');
  text('back-menu',mode==='solo'?'保存并返回主菜单':'返回主菜单');
  show('save-now',mode==='solo');show('pause-save-status',mode==='solo');show('leave-unsaved',mode==='solo'&&!saveStatus.ok);
  if(paused&&mode==='solo')checkpointSolo('pause');
  if(mode==='online')text('pause-detail','联机房间仍在运行，你的角色停在原地。本地单人存档不会改变。');
  if (paused && session) session.sendInput({...neutral(),angle:player()?.angle??1.55});
}

async function loadNetwork() {
  const m = await import('./network.js');
  const Session = m.CoopSession || m.RoomNetwork;
  if (!Session) throw new Error('联机模块未正确加载');
  return Session;
}
function acceptSnapshot(next) {
  if (!next || typeof next !== 'object' || !next.players) return;
  if(Number.isFinite(next.seed))syncWorld(next.seed); state = next; lastSnapshotAt = performance.now();
  if(connectionStatus==='reconnecting')connectionStatus='connected';
  processStateFeedback();
}
function networkStatus(data) {
  const s = typeof data === 'string' ? {status: data, text: data} : data || {};
  connectionStatus = s.status || connectionStatus;
  diagnosticEvent('status', `${s.status||''}${s.phase ? ` [${s.phase}]` : ''}${s.errorType ? ` (${s.errorType})` : ''} · ${s.text||''}`);
  if (s.code) roomCode = s.code;
  if (s.playerId) localId = s.playerId;
  if (mode === 'online' || connecting) {
    const message = s.text || ({connecting:'连接信令服务…',open:'房间已打开',connected:'联机已连接',waiting:'等待同伴加入',disconnected:'与房主连接中断',closed:'连接已关闭'}[s.status]) || '正在连接…';
    status(message, s.status);
    text('room-code-display', roomCode);
  }
}
async function connectRoom(kind, code = '', name = inputName()) {
  if (connecting) return null;
  if(mode==='solo'&&!checkpointSolo('switch').ok){setPaused(true);return null;}
  await stopSession();
  const generation = connectGeneration;
  localIsHost = kind === 'host';
  setBusy(true); show('menu-message', false); status(kind === 'host' ? '正在建立联机房间…' : '正在寻找房主…', 'connecting');
  audio.unlock();
  try {
    const Session = await loadNetwork();
    if (generation !== connectGeneration) return null;
    const activeSession = new Session({
      onState: s => { if (session === activeSession) acceptSnapshot(s?.state || s); },
      onStatus: s => { if (session === activeSession) networkStatus(s); },
      onPeers: peers => { if (session === activeSession) { peerInfo = Array.isArray(peers) ? peers : []; hudClock = 1; } },
      onPeer: e => { hudClock = 1; diagnosticEvent('peer',JSON.stringify(e)); },
      onError: e => {
        if (session !== activeSession) return;
        const message = e?.message || e?.text || String(e || '连接中断');
        connectionStatus = 'error'; diagnosticEvent('error',message); visibleError(message);
      }
    });
    session = activeSession;
    const result = kind === 'host' ? await activeSession.host(cleanName(name), selectedSeed()) : await activeSession.join(String(code).trim().toUpperCase(), cleanName(name));
    if (generation !== connectGeneration || session !== activeSession) { activeSession.close(); return null; }
    localId = result.playerId; roomCode = result.code || code;
    state = result.state; if(Number.isFinite(state?.seed))syncWorld(state.seed); if (!state?.players) throw new Error('房主没有返回有效的游戏状态');
    beginGame('online'); setBusy(false); connectionStatus = 'connected';
    text('room-code-display', roomCode); lastSnapshotAt = performance.now();
    status(localIsHost ? '房间已创建 · 等待同伴加入' : '已连接房主 · 真实联机', 'connected');
    toast(localIsHost ? `房间 ${roomCode} 已创建。复制邀请链接，最多 4 人同行。` : '已进入联机房间。物资与求救进度由房主同步。', 5000);
    return {code:roomCode, playerId:localId};
  } catch (error) {
    if (generation !== connectGeneration) return null;
    if (session) { try { session.close(); } catch (_) {} session = null; }
    setBusy(false); connectionStatus = 'error';
    diagnosticEvent('join/host failed',`${error?.phase ? `[${error.phase}] ` : ''}${error?.type ? `(${error.type}) ` : ''}${error?.message||String(error)}`);
    visibleError(error?.message || '无法建立联机连接。可先独行，或更换网络后重试。');
    return null;
  }
}
async function copyRoom() {
  if (!roomCode || mode !== 'online') return;
  const url = new URL(location.href); url.search = ''; url.hash = ''; url.searchParams.set('room', roomCode);
  try { await navigator.clipboard.writeText(url.href); toast(`邀请链接已复制 · 房间 ${roomCode}`); }
  catch (_) { toast(`房间码：${roomCode}。让同伴在首页输入此码。`, 6000); }
}

function player() { return state?.players?.[localId]; }
// One ray query per displayed camera pose, shared by every fixed simulation
// substep, network interpolation and the on-screen reticle. The player angle
// is still recalculated from the current authoritative player position.
let frameAim = null;
function sampleFrameAim() {
  frameAim = mouse.active && mode !== 'demo' && mode !== 'menu'
    ? renderer.screenToWorld(mouse.x, mouse.y) : null;
}
function rawInput(consume = true) {
  const p = player();
  const input = neutral();
  input.mx = (keys.has('KeyD') || keys.has('ArrowRight') ? 1 : 0) - (keys.has('KeyA') || keys.has('ArrowLeft') ? 1 : 0) + touch.mx;
  input.my = (keys.has('KeyS') || keys.has('ArrowDown') ? 1 : 0) - (keys.has('KeyW') || keys.has('ArrowUp') ? 1 : 0) + touch.my;
  const len = Math.hypot(input.mx, input.my); if (len > 1) { input.mx /= len; input.my /= len; }
  if(renderer.cameraBasis){const b=renderer.cameraBasis,sx=input.mx,sy=input.my;input.mx=sx*b.right.x+sy*b.down.x;input.my=sx*b.right.y+sy*b.down.y;}
  input.angle = p?.angle ?? 1.55;
  if (touch.fireAiming || touch.aim) {
    const a=touch.fireAiming?touch.fireAngle:touch.angle,b=renderer.cameraBasis;
    input.angle=b?Math.atan2(Math.cos(a)*b.right.y+Math.sin(a)*b.down.y,Math.cos(a)*b.right.x+Math.sin(a)*b.down.x):a;
  } else if (frameAim && p) {
    input.angle = Math.atan2(frameAim.y - p.y, frameAim.x - p.x);
  } else if (touch.aimLatched && Number.isFinite(touch.aimAngle)) input.angle=touch.aimAngle;
  else if (len > 0.2) input.angle = Math.atan2(input.my, input.mx);
  // A complete click/tap may happen between slow rendering frames.
  input.fire = Boolean(pulses.fire) || mouse.down || keys.has('Space') || touch.firing || touch.stickFire;
  input.sprint = keys.has('ShiftLeft') || keys.has('ShiftRight') || touch.sprint;
  for (const k of ['interact','reload','useMed','flashlight']) input[k] = Boolean(pulses[k]);
  if (selectedWeapon) input.weapon = selectedWeapon;
  if (consume) pulses = {};
  if (debugInput && performance.now() < debugUntil) Object.assign(input, debugInput);
  else if (debugInput) debugInput = null;
  if (paused || document.hidden || endShown || mapOpen) return {...neutral(), angle:p?.angle || 0};
  return input;
}
function pulse(key) { if (mode !== 'menu' && !paused && !endShown && !mapOpen) pulses[key] = true; }
const controlCodes = new Set(['KeyW','KeyA','KeyS','KeyD','ArrowLeft','ArrowRight','ArrowUp','ArrowDown','Space','ShiftLeft','ShiftRight','KeyE','KeyR','KeyF','KeyQ','Digit1','Digit2','Digit3','Escape','KeyM']);
window.addEventListener('keydown', e => {
  if(pendingNewGame){
    if(e.code==='Escape'){e.preventDefault();cancelNewGame();return;}
    if(e.code==='Tab'){
      e.preventDefault();const first=$('new-game-cancel'),last=$('new-game-accept');
      (document.activeElement===first?last:first)?.focus();return;
    }
    if(e.code!=='Enter'&&e.code!=='Space')e.preventDefault();return;
  }
  if (e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement || e.target instanceof HTMLSelectElement) {
    if (e.code === 'Enter' && e.target.id === 'room-code') { e.preventDefault(); connectRoom('join', e.target.value); }
    if (e.code === 'Escape') e.target.blur();
    return;
  }
  if (controlCodes.has(e.code) && mode !== 'menu') e.preventDefault();
  if (e.code === 'Escape') { if (mapOpen) toggleMap(false); else if(kitOpen)toggleKit(false); else if(settingsOpen)toggleSettings(false); else if(objectiveOpen&&narrowScreen())toggleObjective(false); else setPaused(!paused); return; }
  keys.add(e.code);
  if (e.repeat) return;
  const actions = {KeyE:'interact',KeyR:'reload',KeyF:'flashlight',KeyQ:'useMed'};
  if (actions[e.code]) pulse(actions[e.code]);
  if (e.code === 'Space') pulse('fire');
  if (e.code === 'Digit1') selectedWeapon = 'shotgun';
  if (e.code === 'Digit2') selectedWeapon = 'axe';
  if (e.code === 'Digit3') selectedWeapon = 'flare';
  if (e.code === 'KeyM') toggleMap();
});
window.addEventListener('keyup', e => keys.delete(e.code));
window.addEventListener('blur', () => { stopActiveInput();checkpointSolo('background'); });
window.addEventListener('pagehide', () => { stopActiveInput();checkpointSolo('background'); });
document.addEventListener('visibilitychange', () => {
  if(document.hidden){stopActiveInput();if(mode==='solo'&&!endShown)setPaused(true);else checkpointSolo('background');}
});
const canControl=()=>mode!=='menu'&&!paused&&!endShown&&!mapOpen&&!pendingNewGame&&!document.hidden;
const capture=(el,id)=>{try{el.setPointerCapture(id);}catch(_){}};
const release=(el,id)=>{if(id!=null&&el.hasPointerCapture?.(id)){try{el.releasePointerCapture(id);}catch(_){}}};
canvas.addEventListener('pointerdown',e=>{
  if(e.pointerType==='touch'||!canControl())return;
  if(e.button===2){e.preventDefault();orbitPointer=e.pointerId;orbitLast={x:e.clientX,y:e.clientY};capture(canvas,e.pointerId);return;}
  if(e.button!==0||mousePointer!==null)return;
  e.preventDefault();audio.unlock();mousePointer=e.pointerId;mouse.down=true;mouse.active=true;mouse.x=e.clientX;mouse.y=e.clientY;pulse('fire');capture(canvas,e.pointerId);
});
canvas.addEventListener('pointermove',e=>{
  if(e.pointerType==='touch')return;
  if(orbitPointer===e.pointerId&&orbitLast){renderer.orbit?.(e.clientX-orbitLast.x,e.clientY-orbitLast.y);orbitLast={x:e.clientX,y:e.clientY};}
  mouse.x=e.clientX;mouse.y=e.clientY;mouse.active=true;
});
const endCanvasPointer=e=>{
  if(e.pointerId===mousePointer){mousePointer=null;mouse.down=false;if(e.type!=='pointerup')delete pulses.fire;release(canvas,e.pointerId);}
  if(e.pointerId===orbitPointer){orbitPointer=null;orbitLast=null;release(canvas,e.pointerId);}
};
window.addEventListener('pointerup',endCanvasPointer);
canvas.addEventListener('pointercancel',endCanvasPointer);canvas.addEventListener('lostpointercapture',endCanvasPointer);
canvas.addEventListener('wheel',e=>{if(mode==='menu'||paused||mapOpen)return;e.preventDefault();renderer.zoomBy?.(e.deltaY);},{passive:false});
canvas.addEventListener('contextmenu',e=>e.preventDefault());

// Keep the released touch direction in world space, so walking or a later camera
// change cannot silently redirect the next shot. A live mouse may still take over.
function rememberTouchAim(screenAngle) {
  const b=renderer.cameraBasis;
  touch.aimAngle=b?Math.atan2(Math.cos(screenAngle)*b.right.y+Math.sin(screenAngle)*b.down.y,Math.cos(screenAngle)*b.right.x+Math.sin(screenAngle)*b.down.x):screenAngle;
  touch.aimLatched=true;
}
function bindPad(padId, knobId, kind) {
  const pad=$(padId),knob=$(knobId);if(!pad)return;
  let pointer=null;
  const reset=()=>{
    const old=pointer;pointer=null;controlPointers.delete(padId);pad.classList.remove('active');if(knob)knob.style.transform='translate(0px, 0px)';
    if(kind==='move')touch.mx=touch.my=0;
    else{if(touch.aim&&!touch.fireAiming)rememberTouchAim(touch.angle);touch.aim=false;touch.stickFire=false;}
    release(pad,old);
  };
  controlResetters.set(padId,reset);
  const update=e=>{
    const r=pad.getBoundingClientRect(),radius=Math.max(1,Math.min(r.width,r.height)*.34);
    let x=(e.clientX-r.left-r.width/2)/radius,y=(e.clientY-r.top-r.height/2)/radius;
    const length=Math.hypot(x,y);if(length>1){x/=length;y/=length;}
    const dead=length<.12;
    if(knob)knob.style.transform=`translate(${x*radius}px, ${y*radius}px)`;
    if(kind==='move'){touch.mx=dead?0:x;touch.my=dead?0:y;}
    else{touch.aim=!dead;touch.stickFire=false;if(!dead){touch.angle=Math.atan2(y,x);if(!touch.fireAiming)rememberTouchAim(touch.angle);}}
  };
  pad.addEventListener('pointerdown',e=>{
    if(pointer!==null||!canControl())return;e.preventDefault();e.stopPropagation();audio.unlock();mouse.active=false;pointer=e.pointerId;controlPointers.set(padId,pointer);capture(pad,pointer);pad.classList.add('active');update(e);
  });
  pad.addEventListener('pointermove',e=>{if(e.pointerId===pointer){e.preventDefault();update(e);}});
  const end=e=>{if(e.pointerId===pointer)reset();};
  pad.addEventListener('pointerup',end);pad.addEventListener('pointercancel',end);pad.addEventListener('lostpointercapture',end);
}
bindPad('move-pad','move-stick','move');bindPad('aim-pad','aim-stick','aim');
function holdButton(id,field){
  const b=$(id);if(!b)return;let pointer=null,origin=null;
  const reset=()=>{
    const old=pointer;pointer=null;origin=null;controlPointers.delete(id);
    if(field==='firing'){
      if(touch.fireAiming)rememberTouchAim(touch.fireAngle);
      touch.fireAiming=false;
    }
    touch[field]=false;b.classList.remove('active');release(b,old);
  };
  controlResetters.set(id,reset);
  b.addEventListener('pointerdown',e=>{
    if(pointer!==null||!canControl())return;
    e.preventDefault();e.stopPropagation();audio.unlock();mouse.active=false;
    pointer=e.pointerId;origin={x:e.clientX,y:e.clientY};controlPointers.set(id,pointer);capture(b,pointer);touch[field]=true;
    if(field==='firing'){
      // Pressing fires along the existing heading; only a deliberate drag steers.
      touch.fireAiming=false;
      if(!touch.aimLatched){touch.aimAngle=player()?.angle??1.55;touch.aimLatched=true;}
      pulse('fire');
    }
    b.classList.add('active');
  });
  b.addEventListener('pointermove',e=>{
    if(field!=='firing'||e.pointerId!==pointer||!origin)return;
    e.preventDefault();
    const dx=e.clientX-origin.x,dy=e.clientY-origin.y;
    if(Math.hypot(dx,dy)<10)return;
    touch.fireAiming=true;touch.fireAngle=Math.atan2(dy,dx);rememberTouchAim(touch.fireAngle);
  });
  const end=e=>{if(e.pointerId!==pointer)return;if(field==='firing'&&e.type!=='pointerup')delete pulses.fire;reset();};
  b.addEventListener('pointerup',end);b.addEventListener('pointercancel',end);b.addEventListener('lostpointercapture',end);
}
holdButton('touch-fire','firing');holdButton('touch-sprint','sprint');
const bind=(id,fn)=>{const e=$(id);if(e)e.addEventListener('click',fn);};
bind('play-solo',()=>startSolo());bind('continue-solo',continueSolo);bind('watch-demo',startDemo);bind('create-room',()=>connectRoom('host'));
bind('new-game-cancel',cancelNewGame);bind('new-game-accept',()=>startSolo({replace:true}));bind('export-save',exportSavedGame);
bind('save-now',()=>checkpointSolo('manual'));bind('leave-unsaved',()=>returnMenu({discard:true}));bind('end-leave-unsaved',()=>returnMenu({discard:true}));
bind('join-room',()=>{const code=String($('room-code')?.value||'').trim();if(!code){visibleError('先输入同伴给你的房间码。');$('room-code')?.focus();return;}connectRoom('join',code);});
bind('copy-room',copyRoom);bind('resume',()=>setPaused(false));bind('pause-toggle',()=>setPaused(!paused));
bind('restart',()=>mode==='demo'?startDemo():mode==='online'?returnMenu():startSolo());
bind('back-menu',returnMenu);bind('end-back-menu',returnMenu);bind('end-restart',()=>mode==='demo'?startDemo():mode==='online'?returnMenu():startSolo());
bind('touch-interact',()=>pulse('interact'));bind('touch-reload',()=>pulse('reload'));bind('touch-med',()=>pulse('useMed'));bind('touch-light',()=>pulse('flashlight'));
bind('touch-weapon',()=>{const w=player()?.weapon||'shotgun';selectedWeapon=w==='shotgun'?'axe':w==='axe'?'flare':'shotgun';});
function updateSoundButton(){const e=$('sound-toggle');if(e){e.classList.toggle('is-muted',!audio.enabled);e.setAttribute('aria-pressed',String(audio.enabled));e.setAttribute('aria-label',audio.enabled?'关闭声音':'开启声音');e.title=audio.enabled?'关闭声音':'开启声音';}text('sound-label',audio.enabled?'声音开启':'声音关闭');}
$('quality-select')?.addEventListener('change',e=>{renderer.setQuality?.(e.target.value);savePreference('hollow-pines-quality',e.target.value);});
const savedQuality=preference('hollow-pines-quality')||'auto';if($('quality-select'))$('quality-select').value=savedQuality;renderer.setQuality?.(savedQuality);
let pixelStyle=preference('hollow-pines-pixel')!=='false';
function updatePixelStyle(){renderer.setPixelStyle?.(pixelStyle);const b=$('pixel-toggle');if(b){b.textContent=pixelStyle?'像素':'清晰';b.setAttribute('aria-pressed',String(pixelStyle));b.title=pixelStyle?'真实 3D · 像素呈现，点击切换清晰':'真实 3D · 清晰呈现，点击切换像素';}}
bind('pixel-toggle',()=>{pixelStyle=!pixelStyle;savePreference('hollow-pines-pixel',pixelStyle);updatePixelStyle();});updatePixelStyle();
document.querySelectorAll('[data-preview-hour]').forEach(b=>b.addEventListener('click',()=>{if(mode!=='menu')return;previewHour=Number(b.dataset.previewHour);state.time=0;state.cycle={...state.cycle,startHour:previewHour};document.querySelectorAll('[data-preview-hour]').forEach(x=>x.setAttribute('aria-pressed',String(x===b)));text('chapter-time',previewHour===15?'午后 · 环境预览':'深夜 · 环境预览');}));
bind('sound-toggle',()=>{audio.setEnabled(!audio.enabled);updateSoundButton();});
bind('fullscreen-toggle',async()=>{try{if(document.fullscreenElement)await document.exitFullscreen();else await document.documentElement.requestFullscreen();}catch(_){toast('当前浏览器不支持全屏，请横屏游玩。');}});
bind('map-toggle',()=>toggleMap());bind('map-close',()=>toggleMap(false));bind('touch-map',()=>{toggleKit(false);toggleMap();});
bind('touch-more',()=>toggleKit());bind('settings-toggle',()=>toggleSettings());bind('objective-toggle',()=>toggleObjective());
document.querySelectorAll('[data-weapon]').forEach(b=>b.addEventListener('click',()=>{selectedWeapon=b.dataset.weapon;}));
document.querySelectorAll('[data-action="restart"]').forEach(b=>b.addEventListener('click',()=>mode==='demo'?startDemo():mode==='online'?returnMenu():startSolo()));
document.querySelectorAll('[data-action="menu"]').forEach(b=>b.addEventListener('click',returnMenu));
const aimCaption=$('aim-pad')?.querySelector('span');if(aimCaption)aimCaption.textContent='瞄准';
function toggleMap(force) {
  const next=force==null?!mapOpen:Boolean(force);
  // Paused/end overlays own input. Explicit closing remains available during cleanup.
  if(mode==='menu'||(next&&(paused||endShown)))return;
  mapOpen=next;clearControls();if(mapOpen)toggleKit(false);
  show('map-panel',mapOpen);show('touch-controls',!mapOpen&&!paused&&!endShown&&narrowScreen());
  document.body.classList.toggle('map-open',mapOpen);if(mapOpen)drawMap();
}

// Deterministic preview helpers. Every action below still goes through the shared simulation.
// These are explicitly labelled AI actors, never substitutes for network peers.
const GRID=24, COLS=Math.ceil(world.width/GRID), ROWS=Math.ceil(world.height/GRID);
let navigationGrid=null;
function navGrid(){
  if(navigationGrid)return navigationGrid;
  navigationGrid=new Uint8Array(COLS*ROWS);
  for(let y=0;y<ROWS;y++)for(let x=0;x<COLS;x++)navigationGrid[y*COLS+x]=Sim.collides(world,x*GRID+GRID/2,y*GRID+GRID/2,12,null)?1:0;
  return navigationGrid;
}
function findRoute(from,to){
  const grid=navGrid(),at=(x,y)=>y*COLS+x;
  function freeNear(p){let x=clamp(Math.floor(p.x/GRID),0,COLS-1),y=clamp(Math.floor(p.y/GRID),0,ROWS-1);if(!grid[at(x,y)])return[x,y];for(let r=1;r<7;r++)for(let dy=-r;dy<=r;dy++)for(let dx=-r;dx<=r;dx++){let xx=x+dx,yy=y+dy;if(xx>=0&&xx<COLS&&yy>=0&&yy<ROWS&&!grid[at(xx,yy)])return[xx,yy];}return[x,y];}
  const a=freeNear(from),b=freeNear(to),start=at(...a),end=at(...b),cost=new Float32Array(grid.length);cost.fill(Infinity);cost[start]=0;
  const prev=new Int32Array(grid.length);prev.fill(-1);const visited=new Uint8Array(grid.length);
  const heap=[];
  const push=(id,f)=>{let i=heap.length;heap.push({id,f});while(i){const p=(i-1)>>1;if(heap[p].f<=f)break;heap[i]=heap[p];i=p;}heap[i]={id,f};};
  const pop=()=>{const first=heap[0],last=heap.pop();if(heap.length){let i=0;while(true){let l=i*2+1;if(l>=heap.length)break;let r=l+1,j=r<heap.length&&heap[r].f<heap[l].f?r:l;if(heap[j].f>=last.f)break;heap[i]=heap[j];i=j;}heap[i]=last;}return first.id;};
  push(start,0);let count=0;
  while(heap.length&&count++<10000){const id=pop();if(visited[id])continue;visited[id]=1;if(id===end)break;const x=id%COLS,y=Math.floor(id/COLS);
    for(const [dx,dy]of[[1,0],[-1,0],[0,1],[0,-1],[1,1],[1,-1],[-1,1],[-1,-1]]){let nx=x+dx,ny=y+dy;if(nx<0||ny<0||nx>=COLS||ny>=ROWS)continue;const n=at(nx,ny);if(grid[n]||visited[n])continue;if(dx&&dy&&(grid[at(x+dx,y)]||grid[at(x,y+dy)]))continue;const nc=cost[id]+(dx&&dy?1.414:1);if(nc<cost[n]){cost[n]=nc;prev[n]=id;push(n,nc+Math.hypot(nx-b[0],ny-b[1]));}}
  }
  if(start!==end&&prev[end]<0)return[{x:to.x,y:to.y}];
  const ids=[];for(let n=end;n!==start&&n>=0;n=prev[n])ids.push(n);ids.reverse();return ids.map(n=>({x:n%COLS*GRID+GRID/2,y:Math.floor(n/COLS)*GRID+GRID/2}));
}
function demoGoal(p,id){
  const downed=Object.values(state.players).find(o=>o.id!==id&&o.downed);if(downed)return{x:downed.x,y:downed.y,key:'revive-'+downed.id};
  const pr=state.progress;
  if(pr.signal>=60)return {...world.pois.extraction,key:'extract'};
  if(pr.radio)return{...(world.anchors?.hold||world.spawn),key:'hold'};
  if(!pr.fuel&&!pr.generator){const l=state.loot.find(l=>l.type==='fuel'&&!l.taken);if(l)return{...l,key:l.id};}
  if(!pr.fuse&&!pr.radio){const l=state.loot.find(l=>l.type==='fuse'&&!l.taken);if(l)return{...l,key:l.id};}
  if(!pr.generator)return{...(world.anchors?.generator||{x:world.pois.generator.x,y:world.pois.generator.y+28}),key:'generator'};
  return{...(world.anchors?.radio||{x:world.pois.radio.x,y:world.pois.radio.y+25}),key:'radio'};
}
function demoCanSee(a,b){
  const n=Math.ceil(Math.hypot(b.x-a.x,b.y-a.y)/12);
  for(let i=1;i<n;i++)if(Sim.collides(world,a.x+(b.x-a.x)*i/n,a.y+(b.y-a.y)*i/n,1,state.door))return false;
  return true;
}
function autopilot(id,dt){
  const p=state.players[id];if(!p||!p.alive||p.extracted)return neutral();
  let brain=demoBrains.get(id);if(!brain){brain={route:[],goal:'',check:0,last:{x:p.x,y:p.y},stuck:0,actions:0};demoBrains.set(id,brain);}
  let goal=demoGoal(p,id);
  if(id!=='demo-guide'&&!Object.values(state.players).some(o=>o.downed)){
    const lead=state.players['demo-guide'];if(lead&&!lead.extracted&&goal.key!=='extract')goal={x:lead.x+26*Math.cos(lead.angle+1.8),y:lead.y+26*Math.sin(lead.angle+1.8),key:'follow'};
  }
  brain.check-=dt;brain.actions-=dt;
  if(brain.goal!==goal.key||brain.check<0){brain.route=findRoute(p,goal);brain.goal=goal.key;brain.check=goal.key==='follow'?1.4:3;}
  while(brain.route.length&&Math.hypot(brain.route[0].x-p.x,brain.route[0].y-p.y)<18)brain.route.shift();
  const target=brain.route[0]||goal,dx=target.x-p.x,dy=target.y-p.y,dd=Math.hypot(dx,dy);
  const remaining=Math.hypot(goal.x-p.x,goal.y-p.y),input=neutral();
  if(remaining>(goal.key==='follow'?44:32)&&dd>3){input.mx=dx/dd;input.my=dy/dd;}
  input.angle=dd>4?Math.atan2(dy,dx):p.angle;
  const nearby=(state.enemies||[]).filter(e=>e.alive).map(e=>({e,d:Math.hypot(e.x-p.x,e.y-p.y)})).filter(o=>o.d<280&&demoCanSee(p,o.e)).sort((a,b)=>a.d-b.d);
  if(nearby.length){const {e,d}=nearby[0];input.angle=Math.atan2(e.y-p.y,e.x-p.x);input.weapon=p.ammo>0||p.reserve>0?'shotgun':'axe';input.fire=d<(input.weapon==='axe'?61:215);if(d<49){const a=Math.atan2(p.y-e.y,p.x-e.x);input.mx=Math.cos(a);input.my=Math.sin(a);}}
  else input.weapon='shotgun';
  input.sprint=!nearby.length&&remaining>170&&p.stamina>34;
  const hint=Sim.getInteractionHint(state,id);
  if(brain.actions<=0){
    input.reload=p.ammo===0&&p.reserve>0&&p.reload<=0;input.useMed=p.hp<52&&p.medkits>0;
    input.interact=Boolean(hint&&(hint.type==='loot'||hint.type==='revive'||hint.type==='generator'&&state.progress.fuel&&!state.progress.generator||hint.type==='radio'&&state.progress.generator&&state.progress.fuse&&!state.progress.radio||hint.type==='extract'&&state.progress.signal>=60||hint.type==='door'&&!state.door.open));
    if(input.interact||input.reload||input.useMed)brain.actions=.45;
  }
  return input;
}

function processStateFeedback(){
  if(!state)return;const p=player();
  for(const e of state.events||[]){
    if(eventSeen.has(e.id))continue;eventSeen.add(e.id);
    if(mode!=='menu'&&e.text&&!['join','down'].includes(e.type))toast(e.text,4000);
    if(e.type==='down'&&e.text)toast(e.text,6000);
    if(['loot','heal','extract','win','revive'].includes(e.type))audio.effect(e.type,e.x,e.y,p);
    if(e.type==='objective')audio.effect(/发电机|电台/.test(e.text)?'generator':'radio',e.x,e.y,p);
  }
  for(const fx of state.fx||[]){
    if(fxSeen.has(fx.id))continue;fxSeen.add(fx.id);
    const types={muzzle:'shot',slash:'axe',hit:'hurt',heal:'heal',empty:'empty',flare:'flare',wood:'hit'};
    if(types[fx.type])audio.effect(types[fx.type],fx.x,fx.y,p);
  }
  if(eventSeen.size>250)eventSeen=new Set((state.events||[]).map(e=>e.id));
  if(fxSeen.size>500)fxSeen=new Set((state.fx||[]).map(e=>e.id));
  if(p){
    const old=playerMemory.get(p.id);
    if(old){if(p.hp<old.hp)damageFlash=1;if(p.reload>0&&old.reload<=0)audio.effect('reload');if(p.light!==old.light)audio.effect('light');}
    playerMemory.set(p.id,{hp:p.hp,reload:p.reload,light:p.light});
  }
}

function interpolateState(dt){
  if(mode!=='online')return state;
  const draw={...state,players:{}};
  for(const p of Object.values(state.players||{})){
    let prev=smoothPlayers.get(p.id);if(!prev||Math.hypot(prev.x-p.x,prev.y-p.y)>160){prev={x:p.x,y:p.y,angle:p.angle};smoothPlayers.set(p.id,prev);}
    const blend=1-Math.exp(-dt*(p.id===localId?28:16));prev.x+=(p.x-prev.x)*blend;prev.y+=(p.y-prev.y)*blend;
    const da=Math.atan2(Math.sin(p.angle-prev.angle),Math.cos(p.angle-prev.angle));prev.angle+=da*blend;
    draw.players[p.id]={...p,x:prev.x,y:prev.y,angle:p.id===localId&&!paused?rawInput(false).angle:prev.angle};
  }
  return draw;
}

function updateHUD(){
  const p=player();if(!p||mode==='menu')return;
  const hp=clamp(p.hp/Math.max(1,p.maxHp||100),0,1),st=clamp(p.stamina/Math.max(1,p.maxStamina||100),0,1);
  if($('hp-fill'))$('hp-fill').style.width=`${hp*100}%`;
  if($('stamina-fill'))$('stamina-fill').style.width=`${st*100}%`;
  text('hp-value',Math.ceil(p.hp));text('ammo-value',p.weapon==='axe'?'—':p.weapon==='flare'?p.flares:`${p.ammo} / ${p.reserve}`);
  text('med-value',p.medkits);text('flare-value',p.flares);
  text('weapon-label',p.reload>0?`装填 ${p.reload.toFixed(1)}s`:$('weapon-label')?.closest('[data-weapon]')?'猎枪':weaponNames[p.weapon]||p.weapon);
  document.querySelectorAll('[data-weapon]').forEach(b=>b.classList.toggle('active',b.dataset.weapon===p.weapon));
  text('player-name-display',p.name);
  document.body.classList.toggle('critical-health',p.hp<30);document.body.classList.toggle('flashlight-off',!p.light);
  const obj=Sim.getObjective(state);text('objective-title',obj.title);text('objective-detail',obj.detail);
  text('phase-label',({explore:'搜寻',signal:'坚守',extract:'撤离',won:'生还',lost:'失联'})[state.phase]||'夜行');
  const secs=Math.floor(state.time||0);text('game-time',`${String(Math.floor(secs/60)).padStart(2,'0')}:${String(secs%60).padStart(2,'0')}`);
  const env=Sim.environmentAt(state),hour=Math.floor(env.hour),minute=Math.floor((env.hour-hour)*60);
  text('world-clock',`${String(hour).padStart(2,'0')}:${String(minute).padStart(2,'0')}`);
  text('weather-label',env.rain>.65?'林间细雨':env.rain>.24?'阴云流动':env.daylight>.55?'晴光穿林':env.twilight>.4?'暮色渐浓':'夜雾静林');
  document.body.dataset.dayPhase=env.phase;
  if(obj.target){const distance=Math.round(Math.hypot(obj.target.x-p.x,obj.target.y-p.y)*(Sim.WORLD_SCALE||.04)),a=Math.atan2(obj.target.y-p.y,obj.target.x-p.x);text('objective-distance',`${distance} m`);const arrow=$('objective-compass');if(arrow)arrow.style.transform=`rotate(${a+Math.PI/2}rad)`;}
  const hint=Sim.getInteractionHint(state,localId),hintEl=$('interaction-hint');
  if(hintEl){hintEl.hidden=!hint||paused||mode==='demo'||narrowScreen();if(hint)hintEl.textContent=`${narrowScreen()?'互动':'E'} · ${hint.text}`;}
  const touchInteract=$('touch-interact');if(touchInteract){touchInteract.classList.toggle('ready',Boolean(hint));touchInteract.title=hint?.text||'互动';touchInteract.setAttribute('aria-label',hint?.text||'拾取或使用');touchInteract.textContent=hint?'使用':'互动';}
  const tl=$('touch-light');if(tl){tl.classList.toggle('active',p.light);tl.setAttribute('aria-pressed',String(p.light));}
  const tw=$('touch-weapon');if(tw){const label=p.weapon==='shotgun'?'猎枪':p.weapon==='axe'?'手斧':'信号棒';const amount=p.weapon==='shotgun'?`${p.ammo}/${p.reserve}`:p.weapon==='flare'?String(p.flares):'';tw.textContent=p.reload>0?`装填 ${p.reload.toFixed(1)}s`:`${label} ${amount} ↻`;tw.setAttribute('aria-label',`切换武器，当前${label}`);}
  show('downed-message',p.downed);text('downed-message','你已倒下 · 等待同伴靠近后救援');
  if(mode==='online'){
    const count=Object.values(state.players).length;
    if(connectionStatus==='connected'||connectionStatus==='open'||connectionStatus==='waiting')status(count>1?`真实联机 · ${count} / 4 人${localIsHost?' · 房主':''}`:localIsHost?'房间已创建 · 等待同伴':'已连接房主',count>1?'connected':'waiting');
    text('room-code-display',roomCode);
  }
  updateRoster();
  if(state.phase==='won'||state.phase==='lost'){
    if(!endShown){endShown=true;endAt=performance.now();clearControls();show('pause-menu',false);show('end-screen',true);show('touch-controls',false);text('end-title',state.phase==='won'?'黎明之前，你们活了下来。':'森林收走了最后一束光。');text('end-detail',state.phase==='won'?`生还用时 ${Math.floor(secs/60)} 分 ${secs%60} 秒 · 击退 ${state.stats?.kills||0} 个暗影`:`坚持了 ${Math.floor(secs/60)} 分 ${secs%60} 秒。把同伴留在光里，下一次会走得更远。`);text('end-restart',mode==='online'?'返回大厅':'再次进入森林');checkpointSolo('ending');}
  }
  if(mapOpen)drawMap();
}
function updateRoster(){
  const list=$('players-list');if(!list)return;
  const members=Object.values(state.players||{}),stamp=members.map(p=>`${p.id}:${Math.ceil(p.hp)}:${p.downed}:${p.extracted}`).join('|');if(stamp===peerListStamp)return;peerListStamp=stamp;
  list.replaceChildren();members.forEach((p,i)=>{
    const item=document.createElement('div');item.className='squad-member'+(p.id===localId?' is-you':'')+(p.downed?' is-downed':'');
    const marker=document.createElement('span');marker.className='member-dot';marker.style.setProperty('--member-color',['#c9ac70','#85b5bd','#bd918e','#b5b894'][i%4]);
    const name=document.createElement('span');name.className='member-name';name.textContent=p.name;
    const detail=document.createElement('span');detail.className='member-state';detail.textContent=p.extracted?'已撤离':p.downed?'倒下':p.id===localId?'你':mode==='demo'?'AI':`${Math.ceil(p.hp)} HP`;
    item.append(marker,name,detail);list.append(item);
  });
}
function drawMap(){
  const c=$('map-canvas');if(!c)return;const ctx=c.getContext('2d'),r=c.getBoundingClientRect();
  const w=Math.max(280,Math.round(r.width)||440),h=Math.max(200,Math.round(r.height)||330);if(c.width!==w||c.height!==h){c.width=w;c.height=h;}
  ctx.fillStyle='#101711';ctx.fillRect(0,0,w,h);const scale=Math.min((w-32)/world.width,(h-32)/world.height),ox=(w-world.width*scale)/2,oy=(h-world.height*scale)/2;
  const point=(x,y)=>[ox+x*scale,oy+y*scale];ctx.strokeStyle='#34412d';
  for(const t of world.trees||[]){const[x,y]=point(t.x,t.y);ctx.fillStyle='#283425';ctx.fillRect(x,y,2,2);}
  for(const path of world.paths||[]){ctx.beginPath();path.points.forEach((p,i)=>{const[x,y]=point(p.x,p.y);i?ctx.lineTo(x,y):ctx.moveTo(x,y);});ctx.strokeStyle='#665e43';ctx.lineWidth=Math.max(1,path.width*scale*.6);ctx.stroke();}
  ctx.font='11px system-ui';ctx.textBaseline='middle';
  for(const[key,p]of Object.entries(world.pois||{})){if(['generator','radio'].includes(key))continue;const[x,y]=point(p.x,p.y);ctx.fillStyle='#c0ab76';ctx.fillRect(x-2,y-2,4,4);ctx.fillStyle='#afa890';ctx.fillText(p.label,x+6,y);}
  for(const p of Object.values(state.players||{})){const[x,y]=point(p.x,p.y);ctx.fillStyle=p.id===localId?'#f2d896':'#93c6c8';ctx.beginPath();ctx.arc(x,y,3.5,0,Math.PI*2);ctx.fill();if(p.id===localId){ctx.strokeStyle='#e0c786';ctx.beginPath();ctx.moveTo(x,y);ctx.lineTo(x+Math.cos(p.angle)*12,y+Math.sin(p.angle)*12);ctx.stroke();}}
}

// Opt-in diagnostics for actual WebRTC verification. Never shown in normal play.
function diagnosticEvent(kind,detail=''){
  if(!diagnosticEnabled)return;
  diagnosticLog.push(`${(performance.now()/1000).toFixed(1)} ${kind}: ${String(detail).slice(0,200)}`);
  if(diagnosticLog.length>12)diagnosticLog.shift();
}
function diagnosticConnections(){
  const result=new Set();
  if(session?.conn)result.add(session.conn);
  for(const c of session?.connections?.values?.()||[])result.add(c);
  for(const list of Object.values(session?.peer?.connections||{}))for(const c of list||[])result.add(c);
  return [...result];
}
async function diagnosticTransportStats(connections){
  const lines=[];
  for(const c of connections){
    const pc=c.peerConnection;if(!pc?.getStats)continue;
    try{
      const reports=await pc.getStats();let pair=null;
      reports.forEach(r=>{if(r.type==='transport'&&r.selectedCandidatePairId)pair=reports.get(r.selectedCandidatePairId);});
      if(!pair)reports.forEach(r=>{if(r.type==='candidate-pair'&&r.state==='succeeded'&&r.nominated)pair=r;});
      if(pair){const l=reports.get(pair.localCandidateId),r=reports.get(pair.remoteCandidateId);lines.push(`transport ${l?.candidateType||'?'} > ${r?.candidateType||'?'} / ${l?.protocol||'?'} · sent ${pair.bytesSent||0}B received ${pair.bytesReceived||0}B`);}
      else lines.push('transport: no selected ICE pair');
    }catch(e){lines.push(`stats: ${e.message}`);}
  }
  diagnosticStats=lines.join('\n');
}
function updateDiagnostics(dt){
  if(!diagnosticEnabled)return;
  if(!diagnosticPanel){
    diagnosticPanel=document.createElement('pre');diagnosticPanel.id='diagnostics';diagnosticPanel.setAttribute('aria-label','联机测试诊断');
    diagnosticPanel.style.cssText='position:fixed;z-index:100;top:74px;right:12px;max-width:min(610px,94vw);max-height:66vh;overflow:auto;margin:0;padding:12px;background:rgba(3,10,8,.94);border:1px solid #71856d;color:#d3dec8;font:11px/1.5 ui-monospace,monospace;white-space:pre-wrap;pointer-events:auto;user-select:text';
    document.body.append(diagnosticPanel);
  }
  diagnosticClock+=dt;if(diagnosticClock<.25)return;diagnosticClock=0;
  const p=player(),peer=session?.peer,cons=diagnosticConnections();
  const rtc=cons.map((c,i)=>{const pc=c.peerConnection;return `conn${i} ${c.peer||'?'} data=${c.open} rtc=${pc?.connectionState||'-'} ice=${pc?.iceConnectionState||'-'} signal=${pc?.signalingState||'-'} gather=${pc?.iceGatheringState||'-'} sdp=${!!pc?.localDescription}/${!!pc?.remoteDescription}`;});
  const key=rtc.join('|');if(key&&key!==diagnosticConnectionKey){diagnosticConnectionKey=key;diagnosticEvent('RTC',key);}
  if(performance.now()-diagnosticStatsAt>1800){diagnosticStatsAt=performance.now();diagnosticTransportStats(cons);}
  const ps=Object.values(state?.players||{}).map(p=>`${p.id} / ${p.name}: (${p.x.toFixed(1)},${p.y.toFixed(1)}) hp${p.hp}`).join('\n');
  diagnosticPanel.textContent=[
    'HOLLOW PINES · OPT-IN DIAGNOSTICS',
    `mode=${mode} role=${session?.role||'-'} room=${roomCode||'-'} state=${connectionStatus}`,
    `peer.id=${peer?.id||'-'} open=${peer?.open??'-'} disconnected=${peer?.disconnected??'-'} destroyed=${peer?.destroyed??'-'}`,
    `local=${localId} snapshotAge=${lastSnapshotAt?Math.round(performance.now()-lastSnapshotAt)+'ms':'-'} players=${Object.keys(state?.players||{}).length} gameTime=${(state?.time||0).toFixed(2)}`,
    'PAGE '+document.visibilityState+' focus='+document.hasFocus(), 'RENDER '+JSON.stringify(renderer.stats||{}),'ENVIRONMENT '+JSON.stringify(Sim.environmentAt(state)),...rtc,diagnosticStats,'PLAYERS',ps,'EVENTS',...diagnosticLog
  ].filter(Boolean).join('\n');
}

function frame(now){
  const dt=Math.min(.25,Math.max(.001,(now-lastFrame)/1000));lastFrame=now;
  if(state){
    sampleFrameAim();
    if(mode==='menu'){state.time+=dt;document.body.dataset.dayPhase=Sim.environmentAt(state).phase;}
    else if((mode==='solo'||mode==='demo')&&!paused&&!endShown&&!document.hidden){
      accumulator=Math.min(accumulator+dt,.25);
      while(accumulator>=1/60){
        const inputs={};
        if(mode==='demo'){for(const id of Object.keys(state.players))inputs[id]=autopilot(id,1/60);}
        else inputs[localId]=rawInput(true);
        Sim.step(state,inputs,1/60);accumulator-=1/60;
      }
      processStateFeedback();
      if(mode==='solo'&&now>=nextSaveAt)checkpointSolo('auto');
    }else if(mode==='online'&&session){session.sendInput(rawInput(true));session.update?.(dt);}
    const drawState=interpolateState(dt),p=drawState?.players?.[localId];
    let aim;
    if(frameAim)aim=frameAim;
    else if(p)aim={x:p.x+Math.cos(p.angle)*100,y:p.y+Math.sin(p.angle)*100};
    renderer.render(drawState,localId,dt,{mode,demo:mode==='demo',paused,aim,camera:cameraOverride||undefined});
    if($('loading')&&!$('loading').hidden)show('loading',false);
    damageFlash=Math.max(0,damageFlash-dt*2.8);document.body.style.setProperty('--damage-flash',damageFlash.toFixed(3));
    if(mode!=='menu')audio.update(drawState,p,dt,world);
    hudClock+=dt;if(hudClock>.1){hudClock=0;updateHUD();}
    if(mode==='demo'&&endShown&&now-endAt>9000)startDemo();
    updateDiagnostics(dt);
  }
  requestAnimationFrame(frame);
}

if($('world-seed'))$('world-seed').value=String(startSeed);
bind('new-forest',()=>{if(mode!=='menu')return;const a=new Uint32Array(1);crypto.getRandomValues(a);$('world-seed').value=String(a[0]||1);resetTracking();makePreview();toast('已重新生成林区 · 地形、林道与植被使用新种子。');});
$('world-seed')?.addEventListener('change',()=>{if(mode==='menu'){resetTracking();makePreview();}});
const savedName=preference('hollow-pines-name');if(savedName&&$('player-name'))$('player-name').value=savedName;
const initialParams=new URLSearchParams(location.search);if(initialParams.get('room')&&$('room-code')){$('room-code').value=initialParams.get('room').toUpperCase();status('邀请已就绪 · 输入名字后加入房间','invite');}
window.addEventListener('resize',()=>{stopActiveInput();syncInputLayout();renderer.resize?.();if(mode!=='menu')show('touch-controls',!paused&&!endShown&&!mapOpen&&narrowScreen());if(mapOpen)drawMap();});
window.addEventListener('beforeunload',()=>{stopActiveInput();checkpointSolo('background');try{session?.close();}catch(_){}});
window.addEventListener('storage',e=>{if(e.key===SAVE_KEY||e.key===BACKUP_KEY){if(mode==='menu')refreshSaveMenu();else if(mode==='solo')nextSaveAt=0;}});
syncInputLayout();makePreview();refreshSaveMenu();updateSoundButton();
window.__game={
  get state(){return state;},get world(){return world;},get mode(){return mode;},get playerId(){return localId;},get renderer(){return renderer;},get network(){return session;},
  startSolo,continueSolo,startDemo,hostRoom:(name)=>connectRoom('host','',name||inputName()),joinRoom:(code,name)=>connectRoom('join',code,name||inputName()),stop:returnMenu,
  saveSolo:()=>checkpointSolo('manual'),saveInfo:()=>({status:saveStatus.status,ok:saveStatus.ok,savedAt:saveStatus.record?.savedAt||null,runId:activeRunId}),
  pause:()=>setPaused(true),resume:()=>setPaused(false),
  input:(value,seconds=1)=>{debugInput={...value};debugUntil=performance.now()+Math.max(0,seconds)*1000;},
  camera:(x,y)=>{cameraOverride=x==null?null:{x,y};},
  inspect:()=>({mode,paused,roomCode,connectionStatus,playerId:localId,players:Object.values(state.players||{}).map(p=>({id:p.id,name:p.name,x:p.x,y:p.y,hp:p.hp,weapon:p.weapon,downed:p.downed})),progress:state.progress,phase:state.phase,time:state.time,peers:peerInfo}),
  teleport:(x,y)=>{if(mode==='online')return false;const p=player();if(!p||Sim.collides(world,x,y,10,state.door))return false;p.x=x;p.y=y;return true;},
  controls:()=>({pointers:Object.fromEntries(controlPointers),mousePointer,orbitPointer,mx:touch.mx,my:touch.my,aim:touch.aim,aimLatched:touch.aimLatched,latchedAngle:touch.aimAngle,fireAiming:touch.fireAiming,firing:touch.firing,sprint:touch.sprint,stickFire:touch.stickFire,mouseDown:mouse.down,keys:[...keys],kitOpen,settingsOpen,objectiveOpen,mapOpen,pendingFire:Boolean(pulses.fire)}),
  capture:()=>canvas.toDataURL('image/png')
};
requestAnimationFrame(frame);
if(initialParams.get('demo')==='1')startDemo();
if(initialParams.get('solo')==='1')startSolo();
