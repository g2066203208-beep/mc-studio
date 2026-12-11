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
