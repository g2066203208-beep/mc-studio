# Voxy on the JJThunder NeoForge QA client

Goal: keep the existing 1.21.1 / NeoForge 21.1.268 stack and measure real Voxy far geometry without raising the base six-chunk vanilla render distance. Distant Horizons is not a substitute for this test. Test only the existing JJ Nations QA save, not the formal instance.

- The original 07:29 footage used llvmpipe (software graphics), no shader pack, six chunks of vanilla view distance, and a 15 fps screen capture. Capture cadence is not game FPS. Neither GPU performance nor shader compatibility follows from these clips.
- [Voxy backport 0.2.7-alpha-1.002](https://github.com/steimerbyte/voxy-neoforge-backport-1.21.1/releases/tag/v0.2.7-alpha-1.002), all variant, SHA-256 `72f7434d0b1a54bfdb5def3adf83279c6dbe46f801fdb542e9cdc861a0e7835c`: native Mesa 25.0.7 llvmpipe GL 4.5 / GLSL 4.50 rejected GLSL 4.60 in the first Voxy vertex shader, before entering the save. The mod was staged and removed only in QA.
- Process-local `MESA_GL_VERSION_OVERRIDE=4.6` and `MESA_GLSL_VERSION_OVERRIDE=460` gave that test a 4.6 context and allowed joining the same JJ world. The CPU renderer had 64-bit shader integers and compute, but no subgroup operations. It is still software rendering; no GPU was added and no system-wide graphics setting was changed. The first Voxy JAR contained mixin JSON files but did not declare them in NeoForge TOML or the manifest; the run showed no Voxy far-geometry evidence. Booting or joining a world is not validation that Voxy renders.
- Targeted follow-up: [Voxy NeoForge 0.6.0](https://github.com/xiaoancute/voxy-neoforge/releases/tag/v0.6.0), SHA-256 `ee147bd4214f076642e146f5c161eb6d708f7b3e5726fbf40fb71f742ef4bd43`, explicitly registers client, Iris, Sable and common hooks; [Forgified Fabric API 0.116.15+2.3.6](https://modrinth.com/mod/forgified-fabric-api/version/C4eskNuR) satisfies its dependency. The existing Sodium 0.8.13 and Iris 1.8.14-beta.1 are kept for this comparison. Voxy config in QA caps its background workers to two and leaves its section distance at 16. No Third-party JAR, raw log, or private world is stored in the repository.

## Real terrain render

The 0.6.0 build loaded the same QA save with its normal Voxy MDIC renderer.
Logged vanilla view distance was still six chunks. After warm-up, Voxy
listed 737 LOD sections and issued nonzero draw counts. The 37.125 s continuous
in-game capture and direct still confirm valley slopes and a cave entrance
in an area that was blue or incomplete in the previous launch-only test.
The config radius of 16 sections is a ceiling (nominally 512 vanilla chunks),
not proof that this much terrain has been ingested or is visible. No shader
pack was active. F3 showed 16 FPS in one later sample; this was not a
repeatable benchmark or a GPU claim.

One known local region file (8 MB, 232 reported decoder failures) was tested
through `/voxy import raw`. The importer said finished but failed to
decode with a null block-state codec; do not count this as imported.
Ordinary in-game chunk ingestion and cached LOD rendering continued.
Use bounded in-game traversal of already generated regions for cache
population until an unmodified, compatible importer works.

## Range diagnostic and next source hook

With fixed daylight and a stationary camera at X711.416/Y1880/Z1038.864
(yaw 141°, pitch 29°), cached terrain appeared above the near ridge after
visiting three preparation stations. Voxy's same-camera list grew from 40 to
267 sections with the normal six-chunk view unchanged. The image still had
gaps and exposed vertical cache edges; midpoint world generation produced
a 9.947-second server backlog warning. The 83.208-second unedited QA clip is
not a continuous panorama or a smoothness pass. Daylight and normal shutdown
were restored; no replacement of the production save.

`-PqaVoxyPrewarm` enables `/voxylodqa start <chunkX> <chunkZ> <radius>`
in the existing integrated JJ Nations QA Overworld with Voxy 0.6.0. It queues
one small tile without moving the player; radius 0..2 is 1..25 target chunks.
Only one expiring server ticket is active. The server polls full, lit
chunks without a synchronous load and submits them through Voxy's snapshot
method only if the client and server Voxy world identifiers match. It backs
off under load and releases the ticket on timeout, cancellation, dimension
change, or shutdown. This source builds; the full-horizon policy and shader
compatibility are not enabled or represented as complete.

### Result: previously ungenerated tile accepted

In the same JJ QA save, all nine region header entries in [43..45, 39..41]
were absent before the run and present after saving. With the player fixed
at X711.416/Y1900/Z1038.864 (chunk [44,64]), the center [44,40] was generated
first, 24 chunks away. The nine requested chunks were all accepted by Voxy
with zero failures; the first took about ten seconds. Same-camera section
count went from a stable 436 to 495, and the new small terrain is visible.
The too-near test [44,64] was refused. Daylight progression was restored and
the QA save shut down normally; production save hash was unchanged.
This is not continuous far coverage: the testing tile and older gaps are
visibly disconnected. The capture is an in-game 38.667-second private clip.

### Automatic viewing corridor candidate

Combining `-PqaVoxyPrewarm` and `-PqaVoxyAutoFront` lets the integrated
QA client schedule one three-chunk-wide corridor after 300 stable ticks,
from just outside vanilla view to 25 chunks in the cardinal look direction.
It progresses near to far and suppresses repeated scheduling on the same
anchor and heading. This still does not fill the entire landscape or switch
on the official instance. It uses no second save or alternate LOD renderer.

### Live automatic-corridor result

On the same QA save and pose (X711.416/Y1900/Z1038.864), the job chose north
autonomously after stabilization. No preparation command or teleport occurred
in this run. All 57 unique targets were accepted, exactly
X-chunks 43..45 and Z-chunks 57 down to 39, in near-to-far order, with zero
failures. The list of drawn sections settled at 610 (498/495 values from
the previous test are not this run's baseline); after world join this run
showed 473 before the automatic job. The full 81.708s capture shows a connected
narrow strip along the view axis and large blank side areas. Max extent is
25 chunks along this strip, not across the full view. Both existing generated
data and new chunks can be submitted; the previous 3×3 experiment separately
proved absent-on-disk generation.

The completed-state F3 snapshot at 1280×720 showed 7 FPS and a server tick
time of about 9.6 ms. This is a snapshot, not a benchmark distribution; it
does show the current cloud llvmpipe path is not smooth even after that
generation job ends. Before increasing width, compare coarser *far* geometry
and warming versus a clean same-camera cached frame, separate from worldgen
timing. No shader pack was active. The QA save logged all dimensions saved and
was closed normally; the production save was unchanged.

## Coarse LOD static test

Same pose X711.416/Y1900/Z1038.864, same save/cache, 1280×720, vanilla six
chunks, no shaderpack, no prewarm during sampling. Seven F3 snapshots,
two seconds apart after warm-up and before encoding: Subdivision size 64,
9/11/9/11/11/11/10 FPS; size 128, 11/13/11/13/14/13/12 FPS. Medians
11→13, at about 610 versus 243 list sections. Gross scene extent retained,
surface details simplified, and coverage gaps remained. Static software-only
test, not a hardware or minimum-FPS benchmark. Both saves closed normally.
Keep 128 in QA only.

## Automatic view sector

[Voxygen](https://modrinth.com/mod/voxy-worldgen) separates generation from
Voxy's LOD drawing. Its official [2.4.2 release](https://modrinth.com/mod/voxy-worldgen/version/PzNUZlWw)
lists Minecraft 1.21.1 NeoForge and was obtained with published digest
verification. It needs a separate compatibility run with our exact Voxy
0.6.0, not simultaneous worldgen with the source bridge. The Voxy
[0.6.0 port](https://github.com/xiaoancute/voxy-neoforge/releases/tag/v0.6.0)
remains our LOD renderer. Distant Horizons is not part of the chosen setup.

`-PqaVoxyPrewarm -PqaVoxyAutoFan` uses real JJ terrain automatically in the
existing integrated QA save. It grows a 55°-per-side sector to radius 25,
retains 16 heading choices, leaves the normal view square alone, and
delivers nearest-first independent 24-chunk batches. A single expiring
ticket, real light, matched world identity, tick/heap/ingest backpressure,
one retry and overlap suppression bound the work. The 16-direction unit
check gives 545 unique targets at yaw 179° with normal radius six. Live at
the same unmoving camera, first two batches submitted 48/545 with no
failures; 43.133s source footage shows the area widening. Not complete
coverage yet; do not count queued work as rendered.
