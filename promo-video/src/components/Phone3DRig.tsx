import React, { useMemo } from 'react';
import { Html, RoundedBox } from '@react-three/drei';
import { ThreeCanvas } from '@remotion/three';
import { noise2D } from '@remotion/noise';
import * as THREE from 'three';
import { useCurrentFrame, useVideoConfig } from 'remotion';
import { TOKENS } from '../design/tokens';

export interface Phone3DRigProps {
  /** Rotation in radians around Y, X, Z axes */
  rotY: number;
  rotX: number;
  rotZ?: number;
  /** World translation */
  posX?: number;
  posY?: number;
  posZ?: number;
  /** Chassis finish polarity */
  amoledGlow?: boolean;
  darkChassis?: boolean;
  /** Live screen React element mounted inside bezel glass */
  screenContent: React.ReactNode;
  /** Optional custom glare offset multiplier (0..1) */
  glareSweep?: number;
  /** Optional uniform 3D scale multiplier (e.g. 0.795 for 68% height in 9:16) */
  rigScale?: number;
}

/**
 * True extruded 3D Android hardware rig (@remotion/three) with:
 * - Chamfered 14px+ extruded brushed metallic mid-frame & antenna bands
 * - Rear matte glass camera island + lenses (for 180°/360° barrel rolls)
 * - Soft ambient floor contact shadow plane
 * - Zero blank background floating boxes
 * - Dynamic specular glass reflection across live <Html transform> OLED display
 */
