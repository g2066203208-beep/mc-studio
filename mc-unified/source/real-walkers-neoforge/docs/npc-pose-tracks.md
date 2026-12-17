# Godone NPC 分部动作

七条独立轨道：head、face、body、right_arm、left_arm、right_leg、left_leg。各轨可选动作、情绪、节奏，及可选延迟（0–80 游戏刻）。为 NPC 编排的内容储存在 NPC 数据里，编排本身不会自动循环。用游戏管理员权限调试。

- `/godonepose <NPC> set head agree friendly 2 0`
- `/godonepose <NPC> set left_arm beckon friendly 3 8`
- `/godonepose <NPC> set face listen calm 5 0`
- `/godonepose <NPC> play`（同步启动各轨）
- `/godonepose <NPC> clear`（清空编排并恢复场景动画）

NPC 参数支持单个实体 UUID 或只命中一个 NPC 的选择器，动作和轨道可按 Tab 补全。行走的原版腿部动画、使用物品的手、攻击挥动的手、骑乘以及原生眨眼都有优先级，不会为了混搭覆盖。腿部轨道主要用于站姿重心、伸展和动作收势。
