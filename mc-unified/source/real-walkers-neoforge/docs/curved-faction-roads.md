# Curved faction roads

For the authorized 100-city superflat save, start the Godone client with `-Dgodone.curvedRoads.buildAll=true`. It takes bounded temporary chunk tickets and paves unoccupied grass, never deleting structures. Ordinary launches still build near the player. Progress resumes from the world's `godone_curved_road_progress_v1` saved data. Completion is logged only after block and ledger flush. Use `citiesReachable=100` for full pairwise reachability, and `links=119/119` for every planned direct link. A blocked column is never added to the completion ledger.
