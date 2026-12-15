## NPC player-style compatibility (NeoForge 1.21.1)

Register the optional mixin in the runtime's `META-INF/neoforge.mods.toml`:

```toml
[[mixins]]
config="godone-npc-compat.mixins.json"
```

Curios 9.6.1: Godone road NPCs inherit the loaded player slot definitions and validators; their inventory and UUID remain independent. The Curios renderer is added when present, and the NPC is not registered as a connected player. New player-only slot definitions need no matching Godone entry. Named custom mod effects that require a real player/network/UI are not blanket-compatible.

The Godone female appearance uses the entity's own existing skin UVs and saved appearance choice, not skin-based gender guesses. Its movement layer is native to Godone; Wildfire's global disable-rendering option is honored. Standard chest equipment wins over the shape layer. Every existing Godone humanoid profile resolves to an explicit sex automatically, with the same original skin. The four current presets are Kai/Steve (male) and Noor/Zuri (female); these are Godone-authored presets, not an inference from skin pixels. An admin can optionally override via `/godone_npc_appearance <entity> female|male|auto` (permission level 2). This is not the Wildfire player menu on an NPC.

Validated in a single-player client: an added player-only slot appeared on the NPC; Create goggles validated, synced, and rendered on the NPC. The native shape layer used the original skin texture and was suppressed upon equipping a vanilla iron chestplate in a separate short test. Test structures, world data and external assets are not included.
