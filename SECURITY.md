# Security Policy

## Supported versions

| Version | Supported |
|---|---|
| 1.0.x | Yes |
| < 1.0 | No |

Celerant Boombox is a client-side mod. Relevant security areas are project JSON parsing (`boombox/projects/*.json`),
project-name path handling, embedded export chat/command feedback, and the reflective Celerant bridge.

## Reporting a vulnerability

Please **do not** open a public issue for security problems.

Use GitHub's private vulnerability reporting:
[Report a vulnerability](https://github.com/westernbear/celerant_boombox/security/advisories/new)

Include:

- Affected version and loader (Fabric/NeoForge)
- Reproduction steps or a proof-of-concept project JSON
- Impact (crash, arbitrary file write/read, code execution, etc.)

You can expect an acknowledgement within a few days. Once a fix is released, we will credit reporters unless you ask
to stay anonymous.

## Out of scope

- Vulnerabilities in Minecraft, Fabric/NeoForge, Celerant, `ffmpeg`, or other dependencies (report those upstream)
- Issues that require a malicious local user with write access to your game directory
- The mod intentionally executes the system `ffmpeg` binary on `PATH` when exporting an MP4
