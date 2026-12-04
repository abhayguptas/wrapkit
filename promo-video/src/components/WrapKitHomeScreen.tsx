import React from 'react';
import { CATEGORIES_12, TOKENS } from '../design/tokens';
import { WrapKitMark } from './WrapKitMark';

export type ScreenThemeMode = 'light' | 'obsidian' | 'amoled';
export type ScreenLanguageMode = 'en' | 'hi';

export interface WrapKitHomeScreenProps {
  theme?: ScreenThemeMode;
  lang?: ScreenLanguageMode;
  toolsCount?: number;
  categoriesCount?: number;
  uploadsCount?: number;
  scrollY?: number;
  choosePressed?: number;
  pastePressed?: number;
  cursorPos?: { x: number; y: number; visible: boolean; tapping?: boolean };
  dropzoneBounce?: number;
  /** Animated dropped file chip on dropzone */
  droppedFile?: { name: string; progress: number; xOffset?: number; yOffset?: number };
  /** MagicByteSniffer pill snapping after file drops */
  snifferBadge?: { label: string; progress: number };
  /** LED pulse scale passed from Remotion parent context */
  ledPulse?: number;
}

/**
 * Pixel-accurate interactive reconstruction of WrapKit Home screen with
 * top camera punch-hole, pulsing local status LED, live file drop chip,
 * and `MagicByteSniffer` verification tag.
 */
