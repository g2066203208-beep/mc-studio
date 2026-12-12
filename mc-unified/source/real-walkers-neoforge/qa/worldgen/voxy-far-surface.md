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
