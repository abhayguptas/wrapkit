import React from 'react';
import { interpolate, spring, useCurrentFrame } from 'remotion';
import { Trail } from '@remotion/motion-blur';
import { noise2D } from '@remotion/noise';
import { EXPO_IN_OUT, EXPO_OUT, SNAP_SPRING, TOKENS } from '../design/tokens';
import { PaperGrain } from '../components/PaperGrain';
import { useViewportMode } from '../hooks/useViewportMode';

const BLOAT_CARDS = [
  { name: 'CloudPDF Pro', warn: 'Uploading 48MB...', color: '#EF4444', x: 5, y: 10, z: -180, spd: 0.72 },
  { name: 'FreeQR Scanner', warn: 'Tracking Enabled', color: '#F59E0B', x: 70, y: 12, z: -260, spd: 0.58 },
  { name: 'ImgCompress Web', warn: 'Sign Up Required', color: '#8B5CF6', x: 10, y: 74, z: -310, spd: 0.65 },
  { name: 'DocSign Cloud', warn: 'Server Queue #14', color: '#3B82F6', x: 72, y: 70, z: -210, spd: 0.78 },
  { name: 'AudioTrim.io', warn: '25MB Upload Cap', color: '#EC4899', x: 38, y: 7, z: -380, spd: 0.52 },
  { name: 'ExifScrub Web', warn: 'GPS Logged', color: '#10B981', x: 40, y: 81, z: -340, spd: 0.6 },
  { name: 'ZipExtract Ad', warn: 'Installing Ad SDK', color: '#F97316', x: 80, y: 40, z: -290, spd: 0.68 },
  { name: 'CSV2JSON Free', warn: 'Rate Limited', color: '#06B6D4', x: 3, y: 43, z: -360, spd: 0.55 },
  { name: 'PDFMerge Online', warn: 'Watermarking File', color: '#6366F1', x: 22, y: 24, z: -460, spd: 0.45 },
  { name: 'InvoiceWeb SaaS', warn: 'Subscription Required', color: '#D946EF', x: 60, y: 54, z: -430, spd: 0.49 },
];

const LINE_1 = '12 bloated apps just to edit a PDF?';
const LINE_2A = 'And every file uploaded to';
const LINE_2B = 'someone else’s server?';
const LINE_2_FULL = `${LINE_2A} ${LINE_2B}`;

const V_LINE_1_ROWS = ['12 bloated', 'apps just to', 'edit a PDF?'];
const V_LINE_2_ROWS = ['And every file', 'uploaded to', 'someone else’s', 'server?'];

/**
 * Scene 1 (0:00–0:06 | Frames 0–360): Fragmentation Chaos.
 * 10 readable 3D parallax app-bloat cards, zero text-wrap jumps via pre-allocated fixed lines,
 * continuous sinusoidal drift, and exponential #FFD60A flood match-cut.
 */
