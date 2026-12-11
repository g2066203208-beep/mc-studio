# Live dual-world portal contract (NeoForge 1.21.1)

Vanilla's server already keeps a map of simultaneously ticking ServerLevels: see MinecraftServer.createLevels and tickChildren. A dimension is keyed to a LevelStem; its generator and DimensionType drive terrain and environment, not a second client startup. Heaven and Overworld keep independent saved state. Vanilla Minecraft and ClientPacketListener default to one active ClientLevel; handleRespawn initializes the new player and shared engine bindings. That is the path to replace for this portal, not for general teleports/death.

Upstream technical references: https://qouteall.fun/immptl/wiki/Implementation-Details and https://github.com/iPortalTeam/ImmersivePortalsMod/blob/1.21/src/main/java/qouteall/imm_ptl/core/ClientWorldLoader.java . Independently scoped live worlds/renderers and dimension-addressed packets are the key distinction; no assumption that its vehicle code supports Sable.

## Build order and gates

1. Portal session owns a bounded, reference-count-lifetime view interest at the real destination, independent from the player's current world. Load near simulated space for actual interaction; load far visual columns at a lower ticket level. Stream per-dimension changes into the matching fixed identity. R64 opt-in starts this on server-side ticket ownership: 10x10 near-first, eight ticket requests per tick, remove on close or last-view timeout. Check target forced-chunk count is zero in isolated QA. R62's block relay is a first narrow case, not an entity/light realtime implementation.
2. Keep native client LevelRenderer, light and per-dimension packet state independently alive and use the destination renderer for both aperture and main view. Use actual motion/lighting and depth with clipping; no crossfade to a screenshot. A live entity walking/vanishing while viewer remains in the source proves more than static geometry. Requires standard entity spawn/update/remove, light packets and Sable sublevel data scoped to source/target identity. Iris/Sodium compatibility must be proven independently.
3. Dedicated authoritative portal commit, not vanilla ClientPacketListener.handleRespawn. Preserve same player and hull, mapped pose/velocity/camera interpolation, render and collision ownership during straddle; never simulate a duplicate. Gate commit on native destination hull ready, not a timer.
4. Isolated real recording without forceload (Heaven y127 to Overworld y120), live block and moving entity through the aperture before crossing, no missing camera/hull frames, full deck contact, then backwards and straddle/rotation; finally run shader pack and comparable frame timing. Lighting values may legitimately differ. Stop treating a renderer ID or no loading screen alone as proof.

## R64 measured / R66 direct commit

R64 loaded 100 destination columns with `targetForcedChunks=0`, then released 100 owned tickets. The same vessel and player entered Overworld; native deck 24/24. Uncut third-person still shows the hull disappear then assemble from sections. That reproduces the rendering fault even after normal portal-controlled destination chunk readiness and fixed player spawn-camera pose.

The server checks plot registration, destination collision bounds, pose and velocity before moving the rider. Those do not certify the client hull. Installed Sable 2.0.6 separately sends `ClientboundStartTrackingSubLevelPacket` and `ClientboundFinalizeSubLevelPacket`. Fancy rendering has asynchronously compiled per-section data. On each run track distinct checkpoints: server physical transfer, destination client receives that UUID, its plot finalized, native section data ready, first real opaque draw. `isFinalized()` and native contact aren't a draw receipt.

R65 initially failed compile on protected map-state methods. R66 calls the same ClientLevel map get/merge methods through invokers. It can hand off the existing LocalPlayer only for its authoritative occupied token, verified target ClientLevel, and already prepared renderer. Report the emitted direct-commit or ordinary fallback path; direct-commit alone still cannot prewarm the destination hull. For the full fix, route native plot data to the intended *remote* level before crossing and make the same-UUID native rendered hull, not player coordinates or a delay, the condition for releasing the source draw. No duplicate physical authority.

## R66 measured / direct Sable references

R66 `6c201994bf3d20742309fd670fa44b841ac13b34` logged a *direct* occupied client commit with the same LocalPlayer id, and the same prepared native LevelRenderer. Uncut third-person shows ship missing and then assembling. Target native deck 23/24, independently a fail before claiming continuous flight. R67 `5993872af3f06703de5677f7df94339af8f05ab8` observes Fancy native solid command count for the matching server-confirmed ship UUID, including zero frames, not merely receipt or finalized plot status.

