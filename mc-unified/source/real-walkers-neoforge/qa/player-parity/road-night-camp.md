# Godone authored night camps (off by default)

Set `-Dgodone.roadNightCamp=true` with the original intercity traffic enabled.
Use `-Dgodone.roadTravelerSocialProbe=true` to print pair, native mount and release
events. Add only operator-verified existing locations to the save's
`data/godone-road-night-camps.tsv` (up to sixteen whitespace-separated rows):
`seatX seatY seatZ approachX approachY approachZ watchX watchY watchZ fireX fireY fireZ`.
No path memberships, block settings, fire activation or new world creations are
implicit. Without an authored, loaded, usable site this is a no-op.

- Existing Create seat and a supported dry adjacent approach, a supported dry
  guard point, and an existing campfire are required. Fire is scenery: the NPC
  never changes it and never auto-builds a fire or tent. The guard and seat
  must be at least 4 blocks off the registered centreline, and checked detour
  path nodes remain at least 2.5 blocks clear.
- Between game time 13000 and 22999, two visible nearby friendly/neutral
  foot travelers may share an available site even if they come from different
  traffic parties; a watcher stands and alternates view directions while a
  guest mounts the native seat. A lone or hostile actor is not forced into
  company. Each actor gets at most one attempt per night. Existing prisoner,
  combat, greeting, handholding, towing and occupied seat checks take precedence.
- Daybreak or observed hostile mobs ends the camp; neither actor is teleported
  and they return control to the ordinary road path budget. A failed approach
  ends the attempt. If a prior camp was interrupted across a restart, only
  the marked native seat rider is dismounted on its next tick.

Same-save runtime acceptance (not performed by the source implementer):
walk in beside two compatible route travelers near a verified camp in the
active night window. Record an independent pair approaching, a genuine sit,
the guard standing, then both moving on again at sunrise; try one blocked
or occupied seat and an observed hostile. No copied save or second client
is needed. The source-only test exercises the production time and consent
checks, but not native Create seating or actual passage.
