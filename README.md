<p align="center">
  <a href="https://github.com/westernbear/celerant_boombox/releases/download/v1.2.0/night-shift.mp4"><img src="docs/media/night-shift.webp" alt="Night Shift: a VRM avatar drifts a white car through a neon city in the rain, cut to the beat. Click to watch the film with sound." width="100%"></a>
</p>

<p align="center">
  <b><a href="https://github.com/westernbear/celerant_boombox/releases/download/v1.2.0/night-shift.mp4">▶ Watch the film with sound (0:55, 1080p60)</a></b> ·
  <a href="https://github.com/westernbear/celerant_boombox/releases/download/v1.2.0/night-shift-upright.mp4">Upright version</a> ·
  <a href="docs/mv/night-shift.md">How it was made</a>
</p>

<p align="center">
  <a href="https://github.com/westernbear/celerant_boombox/actions/workflows/build.yml"><img src="https://github.com/westernbear/celerant_boombox/actions/workflows/build.yml/badge.svg" alt="Build status"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0--only-blue.svg" alt="License: AGPL-3.0-only"></a>
  <img src="https://img.shields.io/badge/Minecraft-26.3-green.svg" alt="Minecraft 26.3">
  <img src="https://img.shields.io/badge/Java-25-red.svg" alt="Java 25">
  <img src="https://img.shields.io/badge/loader-Fabric%20%7C%20NeoForge-orange.svg" alt="Fabric and NeoForge">
  <img src="https://img.shields.io/badge/environment-client--side-blueviolet.svg" alt="Client-side">
  <a href="https://modrinth.com/mod/celerant-boombox"><img src="https://img.shields.io/badge/Modrinth-celerant--boombox-00AF5C.svg" alt="Modrinth"></a>
  <a href="https://www.curseforge.com/minecraft/mc-mods/celerant-boombox"><img src="https://img.shields.io/badge/CurseForge-celerant--boombox-F16436.svg" alt="CurseForge"></a>
  <a href="CONTRIBUTING.md"><img src="https://img.shields.io/badge/PRs-welcome-brightgreen.svg" alt="PRs welcome"></a>
</p>

# Celerant Boombox

**Direct a music video inside Minecraft.** Put cameras, your VRM avatar, beat hits, and slow motion on one timeline.
Press export and get an MP4.

The 62 shots, the dance, the zoom on every kick, and the moment when the world stops are keys on the Boombox timeline.
The city and the car are vanilla blocks and block displays. This mod rendered it all in Minecraft 26.3, without a video
editor.

### Hit the beat

One command puts a hit on every beat of a song: `/boombox hit beat 128.57 14.93 29.87 zoom`

![The same shots twice. Left: only cuts. Right: with a zoom, colour split, shake, and flash on the beat](docs/media/hits.webp)

*Left: only the cuts. Right: the same shots with hits.*

### Stop the world, not the camera

Two keys, `/boombox time speed 29.8 1` and `/boombox time speed 30.0 0.03`, slow the rain, the particles, and the
ShaderPack to a crawl. The camera and the music keep their pace.

![The rain hangs in the air while the camera flies around a dancer in the middle of a kick](docs/media/bullet-time.webp)

### Act it out in VR

