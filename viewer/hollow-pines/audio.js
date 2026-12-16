/* Hollow Pines — gentle day woods, gradual psychological night atmosphere.
   No stingers, surprise branch cracks, screams, or proximity-triggered jump cues.
   Audio is synthesized locally and starts only through unlock() after a gesture. */
import * as Simulation from './shared.js';

const clamp = (n, a = 0, b = 1) => Math.max(a, Math.min(b, Number(n) || 0));
const MASTER_LEVEL = 0.36;
const DEFAULT_ENVIRONMENT = Object.freeze({hour: 15, day: 1, phase: 'day', daylight: 1, twilight: 0, night: 0, rain: 0, wind: 0.25, threat: 0});

export class ForestAudio {
  constructor() {
    this.ctx = null;
    this.ready = false;
    this.disposing = false;
    this.enabled = true;
    try { this.enabled = globalThis.localStorage?.getItem('hollow-pines-sound') !== 'off'; } catch (_) {}
    this.master = this.ambient = this.effects = null;
    this.paused = false;
    this.buffers = new Map();
    this.persistentNodes = new Set();
    this.loopSources = new Set();
    this.voices = new Set();
    this.beds = {};
    this.lastPos = null;
    this.lastFoot = 0;
    this.footSide = 1;
    this.elapsed = 0;
    this.nextBird = 5;
    this.nextRustle = 18;
    this.lastAmbientTick = -Infinity;
    this.sceneSeed = null;
    this.randomState = 73013;
    this.environment = {...DEFAULT_ENVIRONMENT};
    this.indoor = false;
  }

  async unlock() {
    if (this.disposing) return false;
    try {
      if (!this.ctx || this.ctx.state === 'closed') this.init();
      if (this.ctx?.state === 'suspended') await this.ctx.resume();
      if (this.master && this.ready) this.target(this.master.gain, this.enabled ? MASTER_LEVEL : 0, 0.4);
    } catch (_) {
      // A blocked/unavailable audio device must never interrupt the game loop.
      if (this.ctx && !this.ready) await this.dispose();
    }
    return Boolean(this.ready && this.ctx?.state === 'running');
  }

  remember(node) { this.persistentNodes.add(node); return node; }

  target(param, value, seconds = 1) {
    if (!param || !this.ctx) return;
    param.setTargetAtTime(value, this.ctx.currentTime, seconds);
  }

  random() {
    this.randomState = (Math.imul(this.randomState, 1664525) + 1013904223) >>> 0;
    return this.randomState / 4294967296;
  }

