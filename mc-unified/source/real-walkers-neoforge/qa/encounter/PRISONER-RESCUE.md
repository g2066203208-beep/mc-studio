# Rare prisoner escort: visible chain and rescue

This adapter operates only on the encounters in `PrisonerEscort.start` when `-Dgodone.prisonerEscort=true`. It cannot create an encounter or bind a player, a ragdoll, or an ambient NPC, and does not add a persistent tag.

- Approach an actively escorted captive to within 3.25 blocks, stay in sight, and sneak-right-click with an empty main hand. The action frees just that captive, stops its escort path, and reconnects the surviving group in order. Rescuing the same captive twice is a no-op. The final rescue disbands the group.
- A bounded server-driven brown dust trace follows the guard-to-captive links and shows a pair of wrist cues. It hides lines longer than five blocks rather than drawing through a lost formation, and stops with the active membership. This is a visual indication, not a rigid rope mesh or client arm-pose animation.
- Captive-local navigation should be suppressed in the owning Walker AI with `PrisonerEscort.isCaptive(level, uuid)` while the encounter controls the path. Restoring ordinary AI upon rescue then follows from clearing that live predicate.
- Required live test in the shared original save: start one rare escort of at least two authorized NPCs; verify player/ambient NPC unchanged, visible chain turns, empty-hand rescue works in reach but not through a wall, only the clicked captive is released, the remaining guard/captives continue, and the chain and cuffs disappear on final rescue. No such in-game test was run by this source change.
