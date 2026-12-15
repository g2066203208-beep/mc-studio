# Godone city boundary (editable NeoForge source)

The planner remains common Java. CityChunkBoundary converts the planner’s actual exposed chunk sides into 16-block segments; it does not redraw a bounding rectangle. CityStartupAdapter calls CityBoundaryState automatically when it loads a matching existing layout or publishes a new one. CityBoundaryRenderer renders the first planned city's boundary in the integrated singleplayer client. The test world uses the existing Godone source registration bridge; a full recovered Godone entrypoint should call CityStartupAdapter.register() and register CityBoundaryRenderer once on the physical client.

The first planned city uses minecraft:textures/item/emerald.png from active Minecraft resources. The native world-border distance fade, additive transparency, scrolling period, and UV repetition are kept; the original forcefield image is not used. This changes neither the actual world border nor any block. There is no new save, fixed city coordinate, added binary or re-uploaded Minecraft artwork.

Current scope: integrated singleplayer. A remotely connected client would require a validated layout payload before rendering. This module only displays the boundary; existing physical wall planning/placement is separate.
