# Changelog

All notable changes to this project are documented here. The format is based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and this project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.3.0] - 2026-12-25

### Added

- **Act in VR**: with [Celerant Vivecraft](https://github.com/westernbear/celerant-vivecraft), `/boombox take record`
  records your whole body to the music. The take plays back where you recorded it, also without VR and in exports, so you
  can watch it, film it, and act beside it. Takes are files in `boombox/takes/` and are saved in projects as `takes`.
- **Film by hand in VR**: `/boombox take camera` turns the path of Vivecraft's handheld camera into keys of the active
  camera, with adjustable smoothing.
- Two keys without a default binding, **Record Body Take** and **Film Camera by Hand**, to start and stop from inside VR.

### Changed

- While a film plays in VR, the desktop shows the film camera, and the headset keeps your own view without cuts, shakes,
  and post effects.

### Fixed

- Playback in VR did not run: camera, poses, expressions, and music stood still.
- Pose keys did not show on an avatar with a live VR body.
- Export in VR wrote black pictures. Boombox now asks you to turn VR off first.

## [1.2.1] - 2026-12-25

### Changed

- New mod icon, logo, and social card: a pixel-art boombox with a speaker and a camera lens.

## [1.2.0] - 2026-12-25

### Added

- **Beat hits**: `/boombox hit beat <bpm> <start> <end> <kind>` puts an impact on every beat, and `/boombox hit add` a
  single one. Kinds: `zoom`, `split` (colour fringes), `flash`, `invert`, `shake`. They show in the preview, on the ruler
  of the editor, and in exports, and are saved as `hits`.
- **World speed**: `/boombox time speed <time> <speed>` slows, stops, or speeds up the world, particles, spring bones, and
  ShaderPack animation while the camera, poses, and music keep the time of the film. Saved as `speedKeys`.
- `/boombox render frames <keep|delete>`: delete the PNG frames once the MP4 is complete.
- **Styled subtitle cues**: `SubtitleCue` accepts an optional `style` (`font`, `scale`, `color`, `bold`, `italic`,
  `fade` ms). Projects without a style look the same as before.
- **Night Shift**, a 55-second drift-phonk film made with these tools, with its sources and
  [production notes](docs/mv/night-shift.md).

### Changed

- Exports drive the world clock: the world, spring bones, particles, and ShaderPack animation move on by exactly one
  picture per picture, however long it takes to render.
- Tested with Celerant 1.7.0 and MCglTF 26.3-2.6.1. With this MCglTF version, depth of field and ambient occlusion no
  longer blur or cut into toon-shaded avatars.

### Fixed

- The first pictures after a cut no longer show reflections and temporal effects from the shot before, or a world with
  missing chunks. The new place is drawn a few times before it is recorded.
- Two camera keys at one time make a clean cut. The path before and after it no longer bends towards the other shot.
- The editor preview no longer shows your first-person body in front of the film camera.
- Cameras that follow or look at a moving entity no longer stutter at 20 steps per second.
- Exports no longer keep every frame in memory until ffmpeg starts, and write PNG files on several threads.

## [1.1.2] - 2026-12-18

### Added

- Author overlapping text layers with `/boombox title add`. Each has its own normalized position, size,
  spacing, and plain or italic face. F6, playback, and MP4 use the same glyph shapes. Existing captions still load.
- Remove a single title or caption with `/boombox subtitle remove <index>`.

### Fixed

- Subtitle burn-in now accounts for export range and playback speed. Camera sampling during non-1× exports
  now advances at the selected speed. Preview letterbox guides now inscribe the output aspect correctly.

## [1.1.1] - 2026-12-17

### Changed

- Target Celerant 1.3.4 with MCglTF 26.3-2.5.4 for VRM acting on Minecraft 26.3. Celerant 1.3.4 reduces
  repeated CPU skinning and spring-bone calculations during playback. Camera, editor and export still work
  without either mod. NeoForge checks the version of each optional mod when installed.
- Generate both loaders' dependency metadata from the same version properties. Local integration runs now use
  the two loader-specific release jars without separate API or common jars.

## [1.1.0] - 2026-12-16

### Added

- **Celerant 1.3.3 + MCglTF 26.3-2.5.4 integration**: documented compatibility, Fabric/NeoForge optional dependency
  metadata (`celerant >= 1.3.3`), version properties, and combined Fabric/NeoForge GameTests verified against the
  upstream Celerant 1.3.3 / MCglTF 26.3-2.5.4 release jars (anti-aliased toon outlines/rim from MCglTF 2.5.4).
- **Real-avatar gallery**: `GalleryCapture` now copies and loads the CC0 Sendagaya Shino VRM through Celerant, places
  it on the cherry plaza, drives the avatar with the mod's pose/expression tracks, and captures live playback and
  editor screenshots with the avatar visible (`docs/gallery/06-avatar-preview-wave.png`,
  `docs/gallery/07-avatar-preview-wide.png`).
- **Neon Blossom dance MV** (produced with the `render-cinematic-music-video` skill workflow using only Boombox's
  in-game timeline, VRM acting, caption and ffmpeg export pipeline): 22.5s / 128 BPM / 9:16 1080x1920 vertical master
  with 12-bar three-act choreography, beat-locked hard cuts, layered expressions and lip-sync, hook caption on the
  chorus drop, brand end card, and bundled CC0 Shino VRM + CC0 music assets under `assets/mv/`.
- CurseForge description export (`docs/publishing/curseforge-description.md`) with real-avatar gallery and MV still.

- Multi-camera projects (`cameras`, `cameraModifiers`) and a shot track (`shots`) with hard cuts (`blendIn` 0) and
  eased camera-transform blends, modelled on Unreal's Camera Cut Track and Unity Cinemachine Shot Clips.
- Cinemachine-style per-camera modifiers: follow (player-relative offset/weight), look-at (player-relative target
  and blend weight) and deterministic procedural shake (`handheld` and decaying `impact` modes).
- Extended easing family: `sine_in_out`, `expo_in_out`, `back_out`, `bounce_out`, `elastic_out`.
- Layered VRM expression timeline: timed keys with `duration`, `fadeIn` and `fadeOut` overlap the legacy baseline
  (emotion + blink + lip-sync). Celerant bridge supports an optional `setExpressions(Map)` hook and falls back to the
  dominant active expression.
- WAV audio pipeline: dependency-free PCM WAV reader, offline lip-sync key generator (VRM 1.0 `aa/ih/ou/ee/oh` and
  0.x `a/i/u/e/o` name detection), audio-bed metadata under `boombox/audio/`, best-effort live WAV preview and
  ffmpeg audio mux/volume/offset support.
- Subtitle cues, marker events and a HUD preview overlay (aspect-ratio letterbox bars, subtitle/title rendering,
  fade-to-black preview); markers appear on the timeline ruler and post chat messages during playback.
- Render settings and export pipeline: aspect presets, resolution, pad/crop fit, x264 CRF/preset, colour grade,
  vignette, grain, fade in/out, ASS subtitle burn-in (`captions.ass`), temporal supersampling (`supersample`) and
  export time range.
- Timeline editor: camera selector, `+ Shot` button and SHOT track with inspector, timed-expression bars, marker
  ticks, rule-of-thirds/safe-area guides (`G`) and project undo/redo (`Ctrl+Z` / `Ctrl+Y`).
- Commands: `/boombox camera ...`, `/boombox shot ...`, `/boombox subtitle ...`, `/boombox marker ...`,
  `/boombox audio ...`, `/boombox lipsync ...`, `/boombox render ...` and `/boombox expr timed ...`.
- Research notes and feature mapping in `docs/research/tool-feature-research.md`.
- Unit tests for multi-camera shots, modifiers, layered expressions, extended easings, render settings, ffmpeg
  command filters, ASS writing, WAV parsing/lip-sync, audio path security and undo/redo history; Fabric and NeoForge
  client GameTests cover the new command branches, editor shot/undo flow, audio/lip-sync and the preview overlay.
- Humanoid pose track (`poseKeys`): timed preset gestures (`idle`, `wave`, `bow`, `cheer`, `point`, `think`,
  `dramatic`, `dance`) with procedural motion loops and custom per-bone Euler deltas, blended by weight/fades and
  driven through the extended Celerant `setPoseOverride` API while idle breathing/sway and spring-bone physics run.
- Procedural head/neck aim-IK toward the camera (`cameraGaze`, `/boombox pose lookat <weight>`).
- Real depth-buffer depth-of-field focus track (`focusKeys`, `/boombox focus ...`), FXAA anti-aliasing
  (`render aa`), screen-space ray-marched ambient occlusion (`render ao`) and the `celerant_boombox:cinematic`
  post-effect chain with dynamic per-frame uniforms; the effect also runs during frame export.
- Time dilation (`timeScale`, `/boombox time scale`), client world/entity freeze during export (`render freeze`),
  batch render queue (`queue add/start/list/clear`) and absolute world-waypoint look-at (`camera lookatworld`).
- Non-WAV live audio preview via ffmpeg-to-WAV caching; `ffmpeg` muxing follows time dilation with `atempo`.
- Extended Celerant integration hooks used through reflection: `setExpressions(Map)`, `setPoseOverride(Map)`,
  `clearPoseOverride`, `springBonesEnabled` and `setSpringBoneEnabled`.
- Live Celerant runtime integration GameTest (real Celerant 1.3.3 jar + VRM fixture) on **both
  Fabric and NeoForge**, plus an optional staging harness (`-PboomboxCelerantJar`, `-PboomboxCelerantFixture`, ...).
- VMD (MikuMikuDance) importer (`/boombox import vmd <file> [all|camera|motion|morph]`): parses Shift-JIS bone/morph
  names, converts camera keys, maps morph names to VRM 1.0/0.x expressions and resamples bone rotations into slerped
  30 fps humanoid pose keys.
- World-space two-bone IK (`ikTargets`, `/boombox ik set <hand|foot> <left|right> <x> <y> <z> [weight]`) solving
  shoulder-elbow-hand and hip-knee-foot chains in parent-rest Euler deltas and blending with pose/aim-IK tracks.
- Procedural ragdoll authoring (`ragdollKeys`, `/boombox ragdoll add <time> <duration> [weight] [seed]`) with
  deterministic impulse-driven stumble and limp settling while Celerant spring-bone physics keeps simulating.
- Nested subsequences (`subsequences`, `/boombox sequence add <project> <start> [speed] [on|off]`): embeds saved
  projects' camera/expression/pose/focus tracks with time remapping, up to four nesting levels; `off` layers
  animations only.
- Camera target specs (`follow.target` / `lookAt.target`) supporting `player`, `entity:<uuid>`, `nearest[:radius]` and
  `type:<id>[:radius]` resolved in the live client world, plus stateful exponential damping (`camera damping`,
  follow/lookAt `damping` seconds) that resets on seeks/playback start/export.
- Screen-space ray-marched reflections (`render rays <0..1>`, `render.rayTracing`) added to the `celerant_boombox:cinematic`
  post chain alongside ray-marched AO/DOF/FXAA; depth-normal view-space ray marching with Fresnel weighting.
- 48 unit tests (VMD parser/import, IK reach/blending/skeleton profile, ragdoll settling, nested subsequences,
  targeting/damping, rays, world clip sampling/store); Fabric and NeoForge combined Celerant runtime GameTests pass.
- Toolchain: Architectury API `22.1.7` and NeoForge `26.3.0.119`; restored NeoForge Celerant runtime compatibility.
- World clip recording/replay (`worldClip`, `/boombox world record start|stop`, `world use|clear|list|status`):
  records client-observed entity transforms (64-block radius, 20 Hz) and block changes via a `ClientLevel.setBlock`
  mixin to `boombox/world/<name>.json`, replays interpolated entities and reconstructed block states during
  preview/editor/export with backward seeking, and restores original blocks/entity transforms when playback stops.
- VMD bone local translations and per-channel cubic Bezier interpolation curves: `PoseKeyframe`/`PoseState` carry
  optional `translations`, Celerant exposes `setPose(eulerDeltas, translationDeltas)` and `VrmRig` applies pose
  translation deltas (`writeTranslation` slot); VMD center/root motion is scaled from MMD units to meters.
- Avatar-specific IK: Celerant exposes `skeletonProfile()` with actual humanoid rest joint positions in canonical
  avatar-local space (after arm-down stance); Boombox `TwoBoneIk.SkeletonProfile` calibrates root position, limb
  lengths and per-bone rest directions from it (with default fallback when Celerant is absent).
- 48 unit tests (Bezier/translation VMD import, world clip sampling/serialization/store, skeleton-profile IK) and
  expanded Fabric/NeoForge GameTests for world clip capture/replay and Celerant pose translation + skeleton profile.
- Gallery demo project now includes wave pose, camera-gaze aim, focus pulls and the SHOT track; gallery screenshots
  regenerated.

### Changed

- Version bumped to `1.1.0`; README, Modrinth listing kit, CurseForge description and research notes updated for
  Celerant 1.3.3 / MCglTF 26.3-2.5.4, the live-avatar gallery, and the Neon Blossom MV.



## [1.0.0] - 2026-12-15

### Added

- Keyframed cinematic camera tracks: position, yaw, pitch, roll, FOV and per-segment easing (`linear`, `ease_in`,
  `ease_out`, `ease_in_out`, `step`) sampled with time-aware cubic Hermite interpolation and wrapped yaw.
- VRM expression track for Celerant avatars (`happy`, `angry`, blink presets, custom clear keys) driven through a
  best-effort reflective bridge; camera and export still work without Celerant installed.
- Flashback-style in-game timeline editor (`F6` or `/boombox editor`):
  camera and expression tracks, ruler, draggable/scrubbable playhead, keyframe retiming with `Shift` snapping,
  zoom/pan, play/pause/loop preview, project browser, camera/expression inspector, `+ Cam` (captures live player
  view), `+ Expr`, `Use View`, delete, save/new/open and export buttons.
- Realtime preview and fixed-rate frame export (PNG sequence + `ffmpeg` `cinematic.mp4` when available).
- Client-side `/boombox` commands: `record start/stop`, `key`, `expr`, `expr clear`, `play`, `export`, `editor`,
  `stop`, `project new/save/load/list`, `status`.
- JSON project storage under `<gameDir>/boombox/projects/<name>.json` with name validation and sorted keyframes.
- Fabric and NeoForge (Architectury multiloader) builds for Minecraft 26.3 / Java 25.
- Unit tests for timeline math/JSON/export planning and shared Fabric + NeoForge client GameTests (commands, project
  round-trip, playback camera/FOV override + HUD/camera restore, editor screen, roll orientation, frame export).
- README gallery screenshots, mod icon, social preview, CI/release workflows and community health files.

### Fixed

- Rolling the camera no longer overwrites yaw/pitch orientation (roll is now composed onto the view rotation).

[1.3.0]: https://github.com/westernbear/celerant_boombox/releases/tag/v1.3.0
[1.2.1]: https://github.com/westernbear/celerant_boombox/releases/tag/v1.2.1
[1.2.0]: https://github.com/westernbear/celerant_boombox/releases/tag/v1.2.0
[1.1.2]: https://github.com/westernbear/celerant_boombox/releases/tag/v1.1.2
[1.1.1]: https://github.com/westernbear/celerant_boombox/releases/tag/v1.1.1
[1.1.0]: https://github.com/westernbear/celerant_boombox/releases/tag/v1.1.0
[1.0.0]: https://github.com/westernbear/celerant_boombox/releases/tag/v1.0.0