  init() {
    const Audio = globalThis.AudioContext || globalThis.webkitAudioContext;
    if (!Audio) return;
    this.ready = false;
    this.ctx = new Audio();
    this.buffers.clear();
    this.persistentNodes.clear();
    this.loopSources.clear();
    this.voices.clear();
    const c = this.ctx;
    this.master = this.remember(c.createGain());
    // Always begin at silence. unlock() provides the same gentle ramp on every device.
    this.master.gain.value = 0;
    const compressor = this.remember(c.createDynamicsCompressor());
    compressor.threshold.value = -20;
    compressor.knee.value = 18;
    compressor.ratio.value = 5;
    compressor.attack.value = 0.025;
    compressor.release.value = 0.55;
    this.master.connect(compressor).connect(c.destination);
    this.ambient = this.remember(c.createGain());
    this.ambient.gain.value = this.paused ? 0.25 : 0.68;
    this.ambient.connect(this.master);
    this.effects = this.remember(c.createGain());
    this.effects.gain.value = 0.72;
    this.effects.connect(this.master);

    this.beds = {
      wind: this.makeBed('brown', 8, 'lowpass', 430, 0.4, 0),
      leaves: this.makeBed('pink', 6, 'bandpass', 1150, 0.45, -0.55),
      rain: this.makeBed('white', 6, 'bandpass', 3000, 0.55, 0.1),
      insects: this.makeBed('white', 4, 'bandpass', 2550, 1.6, 0.55),
      shelter: this.makeBed('pink', 6, 'lowpass', 900, 0.6, 0)
    };

    // Continuous air movement, not an intermittent sound event. The phase change
    // adjusts its level over seconds; there is no nightfall sting or heartbeat.
    this.threatGain = this.remember(c.createGain());
    this.threatGain.gain.value = 0;
    const distantFilter = this.remember(c.createBiquadFilter());
    distantFilter.type = 'lowpass'; distantFilter.frequency.value = 170; distantFilter.Q.value = 0.3;
    this.threatGain.connect(distantFilter).connect(this.ambient);
    for (const [hz, volume, pan] of [[65.4, 0.5, -0.45], [98.1, 0.24, 0.45], [130.82, 0.08, 0]]) {
      const oscillator = this.remember(c.createOscillator());
      oscillator.type = 'sine'; oscillator.frequency.value = hz;
      const level = this.remember(c.createGain()); level.gain.value = volume;
      oscillator.connect(level);
      if (c.createStereoPanner) {
        const panner = this.remember(c.createStereoPanner()); panner.pan.value = pan;
        level.connect(panner).connect(this.threatGain);
      } else level.connect(this.threatGain);
      this.loopSources.add(oscillator); oscillator.start();
    }

    // The actual world generator is audible only when running and within range.
    this.engineGain = this.remember(c.createGain()); this.engineGain.gain.value = 0;
    const engine = this.remember(c.createOscillator()); engine.type = 'triangle'; engine.frequency.value = 57;
    const engineFilter = this.remember(c.createBiquadFilter()); engineFilter.type = 'lowpass'; engineFilter.frequency.value = 180;
    this.enginePan = c.createStereoPanner ? this.remember(c.createStereoPanner()) : null;
    engine.connect(engineFilter).connect(this.engineGain);
    if (this.enginePan) this.engineGain.connect(this.enginePan).connect(this.ambient);
    else this.engineGain.connect(this.ambient);
    const engineLfo = this.remember(c.createOscillator()); engineLfo.frequency.value = 6.7;
    const engineMod = this.remember(c.createGain()); engineMod.gain.value = 0.55;
    engineLfo.connect(engineMod).connect(engine.frequency);
    this.loopSources.add(engine); this.loopSources.add(engineLfo);
    engine.start(); engineLfo.start();
    this.lastAmbientTick = -Infinity;
    this.ready = true;
  }

  makeBed(noise, seconds, type, frequency, q, pan) {
    const c = this.ctx, source = this.remember(this.noiseSource(noise, seconds, true));
    const filter = this.remember(c.createBiquadFilter()); filter.type = type;
    filter.frequency.value = frequency; filter.Q.value = q;
    const gain = this.remember(c.createGain()); gain.gain.value = 0;
    const panner = c.createStereoPanner ? this.remember(c.createStereoPanner()) : null;
    source.connect(filter).connect(gain);
    if (panner) { panner.pan.value = pan; gain.connect(panner).connect(this.ambient); }
    else gain.connect(this.ambient);
    this.loopSources.add(source); source.start();
    return {source, filter, gain, panner};
  }

  setEnabled(enabled) {
    this.enabled = Boolean(enabled);
    try { globalThis.localStorage?.setItem('hollow-pines-sound', this.enabled ? 'on' : 'off'); } catch (_) {}
    this.lastPos = null;
    if (this.ctx && this.master) this.target(this.master.gain, this.enabled ? MASTER_LEVEL : 0, 0.2);
    if (!this.enabled) this.fadeVoices(0.18);
    else this.unlock();
    return this.enabled;
  }

  setPaused(paused) {
    this.paused = Boolean(paused);
    this.lastPos = null;
    if (this.ctx && this.ambient) this.target(this.ambient.gain, this.paused ? 0.25 : 0.68, 0.6);
    if (this.paused) {
      this.fadeVoices(0.25);
      this.target(this.threatGain?.gain, 0, 2.5);
    }
  }

