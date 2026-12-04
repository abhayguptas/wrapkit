import React from 'react';
import { interpolate, spring, useCurrentFrame } from 'remotion';
import { noise2D } from '@remotion/noise';
import { EXPO_IN_OUT, EXPO_OUT, SNAP_SPRING, TOKENS } from '../design/tokens';
import { beatEnvelope } from '../timing/beatMap';
import { PaperGrain } from '../components/PaperGrain';
import { useViewportMode } from '../hooks/useViewportMode';

const FEATURE_PILLS = [
  { label: 'Trim & Compress', delay: 65 },
  { label: '9:16 Safe-Zone', delay: 98 },
  { label: 'Lossless Remux', delay: 130 },
  { label: 'EXIF & Metadata Stripper', delay: 162 },
  { label: '[ 100% On-Device Media3 ]', delay: 196, highlight: true },
];

/**
 * Scene 7 (0:42–0:48 | Frames 2520–2880): Media3 Studio.
 * 64-bar beat-synced spectrum, live moving timeline playhead needle,
 * crop/trim compression 348.4 MB -> 24.6 MB, and continuous low-angle 3D camera push.
 */
export const Scene07Media3: React.FC = () => {
  const f = useCurrentFrame();
  const { isVertical } = useViewportMode();

  const driftX = noise2D('s7-dx', f * 0.02, 0.3) * 5;
  const driftY = noise2D('s7-dy', 1.9, f * 0.02) * 5;

  const entry = interpolate(f, [0, 35], [0, 1], {
    easing: EXPO_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  const trimComp = interpolate(f, [75, 225], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const clipLeftPct = 8 + trimComp * 20;
  const clipRightPct = 92 - trimComp * 24;
  const outputMb = (348.4 - trimComp * 323.8).toFixed(1);

  // Live Playhead Position sweeping continuously across active region
  const playheadProg = (f % 110) / 110;
  const playheadPct = clipLeftPct + playheadProg * (clipRightPct - clipLeftPct);

  // Pull-back match-cut out into 2x4 Bento Grid
  const pullBack = interpolate(f, [336, 360], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  const beatPulse = beatEnvelope(f + 2520, 2, 4.2);

  return (
    <div
      style={{
        width: '100%',
        height: '100%',
        backgroundColor: '#111317',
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
          width: isVertical ? 920 : 1340,
          transform: `translate3d(${driftX}px, ${driftY}px, 0)
            rotateX(${interpolate(entry, [0, 1], [6, isVertical ? 5 : 12]) * (1 - pullBack)}deg)
            rotateY(${interpolate(entry, [0, 1], [0, isVertical ? -3 : -7]) * (1 - pullBack)}deg)
            translateZ(${(f * 0.32 - pullBack * 1300)}px)
            scale(${1 - pullBack * 0.68})`,
          backgroundColor: TOKENS.obsidianSurface,
          border: `3px solid ${TOKENS.yellow}`,
          borderRadius: 30,
          padding: isVertical ? '42px 40px' : 46,
          boxShadow: `0 32px 80px rgba(0,0,0,0.65), 12px 12px 0px ${TOKENS.magenta}44`,
        }}
      >
        <div
          style={{
            display: 'flex',
            flexDirection: isVertical ? 'column' : 'row',
            justifyContent: 'space-between',
            alignItems: isVertical ? 'stretch' : 'center',
            gap: isVertical ? 20 : 0,
          }}
        >
          <div style={{ display: 'flex', alignItems: 'center', gap: isVertical ? 18 : 14 }}>
            <div
              style={{
                width: isVertical ? 60 : 46,
                height: isVertical ? 60 : 46,
                borderRadius: 14,
                backgroundColor: TOKENS.magenta,
                border: `2px solid ${TOKENS.ink}`,
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                fontWeight: 800,
                fontSize: isVertical ? 26 : 20,
                color: TOKENS.ink,
              }}
            >
              ▶
            </div>
            <div>
              <div style={{ fontFamily: TOKENS.fontMono, fontSize: isVertical ? 17 : 13, color: TOKENS.magenta, fontWeight: 800, letterSpacing: 1 }}>
                MEDIA3 TRANSFORMER WORKSTATION
              </div>
              <div style={{ fontFamily: TOKENS.fontSans, fontSize: isVertical ? 40 : 30, fontWeight: 800, color: '#FFFFFF', lineHeight: 1.1 }}>
                Video &amp; Audio DSP Studio
              </div>
            </div>
          </div>

          <div
            style={{
              backgroundColor: '#0D0F12',
              border: `2.5px solid ${TOKENS.yellow}`,
              borderRadius: 14,
              padding: isVertical ? '14px 22px' : '8px 18px',
              fontFamily: TOKENS.fontMono,
              color: TOKENS.yellow,
              fontWeight: 800,
              fontSize: isVertical ? 28 : 20,
              fontVariantNumeric: 'tabular-nums',
              textAlign: isVertical ? 'center' : 'left',
            }}
          >
            {trimComp > 0.05 ? `348.4 → ${outputMb} MB` : 'IN: 348.4 MB'}
          </div>
        </div>

        {/* Audio Spectrum synced cleanly to 124 BPM */}
        <div
          style={{
            marginTop: isVertical ? 28 : 32,
            height: isVertical ? 270 : 158,
            backgroundColor: '#0B0D10',
            borderRadius: 20,
            border: `2px solid ${TOKENS.obsidianStroke}`,
            padding: isVertical ? '0 20px' : '0 18px',
            display: 'flex',
            alignItems: 'center',
            gap: isVertical ? 8 : 7,
            position: 'relative',
          }}
        >
          {Array.from({ length: isVertical ? 44 : 64 }).map((_, i, arr) => {
            const pct = (i / arr.length) * 100;
            const insideTrim = pct >= clipLeftPct && pct <= clipRightPct;
            const wave =
              0.22 +
              0.78 *
                Math.abs(Math.sin(i * 0.36 + f * 0.16)) *
                (0.45 + 0.55 * beatPulse);
            return (
              <div
                key={i}
                style={{
                  flex: 1,
                  height: `${Math.round(wave * (isVertical ? 216 : 124))}px`,
                  borderRadius: 99,
                  backgroundColor: !insideTrim
                    ? '#2D333E'
                    : i % 3 === 0
                    ? TOKENS.yellow
                    : '#FFFFFF',
                }}
              />
            );
          })}
        </div>

        {/* Mobile-Native Monospace DSP Telemetry Strip (9:16) */}
        {isVertical && (
          <div
            style={{
              marginTop: 24,
              display: 'grid',
              gridTemplateColumns: '1fr 1fr',
              gap: 14,
            }}
          >
            {[
              { k: 'VIDEO CODEC', v: 'HEVC 10-BIT • 60 FPS' },
              { k: 'AUDIO STREAM', v: 'AAC LC • 48 kHz' },
              { k: 'CROP PRESET', v: '9:16 REELS SAFE-ZONE' },
              { k: 'METADATA', v: 'EXIF + GPS STRIPPED' },
            ].map((item) => (
              <div
                key={item.k}
                style={{
                  backgroundColor: '#111317',
                  border: `1.5px solid ${TOKENS.obsidianStroke}`,
                  borderRadius: 14,
                  padding: '14px 18px',
                }}
              >
                <div style={{ fontFamily: TOKENS.fontMono, fontSize: 13, fontWeight: 700, color: '#9CA3AF' }}>
                  {item.k}
                </div>
                <div style={{ marginTop: 4, fontFamily: TOKENS.fontMono, fontSize: 18, fontWeight: 800, color: '#FFFFFF' }}>
                  {item.v}
                </div>
              </div>
            ))}
          </div>
        )}

        {/* Interactive Timeline Track + Moving Playhead Needle */}
        <div
          style={{
            marginTop: isVertical ? 24 : 22,
            height: isVertical ? 112 : 78,
            borderRadius: 16,
            backgroundColor: '#0D0F12',
            border: `2px solid ${TOKENS.obsidianStroke}`,
            position: 'relative',
            overflow: 'hidden',
          }}
        >
          <div
            style={{
              position: 'absolute',
              top: 6,
              bottom: 6,
              left: `${clipLeftPct}%`,
              right: `${100 - clipRightPct}%`,
              backgroundColor: 'rgba(255, 214, 10, 0.18)',
              borderTop: `3px solid ${TOKENS.yellow}`,
              borderBottom: `3px solid ${TOKENS.yellow}`,
              borderRadius: 10,
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
            }}
          >
            <div
              style={{
                width: isVertical ? 36 : 28,
                height: '100%',
                backgroundColor: TOKENS.yellow,
                color: TOKENS.ink,
                fontFamily: TOKENS.fontMono,
                fontWeight: 800,
                fontSize: isVertical ? 16 : 13,
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              |◀
            </div>
            <span style={{ fontFamily: TOKENS.fontMono, fontSize: isVertical ? 18 : 13, fontWeight: 800, color: TOKENS.yellow }}>
              4K H.265 → CLEAN MP4
            </span>
            <div
              style={{
                width: isVertical ? 36 : 28,
                height: '100%',
                backgroundColor: TOKENS.yellow,
                color: TOKENS.ink,
                fontFamily: TOKENS.fontMono,
                fontWeight: 800,
                fontSize: isVertical ? 16 : 13,
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              ▶|
            </div>
          </div>

          {/* Live Scrubbing Playhead Needle */}
          <div
            style={{
              position: 'absolute',
              left: `${playheadPct}%`,
              top: 0,
              bottom: 0,
              width: isVertical ? 4 : 3,
              backgroundColor: '#FFFFFF',
              boxShadow: '0 0 10px #FFD60A',
              zIndex: 10,
            }}
          >
            <div
              style={{
                position: 'absolute',
                top: 0,
                left: -6,
                width: 15,
                height: 10,
                backgroundColor: TOKENS.yellow,
                borderRadius: 2,
              }}
            />
          </div>
        </div>

        {isVertical ? (
          <div style={{ marginTop: 24, display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 12 }}>
              {FEATURE_PILLS.slice(0, 4).map((pill) => {
                const p = spring({ fps: 60, frame: Math.max(0, f - pill.delay), config: SNAP_SPRING });
                return (
                  <div
                    key={pill.label}
                    style={{
                      transform: `scale(${p})`,
                      backgroundColor: '#14171D',
                      color: '#F4F1EA',
                      border: `2px solid ${TOKENS.obsidianStroke}`,
                      borderRadius: 16,
                      padding: '16px 20px',
                      fontFamily: TOKENS.fontSans,
                      fontWeight: 800,
                      fontSize: 20,
                      textAlign: 'center',
                    }}
                  >
                    {pill.label}
                  </div>
                );
              })}
            </div>
            {(() => {
              const last = FEATURE_PILLS[4];
              const p = spring({ fps: 60, frame: Math.max(0, f - last.delay), config: SNAP_SPRING });
              return (
                <div
                  style={{
                    transform: `scale(${0.88 + p * 0.12})`,
                    backgroundColor: TOKENS.yellow,
                    color: TOKENS.ink,
                    border: `2.5px solid #FFFFFF`,
                    borderRadius: 99,
                    padding: '16px 24px',
                    fontFamily: TOKENS.fontMono,
                    fontWeight: 800,
                    fontSize: 21,
                    textAlign: 'center',
                  }}
                >
                  {last.label}
                </div>
              );
            })()}
          </div>
        ) : (
          <div style={{ marginTop: 26, display: 'flex', flexWrap: 'wrap', gap: 12 }}>
            {FEATURE_PILLS.map((pill) => {
              const p = spring({ fps: 60, frame: Math.max(0, f - pill.delay), config: SNAP_SPRING });
              return (
                <div
                  key={pill.label}
                  style={{
                    transform: `scale(${p})`,
                    backgroundColor: pill.highlight ? TOKENS.yellow : '#14171D',
                    color: pill.highlight ? TOKENS.ink : '#F4F1EA',
                    border: `2px solid ${pill.highlight ? TOKENS.yellow : TOKENS.obsidianStroke}`,
                    borderRadius: 99,
                    padding: '10px 18px',
                    fontFamily: pill.highlight ? TOKENS.fontMono : TOKENS.fontSans,
                    fontWeight: 800,
                    fontSize: 16,
                  }}
                >
                  {pill.label}
                </div>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
};
