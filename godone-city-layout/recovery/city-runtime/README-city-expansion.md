# Godone city expansion and intercity route

The expansion module preserves the established city object, parcels, and gate. It ranks measured dry sites, applies a minimum intercity gap, then checks feasible gates facing outward. A new city is not accepted if it cannot connect to the established gate through surveyed terrain.

1. IntercityRoadPlanner uses cardinal, gate-to-gate weighted A* and penalizes rises and turns. It excludes protected land, occupied city chunks, rough and missing terrain.
2. Mixed coastal chunks may be candidates for reconnaissance, not pavement. RoadSurfacePlanner checks the available block columns for an unbroken five-block clear cross section with elevation and two-block headroom. Water, trees, and manmade obstacles are not flattened. A route fails closed when surveys cannot prove a dry width.
3. The shared startup runtime reads adjacent, already loaded, real chunks with a bounded budget. It never forces new chunks, excludes unsupported paths, and publishes a checkpoint only after validation. If no safe path exists, it retries only when the measured terrain actually grows, so chunk streaming can open fresh candidates without raising the slope threshold. Mixed shore is kept out of new city footprints even if considered for detailed route reconnaissance. Its in-game overlay is a route preview, not placed blocks. The first city is not rebuilt. Failed candidates do not create a city or road.

The optional per-world expansion manifest is a single row `existing_city_id next_city_id target_chunk_count minimum_spacing search_radius`. Test data is not part of the repository. The live preview hook is for the existing singleplayer client only; remote players would require an authenticated server payload. Construction is a separate stage that must revalidate foundation, transitions and collisions before writing any blocks.

## Three-day commercial roads
Append four fields to opt into the commercial policy: comma-separated measured riding speeds (blocks per second) for at least three distinct adult vanilla horses, usable daylight ticks, extra ticks per block of rise, and ticks per turn. The five-field smoke-test configuration remains preview-only and is not a commercial route. Commercial validation uses the fine route rather than straight-line distance. The slower middle sample is used for an even sample count, and extreme speeds do not set the route distance. A single straight line is rejected, with no artificially added bends or loops. Its travel effort must exceed two daylight windows and fit into three, with two distinct surveyed dry, flat 9×9 overnight sites and three blocks of clearance. The gate-to-gate journey is checked in both directions. Metadata for this policy is separate from the old preview. It does not place pavement, overnight structures, or claim that the horse has already ridden it. Runtime samples only loaded terrain; if the map or currently verified route is insufficient it stays deferred. Long-range survey and in-client mounted-speed calibration remain required for any production placement.

For a qualified commercial route, the checkpoint also records each exact paving block
and whether it is a shoulder. The five-wide surface cross section widens around
turns and reuses the surveyed elevations without filling or cutting terrain.
A missing, blocked, wet, or city-owned block rejects the entire proposed footprint.
The snapshot is a build plan, not a terrain write.

### Long-range scouting
The development singleplayer preview can perform bounded native-generator reconnaissance.
In a fresh capture directory, `trade-scout.request` is a one-line record containing
the founder's ID and the inner and outer reconnaissance radii (chunks). Up to
432 native base columns are probed without loading those chunks. The result
is provisional: biome features, structures, edited terrain, actual roads and
the rider's measured trip are not certified by this survey.

After reconnaissance, `trade-visit.request` can select a zero-based candidate
from a completed local reconnaissance file (path then index), on the exact
singleplayer preview only. A temporary spectator visit lets Minecraft load
or generate the target area naturally; it verifies 81 real chunks and 1,296
surface samples, restores the player's location and game mode, and places
no construction blocks. It does not establish a town or check an entire road.

If explicitly authorized, an additional local `trade-build.approved` marker
allows the visit to place one real 11×11 paved market-square foundation.
The whole pad is preflighted before writes; no trees, water or structure-start
chunks are used. The output reports that construction phase only, not a finished
town or intercity connection.

Commercial road endpoints are separate from city construction. The opt-in
`commercial-endpoints.request` accepts exactly two rows (id, center chunk X,
center chunk Z, size 500–600). Saved-terrain samples take precedence; the
original generator fills survey gaps for the **territory proposal** only.
Both exits face the other city and require two open approach chunks. No city
blocks are placed; before paving, measure the real gate approaches.

Large endpoints must not count water or frozen water as construction land. If
an initial center is unsuitable, choose from nearby dry candidates and permit a
gentle side exit where a strictly facing gate would hit water or steep ground.
The native estimated rows are kept separate from fully measured rows.

In the same dev preview, `commercial-corridor.request` takes two fields:
the corridor search margin (chunks) and the maximum number of native samples.
After the two endpoint territories are available, it explores a coarse lattice
and probes the middle of each proposed span, excludes occupied city footprints,
and refuses observed water and steep spans. This is an exploratory centerline
for a later on-site road survey, never permission to pave from estimated data.

Use `auto` for normal large city sizing (inclusive 500–600 chunks), or an
explicit subrange such as `520:590`. Each ID draws from its own deterministic
random stream based on the save seed and city ID. Retry and terrain adjustment
do not change the draw. A fixed integer remains available for reproducible QA,
not as the default for commercial cities.

The first-city ecological survey is independent of commercial generation. With
commercial building paused, `plains-scout.request` (center chunk X, center chunk Z,
search radius in chunks) searches ordinary and sunflower plains. It rejects
water-covered plains classifications and tests spread, elevation and water
around each candidate, producing preliminary generator samples. A real-world
visit is required before drawing construction zones; the scout places no blocks.

For ReTerraForged, the first-villager auto boundary starts with the native
spawn after the first player joins, accepts pastoral flower forest, prairie and rolling hills around native spawn and chooses
a deterministic 500–600-chunk outline. It keeps identified waters and woodland reserves where present, and persists its selection once for that world's
seed. The normal Godone registration and singleplayer dev registration use
the same module. Only a boundary is shown; estimates never authorize block
placement, player movement, city buildings or intercity roads.
