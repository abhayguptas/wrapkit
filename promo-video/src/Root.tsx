import React from 'react';
import { Composition } from 'remotion';
import { FILM_FPS, FILM_TOTAL_FRAMES } from './timing/beatMap';
import { WrapKitLaunchFilm } from './WrapKitLaunchFilm';

export const RemotionRoot: React.FC = () => {
  return (
    <>
      <Composition
        id="WrapKitLaunch16x9"
        component={WrapKitLaunchFilm}
        durationInFrames={FILM_TOTAL_FRAMES}
        fps={FILM_FPS}
        width={1920}
        height={1080}
      />
      <Composition
        id="WrapKitLaunch9x16"
        component={WrapKitLaunchFilm}
        durationInFrames={FILM_TOTAL_FRAMES}
        fps={FILM_FPS}
        width={1080}
        height={1920}
      />
    </>
  );
};
