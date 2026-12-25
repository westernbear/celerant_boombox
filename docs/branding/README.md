# Brand assets

A boombox in 32x32 pixel art: a speaker on the left, a camera lens on the right, play in between.

| File | Use |
|---|---|
| `icon.png` | 512x512 icon for Modrinth and CurseForge |
| `logo.png` / `logo-on-light.png` | Icon and name on a transparent background, for dark / light pages |
| `logo.svg` | The same as `logo.png`, as vectors |
| `../social-preview.png` | 1280x640 card for GitHub, on a frame of Night Shift |
| `../../common/src/main/resources/assets/celerant_boombox/icon.png` | 256x256 mod icon (the same file is in `neoforge/src/main/resources/`) |

## Palette

| Role | Hex |
|---|---|
| Night, top / bottom | `#150C2C` / `#2F1B5C` |
| Pink (speaker, BOOMBOX) | `#FF4FA3` |
| Cyan (lens, level meter) | `#22D3EE` |
| Yellow (play) | `#FFD36B` |
| Shell | `#D9D1F0` |

Everything here is drawn by one script. Edit it and run it from the repo root (needs Pillow):

```bash
python scripts/generate_brand_assets.py
```
