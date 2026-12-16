# Godone 客户端车辆与玩家资源包检查点（2026-12-16）

Minecraft 1.21.1 / NeoForge 21.1.268。两个车辆模组已在现有 Godone 超平坦存档确认同机进入；未验上路。
此检查点只备份安装文件，不包含存档，不替换既有文件。第三方二进制不在公开仓库重新分发。

| 相对 `game/run/` 路径 | 官方版本 | SHA-256 |
|---|---|---|
| `mods/trotting_wagons-21.0.2.jar` | [发布页](https://www.curseforge.com/minecraft/mc-mods/trotting-wagons/files/7659858) · [原包](https://mediafilez.forgecdn.net/files/7659/858/trotting_wagons-21.0.2.jar) | `5a09aca4cd34b7bcb732d9f751d94fac8d899fb830af50d1ebd41e0c7a9d9d9c` |
| `mods/astikorcartsredux-1.2.4.jar` | [发布页](https://www.curseforge.com/minecraft/mc-mods/astikor-carts-redux/files/8590778) · [原包](https://mediafilez.forgecdn.net/files/8590/778/astikorcartsredux-1.2.4.jar) | `eb03ea0c246df3d465e7a7634e283c80489df91399075191f815f1b954a5e3fe` |
| `mods/geckolib-neoforge-1.21.1-4.8.jar` | [发布页](https://www.curseforge.com/minecraft/mc-mods/geckolib/files/7009924) · [原包](https://mediafilez.forgecdn.net/files/7009/924/geckolib-neoforge-1.21.1-4.8.jar) | `01e829165d8d1fc70461809acb48976c020c0e956e263dd98c24dc7e5e6af436` |
| `resourcepacks/FA+Player-v1.1.zip` | [发布页](https://www.curseforge.com/minecraft/texture-packs/fa-player-extension/files/8245230) · [原包](https://mediafilez.forgecdn.net/files/8245/230/FA%2BPlayer-v1.1.zip) | `9ee3ae5b2fe5cd980e4041429dc66d88243f5f2420e2814e5361c746ad937f33` |

将对应文件放进同一个客户端的 mods/ 和 resourcepacks/，不要保留同一模组的两份版本。
保留 Fresh Animations、FA+Details；启用 Player Extension，停用并移除 Eyeless Fresh Moves。
用 `sha256sum -c SHA256SUMS` 在解包目录核验后再安装。
