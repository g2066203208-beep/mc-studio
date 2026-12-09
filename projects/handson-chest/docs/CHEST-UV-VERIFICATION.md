# Chest UV verification, 1.21.1

Visual review of actual run 48356611365: the single chest opens and its storage works, but the double chest still shows an incorrect dark central stripe across the inside floor and lid. The native record insertion/removal passes. This is not a visual acceptance.

Verified against the original 64x64 Minecraft chest entity atlas (normal.png). In source pixel coordinates:
- Lid inner panel: x14..27, y0..13 (dark recessed panel).
- Lid outer top: x28..41, y0..13 (bright exterior).
- Base outer bottom: x14..27, y19..32.
- Base top rim/opening: x28..41, y19..32; center is transparent and must not be used as a solid floor.
- Interior wood crop: x16..25, y2..11, excludes decorative borders and lock shading.
- Rim crop: x16..25, y0, opaque edge.
- Double halves have width 15 pixels, and separate native atlas sprites. The outside lid rectangle starts at x29 for each half.
- Resource-pack texture aliases reference original runtime assets; no copied Minecraft PNG in the mod.

Fix: use the border-free single chest wood inset for interior faces in both single and double chests. Use the correct exterior top rectangle on the lid. Keep the native half sprites for double exterior surfaces. Verify actual open, orbit, closure and observer view before visual acceptance. Outer face orientation and the closure transition still require runtime review.
