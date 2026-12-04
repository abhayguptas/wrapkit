import React from 'react';
import { interpolate, spring, useCurrentFrame } from 'remotion';
import { noise2D } from '@remotion/noise';
import { EXPO_IN_OUT, SNAP_SPRING, TOKENS } from '../design/tokens';
import { PaperGrain } from '../components/PaperGrain';
import { Phone3DRig } from '../components/Phone3DRig';
import { WrapKitHomeScreen } from '../components/WrapKitHomeScreen';
import { useViewportMode } from '../hooks/useViewportMode';

/**
 * Scene 4 (0:19–0:25 | Frames 1140–1500): Polarity Flip — Daylight <-> Obsidian <-> AMOLED.
 * Dynamic diagonal split with extruded-bezel contrast + animated Theme Pill +
 * 180/360° 3D barrel roll into Pure AMOLED with sweeping specular glass reflection.
 */
export const Scene04Polarity: React.FC = () => {
  const f = useCurrentFrame();
  const { isVertical } = useViewportMode();

  const isBarrelPhase = f >= 150;
  const scrollUp = interpolate(f, [0, 150], [0, -135], { extrapolateRight: 'clamp' });
  const scrollDown = interpolate(f, [0, 150], [-135, 0], { extrapolateRight: 'clamp' });

  const driftX = noise2D('s4-dx', f * 0.02, 0.4) * 5;
  const driftY = noise2D('s4-dy', 2.2, f * 0.02) * 5;

  const spin = interpolate(f, [150, 232], [0, Math.PI * 2], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const isAmoled = f >= 190;
  const glareSweep = interpolate(f, [195, 330], [0.1, 0.95], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  const detachZ = interpolate(f, [344, 360], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  const labelPop = spring({ fps: 60, frame: Math.max(0, f - 202), config: SNAP_SPRING });
  const pillIndex = f < 75 ? 0 : isAmoled ? 2 : 1;

  return (
    <div
      style={{
        width: '100%',
        height: '100%',
        backgroundColor: isAmoled ? TOKENS.amoled : TOKENS.obsidian,
        position: 'relative',
        overflow: 'hidden',
      }}
    >
      {/* Interactive Theme Pill Dock (Bottom Dock in 9:16 below phone, Top Pill in 16:9) */}
      <div
        style={{
          position: 'absolute',
          ...(isVertical ? { bottom: 84 } : { top: 36 }),
          left: '50%',
          transform: 'translateX(-50%)',
          zIndex: 30,
          backgroundColor: TOKENS.surface,
          border: `2.5px solid ${TOKENS.ink}`,
          borderRadius: 99,
          padding: isVertical ? '10px 14px' : '8px 12px',
          display: 'flex',
          gap: isVertical ? 10 : 8,
          boxShadow: `6px 6px 0px ${TOKENS.ink}`,
          whiteSpace: 'nowrap',
        }}
      >
        {['Daylight Paper', 'Obsidian Dark', 'Pure AMOLED'].map((lbl, idx) => {
          const active = idx === pillIndex;
          return (
            <div
              key={lbl}
              style={{
                padding: isVertical ? '10px 20px' : '7px 16px',
                borderRadius: 99,
                backgroundColor: active ? TOKENS.yellow : 'transparent',
                border: active ? `2px solid ${TOKENS.ink}` : '2px solid transparent',
                color: TOKENS.ink,
                fontFamily: TOKENS.fontMono,
                fontWeight: 800,
                fontSize: isVertical ? 17 : 15,
              }}
            >
              {lbl}
            </div>
          );
        })}
      </div>

      {/* Phase 1 Top Editorial Chip in 9:16 */}
      {isVertical && !isBarrelPhase && (
        <div
          style={{
            position: 'absolute',
            top: 84,
            left: '50%',
            transform: 'translateX(-50%)',
            zIndex: 25,
            backgroundColor: TOKENS.ink,
            color: TOKENS.yellow,
            border: `2.5px solid ${TOKENS.yellow}`,
            borderRadius: 99,
            padding: '10px 24px',
            fontFamily: TOKENS.fontMono,
            fontWeight: 800,
            fontSize: 16,
            letterSpacing: 1.2,
            whiteSpace: 'nowrap',
          }}
        >
          POLARITY ENGINE // DAYLIGHT ↔ OBSIDIAN
        </div>
      )}

      {/* Phase 1 (f=0..150): Dynamic Diagonal Polarity Split */}
      {!isBarrelPhase && (
        <>
          <div
            style={{
              position: 'absolute',
              inset: 0,
              backgroundColor: TOKENS.obsidian,
              display: 'flex',
              alignItems: 'center',
              justifyContent: isVertical ? 'center' : 'flex-end',
              paddingRight: isVertical ? 0 : '14%',
              paddingTop: isVertical ? 410 : 40,
            }}
          >
            <div
              style={{
                transform: `translate3d(${-driftX}px, ${-driftY}px, 0) scale(${isVertical ? 0.96 : 1.02})`,
                borderRadius: 38,
                padding: 5,
                backgroundColor: '#363C4A',
                border: `3px solid ${TOKENS.yellow}`,
                boxShadow: `12px 12px 0px ${TOKENS.yellow}`,
              }}
            >
              <div style={{ borderRadius: 34, overflow: 'hidden' }}>
                <WrapKitHomeScreen theme="obsidian" scrollY={scrollDown} ledPulse={0.85 + Math.sin(f * 0.16) * 0.22} />
              </div>
            </div>
          </div>

          <div
            style={{
              position: 'absolute',
              inset: 0,
              backgroundColor: TOKENS.paper,
              clipPath: isVertical
                ? 'polygon(0 0, 100% 0, 100% 46%, 0 54%)'
                : 'polygon(0 0, 68% 0, 34% 100%, 0 100%)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: isVertical ? 'center' : 'flex-start',
              paddingLeft: isVertical ? 0 : '14%',
              paddingBottom: isVertical ? 450 : 0,
              paddingTop: isVertical ? 0 : 40,
            }}
          >
            <PaperGrain opacity={0.06} />
            <div
              style={{
                transform: `translate3d(${driftX}px, ${driftY}px, 0) scale(${isVertical ? 0.96 : 1.02})`,
                borderRadius: 38,
                padding: 5,
                backgroundColor: '#586070',
                border: `3px solid ${TOKENS.ink}`,
                boxShadow: `12px 12px 0px ${TOKENS.ink}`,
              }}
            >
              <div style={{ borderRadius: 34, overflow: 'hidden' }}>
                <WrapKitHomeScreen theme="light" scrollY={scrollUp} ledPulse={0.85 + Math.sin(f * 0.16) * 0.22} />
              </div>
            </div>
          </div>

          <svg
            width="100%"
            height="100%"
            viewBox="0 0 100 100"
            preserveAspectRatio="none"
            style={{ position: 'absolute', inset: 0, pointerEvents: 'none', zIndex: 15 }}
          >
            <line
              x1={isVertical ? '0' : '68'}
              y1={isVertical ? '54' : '0'}
              x2={isVertical ? '100' : '34'}
              y2={isVertical ? '46' : '100'}
              stroke={TOKENS.yellow}
              strokeWidth="0.9"
            />
          </svg>
        </>
      )}

      {/* Phase 2 (f=150..360): 3D Barrel Roll into Pure AMOLED + Sweeping Specular Glare */}
      {isBarrelPhase && (
        <>
          <Phone3DRig
            rotX={-0.04}
            rotY={spin}
            posY={isVertical ? 0.08 : -0.16}
            posZ={isVertical ? detachZ * 2.2 : detachZ * 2.2 - 0.15}
            rigScale={isVertical ? 0.795 : 1}
            amoledGlow={isAmoled}
            darkChassis={true}
            glareSweep={glareSweep}
            screenContent={<WrapKitHomeScreen theme={isAmoled ? 'amoled' : 'obsidian'} ledPulse={0.85 + Math.sin(f * 0.16) * 0.22} />}
          />

          {isAmoled && (
            <div
              style={{
                position: 'absolute',
                left: isVertical ? '50%' : 96,
                ...(isVertical ? { top: 82 } : { bottom: 96 }),
                transform: `${isVertical ? 'translateX(-50%) ' : ''}scale(${labelPop})`,
                backgroundColor: TOKENS.amoled,
                border: `2.5px solid ${TOKENS.yellow}`,
                borderRadius: 16,
                padding: isVertical ? '14px 28px' : '14px 24px',
                textAlign: isVertical ? 'center' : 'left',
                whiteSpace: 'nowrap',
                zIndex: 20,
              }}
            >
              <div style={{ fontFamily: TOKENS.fontMono, color: TOKENS.yellow, fontSize: 15, fontWeight: 800 }}>
                PURE AMOLED // #000000
              </div>
              <div style={{ fontFamily: TOKENS.fontSans, color: '#FFFFFF', fontSize: 28, fontWeight: 800 }}>
                Zero Backlight Bleed
              </div>
            </div>
          )}

          {detachZ > 0.02 && (
            <div
              style={{
                position: 'absolute',
                inset: 0,
                backgroundColor: TOKENS.paper,
                borderLeft: `10px solid ${TOKENS.yellow}`,
                transform: `translateX(${(1 - detachZ) * 104}%)`,
                zIndex: 40,
              }}
            />
          )}
        </>
      )}
    </div>
  );
};
