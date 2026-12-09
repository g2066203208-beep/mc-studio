# Hands-On Chest — open-source NeoForge extension
Minecraft 1.21.1 / NeoForge 21.1.268 / Java 21. MIT. Uses the Diegesis public API.
## Alpha 2
Server-authoritative station, native 27-slot inventory bound with SlotStorage, free physical placement (no fixed grid), pose NBT on the existing chest block entity, shared lid control, five solid shell pieces plus independent lid. Closed chests retain vanilla behavior and do not send inventory data in block entity updates; Diegesis syncs active station snapshots and deltas to nearby modded clients.
Known scope: single regular chest only; 27 stacks remain the limit; shell maps the original 64×64 chest entity skin into the block atlas at runtime, with explicit per-face UVs; no textures shipped; pixel correspondence awaits screenshot review. Vanilla redstone opener counts and mixed-mod compatibility still need verification. Not approved for valuable production worlds until multiplayer, save/reload, hopper, blocked chest and duplication tests pass. Both clients and server must install the mod and Diegesis.
## References
- https://github.com/Pocky-l/diegesis/tree/1.21.1
- https://github.com/Pocky-l/handson-furniture (Cooler scene, StorageLogic and block entity persistence architecture; independent implementation)
- https://mappings.dev/1.21.1/net/minecraft/world/level/block/entity/ChestBlockEntity.html
## Vanilla identity
This mod upgrades existing minecraft:chest block entities. It registers no new block, item, recipe or block entity type. The original chest renderer is left in place when not working at a station. During interaction the hollow shell uses the original resource-pack chest texture via an atlas single-source alias.
## CI
Real Minecraft server, operator and spectator clients; screen capture and server-side checks. A rendered screenshot alone is not a passed multiplayer test.

## Inventory presentation
Always-visible vanilla inventory panel: 27 main inventory slots plus nine hotbar slots, using Diegesis' native vanilla texture rendering and slot hit testing. No separate supplemental slots, no Tab toggle, no custom inventory skin. Both empty and populated slots remain visible. Removed private HotbarLayout patch in favor of the documented rows/panel layout.

## Hollow lid and orbit
The top is a 1px roof with four 1px walls and open underside. Body floor is 1px, exterior closed height 14px; hinge at y=9/z=15. Internal shared faces are omitted and the rim uses a 0.025px separation. A short closed-state hold precedes restoration of vanilla rendering. Drag empty world space to orbit; wheel empty space to zoom. CI records orbit and zoom captures in addition to close/open transitions. Visual match and physical clearance must be checked in real client.

## Compatibility expansion (experimental)
Baseline single chest is preserved in baseline/handson-chest-20261209 at 84fa3b7. Native regular and trapped single/double chests now have separate scenes. Double chest anchor resolves either half to the LEFT half, stores 54 slots in the two existing inventories, uses shared poses, and does not register a new block. Large shell uses repeated vanilla skin pending exact double-texture UV review. Ender chests are not included: their inventory is player-specific. Other chest mods require individual adapters. HandsOnInventoryMixin normalizes the five known Hands-On namespaces via the scene codec into the same always-visible vanilla panel; station logic is not replaced. Compatibility and visual framing must be tested individually, including every installed addon. No claim of passing those tests yet.

## Installed-station audit
The compat CI client discovers actual registered Hands-On station types (including held items) and records station-catalog.tsv. X11 probes attempt real focus and two-way inventory exchange, recording per-station results, screenshots and operator/observer GIF. Special opening conditions, recipes and tool actions need targeted tests; an attempted probe is not counted as a pass unless actual focus and server inventory exchange are observed.

### First full integration run (48327656796)
All five addon JAR identities verified. Regular and trapped double/single chest canonical storage checks passed. Actual screenshots showed crafting, furnace, cooler, fridge, mincer inventory panels. Cooking-pot and cutting-board probes were false positives because the scene lookup logs did not establish focus and Escape opened pause after a failed interaction. Fishing used ordinary right-click instead of the upstream documented Shift+right-click rod assembly. Corrected aim, empty-hand preparation, screen-state-aware exit, held trigger, and actual focus gate. Full recipes and station-specific actions remain unverified.

