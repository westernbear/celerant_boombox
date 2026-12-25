# Modrinth / CurseForge listing kit

> **Published:** Modrinth project [`celerant-boombox`](https://modrinth.com/mod/celerant-boombox) (`8rfscfIY`).
> Latest upload **v1.3.0**: Fabric `TUTzDs7b` + NeoForge `xwPgesI5`, with new body and gallery image.

Copy-paste material for publishing Celerant Boombox on Modrinth and mirroring it on CurseForge. Complete the
pre-launch checklist in [`playbook.md`](playbook.md) before submitting.

## Project metadata

| Field | Value |
|---|---|
| Title | Celerant Boombox |
| Summary (≤ 256 chars) | Direct a music video in Minecraft: cameras, VRM acting, beat hits, and slow motion on one timeline, exported as MP4. Addon for Celerant. |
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
[![Night Shift: a VRM avatar drifts a white car through a neon city in the rain, cut to the beat](docs/media/night-shift.webp)](https://github.com/westernbear/celerant_boombox/releases/tag/v1.2.0)

**[▶ The film with sound, wide and upright (0:55, 1080p60)](https://github.com/westernbear/celerant_boombox/releases/tag/v1.2.0)** · [How it was made](https://github.com/westernbear/celerant_boombox/blob/master/docs/mv/night-shift.md)

**Direct a music video inside Minecraft.** Put cameras, your [Celerant](https://modrinth.com/mod/celerant) VRM avatar, beat hits, and slow motion on one timeline. Press export and get an MP4.

The 62 shots, the dance, the zoom on every kick, and the moment when the world stops are keys on the Boombox timeline. The city and the car are vanilla blocks and block displays. This mod rendered it all in Minecraft 26.3, without a video editor.

## Hit the beat

One command puts a hit on every beat of a song: `/boombox hit beat 128.57 14.93 29.87 zoom`

![The same shots twice. Left: only cuts. Right: with a zoom, colour split, shake, and flash on the beat](docs/media/hits.webp)

*Left: only the cuts. Right: the same shots with hits.*

## Stop the world, not the camera

`/boombox time speed` slows the rain, the particles, and the ShaderPack to a crawl. The camera and the music keep their pace.

![The rain hangs in the air while the camera flies around a dancer in the middle of a kick](docs/media/bullet-time.webp)

## Act it out in VR

With [Vivecraft](https://modrinth.com/mod/vivecraft) and [Celerant Vivecraft](https://github.com/westernbear/celerant-vivecraft), `/boombox take record` records your whole body to the music. The take plays back where you recorded it. Walk around it, film it with the camera in your hand (`/boombox take camera`), and export it without VR.

![Left: the headset sees the recorded avatar from the side. Right: the film camera sees the same take from the front](docs/media/vr-take.jpg)

*Left: the headset. Right: the film camera, on the desktop. New in 1.3.0 and tested with Vivecraft's simulated headset only. [Tell us how it runs on yours](https://github.com/westernbear/celerant_boombox/issues).*

## See all of it on a timeline

Press `F6`. Scrub, drag keys, and watch the world behind the editor follow.

![The playhead crosses the timeline of Night Shift while the scene behind the editor follows](docs/media/editor.webp)

## What else is in it

- **Cameras**: several per project, hard cuts and blends, smooth paths, follow and look-at rigs with damping, handheld and impact shake.
- **Acting**: layered expressions, pose presets and custom poses, hand and foot IK, ragdoll, head tracking, MikuMikuDance (`.vmd`) camera, face, and motion import, lip-sync from a WAV file.
- **Picture**: focus pulls, ambient occlusion, reflections, colour grade, grain, fades, subtitles, and titles. Works with Iris ShaderPacks.
- **Export**: 16:9, 9:16, 1:1, 4:3, or 21:9, any size and frame rate, with music. The world waits for every picture, so slow ShaderPacks still give smooth films.
- **World clips**: record blocks and entities around you and replay them under a new camera.

Client-side, for Minecraft 26.3 and Java 25 on Fabric and NeoForge. It works on any server.

## Installation

1. Put the JAR for your loader into `mods/`. Fabric also needs Fabric API.
2. For VRM avatars, install [Celerant](https://modrinth.com/mod/celerant) 1.7.0 with [MCglTF](https://modrinth.com/mod/mcgltf-with-vrm) 26.3-2.6.1. The camera, the editor, and the export work without them.
3. To act in VR, add [Vivecraft](https://modrinth.com/mod/vivecraft) 26.3-1.3.19 and [Celerant Vivecraft](https://github.com/westernbear/celerant-vivecraft/releases) 1.5.0.
4. For MP4 files, install [`ffmpeg`](https://ffmpeg.org/) and put it on `PATH`. Without it you get PNG frames.
5. Join a world and press `F6`.

[All commands](https://github.com/westernbear/celerant_boombox#commands) · [Source and issues](https://github.com/westernbear/celerant_boombox) · [Changelog](https://github.com/westernbear/celerant_boombox/blob/master/CHANGELOG.md) · AGPL-3.0-only

*Avatar: AvatarSample_D_Darkness by the VRoid Project, CC0 1.0. Music: original, CC0 1.0. Motion: generated with NVIDIA Kimodo. ShaderPack: Complementary Unbound. Boombox is inspired by [Flashback](https://modrinth.com/mod/flashback) and not affiliated with it.*
```

Modrinth refuses a body with links that start a download, such as `/releases/download/`. Link the release page instead.

## Version files

Upload from the GitHub Release for the tag:

| Loader | File | Game versions | Release channel |
|---|---|---|---|
| Fabric | `celerant_boombox-fabric-1.3.0.jar` | 26.3 | Release |
| NeoForge | `celerant_boombox-neoforge-1.3.0.jar` | 26.3 | Release |

Do **not** upload `*-sources.jar` or `*-dev.jar`. Paste the matching section of
[`CHANGELOG.md`](../../CHANGELOG.md) as the version changelog and link the GitHub Release as a dependency/companion
only if you actually depend on Celerant (mark Celerant as optional/recommended dependency: `celerant >= 1.3.4`, with MCglTF `>= 26.3-2.5.4`; tested with 1.7.0 and 26.3-2.6.1).

## Automated publishing

A ready script and GitHub Actions workflow are included:

- `scripts/publish_modrinth.py --dry-run` validates the metadata, changelog, icon and both built jars without calling
  the API.
- With a Modrinth personal access token that has `PROJECT_CREATE`, `PROJECT_WRITE` and `VERSION_CREATE` scopes:

  ```bash
  # Create the celerant-boombox project, upload both Fabric/NeoForge versions + gallery images, request review
  MODRINTH_TOKEN=... python scripts/publish_modrinth.py --submit

  # Or upload a new version to an existing project
  MODRINTH_TOKEN=... python scripts/publish_modrinth.py --project-id <project-id> --submit
  ```

  On Windows PowerShell use `$env:MODRINTH_TOKEN = "..."` first.
- In GitHub: add repository secret `MODRINTH_TOKEN` and optionally `MODRINTH_PROJECT_ID`, then run the
  **Publish to Modrinth** workflow (`workflow_dispatch`). It builds/tests the jars and runs the script.

Modrinth still requires account-level moderator review before a new project or version becomes public; the script
submits the request. It syncs the gallery images (replacing the script-managed entries) and updates the
project body/summary when `--project-id` is supplied; add a showcase video from the Modrinth dashboard afterward.

## Gallery upload order

`GALLERY` in `scripts/publish_modrinth.py` holds the order and the texts.

1. `docs/media/night-shift.webp` (featured), `hits.webp`, `bullet-time.webp`, `vr-take.jpg`, `editor.webp`
2. `docs/media/close-up.jpg`, `drift.jpg`, `dance.jpg`, `tunnel.jpg`
3. `docs/gallery/01-timeline-camera.png` to `06-avatar-preview-wave.png`

CurseForge takes PNG, JPG, and GIF only: use the JPG and PNG files there.

Use the same featured image and summary on CurseForge and cross-link both pages from the README and GitHub About
homepage so search traffic consolidates.
