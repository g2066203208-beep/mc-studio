# Sable physical-body leads

Opt in with `-Dgodone.ragdollLead=true` on the server while using Sable 2.0.6 and Sable: Ragdolls 0.8.1. It is off by default. It does not create or induce ragdolls; it attaches to an already active live-body ragdoll produced by Sable (native or Godone downing once that feature launches the active session).

- A standing player uses a vanilla lead on a physical player or NPC limb. The session, source entity, and limb identities must all match; an upright actor, a detached corpse, and a severed limb do not qualify. Each body has a separate connection and at most one handler.
- A handler taps their own tied body with an empty hand while sneaking to release and recover the lead. Moving vanishes no entity; the Sable rigid body receives only capped, inward tensile impulse after the rope runs out of slack.
- Recovery or replacement of the original session, dimension changes, logout and overextension release the tether. Normal teardown returns the item rather than consuming it permanently. Runtime bonds are not serialized across a crash or restart; there is no fence anchor in this first pass.
- First-pass brown connection trace is supplied server-side. It is not a client mesh and cannot apply or replace physics.
- Runtime acceptance checklist (not claimed by compilation): use a Godone NPC and another player; establish that each attaches to a distinct live body, move while close and beyond slack, release one while the other stays, check both recover unchanged and refund a single lead each, confirm upright targets and corpses do not react, confirm disconnect/dimension/unload cleanup and no duplicate items. Test crouch/empty-hand on original Sable hit routing.
