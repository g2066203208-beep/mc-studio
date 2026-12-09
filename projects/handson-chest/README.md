# MC Studio Hands-On Chest
Alpha, Minecraft 1.21.1, NeoForge 21.1.268, Java 21. Original MIT-licensed extension using the public Diegesis API (beta.22, CurseForge file 10047866). No upstream code or proprietary binaries vendored.
## Scope
Single vanilla chest only. Native chest renderer and server-driven lid animation; original textures and resource packs. The 27 slots are represented by physical item models on a three-row, nine-column plane above the chest base. This is a first implementation, not yet a hollow interior or free-placement physics. Double chests and sneak-use fall back to vanilla. The server owns menu, permissions, persistence, reach, all item movement and closure.
## Verification
The workflow builds and starts a real NeoForge server and client with a virtual X display, sets up a chest over RCON, and records the actual window. A failed run is not an acceptance. Review video for camera motion, slot layout, native lid, clipping, and escape. No simulated render is accepted. Manual follow-up: all 27 slots, full inventory, split, shift transfer, disconnect, two players, resource packs, blocked chest, and reload.
## References
- https://github.com/Pocky-l/diegesis — camera, projection, scene picking and native menu architecture.
- https://github.com/Pocky-l/handson-vanilla — menu-backed stations.
- https://www.curseforge.com/minecraft/mc-mods/diegesis/files/10047866 — exact binary dependency.
