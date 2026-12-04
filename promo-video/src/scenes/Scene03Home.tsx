import React from 'react';
import { interpolate, spring, useCurrentFrame } from 'remotion';
import { evolvePath } from '@remotion/paths';
import { EXPO_IN_OUT, EXPO_OUT, SNAP_SPRING, TOKENS } from '../design/tokens';
import { PaperGrain } from '../components/PaperGrain';
import { Phone3DRig } from '../components/Phone3DRig';
import { WrapKitHomeScreen } from '../components/WrapKitHomeScreen';
import { useViewportMode } from '../hooks/useViewportMode';

const LEADER_PATHS_16X9 = [
  'M 1290 258 L 1160 258 L 1038 292', // 0 Network Permissions -> AppBar pill
  'M 1290 540 L 1180 540 L 1038 488', // Magic-Byte Sniffer -> Yellow Dropzone
  'M 1290 815 L 1170 815 L 1038 665', // AES-256 Vault -> Stat strip
];

const LEADER_PATHS_9X16 = [
  'M 206 232 L 206 318 L 352 436', // Card 1 -> Left shoulder / AppBar
  'M 540 232 L 540 404',           // Card 2 -> Top drop / status bridge
  'M 874 232 L 874 318 L 728 436', // Card 3 -> Right shoulder / security badge
];

/**
 * Scene 3 (0:12–0:19 | Frames 720–1140): 3D Phone & Live File Drop.
 * Extruded 3D phone orbits 24deg -> 6deg. Cursor taps Choose File, drops `contract_scan.pdf`,
 * activates `MagicByteSniffer` (`PDF 1.7 • 4.2 MB • LOCAL`), counters roll 0->139 simultaneously,
 * and 3 animated SVG leader lines connect callouts straight to active phone UI regions.
 */
