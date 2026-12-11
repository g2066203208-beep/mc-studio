# 40×40 天堂与航空学：只从源码运行的 QA 分支

基线是 `a7157a8efcddf4850aeed39bef9982211f422a38`。将此前 R37 试验的 66 个 Java 文件和两组 Mixin 声明与现有公开源码合并，不能据此宣称功能已恢复。默认公共分支不受影响。新增编译依赖是已有上游 Sable 2.0.6 及其声明附带的 Companion 1.6.0，旧 Real Walkers JAR 不在编译路径或模组目录。

- 先按本工程 `QA.md` 准备合法依赖，只把可回滚测试世界复制到 `live-qa/saves/SourceHeavenQA`。
- 用 `gradle -I qa/source-client.init.gradle -PmodDependenciesDir=/path/to/third-party-mods -PqaWorld=SourceHeavenQA -PqaWideHeaven=true runClient`。试验入口 Y224 不改正式云门 Y319。
- 在同一 QA 存档和独占客户端用 `qa/heaven-physical-view.sh` 测真实破口、步行接近、100 个目标区块、主世界云、实际登上 26×37 格载具、连续跨过。脚本需要在一次性 QA 存档中启用指令，并提供 `D` 输出路径、客户端 `DISPLAY`，以及把客户端控制台保存到 `D/live.log`。不能将脚本应用于正式存档。
- 录屏需验证口侧没切维时有清楚的真实地形与云，实际步行登船，船尾清线且玩家进入主世界后仍站稳；任何一次没有全部实际发生，都不能称完整无缝。另验光影和无玩家目的地的普通实体。

历史 R37 虽有真船、58 刻真实脚底接触及释放，船下降到约 Y128.3 后一直停在接缝附近，超时未见完整跨界。R38 是把这条路线迁到不封装模组的可复现源码入口，并不是行为修复或默认分支发布。
