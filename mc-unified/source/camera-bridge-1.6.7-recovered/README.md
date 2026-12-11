# Real Camera × Touch'n Motion 联动 1.6.7
这里是本项目自编联动层的恢复源码，不是 Fresh Animations、Real Camera、EMF/ETF 或 Touch'n Motion 上游源码。恢复版保留独立的 NeoForge mod ID `rc_motion_minimal`。不打包、不修改旧 JAR；用 NeoForge ModDevGradle 加载 Java 编译目录和资源目录。

在 `mc-unified/source/real-walkers-neoforge` 中运行（JDK 21）：
```sh
gradle -PmodDependenciesDir=/path/to/mods -PcameraBridgeSourceDir=../camera-bridge-1.6.7-recovered compileCameraBridgeJava processCameraBridgeResources
gradle -I qa/source-client.init.gradle -PmodDependenciesDir=/path/to/mods -PcameraBridgeSourceDir=../camera-bridge-1.6.7-recovered runClient
```

第二条命令的开发客户端 `live-qa/mods` 需要脚本准备好同版第三方运行依赖，不得同时加载旧的 `rc_motion_minimal` JAR。资源包通过游戏配置将 Fresh Animations 基础包放下、FA Details 放上；不自动装 FA Player。FA Details 不是给任意 NPC 自动提供专用玩家模型的插件，联动功能还须分别实测。
