# Modrinth / CurseForge listing kit

> **Published:** Modrinth project [`celerant-boombox`](https://modrinth.com/mod/celerant-boombox)
> (`8rfscfIY`, v1.0.0 Fabric `f61ADbTS` + NeoForge `YScyJxZM`, 5 gallery images, submitted for review).

Copy-paste material for publishing Celerant Boombox on Modrinth and mirroring it on CurseForge. Complete the
pre-launch checklist in [`playbook.md`](playbook.md) before submitting.

## Project metadata

| Field | Value |
|---|---|
| Title | Celerant Boombox |
| Summary (≤ 256 chars) | Cinematic camera paths + VRM expression tracks for Celerant avatars. In-game timeline editor, live preview, PNG/MP4 export. Fabric + NeoForge, Minecraft 26.3. |
| Slug | `celerant-boombox` |
| Categories | `Utility` (Modrinth), `Utility & QoL` / `Cosmetic` (CurseForge if available) |
| Loaders | Fabric, NeoForge |
| Game version | Minecraft 26.3 |
| Environment | Client only (`client_side: required`, `server_side: unsupported`) |
| License | AGPL-3.0-only |
| Source | https://github.com/westernbear/celerant_boombox |
| Issues | https://github.com/westernbear/celerant_boombox/issues |
| Discord / community | https://github.com/westernbear/celerant_boombox/discussions |

Keywords for search (use naturally in the body and CurseForge tags): cinematic, camera, camera path, keyframe,
timeline editor, replay, VRM, VRM avatar, Celerant, expression, animation, video export, ffmpeg, screenshot, Fabric,
NeoForge, Minecraft 26.3, client-side.

## Project description (paste into the Modrinth/CurseForge body editor)

```markdown
# Celerant Boombox

**Record keyframed cinematic camera shots and VRM expression tracks for [Celerant](https://modrinth.com/mod/celerant)
avatars, edit them in a Flashback-style in-game timeline editor, preview them live, and export PNG sequences or an
MP4 with ffmpeg.**

Built for Minecraft 26.3 / Java 25 on Fabric and NeoForge (client-side).

![Celerant Boombox editor](docs/gallery/01-timeline-camera.png)

## Features

- **Cinematic camera paths** — position, yaw, pitch, roll and FOV keyframes with smooth time-aware cubic Hermite
  interpolation and per-segment easing (`linear`, `ease_in`, `ease_out`, `ease_in_out`, `step`).
- **VRM expression track** — drive Celerant morph expressions (`happy`, `angry`, blink presets, …) from the timeline
  while you perform the shot live. Celerant is optional; the camera and export still work without it.
- **In-game timeline editor** — press `F6` (or run `/boombox editor`):
  - camera and expression tracks with ruler and playhead
  - drag keys to retime (`Shift` snaps to 0.05s), scroll to zoom, right-drag to pan
  - inspector for time, position, yaw/pitch/roll, FOV, easing and expression name/weight
  - `+ Cam` snapshots your live player view, `+ Expr` adds an expression key, `Use View` overrides the selected pose
  - Play/Pause/Loop preview, project browser, Save/New/Open and Export
- **Realtime preview** — fly the camera path while you keep controlling the avatar and world.
- **Export** — fixed-rate PNG frame capture plus MP4 encoding through `ffmpeg` (frames are kept if ffmpeg is missing).
- **Projects** — editable JSON under `boombox/projects/<name>.json`.

## Gallery

![Camera keyframe inspector](docs/gallery/01-timeline-camera.png)

![Expression keyframe inspector](docs/gallery/02-expression-inspector.png)

![Project browser](docs/gallery/03-project-browser.png)

![Zoomed timeline playback](docs/gallery/04-playback-zoomed.png)

![Wide end shot](docs/gallery/05-wide-end-key.png)

## Installation

1. Install Minecraft 26.3, Java 25 and Fabric Loader 0.20.1+ or NeoForge 26.3.
2. Install [Celerant](https://modrinth.com/mod/celerant) 1.3.0+ and its dependencies (Fabric: Fabric API, MCglTF,
   Iris, OneConfig).
3. Download the jar for your loader and drop it into `mods/`:
   - `celerant_boombox-fabric-1.0.0.jar` (Fabric)
   - `celerant_boombox-neoforge-1.0.0.jar` (NeoForge)
4. Optional: install `ffmpeg` and put it on `PATH` for automatic `cinematic.mp4` encoding.

All commands are client-side (`/boombox ...`). In-game help: `/boombox status`, `/boombox editor`.

## Links

- Source & issues: https://github.com/westernbear/celerant_boombox
- Changelog: https://github.com/westernbear/celerant_boombox/blob/master/CHANGELOG.md
- License: AGPL-3.0-only

Celerant Boombox is inspired by the camera-path + export workflow of
[Flashback](https://modrinth.com/mod/flashback), specialized for Celerant VRM avatars and live acting. It is not
affiliated with Flashback or Celerant.
```

## Version files

Upload from the GitHub Release for the tag:

| Loader | File | Game versions | Release channel |
|---|---|---|---|
| Fabric | `celerant_boombox-fabric-1.0.0.jar` | 26.3 | Release |
| NeoForge | `celerant_boombox-neoforge-1.0.0.jar` | 26.3 | Release |

Do **not** upload `*-sources.jar` or `*-dev.jar`. Paste the matching section of
[`CHANGELOG.md`](../../CHANGELOG.md) as the version changelog and link the GitHub Release as a dependency/companion
only if you actually depend on Celerant (mark Celerant as optional/recommended dependency: `celerant >= 1.3.0`).

## Automated publishing

A ready script and GitHub Actions workflow are included:

- `scripts/publish_modrinth.py --dry-run` validates the metadata, changelog, icon and both built jars without calling
  the API.
- With a Modrinth personal access token that has `PROJECT_CREATE`, `PROJECT_WRITE` and `VERSION_CREATE` scopes:

  ```bash
  # Create the celerant-boombox project, upload both Fabric/NeoForge versions + 5 gallery images, request review
  MODRINTH_TOKEN=... python scripts/publish_modrinth.py --submit

  # Or upload a new version to an existing project
  MODRINTH_TOKEN=... python scripts/publish_modrinth.py --project-id <project-id> --submit
  ```

  On Windows PowerShell use `$env:MODRINTH_TOKEN = "..."` first.
- In GitHub: add repository secret `MODRINTH_TOKEN` and optionally `MODRINTH_PROJECT_ID`, then run the
  **Publish to Modrinth** workflow (`workflow_dispatch`). It builds/tests the jars and runs the script.

Modrinth still requires account-level moderator review before a new project or version becomes public; the script
submits the request. It also uploads the five gallery images from `docs/gallery/`; add a showcase video from the
Modrinth dashboard afterward.

## Gallery upload order

1. `docs/gallery/01-timeline-camera.png` — featured image
2. `docs/gallery/02-expression-inspector.png`
3. `docs/gallery/03-project-browser.png`
4. `docs/gallery/04-playback-zoomed.png`
5. `docs/gallery/05-wide-end-key.png`
6. Optional: a 20–40s clip showing record → editor → preview → exported MP4 (also add it as a YouTube link/video).

Use the same featured image and summary on CurseForge and cross-link both pages from the README and GitHub About
homepage so search traffic consolidates.
