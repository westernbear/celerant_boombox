<p align="center">
  <img src="docs/social-preview.png" alt="Celerant Boombox — cinematic camera paths, VRM expression tracks and an in-game timeline editor for Minecraft 26.3" width="100%">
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

**Record keyframed cinematic camera shots and VRM expression tracks for [Celerant](https://modrinth.com/mod/celerant)
avatars, edit them in a Flashback-style in-game timeline editor, preview them live, and export PNG sequences or an
MP4 with `ffmpeg`.**

Celerant Boombox is a client-side addon for Celerant (VRM avatars in Minecraft) and a lightweight, VRM-focused take
on the camera-path + export workflow of [Flashback](https://modrinth.com/mod/flashback). Instead of replaying world
packets, it replays a camera path and drives your local Celerant VRM avatar's expressions while you act out the shot
live. Built for **Minecraft 26.3 / Java 25** on **Fabric** and **NeoForge** (Architectury multiloader).

> **New here?** Press `F6` in a world (or run `/boombox editor`) to open the timeline editor, and see the
> [Gallery](#gallery) below. Start from [Releases](https://github.com/westernbear/celerant_boombox/releases/latest)
> for ready-to-drop mod jars.

## Why Celerant Boombox?

- **Made for VRM acting** — camera paths and expression tracks are edited together, so the avatar's face changes on
  the same timeline as the shot.
- **Edit visually, not just by command** — scrub, drag keyframes, tweak easing/FOV/pose and preview live against the
  world behind the editor.
- **Works without Celerant** — the Celerant bridge is optional reflection; camera recording, the editor, preview and
  export still work if Celerant is not installed.
- **Exports real frames** — fixed-rate PNG capture and automatic `cinematic.mp4` encoding with `ffmpeg` when present.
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

In-game editor screenshots captured at 1280×720 (GUI scale 2) while scrubbing the `gallery_demo` project:

| Timeline & camera inspector | Expression inspector |
|---|---|
| ![Timeline editor with a camera key selected](docs/gallery/01-timeline-camera.png) | ![Expression key inspector](docs/gallery/02-expression-inspector.png) |
| **Project browser** | **Zoomed playback preview** |
| ![Project browser overlay](docs/gallery/03-project-browser.png) | ![Zoomed timeline during preview playback](docs/gallery/04-playback-zoomed.png) |
| **Wide end shot** | |
| ![Wide camera view with the final key selected](docs/gallery/05-wide-end-key.png) | |

## Features

- **Camera path**: records camera position, yaw, pitch, roll and FOV at marked moments; samples a smooth time-aware
  cubic Hermite path with per-segment easing (`linear`, `ease_in`, `ease_out`, `ease_in_out`, `step`) and wrapped yaw.
- **VRM specialization**: uses the Celerant public API (through reflection, so Celerant stays optional) to snapshot
  the loaded avatar path/scale, auto-enable avatar mode during playback, hide the first-person hand/HUD so the VRM
  avatar is the subject, and drive Celerant morph expressions (e.g. `happy`, `angry`, blink presets) from a timeline.
  Expression state is restored when playback stops.
- **Timeline editor UI**: a Flashback-style in-game editor (press `F6` or run `/boombox editor`) shows the camera and
  expression tracks on a zoomable, scrollable timeline. Scrub with the mouse, drag keyframes to retime them, add keys
  at the playhead (`+ Cam` snapshots your live player view, `+ Expr` adds an expression key), delete keys, and edit
  camera/expression fields in the inspector (time, position, yaw/pitch/roll, FOV, easing, expression name/weight).
  The world stays visible behind the editor and the camera preview scrubs live. Buttons cover Play/Pause, loop
  playback, Fit, Save/New/Open (project browser) and Export.
- **Preview**: plays the camera path in real time while you keep controlling the avatar and world.
- **Export**: renders the project at a fixed frame rate (frame time = `frameIndex / fps`), captures one PNG per
  rendered frame, then runs `ffmpeg` to produce `cinematic.mp4`. Without `ffmpeg` the PNG frames are still kept.
- **Projects**: saved as JSON under `<gameDir>/boombox/projects/<name>.json`. Project names are restricted to
  `[A-Za-z0-9_-]{1,64}`.

## Compatibility

| Component | Requirement |
|---|---|
| Minecraft | Java Edition **26.3** |
| Java | **25** |
| Fabric | Fabric Loader `0.20.1+`, Fabric API `0.169.4+26.3` |
| NeoForge | NeoForge `26.3.0.41-beta` or newer `26.3.x` |
| Side | **Client-side** only (safe to use on singleplayer or any server) |
| Celerant | `1.3.0+` recommended for VRM expressions (optional for camera/editor/export) |
| `ffmpeg` | Optional, on `PATH` for automatic `cinematic.mp4` encoding |

Supported mods: [Celerant](https://modrinth.com/mod/celerant) (VRM avatars). Celerant's own dependencies (for
example MCglTF, plus Fabric API / Iris / OneConfig on Fabric) are required as described on its mod page.

## Installation

1. Install **Minecraft 26.3**, **Java 25** and either **Fabric Loader 0.20.1+** or **NeoForge 26.3**.
2. Install [Celerant](https://modrinth.com/mod/celerant) 1.3.0+ and its dependencies if you want VRM expressions.
3. Download the jar for your loader from [Releases](https://github.com/westernbear/celerant_boombox/releases/latest),
   [Modrinth](https://modrinth.com/mod/celerant-boombox) or
   [CurseForge](https://www.curseforge.com/minecraft/mc-mods/celerant-boombox) and drop it into your `mods/` folder:
   - Fabric: `celerant_boombox-fabric-1.0.0.jar` (requires Fabric API)
   - NeoForge: `celerant_boombox-neoforge-1.0.0.jar`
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

## Commands

All commands are client-side (`/boombox ...`):

| Command | Purpose |
|---|---|
| `/boombox record start <name>` | Start a fresh recording timer and project. |
| `/boombox key [easing] [roll]` | Add a camera key at the current camera view and elapsed time. |
| `/boombox expr <name> [weight]` | Add an expression key at the current elapsed time and try it on Celerant now. |
| `/boombox expr clear` | Add a key that clears the active expression. |
| `/boombox record stop` | Stop recording, snapshot avatar metadata and save the project. |
| `/boombox play` | Realtime preview of the camera/expression timeline. |
| `/boombox export [fps]` | Fixed-rate frame export + ffmpeg encode (default project fps, 60). |
| `/boombox editor` | Open the timeline editor UI (also bound to `F6`). |
| `/boombox stop` | Stop recording/playback/export. |
| `/boombox project new <name>` | Replace the in-memory project. |
| `/boombox project save [name]` | Save (optionally renaming) the current project. |
| `/boombox project load <name>` | Load a saved project. |
| `/boombox project list` | List saved projects. |
| `/boombox status` | Show project, playback state and Celerant avatar info. |

Easing values: `linear`, `ease_in`, `ease_out`, `ease_in_out`, `step`.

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
| `K` | Add a camera key at the playhead from your current player view. |
| `E` | Add an expression key at the playhead. |
| `Delete` / `Backspace` | Delete the selected key. |
| `Enter` | Apply inspector field edits. |
| `Ctrl+S` | Save the project under the name/FPS fields. |

The editor also has toolbar buttons for Play/Pause, Stop, Loop, `+ Cam`, `+ Expr`, Del, zoom `-`/`+`, Fit, Save,
New, Open (project browser) and Export. The inspector's **Use View** button overwrites the selected camera key's
pose with your current player view.

## Project JSON

Projects are stored under `<gameDir>/boombox/projects/<name>.json`:

```json
{
  "name": "shot1",
  "fps": 60.0,
  "avatarPath": "/path/to/avatar.vrm",
  "avatarScale": 1.0,
  "cameraKeys": [
    {"time": 0.0, "x": 0.0, "y": 65.0, "z": 0.0, "yaw": 0.0, "pitch": 0.0, "roll": 0.0, "fov": 70.0, "easing": "ease_in_out"}
  ],
  "expressionKeys": [
    {"time": 1.0, "name": "happy", "weight": 1.0}
  ]
}
```

Times are seconds. The latest expression key at or before the current time wins; a blank `name` or `weight` 0
clears it. `roll` and arbitrary `fov` values can be edited directly in the JSON or in the editor inspector. Celerant
supports one active expression at a time, so overlapping expression keys behave as a latest-key-wins track.

## Build & test

Requirements: JDK 25 and Git. Client GameTests also need a graphical session with OpenGL (a local desktop, or Xvfb +
software OpenGL on Linux).

```bash
sh gradlew :common:test               # unit tests for timeline math, JSON store and export planning
sh gradlew :fabric:build :neoforge:build   # compiles common/Fabric/NeoForge and packages mod jars

# Client GameTests (launch a real Minecraft 26.3 client, create a test world and run the suite)
sh gradlew :fabric:runClientGameTest   # or: sh gradlew runFabricClientGameTest
sh gradlew :neoforge:runClientGameTest # or: sh gradlew runNeoForgeClientGameTest
sh gradlew runClientGameTests          # both suites
```

On Windows use `gradlew.bat` instead of `sh gradlew`.

Outputs:

- `fabric/build/libs/celerant_boombox-fabric-1.0.0.jar`
- `neoforge/build/libs/celerant_boombox-neoforge-1.0.0.jar`

The client GameTests cover:

- `/boombox` command tree, argument completion, error paths and registration in the loader's real client command
  dispatcher (Fabric `ClientCommands`, NeoForge `ClientCommandHandler`).
- Recording camera/expression keys from the live camera, saving, loading, renaming and listing projects.
- Playback camera position/yaw/FOV override through the `Camera` mixin, expression-track sync with the Celerant
  bridge safely no-op'ing when Celerant is absent, and HUD/camera-type hide + restore (including not overriding a
  user-selected perspective or already-hidden HUD).
- The timeline editor screen: opening via `/boombox editor`, scrubbing camera samples, adding/retiming/deleting
  camera and expression keys, play/pause preview and cleanup on close.
- Roll orientation regression (nonzero roll composes with yaw/pitch instead of overwriting the view).
- `FrameExporter` frame-count/path planning, direct PNG capture and the full `/boombox export` frame-capture
  lifecycle; ffmpeg encoding runs when `ffmpeg` is on `PATH`.
- `CelerantBridge` graceful behavior without Celerant, plus conditional Celerant checks when the mod is present.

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
# Rebuild the README gallery from a real Fabric client GameTest run (optional property; normal tests do not write files)
./gradlew :fabric:runClientGameTest -PboomboxGalleryDir="$PWD/docs/gallery"

# Rebuild icon.png (Fabric + NeoForge resources) and docs/social-preview.png (requires Pillow)
python scripts/generate_brand_assets.py
```

## FAQ & troubleshooting

**Does Boombox replay the world like Flashback?**
No. It records and replays a camera/expression timeline over the live world while you act out the shot. World packet
recording/replay is out of scope for now.

**Do I need Celerant?**
No for camera recording, the editor, preview and export. You need Celerant with a loaded VRM avatar for expression
keys to drive the avatar; without it, expression keys are still stored/edited and the camera works.

**My export has PNG frames but no `cinematic.mp4`?**
Install `ffmpeg` and make sure `ffmpeg -version` works in a terminal, then restart Minecraft so `PATH` is refreshed.
The frame sequence is kept under `boombox/exports/<shot>-<timestamp>/frames/`.

**`F6` does not open the editor?**
Join a world first and stop recording/playback/export (`/boombox stop`). If another mod binds `F6`, rebind
**Open Boombox Editor** under Options → Controls → Miscellaneous.

**Where are my projects and exports?**
Inside your Minecraft game directory: `boombox/projects/*.json` and `boombox/exports/<shot>-<time>/`.

**Why does my shot look wrong after editing roll?**
Update to 1.0.0+ — earlier code overwrote yaw/pitch with roll; roll now composes correctly with yaw/pitch.

**Export captured a menu / chat text?**
Export renders live game frames. Keep the game window focused and untouched while exporting; do not open screens,
chat or pause menus during capture.

**Does it work in multiplayer?**
It is a client-side mod and runs on any server (avatar/expressions are local to your client). Server-side replay is
not required.

**Known limits**

- No world packet recording/replay, audio capture, motion blur, or freezing world/entity animation per exported frame.
- Celerant internals (`setExpression`, `clearExpression`, `setAvatarEnabled`) are package-private, so expression control
  goes through reflection and is best-effort across Celerant releases.
- Automated coverage includes unit tests and real Fabric + NeoForge client GameTests; a visual check with Celerant and
  a specific VRM model still needs a machine with Celerant installed.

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
- **Inspiration:** camera-path + export workflow inspired by [Flashback](https://modrinth.com/mod/flashback); built
  for [Celerant](https://modrinth.com/mod/celerant) VRM avatars. Not affiliated with or endorsed by either project.
- **Not an official Minecraft product.** Not approved by or associated with Mojang or Microsoft.
