# JJThunder: first live walking-corridor checks

- Minecraft 1.21.1 / NeoForge 21.1.268, JJThunder 0.4.0, same test save and seed 162601. Iris installed; shaders off for the terrain check.
- Source under test: 2393d9cfed4b9e8320d8235dfee7021887059b04. Opt-in `/nationroadcheck local` derives endpoints from real block columns, not the camera's current altitude. It samples loaded chunks across ticks and solves against a frozen snapshot.
- An eastward 4-block check at X=-136, Z=456 found 4 steps, Y1174 to Y1177.
- An eastward 24-block check at the same location found 32 steps across three chunks, with detours and 12 blocks of net climb (Y1174 to Y1186).
- Starting at X=-112, Z=456, an eastward 12-block check found 14 steps, Y1186 to Y1192.
- Starting at X=-96, Z=456, another eastward 12-block check found 14 steps, Y1190 to Y1189.
- These are real world geometry checks, not a paved road, an NPC traversal, or a verified inter-capital corridor. Regional route verification remains untested in-game; the current surveyed area has not produced two connected capitals.
- Next: revalidate loaded geometry before installing any road, persist its verified nodes in the existing settlement data, and test a Walker's normal navigation over the same terrain without teleporting or spawning population.
