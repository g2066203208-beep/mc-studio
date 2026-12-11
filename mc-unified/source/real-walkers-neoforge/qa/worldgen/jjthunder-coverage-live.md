# JJThunder live coverage and reload: round 3 and round 4
Minecraft 1.21.1 / NeoForge 21.1.268, JJThunder 0.4.0, seed 162601, separate QA save. Tests ran the published coverage source revision `e59f38f94d244e998cbb6f27c4a18fa44f689a23`. The later route-aware first-capital change was checked offline separately, not part of these recordings.
 
| Check | Fresh | Accumulated region | Candidate / road |
|---|---:|---:|---|
| First survey | 289 | 289 | 0 / 0 |
| Move 128 blocks and survey | 226 | 348 | 0 / 0 |
| Move another 128 blocks and survey | 206 | 434 | 1 / 0 |
| Save, return to title, reopen same world, survey from candidate | 291 | 519 | same candidate / 0 |

SavedData contained 434 distinct cells after the first save. All elevations sampled before the reload were Y1173–1446. Thirty-nine centers had dry traversable ground and at least 80% buildability. Candidate center X168/Z376, elevation Y1330: snow-covered alpine terrain, suitable for considering a mountain settlement rather than a demonstrated lowland capital. No roads were placed and no NPCs were spawned.

The Iris module was present, shader pack disabled, render distance 6. The generator logged far-chunk write warnings for large dripstone during exploration, and the integrated server reported lag spikes. These observations do not establish performance or compatibility with a full shader stack. User production save remained unchanged; videos were delivered separately.