  buffer(type, seconds) {
    const key = `${type}:${seconds}`;
    if (this.buffers.has(key)) return this.buffers.get(key);
    const n = Math.floor(this.ctx.sampleRate * seconds), buffer = this.ctx.createBuffer(1, n, this.ctx.sampleRate);
    const samples = buffer.getChannelData(0);
    let brown = 0, p0 = 0, p1 = 0, p2 = 0;
    for (let i = 0; i < n; i++) {
      const white = Math.random() * 2 - 1;
      brown = (brown + 0.018 * white) / 1.018;
      p0 = 0.99765 * p0 + white * 0.099046;
      p1 = 0.963 * p1 + white * 0.2965164;
      p2 = 0.57 * p2 + white * 1.0526913;
      samples[i] = type === 'brown' ? brown * 3.1 : type === 'pink' ? (p0 + p1 + p2 + white * 0.1848) * 0.15 : white;
    }
    // Both endpoints reach zero smoothly, so looping cannot make a tiny click.
    const edge = Math.min(1024, Math.floor(n * 0.015));
    for (let i = 0; i < edge; i++) {
      const weight = 0.5 - 0.5 * Math.cos(Math.PI * i / edge);
      samples[i] *= weight; samples[n - 1 - i] *= weight;
    }
    this.buffers.set(key, buffer);
    return buffer;
  }

  noiseSource(type, seconds, loop = false) {
    const source = this.ctx.createBufferSource();
    source.buffer = this.buffer(type, seconds); source.loop = loop;
    return source;
  }

  panChain(gain, pan = 0, bus = 'effects') {
    const destination = bus === 'ambient' ? this.ambient : this.effects;
    if (this.ctx.createStereoPanner) {
      const panner = this.ctx.createStereoPanner(); panner.pan.value = clamp(pan, -0.8, 0.8);
      gain.connect(panner).connect(destination); return panner;
    }
    gain.connect(destination); return null;
  }

  canPlay() {
    return Boolean(this.ctx && this.ready && this.enabled && !this.disposing && this.ctx.state !== 'closed' && this.voices.size < 28);
  }

  envelope(gain, t, peak, duration, attack, soft) {
    const a = Math.max(0.012, Math.min(duration * 0.45, attack));
    if (soft) {
      gain.gain.setValueAtTime(0, t);
      gain.gain.linearRampToValueAtTime(peak, t + a);
      gain.gain.linearRampToValueAtTime(0, t + duration);
    } else {
      gain.gain.setValueAtTime(0.00001, t);
      gain.gain.exponentialRampToValueAtTime(Math.max(0.00002, peak), t + a);
      gain.gain.exponentialRampToValueAtTime(0.00001, t + duration);
    }
  }

  trackVoice(source, gain, nodes, kind) {
    const voice = {source, gain, nodes: [source, ...nodes].filter(Boolean), kind};
    this.voices.add(voice);
    source.onended = () => {
      for (const node of voice.nodes) { try { node.disconnect(); } catch (_) {} }
      this.voices.delete(voice);
      source.onended = null;
    };
  }

  noise({duration = 0.15, frequency = 1100, gain = 0.07, pan = 0, type = 'bandpass', delay = 0, q = 0.8, attack = 0.025, bus = 'effects', soft = false, kind = 'effect'} = {}) {
    if (!this.canPlay()) return;
    duration = clamp(duration, 0.035, 5.5);
    const c = this.ctx, t = c.currentTime + Math.max(0, delay), seconds = duration > 0.8 ? 6 : 1;
    const source = this.noiseSource(bus === 'ambient' ? 'pink' : 'white', seconds);
    const filter = c.createBiquadFilter(); filter.type = type;
    filter.frequency.value = clamp(frequency, 80, 6500); filter.Q.value = q;
    const level = c.createGain();
    this.envelope(level, t, clamp(gain, 0, bus === 'ambient' ? 0.035 : 0.34), duration, attack, soft);
    source.connect(filter).connect(level);
    const panner = this.panChain(level, pan, bus);
    this.trackVoice(source, level, [filter, level, panner], kind);
    source.start(t, this.random() * Math.max(0, seconds - duration - 0.1));
    source.stop(t + duration + 0.04);
  }

