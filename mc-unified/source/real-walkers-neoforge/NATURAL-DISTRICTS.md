# Natural-city districts

The standard natural-terrain Survival preset uses the original capital's organic street planner, civic lot allocator, architectural blueprints and industrial kit. The terrain adapter surveys real loaded chunks, rejects water/ice/occupied plots, grades each buildable footprint to a measured bench and preserves neighbouring hills. A town is not marked complete after its first market: physical housing and civic roles accumulate across multiple suitable districts. Unsafe candidate parcels are skipped; failed district centres are recorded so the next search moves to a different location.

Through-roads with an 11-column cross-section use a deterministic longitudinal cut/fill solver with grade spacing, carried into a second physical headroom and soil preflight before writes. A fallback path is not counted as a full-width road. Roads in other branches and victory on every major civic build still require native verification. Nothing is generated into the unmarked legacy/Superflat save.

Verification separates original blueprint placement, physical road sections, and territorial registration. The first normal-terrain Survival world produced the original market and nearby streets automatically. That one district is not the entire city or city-to-city network.
