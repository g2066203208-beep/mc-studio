# AeroGarage 原生建筑工坊 v01

目标：在 Dot 的完整锁定实例（MC 1.21.1 / NeoForge 21.1.268 / Java 21 / 45 JAR / 63 Mod ID）真实建筑，不用网页假画面。独立测试世界重放原有 32×16×16 样板，再在 x50–73、y69–85、z−2–19 建造两层街区住宅。原建筑、私人世界、锁定配置及 Mod 不修改。

- `tooling/prepare.py`：版本化建筑方案、生成空白平坦测试世界、原版结构导入。
- `tooling/WorkshopDriver.java`：仅注入临时 aeroprobe 开发实例，实际集成服务端执行建造命令、逐个检查预期方块 ID、使用原版 StructureTemplate 从真实世界导出 NBT；不会额外注册 Mod ID，不修改原 aeroprobe 归档。
- `tooling/run.sh`：真实 Minecraft 窗口九阶段截图，等截图回执再推进；未进世界、方块不匹配或导出失败即失败。
- [Actions](../../.github/workflows/aerogarage-workshop.yml)：每次建筑方案推送触发，最长 45 分钟；亦可手工运行。证据为 30 天 artifact，不是长期服务器。后续版本在代码中延续方案、重放之前阶段并导出独立模板；可审查后将自己的结构 NBT 纳入项目长期保存。不要提交原玩家存档、第三方 JAR 或原始日志。

V01 是首轮施工候选，不代表已完成美术验收、可行走性测试、商店交互或光影验收。原样板仅导入结构，不恢复商店所有权或居民。实际截图及校验以 Actions 结果为准。后续先观察实拍，再细化结构、室内陈设、街道、店铺功能及真实行走。
