# Natural-city districts

The standard natural-terrain Survival preset uses the original capital's organic street planner, civic lot allocator, architectural blueprints and industrial kit. The terrain adapter surveys real loaded chunks, rejects water/ice/occupied plots, grades each buildable footprint to a measured bench and preserves neighbouring hills. A town is not marked complete after its first market: physical housing and civic roles accumulate across multiple suitable districts. Unsafe candidate parcels are skipped; failed district centres are recorded so the next search moves to a different location.

Through-roads with an 11-column cross-section use a deterministic longitudinal cut/fill solver with grade spacing, carried into a second physical headroom and soil preflight before writes. A fallback path is not counted as a full-width road. Roads in other branches and victory on every major civic build still require native verification. Nothing is generated into the unmarked legacy/Superflat save.

Verification separates original blueprint placement, physical road sections, and territorial registration. The first normal-terrain Survival world produced the original market and nearby streets automatically. That one district is not the entire city or city-to-city network.

## Before the first player enters

When a **new natural-world atlas** is installed, Godone calls the native district builder synchronously during `ServerStartedEvent`, before the integrated client is released by `MinecraftServer.isReady()`. It attempts the five existing surface-faction capitals, not all 100 territory claims. Each capital gets a terrain-scored site inside its confirmed territory. The existing block-verified planner surveys nearby chunks, lays roads, and places road-facing buildings, including the town hall. No special preview blocks or commands are needed.

Only the startup pass can load generation chunks synchronously. It processes one district at a time, releases its own tickets on every exit, and checks between build steps for the per-city and overall time budgets. One synchronous chunk request can exceed the soft budget. `GODONE_PRE_ENTRY_CITY` labels a starter core only when a physical wide-road section, a civic hall with paved frontage, and housing have actually been placed. Early failures are left for ordinary surveyed growth; incomplete startup work does not mark a regional sector fully surveyed. Reopening an existing atlas does not replay startup. This is not a complete city, continuous gate-to-gate or wagon acceptance signal.

Validation on this change: the JVM city-profile regression passed 10 seeds, and a Java 21 diagnostic comparison against the pinned base introduced no new errors. A full build and a first-entry NeoForge test remain blocked on this cloud attachment: some baseline sources/third-party dependencies are missing, and the approved natural save is not available. The unrelated old save has not been launched or changed.
