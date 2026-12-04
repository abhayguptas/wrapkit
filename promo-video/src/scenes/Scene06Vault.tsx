import React from 'react';
import { interpolate, spring, useCurrentFrame } from 'remotion';
import { noise2D } from '@remotion/noise';
import { EXPO_IN_OUT, SNAP_SPRING, TOKENS } from '../design/tokens';
import { PaperGrain } from '../components/PaperGrain';
import { useViewportMode } from '../hooks/useViewportMode';

const TELEMETRY_LINES = [
  { delay: 80, text: '> key: AES-256-GCM (ephemeral_work/) [WIPED]', highlight: TOKENS.yellow },
  { delay: 135, text: '> screen: FLAG_SECURE [ACTIVE]', highlight: TOKENS.cyan },
  { delay: 190, text: '> aapt2 dump permissions → INTERNET: NONE', highlight: TOKENS.emeraldBright },
];

const PARTICLES = Array.from({ length: 24 }).map((_, i) => ({
  id: i,
  x: 10 + ((i * 37) % 80),
  y: 12 + ((i * 53) % 72),
  dx: ((i % 5) - 2) * 26,
  dy: -40 - (i % 4) * 24,
  trigger: 0.12 + (i / 24) * 0.72,
}));

/**
 * Scene 6 (0:33–0:42 | Frames 1980–2520): Zero-Network Vault & Laser PDF Redaction.
 * Exploded 3D PDF planes dissolving into drifting grid particles as #FFD60A laser sweeps,
 * solid redaction bars, telemetry chimes, collapsing into animated kinetic brackets.
 */