export const Scene01Chaos: React.FC = () => {
  const f = useCurrentFrame();
  const { isVertical } = useViewportMode();

  const camX = noise2D('s1-dx', f * 0.022, 0.4) * 6;
  const camY = noise2D('s1-dy', 1.7, f * 0.022) * 6;
  const camRoll = noise2D('s1-dr', f * 0.018, 5.2) * 0.6;

  // Typewriter Line 1 (23 cps from f=10)
  const chars1 = Math.min(LINE_1.length, Math.max(0, Math.floor(((f - 10) / 60) * 23)));
  const swipe1 = interpolate(f, [146, 166], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const collapse1 = interpolate(f, [166, 174], [1, 0], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  // Typewriter Line 2 across explicit pre-allocated fixed non-wrapping rows (ZERO mid-word wrapping!)
  const chars2 = Math.min(LINE_2_FULL.length, Math.max(0, Math.floor(((f - 172) / 60) * 25)));
  const chars2A = Math.min(LINE_2A.length, chars2);
  const chars2B = Math.max(0, Math.min(LINE_2B.length, chars2 - LINE_2A.length - 1));
  const onSecondLine = chars2 > LINE_2A.length;

  const cursorStep = Math.floor(f / 12) % 2 === 0;

  const matchFlood = interpolate(f, [336, 360], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const highlightFloodScale = 1 + Math.pow(matchFlood, 2.2) * 55;

  const lineFont = isVertical ? 116 : 66;

  const renderFixedRows = (rows: string[], totalTyped: number, showCursor: boolean, withHighlight = false) => {
    let remaining = totalTyped;
    return rows.map((rowText, rIdx) => {
      const len = Math.min(rowText.length, Math.max(0, remaining));
      remaining = Math.max(0, remaining - rowText.length - 1);
      const isActiveRow =
        showCursor &&
        ((rIdx === rows.length - 1 && totalTyped >= rows.slice(0, rIdx).join(' ').length) ||
          (len <= rowText.length && remaining === 0 && (len > 0 || rIdx === 0)));
      return (
        <div key={rowText} style={{ position: 'relative', display: 'inline-block', whiteSpace: 'nowrap' }}>
          {withHighlight && (
            <div
              style={{
                position: 'absolute',
                inset: '-4px -14px',
                backgroundColor: TOKENS.yellow,
                transform: `scaleX(${swipe1})`,
                transformOrigin: 'left center',
                borderRadius: 10,
                zIndex: 0,
              }}
            />
          )}
          <span
            style={{
              fontFamily: TOKENS.fontSans,
              fontWeight: 800,
              fontSize: lineFont,
              lineHeight: 1.06,
              letterSpacing: isVertical ? -3.4 : -1.4,
              visibility: 'hidden',
            }}
          >
            {rowText}
          </span>
          <span
            style={{
              position: 'absolute',
              left: 0,
              top: 0,
              zIndex: 1,
              fontFamily: TOKENS.fontSans,
              fontWeight: 800,
              fontSize: lineFont,
              lineHeight: 1.06,
              letterSpacing: isVertical ? -3.4 : -1.4,
              color: TOKENS.ink,
              whiteSpace: 'nowrap',
            }}
          >
            {rowText.slice(0, len)}
            {isActiveRow && (
              <span
                style={{
                  display: 'inline-block',
                  width: isVertical ? 6 : 4,
                  height: lineFont * 0.82,
                  backgroundColor: TOKENS.ink,
                  verticalAlign: 'middle',
                  marginLeft: 6,
                  opacity: cursorStep ? 1 : 0,
                }}
              />
            )}
          </span>
        </div>
      );
    });
  };

  return (
    <div
      style={{
        width: '100%',
        height: '100%',
        backgroundColor: TOKENS.paper,
        position: 'relative',
        overflow: 'hidden',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        perspective: 1100,
      }}
    >
      <PaperGrain opacity={0.075} />

      {/* 10 Layered Recognizable App-Bloat Cards drifting in 3D Depth */}
      <div
        style={{
          position: 'absolute',
          inset: 0,
          transformStyle: 'preserve-3d',
          transform: `translate3d(${camX}px, ${camY}px, 0) rotateZ(${camRoll}deg)`,
          pointerEvents: 'none',
        }}
      >
        {BLOAT_CARDS.map((card, i) => {
          const driftUp = -f * card.spd * (isVertical ? 1.45 : 1.15);
          const spinDeg = (f * 7 + i * 36) % 360;
          const cardLeft = isVertical ? `${((i % 2 === 0 ? 5 : 53) + (i % 3) * 4).toFixed(1)}%` : `${card.x}%`;
          const cardTop = isVertical ? `${(6 + i * 9.1).toFixed(1)}%` : `${card.y}%`;
          const pop = spring({ fps: 60, frame: Math.max(0, f - i * 3), config: SNAP_SPRING });
          return (
            <div
              key={card.name}
              style={{
                position: 'absolute',
                left: cardLeft,
                top: cardTop,
                width: isVertical ? 360 : 320,
                padding: isVertical ? '18px 22px' : '16px 20px',
                borderRadius: 16,
                backgroundColor: TOKENS.surface,
                border: `2px solid ${TOKENS.ink}`,
                boxShadow: `5px 5px 0px ${TOKENS.ink}`,
                opacity: card.z < -350 ? 0.52 : 0.72,
                filter: card.z < -350 ? 'blur(2px)' : 'blur(0.8px)',
                transform: `translate3d(0, ${driftUp}px, ${card.z}px) rotate(${(i % 2 === 0 ? -1 : 1) * 3}deg) scale(${pop})`,
                fontFamily: TOKENS.fontSans,
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span style={{ fontWeight: 800, fontSize: isVertical ? 20 : 17, color: TOKENS.ink }}>{card.name}</span>
                <svg width={isVertical ? 22 : 18} height={isVertical ? 22 : 18} viewBox="0 0 24 24" style={{ transform: `rotate(${spinDeg}deg)` }}>
                  <circle cx="12" cy="12" r="9" stroke={card.color} strokeWidth="3.2" strokeDasharray="34 18" fill="none" />
                </svg>
              </div>
              <div
                style={{
                  marginTop: 8,
                  display: 'inline-block',
                  padding: '4px 11px',
                  borderRadius: 99,
                  backgroundColor: '#FEE2E2',
                  color: TOKENS.danger,
                  fontFamily: TOKENS.fontMono,
                  fontSize: isVertical ? 14 : 12,
                  fontWeight: 800,
                }}
              >
                ⚠ {card.warn}
              </div>
            </div>
          );
        })}
      </div>

      {/* Foreground Fixed-Width Non-Wrapping Typewriter Stage */}
      <div
        style={{
          position: 'relative',
          zIndex: 10,
          width: isVertical ? 960 : undefined,
          padding: isVertical ? '44px 36px' : '26px 40px',
          borderRadius: isVertical ? 32 : 24,
          backgroundColor: 'rgba(247, 245, 238, 0.92)',
          border: `3px solid ${TOKENS.ink}`,
          boxShadow: isVertical ? `14px 14px 0px ${TOKENS.ink}` : `10px 10px 0px ${TOKENS.ink}`,
          transform: `translate3d(${camX * 0.45}px, ${camY * 0.45}px, 0) rotateZ(${camRoll * 0.35}deg)`,
          textAlign: 'center',
        }}
      >
        {f < 174 && (
          isVertical ? (
            <div
              style={{
                display: 'flex',
                flexDirection: 'column',
                alignItems: 'center',
                gap: 8,
                transform: `scaleY(${collapse1})`,
                transformOrigin: 'center bottom',
              }}
            >
              {renderFixedRows(V_LINE_1_ROWS, chars1, f < 146, true)}
            </div>
          ) : (
            <div
              style={{
                position: 'relative',
                display: 'inline-block',
                whiteSpace: 'nowrap',
                transform: `scaleY(${collapse1})`,
                transformOrigin: 'center bottom',
              }}
            >
              <div
                style={{
                  position: 'absolute',
                  inset: '-6px -14px',
                  backgroundColor: TOKENS.yellow,
                  transform: `scaleX(${swipe1})`,
                  transformOrigin: 'left center',
                  borderRadius: 8,
                  zIndex: 0,
                }}
              />
              {/* Hidden full line keeps layout width rock solid while characters type */}
              <span
                style={{
                  fontFamily: TOKENS.fontSans,
                  fontWeight: 800,
                  fontSize: lineFont,
                  lineHeight: 1.15,
                  letterSpacing: -1.4,
                  visibility: 'hidden',
                }}
              >
                {LINE_1}
              </span>
              <span
                style={{
                  position: 'absolute',
                  left: 0,
                  top: 0,
                  zIndex: 1,
                  fontFamily: TOKENS.fontSans,
                  fontWeight: 800,
                  fontSize: lineFont,
                  lineHeight: 1.15,
                  letterSpacing: -1.4,
                  color: TOKENS.ink,
                  whiteSpace: 'nowrap',
                }}
              >
                {LINE_1.slice(0, chars1)}
                {f < 146 && (
                  <span
                    style={{
                      display: 'inline-block',
                      width: 4,
                      height: lineFont * 0.84,
                      backgroundColor: TOKENS.ink,
                      verticalAlign: 'middle',
                      marginLeft: 4,
                      opacity: cursorStep ? 1 : 0,
                    }}
                  />
                )}
              </span>
            </div>
          )
        )}

        {f >= 170 && (
          <div style={{ position: 'relative', display: 'flex', flexDirection: 'column', alignItems: 'center', gap: isVertical ? 8 : 6 }}>
            {f >= 334 && (
              <Trail layers={3} lagInFrames={0.45} trailOpacity={0.32}>
                <div
                  style={{
                    position: 'absolute',
                    left: '50%',
                    top: '50%',
                    width: 240,
                    height: 64,
                    marginLeft: -120,
                    marginTop: -32,
                    backgroundColor: TOKENS.yellow,
                    borderRadius: 12,
                    transform: `scale(${highlightFloodScale})`,
                    zIndex: 4,
                  }}
                />
              </Trail>
            )}

            {isVertical ? (
              renderFixedRows(V_LINE_2_ROWS, chars2, f < 336, false)
            ) : (
              <>
                {/* Pre-allocated Line 2A */}
                <div style={{ position: 'relative', whiteSpace: 'nowrap' }}>
                  <span style={{ fontFamily: TOKENS.fontSans, fontWeight: 800, fontSize: lineFont, letterSpacing: -1.4, visibility: 'hidden' }}>
                    {LINE_2A}
                  </span>
                  <span
                    style={{
                      position: 'absolute',
                      left: 0,
                      top: 0,
                      zIndex: 1,
                      fontFamily: TOKENS.fontSans,
                      fontWeight: 800,
                      fontSize: lineFont,
                      letterSpacing: -1.4,
                      color: TOKENS.ink,
                    }}
                  >
                    {LINE_2A.slice(0, chars2A)}
                    {!onSecondLine && f < 336 && (
                      <span
                        style={{
                          display: 'inline-block',
                          width: 4,
                          height: lineFont * 0.84,
                          backgroundColor: TOKENS.ink,
                          verticalAlign: 'middle',
                          marginLeft: 4,
                          opacity: cursorStep ? 1 : 0,
                        }}
                      />
                    )}
                  </span>
                </div>

                {/* Pre-allocated Line 2B */}
                <div style={{ position: 'relative', whiteSpace: 'nowrap' }}>
                  <span style={{ fontFamily: TOKENS.fontSans, fontWeight: 800, fontSize: lineFont, letterSpacing: -1.4, visibility: 'hidden' }}>
                    {LINE_2B}
                  </span>
                  <span
                    style={{
                      position: 'absolute',
                      left: 0,
                      top: 0,
                      zIndex: 1,
                      fontFamily: TOKENS.fontSans,
                      fontWeight: 800,
                      fontSize: lineFont,
                      letterSpacing: -1.4,
                      color: TOKENS.ink,
                    }}
                  >
                    {LINE_2B.slice(0, chars2B)}
                    {onSecondLine && f < 336 && (
                      <span
                        style={{
                          display: 'inline-block',
                          width: 4,
                          height: lineFont * 0.84,
                          backgroundColor: TOKENS.ink,
                          verticalAlign: 'middle',
                          marginLeft: 4,
                          opacity: cursorStep ? 1 : 0,
                        }}
                      />
                    )}
                  </span>
                </div>
              </>
            )}
          </div>
        )}
      </div>

      {matchFlood > 0.88 && (
        <div
          style={{
            position: 'absolute',
            inset: 0,
            backgroundColor: TOKENS.yellow,
            opacity: interpolate(f, [354, 360], [0, 1], { extrapolateLeft: 'clamp', extrapolateRight: 'clamp' }),
            zIndex: 30,
          }}
        />
      )}
    </div>
  );
};
