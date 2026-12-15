# Godone faction territory
- Pure working state: `src/main/java/dev/realwalkers/city/FactionTerritoryLedger.java`; consumes current Set of chunk points, validates exclusive ownership, recomputes using `TerritoryClaimGrid.perimeter`. Connected and hole-free or rejected. Empty registered factions have no border.
- Boundary rendering uses active client baked item-model atlas, common 4-block repetition; arbitrary registered non-air item IDs are accepted if the integrated client's current resources have a model. Custom native-rendered items have bounded local fallback. Missing resource on reload leaves a plain palette pane rather than inventing textures.
- Persistence: world-specific `data/godone-faction-territories-v1.json`, independent of layouts and walls. Changes validate completely, publish atomically, then replace immutable visible snapshot. The old two-village territory record is only a one-time seed migration; commands and subsequent startup read the generic ledger directly.
- Permission: only server thread, overworld, level 2 or above. Model availability can be validated only where the integrated client exposes the active resource manager. The renderer currently receives the authoritative snapshot in the integrated local client; dedicated-client sync is not implemented.
- Ownership is visual metadata. No barrier blocks, collisions, mob rules or territory terrain mutations.
- Commands use inclusive chunk coordinates (not block coordinates):
  - `/godoneclaim claim <faction> <x1> <z1> <x2> <z2> [item]`
  - `/godoneclaim revoke <faction> <x1> <z1> <x2> <z2>`
  - `/godoneclaim style <faction> [item]`
  - Omitting item uses the authorized player's main hand. First successful claim names a faction and saves its emblem; later claim must use the same emblem until explicitly changed.
- Programmatic authorized operations: `FactionTerritoryRuntime.register`, `claim`, `revoke`, `replace`, `changeRegion`, `setStyle`, `ownerAt`. No CUA or patching mods.
- Example isolated dev harness `game/src/cityPreview/java/dev/aeroprobe/FactionTerritoryCommandProof.java` invokes actual commands, edits no road/house blocks, photographs carrot and potato, and revokes all test chunks/identities afterward.

## Existing developer client
Add `src/main/java`, `recovery/city-runtime` and optional `qa` to the developer module source set under its configured Godone recovery preview. Requires Minecraft 1.21.1 / NeoForge 21.1.268 / Java 21; Create is checked by its installed registry at use rather than embedded. `CityStartupAdapter` and `CityBoundaryRenderer` retain the existing host entry. `-Dgodone.flatWallGallery=true` arms only the gallery in an existing eligible superflat. The flat road and optional capture classes are developer fixtures, expecting the host-generated two-village checkpoint; arm the builder using `-Dgodone.flatTradeRoad.dir=/tmp/<isolated-evidence-directory>` and `build-flat-trade-road.request` in that directory. The user terrain and fixture checkpoints are deliberately not published. No external dependency or plugin archive is added.