  tone(hz, gain = 0.05, duration = 0.2, pan = 0, endHz = hz, type = 'sine', delay = 0, options = {}) {
    if (!this.canPlay()) return;
    const c = this.ctx, t = c.currentTime + Math.max(0, delay), bus = options.bus || 'effects';
    duration = clamp(duration, 0.045, 4);
    const oscillator = c.createOscillator(), level = c.createGain(); oscillator.type = type;
    oscillator.frequency.setValueAtTime(clamp(hz, 30, 4500), t);
    oscillator.frequency.exponentialRampToValueAtTime(clamp(endHz, 30, 4500), t + duration);
    this.envelope(level, t, clamp(gain, 0, bus === 'ambient' ? 0.018 : 0.14), duration, options.attack || 0.025, Boolean(options.soft));
    oscillator.connect(level); const panner = this.panChain(level, pan, bus);
    this.trackVoice(oscillator, level, [level, panner], options.kind || 'effect');
    oscillator.start(t); oscillator.stop(t + duration + 0.04);
  }

  effect(type, x = null, y = null, player = null) {
    if (!this.canPlay() || this.paused) return;
    type = String(type || '');
    // Even if a future gameplay event uses these names, it must not add a scare cue.
    if (/howl|alert|growl|scream|stinger|jumpscare|ambush/.test(type)) return;
    const distance = player && x != null && y != null ? Math.hypot(x - player.x, y - player.y) : 0;
    const vol = clamp(1 - distance / 850, 0, 1);
    if (vol <= 0.015) return;
    const pan = player && x != null ? clamp((x - player.x) / 400, -0.75, 0.75) : 0;
    if (/shot|gun|shoot/.test(type)) {
      this.noise({duration: 0.21, frequency: 1700, type: 'lowpass', gain: 0.3 * vol, pan, attack: 0.02});
      this.tone(98, 0.09 * vol, 0.18, pan, 45, 'triangle');
      this.noise({duration: 0.31, frequency: 650, type: 'lowpass', gain: 0.028 * vol, pan: -pan, delay: 0.15, attack: 0.07});
    } else if (/axe|melee|swing/.test(type)) {
      this.noise({duration: 0.22, frequency: 750, gain: 0.085 * vol, pan, q: 0.5, attack: 0.045});
    } else if (/hurt|damage|bite|hit/.test(type)) {
      this.noise({duration: 0.18, frequency: 330, type: 'lowpass', gain: 0.075 * vol, pan, attack: 0.045});
      this.tone(80, 0.028 * vol, 0.2, pan, 48, 'sine', 0, {attack: 0.045});
    } else if (/pickup|loot|fuel|fuse|med|heal|revive/.test(type)) {
      this.tone(587, 0.018 * vol, 0.2, pan, 660, 'sine', 0, {attack: 0.045});
      this.tone(784, 0.012 * vol, 0.26, pan, 784, 'sine', 0.13, {attack: 0.065});
    } else if (/reload/.test(type)) {
      this.noise({duration: 0.065, frequency: 1450, gain: 0.055 * vol, pan});
      this.noise({duration: 0.09, frequency: 950, gain: 0.05 * vol, pan, delay: 0.27});
    } else if (/flash|switch|light/.test(type)) {
      this.noise({duration: 0.045, frequency: 1200, gain: 0.022 * vol, pan});
    } else if (/flare/.test(type)) {
      this.noise({duration: 0.65, frequency: 1700, gain: 0.07 * vol, pan, attack: 0.12});
    } else if (/extract|win|escape/.test(type)) {
      [220, 277.18, 329.63].forEach((hz, i) => this.tone(hz, 0.022, 1.7, 0, hz, 'sine', i * 0.3, {attack: 0.4, soft: true}));
    } else if (/radio|generator|repair/.test(type)) {
      this.noise({duration: 0.7, frequency: 1350, gain: 0.035 * vol, pan, q: 0.65, attack: 0.2, soft: true});
      this.tone(440, 0.016 * vol, 0.26, pan, 440, 'sine', 0.24, {attack: 0.06});
    } else if (/empty|dry/.test(type)) {
      this.noise({duration: 0.05, frequency: 1600, gain: 0.035 * vol, pan});
    }
  }

