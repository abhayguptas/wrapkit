export const FILM_FPS = 60;
export const FILM_DURATION_SECONDS = 75;
export const FILM_TOTAL_FRAMES = FILM_FPS * FILM_DURATION_SECONDS; // 4500 frames

export const BPM = 124;
export const FRAMES_PER_BEAT = (FILM_FPS * 60) / BPM; // 29.032258 frames/beat
export const FRAMES_PER_BAR = FRAMES_PER_BEAT * 4; // 116.129 frames/bar
export const FRAMES_PER_EIGHTH = FRAMES_PER_BEAT / 2; // 14.516 frames/8th

export const beatToFrame = (beatIndex: number): number =>
  Math.round(beatIndex * FRAMES_PER_BEAT);

export const barToFrame = (barIndex: number): number =>
  Math.round(barIndex * FRAMES_PER_BAR);

/**
 * Computes normalized 0..1 percussive envelope anchored to 124 BPM beats or subdivisions.
 */
export const beatEnvelope = (
  frame: number,
  subdivision = 1,
  decayRate = 5.2,
): number => {
  const step = FRAMES_PER_BEAT / subdivision;
  const phase = ((frame % step) + step) % step;
  const norm = phase / step;
  return Math.exp(-norm * decayRate);
};

export interface SceneWindow {
  readonly id: string;
  readonly start: number;
  readonly end: number;
  readonly matchOutStart: number;
}

export const SCENES = {
  s1Chaos: { id: 's1-chaos', start: 0, end: 360, matchOutStart: 336 },
  s2Brand: { id: 's2-brand', start: 360, end: 720, matchOutStart: 696 },
  s3Home: { id: 's3-home', start: 720, end: 1140, matchOutStart: 1116 },
  s4Polarity: { id: 's4-polarity', start: 1140, end: 1500, matchOutStart: 1476 },
  s5Bilingual: { id: 's5-bilingual', start: 1500, end: 1980, matchOutStart: 1956 },
  s6Vault: { id: 's6-vault', start: 1980, end: 2520, matchOutStart: 2496 },
  s7Media3: { id: 's7-media3', start: 2520, end: 2880, matchOutStart: 2856 },
  s8Bento: { id: 's8-bento', start: 2880, end: 3420, matchOutStart: 3396 },
  s9Rhythm: { id: 's9-rhythm', start: 3420, end: 3720, matchOutStart: 3705 },
  s10Trust: { id: 's10-trust', start: 3720, end: 4080, matchOutStart: 4056 },
  s11Finale: { id: 's11-finale', start: 4080, end: 4500, matchOutStart: 4455 },
} as const satisfies Record<string, SceneWindow>;
