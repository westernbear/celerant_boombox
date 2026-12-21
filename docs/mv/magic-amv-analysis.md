# Reference analysis — "Magic" official anime music video (Kahze x Red Rob)

Source: <https://www.youtube.com/watch?v=_Lb2EQbMxhA> — *Magic - Kahze x Red Rob | Official Anime Music Video*
(Kahze, 2025; Frieren: Beyond Journey's End footage). This is the shot-by-shot breakdown used to build the
in-game **Magic MV** recreation (`magic_mv`), which follows the reference's timing, cut rhythm, palette script,
typography system and section structure with original CC0 audio, original lyric captions and a Minecraft/VRM stage.

> The reference's music, lyrics and anime footage are copyrighted. They are analysed here and **not** bundled in
> this repository; the recreation substitutes an original synthesised CC0 track (`assets/mv/magic_dawn.wav`) and
> original captions written to the same beat grid. See [`magic-mv.md`](magic-mv.md) for the asset credits.

## 1. Format & technical profile

| Property | Reference | Recreation |
|---|---|---|-----------|
| Duration | 202.0 s (3:22) | 202.0 s |
| Frame rate | 30 fps | 30 fps |
| Master frame | 1920×1080, 16:9, with ~2.4:1 letterbox bars | 1920×1080, 16:9 full-bleed (`render aspect 16:9`) |
| Tempo grid | ~126 BPM, 16th-note edit grid | 126 BPM (beat = 0.47619 s, 424 beats) |
| Cuts | ~130 scene changes merged to 118 shots | 118 hard-cut shots on the same timestamps |
| Fade | fade-in ~1.4 s, fade-out ~2.6 s to black | `render fade` 1.3 s in / 2.6 s out |
| Audio | synth-pop / future-bass, sung hook | original CC0 instrumental, same section map |

## 2. Macro structure (beat grid)

The reference's cuts and vocal entries sit on a 126 BPM grid. Section boundaries used by the recreation:

| Section | Beats | Time | Reference content | Palette |
|---|---|---|---|---|
| Intro | 0–34 | 0:00–0:16 | misty mountains, dandelion-seed sky, forest credits, golden sea of clouds, white sky, title card over meadow | teal-green, cream, amber |
| Verse 1 | 34–67 | 0:16–0:31 | walking feet on bridge, ember bokeh, waterfall canyon, profile, ruin wall sit, sky streak, tree sit | green + warm orange |
| Pre-hook 1 | 67–97 | 0:31–0:46 | forest clearing, group walk, hero statue, close-up, red flower field, flower-crown close-up, white flowers, cream flash, gold | green, red/yellow flowers, cream, red-gold |
| Hook 1 | 97–141 | 0:46–1:07 | sunset "HOME", flying figures in sky, teal forest glow, "magic in your hand", top-down walk, clock face, chibi, polaroid wall, glow portal | amber, deep teal, cream |
| Break 1 | 141–164 | 1:07–1:18 | dark burst, night forest fire, blue profile, starry sky silhouette, eye close-ups, glowing figure | deep blue, orange fire |
| Verse 2 | 164–194 | 1:18–1:32 | watercolour field, autumn forest, golden fields, sky profile, paint-splatter flower, Himmel profile/close/forest, surprised face, flower field | autumn orange, green, paint colours |
| Pre-hook 2 | 194–225 | 1:32–1:47 | profile, warm close-up, closed-eyes smile, cream flash, sky, jump, autumn group, water swirl, magic fish, sunset cliff | cream, amber, teal |
| Hook 2 | 225–253 | 1:47–2:00 | "WORLD" sky, clouds, polaroids, green portal, campfire, purple flowers group, green valley, night valley, ripple eye | teal, cream, night blue, warm fire |
| Break 2 | 253–289 | 2:00–2:17 | kinetic typography sequence: "KNOW", hatched sketch, paint splatter, repeated "WHERE?", manga-panel collage, red leaf face, group walk, cliff, back-to-sky, cliff staff | deep blue, red/orange splatter, sepia |
| Final chorus A | 289–322 | 2:17–2:33 | starry petals, red-accent face, "STAND", warm closed eyes, jump, flowing hair, "HOME" letters, teal silhouettes, dark statue | night blue, cream, warm gold |
| Final chorus B | 322–419 | 2:33–3:19 | sunset arms-out silhouette, clouds, reprises of forest/portal/cliff/campfire/statue/valley/chibi/split/clouds | amber, teal, green, night blue |
| Outro | 419–424 | 3:19–3:22 | fade to black | black |

Energy curve (RMS per 2 s of the reference track): quiet 0–16 s, gentle 16–31 s, full 32–138 s, stripped 2:18–2:30,
peak 2:31–3:16, silence from 3:20.

## 3. Editing rhythm

- **118 shots in 199 s of picture** — average shot length 1.69 s; median ~1.1 s.
- Longest holds are the **title card** (5.6 s), the **kinetic teal-silhouette shot** (7.6 s), the **arms-wide sunset
  silhouette** (6.2 s), **polaroid wall** (3.7 s) and the **flower-crown close-up** (3.8 s). Everything else is
  cut on lyric syllables and beats.
- Hook sections cut on half-bars (0.95 s) and quarter-bars (0.48 s). Break 2 is the fastest: 12 shots in 17 s with
  kinetic captions landing on the same beat as each cut.
- **Reprise editing**: the final chorus B (2:33–3:19) recycles the green-forest, portal, cliff, campfire, flower
  statue, valley, chibi and split-screen shots from Hook 2 / Break 2 in the same order at faster cadence, closing
  on the white clouds shot before the fade.
- **Match-cut motifs**: profile close-up → wide landscape → object detail repeats in every section; eyes and
  closed-eye faces recur as punctuation before downbeats.

## 4. Colour script

| Motif | Where | Palette |
|---|---|---|
| Pastoral teal | intro, verse 1, flower fields, final B | emerald green, cyan sky, pink/red/yellow flower carpet, cream light |
| Golden sunset | pre-hook 1, Hook 1 "HOME", cliff shots, final B | amber, orange, red sandstone, glowing sun, deep silhouettes |
| Autumn | verse 2, pre-hook 2 | orange/red/yellow foliage, amber ground glow, warm skin tones |
| Night / starlight | Break 1, Hook 2 valleys, Break 2 panels, Final A | navy, cobalt, cyan rim light, white stars, soul-blue glow |
| Firelight | Break 1, Hook 2 campfire, Final B campfire | black-blue frame, saturated orange/red glow |
| High-key cream | title card, flash frames, polaroids, closed-eyes | white/cream, soft gold, low contrast |
| Paint splatter | verse 2 splatter flower, Break 2 "AND YOU DON'T KNOW" | magenta, red, orange, cyan on dark |
| Hero statue | pre-hook 1, Hook 1/2 silhouettes, Final A/B | moss green, oxidised copper, lime rim light |

## 5. Typography system

The reference is a **lyric video** as much as an AMV. Four typographic voices repeat:

1. **Handwritten script** (white/cream, brush-script, italic slant, slight glow) — carries the sung lines, often
   split across two positions ("Water FALLS" top, "in my wake" bottom).
2. **Display script** (much larger, same face) — one word per phrase: `WALK`, `PLAN`, `GOLD`, `HOME`, `WORLD`,
   `STAND`, `KNOW`, `FOR`, `OH!`.
3. **Small caps sans tags** — tiny all-caps captions in corners/bottom (`ON TOP OF THE`, `THAT IT'S A LONELY ROAD`,
   `DON'T LET GO`, `KNOW THAT IT'S A LONELY ROAD`), plus the credit lines in the intro.
4. **Kinetic repeated word** — `WHERE?` appears 5 times scattered across the frame in Break 2; `HOME` is printed
   behind the characters as environmental lettering.

The title card (14.7–20.3 s) stacks three lines: a small top tag, a large centre logo (`MAGIC`), and a small
bottom credit line. The end card fades in over the last 2.5 s.

The recreation reproduces this system with Boombox's per-cue subtitle styles (`font`, `scale`, `color`, `bold`,
`italic`, `fade`): `Lobster Two` bold italic for script/display lines in cream `#FFF3DA` / `#FFF6E4`, and small
sans tags in `#FFE9C4` / white, emitted as ASS override tags and burned in by the mod's ffmpeg export.