With [Vivecraft](https://modrinth.com/mod/vivecraft) and
[Celerant Vivecraft](https://github.com/westernbear/celerant-vivecraft), `/boombox take record` records your whole body to
the music. The take plays back where you recorded it, so you can walk around it, film it by hand, and export it without
VR.

![Left: the headset sees the recorded avatar from the side. Right: the film camera sees the same take from the front](docs/media/vr-take.jpg)

*Left: the headset. Right: the film camera, on the desktop. Recorded with simulated hands, not with a headset.*

### See all of it on a timeline

Press `F6`. Scrub, drag keys, and watch the world behind the editor follow.

![The playhead crosses the timeline of Night Shift while the scene behind the editor follows](docs/media/editor.webp)

Celerant Boombox is a client-side addon for Celerant (VRM avatars in Minecraft) and a studio-style take on the
camera-path + export workflow of [Flashback](https://modrinth.com/mod/flashback). It records client-observed world
clips (entity transforms and block changes) and replays a camera/character/audio timeline while you act out the shot
live. Its multi-camera shots, camera rigs, layered expressions, pose/ragdoll/IK/VMD tracks, lip-sync, subtitles,
markers and render presets are modelled on Unreal Sequencer/Movie Render Queue, Unity Timeline/Cinemachine and 3D
anime tools such as VRoid/VRM and MMD — see
[docs/research/tool-feature-research.md](docs/research/tool-feature-research.md) for the research and feature mapping.
Built for **Minecraft 26.3 / Java 25** on **Fabric** and **NeoForge** (Architectury multiloader).

> **New here?** Press `F6` in a world (or run `/boombox editor`) to open the timeline editor. Start from
> [Releases](https://github.com/westernbear/celerant_boombox/releases/latest)
> for ready-to-drop mod jars.

## Why Celerant Boombox?

- **Made for VRM acting** — camera shots, layered expression mixes, humanoid pose gestures, procedural ragdoll,
  world-space two-bone hand/foot IK, head/neck aim-IK and VMD camera/morph/motion import are edited on the same
  timeline, with Celerant's VRM spring-bone physics still running underneath.
- **Studio tools in-game** — named cameras with cuts/blends, follow/look-at/world-waypoint/shake rigs, entity/selector
  targets with damped follow/look-at, depth-of-field focus pulls, subtitles/markers, an audio bed with lip-sync,
  FXAA + screen-space ray-traced reflections and SSAO post effects, temporal supersampling, time dilation,
  freeze-world export, batch render queue, nested subsequence timelines, guides and undo/redo.
- **Edit visually, not just by command** — scrub, drag keyframes, tweak easing/FOV/pose, switch cameras, edit shots
  and expressions, and preview the letterboxed, subtitled frame live against the world behind the editor.
- **Works without Celerant** — the Celerant bridge is optional reflection; camera recording, the editor, preview and
  export still work if Celerant is not installed.
- **World clips & deterministic capture** — record client-observed entity/block state alongside the timeline,
  replay it in preview/editor/export, freeze world ticking, dilate time, queue batch renders and compose nested
  subsequences.
- **Exports real frames** — fixed-rate PNG capture and automatic `cinematic.mp4` encoding with `ffmpeg` when present,
  including aspect fit/crop, temporal supersampling, grade, fades, subtitles and audio.
- **Multiloader by construction** — shared common code with thin Fabric and NeoForge glue, tested on both loaders.

## Contents

- [Gallery](#gallery)
- [Features](#features)
- [Compatibility](#compatibility)
- [Installation](#installation)
- [Quick start](#quick-start)
- [Commands](#commands)
- [Editor UI shortcuts](#editor-ui-shortcuts)
- [Project JSON](#project-json)
- [Build & test](#build--test)
- [Gallery regeneration](#gallery-regeneration)
- [FAQ & troubleshooting](#faq--troubleshooting)
- [Contributing](#contributing)
- [License & credits](#license--credits)

## Gallery

| | |
|---|---|
| ![Close-up of the avatar in front of blurred neon signs](docs/media/close-up.jpg) | ![The car slides past the camera under a neon sign](docs/media/drift.jpg) |
| **Focus pulls and expressions** | **Cameras that follow, wait, or ride along** |
| ![The avatar dances while the car circles around her](docs/media/dance.jpg) | ![The car leaves a tunnel, seen from the front](docs/media/tunnel.jpg) |
| **Dances as pose keys** | **Works with your ShaderPack** |

The editor, with the CC0 Sendagaya Shino avatar:

| Timeline and camera inspector | Expression inspector |
|---|---|
| ![Timeline editor with a camera key selected](docs/gallery/01-timeline-camera.png) | ![Expression key inspector](docs/gallery/02-expression-inspector.png) |
| **Project browser** | **Zoomed playback preview** |
| ![Project browser overlay](docs/gallery/03-project-browser.png) | ![Zoomed timeline during preview playback](docs/gallery/04-playback-zoomed.png) |
| **Wide end shot** | **Live preview: wave** |
| ![Wide camera view with the final key selected](docs/gallery/05-wide-end-key.png) | ![Live playback preview of the avatar waving on the cherry plaza](docs/gallery/06-avatar-preview-wave.png) |

## Features

- **Camera path & multi-camera**: records camera position, yaw, pitch, roll and FOV at marked moments; samples smooth
  time-aware cubic Hermite paths with wrapped yaw. Add named cameras (`/boombox camera add <name>`), select the active
  recording camera (`camera use <name>`), and cut or blend between them on the shot track (`/boombox shot add ...`).
- **Camera rigs (Cinemachine-style)**: per-camera `follow` (offset from a target), `look-at` (aim at a target plus
  offset with blend weight) and procedural `shake` (`handheld` or decaying `impact` with amplitude, frequency and
  seed). Targets default to the acting player but support `entity:<uuid>`, `nearest[:radius]`,
  `type:<id>[:radius]` and absolute world waypoints (`lookatworld`), with optional stateful exponential damping
  (`camera damping follow|lookat|both <seconds>`); damping state resets on seeks/playback start so exports stay
  deterministic. Rigs also work in the editor and export.
- **Beat hits**: `/boombox hit beat <bpm> <start> <end> <kind>` puts an impact on every beat, `/boombox hit add` a
  single one. `zoom` punches in and snaps back, `split` pulls red and blue apart, `shake` rattles the picture, `flash`
  whitens it, and `invert` turns it into a negative. Hits show in the live preview, on the ruler of the editor, and in
  the export.
- **World speed**: `/boombox time speed <time> <speed>` slows, stops, or speeds up the world, its particles, the avatar's
  spring bones, and the animation of ShaderPacks. Camera, poses, and music keep the time of the film. Speeds blend
  from key to key; two keys at one time make a jump.
- **Easing curves**: `linear`, `ease_in`, `ease_out`, `ease_in_out`, `step`, `sine_in_out`, `expo_in_out`,
  `back_out`, `bounce_out`, `elastic_out`.
- **VRM specialization**: uses the Celerant API/runtime hooks (through reflection, so Celerant stays optional) to
  snapshot the loaded avatar path/scale, auto-enable avatar mode during playback, hide the first-person hand/HUD so
  the VRM avatar is the subject, enable spring-bone physics while capturing and restore it afterwards.
- **Layered expression mixes**: legacy keys hold latest-key-wins; timed keys (`duration`, `fadeIn`, `fadeOut`) can
  overlap, so an emotion baseline can run under blink and lip-sync layers. With the extended Celerant runtime
  (`setExpressionMix(Map)`) all active values are applied together, honouring VRM 1.0 `isBinary`,
  `overrideMouth`, `overrideBlink` and `overrideLookAt` (`block`/`blend`); older Celerant builds fall back to the
  strongest active expression.
- **Humanoid pose & aim-IK tracks**: timed pose keys (`/boombox pose add <time> <preset> <weight> <duration>
  [fadeIn] [fadeOut]`) blend built-in gestures (`idle`, `wave`, `bow`, `cheer`, `point`, `think`, `dramatic`,
  `dance`; `wave`/`dance`/`cheer`/`bow` include procedural motion loops) or custom per-bone Euler deltas from JSON.
  Celerant's `setPoseOverride` suppresses automatic player/locomotion retargeting and drives the humanoid rig while
  idle breathing/sway and VRM spring-bone physics keep running. `/boombox pose lookat <weight>` adds a procedural
  head/neck aim-IK layer that turns the avatar toward the camera.
- **Two-bone IK & procedural ragdoll**: `/boombox ik set <hand|foot> <left|right> <x> <y> <z> [weight]` solves an
  analytic shoulder-elbow-hand or hip-knee-foot chain toward a world-space target in parent-rest Euler deltas and
  blends it onto pose keys. When Celerant is loaded, IK reads the **actual avatar skeleton profile** (real joint
  positions, limb lengths and relaxed rest directions via `skeletonProfile()`), falling back to approximate humanoid
  proportions only when Celerant is absent. `/boombox ragdoll add <time> <duration> [weight] [seed]` adds
  deterministic impulse-driven ragdoll animation that stumbles and settles into a limp pose while Celerant spring
  bones simulate hair/cloth.
- **VMD import**: `/boombox import vmd <file> [all|camera|motion|morph]` reads MikuMikuDance `.vmd` files from
  `boombox/vmd/`, converting camera keys (30 fps), morph keys (Japanese/VRM 1.0/0.x vowel mapping) to timed expression
  keys and bone keys to sampled 30 fps humanoid pose keys (`右腕`, `左ひざ`, `頭`, etc. mapped to VRM humanoid names).
  Per-channel VMD Bezier interpolation curves are applied to bone translation/rotation channels and bone local
  translations (for example `センター` root motion, scaled from MMD units to meters) are passed through Celerant's
  pose translation override; `poseKeys[].translations` and `PoseState.translations` round-trip in JSON.
- **VR performance takes** (with [Vivecraft](https://modrinth.com/mod/vivecraft) and
  [Celerant Vivecraft](https://github.com/westernbear/celerant-vivecraft)): `/boombox take record` counts in, plays the
  film, and records your whole body and where you stand. The take plays back at that place while you walk around it,
  and it needs no VR to play or export. `/boombox take camera` films with the camera in your hand and smooths the
  shot into normal camera keys. While a film plays in VR, the desktop shows the film camera and the headset keeps your
  own view. See the [VR research notes](docs/research/vr-integration-research.md).
- **World clip recording/replay**: `/boombox world record start <name>` captures the client-observed world at 20 Hz —
  entity transform tracks within 64 blocks and block state changes through a `ClientLevel.setBlock` hook — then
  `/boombox world record stop` saves `<gameDir>/boombox/world/<name>.json` and attaches it to the project. During
  preview/editor/export the replay engine reconstructs recorded block states and interpolated entity transforms,
  seeks backwards cleanly, and restores original blocks and entity transforms when playback stops. Attach existing
  clips with `/boombox world use <name>`, detach with `world clear`, inspect with `world list|status`.
- **Audio & lip-sync**: set a bed from `<gameDir>/boombox/audio/<file>` (`/boombox audio set <file> [offset] [volume]`),
  preview it live (WAV plays directly; MP3/OGG/FLAC are decoded to a cached WAV with `ffmpeg` when present), and
  generate timed VRM lip-sync keys from WAV energy/zero-crossing analysis (`/boombox lipsync <file> [weight]`),
  automatically choosing VRM 1.0 (`aa ih ou ee oh`) or 0.x (`a i u e o`) vowel names when Celerant reports them.
  Export muxes the audio with `ffmpeg` and follows the project time scale with `atempo`.
- **Depth of field & in-game post effects**: a focus track (`/boombox focus add <time> <distance> <range> <blur>
  [easing]`) drives a real depth-buffer bokeh post effect (`celerant_boombox:cinematic`) in-game and in exported
  frames. The same post chain applies FXAA anti-aliasing (`render aa on|off`), screen-space ray-marched ambient
  occlusion (`render ao <0..1>`) and screen-space ray-marched reflections (`render rays <0..1>`) reconstructed from
  the depth buffer. Focus distance/range/blur interpolate with easing for rack-focus pulls.
- **Nested subsequences**: `/boombox sequence add <project> <start> [speed] [on|off]` embeds another saved project's
  camera/expression/pose/focus tracks at an offset and playback speed, up to four nesting levels. With `off`, only
  animations are layered while the parent camera continues shooting.
- **Subtitles, markers & preview overlay**: subtitle cues (`/boombox subtitle add <start> <end> <text>`) are drawn by
  an in-game preview overlay with aspect-ratio letterbox bars and fades, and burned into exports through an ASS
  subtitle file. Cues can carry an optional `style` (`font`, `scale`, `color`, `bold`, `italic`, `fade` ms) for
  kinetic lyric/title typography — emitted as ASS override tags (`\fn`, `\fs`, `\c`, `\b`, `\i`, `\fad`). Markers
  (`/boombox marker add <time> <label> [message]`) appear on the ruler and fire chat messages when playback crosses
  them.
- **Timeline editor UI**: a Flashback-style in-game editor (press `F6` or run `/boombox editor`) shows CAMERA, EXPR
  and SHOT tracks on a zoomable, scrollable timeline. Scrub with the mouse, drag keyframes to retime them, add keys
  at the playhead (`+ Cam` snapshots your live player view, `+ Expr` adds an expression key, `+ Shot` adds a clip for
  the selected camera), delete keys, and edit fields in the inspector (camera time/position/angles/FOV/easing;
  expression name/weight; shot camera/start/end/blend). A camera selector (`Cam: <name>`) switches which track is
  edited. `G` toggles rule-of-thirds/safe-area guides; `Ctrl+Z`/`Ctrl+Y` undo and redo project edits. The world stays
  visible behind the editor and the camera preview scrubs live. Buttons cover Play/Pause, loop playback, Fit, Save,
  New, Open (project browser) and Export.
- **Preview**: plays the camera path, expressions, markers, WAV audio and overlay in real time while you keep
  controlling the avatar and world.
- **Render presets**: aspect (`source`, `16:9`, `9:16`, `1:1`, `4:3`, `21:9`), fit (`pad`/`crop`), output size, CRF,
  x264 preset, colour grade (`brightness`, `contrast`, `saturation`, `gamma`, `vignette`, `grain`), fade in/out,
  subtitle burn-in, export range, FXAA/AO, temporal supersampling (`x1..x8`) for motion-blur-style accumulation,
  optional world/entity freeze during capture (`render freeze on|off`) and project time dilation
  (`/boombox time scale <0.1..4.0>`, applied to preview and export, including audio tempo).
- **Batch render queue**: `/boombox queue add <project>` queues saved projects; `/boombox queue start [fps]` renders
  them one after another, restores the pre-queue live project when finished, and `/boombox stop` cancels the queue.
- **Export**: renders the project at a fixed frame rate. The world moves on by exactly one picture per picture, however
  long it takes to render, so slow ShaderPacks still give smooth films. After a cut the new place is drawn a few times
  before it is recorded, which keeps the last shot out of reflections and temporal effects. Boombox captures one PNG per captured frame (`supersample` frames
  per output frame), then runs `ffmpeg` to produce `cinematic.mp4` with the configured filters and audio. Without
  `ffmpeg` the PNG frames and `captions.ass` are still kept. `/boombox render frames delete` removes the PNG frames once
  the MP4 is complete.
- **Projects**: saved as JSON under `<gameDir>/boombox/projects/<name>.json`. Project names are restricted to
  `[A-Za-z0-9_-]{1,64}`; camera names to `[A-Za-z0-9_-]{1,32}`. 1.0 single-camera projects load unchanged.

## Compatibility

| Component | Requirement |
|---|---|
| Minecraft | Java Edition **26.3** |
| Java | **25** |
| Fabric | Fabric Loader `0.20.1+`, Fabric API `0.169.4+26.3` |
| NeoForge | NeoForge `26.3.0.119+` |
| Side | **Client-side** only (safe to use on singleplayer or any server) |
| Celerant | **1.3.4+**, **1.7.0** recommended, for expression mixes, pose override, aim-IK, skeleton profile and spring-bone control (optional for camera/editor/export) |
| MCglTF | **26.3-2.5.4+** (Celerant dependency), **26.3-2.6.1** recommended: depth of field and ambient occlusion see toon-shaded avatars only from this version on |
| Vivecraft, Celerant Vivecraft | Optional, to record takes in VR. Tested with Vivecraft **26.3-1.3.19** and Celerant Vivecraft **1.5.0** on Vivecraft's headset-less driver, not yet with a physical headset |
| `ffmpeg` | Optional, on `PATH` for automatic `cinematic.mp4` encoding |

Supported mods: [Celerant](https://modrinth.com/mod/celerant) (VRM avatars) **1.3.4+** with
[MCglTF](https://modrinth.com/mod/mcgltf-with-vrm) **26.3-2.5.4+**. Tested with Celerant 1.7.0 and MCglTF 26.3-2.6.1. Celerant's own dependencies (MCglTF plus Fabric API / Iris /
Sodium / OneConfig on Fabric) are required as described on its mod page.
Use the matching loader jars from westernbear's MCglTF release. No separate API or common jars are needed.
On NeoForge, update both optional mods together if installed.

## Installation

1. Install **Minecraft 26.3**, **Java 25** and either **Fabric Loader 0.20.1+** or **NeoForge 26.3**.
2. Install [Celerant](https://modrinth.com/mod/celerant) 1.7.0 with MCglTF 26.3-2.6.1 and Celerant's other dependencies if you want VRM acting.
3. Download the jar for your loader from [Releases](https://github.com/westernbear/celerant_boombox/releases/latest),
   [Modrinth](https://modrinth.com/mod/celerant-boombox) or
   [CurseForge](https://www.curseforge.com/minecraft/mc-mods/celerant-boombox) and drop it into your `mods/` folder:
   - Fabric: `celerant_boombox-fabric-1.3.0.jar` (requires Fabric API)
   - NeoForge: `celerant_boombox-neoforge-1.3.0.jar`
4. Optional: install `ffmpeg` and make sure `ffmpeg` is on `PATH` for automatic MP4 encoding.
5. Launch the game, join a world and press `F6` (or run `/boombox editor` / `/boombox status`).

Prefer building it yourself? See [Build & test](#build--test).

## Quick start

1. Start a recording and capture camera keys while flying to each shot position:

   ```text
   /boombox record start shot1
   (fly to the first camera position)  /boombox key ease_in_out
   (fly to the next position)          /boombox key ease_in_out
   /celerant vrm expression happy 1   ->   /boombox expr happy 1
   /boombox record stop
   ```

2. Press `F6` to open the editor, scrub the timeline, drag keys, adjust easing/FOV/pose/expressions and preview with
   `Space`.
3. Preview or export:

   ```text
   /boombox play        # camera flies the recorded path while you perform
   /boombox export 60   # writes boombox/exports/shot1-<time>/frames/*.png and cinematic.mp4
   ```

   The editor's Play/Pause/Loop buttons preview the timeline too, with live scrubbing and key editing.

### Studio workflow example

```text
/boombox record start shortfilm
/boombox camera add close
/boombox camera use main
/boombox camera follow 0 0 -4 1            # camera rides with the acting player
/boombox camera lookat 0 1.6 0 0.7         # blend aim toward the avatar
/boombox camera shake handheld 0.08 1.5 1.2 3
/boombox key ease_in_out
/boombox camera use close
/boombox key linear                        # record the close-up camera
/boombox expr timed blink 1 0.25 0.05 0.08
/boombox record stop
/boombox shot add main 0 3 0
/boombox shot add close 3 6 1.0            # one-second blend into the close-up
/boombox audio set theme.wav 0 0.8         # file lives in boombox/audio/theme.wav
/boombox lipsync theme.wav 0.9
/boombox subtitle add 0.5 2.5 Hello, VRM!
/boombox marker add 3.0 cut "Close-up shot"
/boombox render aspect 16:9
/boombox render size 1920 1080
/boombox render fit crop
/boombox render supersample 2               # captures 120 fps, accumulates to 60 fps motion blur
/boombox render grade 0 1.05 1.1 1 0.25 3
/boombox render fade 0.4 0.6
/boombox export 60
```

## Commands

All commands are client-side (`/boombox ...`):

| Command | Purpose |
|---|---|
| `/boombox record start <name>` | Start a fresh recording timer and project. |
| `/boombox key [easing] [roll]` | Add a camera key on the active recording camera at the current view and elapsed time. |
| `/boombox expr <name> [weight]` | Add an expression key at the current elapsed time and try it on Celerant now. |
| `/boombox expr timed <name> <weight> <duration> [fadeIn] [fadeOut]` | Add a timed, fading expression key layer. |
| `/boombox expr clear` | Add a key that clears the baseline expression. |
| `/boombox record stop` | Stop recording, snapshot avatar metadata and save the project. |
| `/boombox play` | Realtime preview of cameras, expressions, markers, overlays and audio. |
| `/boombox export [fps]` | Fixed-rate frame export + ffmpeg encode (default project fps, 60). |
| `/boombox editor` | Open the timeline editor UI (also bound to `F6`). |
| `/boombox stop` | Stop recording/playback/export. |
| `/boombox project new <name>` | Replace the in-memory project. |
| `/boombox project save [name]` | Save (optionally renaming) the current project. |
| `/boombox project load <name>` | Load a saved project. |
| `/boombox project list` | List saved projects. |
| `/boombox camera add\|use\|remove <name>` | Create, select for recording/rig edits, or remove a named camera. |
| `/boombox camera list` | List cameras with key and rig counts. |
| `/boombox camera follow <x> <y> <z> [weight]` | Follow the acting player with an offset. |
| `/boombox camera lookat <x> <y> <z> [weight]` | Aim at the acting player plus offset. |
| `/boombox camera lookatworld <x> <y> <z> [weight]` | Aim at an absolute world-space waypoint (ignores the player anchor). |
| `/boombox camera target <follow\|lookat> <player\|entity:UUID\|nearest[:r]\|type:id[:r]>` | Select the follow/look-at target (live client entity resolution). |
| `/boombox camera damping <follow\|lookat\|both> <0..5s>` | Set stateful exponential damping for follow/look-at. |
| `/boombox camera shake <handheld\|impact\|none> [posAmp] [rotDeg] [freq] [seed]` | Add deterministic procedural camera shake. |
| `/boombox camera clear` | Clear follow/look-at/shake targets and damping on the active camera. |
| `/boombox shot add <camera> <start> <end> [blend]` | Add a shot clip; `blend` 0 is a hard cut, >0 blends from the previous shot. |
| `/boombox shot list\|clear` / `shot remove <index>` | Inspect or edit the shot track. |
| `/boombox subtitle add <start> <end> <text...>` | Add a bottom subtitle cue (preview + ASS burn-in). |
| `/boombox title add <start> <end> <x> <y> <size> <tracking> <plain\|italic> <text...>` | Add an independently placed title in game. |
| `/boombox subtitle list\|remove <index>\|clear` | List, remove (1-based index) or clear captions and titles. |
| `/boombox marker add <time> <label> [message...]` | Add a marker that fires a chat message during playback. |
| `/boombox marker list\|clear` | Inspect or edit markers. |
| `/boombox audio set <file> [offset] [volume]` | Set the audio bed from `boombox/audio/<file>`. |
| `/boombox audio clear` | Remove the audio bed. |
| `/boombox lipsync <file> [weight]` | Generate timed lip-sync keys from a WAV in `boombox/audio/`. |
| `/boombox render aspect <source\|16:9\|9:16\|1:1\|4:3\|21:9>` | Set output aspect. |
| `/boombox render size <width> <height>` | Set output size (`0 0` = source size). |
| `/boombox render fit <pad\|crop>` | Letterbox-pad or centre-crop to the target aspect. |
| `/boombox render grade <b> <c> <s> <gamma> <vignette> <grain>` | Colour grade, vignette strength and film grain. |
| `/boombox render fade <in> <out>` | Fade from/to black preview and export. |
| `/boombox render supersample <1..8>` | Temporal accumulation factor for motion-blur-style export. |
| `/boombox render subtitles <on\|off>` | Toggle ASS subtitle burn-in. |
| `/boombox render crf <0..51>` / `preset <name>` | x264 quality and speed preset. |
| `/boombox render range <start> <end>` | Export only a time range (`end 0` = to project end). |
| `/boombox render aa <on\|off>` | Toggle in-game/export FXAA anti-aliasing post pass. |
| `/boombox render ao <0..1>` | Screen-space ray-marched ambient occlusion strength. |
| `/boombox render rays <0..1>` | Screen-space ray-marched reflection strength (depth-normal ray march). |
| `/boombox render freeze <on\|off>` | Freeze client world/entity/particle ticking while exporting. |
| `/boombox render show` | Print the active render settings (including AA/AO/rays/freeze/time scale). |
| `/boombox pose add <time> <preset> <weight> <duration> [fadeIn] [fadeOut]` | Add a timed humanoid pose key (`idle`, `wave`, `bow`, `cheer`, `point`, `think`, `dramatic`, `dance`). |
| `/boombox pose lookat <0..1>` | Blend in procedural head/neck aim-IK toward the camera. |
| `/boombox pose list\|clear` / `pose remove <index>` | Inspect or edit pose keys. |
| `/boombox take record [name] [start] [countIn]` | Record your VR body from `start`, after a count-in (3 s). Ends with the song or `take stop`. |
| `/boombox take camera [start] [smoothing]` | Film with Vivecraft's handheld camera into the active camera (smoothing 0.3 s). |
| `/boombox take stop` | End the take or shot and put it on the timeline. |
| `/boombox take use <name> [start]` | Play a saved take from `start`. A negative start skips its beginning. |
| `/boombox take list\|clear` / `take remove <index>` | Inspect or edit the takes of the project. The files stay. |
| `/boombox ragdoll add <time> <duration> [weight] [seed]` | Add a deterministic impulse-driven ragdoll key. |
| `/boombox ragdoll list\|clear` / `ragdoll remove <index>` | Inspect or edit ragdoll keys. |
| `/boombox ik set <hand\|foot> <left\|right> <x> <y> <z> [weight]` | Set a world-space two-bone IK target for a hand or foot. |
| `/boombox ik list\|clear` / `ik remove <chain>` | Inspect or edit IK targets. |
| `/boombox import vmd <file> [all\|camera\|motion\|morph]` | Import a `.vmd` from `boombox/vmd/` (camera, morph and/or bone keys). |
| `/boombox sequence add <project> <start> [speed] [on\|off]` | Embed a saved project as a nested subsequence (camera override on/off). |
| `/boombox sequence list\|clear` / `sequence remove <index>` | Inspect or edit nested subsequences. |
| `/boombox world record start <name>` / `world record stop` | Record client-observed entity transforms and block changes at 20 Hz and save/attach a world clip. |
| `/boombox world use <name>` / `world clear` | Attach an existing saved world clip to the project or detach it. |
| `/boombox world list\|status` | List saved world clips or show recording/replay state. |
| `/boombox focus add <time> <distance> <range> <blur> [easing]` | Add a depth-of-field focus key (blocks, in-focus half-width, blur px at 1080p). |
| `/boombox focus list\|clear` / `focus remove <index>` | Inspect or edit focus keys. |
| `/boombox hit add <time> <zoom\|split\|flash\|invert\|shake> [strength decay]` | Add one hit. |
| `/boombox hit beat <bpm> <start> <end> <kind> [strength decay]` | Add the same hit on every beat between two times. |
| `/boombox hit list\|clear` / `hit remove <index>` | Inspect or edit hits. |
| `/boombox time speed <time> <0..4.0>` / `time speed clear` | World speed key: the world slows or stops, the film does not. |
| `/boombox render frames <keep\|delete>` | Keep or delete the PNG frames after a complete MP4. |
| `/boombox time scale <0.1..4.0>` / `time show` | Project time dilation for preview and export (audio tempo follows). |
| `/boombox queue add <project>` / `queue list\|clear` | Manage the batch render queue of saved projects. |
| `/boombox queue start [fps]` | Render queued projects sequentially, restoring the pre-queue project afterwards. |
| `/boombox status` | Show project, cameras, shot/subtitle/marker/audio state, playback state and Celerant avatar info. |

Easing values: `linear`, `ease_in`, `ease_out`, `ease_in_out`, `step`, `sine_in_out`, `expo_in_out`, `back_out`,
`bounce_out`, `elastic_out`.

Follow, look-at and shake target the active recording camera. `camera follow` and `camera lookat` default to the acting
player's world position and can target a live entity UUID, nearest entity or entity type (`camera target ...`);
`camera lookatworld` uses a fixed world point. Damping is deterministic when previewed/exported from the start because
the rig state resets on playback start, seek and export; pure project sampling remains stateless. The `impact` shake
mode decays from each shot's start (or timeline time 0 for the main camera when there are no shots). `pose lookat`
aims the avatar's neck/head toward the sampled camera position, while `ik set` solves hand/foot chains toward world
coordinates. VMD and audio paths are resolved under `<gameDir>/boombox/vmd` and `boombox/audio`; absolute paths and
`..` traversal are rejected.

### Layered titles

In chat, enter one command for each text block. Both lines below appear from 1 to 4 seconds:

```text
/boombox title add 1 4 0.5 0.42 0.12 0.16 plain ACT II
/boombox title add 1 4 0.5 0.60 0.055 0.01 italic A night walk
```

The block is centered on `x,y` (0–1 from the frame’s top-left). A size of 0.12 means a font em is 12% of
the frame height. Tracking is extra character spacing in em (−0.10 to 1); size may range from 0.005 to 1.
Make corrections with `/boombox subtitle list`, `/boombox subtitle remove <index>`, then add the corrected cue.
Scrub in F6 or use `/boombox play` to preview. The normal project save/load and MP4 export retain these layers.
Captions sit underneath positioned titles. Among titles, later starting cues draw on top; ties keep authoring order.
Titles use the system’s logical sans-serif font, including its installed Unicode fallbacks. The same glyph outlines
are used for preview and export on the same machine; ffmpeg does not need the same fonts installed separately.

No migration is needed for existing projects. A title adds an optional `layout` object
(`x`, `y`, `size`, `tracking`, `face`) to a normal `subtitles` entry. To retain new title layout data, save it with
Boombox 1.1.2 or later. Title burn-in uses the existing `render subtitles` setting and requires ffmpeg with libass.

## Editor UI shortcuts

Inside the editor (when no inspector text field is focused):

| Key / mouse | Action |
|---|---|
| `F6` (outside the editor) | Open the timeline editor. Rebind under **Options → Controls → Miscellaneous → Open Boombox Editor**. |
| Left click / drag on timeline | Move the playhead (scrubs camera and expressions). |
| Drag a keyframe | Retime it (`Shift` snaps to 0.05s). |
| Right-drag timeline | Pan the timeline view. |
| Mouse wheel over timeline | Zoom around the cursor. |
| `Space` | Play/pause editor preview. |
| `Left` / `Right` | Step playhead by 0.1s (`Shift` = 1s). |
| `Home` / `End` | Jump playhead to 0 / project duration. |
| `K` | Add a camera key on the selected camera at the playhead from your current player view. |
| `E` | Add an expression key at the playhead. |
| `Delete` / `Backspace` | Delete the selected key or shot. |
| `Enter` | Apply inspector field edits. |
| `Ctrl+S` | Save the project under the name/FPS fields. |
| `Ctrl+Z` / `Ctrl+Y` (or `Ctrl+Shift+Z`) | Undo / redo project edits. |
| `G` | Toggle rule-of-thirds and safe-area guides over the world preview. |

The editor also has toolbar buttons for Play/Pause, Stop, Loop, `+ Cam`, `+ Expr`, `+ Shot`, `Cam: <name>` (cycle
editing camera), Del, zoom `-`/`+`, Fit, Save, New, Open (project browser) and Export. The inspector's **Use View**
button overwrites the selected camera key's pose with your current player view. The SHOT track shows clips and blend
labels; click a clip to edit its camera, start, end and blend in the inspector. Timed expression keys are drawn as
bars on the EXPR track; markers are drawn as pink ticks on the ruler.

## Project JSON

Projects are stored under `<gameDir>/boombox/projects/<name>.json`:

```json
{
  "name": "shortfilm",
  "fps": 60.0,
  "timeScale": 1.0,
  "cameraGaze": 0.8,
  "avatarPath": "/path/to/avatar.vrm",
  "avatarScale": 1.0,
  "worldClip": "scene_take1",
  "cameraKeys": [
    {"time": 0.0, "x": 0.0, "y": 65.0, "z": 0.0, "yaw": 0.0, "pitch": 0.0, "roll": 0.0, "fov": 70.0, "easing": "ease_in_out"}
  ],
  "cameraModifiers": {
    "follow": {"target": "player", "damping": 0.25, "x": 0.0, "y": 0.0, "z": -4.0, "weight": 1.0},
    "lookAt": {"anchored": true, "target": "nearest:24", "damping": 0.2, "x": 0.0, "y": 1.6, "z": 0.0, "weight": 0.7},
    "shake": {"mode": "handheld", "positionAmplitude": 0.08, "rotationDegrees": 1.5, "frequency": 1.2, "seed": 3}
  },
  "cameras": [
    {"name": "close", "keys": [
      {"time": 3.0, "x": 2.0, "y": 65.0, "z": 2.0, "yaw": 45.0, "pitch": 5.0, "roll": 0.0, "fov": 50.0, "easing": "linear"}
    ]}
  ],
  "shots": [
    {"camera": "main", "start": 0.0, "end": 3.0, "blendIn": 0.0, "blendEasing": "ease_in_out"},
    {"camera": "close", "start": 3.0, "end": 6.0, "blendIn": 1.0, "blendEasing": "ease_in_out"}
  ],
  "expressionKeys": [
    {"time": 0.0, "name": "happy", "weight": 0.8},
    {"time": 0.5, "name": "blink", "weight": 1.0, "duration": 0.25, "fadeIn": 0.05, "fadeOut": 0.08}
  ],
  "poseKeys": [
    {"time": 0.5, "preset": "wave", "weight": 1.0, "duration": 2.0, "fadeIn": 0.2, "fadeOut": 0.3},
    {"time": 3.0, "preset": "custom", "weight": 0.6, "duration": 1.0,
     "bones": {"rightUpperArm": [-1.1, 0.0, 0.35], "head": [0.0, 0.2, 0.0]},
     "translations": {"hips": [0.0, 0.05, 0.0]}}
  ],
  "focusKeys": [
    {"time": 0.0, "distance": 14.0, "range": 3.0, "blur": 0.0, "easing": "linear"},
    {"time": 3.0, "distance": 9.0, "range": 1.2, "blur": 6.0, "easing": "ease_in_out"}
  ],
  "ragdollKeys": [
    {"time": 4.0, "duration": 1.5, "weight": 1.0, "impulseX": 0.2, "impulseY": 0.0, "impulseZ": -0.6, "seed": 7}
  ],
  "ikTargets": [
    {"chain": "rightHand", "x": 11.2, "y": 66.4, "z": 6.0, "weight": 0.8}
  ],
  "subsequences": [
    {"name": "intro", "start": 0.0, "speed": 1.0, "camera": true,
     "project": {"name": "intro_cut", "cameraKeys": [], "expressionKeys": []}}
  ],
  "subtitles": [
    {"start": 0.5, "end": 2.5, "text": "Hello, VRM!", "position": "bottom"},
    {"start": 3.0, "end": 5.0, "text": "Styled lyric", "position": "center",
     "style": {"font": "Lobster Two", "scale": 1.6, "color": "#FFF3DA", "bold": true, "italic": true, "fade": 140}}
  ],
  "markers": [
    {"time": 3.0, "label": "cut", "message": "Close-up shot"}
  ],
  "hits": [
    {"time": 3.0, "kind": "zoom", "strength": 0.06, "decay": 0.22}
  ],
  "takes": [
    {"name": "chorus", "start": 12.0, "duration": 8.5}
  ],
  "speedKeys": [
    {"time": 3.0, "speed": 1.0},
    {"time": 3.5, "speed": 0.05}
  ],
  "audio": {"file": "theme.wav", "startOffset": 0.0, "volume": 0.8, "duration": 6.0},
  "render": {
    "aspect": "16:9", "fit": "crop", "width": 1920, "height": 1080, "supersample": 2,
    "crf": 18, "preset": "medium", "rangeStart": 0.0, "rangeEnd": 0.0,
    "brightness": 0.0, "contrast": 1.0, "saturation": 1.0, "gamma": 1.0,
    "vignette": 0.25, "grain": 3.0, "fadeIn": 0.4, "fadeOut": 0.6, "burnSubtitles": true,
    "antiAliasing": true, "ambientOcclusion": 0.3, "rayTracing": 0.2, "freezeWorld": false, "keepFrames": true
  }
}
```

Times are seconds. The root `cameraKeys` / `expressionKeys` / `cameraModifiers` fields describe the `main` camera, so
1.0 projects load unchanged; extra cameras live in `cameras`. `shots` is sorted by start time; `blendIn > 0` samples
the previous shot's camera and the active camera during the first `blendIn` seconds and blends their transforms with
`blendEasing`. With no `shots`, the `main` camera drives the whole timeline.

Legacy expression keys (no `duration`) hold from their start time and the latest one at or before the current time is
the baseline; a blank `name` or `weight` 0 clears it. Timed keys (`duration > 0`) are active over
`[time, time + duration]` with optional `fadeIn` / `fadeOut` and can overlap the baseline and each other. Boombox
evaluates the full mix; Celerant's `setExpressions` hook applies all active values with VRM 1.0 override rules when
available, otherwise the strongest active expression is applied.

`poseKeys` are timed (duration > 0) weighted pose gestures using the same fade envelopes. A key without `bones` uses
its built-in `preset` (with procedural motion for `wave`, `dance`, `cheer` and `bow`); a key with `bones` supplies
custom humanoid Euler deltas in radians (`{ "bone": [x, y, z] }`) composed in each bone's parent-rest space, and
optional `translations` supply per-bone local translation deltas in model units (`{ "hips": [x, y, z] }`).
Celerant's `setPoseOverride` drives these while idle breathing/sway layers and spring-bone physics keep running.
`worldClip` names a clip under `<gameDir>/boombox/world/<name>.json` whose entity/block tracks are replayed with the
timeline during preview/editor/export and restored when playback ends.
`cameraGaze` (0..1) blends the procedural head/neck aim-IK layer toward the sampled camera. `focusKeys` interpolate
depth-of-field focus distance (blocks), in-focus half-width and blur radius (pixels at 1080p); `blur: 0` disables
depth of field for that key. `lookAt.anchored=false` makes the look-at target an absolute world waypoint rather than
a player-relative offset. `lookAt.target` / `follow.target` accept `player`, `entity:<uuid>`, `nearest[:radius]` and
`type:<namespace:id>[:radius]`; optional `damping` (seconds, 0..5) gently smooths the resolved anchor. `ragdollKeys`
add timed procedural ragdoll impulses (`impulseX/Y/Z`, `seed`). `ikTargets` hold world-space hand/foot two-bone IK
targets (`rightHand`, `leftHand`, `rightFoot`, `leftFoot`) with a blend weight. `subsequences` embed nested projects
with `start`, `speed` (0.1..4.0) and a `camera` override flag; nesting is capped at four levels.
`antiAliasing`, `ambientOcclusion`, `rayTracing` and `freezeWorld` control the post effect and export freeze;
`timeScale` (0.1..4.0) dilates preview/export time and audio tempo. `hits` start at full `strength` and fade within
`decay` seconds; at one moment the strongest hit of a kind wins. `speedKeys` set how fast the world runs, blended
linearly from key to key. `takes` play `<gameDir>/boombox/takes/<name>.json`: where they overlap, the one that starts last
wins, and a take goes over `poseKeys`, camera gaze, and `ikTargets`.

Subtitles are written as `captions.ass` beside the exported frames and burned in by ffmpeg unless `burnSubtitles` is
false. Audio paths are resolved relative to `<gameDir>/boombox/audio`; absolute paths and `..` traversal are rejected.
`roll` and arbitrary `fov` values can be edited directly in the JSON or in the editor inspector.

## Build & test

Requirements: JDK 25 and Git. Client GameTests also need a graphical session with OpenGL (a local desktop, or Xvfb +
software OpenGL on Linux).

```bash
sh gradlew :common:test               # unit tests for timeline math, studio tracks, lip-sync, ffmpeg/ASS pipeline and history
sh gradlew :fabric:build :neoforge:build   # compiles common/Fabric/NeoForge and packages mod jars

# Client GameTests (launch a real Minecraft 26.3 client, create a test world and run the suite)
sh gradlew :fabric:runClientGameTest   # or: sh gradlew runFabricClientGameTest
sh gradlew :neoforge:runClientGameTest # or: sh gradlew runNeoForgeClientGameTest
sh gradlew runClientGameTests          # both suites
```

On Windows use `gradlew.bat` instead of `sh gradlew`.

Outputs:

- `fabric/build/libs/celerant_boombox-fabric-1.3.0.jar`
- `neoforge/build/libs/celerant_boombox-neoforge-1.3.0.jar`

The client GameTests cover:

- `/boombox` command tree, argument completion, error paths and registration in the loader's real client command
  dispatcher (Fabric `ClientCommands`, NeoForge `ClientCommandHandler`).
- Recording camera/expression keys from the live camera, saving, loading, renaming and listing projects.
- Playback camera position/yaw/FOV override through the `Camera` mixin, expression-track sync with the Celerant
  bridge safely no-op'ing when Celerant is absent, and HUD/camera-type hide + restore (including not overriding a
  user-selected perspective or already-hidden HUD).
- The timeline editor screen: opening via `/boombox editor`, scrubbing camera samples, adding/retiming/deleting
  camera and expression keys, play/pause preview and cleanup on close.
- Studio features: new command branches, extra camera tracks, follow/look-at/world-waypoint/shake rigs, shot
  cuts/blends, subtitle and marker tracks, WAV audio bed + generated lip-sync keys, render settings, the preview
  overlay (letterbox, subtitles, fades, marker firing), editor camera selector, `+ Shot`, shot inspector/undo-redo,
  pose/focus/time-scale/freeze/render-AA-AO/rays commands, ragdoll/IK/VMD-import/nested-sequence/world-clip commands,
  entity target/damping commands, world clip block-change capture + replay apply/restore, the cinematic post-effect
  chain (FXAA + DOF + ray-marched AO + ray-marched reflections), freeze-world export, the batch render queue and
  cleanup.
- Roll orientation regression (nonzero roll composes with yaw/pitch instead of overwriting the view).
- `FrameExporter` frame-count/path planning, direct PNG capture and the full `/boombox export` frame-capture
  lifecycle; ffmpeg encoding runs when `ffmpeg` is on `PATH`.
- `CelerantBridge` graceful behavior without Celerant, plus a live Celerant runtime integration test when Celerant
  1.7.0 and a fixture are supplied (`-PboomboxCelerantJar=... -PboomboxMcgltf*=...
  -PboomboxCelerantFixture=...`): loads a real VRM, verifies expression mixing, manual pose override with translation
  deltas, actual avatar `skeletonProfile()` joints, spring-bone physics enable/restore and playback cleanup. This
  combined run is exercised on **both Fabric and NeoForge** (NeoForge `26.3.0.119` + Architectury `22.1.7`) with
  Celerant 1.7.0 + MCglTF 26.3-2.6.1.
- VR, when the jars of Vivecraft and Celerant Vivecraft are given on top (`-PboomboxVivecraftJar=...
  -PboomboxCelerantVivecraftJar=...`): this run replaces the normal suite. It turns on Vivecraft's headset-less driver,
  records and plays a take, films by hand, and exports the take with VR off.

A crash ends a GameTest run at once: the error windows of both loaders are turned off for these tasks.

Unit tests (67) cover timeline sampling, performance takes and hand-held camera paths, extended easings,
multi-camera shot cuts/blends, follow/look-at/shake
modifiers with entity targets and stateful damping, layered/faded expressions, pose blending + procedural gesture
motion, procedural ragdoll settling/serialization, analytic two-bone IK reach + blending + avatar-specific skeleton
profiles, VMD binary parsing (Bezier curves, bone translations, camera/morph/bone import), nested subsequence time
remapping and depth limits, world clip entity interpolation/block state timelines/serialization and store, focus
interpolation, world waypoint targeting, time dilation, JSON round-trips, render settings validation (including
rays), ffmpeg command construction (supersampling, aspect fit/crop, grade, fades, subtitles, audio, atempo/time
scale), ASS subtitle writing, WAV parsing, lip-sync generation, audio path resolution, project undo/redo history and
`FrameExporter` planning.

Celerant is optional in the dev runtime: if it is not installed, the GameTests verify the bridge's safe absence
behavior and still exercise the camera/export/expression timeline paths. The suite exits cleanly with `halt(0)` after
passing because Architectury's dev transformer leaves non-daemon worker pools running at shutdown.

Fabric GameTests use Loom's `fabricApi.configureTests` client GameTest source set (`fabric/src/gametest`, entrypoint
`fabric-client-gametest`). NeoForge uses a client harness mod (`neoforge/src/gametest`) that builds a helper jar into
`neoforge/build/gametest/` and runs through the `clientGameTest` run configuration. Shared scenario code lives in
`common/src/gametest/java`.

## Gallery regeneration

The gallery screenshots and social preview are reproducible:

```bash
# Rebuild the README gallery from a real Fabric client GameTest run (normal tests do not write files)
./gradlew :fabric:runClientGameTest -PboomboxGalleryDir="$PWD/docs/gallery" \
  -PboomboxGalleryAvatar="$PWD/assets/mv/shino.vrm" \
  -PboomboxCelerantJar=/path/to/Celerant-Fabric-1.7.0.jar \
  -PboomboxMcgltfFabric=/path/to/MCglTF-Fabric-26.3-2.6.1.jar

# The film at the top of this page: see docs/mv/night-shift.md

# Rebuild the mod icon, the logos in docs/branding, and docs/social-preview.png (requires Pillow)
python scripts/generate_brand_assets.py
```

## FAQ & troubleshooting

**Does Boombox replay the world like Flashback?**
Boombox now records and replays client-observed world state alongside the acting timeline:
`/boombox world record start <name>` captures entity transforms (64-block radius, 20 Hz) and block changes,
`/boombox world record stop` saves/attaches the clip, and preview/editor/export reconstruct the recorded world while
restoring the live world when playback stops. `/boombox sequence add` supports nested subsequence timelines
(camera/expression/pose/focus) and `render freeze on` freezes client-side world/entity/particle ticking during export.
Raw server network packets, inventories, sounds and particles are not captured; world clips store reconstructed
entity + block state.

**Do I need Celerant?**
No for camera recording, the editor, preview and export. You need Celerant with a loaded VRM avatar for expression
keys to drive the avatar; without it, expression keys are still stored/edited and the camera works.

**My export has PNG frames but no `cinematic.mp4`?**
Install `ffmpeg` and make sure `ffmpeg -version` works in a terminal, then restart Minecraft so `PATH` is refreshed.
The frame sequence is kept under `boombox/exports/<shot>-<timestamp>/frames/`. Subtitle burn-in needs an `ffmpeg`
build with the `subtitles` filter (libass); distro builds without libass can encode the video by disabling
`render subtitles off`, but captions will not be burned into the MP4.

**`F6` does not open the editor?**
Join a world first and stop recording/playback/export (`/boombox stop`). If another mod binds `F6`, rebind
**Open Boombox Editor** under Options → Controls → Miscellaneous.

**Where are my projects, audio and exports?**
Inside your Minecraft game directory: `boombox/projects/*.json`, `boombox/audio/` (audio beds and WAVs for lip-sync)
and `boombox/exports/<shot>-<time>/` (frames, `captions.ass`, `cinematic.mp4`).

**Why does my shot look wrong after editing roll?**
Update to 1.0.0+ — earlier code overwrote yaw/pitch with roll; roll now composes correctly with yaw/pitch.

**Export captured a menu / chat text?**
Export renders live game frames. Keep the game window focused and untouched while exporting; do not open screens,
chat or pause menus during capture.

**Does it work in multiplayer?**
It is a client-side mod and runs on any server (avatar/expressions are local to your client). Server-side replay is
not required.

**Do layered expressions show at the same time on my avatar?**
Yes with Celerant 1.3.4+: `setExpressionMix(Map)` applies all active expressions together and
honours VRM 1.0 `isBinary` / `overrideMouth` / `overrideBlink` / `overrideLookAt`. If that hook is unavailable,
Boombox falls back to the single strongest active expression. Model-specific names and VRM 0.x/1.0 vowel
names are both supported.

**Can I use non-WAV audio?**
Yes for export and live preview: export muxes MP3/OGG/FLAC with `ffmpeg`, and live preview decodes non-WAV beds to a
cached WAV through `ffmpeg` (WAV plays directly without `ffmpeg`). `/boombox lipsync` still requires WAV for offline
waveform analysis.

**How do I act in VR?**
Install Vivecraft and Celerant Vivecraft, turn VR on and calibrate it before you enter a world, and load an avatar. Set
the music with `/boombox audio set`, then use `/boombox take record chorus 12`, or put the key **Record Body Take** on
Vivecraft's radial menu. Turn VR off in Vivecraft's settings to export. If your movement is late against the music, use
the take again a little earlier, for example `/boombox take remove 1` and `/boombox take use chorus 11.9`.

**Known limits**

- **VR takes**: they hold the body, without fingers and expressions. A body that Celerant's sidecar moves cannot be
  recorded. There is one performer per film, the player.
- **World speed**: your client slows down, but the server does not. In single player, falling blocks and mobs that the
  server moves keep their own pace. Use `render freeze on` or a scene without them.
- **Hardware ray tracing**: Minecraft's Java OpenGL raster renderer does not expose hardware RT/DXR/Vulkan RT,
  path-traced global illumination or DLSS-style ray reconstruction. Boombox provides software screen-space
  ray-marched effects instead: ray-marched ambient occlusion, ray-marched reflections from the depth buffer, depth
  bokeh DOF, FXAA and temporal supersampling.
- **World clip scope**: world replay reconstructs client-observed entity transforms and block states at 20 Hz.
  Raw server network packets, item inventories, sounds, particles and entities outside the recorded radius/not
  present in the client world are not recreated. `render freeze on` + nested subsequences cover deterministic local
  capture.
- **VMD and IK precision**: VMD bone rotations/translations and per-channel Bezier interpolation curves are imported
  (MMD IK/dummy bones and morph groups are not). IK calibrates against Celerant's actual avatar skeleton profile;
  without Celerant (or on older Celerant builds) it falls back to approximate humanoid proportions. Pose/gesture
  presets are authored Euler deltas.
- Celerant integration uses reflection so the mod stays optional; expression mixes, pose override, skeleton profile
  and spring-bone hooks are provided by Celerant **1.3.4+** and MCglTF **26.3-2.5.4+**. Live Celerant + VRM
  integration GameTests pass on both Fabric and NeoForge (NeoForge `26.3.0.119` with Architectury `22.1.7`).
- Follow/look-at resolve `player`, `entity:<uuid>`, `nearest[:radius]` and `type:<id>[:radius]` on the live client
  world. Damping is exponential stateful smoothing reset on seek/playback start/export boundary; pure project sampling
  stays stateless and deterministic.
- Automated coverage includes 67 unit tests, Fabric + NeoForge client GameTests (including world clip block-change
  capture, replay apply and restore), the post-effect shader/chain runtime on both loaders, gallery screenshot
  capture, and live Celerant runtime integration on Fabric and NeoForge with the generated minimal VRM fixture
  (including pose translations and actual skeleton profile). Visual tuning with a specific third-party VRM model and
  Iris ShaderPack remains model-dependent.

## Contributing

Contributions, bug reports, gallery clips and ideas are welcome!

- Read [CONTRIBUTING.md](CONTRIBUTING.md) for setup, project layout, tests and PR expectations.
- Report bugs / request features with the [issue templates](https://github.com/westernbear/celerant_boombox/issues/new/choose).
- Share shots and ask questions in [GitHub Discussions](https://github.com/westernbear/celerant_boombox/discussions).
- Security issues: please follow [SECURITY.md](SECURITY.md) instead of opening a public issue.
- By participating you agree to [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).
- Release history: [CHANGELOG.md](CHANGELOG.md).
- Maintainers: growth/publishing notes live in [docs/publishing/playbook.md](docs/publishing/playbook.md).

If Boombox helps your VRM shots, starring the repository and sharing your clips helps other Celerant users find it.

## License & credits

- **License:** [AGPL-3.0-only](LICENSE).
- **Author:** singlerr / westernbear.
- **Inspiration:** camera-path + export workflow inspired by [Flashback](https://modrinth.com/mod/flashback);
  multi-camera, rig, expression-track and render features researched from Unreal Engine, Unity, VRoid/VRM, MMD,
  Blender and Cascadeur (see [docs/research/tool-feature-research.md](docs/research/tool-feature-research.md)); built
  for [Celerant](https://modrinth.com/mod/celerant) VRM avatars. Not affiliated with or endorsed by any of these
  projects.
- **Film assets:** AvatarSample_D_Darkness and Sendagaya Shino by the VRoid Project (CC0 1.0), motions generated with
  NVIDIA Kimodo, and original music (CC0 1.0). See [assets/mv/CREDITS.md](assets/mv/CREDITS.md).
- **Not an official Minecraft product.** Not approved by or associated with Mojang or Microsoft.
