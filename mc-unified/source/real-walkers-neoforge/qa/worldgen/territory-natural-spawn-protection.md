# Natural hostile spawn protection

World-level opt-in: create an empty file named
`godone-territory-natural-spawns.enabled` under the save's data directory.
The registered `*-territory.edges` are the only source of ownership. Existing
worlds without the marker are unchanged. The JVM property
`godone.territoryNaturalSpawnProtection` may expressly enable or disable it.

Malformed, overlapping or out-of-bounds outlines leave this feature disabled.
The first pass covers complete Overworld chunk columns. It blocks exclusively
`NATURAL` placement of `MONSTER` entities. It does not remove existing entities,
change passive spawning, touch spawners or commands, or change other dimensions.

## Runtime placement checks

One original-save validation loaded 357 + 392 registered chunks. A QA-only
probe dispatched through the actual NeoForge `EventHooks.checkSpawnPlacements`
entry point. It used adjacent blocks on the two sides of each city's real
chunk edge at three elevations, checked natural zombie inside and outside,
natural cow, spawner and command reasons, that vanilla rejections stay
rejected, and the same coordinate in the Nether. All 37 cases matched.
The probe supplied the vanilla allow/deny result to isolate the added decision;
it intentionally did not spawn any entity. This is not an overnight population
test and does not certify interactions with an untested modded spawner.
