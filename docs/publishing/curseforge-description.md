# Celerant Boombox

![Celerant Boombox](https://cdn.jsdelivr.net/gh/westernbear/celerant_boombox@9044d004f7abc096ef0d05844560830297d2ba2a/docs/social-preview.png)

**Multi-camera cinematic recording, VRM acting tracks, an in-game timeline editor, and fixed-rate PNG/MP4 export for Minecraft 26.3 — built for Celerant avatars on Fabric and NeoForge.**

Celerant Boombox is a client-side cinematic studio addon for [Celerant](https://www.curseforge.com/minecraft/mc-mods/celerant). It records and replays camera paths, VRM expressions, humanoid poses, IK, VMD motion, audio and client-observed world state, lets you edit everything in a Flashback-style timeline editor, preview live in-game, and export framed, graded, subtitled videos with `ffmpeg`.

> **Works without Celerant for camera recording, editing, preview and export.** Install Celerant with a loaded VRM avatar to drive expressions, poses, IK and spring-bone physics on the avatar.

## Gallery

### Timeline & camera inspector
![Timeline editor with a camera key selected](https://cdn.jsdelivr.net/gh/westernbear/celerant_boombox@9044d004f7abc096ef0d05844560830297d2ba2a/docs/gallery/01-timeline-camera.png)

### Expression inspector
![Expression key inspector](https://cdn.jsdelivr.net/gh/westernbear/celerant_boombox@9044d004f7abc096ef0d05844560830297d2ba2a/docs/gallery/02-expression-inspector.png)

### Project browser
![Project browser overlay](https://cdn.jsdelivr.net/gh/westernbear/celerant_boombox@9044d004f7abc096ef0d05844560830297d2ba2a/docs/gallery/03-project-browser.png)

### Zoomed playback preview
![Zoomed timeline during preview playback](https://cdn.jsdelivr.net/gh/westernbear/celerant_boombox@9044d004f7abc096ef0d05844560830297d2ba2a/docs/gallery/04-playback-zoomed.png)

### Wide end shot
![Wide camera view with the final key selected](https://cdn.jsdelivr.net/gh/westernbear/celerant_boombox@9044d004f7abc096ef0d05844560830297d2ba2a/docs/gallery/05-wide-end-key.png)

### Live preview with the loaded Shino VRM avatar
![Live playback preview of the loaded Shino VRM avatar waving on the cherry plaza](https://cdn.jsdelivr.net/gh/westernbear/celerant_boombox@9044d004f7abc096ef0d05844560830297d2ba2a/docs/gallery/06-avatar-preview-wave.png)

### Live preview — finale pose
![Live playback preview of the loaded Shino VRM avatar during the finale](https://cdn.jsdelivr.net/gh/westernbear/celerant_boombox@9044d004f7abc096ef0d05844560830297d2ba2a/docs/gallery/07-avatar-preview-wide.png)

### Neon Blossom dance music video (rendered in-game with Boombox)
![Still frame from the Neon Blossom dance music video](https://cdn.jsdelivr.net/gh/westernbear/celerant_boombox@9044d004f7abc096ef0d05844560830297d2ba2a/docs/gallery/08-neon-blossom-mv.png)

### Magic MV — 202s in-game lyric music video
![Magic MV title card rendered in-game with Boombox](https://cdn.jsdelivr.net/gh/westernbear/celerant_boombox@9044d004f7abc096ef0d05844560830297d2ba2a/docs/gallery/09-magic-mv.png)

### Magic MV — final chorus
![Magic MV final chorus rendered in-game with Boombox](https://cdn.jsdelivr.net/gh/westernbear/celerant_boombox@9044d004f7abc096ef0d05844560830297d2ba2a/docs/gallery/10-magic-mv-climax.png)

## Example productions

### Magic MV — 202s lyric music video

A full-length 3:22 (202 s), 16:9, 30 fps lyric music video rendered in-game with Boombox, following the shot timing,
palette script, section structure and kinetic typography of the "Magic" (Kahze x Red Rob) Official Anime Music Video:
118 hard cuts on the reference's cut timestamps, eight themed block alcoves, 29 camera tracks with per-shot moves and
handheld shake, per-shot focus pulls, custom pose acting, layered expressions with blinks and lip-sync vowels, styled
script/kinetic subtitle cues, title and end cards, the credited Furina V1 VRM by Madoka-Senpai (Genshin Impact fan model), and an original CC0 synthesised soundtrack (`assets/mv/`). The
reference's copyrighted music, lyrics and anime footage are not bundled; see the GitHub README for the shot-by-shot
analysis and production notes.

### Neon Blossom — 22.5s dance music video

A 22.5s dance music video produced entirely with Celerant Boombox's timeline, VRM acting, audio and ffmpeg export
pipeline using the CC0 Sendagaya Shino VRM and CC0 music bundled in `assets/mv/`.

## Features

### Cinematic camera system
- Time-aware cubic Hermite camera paths with wrapped yaw and roll
- Named multi-camera tracks with per-camera modifiers
- Shot track with hard cuts and eased blends
- Follow and look-at targets: acting player, `entity:<uuid>`, `nearest[:radius]`, `type:<id>[:radius]`, or absolute world waypoints
- Optional stateful exponential damping for follow/look-at
- Deterministic handheld and decaying impact camera shake
- Extended easings: `linear`, `ease_in`, `ease_out`, `ease_in_out`, `step`, `sine_in_out`, `expo_in_out`, `back_out`, `bounce_out`, `elastic_out`

### VRM acting & motion
- **Layered expressions** with timed duration and fade envelopes
  - Celerant 1.3.4+ runtime applies full expression mixes with VRM 1.0 `isBinary`, `overrideMouth`, `overrideBlink` and `overrideLookAt` rules
  - Older Celerant builds fall back to the strongest active expression
- **Humanoid pose gestures**: `idle`, `wave`, `bow`, `cheer`, `point`, `think`, `dramatic`, `dance`, procedural motion loops, and custom per-bone Euler deltas
- **Procedural ragdoll** animation: impulse-driven stumble that settles into a limp pose while spring bones simulate hair/cloth
- **Two-bone IK** for hands and feet toward world-space targets, calibrated from the actual Celerant avatar skeleton profile (`skeletonProfile()`) with an approximate fallback when Celerant is absent
- **Head/neck aim IK** toward the active cinematic camera
- **VMD import**: MikuMikuDance `.vmd` camera, morph and bone keyframes, including per-channel Bezier interpolation curves and bone local translation/root motion
- **Spring-bone physics control** during captures, restored afterwards

### Timeline editor
- Press `F6` (or run `/boombox editor`) in-game
- Zoomable/scrollable timeline with CAMERA, EXPR, SHOT tracks
- Drag keyframes to retime, scrub, play/pause/loop, seek with keyboard, undo/redo (`Ctrl+Z` / `Ctrl+Y`)
- Inspector for camera keys, expressions and shots
- Rule-of-thirds / safe-area guides (`G`)
- Project browser, `+ Cam` snapshot from live view, `+ Expr`, `+ Shot`, Save/New/Open/Export buttons

### Post effects & rendering
- Real depth-buffer depth-of-field bokeh driven by an eased focus track
- FXAA anti-aliasing
- Screen-space ray-marched ambient occlusion
- Screen-space ray-marched reflections from the depth buffer
- Colour grading, vignette, film grain, fades
- Subtitle cues with preview overlay and ASS burn-in
- Aspect presets (`source`, `16:9`, `9:16`, `1:1`, `4:3`, `21:9`), output size, pad/crop fit
- Temporal supersampling (`x1..x8`) for motion-blur-style output
- Project time dilation (`0.1x..4.0x`) with audio tempo following
- Optional client world/entity freeze during export
- Batch render queue for saved projects
- Nested subsequence timelines with start/speed remapping and camera override
- Fixed-rate PNG capture + automatic `cinematic.mp4` encoding via `ffmpeg`

### Audio, subtitles & world clips
- Audio bed under `boombox/audio/` with offset and volume
- Live preview for WAV; MP3/OGG/FLAC decoded and cached with `ffmpeg`
- WAV lip-sync generator for VRM 1.0 (`aa/ih/ou/ee/oh`) or 0.x (`a/i/u/e/o`) vowels
- Subtitle/title cues with per-cue styling (font, scale, colour, bold/italic, fade) for kinetic lyric/title cards
- Markers that fire chat messages during playback
- **World clip recording/replay**: captures client-observed entity transforms and block changes at 20 Hz, replays them with the timeline during preview/export, seeks backwards, and restores the live world when playback stops

## Compatibility

| Component | Requirement |
|---|---|
| Minecraft | Java Edition **26.3** |
| Java | **25** |
| Fabric | Fabric Loader `0.20.1+`, Fabric API `0.169.4+26.3` |
| NeoForge | NeoForge `26.3.0.119+` |
| Side | **Client-side only** — safe on singleplayer or any server |
| Celerant | Optional; **1.3.4+** recommended for expression mixes, poses, IK profile and spring-bone control |
| MCglTF | **26.3-2.5.4+** (Celerant dependency) for anti-aliased toon outlines and rim lighting |
| ffmpeg | Optional, on `PATH` for automatic MP4 encoding and non-WAV preview cache |

## Installation

1. Install **Minecraft 26.3**, **Java 25**, and either **Fabric** or **NeoForge**.
2. Download the jar for your loader and place it in `mods/`:
   - Fabric: `celerant_boombox-fabric-1.1.1.jar`
   - NeoForge: `celerant_boombox-neoforge-1.1.1.jar`
3. Fabric users also need **Fabric API**.
4. For VRM acting, install [Celerant](https://www.curseforge.com/minecraft/mc-mods/celerant) **1.3.4+** and [MCglTF 26.3-2.5.4](https://github.com/westernbear/MCglTF/releases/tag/v26.3-2.5.4) plus Celerant's other dependencies (Fabric API / Iris / Sodium / OneConfig on Fabric).
5. Optional: install `ffmpeg` and make sure `ffmpeg -version` works in a terminal.
6. Launch the game, join a world, and press `F6` or run `/boombox status`.

## Quick Start

```text
/boombox record start shot1
(fly to the first camera position)  /boombox key ease_in_out
(fly to the next position)          /boombox key ease_in_out
/boombox record stop

/boombox play       # realtime preview
/boombox export 60  # PNG frames + cinematic.mp4 under boombox/exports/
```

### Studio workflow example

```text
/boombox camera add close
/boombox camera follow 0 0 -4 1
/boombox camera lookat 0 1.6 0 0.7
/boombox camera shake handheld 0.08 1.5 1.2 3
/boombox shot add main 0 3 0
/boombox shot add close 3 6 1.0
/boombox expr timed blink 1 0.25 0.05 0.08
/boombox pose add 3.0 dance 1 4.0 0.4 0.4
/boombox focus add 0.0 14.0 3.0 0.0
/boombox focus add 3.0 9.0 1.2 6.0 ease_in_out
/boombox audio set theme.wav 0 0.8
/boombox lipsync theme.wav 0.9
/boombox subtitle add 0.5 2.5 Hello, VRM!
/boombox render aspect 16:9
/boombox render size 1920 1080
/boombox render supersample 2
/boombox render grade 0 1.05 1.1 1 0.25 3
/boombox export 60
```

## Useful Commands

- `/boombox editor` — open the timeline editor (also `F6`)
- `/boombox record start <name>` / `record stop`
- `/boombox key [easing] [roll]`
- `/boombox expr <name> [weight]` / `expr timed ...` / `expr clear`
- `/boombox pose add <time> <preset> <weight> <duration> [fadeIn] [fadeOut]` / `pose lookat <weight>`
- `/boombox ragdoll add <time> <duration> [weight] [seed]`
- `/boombox ik set <hand|foot> <left|right> <x> <y> <z> [weight]`
- `/boombox import vmd <file> [all|camera|motion|morph]`
- `/boombox sequence add <project> <start> [speed] [on|off]`
- `/boombox world record start <name>` / `world record stop` / `world use <name>`
- `/boombox camera add|use|list|remove|follow|lookat|lookatworld|target|damping|shake|clear`
- `/boombox shot add|list|remove|clear`
- `/boombox focus add|list|remove|clear`
- `/boombox audio set|clear` / `lipsync <file> [weight]`
- `/boombox subtitle add|list|clear` / `marker add|list|clear`
- `/boombox render aspect|size|fit|grade|fade|supersample|subtitles|crf|preset|range|aa|ao|rays|freeze|show`
- `/boombox time scale <0.1..4.0>` / `time show`
- `/boombox queue add|start|list|clear`
- `/boombox play` / `export [fps]` / `stop` / `status`

## Files & Data

Everything is stored inside your Minecraft game directory:

- `boombox/projects/*.json` — saved project timelines
- `boombox/audio/` — audio beds and WAV files for lip-sync
- `boombox/vmd/` — VMD files for import
- `boombox/world/*.json` — recorded world state clips
- `boombox/exports/<project>-<timestamp>/` — captured frames, `captions.ass`, `cinematic.mp4`

1.0 project JSON remains compatible. Audio/VMD/world paths are restricted to their respective `boombox/` subfolders; absolute paths and traversal are rejected.

## Important Notes & Known Limits

- **Hardware ray tracing is not available** in Minecraft's Java OpenGL renderer. Boombox provides screen-space ray-marched ambient occlusion and reflections instead.
- **World clips** reconstruct client-observed entity transforms and block states at 20 Hz. Raw server network packets, inventories, sounds, particles and entities outside the recorded radius are not captured.
- **VMD import** covers camera keys, morph expressions, bone rotations and translations with Bezier interpolation curves; MMD IK/dummy bones and morph groups are not imported.
- **IK** uses Celerant's actual avatar skeleton profile when available and falls back to approximate humanoid proportions otherwise.
- **Celerant integration** is optional and reflection-based. Expression mixes, pose override, skeleton profile and spring-bone hooks require Celerant 1.3.4+ (with MCglTF 26.3-2.5.4+).
- **Damping** is exponential and resets on seek/playback/export start so sequential exports stay deterministic.
- Export renders live game frames; keep the game window focused and avoid opening screens, chat or pause menus while capturing.

## Links

- Source & issues: https://github.com/westernbear/celerant_boombox
- Changelog: [CHANGELOG.md](https://github.com/westernbear/celerant_boombox/blob/master/CHANGELOG.md)
- License: **AGPL-3.0-only**
- MV assets: Sendagaya Shino by the VRoid Project (CC0 1.0); "Bouncy Hamster Dancing" by cynicmusic (CC0 1.0); original synthesised "magic_dawn.wav" (CC0); Furina V1 VRM by Madoka-Senpai (VRoid Hub)
