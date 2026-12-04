import React from 'react';
import { useCurrentFrame } from 'remotion';
import { noise2D } from '@remotion/noise';

/**
 * Tactile paper grain & subtle atmospheric light overlay animated organically
 * via @remotion/noise (no frozen static overlays).
 */
export const PaperGrain: React.FC<{
  dark?: boolean;
  opacity?: number;
}> = ({ dark = false, opacity = 0.055 }) => {
  const frame = useCurrentFrame();
  const nx = noise2D('grain-x', frame * 0.17, 1.3) * 22;
  const ny = noise2D('grain-y', 2.7, frame * 0.19) * 22;

  return (
    <div
      style={{
        position: 'absolute',
        inset: -32,
        pointerEvents: 'none',
        opacity,
        transform: `translate3d(${nx}px, ${ny}px, 0)`,
        mixBlendMode: dark ? 'screen' : 'multiply',
        backgroundImage: `radial-gradient(${dark ? 'rgba(255,255,255,0.45)' : 'rgba(17,17,17,0.45)'} 1px, transparent 0),
          radial-gradient(${dark ? 'rgba(255,214,10,0.3)' : 'rgba(17,17,17,0.22)'} 1px, transparent 0)`,
        backgroundSize: '26px 26px, 17px 17px',
        backgroundPosition: '0 0, 9px 11px',
      }}
    />
  );
};
