/**
 * Studio-Grade Procedural Audio Engine (48 kHz Stereo PCM) — 124 BPM Apple/Linear/Framer Aesthetic.
 * Strictly zero raw square/sawtooth buzz and zero siren frequency sweeps.
 * Uses biquad LPF/BPF filtering, Voss-McCartney pink noise, pure sine/marimba stems,
 * stereo delay reverb tail, and soft lookahead bus compression.
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const OUT_DIR = path.resolve(__dirname, '..', 'public', 'audio');

const SAMPLE_RATE = 48000;
const FPS = 60;
const DURATION_SEC = 75;
const TOTAL_FRAMES = FPS * DURATION_SEC; // 4500
const TOTAL_SAMPLES = SAMPLE_RATE * DURATION_SEC;
const BPM = 124;
const SEC_PER_BEAT = 60 / BPM; // 0.4838709677s

function mulberry32(seed) {
  let a = seed >>> 0;
  return function () {
    a |= 0;
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}
const rand = mulberry32(0x574B5632);

// Voss-McCartney 7-stage Pink Noise state for silky air/foley (never harsh white fuzz)
function createPinkNoise() {
  const b = new Float64Array(7);
  return () => {
    const white = rand() * 2 - 1;
    b[0] = 0.99886 * b[0] + white * 0.0555179;
    b[1] = 0.99332 * b[1] + white * 0.0750759;
    b[2] = 0.96900 * b[2] + white * 0.1538520;
    b[3] = 0.86650 * b[3] + white * 0.3104856;
    b[4] = 0.55000 * b[4] + white * 0.5329522;
    b[5] = -0.7616 * b[5] - white * 0.0168980;
    const pink = b[0] + b[1] + b[2] + b[3] + b[4] + b[5] + b[6] + white * 0.5362;
    b[6] = white * 0.115926;
    return pink * 0.11;
  };
}
const nextPink = createPinkNoise();

// Smooth biquad IIR filter factory (LPF / BPF / HPF)
function applyBiquadBuffer(buf, type, cutoffHz, Q = 0.707) {
  const w0 = (2 * Math.PI * cutoffHz) / SAMPLE_RATE;
  const alpha = Math.sin(w0) / (2 * Q);
  const cosw0 = Math.cos(w0);
  let b0 = 0, b1 = 0, b2 = 0, a0 = 1, a1 = 0, a2 = 0;

  if (type === 'lowpass') {
    b0 = (1 - cosw0) / 2;
    b1 = 1 - cosw0;
    b2 = (1 - cosw0) / 2;
    a0 = 1 + alpha;
    a1 = -2 * cosw0;
    a2 = 1 - alpha;
  } else if (type === 'highpass') {
    b0 = (1 + cosw0) / 2;
    b1 = -(1 + cosw0);
    b2 = (1 + cosw0) / 2;
    a0 = 1 + alpha;
    a1 = -2 * cosw0;
    a2 = 1 - alpha;
  } else {
    // bandpass (constant skirt gain = Q*alpha or normalized)
    b0 = alpha;
    b1 = 0;
    b2 = -alpha;
    a0 = 1 + alpha;
    a1 = -2 * cosw0;
    a2 = 1 - alpha;
  }

  let x1 = 0, x2 = 0, y1 = 0, y2 = 0;
  for (let i = 0; i < buf.length; i++) {
    const x0 = buf[i];
    const y0 = (b0 / a0) * x0 + (b1 / a0) * x1 + (b2 / a0) * x2 - (a1 / a0) * y1 - (a2 / a0) * y2;
    x2 = x1;
    x1 = x0;
    y2 = y1;
    y1 = y0;
    buf[i] = y0;
  }
}

const midiToHz = (m) => 440 * Math.pow(2, (m - 69) / 12);
const triangleWave = (phaseNorm) => 2 * Math.abs(2 * (phaseNorm - Math.floor(phaseNorm + 0.5))) - 1;

const musicL = new Float64Array(TOTAL_SAMPLES);
const musicR = new Float64Array(TOTAL_SAMPLES);
const sfxL = new Float64Array(TOTAL_SAMPLES);
const sfxR = new Float64Array(TOTAL_SAMPLES);

const addMono = (bufL, bufR, idx, sig, pan = 0) => {
  if (idx >= 0 && idx < TOTAL_SAMPLES) {
    bufL[idx] += sig * (1 - pan * 0.5);
    bufR[idx] += sig * (1 + pan * 0.5);
  }
};

// Warm pitch-enveloped sine kick (145Hz -> 46Hz, pure tight transient)
function addKick(startSec, gain = 0.68) {
  const start = Math.round(startSec * SAMPLE_RATE);
  const len = Math.round(0.28 * SAMPLE_RATE);
  let phase = 0;
  for (let i = 0; i < len; i++) {
    const t = i / SAMPLE_RATE;
    const freq = 46 + 99 * Math.exp(-t / 0.014);
    phase += (2 * Math.PI * freq) / SAMPLE_RATE;
    const atk = Math.min(1, t / 0.0025);
    const env = atk * Math.exp(-t * 11.5);
    const sig = Math.sin(phase) * env * gain;
    addMono(musicL, musicR, start + i, sig, 0);
  }
}

// Crisp warm bandpass-filtered noise rimshot/snare
function addWarmRim(startSec, gain = 0.24, pan = 0.08) {
  const len = Math.round(0.08 * SAMPLE_RATE);
  const tmp = new Float64Array(len);
  for (let i = 0; i < len; i++) {
    const t = i / SAMPLE_RATE;
    tmp[i] = (nextPink() * 1.4 + Math.sin(2 * Math.PI * 390 * t) * 0.35) * Math.exp(-t * 62);
  }
  applyBiquadBuffer(tmp, 'bandpass', 1250, 1.3);
  const start = Math.round(startSec * SAMPLE_RATE);
  for (let i = 0; i < len; i++) {
    addMono(musicL, musicR, start + i, tmp[i] * gain * 2.1, pan);
  }
}

// Subtle 16th hi-hat from high-passed pink noise (never harsh white fuzz)
function addVelvetHat(startSec, gain = 0.09, open = false, pan = -0.15) {
  const dur = open ? 0.14 : 0.036;
  const len = Math.round(dur * SAMPLE_RATE);
  const tmp = new Float64Array(len);
  for (let i = 0; i < len; i++) {
    const t = i / SAMPLE_RATE;
    tmp[i] = nextPink() * Math.exp(-t * (open ? 22 : 95));
  }
  applyBiquadBuffer(tmp, 'highpass', 6200, 0.8);
  const start = Math.round(startSec * SAMPLE_RATE);
  for (let i = 0; i < len; i++) {
    addMono(musicL, musicR, start + i, tmp[i] * gain * 2.5, pan);
  }
}

// Warm pure sine + LPF triangle sub bass (80Hz-180Hz filtered, NO square/saw fuzz)
function addWarmSubBass(startSec, midi, durSec = 0.22, gain = 0.36, cutoffHz = 150) {
  const len = Math.round(durSec * SAMPLE_RATE);
  const tmp = new Float64Array(len);
  const f = midiToHz(midi);
  for (let i = 0; i < len; i++) {
    const t = i / SAMPLE_RATE;
    const atk = Math.min(1, t / 0.012);
    const rel = t > durSec - 0.05 ? Math.max(0, (durSec - t) / 0.05) : 1;
    const env = atk * rel * Math.exp(-t / Math.max(0.18, durSec * 0.8));
    const tri = triangleWave(f * t);
    tmp[i] = (Math.sin(2 * Math.PI * f * t) * 0.7 + tri * 0.35) * env;
  }
  applyBiquadBuffer(tmp, 'lowpass', cutoffHz, 0.707);
  const start = Math.round(startSec * SAMPLE_RATE);
  for (let i = 0; i < len; i++) {
    addMono(musicL, musicR, start + i, tmp[i] * gain, 0);
  }
}

// Soft analog-style polyphonic chord stabs & pads with time-varying filter modulation
function addWarmPad(startSec, midis, durSec, gain = 0.16, cutoffHz = 920) {
  const len = Math.round(durSec * SAMPLE_RATE);
  const bufL = new Float64Array(len);
  const bufR = new Float64Array(len);
  midis.forEach((m, idx) => {
    const f = midiToHz(m);
    const pan = -0.35 + (idx / Math.max(1, midis.length - 1)) * 0.7;
    for (let i = 0; i < len; i++) {
      const t = i / SAMPLE_RATE;
      const atk = Math.min(1, t / Math.min(0.45, durSec * 0.3));
      const rel = t > durSec - 0.8 ? Math.max(0, (durSec - t) / 0.8) : 1;
      const env = atk * rel;
      const tone =
        Math.sin(2 * Math.PI * f * t) * 0.62 +
        triangleWave(f * 1.002 * t) * 0.28 +
        Math.sin(2 * Math.PI * f * 2 * t) * 0.1;
      const s = tone * env * (gain / Math.sqrt(midis.length));
      bufL[i] += s * (1 - pan * 0.45);
      bufR[i] += s * (1 + pan * 0.45);
    }
  });
  // Time-varying analog SVF filter modulation across chord lifetime
  let lpL = 0, bpL = 0, lpR = 0, bpR = 0;
  for (let i = 0; i < len; i++) {
    const prog = i / Math.max(1, len);
    const lfo = 0.62 + 0.38 * Math.sin(Math.PI * prog * 1.6);
    const fc = cutoffHz * lfo;
    const w = 2 * Math.sin((Math.PI * Math.min(fc, 2400)) / SAMPLE_RATE);
    const hpL = bufL[i] - lpL - 0.9 * bpL;
    bpL += w * hpL;
    lpL += w * bpL;
    bufL[i] = lpL;
    const hpR = bufR[i] - lpR - 0.9 * bpR;
    bpR += w * hpR;
    lpR += w * bpR;
    bufR[i] = lpR;
  }
  const start = Math.round(startSec * SAMPLE_RATE);
  for (let i = 0; i < len; i++) {
    if (start + i < TOTAL_SAMPLES) {
      musicL[start + i] += bufL[i];
      musicR[start + i] += bufR[i];
    }
  }
}

function addAnalogChordStab(startSec, midis, durSec = 0.32, gain = 0.13) {
  addWarmPad(startSec, midis, durSec, gain, 1180);
}

// Muted warm marimba / glass felt pluck (ZERO 8-bit chirp)
function addFeltPluck(startSec, midi, gain = 0.14, pan = 0.12) {
  const dur = 0.34;
  const len = Math.round(dur * SAMPLE_RATE);
  const tmp = new Float64Array(len);
  const f = midiToHz(midi);
  for (let i = 0; i < len; i++) {
    const t = i / SAMPLE_RATE;
    const env = Math.min(1, t / 0.004) * Math.exp(-t * 9.5);
    tmp[i] =
      (Math.sin(2 * Math.PI * f * t) * 0.82 +
        Math.sin(2 * Math.PI * f * 2 * t) * 0.18 * Math.exp(-t * 26)) *
      env;
  }
  applyBiquadBuffer(tmp, 'lowpass', 2200, 0.707);
  const start = Math.round(startSec * SAMPLE_RATE);
  for (let i = 0; i < len; i++) {
    addMono(musicL, musicR, start + i, tmp[i] * gain, pan);
  }
}

// --- Modern Minimal Minor-Pentatonic Tech Arrangement (124 BPM) ---
const totalBeats = Math.floor(DURATION_SEC / SEC_PER_BEAT); // 155 beats
// D minor pentatonic bass groove (D2, F2, G2, A2, C3)
const bassProg = [38, 38, 41, 43, 38, 45, 43, 41];
const pluckNotes = [62, 65, 67, 69, 72, 69, 67, 65];

for (let b = 0; b < totalBeats; b++) {
  const t = b * SEC_PER_BEAT;
  const fr = t * FPS;

  const isS1_2 = fr < 720;
  const isS3_5 = fr >= 720 && fr < 1980;
  const isS6 = fr >= 1980 && fr < 2520;
  const isS7_8 = fr >= 2520 && fr < 3420;
  const isS9 = fr >= 3420 && fr < 3720;
  const isS10_11 = fr >= 3720 && fr < 4420;

  if (isS1_2) {
    // Deep minimal muted pulse under tension opening
    if (b % 2 === 0) addWarmSubBass(t, bassProg[(b / 2) % bassProg.length], 0.34, 0.28, 120);
    if (b >= 14 && b % 2 === 1) addVelvetHat(t, 0.06, false, 0.2);
  } else if (isS3_5) {
    addKick(t, 0.65);
    addWarmSubBass(t + SEC_PER_BEAT * 0.5, bassProg[b % bassProg.length], 0.22, 0.36, 155);
    if (b % 2 === 1) addWarmRim(t, 0.22, 0.14);
    addVelvetHat(t + SEC_PER_BEAT * 0.25, 0.075, false, -0.18);
    addVelvetHat(t + SEC_PER_BEAT * 0.5, 0.11, b % 4 === 2, 0.18);
    addVelvetHat(t + SEC_PER_BEAT * 0.75, 0.065, false, -0.1);
    if (fr >= 1500 && b % 2 === 0) {
      addFeltPluck(t, pluckNotes[b % pluckNotes.length], 0.14, b % 4 === 0 ? -0.22 : 0.22);
    }
  } else if (isS6) {
    // Deep filtered sub pulse during security redaction scan
    if (b % 2 === 0) addKick(t, 0.45);
    addVelvetHat(t + SEC_PER_BEAT * 0.5, 0.07, false, 0.24);
    if (b % 4 === 0 && fr < 2360) addWarmSubBass(t, 38, SEC_PER_BEAT * 3.6, 0.34, 95);
  } else if (isS7_8) {
    // Tight modern rhythmic bounce for Media3 + 2x4 Bento
    addKick(t, 0.7);
    addWarmRim(t + SEC_PER_BEAT * 0.5, b % 2 === 1 ? 0.26 : 0.14, b % 2 === 0 ? -0.16 : 0.16);
    for (let s = 0; s < 4; s++) {
      addVelvetHat(t + (s * SEC_PER_BEAT) / 4, s === 2 ? 0.11 : 0.065, s === 2 && b % 4 === 1, s % 2 === 0 ? -0.22 : 0.22);
    }
    addWarmSubBass(t, bassProg[(b * 2) % bassProg.length], 0.2, 0.36, 165);
    if (b % 4 === 2) addAnalogChordStab(t + SEC_PER_BEAT * 0.5, [55, 62, 67, 71], 0.28, 0.11);
    addFeltPluck(t + SEC_PER_BEAT * 0.25, pluckNotes[(b * 2) % pluckNotes.length], 0.13, -0.28);
    addFeltPluck(t + SEC_PER_BEAT * 0.75, pluckNotes[(b * 2 + 1) % pluckNotes.length], 0.12, 0.28);
  } else if (isS9) {
    // Tight muted sub bed + ghost hats keeping momentum with zero dead gaps
    if (b % 2 === 0) addWarmSubBass(t, 38, 0.24, 0.26, 95);
    addVelvetHat(t + SEC_PER_BEAT * 0.5, 0.055, false, ((b % 2) - 0.5) * 0.3);
  } else if (isS10_11) {
    if (b % 2 === 0 && fr < 4340) addKick(t, fr >= 4260 ? 0.42 : 0.6);
    if (b % 2 === 1 && fr < 4320) addWarmRim(t, 0.18, 0.12);
    if (fr < 4350) {
      addVelvetHat(t + SEC_PER_BEAT * 0.5, 0.08, false, 0.2);
      addFeltPluck(t, [62, 66, 69, 73, 74, 73, 69, 66][b % 8], 0.13, ((b % 2) - 0.5) * 0.35);
    }
  }
}

// Warm low-pass chords anchoring emotional arcs
addWarmPad(0.0, [50, 57, 62, 65], 11.8, 0.11, 560);
addWarmPad(12.0, [50, 57, 60, 65], 6.5, 0.13, 760);
addWarmPad(19.0, [46, 53, 58, 62], 5.8, 0.13, 720);
addWarmPad(25.0, [50, 57, 62, 69], 7.8, 0.15, 860);
addWarmPad(33.0, [38, 50, 57], 8.6, 0.15, 380);
addWarmPad(42.0, [53, 57, 60, 64], 5.8, 0.14, 820);
addWarmPad(48.0, [55, 59, 62, 66], 8.6, 0.15, 880);
addWarmPad(62.0, [50, 57, 62, 66, 69], 4.8, 0.18, 920);
addWarmPad(66.8, [55, 59, 62, 66, 71], 3.8, 0.19, 980);
addWarmPad(70.5, [50, 57, 62, 66, 73], 4.4, 0.21, 950);

// --- Clean Tactile Foley SFX Synthesizer (zero sirens, zero chiptune fuzz) ---
function synthCue(cue) {
  const start = Math.round((cue.frame / FPS) * SAMPLE_RATE);
  const g = cue.gain ?? 0.8;
  const p = cue.pitch ?? 1.0;

  if (cue.type === 'key_thock') {
    // Warm mechanical felt switch (strictly 320Hz-850Hz band-limited)
    const len = Math.round(0.038 * SAMPLE_RATE);
    const tmp = new Float64Array(len);
    for (let i = 0; i < len; i++) {
      const t = i / SAMPLE_RATE;
      const body = Math.sin(2 * Math.PI * (340 * p * Math.exp(-t * 36) + 120) * t) * Math.exp(-t * 95);
      const felt = nextPink() * Math.exp(-t * 190) * 0.65;
      tmp[i] = body * 0.72 + felt * 0.48;
    }
    applyBiquadBuffer(tmp, 'highpass', 320, 0.707);
    applyBiquadBuffer(tmp, 'lowpass', 850, 0.75);
    for (let i = 0; i < len; i++) addMono(sfxL, sfxR, start + i, tmp[i] * 0.48 * g, 0);
  } else if (cue.type === 'whoosh_air' || cue.type === 'whip' || cue.type === 'select_sweep') {
    // Silky pink-noise bandpass sweep (180Hz -> 900Hz with low Q — never harsh static)
    const dur = cue.type === 'whip' ? 0.22 : cue.type === 'select_sweep' ? 0.26 : 0.4;
    const len = Math.round(dur * SAMPLE_RATE);
    const tmp = new Float64Array(len);
    let lp = 0, bp = 0;
    for (let i = 0; i < len; i++) {
      const prog = i / len;
      const arch = Math.sin(Math.PI * prog);
      const fc = Math.min(900, (180 + arch * 720) * p);
      const f = 2 * Math.sin((Math.PI * fc) / SAMPLE_RATE);
      const q = 0.9;
      const input = nextPink() * arch;
      const hp = input - lp - q * bp;
      bp += f * hp;
      lp += f * bp;
      tmp[i] = bp * 0.75;
    }
    for (let i = 0; i < len; i++) {
      const pan = cue.type === 'whip' ? ((i / len) - 0.5) * 0.7 : 0;
      addMono(sfxL, sfxR, start + i, tmp[i] * 0.65 * g, pan);
    }
  } else if (cue.type === 'card_snap') {
    const len = Math.round(0.08 * SAMPLE_RATE);
    const tmp = new Float64Array(len);
    for (let i = 0; i < len; i++) {
      const t = i / SAMPLE_RATE;
      tmp[i] = Math.sin(2 * Math.PI * (125 * p * Math.exp(-t * 36) + 46) * t) * Math.exp(-t * 48) +
        nextPink() * Math.exp(-t * 160) * 0.35;
    }
    applyBiquadBuffer(tmp, 'lowpass', 720, 0.7);
    for (let i = 0; i < len; i++) addMono(sfxL, sfxR, start + i, tmp[i] * 0.58 * g, 0);
  } else if (cue.type === 'laser_hum') {
    // Clean low-frequency 110Hz harmonic hum (ZERO siren / slide-whistle!)
    const len = Math.round(2.9 * SAMPLE_RATE);
    const tmp = new Float64Array(len);
    for (let i = 0; i < len; i++) {
      const t = i / SAMPLE_RATE;
      const env = Math.min(1, t / 0.18) * Math.min(1, (2.9 - t) / 0.35);
      const hum =
        Math.sin(2 * Math.PI * 110 * t) * 0.55 +
        Math.sin(2 * Math.PI * 55 * t) * 0.35 +
        triangleWave(220 * t) * 0.1;
      const air = nextPink() * 0.06;
      tmp[i] = (hum + air) * env;
    }
    applyBiquadBuffer(tmp, 'lowpass', 340, 0.707);
    for (let i = 0; i < len; i++) addMono(sfxL, sfxR, start + i, tmp[i] * 0.42 * g, 0);
  } else if (cue.type === 'ui_tap') {
    const len = Math.round(0.045 * SAMPLE_RATE);
    const tmp = new Float64Array(len);
    for (let i = 0; i < len; i++) {
      const t = i / SAMPLE_RATE;
      tmp[i] = Math.sin(2 * Math.PI * 640 * p * t) * Math.exp(-t * 125) * 0.7 +
        Math.sin(2 * Math.PI * 320 * p * t) * Math.exp(-t * 95) * 0.4;
    }
    for (let i = 0; i < len; i++) addMono(sfxL, sfxR, start + i, tmp[i] * 0.44 * g, 0);
  } else if (cue.type === 'marimba_chime') {
    // Warm wooden harmonic marimba ping (D5 -> A5, clean warm glow)
    const freqs = [587.33 * p, 880.0 * p];
    freqs.forEach((f, idx) => {
      const off = Math.round(idx * 0.075 * SAMPLE_RATE);
      const len = Math.round(0.55 * SAMPLE_RATE);
      const tmp = new Float64Array(len);
      for (let i = 0; i < len; i++) {
        const t = i / SAMPLE_RATE;
        const env = Math.min(1, t / 0.005) * Math.exp(-t * 6.2);
        tmp[i] = (Math.sin(2 * Math.PI * f * t) * 0.8 + Math.sin(2 * Math.PI * f * 2 * t) * 0.15 * Math.exp(-t * 18)) * env;
      }
      applyBiquadBuffer(tmp, 'lowpass', 2400, 0.707);
      for (let i = 0; i < len; i++) addMono(sfxL, sfxR, start + off + i, tmp[i] * 0.34 * g, idx === 0 ? -0.18 : 0.18);
    });
  } else if (cue.type === 'sub_impact') {
    const len = Math.round(0.72 * SAMPLE_RATE);
    let ph = 0;
    for (let i = 0; i < len; i++) {
      const t = i / SAMPLE_RATE;
      const freq = (36 + 98 * Math.exp(-t / 0.025)) * p;
      ph += (2 * Math.PI * freq) / SAMPLE_RATE;
      const env = Math.min(1, t / 0.003) * Math.exp(-t * 4.6);
      const body = Math.sin(ph) * env;
      addMono(sfxL, sfxR, start + i, body * 0.65 * g, 0);
    }
  }
}

// Parse exact cues from src/timing/sfxCues.ts statically
const tsSource = fs.readFileSync(path.resolve(__dirname, '..', 'src', 'timing', 'sfxCues.ts'), 'utf8');
const cues = [];
for (const line of tsSource.split('\n')) {
  const tw = line.match(/buildTypewriterCues\((\d+),\s*(\d+),\s*(\d+)\)/);
  if (tw) {
    const sf = Number(tw[1]), count = Number(tw[2]), cps = Number(tw[3]);
    const step = FPS / cps;
    for (let i = 0; i < count; i++) {
      cues.push({
        frame: Math.round(sf + i * step),
        type: 'key_thock',
        gain: 0.42 + (i % 3) * 0.06,
        pitch: 0.94 + ((i * 29) % 11) * 0.012,
      });
    }
    continue;
  }
  const obj = line.match(/frame:\s*(\d+),\s*type:\s*'([^']+)'(?:,\s*gain:\s*([\d.]+))?(?:,\s*pitch:\s*([\d.]+))?/);
  if (obj) {
    cues.push({
      frame: Number(obj[1]),
      type: obj[2],
      gain: obj[3] ? Number(obj[3]) : 0.8,
      pitch: obj[4] ? Number(obj[4]) : 1.0,
    });
  }
}
for (const cue of cues) synthCue(cue);

// Subtle Stereo Plate Reverb Tap + Master Fade & Limiter across final 60 frames (4440 -> 4500)
const d1 = Math.round(0.037 * SAMPLE_RATE);
const d2 = Math.round(0.063 * SAMPLE_RATE);
const outL = new Float64Array(TOTAL_SAMPLES);
const outR = new Float64Array(TOTAL_SAMPLES);
const musicOutL = new Float64Array(TOTAL_SAMPLES);
const musicOutR = new Float64Array(TOTAL_SAMPLES);

const fadeStart = Math.round((4440 / FPS) * SAMPLE_RATE);
for (let i = 0; i < TOTAL_SAMPLES; i++) {
  const mWetL = (i >= d1 ? musicR[i - d1] * 0.16 : 0) + (i >= d2 ? musicL[i - d2] * 0.09 : 0);
  const mWetR = (i >= d1 ? musicL[i - d1] * 0.16 : 0) + (i >= d2 ? musicR[i - d2] * 0.09 : 0);
  const sWetL = i >= d1 ? sfxR[i - d1] * 0.14 : 0;
  const sWetR = i >= d1 ? sfxL[i - d1] * 0.14 : 0;

  let mL = musicL[i] + mWetL;
  let mR = musicR[i] + mWetR;
  let totalL = mL + sfxL[i] + sWetL;
  let totalR = mR + sfxR[i] + sWetR;

  if (i >= fadeStart) {
    const k = 1 - (i - fadeStart) / (TOTAL_SAMPLES - fadeStart);
    const tail = k * k;
    mL *= tail;
    mR *= tail;
    totalL *= tail;
    totalR *= tail;
  }

  // Smooth soft-knee master compressor/limiter
  const peak = Math.max(Math.abs(totalL), Math.abs(totalR));
  const comp = peak > 0.72 ? (0.72 + Math.tanh((peak - 0.72) * 1.6) * 0.24) / peak : 1.0;
  outL[i] = totalL * comp;
  outR[i] = totalR * comp;
  musicOutL[i] = mL;
  musicOutR[i] = mR;
}

function writeWav(filePath, leftBuf, rightBuf) {
  const numChannels = 2, bitsPerSample = 16;
  const byteRate = (SAMPLE_RATE * numChannels * bitsPerSample) / 8;
  const blockAlign = (numChannels * bitsPerSample) / 8;
  const dataSize = leftBuf.length * blockAlign;
  const buffer = Buffer.alloc(44 + dataSize);
  buffer.write('RIFF', 0);
  buffer.writeUInt32LE(36 + dataSize, 4);
  buffer.write('WAVE', 8);
  buffer.write('fmt ', 12);
  buffer.writeUInt32LE(16, 16);
  buffer.writeUInt16LE(1, 20);
  buffer.writeUInt16LE(numChannels, 22);
  buffer.writeUInt32LE(SAMPLE_RATE, 24);
  buffer.writeUInt32LE(byteRate, 28);
  buffer.writeUInt16LE(blockAlign, 32);
  buffer.writeUInt16LE(bitsPerSample, 34);
  buffer.write('data', 36);
  buffer.writeUInt32LE(dataSize, 40);
  let off = 44;
  for (let i = 0; i < leftBuf.length; i++) {
    buffer.writeInt16LE(Math.max(-32767, Math.min(32767, Math.round(Math.tanh(leftBuf[i]) * 32767))), off);
    buffer.writeInt16LE(Math.max(-32767, Math.min(32767, Math.round(Math.tanh(rightBuf[i]) * 32767))), off + 2);
    off += 4;
  }
  fs.mkdirSync(path.dirname(filePath), { recursive: true });
  fs.writeFileSync(filePath, buffer);
}

writeWav(path.join(OUT_DIR, 'music_124bpm.wav'), musicOutL, musicOutR);
writeWav(path.join(OUT_DIR, 'sfx_stems.wav'), sfxL, sfxR);
writeWav(path.join(OUT_DIR, 'wrapkit_master_mix.wav'), outL, outR);
console.log(`Generated studio-grade 124 BPM stems + ${cues.length} SFX cues -> ${OUT_DIR}`);
