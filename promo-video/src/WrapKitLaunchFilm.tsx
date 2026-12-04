import React from 'react';
import { AbsoluteFill, Sequence } from 'remotion';
import { FontLoader } from './design/Fonts';
import { SoundEngine } from './audio/SoundEngine';
import { SCENES } from './timing/beatMap';
import { Scene01Chaos } from './scenes/Scene01Chaos';
import { Scene02Brand } from './scenes/Scene02Brand';
import { Scene03Home } from './scenes/Scene03Home';
import { Scene04Polarity } from './scenes/Scene04Polarity';
import { Scene05Bilingual } from './scenes/Scene05Bilingual';
import { Scene06Vault } from './scenes/Scene06Vault';
import { Scene07Media3 } from './scenes/Scene07Media3';
import { Scene08Bento } from './scenes/Scene08Bento';
import { Scene09Rhythm } from './scenes/Scene09Rhythm';
import { Scene10Trust } from './scenes/Scene10Trust';
import { Scene11Finale } from './scenes/Scene11Finale';

/**
 * WrapKit 75-Second (4,500 frames @ 60fps) Studio Kinetic Launch Film.
 * 100% Match-Cut timeline locked to 128 BPM procedural audio stems.
 */
export const WrapKitLaunchFilm: React.FC = () => {
  return (
    <FontLoader>
      <AbsoluteFill style={{ backgroundColor: '#121214' }}>
        <SoundEngine />

        <Sequence from={SCENES.s1Chaos.start} durationInFrames={SCENES.s1Chaos.end - SCENES.s1Chaos.start}>
          <Scene01Chaos />
        </Sequence>

        <Sequence from={SCENES.s2Brand.start} durationInFrames={SCENES.s2Brand.end - SCENES.s2Brand.start}>
          <Scene02Brand />
        </Sequence>

        <Sequence from={SCENES.s3Home.start} durationInFrames={SCENES.s3Home.end - SCENES.s3Home.start}>
          <Scene03Home />
        </Sequence>

        <Sequence from={SCENES.s4Polarity.start} durationInFrames={SCENES.s4Polarity.end - SCENES.s4Polarity.start}>
          <Scene04Polarity />
        </Sequence>

        <Sequence from={SCENES.s5Bilingual.start} durationInFrames={SCENES.s5Bilingual.end - SCENES.s5Bilingual.start}>
          <Scene05Bilingual />
        </Sequence>

        <Sequence from={SCENES.s6Vault.start} durationInFrames={SCENES.s6Vault.end - SCENES.s6Vault.start}>
          <Scene06Vault />
        </Sequence>

        <Sequence from={SCENES.s7Media3.start} durationInFrames={SCENES.s7Media3.end - SCENES.s7Media3.start}>
          <Scene07Media3 />
        </Sequence>

        <Sequence from={SCENES.s8Bento.start} durationInFrames={SCENES.s8Bento.end - SCENES.s8Bento.start}>
          <Scene08Bento />
        </Sequence>

        <Sequence from={SCENES.s9Rhythm.start} durationInFrames={SCENES.s9Rhythm.end - SCENES.s9Rhythm.start}>
          <Scene09Rhythm />
        </Sequence>

        <Sequence from={SCENES.s10Trust.start} durationInFrames={SCENES.s10Trust.end - SCENES.s10Trust.start}>
          <Scene10Trust />
        </Sequence>

        <Sequence from={SCENES.s11Finale.start} durationInFrames={SCENES.s11Finale.end - SCENES.s11Finale.start}>
          <Scene11Finale />
        </Sequence>
      </AbsoluteFill>
    </FontLoader>
  );
};
