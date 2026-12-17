# Godone retro items: in-client validation

2026-12-17, NeoForge 1.21.1, existing Godone-Natural-Survival world. A temporary two-sided market shelf held bread, apples and iron swords, including intentional sold-out slots. The native client's baked item geometry was measured from vertices, and the bow was drawn through the normal item-use entry point.

- Model package selected in the client.
- Baked normalized depth: bread 0.44375, apple 0.44375, iron sword 0.121875.
- Bow held and drawn for 26 ticks; native variant switched and had 0.18125 depth.
- The initial run rendered both sides and translucent sold-out samples and restored temporary fixture/player items. It revealed prices sitting too close to the trim. The renderer moves price markers forward and down, retaining the original per-item anchors. A fresh visual pass is required to confirm the revised label placement.
- Unverified: individual variants across every asset, third-party model coverage, long-run render performance or crossbow live use.
