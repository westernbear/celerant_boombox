# Celerant Boombox

A client-side addon for [Celerant](https://modrinth.com/mod/celerant) (VRM avatars in Minecraft) that records
keyframed cinematic camera shots and VRM expression tracks, previews them in game, and exports the result as a PNG
sequence or MP4 (via `ffmpeg`). It is a lightweight, VRM-focused take on the camera-path + export workflow of
[Flashback](https://modrinth.com/mod/flashback): instead of replaying world packets, it replays a camera path and
drives the local Celerant VRM avatar's expressions while you act out the shot live.

Built for **Minecraft 26.3 / Java 25**, **Fabric** and **NeoForge** (Architectury multiloader).

## What it does

- **Camera path**: records camera position, yaw, pitch, roll and FOV at marked moments; samples a smooth time-aware
  cubic Hermite path with per-segment easing (`linear`, `ease_in`, `ease_out`, `ease_in_out`, `step`) and wrapped yaw.
- **VRM specialization**: uses the Celerant public API (through reflection, so Celerant stays optional) to snapshot
  the loaded avatar path/scale, auto-enable avatar mode during playback, hide the first-person hand/HUD so the VRM
  avatar is the subject, and drive Celerant morph expressions (e.g. `happy`, `angry`, blink presets) from a timeline.
  Expression state is restored when playback stops.
- **Preview**: plays the camera path in real time while you keep controlling the avatar and world.
- **Export**: renders the project at a fixed frame rate (frame time = `frameIndex / fps`), captures one PNG per
  rendered frame, then runs `ffmpeg` to produce `cinematic.mp4`. Without `ffmpeg` the PNG frames are still kept.
- **Projects**: saved as JSON under `<gameDir>/boombox/projects/<name>.json`. Project names are restricted to
  `[A-Za-z0-9_-]{1,64}`.

## Install

1. Install Minecraft 26.3, Java 25 and Fabric Loader 0.20.1+ (or NeoForge 26.3).
2. Install Celerant 1.3.0+ (and its own dependencies: MCglTF, plus Fabric API / Iris / OneConfig on Fabric).
3. Drop `build/libs/celerant_boombox-fabric-1.0.0.jar` (or `celerant_boombox-neoforge-1.0.0.jar`) into `mods/`.
4. Optional: install `ffmpeg` and make sure it is on `PATH` for automatic MP4 encoding.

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
| `/boombox stop` | Stop recording/playback/export. |
| `/boombox project new <name>` | Replace the in-memory project. |
| `/boombox project save [name]` | Save (optionally renaming) the current project. |
| `/boombox project load <name>` | Load a saved project. |
| `/boombox project list` | List saved projects. |
| `/boombox status` | Show project, playback state and Celerant avatar info. |

Typical cinematic flow:

```text
/boombox record start shot1
(fly to the first camera position)  /boombox key ease_in_out
(fly to the next position, maybe while changing view) /boombox key ease_in_out
/celerant vrm expression happy 1   ->   /boombox expr happy 1
/boombox record stop
/boombox play        # camera flies the recorded path while you perform
/boombox export 60   # writes boombox/exports/shot1-<time>/frames/*.png and cinematic.mp4
```

## Project JSON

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
clears it. `roll` and arbitrary `fov` values can be edited directly in the JSON. Celerant supports one active
expression at a time, so overlapping expression keys behave as a latest-key-wins track.

## Build & test

```bash
sh gradlew build                      # compiles common/Fabric/NeoForge, runs unit tests
sh gradlew :common:test               # unit tests for timeline math, JSON store and export planning

# Client GameTests (launch a real Minecraft 26.3 client, create a test world and run the suite)
sh gradlew :fabric:runClientGameTest   # or: sh gradlew runFabricClientGameTest
sh gradlew :neoforge:runClientGameTest # or: sh gradlew runNeoForgeClientGameTest
sh gradlew runClientGameTests          # both suites
```

The client GameTests need a graphical session with OpenGL (a local desktop or Xvfb on Linux) because they
render frames, read the camera/FOV and capture screenshots. They cover:

- `/boombox` command tree, argument completion, error paths and registration in the loader's real client command
  dispatcher (Fabric `ClientCommands`, NeoForge `ClientCommandHandler`).
- Recording camera/expression keys from the live camera, saving, loading, renaming and listing projects.
- Playback camera position/yaw/FOV override through the `Camera` mixin, expression-track sync with the Celerant
  bridge safely no-op'ing when Celerant is absent, and HUD/camera-type hide + restore (including not overriding a
  user-selected perspective or already-hidden HUD).
- `FrameExporter` frame-count/path planning, direct PNG capture and the full `/boombox export` frame-capture
  lifecycle; ffmpeg encoding runs when `ffmpeg` is on `PATH`.
- `CelerantBridge` graceful behavior without Celerant, plus conditional Celerant checks when the mod is present.

Celerant is optional in the dev runtime: if it is not installed, the GameTests verify the bridge's safe absence
behavior and still exercise the camera/export/expression timeline paths. The suite exits cleanly with `halt(0)`
after passing because Architectury's dev transformer leaves non-daemon worker pools running at shutdown.

Fabric GameTests use Loom's `fabricApi.configureTests` client GameTest source set (`fabric/src/gametest`,
entrypoint `fabric-client-gametest`). NeoForge uses a client harness mod (`neoforge/src/gametest`) that builds a
helper jar into `neoforge/build/gametest/` and runs through the `clientGameTest` run configuration. Shared
scenario code lives in `common/src/gametest/java`.

Outputs:

- `fabric/build/libs/celerant_boombox-fabric-1.0.0.jar`
- `neoforge/build/libs/celerant_boombox-neoforge-1.0.0.jar`

## Scope and known limits

- Celerant Boombox does **not** record world packets or replay the world. It records a camera/expression timeline
  and plays it over the live world; if you need world playback like Flashback, this is not that (yet).
- Export drives timeline time by rendered frame index, not by game ticks; world time and entity animations keep
  running live and are not frozen per frame.
- No audio capture, no motion blur, no GUI timeline editor (commands + editable JSON only).
- Celerant internals (`setExpression`, `clearExpression`, `setAvatarEnabled`) are package-private, so expression
  control goes through reflection and is best-effort across Celerant releases; camera/export still work without
  Celerant installed.
- Opening a screen/menu during export will get captured in the frames; keep the window focused and untouched while
  exporting.
- Automated coverage is unit tests for the timeline math/JSON store/export planning plus Fabric and NeoForge client
  GameTests on a real Minecraft 26.3 client. A visual check with Celerant and a specific VRM model loaded still needs
  to be done on a machine with Celerant installed (the GameTests conditionally exercise Celerant when present).
