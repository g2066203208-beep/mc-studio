# Godone | NeoForge 源码工程

> [两个自研工程的统一入口](../README.md) · 相机联动请前往 [Real Camera × Touch’n Motion](../real-camera-touch-motion/README.md)。

Minecraft 1.21.1 · Java 21 · NeoForge 21.1.268 · ModDevGradle 2.0.148。
本工程只维护源文件和测试；Gradle 禁用归档任务。不修改、引入或交付旧 Real Walkers JAR。

## 名称和兼容边界

正式显示名为 **Godone**。为保留存档、实体、物品和依赖引用，现阶段显示名更新，注册 ID 仍为 `realwalkers`，不移除旧命名空间。视野/相机兼容作为可选独立模组维护；城市、阵营、NPC 与交通规则属于 Godone。

双马篷车二挡目标最高 8 格/秒，并限制在两匹马中较慢者单骑速度的九成；一挡、原生碰撞与转向保持不变，不假定货重减速。Trotting Wagons 兼容是可选功能，先保持关闭；用原档完成原速录像后，才启用 `-Dgodone.conestogaSpeedCompat=true` 实测。

## 来源

- 当前 0.11.27 可运行底座保留为独立回归参考，SHA-256 为
  `0bd341db19bfac6f7aedf6520cc521c525828c7c0d80c6b12221eac24ddae41c`。
  **不是本工程的编译依赖。**
- 核心中未找到原始文件的部分由这套自有产物恢复，修复泛型、Mixin 类型和依赖后重新编译；作者保留的共享属性、背包、箱子 API 和适配代码直接合入。恢复的文件不冒称原始提交。
- 早期 `reme_studio` NPC 是另一套工程；本项目保持 `realwalkers` ID，不拿早期工程替代现在的实体。
- MIT 适用于本目录内由项目拥有权利的代码和文档，不扩及 Minecraft 或任何第三方模组。第三方依赖由用户从其上游按版本准备。未核实来源的历史二进制图像/模型不入库，历史完整视觉与仅源码运行不等价。

## 源码核验

安装 Java 21、Gradle 9.2.1 与 Python 3。在本目录执行：

```sh
gradle --no-daemon -PmodDependenciesDir=/path/to/mods clean check
```

`mods` 使用 `build.gradle` 中明确列版本的第三方依赖；不要放入 Real Walkers JAR 作为编译依赖。清单中的依赖仅供编译，代码无需借用旧 Mod 的 class。项目只核验源码：编译 NPC、本体、客户端与兼容层，执行共享属性、物品守恒和星墨灵的规则检查；不会执行分发打包。[实机启动说明与逐项验收](QA.md)包含从编译目录启动的方法，以及 NPC 箱子、天使和星墨灵的验证范围。原有正式实例及存档不变。

## GitHub 纪律

每轮记录固定提交、明确依赖、源文件修改和单独的通过/失败证据。源级检查通过不能代替实机。当前恢复范围含旧底座可恢复的 Java 逻辑；未审计二进制美术和未复验功能另列，不称完整游戏发布。
