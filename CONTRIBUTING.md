# Contributing to Celerant Boombox

Thanks for helping improve Boombox! Bug reports, VRM showcase clips, documentation fixes, and PRs for both Fabric and
NeoForge are welcome.

## Quick start

Requirements:

- JDK 25
- A graphical session with OpenGL for client GameTests (or Xvfb on Linux)
- Git

```bash
git clone https://github.com/westernbear/celerant_boombox.git
cd celerant_boombox

./gradlew :common:test               # unit tests for timeline math, JSON store and export planning
./gradlew :fabric:build :neoforge:build
./gradlew runFabricClientGameTest    # or runNeoForgeClientGameTest / runClientGameTests
```

The distributable jars are written to `fabric/build/libs/celerant_boombox-fabric-<version>.jar` and
`neoforge/build/libs/celerant_boombox-neoforge-<version>.jar`.

## Project layout

| Path | What lives there |
|---|---|
| `common/src/main/java/.../cinematic` | Platform-independent project model, camera sampler, JSON store and frame exporter |
| `common/src/main/java/.../client` | Controller state machine, Celerant reflection bridge, shared commands |
| `common/src/main/java/.../client/editor` | Timeline editor screen (`BoomboxEditorScreen`) |
| `common/src/main/java/.../mixin` | Camera/FOV override and post-frame export hook |
| `common/src/gametest/java` | Shared Fabric + NeoForge client GameTest suite and gallery capture |
| `common/src/test/java` | JUnit tests |
| `fabric/` / `neoforge/` | Loader entrypoints, keybind registration, platform run configs |
| `docs/` | Gallery, social preview and publishing playbooks |

Keep gameplay/timeline logic in `common`; only put loader-specific glue in `fabric` and `neoforge`.

## Coding guidelines

- Java 25, 4-space indentation, matching the existing style.
- Keep the project/client model platform-neutral inside `cinematic/`; add unit tests there when changing math or JSON.
- Validate user input at the model boundary (project names, keyframe ranges, fps) and surface clear messages in the
  editor status bar/commands.
- Celerant access is best-effort reflection: missing Celerant must never crash recording, editing, preview or export.
- New editor shortcuts/buttons should update `README.md` and, if they change the visual layout, regenerate the gallery.
- UI strings are currently English literals in the editor; keybind translations live under
  `common/src/main/resources/assets/celerant_boombox/lang/`.

## Tests

- Unit tests: `./gradlew :common:test`
- Client GameTests: `./gradlew :fabric:runClientGameTest` and `./gradlew :neoforge:runClientGameTest`
- Gallery capture (optional): `./gradlew :fabric:runClientGameTest -PboomboxGalleryDir="$PWD/docs/gallery"`

For UI/rendering changes, attach a before/after screenshot or short clip to your PR. The editor can be opened with
`/boombox editor` or `F6` in a singleplayer test world.

## Pull requests

1. Open an issue first for larger features or behavior changes so the approach can be agreed on.
2. Keep PRs focused; update tests and docs in the same PR.
3. Run the checks listed in the PR template and mention any check you could not run (for example without Celerant or
   without `ffmpeg` installed).
4. Use clear commit messages (Conventional Commit prefixes like `feat:`, `fix:`, `test:`, `docs:` are appreciated).

## Reporting bugs and requesting features

Use the issue templates in `.github/ISSUE_TEMPLATE/`. Include your Minecraft/Celerant/loader versions, `logs/latest.log`
and exact reproduction steps. For security issues, follow [SECURITY.md](SECURITY.md) instead of opening a public issue.

## Community

By participating you agree to follow [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md). Share your shots, ask setup questions,
and discuss ideas in [GitHub Discussions](https://github.com/westernbear/celerant_boombox/discussions).
