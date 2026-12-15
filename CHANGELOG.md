# Changelog

All notable changes to this project are documented here. The format is based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and this project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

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

[1.0.0]: https://github.com/westernbear/celerant_boombox/releases/tag/v1.0.0
