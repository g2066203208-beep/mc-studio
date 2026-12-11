# NPC and player capability parity
The actual NPC remains a real server-owned LivingEntity. A player-shaped render proxy is not an account or an inventory and must never own gameplay state. Prefer the same native API for both. Use an explicit adapter where an external mod only accepts `Player`; do not give NPCs operator or creative privileges, and don't copy a player's current items, effects or permissions.

| Lane | Required evidence |
| --- | --- |
| Attributes | NPC retains its authored defaults for overlapping attributes, receives missing player-registered types and base values, and applies its own equipment modifiers exactly once. Check save/reload and unload. Distinguish registry-level attributes from mods that attach dynamic state specifically to players. |
| Curios accessories | Give the real Walker entity the same relevant slot configuration in the test pack. Verify an NPC can equip a visible native accessory, the real modifier applies and reverts, and client renders it on walking and custom race poses. Never mount the player's actual inventory on the render proxy. |
| Animation | Check standard mesh and custom-race mesh separately. Preserve the selected NPC skin, accessory transforms and Better Combat priority. Test walk, step adjustment, tool-hand, use and weapon swing without doubled channels. Resource packs without actor model assets cannot get automatic parity by being enabled. |
| Workstations | Pick the station by registered block id, reserve it briefly, approach it within NPC reach and line of sight, then dispatch the real tool/station interaction. Bind it to the NPC inventory; re-check local permissions, recipes, tool and materials before committing. Never bypass the mod's recipe, durability, heat or workshop checks. |

## Farmer's Delight first acceptance cases
1. [Cutting board](https://github.com/vectorwing/FarmersDelight/blob/1.21/src/main/java/vectorwing/farmersdelight/common/block/entity/CuttingBoardBlockEntity.java): real ingredient and knife, consume ingredient once, durability follows native outcome, capture actual recipe items. Wrong tool and player-owned protected station must not consume anything.
2. [Cooking pot](https://github.com/vectorwing/FarmersDelight/blob/1.21/src/main/java/vectorwing/farmersdelight/common/block/entity/CookingPotBlockEntity.java): actual listed recipe, native heat/time and serving container, no GUI-only automation or invented meals. Cold pot must not produce output.
3. [Stove](https://github.com/vectorwing/FarmersDelight/blob/1.21/changelog.md): put in real ingredients, respect available positions, let native stove advance and collect result; test an unlit stove, a full inventory, and interruption. 
4. [Curios slot handling](https://github.com/illusivesoulworks/docs/blob/main/versioned_docs/version-1.20.x/curios/inventory/basic-inventory.mdx): confirms capability model; verify actual version and slot sync on target Minecraft 1.21.1 separately.

These are acceptance cases, not completed Minecraft compatibility. Neither dependency was installed in the existing single-instance profile at the start of this check. Use only a reversible QA fixture until verified, add optional adapters with graceful absence, and extend one station or mod family at a time.
