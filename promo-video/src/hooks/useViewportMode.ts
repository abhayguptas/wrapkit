import { useVideoConfig } from 'remotion';

export type ViewportMode = '16:9' | '9:16';

export interface ViewportRig {
  readonly mode: ViewportMode;
  readonly isVertical: boolean;
  readonly width: number;
  readonly height: number;
  readonly scale: number;
  readonly safeTop: number;
  readonly safeBottom: number;
  readonly safeX: number;
}

/**
 * Shared responsive layout rig switching cleanly between 1920x1080 (16:9)
 * and 1080x1920 (9:16 Reels/Shorts safe-zone framing).
 */
export const useViewportMode = (): ViewportRig => {
  const { width, height } = useVideoConfig();
  const isVertical = height > width;
  return {
    mode: isVertical ? '9:16' : '16:9',
    isVertical,
    width,
    height,
    scale: isVertical ? width / 1080 : width / 1920,
    safeTop: isVertical ? 140 : 64,
    safeBottom: isVertical ? 180 : 64,
    safeX: isVertical ? 64 : 96,
  };
};