  birdPhrase(environment) {
    const pan = this.random() * 1.5 - 0.75;
    const pitch = 1550 + this.random() * 950;
    const volume = (0.008 + this.random() * 0.004) * environment.daylight * (1 - environment.rain * 0.75) * (this.indoor ? 0.38 : 1);
    const notes = 2 + Math.floor(this.random() * 2);
    for (let i = 0; i < notes; i++) {
      const start = pitch * (0.91 + this.random() * 0.17);
      this.tone(start, volume, 0.19 + this.random() * 0.13, pan, start * (0.73 + this.random() * 0.14), 'sine', i * 0.29, {attack: 0.04, soft: true, bus: 'ambient', kind: 'bird'});
    }
  }

  readEnvironment(state) {
    const source = typeof Simulation.environmentAt === 'function' ? Simulation.environmentAt(state) : DEFAULT_ENVIRONMENT;
    const result = {...DEFAULT_ENVIRONMENT, ...source};
    for (const key of ['daylight', 'twilight', 'night', 'rain', 'wind', 'threat']) result[key] = clamp(result[key]);
    return result;
  }

  update(state, player, dt, world = null) {
    if (!player) return;
    if (!this.ctx || !this.enabled || !this.ready || this.disposing) {
      this.lastPos = {x: player.x, y: player.y};
      return;
    }
    dt = clamp(dt, 0, 0.2);
    this.elapsed += dt;
    if (this.sceneSeed !== state.seed) {
      this.sceneSeed = state.seed;
      this.randomState = ((Number(state.seed) || 73013) ^ 0x70AF31) >>> 0;
      this.nextBird = this.elapsed + 4 + this.random() * 3;
      this.nextRustle = this.elapsed + 18 + this.random() * 14;
    }
    const buildings = Array.isArray(world?.buildings) ? world.buildings : [];
    this.indoor = buildings.some(b => player.x > b.x && player.x < b.x + b.w && player.y > b.y && player.y < b.y + b.h);
    if (this.lastPos && player.alive !== false && !this.paused) {
      const moved = Math.hypot(player.x - this.lastPos.x, player.y - this.lastPos.y);
      // Network corrections / teleports do not generate a footfall or a burst of catch-up sounds.
      if (moved > 0.35 && moved < 48 && this.elapsed - this.lastFoot > (moved / Math.max(dt, 0.01) > 135 ? 0.28 : 0.43)) {
        this.lastFoot = this.elapsed; this.footSide *= -1;
        this.noise({duration: this.indoor ? 0.085 : 0.14, frequency: this.indoor ? 300 : 620, type: 'lowpass', gain: this.indoor ? 0.05 : 0.038, pan: this.footSide * 0.09, attack: 0.025});
        this.tone(this.indoor ? 115 : 78, 0.014, 0.095, this.footSide * 0.07, 48, 'triangle');
      }
    }
    this.lastPos = {x: player.x, y: player.y};
    const now = this.ctx.currentTime;
    if (now - this.lastAmbientTick < 0.1) return;
    this.lastAmbientTick = now;
    const env = this.environment = this.readEnvironment(state);
    const shelter = this.indoor ? 0.48 : 1;
    const movement = 0.92 + Math.sin(this.elapsed * 0.13) * 0.08;
    this.target(this.beds.wind?.gain.gain, (0.055 + env.wind * 0.1) * shelter * movement, 2.8);
    this.target(this.beds.wind?.filter.frequency, 280 + env.daylight * 210 + env.wind * 150, 4);
    this.target(this.beds.leaves?.gain.gain, (0.005 + env.wind * 0.017) * shelter, 3.2);
    this.target(this.beds.rain?.gain.gain, env.rain * 0.042 * (this.indoor ? 0.6 : 1), 3.5);
    this.target(this.beds.insects?.gain.gain, env.night * (0.0035 + (1 - env.rain) * 0.0035) * shelter, 5);
    this.target(this.beds.shelter?.gain.gain, this.indoor ? 0.006 : 0, 3);
    this.target(this.beds.leaves?.panner?.pan, -0.55 + Math.sin(this.elapsed * 0.07) * 0.15, 2);
    this.target(this.beds.insects?.panner?.pan, 0.5 + Math.sin(this.elapsed * 0.05 + 0.8) * 0.12, 2.5);
    let nearest = 1000;
    for (const enemy of state.enemies || []) if (enemy.alive !== false && enemy.hp > 0) nearest = Math.min(nearest, Math.hypot(enemy.x - player.x, enemy.y - player.y));
    const proximity = clamp(1 - nearest / 420);
    const tension = env.night * (0.002 + env.threat * 0.012 + proximity * 0.003) * (this.indoor ? 0.6 : 1);
    this.target(this.threatGain?.gain, this.paused ? 0 : tension, 4.5);
    const props = Array.isArray(world?.props) ? world.props : [];
    const generator = props.find(p => p.type === 'generator') || (Array.isArray(world?.pois) ? world.pois.find(p => p.type === 'generator') : world?.pois?.generator);
    const distance = generator ? Math.hypot(player.x - generator.x, player.y - generator.y) : 1000;
    this.target(this.engineGain?.gain, state.progress?.generator ? clamp(1 - distance / 400) * 0.035 : 0, 1.8);
    this.target(this.enginePan?.pan, generator ? clamp((generator.x - player.x) / 300, -0.7, 0.7) : 0, 1.5);
    if (!this.paused && this.elapsed >= this.nextBird) {
      this.nextBird = this.elapsed + 7 + this.random() * 13 + env.rain * 12;
      if (env.daylight > 0.3 && env.rain < 0.85) this.birdPhrase(env);
    }
    if (!this.paused && this.elapsed >= this.nextRustle) {
      this.nextRustle = this.elapsed + 20 + this.random() * 20;
      if (env.night > 0.3 || env.twilight > 0.35) {
        // A distant leaf swell takes a full second to emerge and several to recede.
        this.noise({duration: 3.5 + this.random() * 1.4, frequency: 520 + this.random() * 220, gain: (0.008 + env.wind * 0.008) * shelter, pan: this.random() * 1.4 - 0.7, q: 0.45, attack: 1.25, bus: 'ambient', soft: true, kind: 'rustle'});
      }
    }
  }

