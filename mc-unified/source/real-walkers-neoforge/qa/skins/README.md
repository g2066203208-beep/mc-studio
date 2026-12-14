# Offline approved skin intake

Requires Python with Pillow. Run the synthetic tests with
`python -B -m unittest -v` from this directory.
Run intake with `python -B intake.py /local/corpus /local/allowlist.json /local/new-stage`.

The tool does not download assets, classify eyes, generate frames, edit the game, or
issue game-verification status. Treat the input as approved only after human review.
Use the Living Skin manifest for candidate rectangles; it is not an allowlist.

The allowlist is a JSON object `{"version":1,"skins":[...]}`. Each skin row specifies:

- `id`: local corpus ID, such as `"2861"`. Reads `skin/<id>.png` and `patch/<id>/<index>.png`.
- `model`: `wide` or `slim`; `digest`: SHA-256 of decoded 64×64 RGBA bytes in row-major order.
- `review`: explicit review identifier beginning `reviewed:`; `pupilless`: optional boolean.
- `patches`: list of reviewed `{"rect":[x,y,w,h],"digest":"<decoded patch-atlas RGBA SHA-256>"}`.
- `frames`: list of 2–12 `{"cell":0,"ticks":80,"pose":"neutral","digest":"<composed 256×256 RGBA SHA-256>"}`
  entries. Cells are from the source atlas in row-major order. Ticks are units of 1/20 s.
  First frame is neutral and all neutral poses must equal the unanimated 4× atlas.

The selected image must preserve alpha inside the labeled rectangles and all RGBA
outside. This is intentionally stricter than the website preview. Eyes which
only animate by changing alpha require a separate review path, not a bypass.
#2861 accepts only the exact reviewed wide markings with explicitly reviewed lid
frames (neutral, half, closed); it never adds a pupil or guesses gaze pixels.
Do not promote a supplied frame digest without actually inspecting its eye pixels.
Hash duplicate originals are rejected even across different model IDs.

Outputs Godone base, sequence textures, and duration metadata, alongside a
`godone-qualified-npc-skins.staging.tsv` manifest. No runtime-enabling manifest is
generated. In-game NPC proof is a separate step. Do not commit imported PNGs
or generated stage folders from restricted material.


To prove staged profiles on actual road NPCs, put a maximum of eight staged rows
into the exact same-save staging path, install their local resource assets, and
run the intended client with `-Dgodone.qa.stagedNpcSkins=true`. Qualified
manifest (if present) takes precedence. Staged assignments are session-only and
do not write the reservation journal. With the default switch off, staged rows
are never assigned. The preview cannot load instead of malformed production
qualification, to avoid hiding configuration errors.
