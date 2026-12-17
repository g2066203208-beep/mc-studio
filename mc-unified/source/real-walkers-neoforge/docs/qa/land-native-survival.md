# Godone land purchase and house construction: natural survival

2026-12-17. Existing singleplayer Godone-Natural-Survival world. One real naturally graded lot, chunk [-1,-1], was temporarily listed through the production frontage and planning validator. It was not a pre-existing municipal listing. Native client ray-picked block-use packets drove the entire flow.

- Foreign/no-faction account with 120 coins rejected; no debit.
- Correct faction with 119 coins rejected; no debit.
- Correct faction with 120 coins succeeded exactly once; city treasury credited 120.
- Empty-material attempt left lot OWNED without building.
- Actual inventory funded a DEVELOPED foundation and a BUILT house. Measured 94 cobblestone and 119 spruce planks debited, plus the other listed construction materials. Checked physical spruce door, plank roof ridge and spruce stair roof slope.
- Owner/parcel record passed NBT write-read in the running game. A purchased lot was not separately persisted through a full client exit/rejoin (temporary lot restored instead).
- The temporary listing, house and player’s funds/inventory were reverted at test end. Existing world saved after cleanup.

```
GODONE_LAND_PHYSICAL_HOUSE door=true ridge=true stairs=true debited_cobble=94 debited_planks=119 ownership_nbt_roundtrip=true
GODONE_LAND_LIVE_RESULT success=true restored=true checkedOriginalWorld=true
```
