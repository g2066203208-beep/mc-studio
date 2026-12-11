# JJThunder: full archive replay in the source client

Same JJ Nations QA seed 162601, Minecraft 1.21.1 and NeoForge 21.1.268. Earlier settlements and the test courier were not replaced. Shaders off.

- Before scouting, `/nationplan archive` immediately processed all 1,089 observations from the existing save, with zero fresh samples. It returned candidate X168/Z376, which has surveyed elevation Y1330.
- The new north transect at X=-135.5 moved from Z456.5 to Z244.8, with three real flight legs and three local samples. Terrain under the stops rose to approximately Y1208, Y1274, then Y1366. No generalized lowland claim is justified.
- Replaying the archive again showed 1,190 observations and zero fresh samples. The result had one alternate mountain candidate at X=-56/Z152 (Y1429) and no regional corridor. The two points are about 317 blocks apart, below the 480-block capital minimum, so this is not a second approved city. No terrain or new settlement records were placed.
- Both archive responses arrived in the same game-log second as the command output. The game then saved all dimensions; the persisted coverage contains 1,190 distinct observations. The production save was untouched.
- Source f1748cdefcf24737fb35fc2cddd7b37a6d99368f; an offline regression covered separate distant windows, immutable async snapshots and NBT round-trip. Next sample a region outside the same mountain range, then only fill the missing corridor after identifying a viable base.