export const WrapKitHomeScreen: React.FC<WrapKitHomeScreenProps> = ({
  theme = 'light',
  lang = 'en',
  toolsCount = 139,
  categoriesCount = 12,
  uploadsCount = 0,
  scrollY = 0,
  choosePressed = 0,
  pastePressed = 0,
  cursorPos,
  dropzoneBounce = 1,
  droppedFile,
  snifferBadge,
  ledPulse = 1,
}) => {
  const ledScale = ledPulse;

  const isDark = theme !== 'light';
  const palette =
    theme === 'amoled'
      ? {
          bg: TOKENS.amoled,
          surface: '#0C0E11',
          stroke: '#FFFFFF',
          ink: '#FFFFFF',
          inkSub: '#A1A6B3',
          shadowColor: TOKENS.yellow,
        }
      : theme === 'obsidian'
      ? {
          bg: TOKENS.obsidian,
          surface: TOKENS.obsidianSurface,
          stroke: '#F4F1EA',
          ink: '#F4F1EA',
          inkSub: '#D4CFC4',
          shadowColor: '#000000',
        }
      : {
          bg: TOKENS.paper,
          surface: TOKENS.surface,
          stroke: TOKENS.ink,
          ink: TOKENS.ink,
          inkSub: TOKENS.inkMuted,
          shadowColor: TOKENS.ink,
        };

  const isHi = lang === 'hi';
  const fontBody = isHi ? TOKENS.fontHindi : TOKENS.fontSans;
  const borderWidth = theme === 'amoled' ? 1.6 : 2;

  return (
    <div
      style={{
        width: 412,
        height: 892,
        backgroundColor: palette.bg,
        color: palette.ink,
        fontFamily: fontBody,
        display: 'flex',
        flexDirection: 'column',
        position: 'relative',
        overflow: 'hidden',
        userSelect: 'none',
      }}
    >
      {/* Top Status Bar with Centered Punch-Hole Front Camera */}
      <div
        style={{
          height: 36,
          padding: '10px 20px 0',
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          fontSize: 12,
          fontFamily: TOKENS.fontMono,
          fontWeight: 700,
          color: palette.inkSub,
          backgroundColor: palette.bg,
          position: 'relative',
          zIndex: 8,
          flexShrink: 0,
        }}
      >
        <span>9:41</span>
        {/* Realistic Android Camera Punch-Hole */}
        <div
          style={{
            position: 'absolute',
            left: '50%',
            top: 9,
            width: 14,
            height: 14,
            marginLeft: -7,
            borderRadius: 99,
            backgroundColor: '#050608',
            border: '2px solid #252A33',
            boxShadow: 'inset 0 0 4px rgba(100,150,255,0.45)',
          }}
        />
        <span style={{ letterSpacing: 1 }}>5G • 100%</span>
      </div>

      {/* App Bar */}
      <div
        style={{
          padding: '10px 18px',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          borderBottom: `${borderWidth}px solid ${palette.stroke}`,
          backgroundColor: palette.bg,
          zIndex: 8,
          flexShrink: 0,
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
          <WrapKitMark size={30} strokeColor={isDark ? '#F4F1EA' : TOKENS.ink} />
          <span
            style={{
              fontWeight: 800,
              fontSize: 18,
              letterSpacing: 0.6,
              fontFamily: TOKENS.fontSans,
            }}
          >
            WRAPKIT
          </span>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
          <div
            style={{
              padding: '5px 10px',
              borderRadius: 99,
              border: `1.5px solid ${palette.stroke}`,
              backgroundColor: palette.surface,
              fontSize: 10.5,
              fontFamily: isHi ? TOKENS.fontHindi : TOKENS.fontMono,
              fontWeight: 700,
              display: 'flex',
              alignItems: 'center',
              gap: 6,
            }}
          >
            <span
              style={{
                width: 7,
                height: 7,
                borderRadius: 99,
                backgroundColor: TOKENS.emeraldBright,
                transform: `scale(${ledScale})`,
                boxShadow: '0 0 6px rgba(43, 212, 141, 0.8)',
              }}
            />
            {isHi ? 'ऑफ़लाइन · 0 अपलोड' : 'LOCAL · 0 UPLOADS'}
          </div>
          <div
            style={{
              width: 32,
              height: 32,
              borderRadius: 10,
              border: `1.5px solid ${palette.stroke}`,
              backgroundColor: palette.surface,
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            <svg width={15} height={15} viewBox="0 0 24 24" fill="none">
              <circle cx="11" cy="11" r="7" stroke={palette.ink} strokeWidth="2.4" />
              <path d="M16.5 16.5L21 21" stroke={palette.ink} strokeWidth="2.4" strokeLinecap="round" />
            </svg>
          </div>
        </div>
      </div>

      {/* Main Scrollable Content clipped cleanly below App Bar */}
      <div style={{ flex: 1, overflow: 'hidden', position: 'relative' }}>
        <div
          style={{
            padding: '16px 18px 80px',
            transform: `translateY(${scrollY}px)`,
            display: 'flex',
            flexDirection: 'column',
            gap: 14,
          }}
        >
          {/* Hero Typographic Lockup */}
          <div>
            <div
              style={{
                fontSize: isHi ? 25 : 27,
                fontWeight: 800,
                lineHeight: 1.15,
                letterSpacing: isHi ? 0 : -0.7,
              }}
            >
              {isHi ? 'हर ज़रूरी टूल।' : 'EVERYTHING YOU NEED.'}
            </div>
            <div
              style={{
                marginTop: 7,
                display: 'inline-block',
                backgroundColor: TOKENS.yellow,
                color: TOKENS.ink,
                border: `2px solid ${TOKENS.ink}`,
                borderRadius: 10,
                padding: '4px 12px',
                fontSize: isHi ? 21 : 22,
                fontWeight: 800,
                lineHeight: 1.2,
                boxShadow: `3px 3px 0px ${palette.shadowColor}`,
              }}
            >
              {isHi ? 'आपके डिवाइस पर।' : 'ON YOUR DEVICE.'}
            </div>
            <div
              style={{
                marginTop: 8,
                fontSize: 12.5,
                color: palette.inkSub,
                fontWeight: 600,
              }}
            >
              {isHi
                ? 'कोई नेटवर्क अनुमति नहीं। कोई अपलोड नहीं। पूरा प्रोसेसिंग डिवाइस पर।'
                : 'No network permission. No uploads. Local processing.'}
            </div>
          </div>

          {/* Diagonal Striped Universal Drop Card */}
          <div
            style={{
              position: 'relative',
              transform: `scale(${dropzoneBounce})`,
              backgroundColor: TOKENS.yellow,
              color: TOKENS.ink,
              border: `2px solid ${TOKENS.ink}`,
              borderRadius: 18,
              padding: 16,
              boxShadow: `4px 4px 0px ${palette.shadowColor}`,
              backgroundImage:
                'repeating-linear-gradient(-45deg, rgba(255,255,255,0.18) 0px, rgba(255,255,255,0.18) 12px, transparent 12px, transparent 24px)',
            }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <div
                style={{
                  width: 36,
                  height: 36,
                  borderRadius: 10,
                  backgroundColor: TOKENS.surface,
                  border: `2px solid ${TOKENS.ink}`,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  fontSize: 20,
                  fontWeight: 800,
                }}
              >
                +
              </div>
              <div
                style={{
                  backgroundColor: TOKENS.surface,
                  border: `1.5px solid ${TOKENS.ink}`,
                  borderRadius: 99,
                  padding: '3px 10px',
                  fontSize: 10.5,
                  fontFamily: isHi ? TOKENS.fontHindi : TOKENS.fontMono,
                  fontWeight: 800,
                }}
              >
                {isHi ? 'यूनिवर्सल ड्रॉप' : 'UNIVERSAL DROP'}
              </div>
            </div>

            <div
              style={{
                marginTop: 12,
                fontSize: 19,
                fontWeight: 800,
                letterSpacing: isHi ? 0 : -0.3,
              }}
            >
              {isHi ? 'कोई भी फ़ाइल चुनें या शेयर करें' : 'PICK OR SHARE ANYTHING'}
            </div>
            <div style={{ marginTop: 4, fontSize: 11.5, lineHeight: 1.4, fontWeight: 600 }}>
              {isHi
                ? 'WrapKit मैजिक बाइट्स पहचानकर ऑफ़लाइन टूल सुझाता है।'
                : 'Share from any app or pick locally. Magic bytes match tools.'}
            </div>

            {/* File Format Pills */}
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 5, marginTop: 10 }}>
              {['IMAGE', 'PDF', 'ZIP', 'CSV', 'JSON', 'TEXT', 'VIDEO'].map((fmt) => (
                <span
                  key={fmt}
                  style={{
                    backgroundColor: TOKENS.surface,
                    border: `1.5px solid ${TOKENS.ink}`,
                    borderRadius: 6,
                    padding: '2px 7px',
                    fontSize: 9.5,
                    fontFamily: TOKENS.fontMono,
                    fontWeight: 800,
                  }}
                >
                  {fmt}
                </span>
              ))}
            </div>

            {/* Live Dropped File Chip + MagicByteSniffer Match */}
            {droppedFile && droppedFile.progress > 0.02 && (
              <div
                style={{
                  marginTop: 10,
                  padding: '8px 11px',
                  borderRadius: 11,
                  backgroundColor: TOKENS.surface,
                  border: `2px solid ${TOKENS.ink}`,
                  boxShadow: `3px 3px 0px ${TOKENS.ink}`,
                  transform: `translate(${droppedFile.xOffset ?? 0}px, ${droppedFile.yOffset ?? 0}px) scale(${droppedFile.progress})`,
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                }}
              >
                <div style={{ display: 'flex', alignItems: 'center', gap: 7 }}>
                  <span
                    style={{
                      backgroundColor: TOKENS.coral,
                      border: `1.5px solid ${TOKENS.ink}`,
                      borderRadius: 6,
                      padding: '1px 6px',
                      fontFamily: TOKENS.fontMono,
                      fontWeight: 800,
                      fontSize: 10,
                    }}
                  >
                    PDF
                  </span>
                  <span style={{ fontFamily: TOKENS.fontMono, fontWeight: 800, fontSize: 11.5 }}>
                    {droppedFile.name}
                  </span>
                </div>
                {snifferBadge && snifferBadge.progress > 0.05 && (
                  <span
                    style={{
                      transform: `scale(${snifferBadge.progress})`,
                      backgroundColor: TOKENS.emerald,
                      color: '#FFFFFF',
                      borderRadius: 99,
                      padding: '2px 8px',
                      fontFamily: TOKENS.fontMono,
                      fontWeight: 800,
                      fontSize: 9.2,
                    }}
                  >
                    {snifferBadge.label}
                  </span>
                )}
              </div>
            )}

            {/* Interactive CTA Pair with Live Shadow Depression */}
            <div style={{ display: 'flex', gap: 10, marginTop: 12 }}>
              <div
                style={{
                  flex: 1,
                  backgroundColor: TOKENS.ink,
                  color: '#FFFFFF',
                  border: `2px solid ${TOKENS.ink}`,
                  borderRadius: 12,
                  padding: '10px 12px',
                  textAlign: 'center',
                  fontWeight: 800,
                  fontSize: 13,
                  transform: `translate(${choosePressed * 3}px, ${choosePressed * 3}px)`,
                  boxShadow: `${(1 - choosePressed) * 3}px ${(1 - choosePressed) * 3}px 0px #FFFDF9`,
                }}
              >
                {isHi ? 'फ़ाइल चुनें' : 'Choose File'}
              </div>
              <div
                style={{
                  flex: 1,
                  backgroundColor: TOKENS.surface,
                  color: TOKENS.ink,
                  border: `2px solid ${TOKENS.ink}`,
                  borderRadius: 12,
                  padding: '10px 12px',
                  textAlign: 'center',
                  fontWeight: 800,
                  fontSize: 13,
                  transform: `translate(${pastePressed * 3}px, ${pastePressed * 3}px)`,
                  boxShadow: `${(1 - pastePressed) * 3}px ${(1 - pastePressed) * 3}px 0px ${TOKENS.ink}`,
                }}
              >
                {isHi ? 'पेस्ट करें' : 'Paste'}
              </div>
            </div>
          </div>

          {/* 3-Column Metric Counter Strip */}
          <div style={{ display: 'flex', gap: 8 }}>
            {[
              { label: isHi ? 'सक्रिय टूल' : 'ACTIVE TOOLS', val: toolsCount },
              { label: isHi ? 'श्रेणियाँ' : 'CATEGORIES', val: categoriesCount },
              { label: isHi ? 'नेटवर्क' : 'UPLOADS', val: uploadsCount },
            ].map((stat) => (
              <div
                key={stat.label}
                style={{
                  flex: 1,
                  backgroundColor: palette.surface,
                  border: `${borderWidth}px solid ${palette.stroke}`,
                  borderRadius: 14,
                  padding: '10px 11px',
                  boxShadow: theme === 'amoled' ? 'none' : `3px 3px 0px ${palette.shadowColor}`,
                }}
              >
                <div
                  style={{
                    fontSize: 9.5,
                    fontWeight: 800,
                    color: palette.inkSub,
                    fontFamily: isHi ? TOKENS.fontHindi : TOKENS.fontMono,
                  }}
                >
                  {stat.label}
                </div>
                <div
                  style={{
                    marginTop: 2,
                    fontSize: 25,
                    fontWeight: 800,
                    fontFamily: TOKENS.fontSans,
                    fontVariantNumeric: 'tabular-nums',
                  }}
                >
                  {stat.val}
                </div>
              </div>
            ))}
          </div>

          {/* Categories 2x2 Preview */}
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
            {CATEGORIES_12.slice(0, 4).map((cat) => (
              <div
                key={cat.id}
                style={{
                  backgroundColor: palette.surface,
                  border: `${borderWidth}px solid ${palette.stroke}`,
                  borderRadius: 14,
                  padding: 11,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                }}
              >
                <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                  <div
                    style={{
                      width: 28,
                      height: 28,
                      borderRadius: 8,
                      backgroundColor: cat.hex,
                      border: `1.8px solid ${TOKENS.ink}`,
                    }}
                  />
                  <span style={{ fontWeight: 800, fontSize: 13 }}>{cat.title}</span>
                </div>
                <span
                  style={{
                    fontSize: 11,
                    fontFamily: TOKENS.fontMono,
                    fontWeight: 700,
                    color: palette.inkSub,
                  }}
                >
                  {cat.count}
                </span>
              </div>
            ))}
          </div>
        </div>
      </div>

      {/* Bottom Navigation Bar */}
      <div
        style={{
          position: 'absolute',
          bottom: 0,
          left: 0,
          right: 0,
          height: 68,
          backgroundColor: palette.bg,
          borderTop: `${borderWidth}px solid ${palette.stroke}`,
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-around',
          padding: '0 8px 6px',
          zIndex: 8,
        }}
      >
        {[
          { label: isHi ? 'होम' : 'Home', active: true },
          { label: isHi ? 'टूल' : 'Tools', active: false },
          { label: isHi ? 'हाल के' : 'Recent', active: false },
          { label: isHi ? 'सेटिंग्स' : 'Settings', active: false },
        ].map((nav) => (
          <div
            key={nav.label}
            style={{
              display: 'flex',
              flexDirection: 'column',
              alignItems: 'center',
              gap: 3,
            }}
          >
            <div
              style={{
                padding: '4px 18px',
                borderRadius: 99,
                backgroundColor: nav.active ? TOKENS.yellow : 'transparent',
                color: nav.active ? TOKENS.ink : palette.inkSub,
                fontWeight: 800,
                fontSize: 11,
              }}
            >
              ●
            </div>
            <span
              style={{
                fontSize: 11,
                fontWeight: nav.active ? 800 : 600,
                color: nav.active ? palette.ink : palette.inkSub,
              }}
            >
              {nav.label}
            </span>
          </div>
        ))}
      </div>

      {/* Interactive Touch-Cursor Ring */}
      {cursorPos?.visible && (
        <div
          style={{
            position: 'absolute',
            left: cursorPos.x - 19,
            top: cursorPos.y - 19,
            width: 38,
            height: 38,
            borderRadius: 99,
            border: `3px solid ${TOKENS.ink}`,
            backgroundColor: cursorPos.tapping
              ? 'rgba(255, 214, 10, 0.78)'
              : 'rgba(255, 255, 255, 0.65)',
            transform: `scale(${cursorPos.tapping ? 0.78 : 1})`,
            boxShadow: '0 4px 16px rgba(0,0,0,0.34)',
            zIndex: 30,
          }}
        />
      )}
    </div>
  );
};
