# Godone retro items: in-client validation

2026-12-17, NeoForge 1.21.1, existing Godone-Natural-Survival world. A temporary two-sided market shelf held bread, apples and iron swords, including intentional sold-out slots. The native client's baked item geometry was measured from vertices, and the bow was drawn through the normal item-use entry point.

- Model package selected in the client.
- Baked normalized depth: bread 0.44375, apple 0.44375, iron sword 0.121875.
- Retest: bow drawn for 24 ticks; native variant switched and had 0.18125 depth.
- Actual rendered views showed bread in hand, an apple as a dropped item entity, and both shelf faces. Stocked products, semi-transparent sold-out samples, and coin prices all remained visible after moving the price anchors.
- Temporary fixture and player inventory restored. Original world save completed after cleanup.
- Not verified: remaining individual assets, third-party model coverage, sustained render performance or crossbow live use.

```
GODONE_RETRO_LIVE_MODEL_PASS pack=selected cuboid_depth bread=0.44375002 apple=0.44375002 sword=0.12187502
GODONE_RETRO_LIVE_BOW_PASS native_use=24 geometry=0.18124998
GODONE_RETRO_LIVE_COMPLETE result=true restored=true
```
