import { Easing, interpolate } from 'remotion';

/**
 * Exact WrapKit `:core:designsystem` tokens matched with promo film palette.
 */
export const TOKENS = {
  paper: '#F7F5EE',
  paperCompose: '#F5F2EB',
  paperSecondary: '#ECE7DC',
  surface: '#FFFDF9',
  surfaceMuted: '#E7E1D4',
  ink: '#111111',
  inkCompose: '#14161A',
  inkMuted: '#625E55',
  obsidian: '#121214',
  obsidianSurface: '#1C2027',
  obsidianStroke: '#383F4C',
  amoled: '#000000',
  yellow: '#FFD60A',
  yellowCompose: '#FFD84D',
  cobalt: '#4D6FFF',
  coral: '#FF6B5E',
  mint: '#5CE1A3',
  emerald: '#215A44',
  emeraldBright: '#2BD48D',
  danger: '#D93829',
  cyan: '#46D4E6',
  lavender: '#B8A7FF',
  pink: '#FF8FC7',
  magenta: '#E35BFF',
  orange: '#FF9F43',
  fontSans: "'Plus Jakarta Sans', 'Noto Sans Devanagari', -apple-system, sans-serif",
  fontHindi: "'Noto Sans Devanagari', 'Plus Jakarta Sans', sans-serif",
  fontMono: "'JetBrains Mono', 'Menlo', monospace",
} as const;

export const CATEGORIES_12 = [
  { id: 'images', title: 'Images', count: 22, hex: '#4D6FFF', desc: 'Compress, resize, convert & scrub EXIF' },
  { id: 'pdf', title: 'PDF', count: 16, hex: '#FF6B5E', desc: 'Merge, split, sign & redact locally' },
  { id: 'data', title: 'Data', count: 22, hex: '#A6E22E', desc: 'CSV Studio, JSON diffs & regression' },
  { id: 'developer', title: 'Developer', count: 51, hex: '#B8A7FF', desc: 'JSON, JWT, RE2/J regex & hashes' },
  { id: 'text', title: 'Text', count: 12, hex: '#FFD84D', desc: 'Grapheme stats, slugify & cleaner' },
  { id: 'design', title: 'Design', count: 8, hex: '#FF8FC7', desc: 'OKLCH, WCAG 2.1 AAA & safe SVG' },
  { id: 'files', title: 'Files', count: 10, hex: '#5CE1A3', desc: 'Hex dump, checksums & safe ZIP' },
  { id: 'utilities', title: 'Utilities', count: 10, hex: '#FF9F43', desc: 'Offline QR, converters & timezones' },
  { id: 'business', title: 'Business', count: 10, hex: '#D4A373', desc: 'BigDecimal EMI, GST & ₹ PDF invoices' },
  { id: 'social', title: 'Social', count: 6, hex: '#FF5C93', desc: 'Grid split, safe-zones & UTM cleaner' },
  { id: 'security', title: 'Security', count: 12, hex: '#46D4E6', desc: 'AES-256-GCM Vault, TOTP & Shamir' },
  { id: 'media', title: 'Media', count: 11, hex: '#E35BFF', desc: 'Media3 video trim, crop, GIF & DSP' },
] as const;

/**
 * Strictly non-linear easing curves per motion-design guardrails.
 */
export const EXPO_OUT = Easing.bezier(0.16, 1, 0.3, 1);
export const EXPO_IN_OUT = Easing.bezier(0.83, 0, 0.17, 1);
export const SNAP_SPRING = {
  mass: 0.75,
  stiffness: 280,
  damping: 18,
} as const;
export const TIGHT_SPRING = {
  mass: 0.6,
  stiffness: 320,
  damping: 24,
} as const;

export const clamp01 = (v: number): number => Math.min(1, Math.max(0, v));

export const expoProgress = (
  frame: number,
  startFrame: number,
  durationFrames: number,
): number =>
  interpolate(frame, [startFrame, startFrame + durationFrames], [0, 1], {
    easing: EXPO_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
