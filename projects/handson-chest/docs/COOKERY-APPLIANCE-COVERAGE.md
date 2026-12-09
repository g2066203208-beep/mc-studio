# Native kitchen appliance coverage
- Steamer: original placeFood/takeFood, native lid block property, native heat, steaming timers, upper-layer obstruction and 4/8 slot limits. Initial adapter; stacking still uses native shift interaction. Need real recipe completion and animated lid lift.
- Stockpot: original lid, soup base, ingredient, serving methods. Do not overwrite selected main-hand stack when removing lid. Need real soup recipe and moving utensil/liquid animation.
- Teapot: original fluid capability transfer, ingredient insertion/removal and native pickup; brewing is upstream. Need fluid/container count and brewed NBT verification, animated pour.
- Millstone: original onPutItem and native entity-powered processing; no fake hand-crank progression. Requires full multiblock and legitimately bound entity. Need full placement/binding/grinding/output test.
- Wok: existing prototype, not visually verified.
- Remaining kitchenware: kitchen shelf/racks, basin, oil pot, shawarma, tea serving, stove, fermentation and tavern brewing machines. No claim of complete adaptation.
All four new scenes retain original native block renders and player inventory panel. They are initial native action adapters, not Delight-quality animations. Each requires a targeted real-client test, no inventory-only certification.

## Dedicated appliance runtime proof
Separate full-resolution workflow now plays actual native steamer (two slime balls to qingtuan, normal cooking ticks), teapot (water + barley tea bag, returned bucket and brewed-pot NBT) and wok (oil, pork, sugar, physical stirring and native stir count, bowl serving). No game-time skipping or injected result. These are test cases, not pass results. Stockpot and millstone still need dedicated tests. Native assets stay unchanged; custom physical animations are not yet accepted.

## Tavern extension
Added first-pass focus scenes and native handoff adapters for pressing tub and barrel. The tub's native fall-distance crushing remains a world action, not a fake click. The barrel validates top centre / middle / bottom centre before accessing its real block entity, retains original lid restrictions and fermentation, and never manufactures output. Tap and shaker not yet adapted; cellar storage remains separate. Also add full stockpot recipe proof with water, bones, original lid, normal cooking ticks and bowl output. New stations are provisional until actual client recipe and visual tests pass. The last unrelated default Build failure was Maven Central HTTP 429, not a demonstrated Java error.
