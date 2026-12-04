import React from 'react';
import { evolvePath } from '@remotion/paths';
import { TOKENS } from '../design/tokens';

const CHECK_PATH = 'M 63 32 L 73 42 L 89 22';

export interface WrapKitMarkProps {
  size?: number;
  checkProgress?: number;
  frameProgress?: number;
  strokeColor?: string;
  /** Optional corner scatter factor (0 = locked cleanly in 2x2 grid, 1 = blown outward) */
  scatter?: number;
}

/**
 * Animated SVG reconstruction of WrapKit's exact 4-tile bento mark:
 * Cobalt (#4D6FFF), Coral (#FF6B5E), Mint (#5CE1A3), and lifted Amber (#FFD84D) with stroke checkmark.
 */
export const WrapKitMark: React.FC<WrapKitMarkProps> = ({
  size = 112,
  checkProgress = 1,
  frameProgress = 1,
  strokeColor = TOKENS.inkCompose,
  scatter = 0,
}) => {
  const evolved = evolvePath(Math.max(0, Math.min(1, checkProgress)), CHECK_PATH);

  const tlOff = { x: -scatter * 260, y: -scatter * 210, r: -scatter * 24 };
  const trOff = { x: scatter * 260, y: -scatter * 230, r: scatter * 28 };
  const blOff = { x: -scatter * 250, y: scatter * 210, r: scatter * 20 };
  const brOff = { x: scatter * 260, y: scatter * 220, r: -scatter * 22 };

  return (
    <svg
      width={size}
      height={size}
      viewBox="-8 -8 124 124"
      style={{ overflow: 'visible', display: 'block' }}
    >
      {/* Optional outer snap card housing */}
      {frameProgress > 0.02 && (
        <g style={{ opacity: frameProgress }}>
          <rect
            x={-2}
            y={-2}
            width={112}
            height={112}
            rx={22}
            fill="transparent"
            stroke="none"
          />
        </g>
      )}

      {/* Top-Left: Cobalt */}
      <g transform={`translate(${tlOff.x} ${tlOff.y}) rotate(${tlOff.r} 25 25)`}>
        <rect
          x={4}
          y={4}
          width={46}
          height={46}
          rx={12}
          fill={TOKENS.cobalt}
          stroke={strokeColor}
          strokeWidth={4.5}
        />
      </g>

      {/* Bottom-Left: Coral */}
      <g transform={`translate(${blOff.x} ${blOff.y}) rotate(${blOff.r} 25 79)`}>
        <rect
          x={4}
          y={58}
          width={46}
          height={46}
          rx={12}
          fill={TOKENS.coral}
          stroke={strokeColor}
          strokeWidth={4.5}
        />
      </g>

      {/* Bottom-Right: Mint */}
      <g transform={`translate(${brOff.x} ${brOff.y}) rotate(${brOff.r} 79 79)`}>
        <rect
          x={58}
          y={58}
          width={46}
          height={46}
          rx={12}
          fill={TOKENS.mint}
          stroke={strokeColor}
          strokeWidth={4.5}
        />
      </g>

      {/* Top-Right: Slightly lifted Yellow Badge + Animated Checkmark */}
      <g transform={`translate(${trOff.x + 2} ${trOff.y - 2}) rotate(${trOff.r} 81 27)`}>
        <rect
          x={58}
          y={4}
          width={46}
          height={46}
          rx={12}
          fill={TOKENS.yellowCompose}
          stroke={strokeColor}
          strokeWidth={4.5}
        />
        {checkProgress > 0.01 && (
          <path
            d={CHECK_PATH}
            fill="none"
            stroke={TOKENS.inkCompose}
            strokeWidth={5.2}
            strokeLinecap="round"
            strokeLinejoin="round"
            strokeDasharray={evolved.strokeDasharray}
            strokeDashoffset={evolved.strokeDashoffset}
          />
        )}
      </g>
    </svg>
  );
};
