# Godone player-equivalent NPCs: acceptance notes

The live NPC is a persisted `PathfinderMob`; the `AbstractClientPlayer`
in the renderer is not its server identity. Keep one durable NPC ID and
one authoritative state for equipment, inventory, abilities and cooldowns.
Do not copy the inventory of a real player into it. Do not add a second
entity or logged-in client merely to paint a skin.

NeoForge 21.1.268's FakePlayer skips ticking and menu creation and rejects
riding. It cannot replace the NPC wholesale. A real-player-type checks,
screen/input packets, and living-entity hooks are separate compatibility
boundaries. For every installed mod, prove the server-side effect and the
client-side presentation separately. Do not give world permissions merely
to pass a player's type check.

- Chest: the NPC must use a real nearby chest and an actual inventory
  transaction, respect locks/territories, and keep the total item count
  conserved on re-entry. Cosmetic opening animations and direct NBT edits
  do not pass.
- Speech: authored as the NPC with an explicit NPC label and its own name,
  not the signed chat or credentials of a human.
- Curios: the current Qicheng client does not have it installed. A locally
  available 9.6.1 jar exposes entity slots/inventory for LivingEntity.
  Bind actual installed slot types, then prove native equip/unequip,
  persistence and attribute effects; no visual-only duplicate inventory.
  Item hooks restricted to players or local clients need separate adapters.
- Mana: no provider identified in the current client. Use the native
  provider's authoritative values and cast/cooldown on the server, then
  display the same values in the relevant client view; do not make up a
  second resource. Repeat verification on save/reload.
- Visual proof: same camera, loadout, terrain and action for a regular player
  and an NPC. Include walk, turn and jump, track resource packs and native
  animation hooks for the exact actors, and inspect motion frame by frame.
  The last clip was captured at 13 fps; 43/159 frames repeated the previous
  image exactly. This proves uneven captured motion, not a root cause.
  Use a time-varying reference in frame, and record game frame time and
  simulation tick time independently before attributing stalls. Never
  interpolate a video to claim the in-game animation is fixed.
