# Diorama minimap client profile

- Minecraft Java 1.21.1 / NeoForge 21.1.268.
- Third-party client minimap: [Diorama v0.14.0](https://github.com/SunkenInTime/diorama/releases/tag/v0.14.0), MIT; asset `diorama-0.14.0+neoforge-1.21.1.jar`.
- Match the publisher's SHA-256: `8464a5ec3273538c0182cc7570c55b4dcfec9b958cf6b707f2b62d19a13f4222`. The JAR declares NeoForge `[21.1.178,)` and Minecraft `[1.21.1]`.
- Use only one active minimap JAR. Move the previous Ember's Atlas JAR out of the unified mods directory before starting the same existing singleplayer instance. Retain the old map cache and markers; these are not converted or deleted.
- This dependency is not part of Godone's own source and must be obtained from its upstream release. Do not commit the binary, any world save, or waypoint files.