export const Scene06Vault: React.FC = () => {
  const f = useCurrentFrame();
  const { isVertical } = useViewportMode();

  const driftX = noise2D('s6-dx', f * 0.02, 1.4) * 5;
  const driftY = noise2D('s6-dy', 2.9, f * 0.02) * 5;

  const laserProg = interpolate(f, [60, 240], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const laserActive = f >= 54 && f <= 255;

  const collapse = interpolate(f, [390, 425], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  // Gentle camera Z-push during bracket hold so zero motionless frames occur
  const bracketPush = 1 + interpolate(f, [425, 515], [0, 0.08], { extrapolateLeft: 'clamp', extrapolateRight: 'clamp' });

  const bracketToScrubber = interpolate(f, [516, 540], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  const explodeZ = Math.max(0, 1 - laserProg * 1.15);

  return (
    <div
      style={{
        width: '100%',
        height: '100%',
        backgroundColor: '#0B0B0D',
        position: 'relative',
        overflow: 'hidden',
        perspective: 1400,
      }}
    >
      <div
        style={{
          position: 'absolute',
          inset: -24,
          opacity: 0.09,
          transform: `translate3d(${driftX}px, ${driftY}px, 0)`,
          backgroundImage:
            'linear-gradient(to right, #FFFFFF 1px, transparent 1px), linear-gradient(to bottom, #FFFFFF 1px, transparent 1px)',
          backgroundSize: '48px 48px',
        }}
      />
      <PaperGrain dark opacity={0.05} />

      {collapse < 0.96 && (
        <div
          style={{
            position: 'absolute',
            inset: 0,
            display: 'flex',
            flexDirection: isVertical ? 'column' : 'row',
            alignItems: 'center',
            justifyContent: 'center',
            gap: isVertical ? 54 : 90,
            padding: isVertical ? '100px 56px' : '0 100px',
            opacity: 1 - collapse,
            transform: `translate3d(${driftX}px, ${driftY}px, 0) scale(${1 - collapse * 0.25})`,
          }}
        >
          {/* Left Viewport: True 3D Exploded Multi-Layer PDF Stack + Dissolving Grid Particles */}
          <div
            style={{
              position: 'relative',
              width: isVertical ? 840 : 620,
              height: isVertical ? 690 : 590,
              transformStyle: 'preserve-3d',
              transform: `rotateX(16deg) rotateY(-18deg) translateY(${-laserProg * 22}px)`,
            }}
          >
            {/* Plane 3: XMP Metadata */}
            <div
              style={{
                position: 'absolute',
                inset: 40,
                borderRadius: 20,
                backgroundColor: 'rgba(30, 34, 43, 0.9)',
                border: `2px solid ${TOKENS.coral}`,
                padding: 24,
                transform: `translate3d(-46px, -38px, ${-explodeZ * 130}px)`,
                opacity: Math.max(0, 1 - laserProg * 1.45),
              }}
            >
              <div style={{ fontFamily: TOKENS.fontMono, color: TOKENS.coral, fontWeight: 800, fontSize: 16 }}>
                XMP METADATA + GPS EXIF [PURGING]
              </div>
              <div style={{ marginTop: 12, fontFamily: TOKENS.fontMono, color: '#9CA3AF', fontSize: 13, lineHeight: 1.7 }}>
                {'<xmp:CreatorTool>Acrobat</xmp:CreatorTool>\n<exif:GPSLatitude>28.6139 N</exif:GPSLatitude>'}
              </div>
            </div>

            {/* Plane 2: Hidden OCG Layers */}
            <div
              style={{
                position: 'absolute',
                inset: 40,
                borderRadius: 20,
                backgroundColor: 'rgba(25, 29, 36, 0.9)',
                border: `2px dashed ${TOKENS.yellow}`,
                padding: 24,
                transform: `translate3d(-22px, -18px, ${-explodeZ * 65}px)`,
                opacity: Math.max(0, 1 - laserProg * 1.25),
              }}
            >
              <div style={{ fontFamily: TOKENS.fontMono, color: TOKENS.yellow, fontWeight: 800, fontSize: 16 }}>
                HIDDEN OCG ANNOTATIONS &amp; ACROFORM [STRIPPED]
              </div>
            </div>

            {/* Plane 1: Body Text + Solid Black Redaction Bars */}
            <div
              style={{
                position: 'absolute',
                inset: 40,
                borderRadius: 22,
                backgroundColor: TOKENS.surface,
                border: `3px solid ${TOKENS.ink}`,
                boxShadow: `10px 10px 0px ${TOKENS.yellow}`,
                padding: 34,
                color: TOKENS.ink,
                overflow: 'hidden',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span style={{ fontFamily: TOKENS.fontMono, fontWeight: 800, fontSize: 14, color: TOKENS.emerald }}>
                  PDF-REDACT // FLAT RASTER VERIFIED
                </span>
                <span style={{ fontFamily: TOKENS.fontMono, fontSize: 12, fontWeight: 800, color: laserProg > 0.85 ? TOKENS.emerald : TOKENS.coral }}>
                  {laserProg > 0.85 ? '0 LEAKS' : 'SCRUBBING'}
                </span>
              </div>

              <div style={{ marginTop: 28, display: 'flex', flexDirection: 'column', gap: 22 }}>
                {[
                  { label: 'TAXPAYER PAN ID', val: 'ABCDE 8421 F', cutAt: 0.35, tag: '[PAN REDACTED]' },
                  { label: 'AADHAAR IDENTITY', val: '7841 9024 9412', cutAt: 0.58, tag: '[AADHAAR REDACTED]' },
                  { label: 'BANK ACCOUNT NO.', val: '9100 2847 1104 99', cutAt: 0.78, tag: '[ACCOUNT REDACTED]' },
                ].map((row) => {
                  const redacted = laserProg >= row.cutAt;
                  return (
                    <div key={row.label} style={{ position: 'relative' }}>
                      <div style={{ fontFamily: TOKENS.fontMono, fontSize: 12, color: TOKENS.inkMuted, fontWeight: 700 }}>
                        {row.label}
                      </div>
                      <div style={{ marginTop: 4, position: 'relative', display: 'inline-block' }}>
                        <span style={{ fontFamily: TOKENS.fontMono, fontSize: 26, fontWeight: 800 }}>
                          {row.val}
                        </span>
                        {redacted && (
                          <div
                            style={{
                              position: 'absolute',
                              inset: '-3px -6px',
                              backgroundColor: TOKENS.ink,
                              color: TOKENS.yellow,
                              fontFamily: TOKENS.fontMono,
                              fontSize: 14,
                              fontWeight: 800,
                              display: 'flex',
                              alignItems: 'center',
                              paddingLeft: 10,
                            }}
                          >
                            {row.tag}
                          </div>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>

              {/* Dissolving Grid Micro-Particles triggered cleanly as laser passes */}
              {PARTICLES.map((pt) => {
                const age = laserProg - pt.trigger;
                if (age <= 0 || age > 0.45) return null;
                const life = age / 0.45;
                return (
                  <div
                    key={pt.id}
                    style={{
                      position: 'absolute',
                      left: `${pt.x}%`,
                      top: `${pt.y}%`,
                      width: 8,
                      height: 8,
                      backgroundColor: pt.id % 2 === 0 ? TOKENS.yellow : TOKENS.coral,
                      transform: `translate(${pt.dx * life}px, ${pt.dy * life}px) scale(${1 - life})`,
                      opacity: 1 - life,
                      zIndex: 18,
                    }}
                  />
                );
              })}

              {laserActive && (
                <div
                  style={{
                    position: 'absolute',
                    left: 0,
                    right: 0,
                    top: `${laserProg * 100}%`,
                    height: 5,
                    backgroundColor: TOKENS.yellow,
                    boxShadow: '0 0 28px 8px rgba(255, 214, 10, 0.85)',
                    zIndex: 20,
                  }}
                />
              )}
            </div>
          </div>

          {/* Right Viewport: Cryptographic Telemetry */}
          <div style={{ width: isVertical ? 900 : 620, display: 'flex', flexDirection: 'column', gap: isVertical ? 22 : 18 }}>
            <div style={{ fontFamily: TOKENS.fontMono, fontSize: isVertical ? 20 : 15, fontWeight: 800, color: TOKENS.yellow, letterSpacing: 1.5 }}>
              EPHEMERAL WORKSPACE TELEMETRY
            </div>
            {TELEMETRY_LINES.map((line) => {
              const p = spring({ fps: 60, frame: Math.max(0, f - line.delay), config: SNAP_SPRING });
              return (
                <div
                  key={line.text}
                  style={{
                    backgroundColor: '#151820',
                    border: `2px solid ${line.highlight}`,
                    borderRadius: 16,
                    padding: isVertical ? '22px 26px' : '18px 22px',
                    fontFamily: TOKENS.fontMono,
                    fontSize: isVertical ? 24 : 21,
                    fontWeight: 700,
                    color: '#FFFFFF',
                    transform: `translateX(${(1 - p) * 60}px)`,
                    opacity: p,
                    boxShadow: `5px 5px 0px ${line.highlight}44`,
                  }}
                >
                  <span style={{ color: line.highlight }}>{line.text}</span>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {collapse > 0.1 && (
        <div
          style={{
            position: 'absolute',
            inset: 0,
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            opacity: collapse,
            transform: `scale(${bracketPush})`,
          }}
        >
          <div
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: 24,
              padding: '0 40px',
              opacity: 1 - bracketToScrubber * 0.9,
            }}
          >
            <span style={{ fontFamily: TOKENS.fontMono, fontSize: isVertical ? 180 : 120, fontWeight: 800, color: TOKENS.yellow }}>
              [
            </span>
            <span
              style={{
                fontFamily: TOKENS.fontSans,
                fontSize: isVertical ? 118 : 64,
                fontWeight: 800,
                color: '#FFFFFF',
                textAlign: 'center',
                lineHeight: isVertical ? 1.02 : 1.1,
                letterSpacing: isVertical ? -3.6 : -1.5,
              }}
            >
              {isVertical ? (
                <>
                  0 Bytes
                  <br />
                  Ever Leave
                  <br />
                  Your Device
                </>
              ) : (
                '0 Bytes Ever Leave Your Device'
              )}
            </span>
            <span
              style={{
                display: 'inline-block',
                fontFamily: TOKENS.fontMono,
                fontSize: isVertical ? 96 : 120,
                fontWeight: 800,
                color: TOKENS.yellow,
                transform: `rotate(${bracketToScrubber * 90}deg) scaleY(${1 + bracketToScrubber * 5})`,
              }}
            >
              ]
            </span>
          </div>
        </div>
      )}
    </div>
  );
};
