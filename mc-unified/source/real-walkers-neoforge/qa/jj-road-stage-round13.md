# JJ 第十三轮：分段读取实地路面

- Minecraft 1.21.1 / NeoForge 21.1.268；JJThunder To The Max 0.4.0，既有 QA 世界 seed 162601。源码 `978a4d9a98db1a6a3221430bd9d3b14ab4e87c90` 直接 runClient，无自制 Mod 二进制。
- 固定首尾 X−136/Y1174/Z456 与 X−112/Y1186/Z456。先后采集槽 1、3，故意留缺中间区块 (−8,28)；solve 实机拒绝 2/3。补第 2 槽后 solve 得 32 步。
- 同位置随后跑旧的一次性 /nationroadcheck local 24。逐格对比两个日志输出：33 个点的 X/Y/Z 与顺序全部相同。
- 录像 44.166667 秒，持续记录，960×540；实机的既存 QA 信使在背景通勤，无新增 NPC。未开光影。只验三次调用，各区块本轮都已加载；尚未证明玩家移出加载距离后续采、跨区域道路登记、自动铺路或两座国家首都联通。
- 命令只读、不申请区块票、不放置方块；采样和求解不与旧命令叠加。仅 QA 开关启用，操作员、维度和同一走廊绑定。物理保护包括干燥、可站立、头部空间和一步高差。
- QA 正常保存全维度；正式 AeronauticsDev level.dat 哈希前后相同。未提交任何存档、原始日志或第三方资产。

## 复现顺序

```
/execute positioned -136 1174 456 run nationroadstage begin local 24
/nationroadstage sample 1 1
/nationroadstage sample 3 1
/nationroadstage solve
/nationroadstage sample 2 1
/nationroadstage solve
/execute positioned -136 1174 456 run nationroadcheck local 24
```

等每次命令返回完成，再发下一条。
