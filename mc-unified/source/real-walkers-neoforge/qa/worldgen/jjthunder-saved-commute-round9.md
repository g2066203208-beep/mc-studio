# JJThunder: saved route and live courier round trip

- Same test world, seed 162601, JJThunder 0.4.0, NeoForge 21.1.268. Iris installed, shaders off. Source bf1c1575ea5451662143075cad02359ba2583198.
- Two deliberately registered QA outposts were connected by one verified route. The exact 33 waypoints across three loaded chunks were saved using the normal settlement store; no road blocks were placed. The actual compressed settlement data contains the named road and all 33 points.
- One real Walker started at X=-136/Y1174/Z456. The game saved and exited after outbound waypoint index 12. Its normal entity data recorded outbound index 13 as the pending point. On reopening the same save, with no new commute command, the same entity resumed at 13, reached X=-112/Y1186/Z456 and returned to the starting point.
- All 33 recorded points on each leg, including endpoints, match the planned column and stand height; the courier began another outbound trip before the final normal save. No position command was issued for the courier after its initial spawn. The separate camera was positioned by command.
- Offline NBT regression verifies 257 exact nodes, saved commute index 256, legacy starter data, and rejection of malformed routes. The actual production save was not changed. This does not demonstrate automatically generated states, built road surfaces, or multiple populations.
