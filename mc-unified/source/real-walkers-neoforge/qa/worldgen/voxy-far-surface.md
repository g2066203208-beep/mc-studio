# Voxy distant surface prototype (Minecraft 1.21.1 NeoForge)
The unchanged stationary JJ/Voxygen baseline finished with 1,441 of 1,961 target columns at FULL,
520 short even after a stationary plateau and normal save. This is a chunk-status count, not a FPS or visibility metric.

The new source splits world-space coverage into 1/2/4/8 chunk-wide aligned tiles, excludes the
authoritative near square, and shares samples between tiles. The first version queries native
noise only through `JjNoiseSurface` (`OCEAN_FLOOR_WG` and `WORLD_SURFACE_WG`). It requests no chunks
and writes no real region or Voxy database entries. Equal-length world-space edge anchors keep
adjacent resolutions on the same surface profile; there is currently no visual near-ring handoff.
Width and radius are in chunks, not blocks. The tile sampler is not a Voxy renderer, and the
current source is not called by default.

A deterministic geometry test covering negative coordinates, exact near exclusion, cache reuse
and equal edge heights produced 1,385 tiles for 16,472 distant chunk columns (radius 64, near 6).
That is a coverage and sampling result, not a frame-rate measurement.

Voxy SeedGen 0.3.1 has a published NeoForge 1.21.1 artifact (Modrinth version d4Wve2GS)
and is an independent candidate to test separately with the exact JJ datapack and installed
Voxy fork. It is an unmodified third-party dependency, not part of this source, and must not
be used alongside Voxygen for a cold comparison. Visual acceptance: a different new world
with the same JJ seed, one initial move to the same test camera, then no movement; show
new-region far terrain while the exact far FULL count stays low. Prove water/mountain continuity
when moving toward it, and measure only with equivalent pose, software/hardware and settings.

## Native JJ sampling benchmark (seed 162601)
`qa/checks/JjFarNoiseTileCheck.java` loads the real JJ 0.4.0 registry files, including its
globally interpolated density and 2096-block noise profile, without a ServerLevel or chunk
storage. Three aligned 4×4 / 8×8 terrain tiles covered ocean and mountain. On this host,
227 identical native noise floor queries took 4,632.1 ms (median of 3 warm runs); using
`JjInterpolatedFarSurface` took 172.9 ms, 26.8 times faster, with 227/227 solid heights equal
in that sample. This is CPU sampling only, not world loading, mesh timing, disk throughput,
or FPS. Sampled initial density was wrong by as much as 466 blocks; sparse 32-block final
density probes missed up to 141 blocks. Use the top-level native density interpolation
on cell boundaries, not those two shortcuts. The test does not cover aquatic layers,
terrain decoration, structures, modifications made by players, or datapack variants.
The accelerator is not called by default and has no Voxy output integration yet.

## Fresh fixed-camera game comparison
An unmodified Voxy SeedGen 0.3.1 artifact (only in this test, no Voxygen) loaded the
pinned JJ 0.4.0 combination on NeoForge 21.1.268, with Voxy fork 0.6.0, Sodium 0.8.13,
1280×720 Mesa llvmpipe and Iris installed but shaders off. New save `Voxy Seed Preview QA`,
seed 162601, vanilla distance 6, SeedGen fill radius 25, `realChunks:false`, one worker.
The camera moved once to (746.5, 1818, 1030.5), yaw -132, pitch 20, then stayed fixed.

* All 1,961 Anvil entries in the radius-25 circle were absent before the move. About
  30 seconds after the move, the mod logged 44 new L0 preview tiles, and the renderer
  had 180 drawn-list sections; the real mountains become visible in the capture.
* The full save then verified 219 FULL columns of 1,961 (106 beyond the 6-chunk circle;
  the real-chunk footprint is not itself a circle). Only 14 columns were FULL in an
  earlier on-disk sample while the image was already visible; use the saved 219 for the
  reliable end count. No claim that all non-FULL locations were rendered, or that no
  temporary world-generation work was performed.
* Cloud software rendering stayed slow (F3 short window min 95 ms / mean 141 ms /
  max 414 ms), and distant visual gaps remain. No measured hardware FPS, shader
  acceptance or real near/far approach transition yet. Recorded 75 continuous seconds.
* SeedGen's current test used L0 output, not our own 4×4/8×8 tiles; the effects are
  explicitly separate. Next compare coarse rings on a larger range with the same
  environment, and validate approaching visible landmarks without shape popping
  before integrating our own geometry into Voxy.
* QA saved all dimensions and returned to title. The original AeronauticsDev level.dat
  SHA-256 stayed unchanged.

## Larger 256-chunk test at the same fixed camera
Reopened the same QA save at the previous spectator pose without any motion; it retained
its inner preview cache. On the same software GL setup and shader settings, configured
SeedGen fillRadius=256 (4,096 blocks), extendedDistance=true, coarseLevels=4, one worker,
realChunks=false; vanilla view=6 and simulation=5. The SeedGen render-thread log confirmed
the ordinary ring budget held at 256. Its experimental extension separately clamps the
coarse horizon to at least 2,048; that is a plan/config limit, not a measured range here.
The 90-second run filled visibly more of the snow ridges than the 25-chunk recording.
At the ~80 s screenshot the SeedGen HUD counted over 11,000 equivalent chunk positions
out of 212,672 in its padded tile plan. This is neither FULL Anvil count nor proof of
uniform or gap-free visible coverage. The extra coarse roots (first band begins at
about 202 chunks) still handed over zero during the 90-second clip.
Native renderer reported real drawn-list sections, but not the farthest visible block.

Read-only Anvil scan of the 205,861 columns in the radius-256 circle: 466 FULL before,
536 after normal save. Outside radius 25 the FULL count remained 247; expected parsed
coordinates, no unsupported/unreadable statuses. Official save was not opened.
Outcome: credible larger preview with low real-generation footprint, not 256-chunk
complete/fast render. The next improvement is a coarse-first preview for the far ring
and independent near-field detail work, so the horizon doesn't wait for intermediate
columns. Keep user-facing coverage by radius/LOD separate from workload totals.