Two relevant public code references, not just vanilla Immersive Portals:
- [Immersive Portals Revamped](https://github.com/Alex-Guha/immersive-portals-revamped): [straddle orchestration](https://github.com/Alex-Guha/immersive-portals-revamped/blob/b1a39b531006c11346778aca52ab12560d77e2ec/src/main/java/qouteall/imm_ptl/core/compat/sable_straddle/IPStraddle.java) and [scoped original/followed render pose](https://github.com/Alex-Guha/immersive-portals-revamped/blob/b1a39b531006c11346778aca52ab12560d77e2ec/src/main/java/qouteall/imm_ptl/core/compat/mixin_sable/MixinSableClientSubLevel_StraddlePose.java). Its documented continuous split collision depends on modified native Sable physics; fallback one-step is not equivalent. Source-available project includes PolyForm Shield restrictions; inspect licensing before any reuse and do not copy restricted code. Independent design and the documented Apache references are distinct.
- [Immersive Portals CE client handoff](https://github.com/UpperMoon0/ImmersivePortals/blob/ad2e7ee5d73e4ff78bd0befade4f797265e65939/src/main/java/qouteall/imm_ptl/core/compat/sable/SableServerFirstClientHandoff.java): one authenticated handoff ID; rider foot location mapped in the support pose and rebased at the next native travel step so moving body displacement is applied once. Its verified stack is not an automatic compatibility claim for Sable 2.0.6 or this modpack.

Installed stack logs OpenGL 4.5 through Mesa llvmpipe. Do not migrate to Vulkan to solve ownership/packet/mesh timing, and do not use software-renderer timing as a hardware frame-rate prediction. For physical architecture independently verify shared motion across the two sides, while routing native Sable packets to the explicit remote ClientLevel and keeping render pose selection and draw authority separate.


## 1.21.1 portal interfaces: source comparison and failure isolation

The current implementation must not treat a ticket, chunk count, list of visible sections, or completed frame callback as proof of a visible destination. The interface boundaries are:
1. **Server authority to client dimension:** route chunks/light/updates under an explicit destination dimension and gate session. The actual player retains the source gameplay level while looking. CE: [chunk interest and tickets](https://github.com/UpperMoon0/ImmersivePortals/blob/ad2e7ee5d73e4ff78bd0befade4f797265e65939/src/main/java/qouteall/imm_ptl/core/chunk_loading/ImmPtlChunkTracking.java#L167-L208), [dimension-directed packet envelope](https://github.com/UpperMoon0/ImmersivePortals/blob/ad2e7ee5d73e4ff78bd0befade4f797265e65939/src/main/java/qouteall/imm_ptl/core/network/PacketRedirection.java#L107-L178).
2. **Client dimension to window frame:** maintain destination ClientLevel, renderer, camera, buffers and native Sodium viewport state separately. Render destination through the actual GameRenderer/Iris phases, then composite only the source-visible aperture pixels, respecting foreground occlusion. CE: [render-world swap and restore](https://github.com/UpperMoon0/ImmersivePortals/blob/ad2e7ee5d73e4ff78bd0befade4f797265e65939/src/main/java/qouteall/imm_ptl/core/render/MyGameRenderer.java#L96-L250), [Iris composition](https://github.com/UpperMoon0/ImmersivePortals/blob/ad2e7ee5d73e4ff78bd0befade4f797265e65939/src/main/java/qouteall/imm_ptl/core/compat/iris_compatibility/IrisCompatibilityPortalRenderer.java#L164-L201).
3. **Window frame to authorized crossing:** only activate the same destination runtime after server authorization and verified readiness. Restore the origin state if a transfer is not ready; do not silently accept vanilla reloading as seamless. CE: [player and renderer transition](https://github.com/UpperMoon0/ImmersivePortals/blob/ad2e7ee5d73e4ff78bd0befade4f797265e65939/src/main/java/qouteall/imm_ptl/core/teleportation/ClientTeleportationManager.java#L493-L536). The moving hull, its occupants and authoritative physical identity are a separate acceptance condition.

R83 received 100 destination chunks and marked 64 Sodium columns ready. R84 reported 45 visible sections; neither proved the destination on screen. R85 compared actual target G-buffer main/alternate and composed output; the first eligible captured frame had no recognizable terrain even before the mask. R86 changes the directly invoked world-renderer experiment to the complete native GameRenderer with a scoped, transformed camera and light texture, restoring the source fields on exit. R86 is a candidate, not a passed test. The cloud test reuses one scene; it does not install a new jar, turn off the shader, move the authoritative player during the preview, or substitute old footage.

### Paired seam: continuously updated far side (opt-in)

The web reference owns two ready scenes and changes player ownership, rather
than treating crossing as a load request. NeoForge keeps independent authoritative
dimensions and ordinary saves. This opt-in step reuses the aperture's real
destination chunks and sends authoritative destination block changes while the
player remains in the source world. Both destination renderers invalidate the
changed section; correct near-plane block/material samples then use the same
updated state as the far terrain. A bounded, coalescing queue is flushed before
a move is accepted, and overflow starts a fresh scene instead of using stale data.
There is still a bounded preview volume; this is not a claim of live entity,
block-entity or fluid simulation across the seam.

For the single existing test world, use `QA_SPLIT_NETHER_OPEN_CAVE=1
QA_SPLIT_LIVE_BLOCKS=1` with the existing source launch, and separately
`QA_SPLIT_WARM_IRIS=1` to retain the proven target shader pipeline. In one
continuous recording, hold the player in the Overworld, observe the Nether
through the open west face, then change an existing unobstructed, non-collision
marker beyond the exit and remove it again. Read the material both ways in the
video and match each real block change to `PORTAL_LIVE_BLOCK` while the player
is still in the source world. Then fly through and return without recording
cuts. A cached/retransmitted picture, changed time of day alone, or a successful
server move without the first drawn frame is not sufficient. The production
milestone still requires retaining both render scenes over immediate reversal
and checking avatar, frame time, interactions and leaked fluid separately.

### Paired Iris scene: source geometry occlusion experiment

The full X542 Overworld→Nether→Overworld QA recording from source `f37d979`
showed real parallax while strafing before entry: Nether pillars moved relative
to the aperture. The aperture also covered part of the foreground avatar.
The same skin and player identity in logs does not imply player visibility.
The first render callback took 9.85 s entering and 13.84 s returning with
software OpenGL. Both directions reused the warm target Iris pipeline, but
Iris destroyed the pipeline for the world the player left.

`QA_SPLIT_SOURCE_DEPTH=1` experiments with marking the visible aperture on
the source framebuffer before Iris fullscreen composite or nested rendering.
Only the reserved aperture stencil bit is written, not source color or depth.
When there is exactly one visible paired face the nested pass uses that same
mask rather than recalculating it after drawing the target world. This is
not an implementation of split entities at the seam and is intentionally
opt-in. Keep the avatar in front of the aperture during the strafe test;
check texture and the entire foreground silhouette in the final frame, with
the same Iris pack. The log only proves that the earlier mask was selected.

### Walking test (not the flight demo)

Set `QA_SPLIT_WALK=1` in the existing QA save with the paired-axis source
launch. The command preflights a two-block-wide route in both dimensions and
only fills missing support blocks on the QA path. It rejects an obstructed
route without excavating either world. Creative flight stays off. After the
one initial fixture-placement command, use only normal movement to make the
two crossings. Confirm `X0_FACE_CROSS ... flying=false` in both directions.
Measure the first complete frame and immediately try to walk back, without
waiting first for the reverse-side ready event. If readiness blocks that
attempt or the screen freezes or the avatar vanishes, record the failure
even if a later retry completes the trip.

With `QA_SPLIT_RETAIN_IRIS=1`, only an authorized paired source commit can park
the outgoing Iris program set for the reverse view. The original manager
still performs its ordinary reset; the parked object is removed from its
destruction table and has one owner. A reverse view claims the exact same
pipeline only for the same dimension and pack, invalidating temporal
attachments before rebinding. Clear the parked slot on logout. Do not infer
that this retains chunk geometry or removes playback stalls. Check both
`PORTAL_IRIS_PARK saved` and `reused` with matching IDs and record actual
walk-in plus immediate U-turn before deciding whether to keep the option.
