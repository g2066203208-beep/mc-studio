# Fresh Animations and Touch'n Motion integration QA

Minecraft 1.21.1 / NeoForge 21.1.268. Install original third-party files
only in the independent test game directory; keep the official instance
and its world untouched. The source checkout does not contain the archives.

Resource pack order from low to high:

| Original resource pack | SHA-256 |
| --- | --- |
| `FreshAnimations_v1.11.1_1.20+.zip` | `b6118ad51a43321ffc083d86de9e5e2ba84250ef0c5890e48ae9ee2964bd1a9d` |
| `FA+Details-v2.4.1.zip` | `92a19f201d4a67ed80fb3df67aec430950d31d5c0e4d410847d5c1e0f564921c` |
| `FA+Player-v1.1.zip` | `9ee3ae5b2fe5cd980e4041429dc66d88243f5f2420e2814e5361c746ad937f33` |

Use [Fresh Animations](https://modrinth.com/resourcepack/fresh-animations),
[Details](https://www.curseforge.com/minecraft/texture-packs/fresh-animations-details),
and the creator's [Player Extension 1.1.0](https://modrinth.com/resourcepack/fa-player-extension/version/1.1.0).
Player Extension actually supplies both `player.jem` and `player_slim.jem`.
Details alone does not supply these players. Follow the authors' licenses; do not
publish copies in this repository.

[Touch'n Motion](https://www.curseforge.com/minecraft/mc-mods/touch-and-motion)
is `touch_n_motion_neoforge_1.21.1_1.0.5.jar` (SHA-256
`c17d3b7827e4c1f581d890c42dcef73901a17994006ce946908abe27ba3313b9`).
Use the installed 1.21.1 EMF, ETF and EMF Compat Core. Enable the resource
packs, check the resource manager actually loaded them, and check EMF's
player model lookup. Merely listing the mod in NeoForge isn't sufficient.
Use the local source camera bridge (not its built JAR) alongside Real Camera
for this integration. The base portal control without these components remains
a distinct result.

Acceptance: take an F5 recording of the test skin and a specific observable
Touch'n Motion movement on the approach, through the seam, and after a
return crossing with Complementary. Protect the character's skin and retain
ordinary input. Then validate each NPC rendering path independently; an
animation or skin check on the default player cannot certify custom NPCs.
