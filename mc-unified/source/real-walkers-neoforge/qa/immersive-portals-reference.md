# Dual-world baseline (NeoForge 1.21.1)

The benchmark is a real connection: an already-open door shows live terrain
from the other dimension while the player is still here. Forward and backward
movement crosses the visible plane without a loading screen or a recreated
player. A test of the built-in command teleport is not a crossing test.

## Reference versions

- [Immersive Portals CE 6.1.3.1](https://github.com/UpperMoon0/ImmersivePortals/releases/tag/v6.1.3.1), unchanged official reference dependency (SHA-256 `da2fa1d90eae031e34690a64c9cd75ed3b74d47325825f8f38c0419e1220bca2`)
- Minecraft 1.21.1, NeoForge 21.1.268, Java 21
- Iris 1.8.14-beta.1, Sodium 0.8.13, Complementary Reimagined r5.10
- Local isolated world only. No RealWalkers handoff modules, no Sable/Aeronautics on this baseline; those remain integration tests. Do not run two crossing implementations on the same aperture.

## Fixture and evidence

Use a new QA save, two supported walks at Y=135, a CE portal in each dimension,
and visibly distinct materials on each side. Keep the fixture commands out of
the measured traversal. Start on foot and capture the opening from the near side,
then cross and return with ordinary movement. Capture log dimension transitions
and video together. This cloud run uses Mesa llvmpipe; do not treat it as a hard
frame-rate certification. The CE base run observed both directions, including a
subsequent repeat in the same session. This does not establish a completed
Heaven connection or an occupied aircraft crossing.

## Integration contract

- Bind the existing authorized glass-break flow to the connection; opening
  changes which world is visible through the selected face, not the player's
  dimension. Don't replace the permissions or mutate all six faces at once.
- Keep both real worlds and their renderers addressable while the connection is
  open. The render pass references the destination's own terrain, lightmap and
  particles; crossing swaps the active references and retains the original
  player, input and motion, not a freshly spawned player.
- Prefer the upstream API boundary over a second independent render/respawn
  implementation. Use one owner for the paired gate and its lifecycle. Validate
  target space and explicit readiness before advertising an open passage; don't
  silently display a fake view or fall back to an ordinary dimension reload.
- Test player avatar and sustained bidirectional movement, then the real Heaven
  gate with Complementary, then occupied Sable aircraft including the seam case.
- See CE's [dual world registry](https://github.com/UpperMoon0/ImmersivePortals/blob/v6.1.3.1/src/main/java/qouteall/imm_ptl/core/ClientWorldLoader.java#L50-L59),
  [render context](https://github.com/UpperMoon0/ImmersivePortals/blob/v6.1.3.1/src/main/java/qouteall/imm_ptl/core/render/MyGameRenderer.java#L154-L178),
  and [existing-player handoff](https://github.com/UpperMoon0/ImmersivePortals/blob/v6.1.3.1/src/main/java/qouteall/imm_ptl/core/teleportation/ClientTeleportationManager.java#L474-L512).


## Third-person and return (after warm-up)

With the same versions above, once the portal view was already rendering, F5
showed the test avatar in the Overworld, the dark Nether, and back in the
Overworld during an ordinary keyboard traversal. The same hair/clothing are
clearly visible in light on both Overworld sides of the test. The Nether lighting
is too dark for an exact color comparison. This does not test a logged-in
player's custom skin or the full RealWalkers modpack.

The reference log reports both dimension handoffs but no new world creation,
renderer reload or Iris pipeline creation/destruction at those two handoffs.
The return still visibly jumps; this does not identify the cause or prove that
chunk/lighting updates do no work. Keep cold-start, door-opening and crossing
measurements separate. Capture the next controlled comparison with and without
temporal accumulation, and do not mark visual continuity passed merely from logs.

## Cold Iris pipeline: do not prewarm by forcing a second full view

The existing cold Heaven log separates four events: the CE radius-2 loader was
added at 17:37:48, the target client world existed by about 17:38:00, Iris first
created the Heaven pipeline at 17:39:48, and CE replayed the deferred renderer
reload at 17:39:59. This is past evidence from the same test, not a new run.
The installed `6.1.3.1` jar exposes the official
[`GuiPortalRendering.submitNextFrameRendering`](https://github.com/UpperMoon0/ImmersivePortals/blob/v6.1.3.1/src/main/java/qouteall/imm_ptl/core/render/GuiPortalRendering.java),
but it resizes the target to the main viewport and draws a second world
on the render thread. It does not provide a small off-thread Iris compiler.
CE's [deferred reload implementation](https://github.com/UpperMoon0/ImmersivePortals/blob/v6.1.3.1/src/main/java/qouteall/imm_ptl/core/compat/iris_compatibility/IrisDeferredRendererReloads.java)
replays on a safe frame for the owning world and invalidates stale provider
settings. Don't bypass it with direct `allChanged`, a fake portal view,
or an unconditional pre-render every tick.

To choose a fix, compare the first real Heaven opening with a separate first
Nether opening under the same CE/Iris/Complementary build and render distance.
Record initial login, pipeline creation, first real target image, deferred
reload and first crossing as separate measurements. Moving the identical stall
earlier is not an overall speedup. The CE live reference list includes Sable
2.0.6 but no Create Aeronautics mod; the formal run directory has both. Existing
CE visual tests therefore cannot certify the real Aeronautics pack or
an occupied aircraft. Upstream's
[stated Sable coverage](https://github.com/UpperMoon0/ImmersivePortals/blob/v6.1.3.1/README.md)
is a starting point, not a substitute for our pack's test. No binaries or defaults were changed.


## 2026-12-12: first target shader render, Nether vs Heaven

A diagnostic, not a crossing or a speedup. Two sequential fresh JVMs replayed the same
one-way 1×1 CE aperture geometry and source view (Overworld x=0.5, y=317,
z=0.5, looking up), in the same CE test save. The temporary portal was created
with CE's entity type and removed before saving. Destination was the Nether
at Y=90 or Heaven at the cloud floor. This does not exercise actual pane breaking,
its expiry, or traversal. Only the target pipeline was cold in each process;
the starting dimension differed (first process began in Heaven; second began in
Overworld), and the OS/driver disk caches were not reset. One run per side.

Same CE 6.1.3.1 / Iris / Sodium / Complementary Reimagined r5.10, render
distance 4, simulation distance 5, 1280×720, llvmpipe:

| Measure | Nether | Heaven |
| --- | ---: | ---: |
| First target pipeline creation to logged deferred reload replay, wall clock (rounded) | ~9 s | ~12 s |
| Longest frame-start interval in first portal window | 9,581 ms | 11,694 ms |
| P95 bucket in the third logged post-open window | ≤311 ms | ≤313 ms |
| Worst interval in that third window | 319 ms | 334 ms |

Both final captures contained visibly distinct destination geometry, not just a
reload log. Both have a seconds-long first-target stall even with identical
aperture geometry and without the Heaven pane lifecycle. Creation and replay
bracket the stall; these logs do not isolate shader compiler, GPU upload, and
renderer rebuild costs or demonstrate a repeatable Heaven-versus-Nether
difference. Snapshot source baseline and pipeline markers separately from
login; a boot-time stall must not be counted as a door stall. Next controlled
measurement: reverse ordering, always spawn in the Overworld, collect render
thread stack samples around first target render, deferred replay and warm view;
then test a real glass opening. Do not lengthen expiry, switch off shaders or
change view distance to report a speedup.

Both QA processes saved all dimensions, quit normally and released the shared
lock. Formal save checksum unchanged; no runtime code, mod binary, config or
production package changed. Create Aeronautics and Voxy were not in this
test case. Frame-start intervals on software rendering are not GPU
presentation measurements or a hardware FPS claim.


## Real cloud-pane cold open: shader build and first draw are separate costs

17:00 China time round, fresh Minecraft JVM starting in Overworld, same CE
6.1.3.1 / Iris / Sodium / Complementary r5.10 and llvmpipe. With the QA player
set up under the glass, actual break input opened the cloud gate at 01:56:52
(test clock UTC−07). First target Iris pipeline began 01:56:53, CE deferred
target renderer reload at 01:56:59, real gate expired and both panes restored
01:57:03, replay logged 01:57:04. The largest client interval was 11,949.931 ms
in that window, distinct from login's 13,021.912 ms. Real flight input did not
complete crossing. No longer gate lifetime, shader downgrade or extra prewarm
was used.

Use 20 ms JFR execution and native samples, filter the identified render
thread, and align with second-resolution game timestamps. From pipeline start
to defer, 48 of 49 observed stacks were in Iris preparation, with 36 leaf
samples at GL program linking and six at shader compilation. From defer
until replay, 33 of 43 observed samples were in the native draw call
under CE Iris portal rendering; seven leaves were shader compile/link.
This distinguishes initial program construction from the first portal draw
and gives higher priority to those stages than to the late deferred reload.
JFR samples indicate stack hotspots, not exact millisecond allocations, and
do not prove a hardware GPU stall. The preceding 10-second steady source
window had P95 bucket 161 ms and worst 222.727 ms on software graphics.

Next: measure both the first visible frame and the whole player journey in
a same-settings baseline/candidate A/B. Investigate bounded preparation or
legitimate pipeline/driver caching first; avoid reloading renderers by hand,
forcing a second render on every tick, or shifting the whole freeze earlier
and calling it faster. Preserve real destination imagery and pane timing.
This was a single real gate, not a passenger/ship or full pack test. Normal
QA save/exit and shared lock release confirmed; production save unchanged.


## Writable Mesa shader cache: two first-open crossings, still not smooth

Two sequential fresh JVMs started in Overworld from the same QA save, using
the actual survival glass break and flight sequence. Comparison settings
unchanged: CE 6.1.3.1, Complementary Reimagined r5.10,
llvmpipe, 1280×720, render 4, sim 5; no modified pane timeout,
portal prewarm or third-party binary. Between runs, on the closed QA save only,
repositioned the test avatar from Heaven back to Overworld before login; neither
crossing counted for acceptance was a setup move. Both used a separate writable
[Mesa shader cache directory](https://docs.mesa3d.org/envvars.html#envvar-MESA_SHADER_CACHE_DIR)
with cache explicitly on; run A began empty, B reused A's files.

| Measure | A: new cache | B: disk replay |
| --- | ---: | ---: |
| Process-wide Mesa cache hits / misses | 283 / 286 | 561 / 8 |
| Longest frame-start interval in the gate/open-or-crossing windows | 2475 ms | 2524 ms |
| Portal open to client reports actual Overworld → Heaven (time rounded) | 6 s | 6 s |
| Portal open to CE logged deferred replay (time rounded) | 3 s | 3 s |

A ran CE pipeline creation after gate opening, not at login. B did too.
Both actual first openings permitted one-way solo flight before natural
timeout, with distinct Heaven scene in the continuous screen capture; both
still hiccup. The earlier unmodified cold benchmark's 11,950 ms drop was not
replicated with this setup, but A/B here tests **reusing vs starting with an
empty writable cache**, not disabling vs enabling cache. A's disk cache
already accumulated hits within the process; B's far better process-wide hit
rate did not produce a faster gate interval. This is one trial per condition,
not proof of causation or a default recommendation. Next: cache-disabled
control against this writable setup, plus repeated first-view/crossing
measurements to determine remaining first render or context switch cost.
Both QA processes saved and closed; formal save unchanged. Aircraft, return,
permission variants and hardware GPU are not certified.


### Cache-disabled control and re-enable

A follow-up held the same source dimension, opening, input, Complementary preset,
view and hardware constant, then set the documented `MESA_SHADER_CACHE_DISABLE=true`
in the test launcher. The isolated directory stayed empty. The genuine gate was
opened at 02:56:44 local test time, pipeline at 02:56:45, defer at 02:56:51;
the longest opening interval was **11,350 ms**. Replay arrived about 12 seconds
after opening, after the gate expired and restored both glass blocks. No
Overworld → Heaven transfer occurred. Next, the same QA save (still Overworld)
and unchanged flight sequence re-enabled the known cache. It recorded
565 hits / 7 misses, **2,503 ms** worst and genuine Overworld → Heaven transfer
6 seconds after opening. These runs support a real contribution from writable
Mesa shader caching on this specific llvmpipe worker. They do not eliminate the
remaining ~2.5 second spike, prove smooth return, or predict Windows/hardware
results. Keep this as a test-launch optimization, resample at same settings
before changing defaults. Normal test save/exit and formal save checksum verified.
The portal lighting request is tracked separately in [heaven-aperture-light.md](heaven-aperture-light.md);
shader cache changes do not cast light through a portal.