export const Scene03Home: React.FC = () => {
  const f = useCurrentFrame();
  const { isVertical } = useViewportMode();

  const entry = interpolate(f, [0, 56], [0, 1], {
    easing: EXPO_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const orbitShift = interpolate(f, [56, 390], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  // Orbit smoothly from 38deg -> 6deg right on screen (no bottom off-screen jump at 0:12!)
  const rotY = ((38 * (1 - entry) + 6 * (1 - orbitShift * 0.45) - 4 * orbitShift) * Math.PI) / 180;
  const rotX = ((-8 * (1 - entry) + 2) * Math.PI) / 180;
  const posY = (1 - entry) * -0.52 + (isVertical ? -0.26 : 0);
  const posX = (isVertical ? 0 : -0.82) + (1 - entry) * 0.45;
  const rigScale = (isVertical ? 0.795 : 1) * (0.86 + entry * 0.14);

  // Interactive Cursor Storytelling:
  // Glides cleanly onto Choose File button (118, 388) -> taps @ f=176 -> drops contract_scan.pdf @ f=215..250 -> MagicByteSniffer pops @ f=250
  const cursorAppear = interpolate(f, [106, 128], [0, 1], { extrapolateLeft: 'clamp', extrapolateRight: 'clamp' });
  const cursorGlide = interpolate(f, [110, 160], [0, 1], {
    easing: EXPO_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const cursorHoverDrop = interpolate(f, [215, 255], [0, 1], {
    easing: EXPO_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const cursorX = interpolate(cursorGlide, [0, 1], [295, 118]) + cursorHoverDrop * 92;
  const cursorY = interpolate(cursorGlide, [0, 1], [540, 386]) - cursorHoverDrop * 26;
  const chooseTap = f >= 170 && f <= 186 ? Math.sin(((f - 170) / 16) * Math.PI) : 0;

  const fileDropProg = interpolate(f, [215, 250], [0, 1], {
    easing: EXPO_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const snifferPop = spring({ fps: 60, frame: Math.max(0, f - 250), config: SNAP_SPRING });

  const odoProg = interpolate(f, [60, 260], [0, 1], {
    easing: EXPO_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const toolsVal = Math.round(139 * odoProg);
  const catVal = Math.round(12 * odoProg);
  const dropBounce = spring({ fps: 60, frame: Math.max(0, f - 38), config: SNAP_SPRING });

  // Match-Cut Out (396..420 -> global 1116..1140)
  const themePillZoom = interpolate(f, [388, 412], [0, 1], {
    easing: EXPO_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });
  const shockwave = interpolate(f, [405, 420], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  const badgeCards = [
    { title: '0 Network Permissions', sub: 'Manifest blocked at build time', y: 205, delay: 75 },
    { title: 'Magic-Byte Sniffer', sub: 'Detects PDF 1.7 • 4.2 MB locally', y: 485, delay: 235 },
    { title: 'AES-256 Ephemeral Vault', sub: 'Per-job Keystore temp wipe', y: 760, delay: 145 },
  ];

  return (
    <div
      style={{
        width: '100%',
        height: '100%',
        backgroundColor: TOKENS.paper,
        position: 'relative',
        overflow: 'hidden',
      }}
    >
      <PaperGrain opacity={0.07} />

      <Phone3DRig
        rotX={rotX}
        rotY={rotY}
        posX={posX}
        posY={posY}
        posZ={isVertical ? 0 : 0.4}
        rigScale={rigScale}
        glareSweep={orbitShift}
        screenContent={
          <WrapKitHomeScreen
            theme="light"
            lang="en"
            ledPulse={0.85 + Math.sin(f * 0.16) * 0.22}
            toolsCount={toolsVal}
            categoriesCount={catVal}
            uploadsCount={0}
            choosePressed={chooseTap}
            dropzoneBounce={0.92 + dropBounce * 0.08}
            droppedFile={{
              name: 'contract_scan.pdf',
              progress: fileDropProg,
              xOffset: (1 - fileDropProg) * -80,
              yOffset: (1 - fileDropProg) * 32,
            }}
            snifferBadge={{
              label: 'PDF 1.7 • 4.2 MB • LOCAL',
              progress: snifferPop,
            }}
            cursorPos={{
              x: cursorX,
              y: cursorY,
              visible: cursorAppear > 0.1 && f < 340,
              tapping: chooseTap > 0.25,
            }}
          />
        }
      />

      {/* Animated SVG Leader Lines connecting Callouts -> Active Phone Regions (both 16:9 & 9:16) */}
      <svg
        width={isVertical ? '1080' : '1920'}
        height={isVertical ? '1920' : '1080'}
        viewBox={isVertical ? '0 0 1080 1920' : '0 0 1920 1080'}
        style={{ position: 'absolute', inset: 0, pointerEvents: 'none', zIndex: 11, opacity: 1 - shockwave }}
      >
        {(isVertical ? LEADER_PATHS_9X16 : LEADER_PATHS_16X9).map((d, i) => {
          const p = interpolate(f, [badgeCards[i].delay + 12, badgeCards[i].delay + 40], [0, 1], {
            easing: EXPO_OUT,
            extrapolateLeft: 'clamp',
            extrapolateRight: 'clamp',
          });
          const evolved = evolvePath(p, d);
          return (
            <g key={d}>
              <path
                d={d}
                fill="none"
                stroke={TOKENS.ink}
                strokeWidth="3.2"
                strokeDasharray={evolved.strokeDasharray}
                strokeDashoffset={evolved.strokeDashoffset}
              />
              {p > 0.9 && (
                <circle
                  cx={Number(d.split(' ').slice(-2)[0])}
                  cy={Number(d.split(' ').slice(-1)[0])}
                  r="7.5"
                  fill={TOKENS.yellow}
                  stroke={TOKENS.ink}
                  strokeWidth="3"
                />
              )}
            </g>
          );
        })}
      </svg>

      {/* Callout Badges */}
      {isVertical ? (
        <div
          style={{
            position: 'absolute',
            top: 86,
            left: 44,
            right: 44,
            height: 146,
            display: 'grid',
            gridTemplateColumns: 'repeat(3, 1fr)',
            gap: 12,
            alignItems: 'stretch',
            zIndex: 20,
          }}
        >
          {badgeCards.map((c) => {
            const pop = spring({ fps: 60, frame: Math.max(0, f - c.delay), config: SNAP_SPRING });
            return (
              <div
                key={c.title}
                style={{
                  padding: '14px 16px',
                  backgroundColor: TOKENS.surface,
                  border: `2.5px solid ${TOKENS.ink}`,
                  borderRadius: 16,
                  boxShadow: `5px 5px 0px ${TOKENS.ink}`,
                  transform: `scale(${pop * (1 - shockwave * 0.2)})`,
                  opacity: pop * (1 - shockwave),
                  display: 'flex',
                  flexDirection: 'column',
                  justifyContent: 'center',
                }}
              >
                <div style={{ fontFamily: TOKENS.fontSans, fontWeight: 800, fontSize: 18.5, lineHeight: 1.15, color: TOKENS.ink }}>
                  {c.title}
                </div>
                <div style={{ marginTop: 6, fontFamily: TOKENS.fontMono, fontSize: 12, color: TOKENS.inkMuted, fontWeight: 700, lineHeight: 1.3 }}>
                  {c.sub}
                </div>
              </div>
            );
          })}
        </div>
      ) : (
        badgeCards.map((c, idx) => {
          const pop = spring({ fps: 60, frame: Math.max(0, f - c.delay), config: SNAP_SPRING });
          const floatY = Math.sin((f + idx * 24) * 0.045) * 6;
          return (
            <div
              key={c.title}
              style={{
                position: 'absolute',
                left: 1290,
                top: c.y,
                width: 470,
                padding: '18px 22px',
                backgroundColor: TOKENS.surface,
                border: `2.5px solid ${TOKENS.ink}`,
                borderRadius: 16,
                boxShadow: `6px 6px 0px ${TOKENS.ink}`,
                transform: `translateY(${floatY}px) scale(${pop * (1 - shockwave * 0.2)})`,
                opacity: pop * (1 - shockwave),
                zIndex: 12,
              }}
            >
              <div style={{ fontFamily: TOKENS.fontSans, fontWeight: 800, fontSize: 22, color: TOKENS.ink }}>
                {c.title}
              </div>
              <div style={{ marginTop: 4, fontFamily: TOKENS.fontMono, fontSize: 14, color: TOKENS.inkMuted, fontWeight: 700 }}>
                {c.sub}
              </div>
            </div>
          );
        })
      )}

      {/* Match-Cut Floating Theme Switcher -> Radial Shockwave */}
      {themePillZoom > 0.02 && (
        <div
          style={{
            position: 'absolute',
            left: '50%',
            top: '50%',
            transform: `translate(-50%, -50%) scale(${0.5 + themePillZoom * 0.65})`,
            opacity: themePillZoom,
            backgroundColor: TOKENS.surface,
            border: `3px solid ${TOKENS.ink}`,
            borderRadius: 99,
            padding: '12px 16px',
            display: 'flex',
            gap: 10,
            boxShadow: `8px 8px 0px ${TOKENS.ink}`,
            zIndex: 25,
          }}
        >
          {['Daylight Paper', 'Obsidian Dark', 'Pure AMOLED'].map((label) => {
            const active = label === 'Obsidian Dark';
            return (
              <div
                key={label}
                style={{
                  padding: '10px 20px',
                  borderRadius: 99,
                  backgroundColor: active ? TOKENS.obsidian : 'transparent',
                  color: active ? TOKENS.yellow : TOKENS.ink,
                  border: active ? `2px solid ${TOKENS.yellow}` : '1.5px solid transparent',
                  fontFamily: TOKENS.fontSans,
                  fontWeight: 800,
                  fontSize: 18,
                }}
              >
                {label}
              </div>
            );
          })}
        </div>
      )}

      {shockwave > 0.01 && (
        <div
          style={{
            position: 'absolute',
            left: '50%',
            top: '50%',
            width: 100,
            height: 100,
            marginLeft: -50,
            marginTop: -50,
            borderRadius: '50%',
            backgroundColor: TOKENS.obsidian,
            border: `6px solid ${TOKENS.yellow}`,
            transform: `scale(${shockwave * 32})`,
            zIndex: 35,
          }}
        />
      )}
    </div>
  );
};
