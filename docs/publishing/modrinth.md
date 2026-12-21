# Modrinth / CurseForge listing kit

> **Published:** Modrinth project [`celerant-boombox`](https://modrinth.com/mod/celerant-boombox) (`8rfscfIY`).
> Latest upload **v1.1.0**: Fabric `GQ2p8PmI` + NeoForge `wvp8dHDx` (listed), refreshed body/summary, and synced
> gallery images (v1.0.0 was Fabric `f61ADbTS` + NeoForge `YScyJxZM`); review requested via the publish script.

Copy-paste material for publishing Celerant Boombox on Modrinth and mirroring it on CurseForge. Complete the
pre-launch checklist in [`playbook.md`](playbook.md) before submitting.

## Project metadata

| Field | Value |
|---|---|
| Title | Celerant Boombox |
| Summary (≤ 256 chars) | Multi-camera cinematic recorder + VRM acting timeline for Celerant avatars (expressions, poses, IK, VMD). Editor, live preview, PNG/MP4 export. Fabric + NeoForge, MC 26.3. |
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

![Celerant Boombox editor with the loaded Shino VRM avatar](docs/gallery/01-timeline-camera.png)

## Features

- **Cinematic camera system** — multi-camera tracks, shot cuts/eased blends, cubic Hermite paths, follow/look-at/
  world-waypoint rigs, entity/selector targets with damping, handheld/impact shake and extended easings.
- **VRM acting for Celerant 1.3.4+** — layered expression mixes with VRM 1.0 override rules, humanoid pose presets
  and custom bone deltas, procedural ragdoll, hand/foot two-bone IK calibrated from the avatar skeleton, head/neck
  aim IK, VMD camera/morph/motion import with Bezier curves, root motion and spring-bone physics control.
- **In-game timeline editor** — press `F6` (or run `/boombox editor`): camera/expression/shot tracks, drag-to-retime,
  scrub/zoom/pan, inspector, project browser, guides, undo/redo, `+ Cam`/`+ Expr`/`+ Shot`, preview and export.
- **Post effects & rendering** — depth-buffer DOF focus pulls, FXAA, screen-space ray-marched AO and reflections,
  colour grade, vignette, grain, fades, aspect presets, supersampling, time dilation, world freeze and batch queue.
- **Audio, subtitles & world clips** — WAV/MP3/OGG/FLAC audio bed with live preview, WAV lip-sync keys, ASS subtitle
  burn-in with per-cue styling (font, scale, colour, bold/italic, fade) for kinetic lyric/title cards, markers, and
  20 Hz client world clip recording/replay of entity transforms and block changes.
- **Realtime preview & export** — fixed-rate PNG capture plus MP4 encoding through `ffmpeg`; projects are editable
  JSON under `boombox/projects/<name>.json`.

## Gallery

![Timeline editor with the loaded Shino VRM avatar](docs/gallery/01-timeline-camera.png)

![Expression keyframe inspector](docs/gallery/02-expression-inspector.png)

![Project browser](docs/gallery/03-project-browser.png)

![Zoomed timeline playback](docs/gallery/04-playback-zoomed.png)

![Wide end shot](docs/gallery/05-wide-end-key.png)

![Live playback preview with the Shino VRM avatar waving](docs/gallery/06-avatar-preview-wave.png)

![Live playback preview during the finale](docs/gallery/07-avatar-preview-wide.png)

![Neon Blossom dance music video rendered with Boombox](docs/gallery/08-neon-blossom-mv.png)

![Magic MV title card rendered in-game with Boombox](docs/gallery/09-magic-mv.png)

![Magic MV final chorus rendered in-game with Boombox](docs/gallery/10-magic-mv-climax.png)

**Magic MV** — a 202s (3:22), 16:9, 30 fps lyric music video rendered entirely in-game with Boombox: 118 hard-cut
shots on a reference AMV's cut timestamps, eight themed block alcoves, 29 camera tracks, custom pose acting, layered
expressions with lip-sync, styled script/kinetic subtitles, the credited Furina V1 VRM by Madoka-Senpai and an
original CC0 synthesised soundtrack. The full
shot-by-shot analysis and production notes live in the GitHub README (`docs/mv/magic-amv-analysis.md`,
`docs/mv/magic-mv.md`).

**Neon Blossom** — a 22.5s dance music video rendered in-game with Boombox using the CC0 Sendagaya Shino VRM and CC0
music (`assets/mv/`). See the README for the stills and MP4 link.

## Installation

1. Install Minecraft 26.3, Java 25 and Fabric Loader 0.20.1+ or NeoForge 26.3.
2. Install [Celerant](https://modrinth.com/mod/celerant) 1.3.4+ with [MCglTF 26.3-2.5.4](https://github.com/westernbear/MCglTF/releases/tag/v26.3-2.5.4) and its other dependencies
   (Fabric: Fabric API, Iris, Sodium, OneConfig; NeoForge: MCglTF).
3. Download the jar for your loader and drop it into `mods/`:
   - `celerant_boombox-fabric-1.1.1.jar` (Fabric)
   - `celerant_boombox-neoforge-1.1.1.jar` (NeoForge)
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
| Fabric | `celerant_boombox-fabric-1.1.1.jar` | 26.3 | Release |
| NeoForge | `celerant_boombox-neoforge-1.1.1.jar` | 26.3 | Release |

Do **not** upload `*-sources.jar` or `*-dev.jar`. Paste the matching section of
[`CHANGELOG.md`](../../CHANGELOG.md) as the version changelog and link the GitHub Release as a dependency/companion
only if you actually depend on Celerant (mark Celerant as optional/recommended dependency: `celerant >= 1.3.4`, with MCglTF `>= 26.3-2.5.4`).

## Automated publishing

A ready script and GitHub Actions workflow are included:

- `scripts/publish_modrinth.py --dry-run` validates the metadata, changelog, icon and both built jars without calling
  the API.
- With a Modrinth personal access token that has `PROJECT_CREATE`, `PROJECT_WRITE` and `VERSION_CREATE` scopes:

  ```bash
  # Create the celerant-boombox project, upload both Fabric/NeoForge versions + 8 gallery images, request review
  MODRINTH_TOKEN=... python scripts/publish_modrinth.py --submit

  # Or upload a new version to an existing project
  MODRINTH_TOKEN=... python scripts/publish_modrinth.py --project-id <project-id> --submit
  ```

  On Windows PowerShell use `$env:MODRINTH_TOKEN = "..."` first.
- In GitHub: add repository secret `MODRINTH_TOKEN` and optionally `MODRINTH_PROJECT_ID`, then run the
  **Publish to Modrinth** workflow (`workflow_dispatch`). It builds/tests the jars and runs the script.

Modrinth still requires account-level moderator review before a new project or version becomes public; the script
submits the request. It syncs the eight gallery images from `docs/gallery/` (replacing the script-managed entries) and updates the
project body/summary when `--project-id` is supplied; add a showcase video from the Modrinth dashboard afterward.

## Gallery upload order

1. `docs/gallery/01-timeline-camera.png` — featured image
2. `docs/gallery/02-expression-inspector.png`
3. `docs/gallery/03-project-browser.png`
4. `docs/gallery/04-playback-zoomed.png`
5. `docs/gallery/05-wide-end-key.png`
6. `docs/gallery/06-avatar-preview-wave.png`
7. `docs/gallery/07-avatar-preview-wide.png`
8. `docs/gallery/08-neon-blossom-mv.png`
9. `docs/gallery/09-magic-mv.png`
10. `docs/gallery/10-magic-mv-climax.png`
11. Optional: `docs/mv/magic_mv.mp4` — 202s lyric music video rendered with Boombox.
12. Optional: `docs/mv/neon_blossom_mv.mp4` — 22.5s dance music video rendered with Boombox.

Use the same featured image and summary on CurseForge and cross-link both pages from the README and GitHub About
homepage so search traffic consolidates.
