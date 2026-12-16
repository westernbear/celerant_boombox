# Cinematic & 3D anime character animation tool research

Research date: 2026-12-15. Scope: tools used to produce animation and cinematic video with Unreal Engine, Unity and 3D anime characters. The last column maps each capability to what Celerant Boombox actually implements in Minecraft 26.3.

## 1. Unreal Engine — Sequencer, Cine Camera, Movie Render Queue

| Capability | What the tool does | Boombox mapping |
|---|---|---|
| Sequencer keyframes / sections | Keyframes live in sections; interpolating keys use tangents: Cubic (Auto), Cubic (User), Cubic (Break), Linear, Constant; hotkeys `1`–`5` switch tangent type. | Camera keys use cubic Hermite position interpolation with per-segment easing. `linear`, `ease_in/out/in_out`, `step` (constant) were joined by `sine_in_out`, `expo_in_out`, `back_out`, `bounce_out`, `elastic_out`. Cubic Hermite tangents are automatic (Catmull-Rom style), like Cubic (Auto). |
| Track types | Object binding, Animation, Audio, Event, Camera Cut, Time Dilation, Subsequence, Media. | Camera (multi-track), Expression (VRM morphs), Pose/Ragdoll/IK/Focus, Shot (camera cuts/blends), Nested Subsequence, World Clip, Subtitle, Marker (event track) and an audio bed. Time dilation is implemented; media import/binding tracks are not. |
| Camera Cut Track | Controls which Cine Camera is active. Touching sections make a hard cut; enabling "Can Blend" blends transforms and camera properties (DOF, focal length, etc.). | Named `CameraTrack`s and a `shots` track. `Shot.blendIn = 0` is a hard cut; `blendIn > 0` blends position, yaw (shortest wrap), pitch, roll and FOV with an easing curve (equivalent to overlapping Cinemachine clips / UE blend). |
| Cine Camera / lens | Focal length, aperture, focus method (manual / tracking actor) and DOF. | Position, yaw, pitch, roll and FOV are keyed and sampled. Physical lens/aperture and true depth of field are not simulated (Minecraft has no depth-of-field pass exposed through this mod). |
| Camera Rig Rail / Crane | Dolly/tracking shots along an editable rail and boom/jib shots around a pivot, animated in Sequencer. | Camera keyframe paths act as dolly rails; smoothing and wrapped yaw give tracking/orbit moves. Dedicated rail/crane rig actors with physical constraints are not modelled. |
| Camera Shake | Procedural or custom camera shakes added on top of the camera track. | Per-camera `shake` modifier with `handheld` (continuous deterministic noise) and `impact` (decaying from the shot's local start), amplitude/frequency/seed controls. |
| Cinematic Viewport guides | Rule of thirds, safe areas and playback info overlays while framing. | `G` in the editor toggles rule-of-thirds, 90% safe-area frame and center crosshair. Preview overlay also draws target-aspect letterbox bars. |
| Movie Render Queue | Image sequences and movies, temporal subsampling for motion blur, anti-aliasing, burn-in overlays, reusable render settings, batch queue, multi-camera rendering. | Fixed-rate PNG capture + ffmpeg encode. Render settings: aspect (`16:9`, `9:16`, `1:1`, `4:3`, `21:9`, source), fit (`pad`/`crop`), size, CRF/preset, supersampling (`1..8`) implemented as temporal accumulation (`tmix`) over higher-rate captures, FXAA and screen-space ray-marched AO, DOF focus pulls, colour grade (`eq`, vignette, grain), fade in/out, ASS subtitle burn-in, export range, time dilation, freeze-world capture and audio mux. Multiple named cameras render through the shot track, and a session batch queue renders saved projects sequentially. |

## 2. Unity — Timeline, Cinemachine, Recorder

| Capability | What the tool does | Boombox mapping |
|---|---|---|
| Timeline tracks | Activation, Animation, Audio, Control, Playable, Signal and Cinemachine tracks, plus track groups. | Camera/Shot (Cinemachine-like), Expression (Animation-like morph track), Pose/Ragdoll/IK (humanoid bone track), World Clip (recorded entity/block state), Focus (DOF track), Subtitle (text/activation-like), Marker (Signal-like) and Audio bed. Nested subsequences are supported; track groups/custom playables are not implemented. |
| Cinemachine Track & Shot Clips | Timeline overrides priority selection. Adjacent clips cut; overlapping clips define a blend. Multiple tracks act as priority overrides; clips have ease-in/out durations. | `shots` are sorted clips; an active shot samples its camera. `blendIn` overlaps the start of a shot with the previous shot and eases the transform blend. Multiple shot tracks/priority layers are not modelled. |
| Dolly Track / Cart | Waypoint path with resolution, loop option, cart position/speed; virtual camera follows the cart. | Keyframe camera paths are the dolly track. There is no separate cart speed/loop abstraction, but looping preview and arbitrary multi-key paths are supported. |
| Follow / Look At / damping | Virtual cameras follow a target with offsets, dead/soft zones and damping; look-at aims at a target. | Per-camera `follow` and `look-at` modifiers resolve `player`, `entity:<uuid>`, `nearest[:radius]`, `type:<id>[:radius]` or an absolute world waypoint (`lookatworld`), blend by weight and support stateful exponential damping (`camera damping`, reset on seek/playback/export start). Dead/soft zones are not implemented. |
| Recorder | Manual, single-frame, frame-interval and time-interval modes; constant/variable FPS; movie, image sequence, GIF; frame-rate cap. | Export range (`render range`), fixed FPS, PNG sequence and MP4 via ffmpeg. GIF and variable-FPS capture are not implemented. |

## 3. 3D anime character tools

| Capability | What the tool does | Boombox mapping |
|---|---|---|
| VRoid Studio | Slider/pen-based anime character creation, hair/outfit editing, VRM export and VRoid Hub sharing. | Out of scope: Boombox is a client-side cinematic recorder for existing VRM avatars and does not create models. Avatar path/scale metadata is still captured for reference. |
| VRM expressions | VRM 1.0 defines 18 presets: emotions (`happy`, `angry`, `sad`, `relaxed`, `surprised`), lip-sync (`aa`, `ih`, `ou`, `ee`, `oh`), blink (`blink`, `blinkLeft`, `blinkRight`), gaze and `neutral`, plus custom expressions. VRM 0.x names include `joy`, `sorrow`, `fun`, `a/i/u/e/o`. Values are 0–1 with override rules (`none`/`block`/`blend`). | Layered expression model: legacy latest-key-wins keys, plus timed keys with duration and fade-in/fade-out that overlap (emotion baseline + blink/lip-sync layers). If Celerant exposes a multi-expression hook it is used; otherwise the strongest active expression is applied through the existing single-expression API. VRM preset display names are just strings, so model-specific names work. |
| MMD / MMD tools | Bone and morph keyframes, VMD motion and camera files, WAV audio, 30 fps frame timeline, interpolation curves, facial sliders and lip-sync (AIUEO). | VRM expression timing/duration/layering mirrors morph keyframes; pose keys provide timed humanoid bone gestures with fade blending and procedural motion loops (executed through Celerant's pose override while spring-bone physics runs); VMD import converts camera keys, morph keys (AIUEO/Japanese name mapping), bone rotations with per-channel Bezier interpolation curves and bone local translations (with center/root motion scaled to meters) into Boombox tracks; lip-sync generation consumes WAV energy/zero-crossing estimates and emits timed `aa/ih/ou/ee/oh` (or `a/i/u/e/o`) keys. Rigid-body physics authoring is not implemented. |
| Blender | Keyframe interpolation (Constant/Linear/Quadratic/Bézier with free/aligned/auto handles), camera markers for switching, video sequencer text strips → SRT subtitles, render range. | Added preset curve family (see UE row), marker track for camera-independent events/playhead flags, subtitle cues with ASS export (ffmpeg burn-in) and export range. Free Bézier handle editing, VSE strips and SRT sidecar export are not implemented. |
| Cascadeur | Autoposing, AI inbetweening, ragdoll, autophysics, retargeting, animation layers, easing; streams to Unreal via Live Link. | Projects get layered animation semantics (camera base + procedural modifiers, expression/pose/ragdoll layers, procedural head/neck aim IK and analytic hand/foot two-bone IK), gesture presets with custom bone deltas, VMD motion import, VRM spring-bone physics, undo/redo history and easing curves. AI pose generation, rigid-body simulation authoring, retargeting and Live Link are out of scope. |

## 4. Resulting Boombox feature set

### Implemented

- Multi-camera project model with named tracks, per-camera modifiers (player/entity-UUID/selector/waypoint follow and look-at targets, stateful exponential damping, handheld/impact shake) and a shot cut/blend timeline.
- Additional easing curves.
- Layered timed VRM expression keys with duration/fade envelopes, full mix evaluation, and Celerant `setExpressionMix` application with VRM 1.0 `isBinary` / `overrideMouth` / `overrideBlink` / `overrideLookAt` rules.
- Humanoid pose track: timed, fade-blended built-in gestures with procedural motion loops, custom per-bone Euler deltas and per-bone local translation deltas, executed through Celerant's `setPoseOverride(euler, translations)` while idle breathing/sway layers and VRM spring-bone physics keep running. Procedural head/neck aim-IK toward the camera and analytic hand/foot two-bone IK calibrated from Celerant's actual `skeletonProfile()` joints (default fallback without Celerant).
- Procedural ragdoll authoring (`ragdollKeys`): deterministic impulse-driven stumble/settle poses layered with pose keys while spring-bone physics continues.
- VMD import: camera keys, morph keys (VRM 1.0/0.x vowel + Japanese name mapping), slerped bone rotations with per-channel cubic Bezier interpolation curves and bone local translations (center/root motion scaled to meters) mapped to humanoid pose keys.
- Nested subsequence timelines (`subsequences`): embedded saved projects with start/speed remapping and optional camera override, up to four nesting levels.
- World clip recording/replay (`worldClip`): client-observed entity transform tracks (64-block radius, 20 Hz) and block changes captured to `boombox/world/<name>.json`; replayed during preview/editor/export with block/entity reconstruction, seek support and live-world restoration on stop.
- Offline WAV reader and lip-sync key generator (VRM 1.0 and 0.x vowels), audio bed metadata, live WAV preview plus ffmpeg-decoded preview cache for MP3/OGG/FLAC, and ffmpeg audio mux with volume/offset and time-dilation `atempo`.
- Subtitle cues with preview overlay rendering and ASS burn-in; aspect letterbox preview and export framing.
- Markers on the timeline ruler firing chat messages during playback.
- Render settings: aspect, size, fit, temporal supersampling, CRF, x264 preset, colour grade, vignette, grain, fades, subtitle burn-in, export range, FXAA, screen-space ray-marched ambient occlusion, screen-space ray-marched reflections, export world/entity freeze and project time dilation.
- Real post-effect chain `celerant_boombox:cinematic`: depth-buffer bokeh DOF driven by an eased focus track (`focusKeys`), FXAA anti-aliasing, screen-space ray-marched AO and screen-space reflections, with dynamic per-frame uniform updates. Runs in preview/editor and is baked into exported PNGs.
- Batch render queue of saved projects (`queue add/start/list/clear`), restoring the pre-queue project afterwards.
- Editor: camera selector, `+ Shot` button and shot track with inspector, timed-expression bars, markers, guides, undo/redo (`Ctrl+Z`/`Ctrl+Y`), plus the original timeline controls.
- Commands for every subsystem and updated `status`; Fabric and NeoForge client GameTests cover the paths, plus live Celerant runtime integration on both loaders with a real VRM fixture.

### Deliberately out of scope / remaining limits

- **3D model creation**: Boombox consumes existing VRM avatars; it does not create VRM models (VRoid/Blender remain the authoring tools).
- **Hardware ray tracing / path tracing / ray reconstruction**: Minecraft's Java OpenGL raster renderer exposes no hardware RT/DXR/path-tracing pipeline. Boombox delivers software screen-space ray-marched AO and reflections plus depth-buffer bokeh DOF, FXAA and temporal supersampling instead of Lumen/RTX-class global illumination.
- **World clip scope**: world replay reconstructs client-observed entity transforms and block states at 20 Hz; raw server network packets, inventories, sounds, particles and entities outside the recorded radius/not present in the client world are not recreated. `render freeze on` + nested subsequences compose deterministic local capture.
- **AI motion generation / mocap cleanup / retargeting authoring**: requires a skeletal animation authoring runtime beyond Celerant/Minecraft here; VMD camera/morph/bone rotation+translation import (with Bezier interpolation) and procedural ragdoll are provided.
- **VMD/IK scope**: MMD IK/dummy bones and morph groups are not imported. IK calibrates from Celerant's actual avatar skeleton profile when present and falls back to approximate proportions on older/absent Celerant; deltas remain parent-rest Euler rotations.
- **Celerant runtime compatibility**: the extended hooks require Celerant 1.3.3+ (with MCglTF 26.3-2.5.4+). Older Celerant builds fall back to single-expression rendering and no pose override. Live combined GameTests were verified on both Fabric and NeoForge (`26.3.0.119` + Architectury `22.1.7`).

## 5. Sources

- Unreal Engine documentation — Keyframing: https://dev.epicgames.com/documentation/unreal-engine/creating-animation-keyframes-in-unreal-engine
- Unreal Engine documentation — Sequencer Track List: https://dev.epicgames.com/documentation/unreal-engine/sequencer-track-list-in-unreal-engine
- Unreal Engine documentation — Camera Cut Track: https://dev.epicgames.com/documentation/en-us/unreal-engine/cinematic-camera-cut-track-in-unreal-engine
- Unreal Engine documentation — Cinematic Cameras / Focus Settings: https://dev.epicgames.com/documentation/unreal-engine/cinematic-cameras-in-unreal-engine
- Unreal Engine documentation — Camera Jibs and Dollies (Camera Rig Rail / Crane): https://dev.epicgames.com/documentation/unreal-engine/camera-jibs-and-dollies-in-unreal-engine
- Unreal Engine documentation — Movie Render Queue: https://dev.epicgames.com/documentation/en-us/unreal-engine/movie-render-queue
- Unreal Engine documentation — Rendering from Multiple Camera Angles: https://dev.epicgames.com/documentation/unreal-engine/rendering-from-multiple-camera-angles-in-unreal-engine
- Unity Cinemachine manual — Cinemachine and Timeline: https://docs.unity.cn/Packages/com.unity.cinemachine@6.6/manual/concept-timeline.html
- Unity Learn — Working with Activation Tracks / Timeline tracks: https://learn.unity.com/tutorial/working-with-activation-tracks-2019-3
- Unity Learn — Working with the Unity Recorder: https://learn.unity.com/tutorial/working-with-the-unity-recorder
- Unity Learn — Cinemachine Track and Dolly: https://learn.unity.com/tutorial/-2cinemachine-dolly-cart-and-track-2018
- VRM specification — Expression presets and override rules: https://vrm.dev/en/vrm1/expression
- three-vrm expression preset names / VRM 0.x mapping: https://pixiv.github.io/three-vrm/docs/types/types-vrmc-vrm-1.0.ExpressionPresetName.html
- MMD motion/bone/morph reference (MMDAgent-EX): https://mmdagent-ex.dev/docs/motion
- Blender Manual — Keyframe interpolation and Bézier handles: https://docs.blender.org/manual/en/latest/animation/keyframes/introduction.html
- Blender Manual — Markers / Bind Camera to Markers: https://docs.blender.org/manual/en/latest/animation/markers.html
- Blender Manual — Video Sequencer subtitles export / markers: http://docs.blender.org/manual/en/latest/video_sequencer/sequencer/navigating.html
- Cascadeur feature overview: https://cascadeur.com/
- VRoid Studio product page: https://vroid.com/en/studio
