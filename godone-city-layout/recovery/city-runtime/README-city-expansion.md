# Godone city expansion and intercity route

The expansion module preserves the established city object, parcels, and gate. It ranks measured dry sites, applies a minimum intercity gap, then checks feasible gates facing outward. A new city is not accepted if it cannot connect to the established gate through surveyed terrain.

1. IntercityRoadPlanner uses cardinal, gate-to-gate weighted A* and penalizes rises and turns. It excludes protected land, occupied city chunks, rough and missing terrain.
2. Mixed coastal chunks may be candidates for reconnaissance, not pavement. RoadSurfacePlanner checks the available block columns for an unbroken five-block clear cross section with elevation and two-block headroom. Water, trees, and manmade obstacles are not flattened. A route fails closed when surveys cannot prove a dry width.
3. The shared startup runtime reads adjacent, already loaded, real chunks with a bounded budget. It never forces new chunks, excludes unsupported paths, and publishes a checkpoint only after validation. Its in-game overlay is a route preview, not placed blocks. The first city is not rebuilt. Failed candidates do not create a city or road.

The optional per-world expansion manifest is a single row `existing_city_id next_city_id target_chunk_count minimum_spacing search_radius`. Test data is not part of the repository. The live preview hook is for the existing singleplayer client only; remote players would require an authenticated server payload. Construction is a separate stage that must revalidate foundation, transitions and collisions before writing any blocks.
