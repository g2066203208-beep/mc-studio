# 春明城半砖实机验收

使用已有的 spring city 单人验收存档和 Java / NeoForge 客户端。将本目录的 CityMenuCapture.java 作为客户端验收源接入；不要接入生产打包。测试玩家依次到达各个观测站，等待正常加载，按领地布局对 504 个地块去重。不改变生成器规则，不放置或移除方块；只进入已有测试存档。相邻区块未就绪时跳过并留待后续工位，因此边缘半砖也只有在四邻可读时才计入。用最终 `GODONE_SLAB_TOWN_RESULT` 判断覆盖率。

2026-12-19 北京时间，MC 1.21.1 / NeoForge 21.1.268，Godone 源码 `e96267e`：
```
GODONE_SLAB_FIXTURES pass=8
GODONE_SLAB_TOWN_RESULT planned=504 chunks=504 slabs=557 fixture=0 contact=0 seam=0
BUILD SUCCESSFUL
```

这是现有春明城验收档的实机扫描，不是对其他城市、玩家私有存档或主观外观的合格承诺。半砖碰撞面的错位检查不能替代面向美术意图的截图审阅。
