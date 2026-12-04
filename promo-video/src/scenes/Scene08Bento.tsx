import React from 'react';
import { interpolate, spring, useCurrentFrame } from 'remotion';
import { evolvePath } from '@remotion/paths';
import { noise2D } from '@remotion/noise';
import { CATEGORIES_12, EXPO_IN_OUT, EXPO_OUT, SNAP_SPRING, TOKENS } from '../design/tokens';
import { PaperGrain } from '../components/PaperGrain';
import { useViewportMode } from '../hooks/useViewportMode';

const SIG_PATH = 'M 14 58 Q 48 12 84 54 T 156 26 Q 192 14 224 44 L 252 34';

/**
 * Scene 8 (0:48–0:57 | Frames 2880–3420): Full-Frame 2-Row × 4-Column 3D Bento Grid.
 * Covers the ENTIRE 1920x1080 canvas (and crisp 2x4 grid in 9:16!) with zero empty dead zones;
 * all 8 stations run live simultaneous micro-animations while panning diagonally in 3D depth.
 */
export const Scene08Bento: React.FC = () => {
  const f = useCurrentFrame();
  const { isVertical } = useViewportMode();

  const driftX = noise2D('s8-dx', f * 0.02, 0.5) * 6;
  const driftY = noise2D('s8-dy', 1.8, f * 0.02) * 6;

  const panDiag = interpolate(f, [0, 505], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  const stackIn = interpolate(f, [514, 540], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  // 1. Signature live loop stroke
  const sigDraw = ((f * 0.012) % 1.25);
  const sigEvolved = evolvePath(Math.min(1, sigDraw), SIG_PATH);

  // 2. RE2J token scan pulse
  const regexPulse = 0.55 + Math.sin(f * 0.14) * 0.45;

  // 3. Swatch fan oscillation
  const fan = 0.4 + 0.6 * Math.sin(f * 0.05) * 0.5 + 0.3;

  // 4. QR Reticle lock corner blink
  const qrScale = 0.94 + Math.sin(f * 0.12) * 0.06;

  // 5. Invoice BigDecimal counter ticking up smoothly
  const invAmt = Math.round(118000 * interpolate(f, [40, 260], [0.45, 1], { easing: EXPO_OUT, extrapolateLeft: 'clamp', extrapolateRight: 'clamp' }));
  const formattedInv = `₹ ${invAmt.toLocaleString('en-IN')}.00`;

  // 6. EXIF scrubbing transition
  const exifScrubbed = (f % 140) > 65;

  // Diagonal parallax shifts rows in 16:9; staggered upward scroll in 9:16 vertical columns
  const row1Shift = interpolate(panDiag, [0, 1], [56, -72]) * (1 - stackIn);
  const row2Shift = interpolate(panDiag, [0, 1], [-72, 56]) * (1 - stackIn);
  const vCol1Y = interpolate(panDiag, [0, 1], [42, -46]) * (1 - stackIn);
  const vCol2Y = interpolate(panDiag, [0, 1], [96, -84]) * (1 - stackIn);

  const cardWidth = isVertical ? 468 : 420;

  return (
    <div
      style={{
        width: '100%',
        height: '100%',
        backgroundColor: TOKENS.paper,
        position: 'relative',
        overflow: 'hidden',
        perspective: 1600,
        display: 'flex',
        flexDirection: 'column',
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      <PaperGrain opacity={0.07} />

      {/* Top HUD Bar */}
      <div
        style={{
          position: 'absolute',
          top: isVertical ? 84 : 26,
          left: isVertical ? 60 : 64,
          right: isVertical ? 60 : 64,
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          zIndex: 25,
          opacity: 1 - stackIn,
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
          <div
            style={{
              backgroundColor: TOKENS.ink,
              color: TOKENS.yellow,
              padding: isVertical ? '10px 22px' : '8px 18px',
              borderRadius: 99,
              fontFamily: TOKENS.fontMono,
              fontWeight: 800,
              fontSize: isVertical ? 18 : 15,
            }}
          >
            139 TOOLS • 12 STUDIOS
          </div>
          {!isVertical && (
            <span style={{ fontFamily: TOKENS.fontMono, fontSize: 13, fontWeight: 800, color: TOKENS.inkMuted }}>
              ZERO PERMISSIONS • RUNNING ON DEVICE
            </span>
          )}
        </div>
        <div style={{ display: 'flex', gap: isVertical ? 6 : 5 }}>
          {CATEGORIES_12.slice(0, 8).map((c) => (
            <div key={c.id} style={{ width: isVertical ? 16 : 14, height: isVertical ? 16 : 14, borderRadius: 4, backgroundColor: c.hex, border: `1.5px solid ${TOKENS.ink}` }} />
          ))}
        </div>
      </div>

      {isVertical ? (
        /* Dedicated Full-Bleed 9:16 2-Column x 3-Row Staggered Vertical Bento Grid (width: 960 centered) */
        <div
          style={{
            width: 960,
            marginTop: 72,
            display: 'grid',
            gridTemplateColumns: '468px 468px',
            gap: 24,
            transform: `translate3d(${driftX}px, ${driftY}px, 0) scale(${1 - stackIn * 0.4})`,
            opacity: 1 - stackIn * 0.9,
          }}
        >
          {/* Left Column (scrolls smoothly upward): Draw & Sign PDF, OKLCH & WCAG 2.1, Offline ₹ Invoice */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 24, transform: `translateY(${vCol1Y}px)` }}>
            <BentoCard width={468} verticalTall accent={TOKENS.coral} badge="PDF STUDIO" title="Draw & Sign PDF" delay={0} f={f}>
              <div style={{ height: 150, backgroundColor: '#FFF', borderRadius: 14, border: `2px solid ${TOKENS.ink}`, display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
                <svg width={320} height={86} viewBox="0 0 266 72">
                  <path
                    d={SIG_PATH}
                    fill="none"
                    stroke={TOKENS.ink}
                    strokeWidth="4.2"
                    strokeLinecap="round"
                    strokeDasharray={sigEvolved.strokeDasharray}
                    strokeDashoffset={sigEvolved.strokeDashoffset}
                  />
                </svg>
              </div>
              <div style={{ marginTop: 14, fontFamily: TOKENS.fontMono, fontSize: 14, fontWeight: 800, color: TOKENS.emerald }}>
                VECTOR STAMP EXPORTED ✓
              </div>
            </BentoCard>

            <BentoCard width={468} verticalTall accent={TOKENS.pink} badge="DESIGN TOKENS" title="OKLCH & WCAG 2.1" delay={10} f={f}>
              <div style={{ display: 'flex', gap: 8, height: 140, alignItems: 'flex-end' }}>
                {['#ECFDF5', '#A7F3D0', '#34D399', '#10B981', '#215A44'].map((hex, i) => (
                  <div
                    key={hex}
                    style={{
                      flex: 1,
                      height: 112,
                      backgroundColor: hex,
                      border: `2px solid ${TOKENS.ink}`,
                      borderRadius: 10,
                      transform: `rotate(${(i - 2) * 3.5 * fan}deg)`,
                    }}
                  />
                ))}
              </div>
              <div style={{ marginTop: 16, display: 'flex', justifyContent: 'space-between', fontFamily: TOKENS.fontMono, fontWeight: 800, fontSize: 14 }}>
                <span>50–950 RAMP</span>
                <span style={{ color: TOKENS.emerald }}>7.92:1 AAA PASS</span>
              </div>
            </BentoCard>

            <BentoCard width={468} verticalTall accent={TOKENS.orange} badge="FINANCE // BIGDECIMAL" title="Offline ₹ Invoice" delay={20} f={f}>
              <div style={{ backgroundColor: TOKENS.paper, border: `2px solid ${TOKENS.ink}`, borderRadius: 14, padding: 18 }}>
                <div style={{ fontFamily: TOKENS.fontMono, fontSize: 13, fontWeight: 700, color: TOKENS.inkMuted }}>
                  GST 18% • INDIAN GROUPING
                </div>
                <div style={{ marginTop: 10, fontFamily: TOKENS.fontSans, fontSize: 38, fontWeight: 800, fontVariantNumeric: 'tabular-nums' }}>
                  {formattedInv}
                </div>
                <div style={{ marginTop: 12, fontFamily: TOKENS.fontMono, fontSize: 13, fontWeight: 800, color: TOKENS.emerald }}>
                  PDF INVOICE EXPORTED ✓
                </div>
              </div>
            </BentoCard>
          </div>

          {/* Right Column (staggered upward scroll): JSON Diff & RE2/J, Offline QR & Hex, EXIF & Metadata Stripper */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 24, transform: `translateY(${vCol2Y}px)` }}>
            <BentoCard width={468} verticalTall accent={TOKENS.lavender} badge="DEV // O(n)" title="JSON Diff & RE2/J" delay={6} f={f}>
              <div style={{ backgroundColor: '#14161A', color: '#FFF', borderRadius: 14, padding: 18, fontFamily: TOKENS.fontMono, fontSize: 15, lineHeight: 1.65 }}>
                <div style={{ color: '#9CA3AF' }}>- "uploads": "cloud"</div>
                <div style={{ color: TOKENS.emeraldBright, fontWeight: 800 }}>+ "uploads": 0 // LOCAL</div>
                <div style={{ marginTop: 14, padding: '6px 12px', borderRadius: 8, backgroundColor: TOKENS.yellow, color: TOKENS.ink, fontWeight: 800, display: 'inline-block', opacity: 0.65 + regexPulse * 0.35 }}>
                  re2j.match() → LINEAR O(n)
                </div>
              </div>
            </BentoCard>

            <BentoCard width={468} verticalTall accent={TOKENS.mint} badge="CAMERAX & HEX" title="Offline QR & Hex" delay={14} f={f}>
              <div style={{ display: 'flex', gap: 16, alignItems: 'center', marginTop: 8 }}>
                <div
                  style={{
                    width: 112,
                    height: 112,
                    borderRadius: 14,
                    backgroundColor: TOKENS.ink,
                    border: `3px solid ${TOKENS.yellow}`,
                    transform: `scale(${qrScale})`,
                    display: 'grid',
                    gridTemplateColumns: 'repeat(4, 1fr)',
                    gap: 4,
                    padding: 10,
                    flexShrink: 0,
                  }}
                >
                  {[1, 1, 0, 1, 1, 0, 1, 0, 0, 1, 1, 1, 1, 0, 1, 1].map((on, i) => (
                    <div key={i} style={{ backgroundColor: on ? TOKENS.yellow : '#262B34', borderRadius: 3 }} />
                  ))}
                </div>
                <div style={{ fontFamily: TOKENS.fontMono, fontSize: 14, fontWeight: 700, lineHeight: 1.7 }}>
                  <div>25 50 44 46 (%PDF)</div>
                  <div>ENTROPY: 7.91 b/B</div>
                  <div style={{ color: TOKENS.emerald }}>SHA-256 LOCKED ✓</div>
                </div>
              </div>
            </BentoCard>

            <BentoCard width={468} verticalTall accent={TOKENS.cobalt} badge="PRIVACY SCRUB" title="EXIF & Metadata Stripper" delay={24} f={f}>
              <div style={{ backgroundColor: '#14161A', color: '#FFF', borderRadius: 14, padding: 18, fontFamily: TOKENS.fontMono, fontSize: 14.5, lineHeight: 1.7 }}>
                <div>CAMERA: Pixel 9 Pro</div>
                <div style={{ color: exifScrubbed ? TOKENS.emeraldBright : TOKENS.coral, fontWeight: 800 }}>
                  GPS: {exifScrubbed ? '[STRIPPED CLEAN]' : '28.6139° N, 77.2090° E'}
                </div>
                <div style={{ marginTop: 10, color: TOKENS.yellow }}>STATUS: {exifScrubbed ? '0 TAGS REMAIN ✓' : 'WIPING EXIF...'}</div>
              </div>
            </BentoCard>
          </div>
        </div>
      ) : (
        /* 16:9 Full-Frame Staggered 2-Row × 4-Column 3D Bento Grid */
        <div
          style={{
            transformStyle: 'preserve-3d',
            transform: `translate3d(${driftX}px, ${driftY + 24}px, ${-stackIn * 240}px)
              rotateX(${(11 - panDiag * 4) * (1 - stackIn)}deg)
              rotateY(${(-6 + panDiag * 12) * (1 - stackIn)}deg)
              scale(${1.03 * (1 - stackIn * 0.45)})`,
            display: 'flex',
            flexDirection: 'column',
            gap: 26,
            opacity: 1 - stackIn * 0.9,
          }}
        >
          {/* ROW 1 */}
          <div style={{ display: 'flex', gap: 24, transform: `translateX(${row1Shift}px)` }}>
          {/* 1. Draw & Sign PDF */}
          <BentoCard width={cardWidth} accent={TOKENS.coral} badge="PDF STUDIO" title="Draw & Sign PDF" delay={0} f={f}>
            <div style={{ height: 82, backgroundColor: '#FFF', borderRadius: 12, border: `2px solid ${TOKENS.ink}`, display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
              <svg width={260} height={68} viewBox="0 0 266 72">
                <path
                  d={SIG_PATH}
                  fill="none"
                  stroke={TOKENS.ink}
                  strokeWidth="4"
                  strokeLinecap="round"
                  strokeDasharray={sigEvolved.strokeDasharray}
                  strokeDashoffset={sigEvolved.strokeDashoffset}
                />
              </svg>
            </div>
            <div style={{ marginTop: 10, fontFamily: TOKENS.fontMono, fontSize: 12, fontWeight: 800, color: TOKENS.emerald }}>
              VECTOR STAMP EXPORTED ✓
            </div>
          </BentoCard>

          {/* 2. JSON Diff & RE2/J */}
          <BentoCard width={cardWidth} accent={TOKENS.lavender} badge="DEV // O(n)" title="JSON Diff & RE2/J" delay={6} f={f}>
            <div style={{ backgroundColor: '#14161A', color: '#FFF', borderRadius: 12, padding: 12, fontFamily: TOKENS.fontMono, fontSize: 12.5, lineHeight: 1.5 }}>
              <div style={{ color: '#9CA3AF' }}>- "uploads": "cloud"</div>
              <div style={{ color: TOKENS.emeraldBright, fontWeight: 800 }}>+ "uploads": 0 // LOCAL</div>
              <div style={{ marginTop: 6, padding: '2px 8px', borderRadius: 6, backgroundColor: TOKENS.yellow, color: TOKENS.ink, fontWeight: 800, display: 'inline-block', opacity: 0.65 + regexPulse * 0.35 }}>
                re2j.match() → LINEAR O(n)
              </div>
            </div>
          </BentoCard>

          {/* 3. OKLCH & WCAG 2.1 */}
          <BentoCard width={cardWidth} accent={TOKENS.pink} badge="DESIGN TOKENS" title="OKLCH & WCAG 2.1" delay={12} f={f}>
            <div style={{ display: 'flex', gap: 5, height: 68, alignItems: 'flex-end' }}>
              {['#ECFDF5', '#A7F3D0', '#34D399', '#10B981', '#215A44'].map((hex, i) => (
                <div
                  key={hex}
                  style={{
                    flex: 1,
                    height: 58,
                    backgroundColor: hex,
                    border: `2px solid ${TOKENS.ink}`,
                    borderRadius: 7,
                    transform: `rotate(${(i - 2) * 3.5 * fan}deg)`,
                  }}
                />
              ))}
            </div>
            <div style={{ marginTop: 10, display: 'flex', justifyContent: 'space-between', fontFamily: TOKENS.fontMono, fontWeight: 800, fontSize: 12 }}>
              <span>50–950 RAMP</span>
              <span style={{ color: TOKENS.emerald }}>7.92:1 AAA PASS</span>
            </div>
          </BentoCard>

          {/* 4. Offline QR & Hex */}
          <BentoCard width={cardWidth} accent={TOKENS.mint} badge="CAMERAX & HEX" title="Offline QR & Hex" delay={18} f={f}>
            <div style={{ display: 'flex', gap: 12, alignItems: 'center' }}>
              <div
                style={{
                  width: 76,
                  height: 76,
                  borderRadius: 10,
                  backgroundColor: TOKENS.ink,
                  border: `3px solid ${TOKENS.yellow}`,
                  transform: `scale(${qrScale})`,
                  display: 'grid',
                  gridTemplateColumns: 'repeat(4, 1fr)',
                  gap: 3,
                  padding: 8,
                }}
              >
                {[1, 1, 0, 1, 1, 0, 1, 0, 0, 1, 1, 1, 1, 0, 1, 1].map((on, i) => (
                  <div key={i} style={{ backgroundColor: on ? TOKENS.yellow : '#262B34', borderRadius: 2 }} />
                ))}
              </div>
              <div style={{ fontFamily: TOKENS.fontMono, fontSize: 11.5, fontWeight: 700, lineHeight: 1.55 }}>
                <div>25 50 44 46 (%PDF)</div>
                <div>ENTROPY: 7.91 b/B</div>
                <div style={{ color: TOKENS.emerald }}>SHA-256 LOCKED</div>
              </div>
            </div>
          </BentoCard>
        </div>

        {/* ROW 2 */}
        <div style={{ display: 'flex', gap: 24, transform: `translateX(${row2Shift}px)` }}>
          {/* 5. Offline ₹ Invoice */}
          <BentoCard width={cardWidth} accent={TOKENS.orange} badge="FINANCE // BIGDECIMAL" title="Offline ₹ Invoice" delay={10} f={f}>
            <div style={{ backgroundColor: TOKENS.paper, border: `2px solid ${TOKENS.ink}`, borderRadius: 12, padding: 12 }}>
              <div style={{ fontFamily: TOKENS.fontMono, fontSize: 11, fontWeight: 700, color: TOKENS.inkMuted }}>
                GST 18% • INDIAN GROUPING
              </div>
              <div style={{ marginTop: 4, fontFamily: TOKENS.fontSans, fontSize: 30, fontWeight: 800, fontVariantNumeric: 'tabular-nums' }}>
                {formattedInv}
              </div>
              <div style={{ marginTop: 4, fontFamily: TOKENS.fontMono, fontSize: 11, fontWeight: 800, color: TOKENS.emerald }}>
                PDF INVOICE EXPORTED ✓
              </div>
            </div>
          </BentoCard>

          {/* 6. EXIF & Metadata Stripper */}
          <BentoCard width={cardWidth} accent={TOKENS.cobalt} badge="PRIVACY SCRUB" title="EXIF Metadata Strip" delay={16} f={f}>
            <div style={{ backgroundColor: '#14161A', color: '#FFF', borderRadius: 12, padding: 12, fontFamily: TOKENS.fontMono, fontSize: 12, lineHeight: 1.6 }}>
              <div>CAMERA: Pixel 9 Pro</div>
              <div style={{ color: exifScrubbed ? TOKENS.emeraldBright : TOKENS.coral, fontWeight: 800 }}>
                GPS: {exifScrubbed ? '[STRIPPED CLEAN]' : '28.6139° N, 77.2090° E'}
              </div>
              <div style={{ color: TOKENS.yellow }}>STATUS: {exifScrubbed ? '0 TAGS REMAIN' : 'WIPING EXIF...'}</div>
            </div>
          </BentoCard>

          {/* 7. ZipSecurityGuard */}
          <BentoCard width={cardWidth} accent={TOKENS.mint} badge="ARCHIVE SAFETY" title="Safe ZIP Guard" delay={22} f={f}>
            <div style={{ backgroundColor: TOKENS.paper, border: `2px solid ${TOKENS.ink}`, borderRadius: 12, padding: 12, fontFamily: TOKENS.fontMono, fontSize: 12 }}>
              <div style={{ fontWeight: 800 }}>../traversal → BLOCKED</div>
              <div style={{ marginTop: 4, color: TOKENS.emerald, fontWeight: 800 }}>RATIO: 3.2× &lt; BOMB CAP</div>
              <div style={{ marginTop: 8, height: 8, borderRadius: 99, backgroundColor: TOKENS.paperSecondary, overflow: 'hidden' }}>
                <div style={{ width: `${55 + ((f * 1.4) % 45)}%`, height: '100%', backgroundColor: TOKENS.emerald }} />
              </div>
            </div>
          </BentoCard>

          {/* 8. AES-256-GCM File Vault */}
          <BentoCard width={cardWidth} accent={TOKENS.cyan} badge="SECURITY // AES-256" title="AES-256 File Vault" delay={28} f={f}>
            <div style={{ backgroundColor: '#14161A', color: '#FFF', borderRadius: 12, padding: 12, fontFamily: TOKENS.fontMono, fontSize: 12 }}>
              <div style={{ color: TOKENS.cyan, fontWeight: 800 }}>PBKDF2-HMAC-SHA256</div>
              <div style={{ marginTop: 4 }}>vault.wkitenc [SEALED]</div>
              <div style={{ marginTop: 8, padding: '3px 10px', borderRadius: 99, backgroundColor: TOKENS.yellow, color: TOKENS.ink, fontWeight: 800, display: 'inline-block' }}>
                FLAG_SECURE ACTIVE
              </div>
            </div>
          </BentoCard>
        </div>
        </div>
      )}
    </div>
  );
};

const BentoCard: React.FC<{
  width: number;
  verticalTall?: boolean;
  accent: string;
  badge: string;
  title: string;
  delay: number;
  f: number;
  children: React.ReactNode;
}> = ({ width, verticalTall = false, accent, badge, title, delay, f, children }) => {
  const pop = spring({ fps: 60, frame: Math.max(0, f - delay), config: SNAP_SPRING });
  return (
    <div
      style={{
        width,
        minHeight: verticalTall ? 356 : undefined,
        flexShrink: 0,
        backgroundColor: TOKENS.surface,
        border: `3px solid ${TOKENS.ink}`,
        borderRadius: verticalTall ? 26 : 22,
        padding: verticalTall ? 24 : 20,
        boxShadow: `8px 8px 0px ${TOKENS.ink}`,
        transform: `scale(${0.86 + pop * 0.14})`,
        display: 'flex',
        flexDirection: 'column',
        justifyContent: 'space-between',
      }}
    >
      <div>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <span
            style={{
              backgroundColor: accent,
              border: `1.8px solid ${TOKENS.ink}`,
              borderRadius: 99,
              padding: verticalTall ? '4px 13px' : '3px 10px',
              fontFamily: TOKENS.fontMono,
              fontSize: verticalTall ? 13 : 11,
              fontWeight: 800,
            }}
          >
            {badge}
          </span>
          <span style={{ fontFamily: TOKENS.fontMono, fontSize: verticalTall ? 12 : 10.5, fontWeight: 800, color: TOKENS.inkMuted }}>
            LOCAL
          </span>
        </div>
        <div style={{ marginTop: verticalTall ? 12 : 8, marginBottom: verticalTall ? 16 : 12, fontFamily: TOKENS.fontSans, fontSize: verticalTall ? 26 : 23, fontWeight: 800, color: TOKENS.ink }}>
          {title}
        </div>
      </div>
      <div>{children}</div>
    </div>
  );
};
