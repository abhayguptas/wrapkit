import React from 'react';
import { interpolate, spring, useCurrentFrame } from 'remotion';
import { evolvePath } from '@remotion/paths';
import { noise2D } from '@remotion/noise';
import { EXPO_IN_OUT, EXPO_OUT, SNAP_SPRING, TOKENS } from '../design/tokens';
import { PaperGrain } from '../components/PaperGrain';
import { useViewportMode } from '../hooks/useViewportMode';

const VERIFY_CMD = 'apksigner verify --verbose';

/**
 * Scene 10 (1:02–1:08 | Frames 3720–4080): Open-Source & Cryptographic Verification.
 * ZERO idle terminal delay: `apksigner verify --verbose` starts typing IMMEDIATELY at frame 1,
 * stamping VERIFIED badge + continuous emerald pulse & camera drift cleanly into origami fold.
 */
export const Scene10Trust: React.FC = () => {
  const f = useCurrentFrame();
  const { isVertical } = useViewportMode();

  const driftX = noise2D('s10-dx', f * 0.02, 0.9) * 5;
  const driftY = noise2D('s10-dy', 2.4, f * 0.02) * 5;
  const driftRot = noise2D('s10-dr', f * 0.016, 4.1) * 0.45;

  const cardIn = 0.92 + 0.08 * spring({ fps: 60, frame: f, config: SNAP_SPRING });

  // Immediate frame-1 typing (26 cps right from local frame 1 -> zero stall!)
  const typedLen = f === 0 ? 1 : Math.min(VERIFY_CMD.length, Math.max(1, Math.floor(((f - 1) / 60) * 26) + 1));
  const verifiedPass = f >= 92;
  const checkDraw = interpolate(f, [95, 125], [0, 1], {
    easing: EXPO_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const checkEvolved = evolvePath(checkDraw, 'M 7 15 L 13 21 L 25 8');
  const verifiedPop = spring({ fps: 60, frame: Math.max(0, f - 92), config: SNAP_SPRING });
  const badgeGlow = 0.8 + Math.sin(f * 0.14) * 0.2;

  const foldOut = interpolate(f, [336, 360], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  const rows = [
    { key: 'License', val: 'GNU GPL-3.0-or-later' },
    { key: 'Release', val: 'WrapKit-v1.1.0.apk (v2 + v3 Signed)' },
    { key: 'SHA-256', val: '9f:b0:b2:8f...64:41:f6:90', verified: true },
    { key: 'Distribution', val: 'GitHub Releases & Obtainium Auto-Updates' },
  ];

  return (
    <div
      style={{
        width: '100%',
        height: '100%',
        backgroundColor: TOKENS.obsidian,
        position: 'relative',
        overflow: 'hidden',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        perspective: 1400,
      }}
    >
      <PaperGrain dark opacity={0.055} />

      <div
        style={{
          width: isVertical ? 920 : 1120,
          backgroundColor: TOKENS.obsidianSurface,
          border: `3px solid ${TOKENS.yellow}`,
          borderRadius: 30,
          padding: isVertical ? '44px 40px' : 48,
          boxShadow: `0 30px 70px rgba(0,0,0,0.5), 10px 10px 0px ${TOKENS.yellow}`,
          transform: `translate3d(${driftX}px, ${driftY}px, 0) rotate(${driftRot}deg) scale(${cardIn * (1 - foldOut * 0.78)}) rotateX(${foldOut * 78}deg)`,
          opacity: 1 - Math.pow(foldOut, 3),
        }}
      >
        <div
          style={{
            display: 'flex',
            flexDirection: isVertical ? 'column' : 'row',
            justifyContent: 'space-between',
            alignItems: isVertical ? 'flex-start' : 'center',
            gap: isVertical ? 14 : 0,
          }}
        >
          <div style={{ fontFamily: TOKENS.fontMono, color: TOKENS.yellow, fontWeight: 800, fontSize: isVertical ? 19 : 15, letterSpacing: 1.3 }}>
            REPRODUCIBLE BUILD &amp; CRYPTOGRAPHIC AUDIT
          </div>
          <div
            style={{
              backgroundColor: TOKENS.emerald,
              color: '#FFFFFF',
              borderRadius: 99,
              padding: isVertical ? '8px 18px' : '6px 14px',
              fontFamily: TOKENS.fontMono,
              fontWeight: 800,
              fontSize: isVertical ? 16 : 13,
              opacity: badgeGlow,
            }}
          >
            AUDITED • 212 LIBS
          </div>
        </div>

        <div style={{ marginTop: isVertical ? 30 : 26, display: 'flex', flexDirection: 'column', gap: isVertical ? 18 : 14 }}>
          {rows.map((r, i) => {
            const p = spring({ fps: 60, frame: f + 6 - i * 4, config: SNAP_SPRING });
            return (
              <div
                key={r.key}
                style={{
                  backgroundColor: '#111317',
                  border: `2px solid ${TOKENS.obsidianStroke}`,
                  borderRadius: 18,
                  padding: isVertical ? '20px 24px' : '16px 20px',
                  display: 'flex',
                  flexDirection: isVertical ? 'column' : 'row',
                  justifyContent: 'space-between',
                  alignItems: isVertical ? 'flex-start' : 'center',
                  gap: isVertical ? 8 : 8,
                  transform: `translateY(${(1 - p) * 16}px)`,
                  opacity: Math.max(0.25, p),
                }}
              >
                <span style={{ fontFamily: TOKENS.fontMono, color: '#9CA3AF', fontSize: isVertical ? 17 : 15, fontWeight: 700 }}>
                  {r.key}
                </span>
                <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
                  <span style={{ fontFamily: TOKENS.fontMono, color: '#FFFFFF', fontSize: isVertical ? 24 : 19, fontWeight: 800 }}>
                    {r.val}
                  </span>
                  {r.verified && verifiedPass && (
                    <div
                      style={{
                        width: isVertical ? 34 : 28,
                        height: isVertical ? 34 : 28,
                        borderRadius: 99,
                        backgroundColor: TOKENS.emeraldBright,
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'center',
                        transform: `scale(${verifiedPop})`,
                      }}
                    >
                      <svg width={22} height={22} viewBox="0 0 32 32">
                        <path
                          d="M 7 15 L 13 21 L 25 8"
                          fill="none"
                          stroke={TOKENS.ink}
                          strokeWidth="4"
                          strokeLinecap="round"
                          strokeLinejoin="round"
                          strokeDasharray={checkEvolved.strokeDasharray}
                          strokeDashoffset={checkEvolved.strokeDashoffset}
                        />
                      </svg>
                    </div>
                  )}
                </div>
              </div>
            );
          })}
        </div>

        {/* Live Terminal Strip (Immediate Frame-1 Typing!) */}
        <div
          style={{
            marginTop: isVertical ? 28 : 24,
            minHeight: isVertical ? 230 : undefined,
            backgroundColor: '#0A0B0E',
            border: `2px solid ${verifiedPass ? TOKENS.emeraldBright : TOKENS.obsidianStroke}`,
            borderRadius: 18,
            padding: isVertical ? '24px 26px' : '18px 22px',
            fontFamily: TOKENS.fontMono,
            fontSize: isVertical ? 22 : 20,
            fontWeight: 700,
          }}
        >
          <div style={{ color: TOKENS.yellow }}>
            $ {VERIFY_CMD.slice(0, typedLen)}
          </div>
          {isVertical && f >= 68 && (
            <div style={{ marginTop: 14, color: '#9CA3AF', fontSize: 18, lineHeight: 1.65 }}>
              <div>Verifies</div>
              <div>Verified using v2 (APK Signature Scheme v2): true</div>
              <div>Verified using v3 (APK Signature Scheme v3): true</div>
            </div>
          )}
          {verifiedPass && (
            <div style={{ marginTop: 16, display: 'flex', alignItems: 'center', gap: 12 }}>
              <span
                style={{
                  transform: `scale(${verifiedPop})`,
                  backgroundColor: TOKENS.emeraldBright,
                  color: TOKENS.ink,
                  borderRadius: 99,
                  padding: isVertical ? '8px 18px' : '4px 14px',
                  fontSize: isVertical ? 18 : 15,
                  fontWeight: 800,
                }}
              >
                VERIFIED • 0 NETWORK PERMISSIONS • SHA-256 MATCH
              </span>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
