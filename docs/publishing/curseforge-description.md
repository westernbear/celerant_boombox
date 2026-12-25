# Celerant Boombox

[![Night Shift: a VRM avatar drifts a white car through a neon city in the rain, cut to the beat](https://raw.githubusercontent.com/westernbear/celerant_boombox/master/docs/media/night-shift.webp)](https://github.com/westernbear/celerant_boombox/releases/tag/v1.2.0)

**[▶ The film with sound, wide and upright (0:55, 1080p60)](https://github.com/westernbear/celerant_boombox/releases/tag/v1.2.0)** · [How it was made](https://github.com/westernbear/celerant_boombox/blob/master/docs/mv/night-shift.md)

**Direct a music video inside Minecraft.** Put cameras, your [Celerant](https://www.curseforge.com/minecraft/mc-mods/celerant) VRM avatar, beat hits, and slow motion on one timeline. Press export and get an MP4.

The 62 shots, the dance, the zoom on every kick, and the moment when the world stops are keys on the Boombox timeline. The city and the car are vanilla blocks and block displays. This mod rendered it all in Minecraft 26.3, without a video editor.

## Hit the beat

One command puts a hit on every beat of a song: `/boombox hit beat 128.57 14.93 29.87 zoom`

![The same shots twice. Left: only cuts. Right: with a zoom, colour split, shake, and flash on the beat](https://raw.githubusercontent.com/westernbear/celerant_boombox/master/docs/media/hits.webp)

*Left: only the cuts. Right: the same shots with hits.*

## Stop the world, not the camera

`/boombox time speed` slows the rain, the particles, and the ShaderPack to a crawl. The camera and the music keep their pace.

![The rain hangs in the air while the camera flies around a dancer in the middle of a kick](https://raw.githubusercontent.com/westernbear/celerant_boombox/master/docs/media/bullet-time.webp)

## Act it out in VR

With [Vivecraft](https://www.curseforge.com/minecraft/mc-mods/vivecraft) and [Celerant Vivecraft](https://github.com/westernbear/celerant-vivecraft), `/boombox take record` records your whole body to the music. The take plays back where you recorded it. Walk around it, film it with the camera in your hand (`/boombox take camera`), and export it without VR.

![Left: the headset sees the recorded avatar from the side. Right: the film camera sees the same take from the front](https://raw.githubusercontent.com/westernbear/celerant_boombox/master/docs/media/vr-take.jpg)

*Left: the headset. Right: the film camera, on the desktop. New in 1.3.0 and tested with Vivecraft's simulated headset only. [Tell us how it runs on yours](https://github.com/westernbear/celerant_boombox/issues).*

## See all of it on a timeline

Press `F6`. Scrub, drag keys, and watch the world behind the editor follow.

![The playhead crosses the timeline of Night Shift while the scene behind the editor follows](https://raw.githubusercontent.com/westernbear/celerant_boombox/master/docs/media/editor.webp)

## What else is in it

- **Cameras**: several per project, hard cuts and blends, smooth paths, follow and look-at rigs with damping, handheld and impact shake.
- **Acting**: layered expressions, pose presets and custom poses, hand and foot IK, ragdoll, head tracking, MikuMikuDance (`.vmd`) camera, face, and motion import, lip-sync from a WAV file.
- **Picture**: focus pulls, ambient occlusion, reflections, colour grade, grain, fades, subtitles, and titles. Works with Iris ShaderPacks.
- **Export**: 16:9, 9:16, 1:1, 4:3, or 21:9, any size and frame rate, with music. The world waits for every picture, so slow ShaderPacks still give smooth films.
- **World clips**: record blocks and entities around you and replay them under a new camera.

Client-side, for Minecraft 26.3 and Java 25 on Fabric and NeoForge. It works on any server.

## Installation

1. Put the JAR for your loader into `mods/`. Fabric also needs Fabric API.
2. For VRM avatars, install [Celerant](https://www.curseforge.com/minecraft/mc-mods/celerant) 1.7.0 with [MCglTF](https://www.curseforge.com/minecraft/mc-mods/mcgltf-with-vrm) 26.3-2.6.1. The camera, the editor, and the export work without them.
3. To act in VR, add [Vivecraft](https://www.curseforge.com/minecraft/mc-mods/vivecraft) 26.3-1.3.19 and [Celerant Vivecraft](https://github.com/westernbear/celerant-vivecraft/releases) 1.5.0.
4. For MP4 files, install [`ffmpeg`](https://ffmpeg.org/) and put it on `PATH`. Without it you get PNG frames.
5. Join a world and press `F6`.

[All commands](https://github.com/westernbear/celerant_boombox#commands) · [Source and issues](https://github.com/westernbear/celerant_boombox) · [Changelog](https://github.com/westernbear/celerant_boombox/blob/master/CHANGELOG.md) · AGPL-3.0-only

*Avatar: AvatarSample_D_Darkness by the VRoid Project, CC0 1.0. Music: original, CC0 1.0. Motion: generated with NVIDIA Kimodo. ShaderPack: Complementary Unbound. Boombox is inspired by [Flashback](https://github.com/Moulberry/Flashback) and not affiliated with it.*
