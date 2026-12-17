/** Versioned, local single-player saves. Network snapshots are deliberately not used:
 * the authoritative RNG, noises, resident enemies and input-independent timers matter.
 * No wall-clock catch-up is applied when a player returns to the forest.
 */
export const SAVE_KEY = 'hollow-pines-solo-v1';
export const BACKUP_KEY = 'hollow-pines-solo-backup-v1';
export const SAVE_VERSION = 1;
const KIND = 'hollow-pines-solo';
const MAX_LENGTH = 2 * 1024 * 1024;
const uint = n => Number.isInteger(n) && n >= 0 && n <= 0xffffffff;
const number = (n, min = -1e9, max = 1e9) => Number.isFinite(n) && n >= min && n <= max;
const object = x => x !== null && typeof x === 'object' && !Array.isArray(x);
const bool = x => typeof x === 'boolean';
const string = (x, max = 160) => typeof x === 'string' && x.length <= max;
const position = x => object(x) && number(x.x, -1000, 3400) && number(x.y, -1000, 2800);
const fields = (x, keys, fn) => object(x) && keys.every(key => fn(x[key]));
const list = (x, max, fn) => Array.isArray(x) && x.length <= max && x.every(fn);
const unique = xs => new Set(xs).size === xs.length;

// Reject excessive nesting, non-JSON values and unusable numeric fields before
// serialisation can silently turn NaN / Infinity into null.
function validTree(value, depth = 0, budget = {left: 100000}) {
  if (--budget.left < 0 || depth > 16) return false;
  if (value === null || typeof value === 'boolean') return true;
  if (typeof value === 'number') return Number.isFinite(value);
  if (typeof value === 'string') return value.length <= 2048;
  if (!object(value) && !Array.isArray(value)) return false;
  return Object.entries(value).every(([key, v]) => !['__proto__', 'prototype', 'constructor'].includes(key) && validTree(v, depth + 1, budget));
}

export function validateSoloState(state, playerId = 'local') {
  if (!validTree(state) || !object(state) || state.version !== 3 || playerId !== 'local') return false;
  if (!uint(state.seed) || !uint(state.rng) || !number(state.time, 0, 31536000)) return false;
  if (!['explore', 'signal', 'extract', 'won', 'lost'].includes(state.phase)) return false;
  if (!fields(state, ['eventId', 'fxId', 'enemyId'], n => Number.isSafeInteger(n) && n >= 0) || !number(state.waveTimer, -60, 86400)) return false;
  const cycle = state.cycle;
  if (!object(cycle) || !number(cycle.secondsPerDay, 60, 86400) || !number(cycle.startHour, 0, 24) || !number(cycle.weatherPeriod, 60, 3600)) return false;
  if (!object(state.players) || Object.keys(state.players).length !== 1 || !state.players.local) return false;
  const p = state.players.local;
  if (p.id !== 'local' || !position(p) || !string(p.name, 18) || !p.name.length || !['shotgun', 'axe', 'flare'].includes(p.weapon)) return false;
  if (!fields(p, ['elevation', 'angle'], n => number(n)) || !fields(p, ['hp', 'stamina'], n => number(n, 0, 100))) return false;
  if (p.maxHp !== 100 || p.maxStamina !== 100 || p.maxAmmo !== 2 || !Number.isInteger(p.ammo) || !number(p.ammo, 0, 2)) return false;
  if (!fields(p, ['reserve', 'medkits', 'flares', 'score'], n => Number.isSafeInteger(n) && n >= 0 && n <= 1000000)) return false;
  if (!fields(p, ['reviveProgress', 'reload', 'cooldown', 'hurt', 'step', 'lastSeen', 'safeUntil'], n => number(n, 0))) return false;
  if (!fields(p, ['light', 'alive', 'downed', 'extracted'], bool) || !object(p._buttons) || !Object.values(p._buttons).every(bool)) return false;
  const pr = state.progress;
  if (!fields(pr, ['fuel', 'fuse'], n => Number.isInteger(n) && number(n, 0, 1000)) || !fields(pr, ['generator', 'radio'], bool)) return false;
  if (!number(pr.signal, 0, 60) || !number(pr.extract, 0) || !list(pr.extracted, 1, id => id === 'local') || !unique(pr.extracted)) return false;
  if (!object(state.door) || !bool(state.door.open) || !number(state.door.hp, 0, 140)) return false;
  if (!fields(state.stats, ['kills', 'shots', 'damageTaken'], n => number(n, 0))) return false;
  if (!list(state.enemies, 256, e => position(e) && string(e.id, 64) && ['crawler', 'stalker'].includes(e.type)
    && fields(e, ['hp', 'maxHp'], n => number(n, 0, 10000)) && fields(e, ['alive', 'resident'], bool)
    && fields(e, ['angle', 'attackCd', 'alert', 'wander', 'wanderTime', 'stun', 'notice', 'speed', 'directedUntil', 'elevation'], n => number(n))
    && (e.target === null || e.target === 'local') && (e.destination === undefined || position(e.destination))
    && (e.directedUntil <= state.time || position(e.destination)))) return false;
  if (!unique(state.enemies.map(e => e.id))) return false;
  if (!list(state.loot, 512, l => position(l) && string(l.id, 64) && ['fuel', 'fuse', 'ammo', 'medkit', 'flare'].includes(l.type)
    && Number.isInteger(l.amount) && number(l.amount, 1, 10000) && string(l.label) && bool(l.taken) && number(l.elevation))) return false;
  if (!unique(state.loot.map(l => l.id))) return false;
  if (!list(state.noise, 256, n => position(n) && number(n.r, 0, 10000) && number(n.life, 0, 120) && string(n.kind, 32))) return false;
  if (!list(state.flares, 128, f => position(f) && string(f.id, 64) && number(f.life, 0, 120) && number(f.maxLife, 0, 120))) return false;
  if (!list(state.projectiles, 256, p => position(p) && position({x: p.x2, y: p.y2}) && number(p.life, 0, 120) && number(p.maxLife, 0, 120) && number(p.angle))) return false;
  if (!list(state.fx, 512, f => position(f) && Number.isSafeInteger(f.id) && string(f.type, 64) && number(f.life, 0, 120) && number(f.maxLife, 0, 120))) return false;
  if (!list(state.events, 64, e => position(e) && Number.isSafeInteger(e.id) && number(e.t, 0, state.time + 1) && string(e.type, 64) && string(e.text, 512))) return false;
  return true;
}

