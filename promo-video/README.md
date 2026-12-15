# WrapKit Launch Film

A 75-second kinetic motion-graphics launch film for WrapKit, built
with Remotion v4, React, TypeScript, and Three.js.

## Video Formats

Both compositions run at 60 FPS with a duration of 75 seconds
(4,500 frames).

| Format | Resolution | Aspect Ratio | Composition ID |
| --- | --- | --- | --- |
| Landscape | 1920×1080 | 16:9 | `WrapKitLaunch16x9` |
| Vertical | 1080×1920 | 9:16 | `WrapKitLaunch9x16` |

## Prerequisites

* **Node.js and npm** — local setup and preview verified with Node.js v22.17.0 and npm v11.19.0.
* **Web browser** — for previewing the film in Remotion Studio.

Android Studio is not required.

## Getting Started

From the root of the WrapKit repository:

```sh
cd promo-video
npm ci
```

Generate the audio assets:

```sh
npm run synth:audio
```

Start Remotion Studio:

```sh
npm run studio
```

Open the local URL printed in the terminal to preview either
composition.

> [!NOTE]
> Generate the audio assets before previewing or rendering
> individual compositions. The film uses
> `public/audio/wrapkit_master_mix.wav`, which is generated
> by `npm run synth:audio`.

## Available Scripts

The following scripts are defined in [`package.json`](package.json).
Run them from the `promo-video/` directory.

| Command | Description |
| --- | --- |
| `npm run studio` | Starts Remotion Studio for interactive preview. |
| `npm run synth:audio` | Generates the background music, sound effects, and master audio mix. |
| `npm run render:landscape` | Renders the 1920×1080 landscape composition. |
| `npm run render:vertical` | Renders the 1080×1920 vertical composition. |
| `npm run render:all` | Generates audio, then renders the landscape and vertical compositions sequentially. |

## Rendering

To render both video formats, including audio generation:

```sh
npm run render:all
```

To render individual compositions, generate the audio assets first
if they are not already present:

```sh
npm run synth:audio
```

### Landscape (16:9)

```sh
npm run render:landscape
```

**Output:** `out/wrapkit-launch-1080p.mp4`

### Vertical (9:16)

```sh
npm run render:vertical
```

**Output:** `out/wrapkit-launch-vertical.mp4`

### Renderer Configuration

The settings in [`remotion.config.ts`](remotion.config.ts) configure:

* JPEG format for rendered frames.
* JPEG quality of 95.
* Overwriting existing render outputs.
* ANGLE as the Chromium OpenGL renderer.

Both render scripts also specify the following options in
[`package.json`](package.json):

| Option | Value |
| --- | --- |
| Video codec | H.264 |
| CRF | 16 |
| Pixel format | `yuv420p` |
| Graphics backend | `angle` |
| Rendering concurrency | 6 |

## Project Structure

* **[`src/`](src/)** — Video compositions, scenes, reusable components, design tokens, audio integration, and timing definitions.
* **[`scripts/`](scripts/)** — Procedural audio generation.
* **[`public/`](public/)** — Static assets, including fonts and generated audio.
* **`out/`** — Generated MP4 video files.

### Generated Audio

The [`generateAudio.mjs`](scripts/generateAudio.mjs) script generates
three 75-second, 48 kHz, 16-bit stereo WAV files in `public/audio/`:

| File | Description |
| --- | --- |
| `music_124bpm.wav` | Background music at 124 BPM. |
| `sfx_stems.wav` | Sound effects generated from timing cues. |
| `wrapkit_master_mix.wav` | Combined music and sound effects used by the film. |