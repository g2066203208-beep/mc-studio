# 天使堕落 · Fallen Angel Card

7.6-second portrait card animation, 30 fps offline export (228 frames, 840×1260 MP4). The live canvas is 420×630 logical pixels; it uses no composited storyboard or frame sheet at runtime.

## Files
- `assets/*.png`: 21 isolated RGBA sprites; each is loaded by name. `tree`, `heaven`, `cloud-far`, `cloud-near`, `mountains`, `terrain` are separately extracted from the NEW isolated environmental sprite atlas (`source-environment.png`). All other sprites are generated from independently authored SVG components in `make_assets.py`, including articulated limb segments and mirrored wings.
- `assets/*.svg`: editable character and particle originals. `wing-left.png` is the exact mirror of `wing-right.png`.
- `index.html`, `card.js`: interactive canvas, replay/pause/scrub, seeded particle motion, articulated limbs and wings, separate halo, multi-depth parallax, impact flash/shake/dust and post-impact fold.
- `render_video.py`: offline deterministic Playwright/FFmpeg renderer with embedded PNG bytes. Run `python render_video.py`; `--preview` renders seven test frames only.
- `fallen-angel.mp4`: rendered result, silent.
- `source-environment.png`: generation source for the six environmental components; NOT used in the player.

## Timing
0–1.15s appearance; 1.15–2.18s suspended; 2.18–4.25s accelerating fall; 4.25s ground impact; 4.25–4.93s recovery/bounce/wing fold; 4.93–7.60s settling. Collision is scripted in 2D, not rigid-body simulation. No game integration yet.

## Run
Serve the directory via a normal static web server (or GitHub Pages) and open `index.html`. No third-party runtime dependencies. For asset regeneration: Python, Pillow, NumPy, CairoSVG. For video export: Python, Playwright, Chromium, FFmpeg. `python make_assets.py` recreates the PNGs. All art is newly authored/generated for this card.