export const Phone3DRig: React.FC<Phone3DRigProps> = ({
  rotY,
  rotX,
  rotZ = 0,
  posX = 0,
  posY = 0,
  posZ = 0,
  amoledGlow = false,
  darkChassis = false,
  screenContent,
  glareSweep,
  rigScale = 1,
}) => {
  const { width, height } = useVideoConfig();
  const frame = useCurrentFrame();

  // Continuous Zero-Freeze micro-drift (+/- 6px equiv translate, +/- 0.6deg Z)
  const driftPosX = noise2D('rig-px', frame * 0.018, 1.1) * 0.045;
  const driftPosY = noise2D('rig-py', 3.4, frame * 0.018) * 0.045;
  const driftRotZ = (noise2D('rig-rz', frame * 0.016, 7.2) * 0.6 * Math.PI) / 180;
  const driftRotY = (noise2D('rig-ry', 5.1, frame * 0.016) * 0.9 * Math.PI) / 180;

  const normY = Math.atan2(Math.sin(rotY), Math.cos(rotY));
  const frontVisible = Math.cos(normY) > 0.04;

  // Compute soft floor contact shadow texture procedurally once
  const shadowTexture = useMemo(() => {
    const canvas = document.createElement('canvas');
    canvas.width = 256;
    canvas.height = 128;
    const ctx = canvas.getContext('2d');
    if (ctx) {
      const grad = ctx.createRadialGradient(128, 64, 12, 128, 64, 122);
      grad.addColorStop(0, 'rgba(10, 12, 16, 0.44)');
      grad.addColorStop(0.55, 'rgba(10, 12, 16, 0.18)');
      grad.addColorStop(1, 'rgba(10, 12, 16, 0)');
      ctx.fillStyle = grad;
      ctx.fillRect(0, 0, 256, 128);
    }
    const tex = new THREE.CanvasTexture(canvas);
    tex.needsUpdate = true;
    return tex;
  }, []);

  const bodyShape = useMemo(() => {
    const w = 2.22;
    const h = 4.66;
    const r = 0.25;
    const s = new THREE.Shape();
    s.moveTo(-w / 2 + r, -h / 2);
    s.lineTo(w / 2 - r, -h / 2);
    s.quadraticCurveTo(w / 2, -h / 2, w / 2, -h / 2 + r);
    s.lineTo(w / 2, h / 2 - r);
    s.quadraticCurveTo(w / 2, h / 2, w / 2 - r, h / 2);
    s.lineTo(-w / 2 + r, h / 2);
    s.quadraticCurveTo(-w / 2, h / 2, -w / 2, h / 2 - r);
    s.lineTo(-w / 2, -h / 2 + r);
    s.quadraticCurveTo(-w / 2, -h / 2, -w / 2 + r, -h / 2);
    return s;
  }, []);

  const extrudeSettings = useMemo(
    () => ({
      depth: 0.28, // True chunky extruded side wall visible in 3D orbit
      bevelEnabled: true,
      bevelSegments: 5,
      steps: 1,
      bevelSize: 0.042,
      bevelThickness: 0.042,
    }),
    [],
  );

  const railColor = amoledGlow ? '#272A34' : darkChassis ? '#363C4A' : '#586070';
  const backColor = amoledGlow ? '#08090C' : darkChassis ? '#161920' : '#242933';

  // Specular glass highlight travel percentage across screen (-40% .. +140%)
  const sweepPos =
    glareSweep !== undefined
      ? -40 + glareSweep * 180
      : 35 + Math.sin(rotY * 2.2 + frame * 0.03) * 65;

  return (
    <ThreeCanvas
      width={width}
      height={height}
      camera={{ position: [0, 0, 7.6], fov: 40 }}
      style={{ position: 'absolute', inset: 0 }}
    >
      <ambientLight intensity={0.72} />
      <directionalLight position={[6, 7, 7]} intensity={2.1} color="#FFFDF5" />
      <directionalLight position={[-6, -3, 5]} intensity={1.25} color={amoledGlow ? '#FFD60A' : '#C8D8FF'} />
      <pointLight position={[0, 4.5, -5]} intensity={1.7} color="#FFD60A" />

      {/* Grounded Soft Ambient Contact Shadow */}
      <mesh position={[posX + driftPosX, posY - 2.68 * rigScale, posZ]} rotation={[-Math.PI / 2, 0, 0]}>
        <planeGeometry args={[3.8 * rigScale, 1.9 * rigScale]} />
        <meshBasicMaterial map={shadowTexture} transparent opacity={amoledGlow ? 0.28 : 0.88} depthWrite={false} />
      </mesh>

      {/* Main Sculpted Extruded 3D Phone Assembly */}
      <group
        position={[posX + driftPosX, posY + driftPosY, posZ]}
        rotation={[rotX, rotY + driftRotY, rotZ + driftRotZ]}
        scale={[rigScale, rigScale, rigScale]}
      >
        {/* Brushed Metallic Side Mid-Frame */}
        <mesh position={[0, 0, -0.14]}>
          <extrudeGeometry args={[bodyShape, extrudeSettings]} />
          <meshStandardMaterial color={railColor} roughness={0.22} metalness={0.88} />
        </mesh>

        {/* Matte Back Glass Plate */}
        <RoundedBox args={[2.16, 4.58, 0.03]} radius={0.21} position={[0, 0, -0.17]}>
          <meshStandardMaterial color={backColor} roughness={0.38} metalness={0.42} />
        </RoundedBox>

        {/* Subtle Brushed Side Rim Highlight Lines */}
        <RoundedBox args={[2.28, 4.7, 0.04]} radius={0.23} position={[0, 0, 0.02]}>
          <meshStandardMaterial color={amoledGlow ? '#FFD60A' : '#8A94A6'} roughness={0.2} metalness={0.92} transparent opacity={amoledGlow ? 0.55 : 0.28} />
        </RoundedBox>

        {/* Tactile Hardware Buttons */}
        <RoundedBox args={[0.05, 0.46, 0.09]} radius={0.015} position={[1.17, 0.72, 0]}>
          <meshStandardMaterial color={TOKENS.yellow} roughness={0.24} metalness={0.75} />
        </RoundedBox>
        <RoundedBox args={[0.045, 0.9, 0.085]} radius={0.015} position={[1.17, -0.1, 0]}>
          <meshStandardMaterial color="#4A5260" roughness={0.25} metalness={0.85} />
        </RoundedBox>

        {/* Front Glass Bezel Housing */}
        <RoundedBox args={[2.08, 4.5, 0.025]} radius={0.2} position={[0, 0, 0.175]}>
          <meshStandardMaterial color="#090A0D" roughness={0.14} metalness={0.18} />
        </RoundedBox>

        {/* Rear Camera Bar Visor & Optics */}
        <RoundedBox args={[2.06, 1.04, 0.11]} radius={0.18} position={[0, 1.38, -0.22]}>
          <meshStandardMaterial color="#0D0F14" roughness={0.18} metalness={0.92} />
        </RoundedBox>
        <mesh position={[-0.54, 1.38, -0.28]} rotation={[Math.PI / 2, 0, 0]}>
          <cylinderGeometry args={[0.19, 0.19, 0.05, 32]} />
          <meshStandardMaterial color="#050608" roughness={0.06} metalness={0.96} />
        </mesh>
        <mesh position={[0.0, 1.38, -0.28]} rotation={[Math.PI / 2, 0, 0]}>
          <cylinderGeometry args={[0.19, 0.19, 0.05, 32]} />
          <meshStandardMaterial color="#050608" roughness={0.06} metalness={0.96} />
        </mesh>
        <mesh position={[0.58, 1.38, -0.275]} rotation={[Math.PI / 2, 0, 0]}>
          <cylinderGeometry args={[0.07, 0.07, 0.04, 24]} />
          <meshStandardMaterial color={TOKENS.yellow} emissive={TOKENS.yellow} emissiveIntensity={0.42} />
        </mesh>

        {/* Embedded High-DPI Interactive Screen + Sweeping Glass Specular Glare */}
        {frontVisible && (
          <Html
            transform
            position={[0, 0, 0.192]}
            distanceFactor={2.02}
            style={{
              width: 412,
              height: 892,
              borderRadius: 34,
              overflow: 'hidden',
              pointerEvents: 'none',
              position: 'relative',
            }}
          >
            <div style={{ position: 'relative', width: '100%', height: '100%' }}>
              {screenContent}
              {/* Dynamic Specular Glass Reflection Sheen */}
              <div
                style={{
                  position: 'absolute',
                  inset: 0,
                  background: `linear-gradient(118deg, transparent ${sweepPos - 18}%, rgba(255,255,255,0.16) ${sweepPos}%, rgba(255,255,255,0.03) ${sweepPos + 14}%, transparent ${sweepPos + 24}%)`,
                  pointerEvents: 'none',
                  zIndex: 50,
                }}
              />
            </div>
          </Html>
        )}
      </group>
    </ThreeCanvas>
  );
};
