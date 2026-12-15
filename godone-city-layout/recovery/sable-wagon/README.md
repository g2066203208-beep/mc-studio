# Godone experimental Sable cargo cart (NeoForge 1.21.1)

This is opt-in development source, not an automatically installed modification. It uses Sable 2.0.6 for assembly, rigid-body simulation, and X-axis rotary constraints. Create supplies the actual large cogwheel blocks. Create Aeronautics is neither called nor required by this prototype. The sources do not ship any dependency JAR, resource from another author, save, or recording.

## Scope
- Baseline: 32 connected spruce chassis blocks, four independently assembled Create large cogwheels, two barrel block entities, and persistent cargo/drawbar metadata. A verified temporary trial variant has 28 chassis blocks (axle seats raised) plus one separate narrow Sable collider in each wheel sublevel.
- The experimental tread path requires both `-Dgodone.sableWagonPrototype=true` and `-Dgodone.sableWagonTreadTrial=true`. It is not a replacement for the baseline prototype. It removes only trial sublevels marked by this process at the end of the proof. Do not remove the baseline or assume active constraints restore from saved metadata.
- The same 1.21.1 NeoForge development project supplies the `aeroprobe` mod bus and `FlatTerritoryState`. The optional Gradle init script expects the current game's installed Sable and the already-installed Sable companion provided as a compile-only path. The commands are enabled only in an integrated one-player creative superflat Overworld, in already loaded empty ground outside protected claims and structures. No neighboring blocks are cleared.

## Verified and not verified
- Layout assertions: 32 face-connected blocks, two barrels and four mirror-paired X-axis wheel sites. The 22-segment tread geometry independently passed a 7,200-angle check, with radial support between 0.89230038 and 0.90000000 blocks.
- Baseline in-game: 32 blocks and both barrels read back inside the sublevel; four wheel constraint handles valid after settling; natural descent of approximately 2.0025 blocks. Grounded rotation was below threshold.
- Tread test in-game: four independent Sable wheels, each with the exact real Create cogwheel block and its own Godone collider, rotated **1.24099 radians (about 71.1°) per wheel while airborne**. The slow grounded draw test did **not** pass: approximately 0.000092 blocks of forward movement and no sustained per-wheel rotation. Native joint and visual proof transfer must not be presented as proof of driving.
- No proof of grounded rolling, steering, horse traction, cargo towing, or the restoration of live rotary constraints after restarting. The temporary tread test assembled and then removed its own five sublevels and the same world saved normally. Work remaining: isolate ground contacts, record per-axle bearing load and wheel motion, and pass motion test.

The two standalone Java assertion classes in `src/test/java/dev/realwalkers/wagon` can be compiled with JDK 21 using only the corresponding plain geometry classes.

## Tiled tread: verified ground roll

Opt-in only; add `-Dgodone.sableWagonTiledTreadTrial=true` and
`-Dgodone.sableWagonTorqueTrial=true` with both preceding prototype/tread flags.
The logged ground proof uses four Sable bodies carrying real Create wheels. Each
narrow rolling surface occupies nine genuine local cells on the rigid wheel
(not nine separate bodies). Collision coordinates in each cell are bounded by
[0,1]. The older single-block article did contact the ground but effectively
supported an approximately 0.50-block axle height and did not roll.

One actual isolated, unloaded-carriage, flat-grass bench proof passed: 2.08348
blocks of forward travel; all four wheels rotated in the matching direction
by 2.31787–2.32646 radians, with native terrain contacts. Axle height was
0.897–0.900 blocks above grass, wheel/forward path difference about 0.305%,
and lateral displacement about 0.000145 blocks over this short test. The actuator
applies per-wheel angular impulse with chassis reaction, not posing, teleporting
or forward impulse. The same temporary bodies were deleted after the test;
the original camera mode and location were restored.

This proves a low-speed **straight rolling** bench run only: no towing with a
horse or human, steering, passengers, sloped routes, cargo-load performance,
or live hinge persistence after exit has been verified. It does not turn on
traffic or add anything to a default launch.