function checksum(text) {
  let h = 2166136261;
  for (let i = 0; i < text.length; i++) h = Math.imul(h ^ text.charCodeAt(i), 16777619);
  return (h >>> 0).toString(16).padStart(8, '0');
}
const payloadFor = r => ({kind: r.kind, version: r.version, savedAt: r.savedAt, runId: r.runId, playerId: r.playerId, state: r.state});

export function createSoloRecord({state, playerId, mode, runId, savedAt = Date.now()}) {
  if (mode !== 'solo') throw new Error('Only a local single-player session can be saved.');
  if (!validateSoloState(state, playerId) || !string(runId, 100) || !runId.length || !Number.isSafeInteger(savedAt) || savedAt < 1) throw new Error('Invalid single-player state.');
  const copy = JSON.parse(JSON.stringify(state));
  // Physical buttons do not survive refresh. Timers, danger and RNG do.
  copy.players.local._buttons = {};
  const record = {kind: KIND, version: SAVE_VERSION, savedAt, runId, playerId, state: copy};
  record.checksum = checksum(JSON.stringify(record));
  return record;
}

export function decodeSoloRecord(raw) {
  if (raw === null || raw === undefined) return {status: 'empty', record: null};
  if (typeof raw !== 'string' || raw.length > MAX_LENGTH) return {status: 'invalid', record: null};
  try {
    const record = JSON.parse(raw);
    if (!object(record) || record.kind !== KIND) return {status: 'invalid', record: null};
    if (record.version !== SAVE_VERSION || record.state?.version !== 3) return {status: 'unsupported', record: null};
    if (!Number.isSafeInteger(record.savedAt) || record.savedAt < 1 || !string(record.runId, 100) || !record.runId.length
      || !validateSoloState(record.state, record.playerId) || record.checksum !== checksum(JSON.stringify(payloadFor(record)))) return {status: 'invalid', record: null};
    record.state.players.local._buttons = {};
    return {status: 'ready', record};
  } catch (_) { return {status: 'invalid', record: null}; }
}

export function readSoloSave(storage) {
  try {
    if (!storage) return {status: 'unavailable', record: null, raw: null};
    const raw = storage.getItem(SAVE_KEY), current = decodeSoloRecord(raw);
    if (current.status === 'ready') return {...current, raw, source: 'current'};
    const backupRaw = storage.getItem(BACKUP_KEY), backup = decodeSoloRecord(backupRaw);
    if (backup.status === 'ready') return {status: 'recovered', record: backup.record, raw, backupRaw, source: 'backup', currentStatus: current.status};
    return {...current, raw, backupRaw};
  } catch (_) { return {status: 'unavailable', record: null, raw: null}; }
}

/** expectedRaw protects an active run from silently replacing a save written by
 * another tab. localStorage setItem is atomic; a failed primary write retains the
 * previous usable primary. Backup failure does not invalidate a successful save.
 */
export function writeSoloSave(storage, game, expectedRaw) {
  if (game.mode !== 'solo') return {ok: false, status: 'not-solo'};
  let record, raw;
  try {
    record = createSoloRecord(game); raw = JSON.stringify(record);
    if (raw.length > MAX_LENGTH) return {ok: false, status: 'too-large'};
  } catch (_) { return {ok: false, status: 'invalid-state'}; }
  try {
    if (!storage) return {ok: false, status: 'unavailable'};
    const previous = storage.getItem(SAVE_KEY);
    if (previous !== expectedRaw) return {ok: false, status: 'conflict'};
    const previousGood = decodeSoloRecord(previous).status === 'ready';
    storage.setItem(SAVE_KEY, raw);
    let backup = true;
    if (previousGood) try { storage.setItem(BACKUP_KEY, previous); } catch (_) { backup = false; }
    return {ok: true, status: 'saved', raw, record, backup};
  } catch (error) {
    return {ok: false, status: error?.name === 'QuotaExceededError' || error?.name === 'NS_ERROR_DOM_QUOTA_REACHED' ? 'quota' : 'unavailable'};
  }
}
