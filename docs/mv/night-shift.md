# Night Shift: production notes

A drift-phonk film of 55 seconds, recorded and exported inside Minecraft 26.3 with Boombox 1.2.0. No video editor was
used. The published MP4s are the export of Boombox, compressed once more for the download size.

[Watch the film](https://github.com/westernbear/celerant_boombox/releases/download/v1.2.0/night-shift.mp4) ·
[Upright version](https://github.com/westernbear/celerant_boombox/releases/download/v1.2.0/night-shift-upright.mp4)

## What the timeline holds

| Track | In this film |
|---|---|
| Camera | 62 shots, cut on the beat. The camera rides on the car, circles the dancer, or waits for the car to pass. |
| Poses | Walks, a kick, a turn, four dances, and hands on the steering wheel, one pose for every picture. |
| Expressions | Blinks, a glare for the drops, a smile for the break. |
| Hits | `zoom` on every kick, `split` on the snares, `shake` on the first beat of a bar, `flash` on the drops, `invert` for two frames before a cut. |
| World speed | The rain hangs in the air at 0.03x while the camera keeps moving, and drifts slow down halfway through the turn. |
| Audio | One WAV file. The sound of the game is never recorded. |

The song runs at 128.57 BPM because one beat then lasts exactly 28 pictures at 60 fps, so every cut and every hit sits
on a whole picture.

Two things are not on the timeline: the car drives along a path in the capture driver, and the drops that hang in the air
are 1,600 water particles that the driver puts there when the world slows down.

## References

The structure follows what drift-phonk edits have in common: cuts on every beat, a zoom that snaps back on the 808,
colour fringes on the snare, a flash on the drop, slow motion before it, and a dark picture with a few loud colours.
Nothing was copied from a specific video.

- [EDMProd: how to make phonk](https://www.edmprod.com/phonk/)
- [Native Instruments: what is phonk](https://blog.native-instruments.com/phonk-music/)

## Assets

- **Avatar:** AvatarSample_D_Darkness by the VRoid Project, CC0 1.0.
- **Motion:** generated with [NVIDIA Kimodo](https://github.com/nv-tlabs/kimodo) and turned into pose keys by
  `scripts/bake_motion.py`.
- **Music:** original, synthesised by `scripts/generate_phonk.py`, CC0 1.0.
- **City and car:** built by the capture driver from vanilla blocks and block displays (`NightShiftStage`,
  `NightShiftCar`).
- **ShaderPack:** [Complementary Unbound](https://modrinth.com/shader/complementary-unbound) r5.10.1 on Iris 1.12.3.
  It is not part of this repository.

See [`assets/mv/CREDITS.md`](../../assets/mv/CREDITS.md).

## Render it again

`BOOMBOX_MV_SHADERPACK` names the ShaderPack ZIP. Options for it go into a text file of the same name with `.txt`
behind it. This film uses:

```text
COLORED_LIGHTING=256
WORLD_SPACE_REFLECTIONS=1
RAIN_PUDDLES=2
EMISSIVE_REDSTONE_BLOCK=true
BLOOM_STRENGTH=0.19
SHADOW_QUALITY=3
TM_EXPOSURE=1.35
TM_DARK_DESATURATION=0.00
```

```bash
python scripts/generate_phonk.py assets/mv/night_shift.wav

BOOMBOX_MV_SHADERPACK=/path/to/ComplementaryUnbound.zip ./gradlew :fabric:runClientGameTest \
  -PboomboxMvProject=night_shift -PboomboxMvDir="$PWD/build/night-shift" -PboomboxMvAssetDir="$PWD/assets/mv" \
  -PboomboxMvFps=60 -PboomboxMvWidth=1920 -PboomboxMvHeight=1080 \
  -PboomboxMvOutWidth=1920 -PboomboxMvOutHeight=1080 \
  -PboomboxCelerantJar=/path/to/Celerant-Fabric-1.7.0.jar \
  -PboomboxMcgltfFabric=/path/to/MCglTF-Fabric-26.3-2.6.1.jar
```

- `-PboomboxMvRange=32,48` renders only these beats.
- Swap width and height for the upright version.
- `BOOMBOX_MV_PLAIN=1` leaves the hits out, for comparisons.
- `BOOMBOX_MV_EDITOR=1` takes pictures of the timeline editor instead of rendering.
