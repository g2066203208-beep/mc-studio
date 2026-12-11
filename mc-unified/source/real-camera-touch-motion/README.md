# Real Camera × Touch’n Motion 联动

这是我们自己的相机与动作桥接模组，预留独立客户端模组 ID `rc_motion_minimal`；不含 NPC 本体。源码版本沿用 1.6.7。Real Camera、Touch’n Motion、EMF/ETF 及 Fresh Animations 是第三方依赖，不是本仓库的第三个自研模组，也不随源码重新分发。

## 独立编译

目标为 Minecraft 1.21.1、NeoForge 21.1.268、JDK 21。使用 Gradle 9.2.1。把 `build.gradle` 中锁定版本的上游依赖放进本地目录，再运行：

```sh
gradle -PmodDependenciesDir=/path/to/mods compileJava processResources check
```

编译和检查不需要 NPC 工程，不生成 JAR 或 ZIP。需要在 NPC 的开发客户端验证联动时，从 NPC 源码根目录给已有启动命令加上 `-PcameraBridgeSourceDir=../real-camera-touch-motion`；不要同时加载旧版 `rc_motion_minimal` JAR。真人走跳、手持物品、切视角等仍按实机结果验收，编译通过不算实机通过。
