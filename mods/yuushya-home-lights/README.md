# Yuushya Home Lights

NeoForge add-on for Minecraft **1.21.1** (Java 21; tested target NeoForge **21.1.268**) and Yuushya Townscape **2.2.3**. Install the same add-on on both client and any dedicated server; continue using Yuushya's original items to place lamps. Empty-main-hand right-click turns a supported lamp off, then on. No switches, wiring, commands or hidden light blocks are used.

Supported Yuushya IDs: `modern_lamp_0`, `modern_lamp_1`, `modern_lamp_2`, `modern_lamp_ceiling`, `round_ceiling_lamp`, `gothic_ceiling_lamp`, `desk_lamp_0`, `desk_lamp_1`, `desk_lamp_2`. Other blocks are not intercepted. The fluorescent variants are intentionally excluded because they have extra form states.

Yuushya 2.2.3 registers these originals at a fixed light level of 15. Turning one off swaps to a zero-emission companion block state in the same position. That state is saved normally, preserves facing and waterlogging, uses Yuushya's existing model and outline/collision, and drops the original item. Turning it back on restores the original block state. Shader/resource-pack effects can still affect the appearance of the unlit fixture independently of the Minecraft block light. No upstream textures, geometry or JARs are bundled.

To uninstall, turn all switched-off lights back on and back up the save first: worlds containing unlit companion blocks require this add-on. Original lit lamp states and untouched Yuushya blocks do not depend on it.

## Build and test
- Java 21: `./gradlew build` (Gradle 9.2.1).
- For the native integration test, put the unmodified official Yuushya 2.2.3 and Architectury 13.0.12 for NeoForge JARs in ignored `runtime-mods/`, and accept the Minecraft EULA for the disposable test directory. Run `./gradlew runGameTestServer`.
- The integration test clicks an original ceiling lamp with and without a held item, checks exact state/orientation restoration, and measures column block-light propagation before / after / after turning back on.
