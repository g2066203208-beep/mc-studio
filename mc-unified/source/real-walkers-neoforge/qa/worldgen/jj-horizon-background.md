# JJ long-range silhouette, fixed-camera QA
 
**Retired.** Do not enable or restore this renderer. It was not Voxy output, and the user rejected it. Current QA uses the unmodified Voxy renderer only.

The cold plains test showed the normal Voxy SeedGen fill improving visible terrain,
but not filling its configured 256-chunk target. The compatibility warning is for
the optional experimental ring hook. Turning it off is not a rendering fix.
Neither a draw-list count nor a projection limit proves an achieved view distance.

Design references:
- [Geometry Clipmaps](https://hhoppe.com/proj/geomclipmap/): geometrically aligned
  levels and smooth detail transitions. Our QA grid is world-aligned but is not
  a full moving clipmap, and does not implement geometry morphing.
- [Cesium replacement refinement](https://cesium.com/learn/cesiumjs/ref-doc/Cesium3DTileset.html):
  do not expose holes by discarding a lower level before replacement is ready.
  The QA VBO is published only after one entire coarse snapshot uploads, then it
  stays resident. This is not a change to Voxy's own tree or draw lifecycle.
- [The pinned Voxy shader](https://github.com/xiaoancute/voxy-neoforge/blob/v0.6.0/src/main/resources/assets/voxy/shaders/lod/hierarchical/traversal_dev.comp):
  the installed traversal separates child dispatch, missing geometry requests,
  occlusion and render-queue limits. Those facts do not identify the actual
  cause of all earlier draw-list changes. The fork declares no redistribution;
  no Voxy code, shader, JAR or cache is modified or republished here.

QA-only feature flag: add `-Drealwalkers.qaJjHorizon=true` to the client. It
additionally checks the single-player **Voxy Seed Preview QA** save, known seed
162601 and JJ vertical profile (-64, height 2096). The source draws an approximate
terrain background from that save's density/biome definitions, never loads or
generates a chunk, never writes to Voxy storage or to the world. One worker takes
4,225 world-aligned samples 128 blocks apart; the background's sample footprint
is ±4,096 blocks in **each axis** (8,192 × 8,192 blocks). This is not a full 256-chunk
disk of native geometry or evidence that every point is visible.

The test has a reserved square center (±384 blocks) and ordinary native/Voxy
depth remains separate. Drawing behind native terrain is useful for validating
silhouette coverage, but this coarse mesh approximates soil and water, does
not preserve caves, trees, buildings, or edits, and can leave a near/mid-range
gap where the two paths do not meet. This first test is deliberately locked to the fixed
view fixture. F8 toggles only the QA background so that Voxy configuration and
camera can be kept constant. Shader compatibility is not validated, and the
feature is off by default.

## Fixed high-plains live verification

NeoForge compileJava, standalone geometry regression, and a real runClient pass.
The regression checked 65×65 samples, 8,192-block axis width, 4,160 identical
positions shared by two origins, the excluded 36 cells, invalid samples, and
cancelled builds. On the cloud software-rendered instance, the worker completed
4,225 samples in 9,587 ms; the client uploaded 4,060 quads as 8,120 triangles
and drew at the existing plains camera without moving it. Same-session F8 views
compare the background on/off; Voxy itself keeps running/caching in both.
The coarse coastline and distant hills are visible beyond the detailed region.
Color/detail mismatches remain at the junction. Do not ship or label this as
native 256-chunk Voxy coverage; align the detail transition and retest first.

## Moving the camera anchor without discarding the previous snapshot

The second QA round removes the former fixed-camera cutoff. Requests remain
single-worker and bounded; a new origin is considered after 256 blocks, while
the old VBO remains drawable. Matching world coordinates reuse old samples
only for the same live world. A fully uploaded replacement is published before
the old VBO is released. The old silhouette is suppressed for a relocation
more than 2,048 blocks away; this is not a teleport-coverage claim.

In the same game fixture, controlled spectator reposition by 272 blocks to
(-8207.5,414,-2431.5) moved the aligned anchor 384 blocks. The renderer logged
drawing the old anchor after the move while the new snapshot was pending.
It reused 4,030 of 4,225 samples, sampled 195 new coordinates in 1,029 ms,
then published and drew the new mesh. This is a single QA reposition, not
sustained flying, a frame-time gain, or a proof of invisible seams.
