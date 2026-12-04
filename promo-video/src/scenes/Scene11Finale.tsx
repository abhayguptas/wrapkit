import React from 'react';
import { spring, useCurrentFrame } from 'remotion';
import { noise2D } from '@remotion/noise';
import { SNAP_SPRING, TOKENS } from '../design/tokens';
import { WrapKitMark } from '../components/WrapKitMark';
import { PaperGrain } from '../components/PaperGrain';
import { useViewportMode } from '../hooks/useViewportMode';

const MANIFESTO = 'Your files never leave your phone.';

/**
 * Scene 11 (1:08–1:15 | Frames 4080–4500): Hero Finale & CTA Lockup.
 * Continuous sinusoidal camera drift + luminous halo breathing + subtle live badge shine
 * maintaining organic motion through frame 4500 with audio reverb tail.
 */
export const Scene11Finale: React.FC = () => {
  const f = useCurrentFrame();
  const { isVertical } = useViewportMode();

  const driftX = noise2D('s11-dx', f * 0.018, 0.3) * 5;
  const driftY = noise2D('s11-dy', 1.6, f * 0.018) * 5;

  const logoIn = spring({ fps: 60, frame: f, config: SNAP_SPRING });
  const pulse =
    f >= 56 && f <= 84
      ? 1 + Math.sin(((f - 56) / 28) * Math.PI) * 0.14
      : 1 + Math.sin(f * 0.06) * 0.012;

  const glowBreath = 0.22 + Math.sin(f * 0.08) * 0.07;

  const chars = Math.min(MANIFESTO.length, Math.max(0, Math.floor(((f - 95) / 60) * 24)));
  const cursorStep = Math.floor(f / 12) % 2 === 0;

  const ctaSnap = spring({ fps: 60, frame: Math.max(0, f - 190), config: SNAP_SPRING });
  const shimmerPos = ((f * 2.2) % 240) - 60;

  return (
    <div
      style={{
        width: '100%',
        height: '100%',
        backgroundColor: '#0A0A0C',
        position: 'relative',
        overflow: 'hidden',
        display: 'flex',
        flexDirection: 'column',
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      {/* Breathing Yellow Ambient Halo */}
      <div
        style={{
          position: 'absolute',
          width: isVertical ? 840 : 1020,
          height: isVertical ? 840 : 1020,
          borderRadius: '50%',
          background: `radial-gradient(circle, rgba(255, 214, 10, ${glowBreath}) 0%, rgba(10, 10, 12, 0) 68%)`,
          transform: `translate(${driftX * 1.4}px, ${driftY * 1.4}px)`,
          pointerEvents: 'none',
        }}
      />
      <PaperGrain dark opacity={0.045} />

      <div
        style={{
          position: 'relative',
          zIndex: 10,
          display: 'flex',
          flexDirection: 'column',
          alignItems: 'center',
          textAlign: 'center',
          padding: '0 48px',
          transform: `translate3d(${driftX}px, ${driftY}px, 0)`,
        }}
      >
        <div
          style={{
            display: 'flex',
            flexDirection: isVertical ? 'column' : 'row',
            alignItems: 'center',
            gap: isVertical ? 32 : 34,
            transform: `scale(${logoIn * pulse})`,
          }}
        >
          <div
            style={{
              backgroundColor: TOKENS.surface,
              border: `3.5px solid ${TOKENS.yellow}`,
              borderRadius: 36,
              padding: isVertical ? 26 : 20,
              boxShadow: `10px 10px 0px ${TOKENS.yellow}`,
            }}
          >
            <WrapKitMark size={isVertical ? 160 : 130} strokeColor={TOKENS.ink} checkProgress={1} />
          </div>
          <span
            style={{
              fontFamily: TOKENS.fontSans,
              fontWeight: 800,
              fontSize: isVertical ? 152 : 136,
              color: '#FFFFFF',
              letterSpacing: isVertical ? -4.5 : -3.2,
              lineHeight: 1.0,
            }}
          >
            WrapKit
          </span>
        </div>

        <div
          style={{
            marginTop: isVertical ? 48 : 42,
            minHeight: isVertical ? 130 : 62,
            maxWidth: isVertical ? 880 : undefined,
            fontFamily: TOKENS.fontSans,
            fontWeight: 700,
            fontSize: isVertical ? 54 : 44,
            lineHeight: 1.18,
            color: '#E5E7EB',
            letterSpacing: isVertical ? -1.4 : -0.8,
          }}
        >
          {MANIFESTO.slice(0, chars)}
          {f >= 95 && f < 190 && (
            <span
              style={{
                display: 'inline-block',
                width: 4,
                height: isVertical ? 48 : 40,
                backgroundColor: TOKENS.yellow,
                verticalAlign: 'middle',
                marginLeft: 6,
                opacity: cursorStep ? 1 : 0,
              }}
            />
          )}
        </div>

        <div
          style={{
            marginTop: isVertical ? 44 : 38,
            transform: `scale(${ctaSnap})`,
            position: 'relative',
            overflow: 'hidden',
            backgroundColor: TOKENS.yellow,
            color: TOKENS.ink,
            border: `3px solid #FFFFFF`,
            borderRadius: 99,
            padding: isVertical ? '26px 46px' : '22px 46px',
            fontFamily: TOKENS.fontSans,
            fontWeight: 800,
            fontSize: isVertical ? 30 : 28,
            boxShadow: `6px 6px 0px ${TOKENS.coral}`,
          }}
        >
          <div
            style={{
              position: 'absolute',
              inset: 0,
              background: `linear-gradient(110deg, transparent ${shimmerPos - 18}%, rgba(255,255,255,0.45) ${shimmerPos}%, transparent ${shimmerPos + 18}%)`,
              pointerEvents: 'none',
            }}
          />
          <span style={{ position: 'relative', zIndex: 1 }}>Download v1.1.0 on GitHub / Obtainium</span>
        </div>

        <div
          style={{
            marginTop: 26,
            opacity: ctaSnap,
            fontFamily: TOKENS.fontMono,
            fontWeight: 700,
            fontSize: isVertical ? 26 : 22,
            color: '#9CA3AF',
            letterSpacing: 0.6,
          }}
        >
          github.com/abhayguptas/wrapkit
        </div>
      </div>
    </div>
  );
};