## 6. Shot-by-shot table

Cut boundaries are the reference's scene-change timestamps (seconds). "Recreation" is the Boombox camera + move
used for the matching shot in `MagicMvCapture` (sets: meadow, ruin, canyon, autumn, night, statue, cream, cliff).

| # | Start–End | Reference shot | Palette | Recreation |
|---|---|---|---|---|
| 1 | 0.00–3.30 | Misty mountain ridge with pines and lens bloom | teal-green | meadow_wide SKY |
| 2 | 3.30–5.27 | Sky with floating dandelion seeds | cyan/white | cliff_wide SKY_R |
| 3 | 5.27–6.13 | Dark forest trunks flash | deep green | autumn_mid PUSH_IN |
| 4 | 6.13–7.13 | Forest sunlight, script credit "Red Rob" | green | autumn_wide PAN_L |
| 5 | 7.13–9.03 | Frieren side profile in forest, script credit "Axii" | green/cream | autumn_close PUSH_IN |
| 6 | 9.03–11.80 | Sunbeams through tall trees, credits | green | autumn_wide CRANE_UP |
| 7 | 11.80–13.73 | Golden sunset over sea of clouds, silhouette | amber/red | cliff_wide SKY |
| 8 | 13.73–14.70 | High-key white sky over forest | cream/teal | meadow_wide SKY_R |
| 9 | 14.70–20.33 | **Title card**: meadow with stone, top tag, `MAGIC` logo, bottom credit | green/cream | meadow_wide PUSH_IN |
| 10 | 20.33–23.53 | Feet walking on stone bridge, display `WALK` | green/warm | meadow_low PAN_R (walk) |
| 11 | 23.53–27.23 | Warm ember bokeh close-up, script line | orange/gold | ruin_close PUSH_IN (walk) |
| 12 | 27.23–29.10 | Waterfall canyon, tiny figure on rock, script `Water FALLS` | teal/stone | canyon_wide PUSH_IN |
| 13 | 29.10–30.53 | Frieren profile, script "in my wake" | green/cream | canyon_close PUSH_IN |
| 14 | 30.53–31.37 | Sitting on orange ruin wall with staff, script "as I dance" | orange/teal | ruin_mid ORBIT_R (sit) |
| 15 | 31.37–31.77 | Orange blur, script "through these plains" | red-orange | ruin_close PAN_L (dance) |
| 16 | 31.77–33.73 | Cyan sky diagonal light streak, script "let the Wind" | cyan | cliff_wide SKY |
| 17 | 33.73–34.67 | Sky and treetops, script "KISS MY FACE" | teal/green | meadow_wide SKY_R |
| 18 | 34.67–35.53 | Frieren profile close, script fragment | green | meadow_close PUSH_IN (wind) |
| 19 | 35.53–36.60 | Sitting against tree in dark forest, bottom caption | dark green | autumn_mid CRANE_DOWN (sit) |
| 20 | 36.60–37.53 | Wide forest clearing, group standing, script "with every Chance" | green | autumn_wide PAN_L |
| 21 | 37.53–39.50 | Mossy hero statue in green light, script "every Step" | moss green | statue_wide PUSH_IN |
| 22 | 39.50–41.90 | Statue with Frieren and companions, script "Everywhere" | green | statue_mid ORBIT_R |
| 23 | 41.90–42.30 | Close-up surprised face flash | green | statue_close PUSH_IN |
| 24 | 42.30–43.27 | Wide red/yellow flower field, script "Everywhere YOU GO" | red/yellow/teal | meadow_wide PAN_R |
| 25 | 43.27–47.03 | Flower-crown face over flower field, display `PLAN` | red/orange | meadow_close PUSH_IN |
| 26 | 47.03–48.97 | Himmel close-up warm smile, script fragment | teal/warm | ruin_close PUSH_IN (reach) |
| 27 | 48.97–50.80 | White/blue flowers close-up, small caption | white/blue/gold | meadow_mid WALL |
| 28 | 50.80–52.23 | Cream flash frame, soft crowd silhouettes | cream | cream_wide PUSH_IN |
| 29 | 52.23–54.80 | Red-gold abstract close, script "gold" | red/gold | ruin_close ORBIT_L (dance) |
| 30 | 54.80–55.60 | Sunset with trees, display `HOME` | amber | cliff_wide PUSH_IN |
| 31 | 55.60–56.53 | Sky with flying figures and light trail, script line | cream/teal | cliff_wide SKY_R (arms wide) |
| 32 | 56.53–57.57 | Glowing staff in teal forest, script "let go" | teal | statue_mid PUSH_IN (wish) |
| 33 | 57.57–58.47 | Teal night forest bokeh, script "MAGIC in your Hand" | deep teal | night_mid ORBIT_L (wish) |
| 34 | 58.47–59.37 | Top-down group on brick road, warm light | warm brown | top_down PUSH_IN (walk) |
| 35 | 59.37–61.30 | Clock face and numerals in teal, display `WORLD` | teal | cream_mid ORBIT_R (dance) |
| 36 | 61.30–62.27 | Stylised chibi Frieren with staff, `STAND ON TOP OF THE WORLD` | teal/red | cream_mid PUSH_IN (cheer) |
| 37 | 62.27–63.27 | Framed polaroid of Frieren on cream wall, falling leaves | cream | cream_wide WALL (wave) |
| 38 | 63.27–65.27 | Blurred forest with glowing portal | green/teal | autumn_mid ORBIT_L (walk) |
| 39 | 65.27–66.10 | Dark radial speed-line burst | black/white | top_down ORBIT_R (walk) |
| 40 | 66.10–67.10 | Dark interior in film frame | dark teal | night_mid PAN_L |
| 41 | 67.10–67.60 | Dark interior continuation | dark teal | night_close PUSH_IN |
| 42 | 67.60–68.77 | Blue-tinted Frieren profile | blue | night_close PUSH_IN (look up) |
| 43 | 68.77–70.83 | Starry night sky with Himmel silhouette, framed | navy | night_wide CRANE_UP |
| 44 | 70.83–71.43 | Extreme close-up eye with blue rim light | blue | night_close PUSH_IN (wish) |
| 45 | 71.43–71.93 | Second eye close-up | blue | night_close PAN_L (wish) |
| 46 | 71.93–73.33 | Night forest with orange glow and small figure | orange/black | ruin_mid ORBIT_R (wish) |
| 47 | 73.33–75.60 | Watercolour-style Frieren in field | cream/green | meadow_wide PAN_L (walk) |
| 48 | 75.60–77.60 | Autumn forest with glowing ground, script line | orange | autumn_wide CRANE_UP (dance) |
| 49 | 77.60–78.37 | Aerial golden fields and river | gold/orange | cliff_wide SKY_R (dance) |
| 50 | 78.37–79.40 | Frieren profile against bright sky, script "I" | cream/teal | cliff_close PUSH_IN (wind) |
| 51 | 79.40–80.40 | Flower on paint-splatter backdrop, script "A NEW" | magenta/red/cyan | meadow_mid WALL (dance) |
| 52 | 80.40–83.20 | Himmel profile close-up with warm bokeh, script "I ALWAYS" | warm/cream | ruin_close PUSH_IN |
| 53 | 83.20–83.90 | Himmel smiling in green forest, script "ALWAYS" | green | meadow_close PUSH_IN |
| 54 | 83.90–85.03 | Himmel in autumn forest, script "DREAMED OF" | orange | autumn_close PUSH_IN |
| 55 | 85.03–89.80 | Frieren surprised in tall grass, script "DANCING" | green | autumn_close PUSH_IN |
| 56 | 89.80–91.43 | Wide red flower field with tiny figure, script "Everywhere" | red/teal | meadow_wide PAN_R (dance) |
| 57 | 91.43–92.27 | Frieren profile on teal, script line | teal/cream | canyon_close PUSH_IN (wind) |
| 58 | 92.27–92.63 | Himmel warm close-up flash, script line | warm | ruin_close PAN_L |
| 59 | 92.63–94.60 | Frieren closed-eyes smile in warm light, script line | amber | ruin_close ORBIT_R (wish) |
| 60 | 94.60–95.53 | Cream flash with thin line and text | cream | cream_mid PUSH_IN |
| 61 | 95.53–96.40 | Bright sky over yellow-green field | teal/yellow | cliff_wide SKY |
| 62 | 96.40–97.47 | Boots leaping over white clouds, small text | cream | cliff_low PUSH_IN (leap) |
| 63 | 97.47–98.40 | Autumn forest group, script "take the leap" | orange | autumn_wide PUSH_IN (walk) |
| 64 | 98.40–100.37 | Teal water swirl with small Frieren | teal | canyon_wide ORBIT_L (dance) |
| 65 | 100.37–102.77 | Green magic fish over white sky, `MAGIC IN YOUR HAND` | teal/white | canyon_mid WALL (wind) |
| 66 | 102.77–103.17 | Sunset cliff and ruins, script "YOU WILL" | orange | cliff_wide CRANE_UP (reach) |
| 67 | 103.17–104.13 | Cyan sky, display `WORLD` | cyan | cliff_wide SKY_R |
| 68 | 104.13–107.90 | White clouds and sky | cream/teal | meadow_wide SKY_R |
| 69 | 107.90–109.83 | Floating framed photos in clouds | cream/blue | cream_wide WALL (wave) |
| 70 | 109.83–111.67 | Dark forest with green portal | dark green | autumn_mid PUSH_IN (wish) |
| 71 | 111.67–113.10 | Night campfire with figures | black/orange | ruin_mid PUSH_IN (wish) |
| 72 | 113.10–115.67 | Group standing among purple flowers, film border | teal/purple | statue_wide PAN_L |
| 73 | 115.67–116.47 | Wide green valley with walking figures | green | meadow_wide CRANE_UP (dance) |
| 74 | 116.47–117.40 | Framed dark-blue night valley | navy | night_wide PUSH_IN (look up) |
| 75 | 117.40–118.43 | Eye close-up with water ripple overlay | blue | night_close PUSH_IN (wish) |
| 76 | 118.43–119.33 | Chibi closed-eyes face, `KNOW` | teal | cream_mid PUSH_IN (cheer) |
| 77 | 119.33–120.23 | Hatched sketch on dark blue framed, bottom caption | navy | night_mid PAN_R |
| 78 | 120.23–122.13 | Paint-splatter field, arms spread, `AND YOU DON'T KNOW` | red/orange/blue | ruin_mid ORBIT_L (arms wide) |
| 79 | 122.13–122.97 | Collage of figure with repeated `WHERE?` | yellow/teal | meadow_mid ORBIT_R (reach) |
| 80 | 122.97–125.97 | Monochrome manga-panel collage, `IF YOU'LL MAKE IT` | black/white | night_wide PAN_L |
| 81 | 125.97–126.97 | Face close-up with red leaf over eye, caption | orange/red | autumn_close PUSH_IN (wind) |
| 82 | 126.97–127.90 | Group from behind walking, `OH!` | orange | autumn_wide PAN_R (walk) |
| 83 | 127.90–129.57 | Wide cliff landscape with tiny figure | green/teal | cliff_wide PUSH_IN (reach) |
| 84 | 129.57–131.67 | Frieren from behind looking at sky, `FAR FROM HOME` | cream/teal | meadow_wide CRANE_UP (look up) |
| 85 | 131.67–132.80 | Staff raised on cliff against bright sky | cream/teal | cliff_low ORBIT_R (reach) |
| 86 | 132.80–134.17 | Starry night with pink petals | navy/pink | night_wide ORBIT_L (look up) |
| 87 | 134.17–134.63 | Face close-up with red accent | navy/red | night_close PUSH_IN (wish) |
| 88 | 134.63–136.47 | Cream/green frame with sketched figure, `STAND` | cream/green | cream_mid PUSH_IN (resolve) |
| 89 | 136.47–139.63 | Closed eyes in warm beige light | warm | ruin_close PUSH_IN (wish) |
| 90 | 139.63–141.20 | Figure jumping across bright sky, `FOR` | cream | cliff_low PUSH_IN (leap) |
| 91 | 141.20–145.13 | Flowing hair close-up, `LONELY ROAD` | teal | autumn_mid ORBIT_R (dance) |
| 92 | 145.13–146.03 | Himmel and Fern facing, large `HOME` lettering | cream/teal | cliff_wide PUSH_IN (look up) |
| 93 | 146.03–153.63 | Teal silhouettes facing giant statue, `IN THE SMOKE` | teal | statue_wide CRANE_UP (wish) |
| 94 | 153.63–155.57 | Dark statue with green glow, `DON'T LET GO` | dark teal | statue_low PUSH_IN (wish) |
| 95 | 155.57–157.40 | Sunset silhouette with arms out, framed, `FOR` | amber | cliff_wide PUSH_IN (arms wide) |
| 96 | 157.40–158.83 | White clouds, faint `WORLD` | white | meadow_wide SKY |
| 97 | 158.83–160.33 | Green forest Frieren, small `FOR YOU` | green | meadow_mid PUSH_IN (dance) |
| 98 | 160.33–161.13 | Portal glow, `DON'T LET GO` | dark green | autumn_mid PAN_L (wish) |
| 99 | 161.13–162.03 | Cliff sunset wide | amber | cliff_wide PAN_L (look up) |
| 100 | 162.03–163.23 | Campfire night, `LONELY ROAD` | dark/orange | ruin_mid ORBIT_R (wish) |
| 101 | 163.23–165.03 | Flower-framed statue, `DON'T LET GO` | green/purple | statue_wide ORBIT_L (wish) |
| 102 | 165.03–170.47 | Campfire and figures, `MAGIC IN YOUR HAND` | dark/orange | ruin_mid CRANE_UP (wish) |
| 103 | 170.47–172.70 | Green valley wide | green | meadow_wide CRANE_UP (dance) |
| 104 | 172.70–173.53 | Teal chibi figure | teal | canyon_mid PUSH_IN (cheer) |
| 105 | 173.53–176.23 | Split panel elder/Frieren | navy/teal | night_wide PAN_R (resolve) |
| 106 | 176.23–180.80 | White cloud sky | white/cream | cream_mid PUSH_IN (wish) |
| 107 | 180.80–186.97 | Sunset silhouette, arms wide, framed, `ON TOP OF THE WORLD` | amber | cliff_low ORBIT_L (arms wide) |
| 108 | 186.97–187.90 | Green forest reprise | green | meadow_mid PUSH_IN (dance) |
| 109 | 187.90–188.87 | Portal reprise | dark green | autumn_mid PUSH_IN (wish) |
| 110 | 188.87–189.30 | Cliff reprise | amber | cliff_wide PUSH_IN (look up) |
| 111 | 189.30–190.53 | Campfire reprise | dark/orange | ruin_mid PUSH_IN (wish) |
| 112 | 190.53–192.63 | Flower statue reprise | green/purple | statue_wide PUSH_IN (wish) |
| 113 | 192.63–193.30 | Campfire close reprise | dark/orange | ruin_close PUSH_IN (wish) |
| 114 | 193.30–194.13 | Green valley reprise | green | meadow_wide PUSH_IN (dance) |
| 115 | 194.13–195.13 | Teal chibi reprise | teal | canyon_mid PUSH_IN (cheer) |
| 116 | 195.13–195.63 | Split panel reprise | navy/teal | night_wide PUSH_IN (resolve) |
| 117 | 195.63–199.37 | White clouds reprise, `ON TOP OF THE WORLD` | white/cream | cream_mid PUSH_IN (wish) |
| 118 | 199.37–202.00 | Fade to black, end card | black | meadow_wide SKY |

