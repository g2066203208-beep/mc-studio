# City agricultural belt

Worldgen revision 19 reserves separate connected field and livestock patches inside city limits, preserving market, inn, church, precinct, street and wall parcels. A large city targets 20 field chunks and 16 ranch chunks; small cities scale down, and land-constrained locations use the largest available connected pads. Irrigated native wheat, potatoes and carrots share a field path and a three-bin granary. Grass pens have fences, gates, troughs and covered shelters. A one-time, saved allocation creates a modest starter herd in loaded, physically verified pens, not recurring passive or hostile spawns.

This is the real land and starter-stock layer only. Workers, breeding, feed and reserve policy, shipments into the market, and four-season self-sufficiency are not yet attested.

## First physical supply lane

Potato farmers harvest mature native plants, debit one of the actual dropped potatoes for replanting and carry the remainder to the granary. A separate porter takes physical stock out of the bin and follows the existing in-wall road graph and inn entrance before depositing it in the real pantry. Jobs wait for unloaded chunks or missing capacity instead of advancing offscreen. Fixed actor IDs and real carried stacks keep the link bounded across normal save/reload. This first lane covers potatoes only, not livestock feed, renewable fuel, simulated unloaded cities or a four-season food balance.

## Spring City acreage (revision 20)

Spring City alone expands its two in-wall districts along the outer neighborhoods, targeting 88 cultivated and 72 grazing chunks. Existing arterial streets, civic footprints, city walls and the original farm/market delivery addresses stay in place. Continuous strip planting and irrigation cross safe shared chunk boundaries instead of restarting every 16 blocks. Major field lanes leave enough access for workers; pasture perimeter fences and a few holding pens replace an identical tiny pen on every chunk. Other cities and existing world revisions retain their prior layouts. This increases acreage, not a claim of balanced annual food production.
