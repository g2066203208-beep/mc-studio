# JJ seed 162601: fixed-camera Voxy stability and plains fixture

Minecraft 1.21.1 NeoForge 21.1.268, JJThunder 0.4.0, Voxy NeoForge
0.6.0 (xiaoancute), SeedGen 0.3.1 (Modrinth d4Wve2GS), no selected
shaderpack, Mesa llvmpipe; all tests are on the existing isolated
preview save. No official JAR or production world changes.

- World border, read from the QA save, is **59,999,968 blocks across**,
  centered at X=Z=0. This is not the view size. The actual near render
  distance is 6 chunks. SeedGen's ordinary fill target is 256 chunks
  (4,096 blocks) from the camera, not a verified drawn radius.
- At the still snow camera (746.5,1818,1030.5), late Voxy draw-list
  counts varied from 713 to 1,045 even when its mesh queue was empty;
  top nodes were 985 in each of these samples. Draw-list counts are not
  unique visible chunks or a radius. Repeated geometry changes cannot
  be attributed solely to moving the camera or filling the queue.
- The exact Voxy binary adjusts its subdivision threshold at FPS below
  55 or above 65 (when its generation queue permits). With the QA FPS
  cap at 30 this cannot alternate both directions; it is **not proven**
  to cause the continuous observed shifts. Separately, at start the
  log records an incompatible SeedGen VoxyRingGuardMixin local-variable
  hook for this Voxy fork. The experimental outer path transferred zero
  of 1,860 roots even after 2,700 elapsed ticks. Keep Voxy and its normal
  256 fill; test with that experimental path disabled before choosing
  to replace integration code. No license-restricted JAR was modified.
- Avoid vanilla synchronous /locate biome on this tall JJ profile.
  A thread dump showed the single-player server in this command's
  3-D noise search and the server subsequently reported 221,160 ms
  behind. This is a command stall, not a Voxy FPS result. The dry
  plains probe instead reads only pinned JJ registries and sampled
  density, with no ServerLevel or world writes. Test fixture:
  X=-7,936 Z=-2,432, land Y about 189, all 25 surrounding samples
  over 512-by-512 blocks within 26 blocks of the center elevation.
  Facing west from Y414 the closest 1,024 sampled blocks stay below
  the horizon. This identifies a fixture, not a claim of verified
  unobstructed view or completed Voxy coverage.
