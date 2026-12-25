# VR integration research: Celerant Vivecraft and Boombox

Research date: 2026-12-25. Question: what can Boombox do for a performer in VR that it cannot do on a flat screen, once
[Celerant Vivecraft](https://github.com/westernbear/celerant-vivecraft) puts the headset, hands, and trackers on the
avatar?

Everything under *Measured* was run in a real Minecraft 26.3 client with Celerant 1.7.0, MCglTF 26.3-2.6.1, Celerant
Vivecraft 1.5.0, and Vivecraft 26.3-1.3.19, on Vivecraft's `NULLVR` provider: the VR render passes and poses are real,
the headset is not. **Nothing here was tried with a physical headset.**

## 1. Measured: Boombox 1.2.1 in VR

| Question | Result | Cause |
|---|---|---|
| Does a film play in VR? | No. 1.49 s of playback synced 0 frames; with VR off, the same project synced 118. | Boombox moved the timeline from `Camera.alignWithEntity`, and Vivecraft cancels that method in VR. |
| Do pose keys show on the live avatar? | No. The drawn bone was the live one, with and without a `wave` key. | The add-on sets a tracking pose every frame, and Celerant prefers it to a pose override. |
| Does an export work in VR? | No. Every picture was fully black. | The exporter reads the main render target; Vivecraft draws into its own. |
| Does Vivecraft's handheld camera see the avatar? | Yes, the whole body, in first and third person. | It is a render pass of its own that Vivecraft treats as third person. |
| Is the performance recordable? | Yes. The runtime holds a complete pose, 14 bones and a hip offset with a headset and two hands, renewed every frame. | The add-on solves the body before Celerant draws it. |

So VR and Boombox could be installed together, but a performer could neither run the timeline nor keep a performance.

## 2. Reference cases

| Case | What it does | What Boombox takes from it |
|---|---|---|
| [Mindshow](https://roadtovr.com/?p=165287) ([early demo](https://www.roadtovr.com/?p=51671)) | Perform one character, watch that take play back, perform against it. | A take plays at the place where it was recorded while the performer stands elsewhere and watches it. |
| [Immersive record and replay](https://discovery.ucl.ac.uk/10171387/1/_DC__Immersive_Record_and_Replay_for_Lively_Virtual_Environments%20%282%29.pdf) (UCL) | Records people in a virtual environment and replays them there. | The recording keeps the place and the body yaw, and not only the pose. |
| [Unreal Take Recorder](https://dev.epicgames.com/documentation/en-us/unreal-engine/take-recorder-in-unreal-engine) | Records performances as takes for use in Sequencer. | Takes are files of their own that are never overwritten; a project holds cues that refer to them. |
| [Unreal VCam](https://dev.epicgames.com/documentation/en-us/unreal-engine/unreal-vcam-tools-and-configuration-in-unreal-engine) | A device in the hand is the camera; settings map and steady its motion. | `/boombox take camera` films from the hand; `smoothing` steadies it. |
| [Warudo Motion Recorder](https://docs.warudo.app/docs/assets/motion-recorder) | Records an avatar's skeleton and expressions for playback in Warudo. | Records what the avatar shows, after the solver, and not raw device poses. |
| [Virtual Motion Recorder](https://booth.pm/en/items/3348328) | Records VR tracking on a VRM and starts from inside VR. | Two keys for Vivecraft's radial menu, a count-in, and haptic ticks. |
| [Beat Saber Camera2](https://github.com/kinsi55/CS_BeatSaber_Camera2) | Shows desktop viewers cameras of their own. | During a film the desktop shows the film camera, and the headset keeps the performer's view. |
| [Vivecraft 1.3.5](https://modrinth.com/mod/vivecraft/version/1.21.3-1.3.5-fabric) | Adds ReplayMod and Flashback support. | Precedent for recording VR players; the changelog does not say what is recorded. |

## 3. Implemented

- **Body takes** (`/boombox take record`). The pose Celerant shows, the place, and the body yaw, at up to 60 frames per
  second of film time, about 30 KB per second. A take plays without VR and without Vivecraft, and it exports.
- **Hand-held shots** (`/boombox take camera`). The path of Vivecraft's camera becomes normal keys of the active Boombox
  camera, smoothed over 0.3 s, at most 20 per second.
- **Films run in VR.** The timeline moves once per frame, before Vivecraft's passes. The film camera is shown through
  Vivecraft's camera, so the desktop sees the shot. Post effects and hits stay out of the headset.
- **Pose keys work on a live body.** A take beats pose keys, pose keys beat live tracking, and tracking comes back when
  neither is active.
- **Export in VR is refused** with a message, where it used to write black pictures.

### Order of poses

```
take  >  pose keys, camera gaze, IK  >  live VR body  >  walking animation
```

### Why the parts are where they are

- The pose is read from Celerant and not from Vivecraft. The solver has already fitted it to the avatar's proportions,
  so a take does not need the headset, the calibration, or the add-on again.
- Vivecraft's camera is not part of its public API. All uses are in `VivecraftBridge`; a version that changes the camera
  costs these features and nothing else.
- The headset view is never moved. Film cameras, shakes, and cuts in a headset make people sick.

## 4. Left out

| Idea | Why |
|---|---|
| Recording a body that Celerant's sidecar moves | Its motion goes to Celerant's own receiver and not through the tracking pose. Recording it needs a hook in Celerant. |
| Fingers | Takes hold the bones of the tracking pose. Celerant Vivecraft does not track fingers. |
| Facial expressions in takes | Expression keys and `/boombox lipsync` already cover them, and they can be edited. |
| Several performers in one film | Boombox films one avatar, the player's. |
| Export while in VR | It needs a render target of its own beside Vivecraft's. A take exports with VR off, which Vivecraft allows without a restart. |
| Removing camera keys that change nothing | 20 keys per second stay well below the limit of a project. |

## 5. Checks

`VivecraftChecks` runs on both loaders and asserts, with the real jars: the timeline runs in VR; pose keys beat the live
body only while they last; the desktop has the hit effect and the headset does not; a take starts where it was asked to,
follows the player, and plays back with the raised hand at the recorded place; a hand-held shot ends where the hand is;
the same take plays and exports with VR off; a missing take is named. See *Build & test* in the README.
