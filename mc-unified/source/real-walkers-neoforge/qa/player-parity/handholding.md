# Godone social slice: walking hand in hand

- Nearby player invitation: `/godonehands inviteplayer <player name>`
  (tab completion), then the recipient runs `/godonehands accept`.
- Nearby NPC: `/godonehands invite <Walker UUID>`. Only a friendly, free Walker
  accepts; no coercion of hostile/neutral NPCs or active encounters.
- Scripted NPC pair: as operator, `/godonehands npc <leader> <companion>`
  (entity selectors, including an exact UUID). Both must be willing friendly
  Walkers and have an existing warm social relation. The lead needs an
  existing destination or route; pairing itself does not invent its route.
- Either player may run `/godonehands release` or crouch to break contact.
  Invitations expire, pairs also end on separation, sprinting or unsafe state.
  No changes to either player's keyboard, inputs, speed, or position.
- Non-road Walker followers borrow ordinary path navigation; they never
  teleport or cut through blocks. RoadTravelers motion takes priority, so
  scheduled NPCs are pose-only and continue their independently assigned
  lanes. No steering changes to intercity parties.
- The closest arm is posed with the native humanoid model and skin only while
  side-by-side. This is not a rigid physical constraint; overstepping
  the partner or changing height can break the visible contact.

## Original-world runtime checks (not run by the source implementer)

1. Both clients install the same Godone build. Invite a nearby player; there
   should be no pair or pose before the second accepts. Walk beside one
   another, turn, and check both front and rear third-person angles.
2. Verify either player can steer away or release; neither player's movement
   gets forced. Try a far, dead or otherwise unavailable target.
3. Repeat with a friendly regular Walker on a broad path, then beside a
   scheduled road NPC. Only the regular Walker should adapt its route.
4. On a slow turn or around a tree, neither NPC should teleport or collide
   through the obstacle. Record the two hands and both characters to judge
   actual spacing; check any external player animation pack separately.
