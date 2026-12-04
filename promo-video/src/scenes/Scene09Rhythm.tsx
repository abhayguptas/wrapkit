import React from 'react';
import { interpolate, spring, useCurrentFrame } from 'remotion';
import { EXPO_IN_OUT, EXPO_OUT, SNAP_SPRING, TOKENS } from '../design/tokens';
import { PaperGrain } from '../components/PaperGrain';
import { useViewportMode } from '../hooks/useViewportMode';

const SLAMS = [
  {
    word: 'Offline.',
    sub: 'No cloud. No tracking. No wait.',
    bg: TOKENS.paper,
    fg: TOKENS.ink,
    subColor: TOKENS.inkMuted,
  },
  {
    word: 'Bilingual.',
    sub: 'English + हिन्दी + भारतीय अंक',
    bg: TOKENS.yellow,
    fg: TOKENS.ink,
    subColor: TOKENS.inkCompose,
  },
  {
    word: 'Yours.',
    sub: 'GPL-3.0 • Reproducible • Verifiable',
    bg: TOKENS.obsidian,
    fg: '#FFFFFF',
    subColor: TOKENS.yellow,
  },
];

/**
 * Scene 9 (0:57–1:02 | Frames 3420–3720): Kinetic Rhythm Interlude — Three Words.
 * Staggered letter slams with continuous subtle Z zoom-creep across every single hold!
 */
export const Scene09Rhythm: React.FC = () => {
  const f = useCurrentFrame();
  const { isVertical } = useViewportMode();

  const idx = f < 100 ? 0 : f < 200 ? 1 : 2;
  const localHit = f - idx * 100;
  const current = SLAMS[idx];

  // Continuous scale zoom-creep (1.0 -> 1.08) so ZERO motionless frames occur during holds!
  const holdZoom = 1 + interpolate(localHit, [0, 100], [0, 0.08], { extrapolateRight: 'clamp' });
  const subPop = spring({ fps: 60, frame: Math.max(0, localHit - 12), config: SNAP_SPRING });

  const splitDraw = interpolate(f, [285, 294], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const splitOpen = interpolate(f, [293, 300], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  return (
    <div
      style={{
        width: '100%',
        height: '100%',
        backgroundColor: '#121214',
        position: 'relative',
        overflow: 'hidden',
      }}
    >
      {(['left', 'right'] as const).map((side) => (
        <div
          key={side}
          style={{
            position: 'absolute',
            inset: 0,
            backgroundColor: current.bg,
            clipPath: side === 'left' ? 'inset(0 50% 0 0)' : 'inset(0 0 0 50%)',
            transform: `translateX(${(side === 'left' ? -1 : 1) * splitOpen * 54}%)`,
            display: 'flex',
            flexDirection: 'column',
            alignItems: 'center',
            justifyContent: 'center',
          }}
        >
          <PaperGrain dark={idx === 2} opacity={0.05} />
          <div style={{ transform: `scale(${holdZoom})`, textAlign: 'center', padding: '0 48px' }}>
            <div
              style={{
                display: 'inline-flex',
                overflow: 'hidden',
                paddingTop: '0.06em',
                paddingBottom: '0.24em',
                marginBottom: '-0.24em',
                paddingLeft: 12,
                paddingRight: 12,
              }}
            >
              {current.word.split('').map((ch, li) => {
                const lSpring = spring({
                  fps: 60,
                  frame: Math.max(0, localHit - li * 2),
                  config: SNAP_SPRING,
                });
                const sc = interpolate(lSpring, [0, 1], [1.45, 1]);
                return (
                  <span
                    key={`${ch}-${li}`}
                    style={{
                      display: 'inline-block',
                      fontFamily: TOKENS.fontSans,
                      fontWeight: 800,
                      fontSize: isVertical ? 152 : 162,
                      letterSpacing: isVertical ? -4.8 : -4.2,
                      lineHeight: 1.16,
                      color: current.fg,
                      transform: `translateY(${(1 - lSpring) * 90}px) scale(${sc})`,
                    }}
                  >
                    {ch}
                  </span>
                );
              })}
            </div>
            <div
              style={{
                marginTop: isVertical ? 34 : 28,
                transform: `translateY(${(1 - subPop) * 18}px)`,
                opacity: subPop,
                fontFamily: idx === 1 ? TOKENS.fontHindi : TOKENS.fontMono,
                fontWeight: 700,
                fontSize: isVertical ? 36 : 32,
                color: current.subColor,
              }}
            >
              {current.sub}
            </div>
          </div>
        </div>
      ))}

      {splitDraw > 0.01 && splitOpen < 0.95 && (
        <div
          style={{
            position: 'absolute',
            left: '50%',
            top: 0,
            bottom: 0,
            width: 5,
            marginLeft: -2.5,
            backgroundColor: TOKENS.yellow,
            transform: `scaleY(${splitDraw})`,
            transformOrigin: 'top center',
            zIndex: 25,
          }}
        />
      )}
    </div>
  );
};
