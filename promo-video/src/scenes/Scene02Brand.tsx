import React from 'react';
import { interpolate, spring, useCurrentFrame } from 'remotion';
import { Trail } from '@remotion/motion-blur';
import { noise2D } from '@remotion/noise';
import { EXPO_IN_OUT, EXPO_OUT, SNAP_SPRING, TOKENS } from '../design/tokens';
import { PaperGrain } from '../components/PaperGrain';
import { WrapKitMark } from '../components/WrapKitMark';
import { useViewportMode } from '../hooks/useViewportMode';

const MARQUEE_TEXT =
  '139 OFFLINE TOOLS  •  ZERO INTERNET PERMISSIONS  •  ~7.2 MB  •  GPL-3.0  •  ENGLISH & हिन्दी  •  ';

/**
 * Scene 2 (0:06–0:12 | Frames 360–720): Brand Assembly & Kinetic Ribbon.
 * Spring overshoot collision at f=58, continuous bottom marquee ticker eliminating dead holds,
 * morphing cleanly into rising 3D phone chassis @ 696..720.
 */
export const Scene02Brand: React.FC = () => {
  const f = useCurrentFrame();
  const { isVertical } = useViewportMode();

  const driftX = noise2D('s2-dx', f * 0.02, 0.2) * 5;
  const driftY = noise2D('s2-dy', 1.3, f * 0.02) * 5;
  const driftRot = noise2D('s2-dr', f * 0.015, 2.4) * 0.5;

  const zPunch = interpolate(f, [0, 42], [1.24, 1], {
    easing: EXPO_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  // Scatter tiles lock cleanly at f=58 (Global Frame 418)
  const scatter = interpolate(f, [4, 58], [1, 0], {
    easing: EXPO_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const checkDraw = interpolate(f, [60, 84], [0, 1], {
    easing: EXPO_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  const shakeDecay = f >= 58 && f <= 72 ? Math.exp(-(f - 58) * 0.35) : 0;
  const shakeX = Math.sin(f * 3.1) * 6 * shakeDecay;
  const shakeY = Math.cos(f * 4.3) * 5 * shakeDecay;

  const cardSnap =
    f < 58
      ? 1
      : 0.88 +
        0.14 *
          spring({
            fps: 60,
            frame: f - 58,
            config: SNAP_SPRING,
          });

  const shiftProg = interpolate(f, [98, 138], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  const word = 'WrapKit';
  const badgePop = spring({
    fps: 60,
    frame: Math.max(0, f - 140),
    config: SNAP_SPRING,
  });

  // Continuous infinite marquee scrolling cleanly across bottom from f=150 -> 340
  const marqueeEntry = interpolate(f, [155, 185], [0, 1], {
    easing: EXPO_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const marqueeOffset = -((f * 3.8) % 1420);

  // Match-Cut Swipe into Scene 3 Paper Surface (fast 16-frame whip @ f=344..360 — ZERO blank screen!)
  const morphProgress = interpolate(f, [344, 360], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  const markOffsetX = isVertical ? 0 : -shiftProg * 215;
  const markOffsetY = isVertical ? -shiftProg * 155 : 0;

  return (
    <div
      style={{
        width: '100%',
        height: '100%',
        backgroundColor: TOKENS.yellow,
        position: 'relative',
        overflow: 'hidden',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      <PaperGrain opacity={0.07} />

      <div
        style={{
          position: 'relative',
          transform: `translate3d(${shakeX + driftX}px, ${shakeY + driftY}px, 0) rotate(${driftRot}deg) scale(${zPunch})`,
          display: 'flex',
          flexDirection: isVertical ? 'column' : 'row',
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        <div
          style={{
            position: 'relative',
            transform: `translate3d(${markOffsetX}px, ${markOffsetY}px, 0) scale(${cardSnap})`,
            backgroundColor: f >= 58 ? TOKENS.surface : 'transparent',
            border: f >= 58 ? `3px solid ${TOKENS.ink}` : '3px solid transparent',
            borderRadius: 34,
            padding: isVertical ? 34 : 26,
            boxShadow: f >= 58 ? `8px 8px 0px ${TOKENS.ink}` : 'none',
            zIndex: 5,
          }}
        >
          {f < 58 ? (
            <Trail layers={4} lagInFrames={0.4} trailOpacity={0.3}>
              <WrapKitMark size={isVertical ? 186 : 156} scatter={scatter} checkProgress={checkDraw} />
            </Trail>
          ) : (
            <WrapKitMark size={isVertical ? 186 : 156} scatter={0} checkProgress={checkDraw} />
          )}
        </div>

        {shiftProg > 0.05 && (
          <div
            style={{
              marginLeft: isVertical ? 0 : -110,
              marginTop: isVertical ? -52 : 0,
              display: 'flex',
              flexDirection: 'column',
              alignItems: isVertical ? 'center' : 'flex-start',
              opacity: interpolate(shiftProg, [0.05, 0.4], [0, 1], { extrapolateLeft: 'clamp', extrapolateRight: 'clamp' }),
            }}
          >
            <div style={{ display: 'flex', overflow: 'hidden', paddingTop: '0.06em', paddingBottom: '0.2em', marginBottom: '-0.2em', paddingLeft: 6, paddingRight: 14 }}>
              {word.split('').map((ch, i) => {
                const lProg = interpolate(f, [112 + i * 3, 128 + i * 3], [0, 1], {
                  easing: EXPO_OUT,
                  extrapolateLeft: 'clamp',
                  extrapolateRight: 'clamp',
                });
                return (
                  <span
                    key={`${ch}-${i}`}
                    style={{
                      display: 'inline-block',
                      fontFamily: TOKENS.fontSans,
                      fontWeight: 800,
                      fontSize: isVertical ? 152 : 132,
                      lineHeight: 1.12,
                      letterSpacing: isVertical ? -4.2 : -3.2,
                      color: TOKENS.ink,
                      transform: `translateY(${(1 - lProg) * 125}%)`,
                    }}
                  >
                    {ch}
                  </span>
                );
              })}
            </div>

            <div
              style={{
                marginTop: isVertical ? 26 : 18,
                transform: `scale(${badgePop})`,
                transformOrigin: isVertical ? 'center' : 'left center',
                backgroundColor: TOKENS.ink,
                color: TOKENS.yellow,
                borderRadius: 14,
                border: `2.5px solid ${TOKENS.ink}`,
                padding: isVertical ? '14px 26px' : '10px 20px',
                fontFamily: TOKENS.fontMono,
                fontWeight: 700,
                fontSize: isVertical ? 25 : 22,
                letterSpacing: 1.1,
                boxShadow: `6px 6px 0px ${TOKENS.surface}`,
              }}
            >
              [ v1.1.0 • 139 OFFLINE TOOLS • ~7.2 MB ]
            </div>
          </div>
        )}
      </div>

      {/* Top Opposing Ticker Ribbon for Full-Bleed Vertical Motion (9:16) */}
      {isVertical && marqueeEntry > 0.01 && morphProgress < 0.8 && (
        <div
          style={{
            position: 'absolute',
            left: 0,
            right: 0,
            top: 112,
            backgroundColor: TOKENS.surface,
            color: TOKENS.ink,
            borderTop: `2.5px solid ${TOKENS.ink}`,
            borderBottom: `2.5px solid ${TOKENS.ink}`,
            padding: '15px 0',
            overflow: 'hidden',
            whiteSpace: 'nowrap',
            transform: `translateY(${(marqueeEntry - 1) * 90}px)`,
            opacity: marqueeEntry * (1 - morphProgress),
          }}
        >
          <div
            style={{
              display: 'inline-block',
              transform: `translateX(${-1420 - marqueeOffset}px)`,
              fontFamily: TOKENS.fontMono,
              fontWeight: 800,
              fontSize: 22,
              letterSpacing: 1.4,
            }}
          >
            {MARQUEE_TEXT.repeat(4)}
          </div>
        </div>
      )}

      {/* Continuous Kinetic Bottom Marquee Ribbon */}
      {marqueeEntry > 0.01 && morphProgress < 0.8 && (
        <div
          style={{
            position: 'absolute',
            left: 0,
            right: 0,
            bottom: isVertical ? 120 : 48,
            backgroundColor: TOKENS.ink,
            color: TOKENS.yellow,
            borderTop: `2.5px solid ${TOKENS.ink}`,
            borderBottom: `2.5px solid ${TOKENS.ink}`,
            padding: '14px 0',
            overflow: 'hidden',
            whiteSpace: 'nowrap',
            transform: `translateY(${(1 - marqueeEntry) * 90}px)`,
            opacity: marqueeEntry * (1 - morphProgress),
          }}
        >
          <div
            style={{
              display: 'inline-block',
              transform: `translateX(${marqueeOffset}px)`,
              fontFamily: TOKENS.fontMono,
              fontWeight: 800,
              fontSize: isVertical ? 20 : 22,
              letterSpacing: 1.4,
            }}
          >
            {MARQUEE_TEXT.repeat(4)}
          </div>
        </div>
      )}

      {/* Fast Tactile Paper Whip Match-Cut into Scene 3 (no useless blank phone box!) */}
      {morphProgress > 0.01 && (
        <Trail layers={3} lagInFrames={0.35} trailOpacity={0.36}>
          <div
            style={{
              position: 'absolute',
              inset: 0,
              backgroundColor: TOKENS.paper,
              borderLeft: `10px solid ${TOKENS.ink}`,
              boxShadow: `-18px 0px 0px ${TOKENS.surface}`,
              transform: `translateX(${(1 - morphProgress) * 105}%)`,
              zIndex: 25,
            }}
          />
        </Trail>
      )}
    </div>
  );
};
