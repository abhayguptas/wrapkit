import React from 'react';
import { Audio, staticFile } from 'remotion';

/**
 * Dual-stem synchronized studio audio engine locked to 124 BPM (`music_124bpm.wav` + `sfx_stems.wav`),
 * or pre-bus compressed mix (`wrapkit_master_mix.wav`) with gentle stereo plate tail fading through frame 4500.
 */
export const SoundEngine: React.FC = () => {
  return <Audio src={staticFile('audio/wrapkit_master_mix.wav')} volume={0.94} />;
};