## 7. What the recreation keeps vs substitutes

**Followed closely**
- 202 s runtime, 30 fps, 16:9, 126 BPM grid, 118 shot cuts on the reference timestamps, fade in/out.
- Section energy map (quiet intro → verse → pre-hook build → full hook → break → verse 2 → pre-hook → hook 2 →
  kinetic break → stripped final A → full final B → outro).
- Eight-palette colour script (pastoral teal, golden sunset, autumn, night, firelight, cream, paint splatter,
  mossy statue) built as a 360° block diorama with one themed backdrop per palette.
- Typography system: script lyric lines, large display words, small caps tags, repeated kinetic `WHERE?`, title
  card stack and end card, with per-cue font/scale/colour/fade styling.
- Acting beats per shot (walk, sit against tree, wind, dance, reach, hands-to-chest wish with closed eyes, leap,
  arms-wide climax, cheer, wave, resolve) and expression curve (wonder, joy, fun, sorrow, resolve, blinks,
  lip-sync vowels, comic accents).
- Reprise cadence in the final chorus, shallow-DOF close-ups and rack focus, handheld camera texture.

**Substituted (copyright-safe, all CC0/original)**
- Audio: original 202 s instrumental synthesised by `scripts/generate_magic_mv_audio.py` (126 BPM, same section
  map), bundled as `assets/mv/magic_dawn.wav`.
- Captions: original lyric script timed to the same beat grid and typographic roles.
- Footage: Minecraft block-built sets and the Genshin Impact **Furina V1** VRM by Madoka-Senpai (VRoid Hub, credited in `assets/mv/CREDITS.md`) rendered in-game by Celerant Boombox.
