# Brand assets

| File | Use |
|---|---|
| `logo.png` | Full wordmark on transparent background, light text (dark backgrounds, README banners, videos) |
| `logo-on-light.png` | Full wordmark on transparent background, dark text (light backgrounds, docs) |
| `logo.svg` | Vector wordmark + mark (fonts: Segoe UI / Arial fallback) |
| `../social-preview.png` | 1280×640 GitHub social preview banner and README hero image |
| `../../common/src/main/resources/assets/celerant_boombox/icon.png` | 256×256 mod icon (also copied to `neoforge/src/main/resources/icon.png`) |
| `../gallery/*.png` | In-game editor screenshots for README / Modrinth / CurseForge |

## Palette

| Role | Hex |
|---|---|
| Background top / bottom | `#0D1119` / `#1B2434` |
| Accent (camera keys, BOOMBOX) | `#E8A33D` |
| Secondary (expression keys) | `#5CC8FF` |
| Playhead / alert | `#FF5C66` |
| Text on dark | `#F5F7FB` |
| Muted text | `#A0ADC1` |

Regenerate PNGs (icon, social preview, both logo variants) from the repo root:

```bash
python scripts/generate_brand_assets.py
```

Requires Pillow. `docs/branding/logo.svg` is edited by hand.
