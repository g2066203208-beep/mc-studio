# Hands-On quality standard — Cookery and Tavern
Reference: Pocky-l/handson-delight, branch 1.21.1 (MIT). Use installed game assets; do not copy unrelated proprietary models.
- README.md and docs/showcase/{board,skillet_toss,pot,keg,kettle}.gif are visual targets.
- client/BoardBehavior.java: moveKnife, aim, drawMarks, impact, chopped. Separate physical tool, contact timing, per-cut progress, native result.
- client/SkilletBehavior.java: stroked, toss, tossed, flip, landings, frying. Velocity-gated gestures, airborne food with real flip, landing, sizzle, smoke.
- client/PotBehavior.java: moveSpoon, pose, stirEffects, drift, colour, splashIn, sounds. Continuous cursor tracking, bounded spoon tip, surface wakes, food drift, simmer.
- client/YoukaiPotBehavior.java: moveSpoon, soup, stirEffects. Adapt to actual vessel geometry and native recipe state rather than cloning Farmer's Delight recipes.
## Required deliverables
Every new station: native model/texture, measured geometry, dedicated gesture and feedback, verified recipe/resource conservation, actual observer animation, full native 36-slot panel with zero obstruction, full-length real game MP4 and GIF. No click-only proxy qualifies as final.
## Current implementation
Cookery board has a native item-model knife visual, pointer-follow and server-confirmed downstroke, native ingredient acceptance/cutting/results, and server cooldown. Position/orientation and timing are provisional until screenshot/GIF review. Actual food cut geometry remains upstream; mark placement, accurate blade contact, per-material effects and multiplayer pointer pose sync remain unimplemented.
Cookery wok and stockpot: next adapters must invoke their actual oil/heat/recipe methods; use pan and utensil gestures plus bounded food trajectories. Tavern: use native brewing/volume/tap logic; do not synthesize results. No completed status without actual full recipe demonstration.
