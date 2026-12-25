# CurseForge publishing

> **Uploaded:** project ID `1876580` (description, icon, and gallery are edited on the authors page — the
> CurseForge API only uploads files). Latest upload **v1.2.0**: Fabric `10593553`, NeoForge `10593554`
> (`Client`, `26.3`, `Java 25`, `Fabric`/`NeoForge`, release). Description to paste: [`curseforge-description.md`](curseforge-description.md).

CurseForge's Author API can upload and update files for an existing project, but it **cannot create a project**.
Project creation and gallery/description editing happen on the CurseForge authors site.

## One-time setup (manual, account required)

1. Sign in at [authors.curseforge.com](https://authors.curseforge.com/) with the account that owns the mod.
2. Create a new Minecraft mod project:
   - Name: `Celerant Boombox`
   - Slug: `celerant-boombox`
   - Summary: use the Modrinth summary from [`modrinth.md`](modrinth.md)
   - Category: `Utility & QoL` / `Cosmetic` (whichever CurseForge offers for client mods)
   - Game: Minecraft, Mod loader: both Fabric and NeoForge files can live in one project
   - Upload the description body from [`modrinth.md`](modrinth.md), icon
     [`docs/branding/icon.png`](../../docs/branding/icon.png), and gallery images from `docs/media/` and
     `docs/gallery/`. CurseForge takes PNG, JPG, GIF, and WebP up to 2 MB each.
3. Generate an Author API token at
   [authors.curseforge.com/#/settings/api-tokens](https://authors.curseforge.com/#/settings/api-tokens).
4. Note the numeric project ID from the project URL (`.../minecraft/mc-mods/<slug>` → project overview shows the ID).

## Automated upload

Once the project exists:

```bash
# Windows PowerShell
$env:CURSEFORGE_API_TOKEN = "..."
python scripts/publish_curseforge.py --project-id <project-id> --dry-run
python scripts/publish_curseforge.py --project-id <project-id> --release-type release

# GitHub Actions: add repository secrets CURSEFORGE_API_TOKEN (and optionally CURSEFORGE_PROJECT_ID),
# then run the "Publish to CurseForge" workflow.
```

The script uploads both jars (Fabric + NeoForge) with:

- `gameVersionNames: ["26.3", "Fabric"]` / `["26.3", "NeoForge"]`
- `releaseType: release`
- display names `Celerant Boombox 1.1.0 (fabric)` / `(neoforge)`
- Markdown changelog from `CHANGELOG.md`

CurseForge moderators review the project/files before they become public; uploads return a file ID immediately.
