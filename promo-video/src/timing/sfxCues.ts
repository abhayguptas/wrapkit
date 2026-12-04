import { FILM_FPS } from './beatMap';

export type SfxType =
  | 'key_thock'
  | 'select_sweep'
  | 'card_snap'
  | 'whoosh_air'
  | 'whip'
  | 'laser_hum'
  | 'ui_tap'
  | 'marimba_chime'
  | 'sub_impact';

export interface SfxCue {
  frame: number;
  type: SfxType;
  gain?: number;
  pitch?: number;
}

const buildTypewriterCues = (
  startFrame: number,
  charCount: number,
  cps = 22,
): SfxCue[] => {
  const cues: SfxCue[] = [];
  const step = FILM_FPS / cps;
  for (let i = 0; i < charCount; i++) {
    cues.push({
      frame: Math.round(startFrame + i * step),
      type: 'key_thock',
      gain: 0.42 + (i % 3) * 0.06,
      pitch: 0.94 + ((i * 29) % 11) * 0.012,
    });
  }
  return cues;
};

export const buildSfxCues = (): SfxCue[] => [
  // Scene 1: typing -> warm swipe -> second line -> highlight expansion bass impact
  ...buildTypewriterCues(10, 36, 23),
  { frame: 146, type: 'select_sweep', gain: 0.88 },
  ...buildTypewriterCues(172, 49, 25),
  { frame: 336, type: 'select_sweep', gain: 0.95, pitch: 0.92 },
  { frame: 358, type: 'sub_impact', gain: 0.95 },

  // Scene 2: 4-tile spring snap + masked type + bezel morph
  { frame: 364, type: 'whoosh_air', gain: 0.72 },
  { frame: 418, type: 'card_snap', gain: 0.95 },
  { frame: 446, type: 'marimba_chime', gain: 0.55, pitch: 1.0 },
  { frame: 472, type: 'whoosh_air', gain: 0.58, pitch: 1.1 },
  { frame: 510, type: 'card_snap', gain: 0.8 },
  { frame: 696, type: 'whip', gain: 0.85 },

  // Scene 3: 3D phone entry + Choose File tap + file drop + MagicByteSniffer + callouts
  { frame: 724, type: 'whoosh_air', gain: 0.82 },
  { frame: 785, type: 'card_snap', gain: 0.76 },
  { frame: 896, type: 'ui_tap', gain: 0.9 },
  { frame: 942, type: 'card_snap', gain: 0.88, pitch: 1.15 }, // contract_scan.pdf drops
  { frame: 970, type: 'marimba_chime', gain: 0.75, pitch: 1.12 }, // MagicByteSniffer verified
  { frame: 1015, type: 'ui_tap', gain: 0.75, pitch: 1.05 },
  { frame: 1126, type: 'ui_tap', gain: 0.95, pitch: 0.9 },
  { frame: 1138, type: 'sub_impact', gain: 0.85 },

  // Scene 4: diagonal wipe + 3D barrel roll into AMOLED
  { frame: 1142, type: 'whip', gain: 0.88 },
  { frame: 1290, type: 'whoosh_air', gain: 0.92 },
  { frame: 1350, type: 'card_snap', gain: 0.82 },
  { frame: 1476, type: 'whip', gain: 0.85 },

  // Scene 5: Onboarding Language -> Numerals -> pasward -> पासवर्ड -> HarfBuzz PDF
  { frame: 1515, type: 'card_snap', gain: 0.85 },
  { frame: 1582, type: 'ui_tap', gain: 0.85 },
  { frame: 1620, type: 'card_snap', gain: 0.86 },
  { frame: 1658, type: 'ui_tap', gain: 0.72, pitch: 1.08 },
  { frame: 1696, type: 'ui_tap', gain: 0.78, pitch: 1.18 },
  ...buildTypewriterCues(1742, 7, 16), // pasward
  { frame: 1796, type: 'select_sweep', gain: 0.88 },
  { frame: 1820, type: 'marimba_chime', gain: 0.9, pitch: 1.0 },
  { frame: 1860, type: 'card_snap', gain: 0.85 },
  { frame: 1956, type: 'whip', gain: 0.92 },

  // Scene 6: Vault laser hum (low clean transformer hum, NO siren!) + telemetry pings + brackets
  { frame: 1986, type: 'whoosh_air', gain: 0.82 },
  { frame: 2040, type: 'laser_hum', gain: 0.95 },
  { frame: 2105, type: 'card_snap', gain: 0.78 },
  { frame: 2150, type: 'card_snap', gain: 0.78, pitch: 1.08 },
  { frame: 2195, type: 'card_snap', gain: 0.78, pitch: 1.16 },
  { frame: 2230, type: 'marimba_chime', gain: 0.95, pitch: 1.12 },
  { frame: 2375, type: 'sub_impact', gain: 0.95 },
  { frame: 2496, type: 'whip', gain: 0.88 },

  // Scene 7: Media3 timeline & compression
  { frame: 2528, type: 'whoosh_air', gain: 0.78 },
  { frame: 2600, type: 'card_snap', gain: 0.84 },
  { frame: 2670, type: 'ui_tap', gain: 0.75 },
  { frame: 2740, type: 'marimba_chime', gain: 0.8 },
  { frame: 2856, type: 'whoosh_air', gain: 0.95 },

  // Scene 8: Full 2x4 Bento Grid cascade
  { frame: 2896, type: 'card_snap', gain: 0.82 },
  { frame: 2985, type: 'card_snap', gain: 0.82, pitch: 1.06 },
  { frame: 3080, type: 'card_snap', gain: 0.82, pitch: 1.12 },
  { frame: 3175, type: 'marimba_chime', gain: 0.85 },
  { frame: 3270, type: 'card_snap', gain: 0.85 },
  { frame: 3396, type: 'whip', gain: 0.9 },

  // Scene 9: Three-word kinetic slams
  { frame: 3420, type: 'sub_impact', gain: 1.0 },
  { frame: 3520, type: 'sub_impact', gain: 1.0, pitch: 1.06 },
  { frame: 3620, type: 'sub_impact', gain: 1.0, pitch: 1.12 },
  { frame: 3705, type: 'whip', gain: 0.88 },

  // Scene 10: Immediate frame-1 terminal typing + verification ping + origami fold
  ...buildTypewriterCues(3722, 24, 24),
  { frame: 3825, type: 'marimba_chime', gain: 1.0, pitch: 1.25 },
  { frame: 4056, type: 'whoosh_air', gain: 0.85 },

  // Scene 11: Hero Finale lockup & gentle resolution
  { frame: 4082, type: 'sub_impact', gain: 0.88 },
  { frame: 4140, type: 'marimba_chime', gain: 0.95, pitch: 1.0 },
  ...buildTypewriterCues(4178, 34, 24),
  { frame: 4275, type: 'card_snap', gain: 0.9 },
];
