import React from 'react';
import { interpolate, spring, useCurrentFrame } from 'remotion';
import { Trail } from '@remotion/motion-blur';
import { noise2D } from '@remotion/noise';
import { EXPO_IN_OUT, EXPO_OUT, SNAP_SPRING, TOKENS } from '../design/tokens';
import { PaperGrain } from '../components/PaperGrain';
import { WrapKitHomeScreen } from '../components/WrapKitHomeScreen';
import { useViewportMode } from '../hooks/useViewportMode';

const SEARCH_RAW = 'pasward';

/**
 * Scene 5 (0:25–0:33 | Frames 1500–1980): Bilingual Studio — English + हिन्दी & Indian Numerals.
 * Fixes from v1 audit:
 * - Zero blank background cards (#3 & #4 contain full populated onboarding UI!)
 * - Clean separation: Language Selection Card NEVER contains "$100,000"; Regional Numerals sit in dedicated Card 2!
 * - Overflow-safe flex-aligned Search Bar (`pasward` -> `पासवर्ड`) with crisp bounds.
 */
export const Scene05Bilingual: React.FC = () => {
  const f = useCurrentFrame();
  const { isVertical } = useViewportMode();

  const driftX = noise2D('s5-dx', f * 0.02, 0.7) * 5;
  const driftY = noise2D('s5-dy', 3.1, f * 0.02) * 5;

  // Card 1 (Language Choice) -> swipes left @ f=75..125 -> Card 2 (Regional Numerals) snaps focus!
  const swipeCards = interpolate(f, [75, 125], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  // Regional numeral progression on beat: 0: Global (1,234), 1: Indian (1,23,456), 2: Native Devanagari (१,२३,४५६)
  const numStage = f < 155 ? 0 : f < 192 ? 1 : 2;
  const numeralFormats = [
    { id: 'western', label: '1,234', sub: 'GLOBAL (WESTERN)' },
    { id: 'indian', label: '1,23,456', sub: 'INDIAN GROUPING' },
    { id: 'native', label: '१,२३,४५६', sub: 'DEVANAGARI SCRIPT' },
  ];

  // Smooth Zoom into Hinglish Search + Hindi Studio UI + HarfBuzz PDF Card (f=215..242)
  const focusSearch = interpolate(f, [215, 242], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  const typedChars = Math.min(SEARCH_RAW.length, Math.max(0, Math.floor(((f - 242) / 60) * 16)));
  const translitActive = f >= 292;
  const isHindiFlipped = f >= 316;
  const pdfStampPop = spring({ fps: 60, frame: Math.max(0, f - 296), config: SNAP_SPRING });

  const whip = interpolate(f, [456, 480], [0, 1], {
    easing: EXPO_IN_OUT,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

  return (
    <div
      style={{
        width: '100%',
        height: '100%',
        backgroundColor: TOKENS.paper,
        position: 'relative',
        overflow: 'hidden',
        perspective: 1400,
      }}
    >
      <PaperGrain opacity={0.07} />

      <div
        style={{
          width: '100%',
          height: '100%',
          position: 'relative',
          transform: `translate3d(${driftX - whip * 1950}px, ${driftY}px, 0) scaleX(${1 + whip * 0.45})`,
          transformOrigin: 'right center',
        }}
      >
        {/* Phase A: Populated 4-Card Onboarding Carousel */}
        {focusSearch < 0.98 && (
          <div
            style={{
              position: 'absolute',
              inset: 0,
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              opacity: 1 - focusSearch,
              transform: `scale(${1 + focusSearch * 0.25})`,
              transformStyle: 'preserve-3d',
            }}
          >
            {/* Card 3 in rear DOF (Populated Studio Showcase Card — NOT blank!) */}
            <div
              style={{
                position: 'absolute',
                width: isVertical ? 400 : 460,
                padding: 28,
                borderRadius: 28,
                backgroundColor: TOKENS.surface,
                border: `2.5px solid ${TOKENS.ink}`,
                filter: 'blur(2.5px)',
                opacity: 0.55,
                transform: `translate3d(${isVertical ? 210 : 440}px, 28px, -210px) rotateY(-16deg)`,
              }}
            >
              <div style={{ fontFamily: TOKENS.fontMono, fontSize: 12, fontWeight: 800, color: TOKENS.cobalt }}>
                ALL-IN-ONE STUDIO
              </div>
              <div style={{ marginTop: 8, fontFamily: TOKENS.fontSans, fontSize: 28, fontWeight: 800 }}>
                139 Tools Across 12 Studios
              </div>
              <div style={{ marginTop: 14, display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
                {['PDF Sign', 'Images', 'Dev RE2/J', 'Security Vault'].map((x) => (
                  <div
                    key={x}
                    style={{
                      padding: '10px 12px',
                      borderRadius: 12,
                      backgroundColor: TOKENS.paper,
                      border: `1.5px solid ${TOKENS.ink}`,
                      fontFamily: TOKENS.fontSans,
                      fontWeight: 700,
                      fontSize: 15,
                    }}
                  >
                    {x}
                  </div>
                ))}
              </div>
            </div>

            {/* Card 1: Clean Language Selector ONLY (no currency/numeral clutter) */}
            <div
              style={{
                position: 'absolute',
                width: isVertical ? 880 : 540,
                padding: isVertical ? 46 : 36,
                borderRadius: 28,
                backgroundColor: TOKENS.surface,
                border: `3px solid ${TOKENS.ink}`,
                boxShadow: `12px 12px 0px ${TOKENS.ink}`,
                transform: `translate3d(${-swipeCards * (isVertical ? 840 : 530)}px, 0, ${-swipeCards * 190}px) rotateY(${swipeCards * 18}deg)`,
                opacity: interpolate(swipeCards, [0, 0.9], [1, 0.42]),
                filter: `blur(${swipeCards * 2.5}px)`,
              }}
            >
              <div style={{ fontFamily: TOKENS.fontMono, fontSize: isVertical ? 17 : 13, fontWeight: 800, color: TOKENS.emerald }}>
                STEP 01 // LANGUAGE
              </div>
              <div style={{ marginTop: 10, fontFamily: TOKENS.fontSans, fontSize: isVertical ? 52 : 38, fontWeight: 800, color: TOKENS.ink }}>
                Choose Your Language
              </div>
              <div style={{ marginTop: isVertical ? 28 : 20, display: 'flex', flexDirection: 'column', gap: isVertical ? 18 : 12 }}>
                <div
                  style={{
                    padding: isVertical ? '22px 26px' : '16px 20px',
                    borderRadius: 18,
                    backgroundColor: TOKENS.paper,
                    border: `2px solid ${TOKENS.ink}`,
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                  }}
                >
                  <div>
                    <div style={{ fontFamily: TOKENS.fontSans, fontWeight: 800, fontSize: isVertical ? 30 : 22 }}>English</div>
                    <div style={{ fontFamily: TOKENS.fontMono, fontSize: isVertical ? 15 : 12, color: TOKENS.inkMuted }}>GLOBAL • LTR SCRIPT</div>
                  </div>
                </div>
                <div
                  style={{
                    padding: isVertical ? '22px 26px' : '16px 20px',
                    borderRadius: 18,
                    backgroundColor: TOKENS.yellow,
                    border: `2.5px solid ${TOKENS.ink}`,
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                  }}
                >
                  <div>
                    <div style={{ fontFamily: TOKENS.fontHindi, fontWeight: 800, fontSize: isVertical ? 34 : 26 }}>हिन्दी</div>
                    <div style={{ fontFamily: TOKENS.fontHindi, fontSize: isVertical ? 17 : 13, fontWeight: 700 }}>भारत • देवनागरी लिपि</div>
                  </div>
                  <div
                    style={{
                      width: isVertical ? 42 : 32,
                      height: isVertical ? 42 : 32,
                      borderRadius: 99,
                      backgroundColor: TOKENS.emerald,
                      color: '#FFF',
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      fontWeight: 800,
                      fontSize: isVertical ? 22 : 16,
                    }}
                  >
                    ✓
                  </div>
                </div>
              </div>
            </div>

            {/* Card 2: Dedicated Regional Numerals Card */}
            <div
              style={{
                position: 'absolute',
                width: isVertical ? 880 : 600,
                padding: isVertical ? 46 : 36,
                borderRadius: 28,
                backgroundColor: TOKENS.surface,
                border: `3px solid ${TOKENS.ink}`,
                boxShadow: `12px 12px 0px ${TOKENS.ink}`,
                transform: `translate3d(${(1 - swipeCards) * (isVertical ? 840 : 490)}px, 0, ${(1 - swipeCards) * -180}px) rotateY(${(1 - swipeCards) * -16}deg)`,
                opacity: interpolate(swipeCards, [0.1, 0.85], [0.45, 1], { extrapolateLeft: 'clamp', extrapolateRight: 'clamp' }),
                filter: `blur(${(1 - swipeCards) * 2.5}px)`,
              }}
            >
              <div style={{ fontFamily: TOKENS.fontMono, fontSize: isVertical ? 17 : 13, fontWeight: 800, color: TOKENS.emerald }}>
                STEP 02 // REGIONAL NUMERALS
              </div>
              <div style={{ marginTop: 8, fontFamily: TOKENS.fontHindi, fontSize: isVertical ? 54 : 40, fontWeight: 800, color: TOKENS.ink, lineHeight: 1.2 }}>
                भारतीय व देवनागरी अंक
              </div>

              {/* Animated Slot-Machine Regional Digit Selector */}
              <div style={{ marginTop: 22, display: 'flex', flexDirection: 'column', gap: isVertical ? 16 : 12 }}>
                {numeralFormats.map((item, idx) => {
                  const active = idx === numStage;
                  return (
                    <div
                      key={item.id}
                      style={{
                        padding: isVertical ? '20px 26px' : '16px 20px',
                        borderRadius: 16,
                        backgroundColor: active ? TOKENS.ink : TOKENS.paper,
                        color: active ? TOKENS.yellow : TOKENS.ink,
                        border: `2.5px solid ${TOKENS.ink}`,
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        transform: `scale(${active ? 1.03 : 0.98})`,
                      }}
                    >
                      <div style={{ fontFamily: TOKENS.fontHindi, fontSize: isVertical ? 40 : 30, fontWeight: 800 }}>
                        {item.label}
                      </div>
                      <div style={{ fontFamily: TOKENS.fontMono, fontSize: isVertical ? 16 : 13, fontWeight: 800, opacity: 0.9 }}>
                        {item.sub}
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          </div>
        )}

        {/* Phase B: Overflow-Safe Flex Hinglish Search + Hindi Studio + HarfBuzz PDF */}
        {focusSearch > 0.04 && (
          <div
            style={{
              position: 'absolute',
              inset: 0,
              opacity: focusSearch,
              display: 'flex',
              flexDirection: isVertical ? 'column' : 'row',
              alignItems: 'center',
              justifyContent: 'center',
              gap: isVertical ? 28 : 56,
              padding: isVertical ? '72px 64px' : '0 88px',
            }}
          >
            {/* Compact Interactive Onboarding Summary Card at top of 9:16 Vertical Stack */}
            {isVertical && (
              <div
                style={{
                  width: 920,
                  backgroundColor: TOKENS.surface,
                  border: `3px solid ${TOKENS.ink}`,
                  borderRadius: 20,
                  padding: '16px 24px',
                  boxShadow: `7px 7px 0px ${TOKENS.ink}`,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  gap: 16,
                }}
              >
                <div style={{ display: 'flex', alignItems: 'center', gap: 14 }}>
                  <span
                    style={{
                      backgroundColor: TOKENS.yellow,
                      border: `2px solid ${TOKENS.ink}`,
                      borderRadius: 12,
                      padding: '8px 16px',
                      fontFamily: TOKENS.fontHindi,
                      fontWeight: 800,
                      fontSize: 22,
                    }}
                  >
                    हिन्दी ✓
                  </span>
                  <span style={{ fontFamily: TOKENS.fontSans, fontWeight: 700, fontSize: 18, color: TOKENS.inkMuted }}>
                    vs English
                  </span>
                </div>
                <div
                  style={{
                    backgroundColor: TOKENS.ink,
                    color: TOKENS.yellow,
                    borderRadius: 12,
                    padding: '8px 18px',
                    fontFamily: TOKENS.fontHindi,
                    fontWeight: 800,
                    fontSize: 20,
                  }}
                >
                  अंक: १,२३,४५६ • भारतीय
                </div>
              </div>
            )}

            <div style={{ width: isVertical ? 920 : 730, display: 'flex', flexDirection: 'column', gap: isVertical ? 28 : 22 }}>
              {/* Overflow-Safe Search Pill Container */}
              <div
                style={{
                  backgroundColor: TOKENS.surface,
                  border: `3px solid ${TOKENS.ink}`,
                  borderRadius: 22,
                  padding: isVertical ? '18px 26px' : '22px 26px',
                  boxShadow: `8px 8px 0px ${TOKENS.ink}`,
                  overflow: 'hidden',
                }}
              >
                <div style={{ fontFamily: TOKENS.fontMono, fontSize: 13, fontWeight: 800, color: TOKENS.inkMuted }}>
                  OFFLINE HINGLISH TRANSLITERATION // IndicTransliterator
                </div>
                <div
                  style={{
                    marginTop: 12,
                    display: 'flex',
                    flexWrap: 'wrap',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    gap: 14,
                    width: '100%',
                    overflow: 'hidden',
                  }}
                >
                  <span
                    style={{
                      fontFamily: TOKENS.fontHindi,
                      fontSize: isVertical ? 34 : 36,
                      fontWeight: 800,
                      color: TOKENS.ink,
                      whiteSpace: 'nowrap',
                      flexShrink: 0,
                    }}
                  >
                    {translitActive ? 'पासवर्ड' : SEARCH_RAW.slice(0, typedChars)}
                  </span>
                  <div
                    style={{
                      padding: '8px 16px',
                      borderRadius: 99,
                      backgroundColor: translitActive ? TOKENS.yellow : TOKENS.paperSecondary,
                      border: `2px solid ${TOKENS.ink}`,
                      fontFamily: TOKENS.fontHindi,
                      fontWeight: 800,
                      fontSize: isVertical ? 16 : 15,
                      whiteSpace: 'nowrap',
                      overflow: 'hidden',
                      textOverflow: 'ellipsis',
                      maxWidth: '64%',
                    }}
                  >
                    {translitActive ? '→ पासवर्ड जनरेटर ✓' : 'Skeleton: psvrd'}
                  </div>
                </div>
              </div>

              {/* HarfBuzz PDF Stamp Card */}
              <div
                style={{
                  backgroundColor: TOKENS.surface,
                  border: `3px solid ${TOKENS.ink}`,
                  borderRadius: 22,
                  padding: isVertical ? '18px 26px' : '22px 26px',
                  boxShadow: `8px 8px 0px ${TOKENS.emerald}`,
                  transform: `scale(${pdfStampPop})`,
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <span style={{ fontFamily: TOKENS.fontMono, fontWeight: 800, fontSize: 13, color: TOKENS.emerald }}>
                    HARFBUZZ PDF XOBJECT STAMP // ZERO TOFU
                  </span>
                  <span style={{ backgroundColor: TOKENS.coral, border: `1.5px solid ${TOKENS.ink}`, borderRadius: 8, padding: '2px 10px', fontWeight: 800, fontSize: 12 }}>
                    PDF
                  </span>
                </div>
                <div style={{ marginTop: 10, fontFamily: TOKENS.fontHindi, fontWeight: 800, fontSize: isVertical ? 36 : 34, color: TOKENS.ink }}>
                  गोपनीय • ₹ १,२३,४५६
                </div>
                <div style={{ marginTop: 4, fontFamily: TOKENS.fontHindi, fontSize: isVertical ? 18 : 16, fontWeight: 600, color: TOKENS.inkMuted }}>
                  रैपकिट स्टूडियो — 100% ऑफ़लाइन हिंदी चालान व वॉटरमार्क
                </div>
              </div>
            </div>

            {/* Right / Bottom Stack: 58% Viewport Height Hindi Studio Phone Preview in 9:16 */}
            {isVertical ? (
              <div style={{ width: 528, height: 1114, flexShrink: 0 }}>
                <div
                  style={{
                    width: 432,
                    borderRadius: 40,
                    padding: 6,
                    backgroundColor: '#586070',
                    border: `4px solid ${TOKENS.ink}`,
                    boxShadow: `14px 14px 0px ${TOKENS.ink}`,
                    transform: 'scale(1.2215)',
                    transformOrigin: 'top left',
                  }}
                >
                  <div style={{ borderRadius: 34, overflow: 'hidden' }}>
                    <WrapKitHomeScreen theme="light" lang={isHindiFlipped ? 'hi' : 'en'} ledPulse={0.85 + Math.sin(f * 0.16) * 0.22} />
                  </div>
                </div>
              </div>
            ) : (
              <div
                style={{
                  borderRadius: 40,
                  padding: 6,
                  backgroundColor: '#586070',
                  border: `4px solid ${TOKENS.ink}`,
                  boxShadow: `14px 14px 0px ${TOKENS.ink}`,
                  transform: 'scale(0.86)',
                }}
              >
                <div style={{ borderRadius: 34, overflow: 'hidden' }}>
                  <WrapKitHomeScreen theme="light" lang={isHindiFlipped ? 'hi' : 'en'} ledPulse={0.85 + Math.sin(f * 0.16) * 0.22} />
                </div>
              </div>
            )}
          </div>
        )}
      </div>

      {whip > 0.05 && (
        <Trail layers={4} lagInFrames={0.4} trailOpacity={0.4}>
          <div
            style={{
              position: 'absolute',
              inset: 0,
              backgroundColor: '#0B0B0D',
              transform: `translateX(${(1 - whip) * 100}%)`,
              zIndex: 40,
            }}
          />
        </Trail>
      )}
    </div>
  );
};