## Draggable native inventory and obstruction avoidance
All supported Hands-On namespaces retain the actual vanilla 36-slot panel. The panel's original position drives rendering, input hit testing, slot centers and gain animation. Drag its title row while the hand is free; double-click to restore default. Positions are stored per station type in a local config file as normalized GUI coordinates. Project the actual node colliders and placing surfaces into GUI space and choose a free rectangle, keeping a stable layout during item/tool gestures; widen the view only when no collision-free rectangle exists. Beside overlays are reserved by their hit areas. The solver is conservative and does not guarantee zero overlap in physically undersized viewports or unmodeled overlay geometry; CI records overlap and actual drag/reset screenshots. No resource-pack texture duplication.

## Native interaction expansion (experimental)
Jukebox uses vanilla JukeboxBlockEntity song storage and native setTheItem, accepts only JUKEBOX_PLAYABLE items, one record. Farmer's Delight upward-facing basket uses real 27-slot container and additional pose NBT; no change to hopper logic. Kaleidoscope fruit basket and cellar cabinet use native ItemStackHandler and native block rendering; acceptance/slot capacity and block update synchronization retained. Fixed native display hitboxes are preliminary and must be verified against actual renderer. The cellar mixin targets shared StorageBlockEntity but only the explicitly registered nine-slot cellar cabinet station calls it. Full integration pins official NeoForge Cookery 1.5.1 and Tavern 1.2.0, verifies mod IDs. Special recipes, pan gestures, press, barrel tap, shelves, cabinets and other equipment need individual adapters and verification; none are claimed complete from registration alone.

### Cookery workstation expansion
Installed Cookery 1.5.1 and Tavern 1.2.0 were verified in full-suite run 48335041142. The run revealed a systematic bad test aim: most block probes pointed at sky rather than the staged block; held rod/journal passed. Use explicit yaw/pitch instead of ambiguous facing target. Bamboo tray binds four real native slots, with native placement conditions and drying/wetting ticks retained. Chopping board adapter delegates actual ingredient acceptance, cutting and retrieval to the upstream board API; transient ingredient/knife handoff slots are returned by Diegesis. Original native models/recipes remain. These new adapters require runtime compatibility and recipe-action verification. No pot or brewing adapter is claimed complete.

See [Hands-On quality standard](docs/HANDSON-QUALITY-STANDARD.md) for the reference-source breakdown and animation acceptance criteria. Knife movement and server-confirmed strike prototype are not yet visually accepted.

### Render and action acceptance correction
Double chest models now use distinct vanilla left/right entity atlas sprites, instead of repeating the single texture. Orientation, lighting, closure transition and double seam require visual review of the next client capture. CI logs projected scene node coordinates to target jukebox and Cookery chopping board. The recipe probe places real beef and knife with X11 input, checks native cut counter after each stroke, finishes the native recipe, collects results and checks inventory. Generic exchanges are explicitly inventory-only evidence. Failure is retained in the full capture.

### Focused recipe proof
Separate real two-client workflow prioritizes Cookery beef cutting (native 4-stroke recipe, exact 3 raw cow offal, no remaining beef), bamboo tray/fruit basket real inventory transfer, and jukebox. It records fresh focus and projected coordinates, and archives unedited 720p GIF and MP4 even on failure. Tray/basket tests prove transfer only, not drying/wetting or recipe execution. No bulk opening/slot-swap substitutes for recipe proof.

### Cookery wok first gesture adapter
Real pot block and renderer remain in the world. Server calls the native pot oil/ingredient/stir/serve methods, validates heat/oil/state, checks the actual tool, and rate-limits native strokes. Temporary shovel slot returns on close. Client pointer movement follows a clamped radius, with confirmed stir movement and original native ingredient animation. No synthetic recipe or outcome. This is a prototype: exact tool alignment, input priority, carrier and shift serving, oil and heat requirements, and multiplayer rendering need actual test. No claim of full skillet toss or stockpot liquid simulation.

Recipe proof 48357336408: native board reached all four cuts, reset after product generation; only two of expected three items entered player inventory. Tray, fruit basket and jukebox passed. Actual cut-2 screenshot showed displaced knife. Fix authored-node-relative animation translations (NodeInstance.moveTo writes offset), and test nearby real drop collection with remaining entity diagnostics. Do not change recipe quantities to pass. Wok adapter remains experimental.
