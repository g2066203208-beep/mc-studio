# High-altitude return: 6×6 viewport experiment
Opt-in only: realwalkers.heaven.prewarmReturn=true, realwalkers.heaven.wideReturn=true,
realwalkers.heaven.viewportReturn=true and nativecloud.detachedAdoptTest=true.
Default and experimental 4×4 behavior stay unchanged. The 6×6 marker is decoded
only between Heaven and Overworld and retains the actual destination height.
Do not enable this mode with mismatched server/client builds.

Same NeoForge 1.21.1 test instance, same fixture coordinates (31.5, -24.5),
shaders off, llvmpipe. Initial 6×6 (two surfaces) staged 36 real chunks, but
refresh displaced the scene immediately before crossing and no staged frame was
submitted. Revised 6×6 compiles only the top occupied section per column and
extends the nominal refresh interval; it retained the staged window and reused
54 prepared layers on the first eligible Overworld render. Return passed.
CPU callback metrics for the 4×4 baseline were 203 ms adoption and 203 ms maximum;
revised 6×6 single run was 134 ms adoption and 209 ms maximum. These are single
runs, not GPU presentation measurements; the fall speeds also differed.
The 6×6 frame montage still has sky changes, distant pop-in and transient holes.
This is an experimental checkpoint, **not visually seamless**. A broader coarse
horizon should not rely on simply making the full-resolution square larger.
