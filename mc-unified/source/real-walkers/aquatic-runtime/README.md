# 水族第三阶原稿、第四阶与第六阶修订外观
在 NeoForge 1.21.1 的 Real Walkers 客户端预览选定外观。这是单独的客户端 JAR；不改变正式种族、等级、技能、服务器状态或玩家皮肤。

- `/aquaticlook mantis_shrimp`：螳螂虾
- `/aquaticlook pistol_shrimp`：枪虾
- `/aquaticlook eel`：电鳗
- `/aquaticlook starfish`：海星（第四阶修订）
- `/aquaticlook axolotl`：美西螈（第四阶修订）
- `/aquaticlook jellyfish`：灯塔水母（第四阶修订）
- `/aquaticlook whale`：大鲸
- `/aquaticlook octopus`：大章鱼
- `/aquaticlook orca`：虎鲸
- `/aquaticlook off`：恢复无配件
- 按 F5 切第三人称看全身；第六阶外观在第一人称不盖住视野，仅本机自己的玩家显示该预览。按当前 Steve 宽臂／Alex 细臂皮肤模型选原稿配件，重启客户端结束预览。

## 构建与来源
用 `mc-unified/bin/build-aquatic.sh` 构建（不会改动正在用的模组包），关闭游戏后将生成的 JAR 放到 Real Walkers 所在的 `mods` 目录。开发构建适用于现有 Minecraft 1.21.1 + NeoForge 21.1.268。

`export_original.py` 从确认稿 `deliverables/aquatic-t3/Real-Walkers-Aquatic-Tier03-Offense.blend` 及四阶修订稿 `deliverables/aquatic-t4-remake/Real-Walkers-Aquatic-Tier04-Recovery.blend`、六阶修订稿 `deliverables/aquatic-t6-spot/Real-Walkers-Aquatic-Tier06-Colossi.blend` 导出。二进制旁边的 JSON 记录原稿哈希、颜色与网格统计。导出的是实际 Blender 一像素配件网格、材料颜色和原四边面；没有导出或替换 Steve/Alex 底模、脸或皮肤。头罩跟头部，钳和短锤跟各自手臂，外鳃和挂在头上的饰品随头转，其余跟躯干。

六阶网格只在第三人称世界角色层绘制，不进入第一人称手部和视野。实测时在同一位置用 F5 来回切换，并用 off 检查恢复。
