# Road Walker: greetings and rests on a real seat

The existing Emotecraft SocialGesture runs on nearby, visible witnesses; an
individual Walker does not spam it (18-second cooldown) and does not greet its
own trip companion. Friendly encounters may use the existing point/clap/wave
set. No animation was invented or asserted for a missing nod asset. Holding
hands, combat, prisoner escort, riding, and towing take precedence.

Optional seats use Godone's exact installed Create 6.0.10 static SeatBlock
methods. A seat is never generated. In the same save, an explicitly authored
`data/godone-road-rest-seats.tsv` lists `seatX seatY seatZ approachX approachY
approachZ` (one seat per row; whitespace-separated, cardinal or diagonal
adjacent at the same height). It must be an existing dry unoccupied Create
seat with two blocks headroom and a supported, clear approach. A seat must
be at least 3.5 blocks from the registered road centreline; path nodes must
stay at least 2.5 away. Build sites still need separate visual approval for
walkers, wagons and local road width. No negative/default seating when no
manifest exists. Native mounting is only from the adjacent spot; no movement
teleports or forced chunk loads. After a randomized 3–4.75 second rest the
native actor dismounts and returns to normal route scheduling.

To verify in the sole existing client, set
`-Dgodone.roadTravelerSocialProbe=true` alongside intercity travelers.
Walk toward a foot NPC and record the real arm movement; check
`GODONE_ROAD_SOCIAL gesture`. At a real explicitly configured seat, capture
approach, mount, sit, dismount and continued road walking. Compare
`rest_approach`, `rest_start`, `rest_end` with the capture and confirm
`passenger=false` in the last marker. Try an occupied seat; no detour should
start. Source testing alone doesn't prove the client loaded an Emotecraft
asset, displayed its arm pose correctly, or completed the seating sequence.