  fadeVoices(seconds = 0.2) {
    if (!this.ctx) return;
    const now = this.ctx.currentTime;
    for (const voice of this.voices) {
      try {
        if (voice.gain.gain.cancelAndHoldAtTime) voice.gain.gain.cancelAndHoldAtTime(now);
        else voice.gain.gain.cancelScheduledValues(now);
        voice.gain.gain.setTargetAtTime(0, now, Math.max(0.025, seconds / 4));
        voice.source.stop(now + seconds);
      } catch (_) {}
    }
  }

  reset() {
    this.fadeVoices(0.22);
    this.lastPos = null; this.lastFoot = 0; this.footSide = 1; this.elapsed = 0;
    this.nextBird = 5; this.nextRustle = 18; this.sceneSeed = null;
    this.lastAmbientTick = -Infinity;
    this.environment = {...DEFAULT_ENVIRONMENT};
    this.target(this.threatGain?.gain, 0, 2.5);
    this.target(this.engineGain?.gain, 0, 1.5);
  }

  async dispose() {
    if (this.disposing) return;
    this.disposing = true; this.ready = false;
    const context = this.ctx;
    if (context && this.master && context.state !== 'closed') {
      this.target(this.master.gain, 0, 0.045);
      this.fadeVoices(0.18);
      if (context.state === 'running') await new Promise(resolve => setTimeout(resolve, 220));
    }
    for (const source of this.loopSources) { try { source.stop(); } catch (_) {} }
    for (const voice of this.voices) {
      try { voice.source.stop(); } catch (_) {}
      for (const node of voice.nodes) { try { node.disconnect(); } catch (_) {} }
      voice.source.onended = null;
    }
    for (const node of this.persistentNodes) { try { node.disconnect(); } catch (_) {} }
    this.voices.clear(); this.loopSources.clear(); this.persistentNodes.clear(); this.buffers.clear();
    if (context && context.state !== 'closed') { try { await context.close(); } catch (_) {} }
    this.ctx = this.master = this.ambient = this.effects = null;
    this.threatGain = this.engineGain = this.enginePan = null;
    this.beds = {}; this.lastPos = null; this.disposing = false;
  }
}
