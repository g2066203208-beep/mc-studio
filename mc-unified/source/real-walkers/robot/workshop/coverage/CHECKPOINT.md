# Create 6.0.10 × 机器人：机体兼容验收基线

范围：Minecraft 1.21.1 / NeoForge，当前测试实例的 Create 基础 JAR（不含 Aeronautics、Connected、Diesel Generators 等扩展）。

在项目根目录运行，只读 JAR、不启动游戏：

```bash
python3 mc-unified/source/real-walkers/robot/workshop/coverage/inventory.py \
  mc-unified/instance/mods/create-1.21.1-6.0.10.jar > /tmp/create-robot-coverage.csv
```

**643 个去重的 `create:` 候选方块 ID**：blockstate 和英文方块名称各 643 个，集合完全相同。CSV 每个 ID 一行（颜色、材质变体也是不同 ID），记录 blockstate 引用模型数及 JAR 内可匹配的 Create 模型数；模型路径、模型部件、单独物品不另计为方块。可选 `--javap /path/to/javap` 核对 `AllBlocks.class`：187 个 ID 也是直接可见的字面量，其余 456 个未匹配字面量，不意味着没有注册。**最终总表仍要用同一测试实例运行时的方块注册表交叉核验**，检查仅服务端注册、动态注册、非玩家可安装的内部组件等。

### 实际已观察

此前脚钻实机记录：机体钻头朝下，断动力时石头未破；接 Create 原生 Creative Motor（-16 RPM）时钻破接触的脚下石头。此单例不代表六向实机、移动、压力超载、权限、多钻头或其他方块通过。此次只核验资产和清单，不再启动游戏或动存档。初次清点中除钻头之外的 642 个方块未做独立验收；后续东向证据见下。

| 优先 | 分类 | 候选数 | 验收台架 |
|---|---|---:|---|
| P0 | 动力源 | 23 | 曲柄、轮、水/蒸汽/风的真实输入；启停、转速、应力输出。测试脚钻的马达只作本例的已观察输入，不算所有动力源通过 |
| P0 | 传动 | 20 | 轴、齿轮、变速等；传动方向、传动比、超载、拆除断路；机体转身不串路 |
| P0 | 加工 | 16 | 钻头六向与移动；锯、风扇、压机等有料/没料、配方/掉落、断动力、空间不足 |
| P1 | 物流 | 66 | 手臂作为独立第三只手；物品、液体、包裹分组测试；方向、库存满、冲突、重载持久化，不复制或吞物 |
| P1 | 运动/构装 | 62 | 轴承、活塞、滑轨、列车部件等；末端位置、真实碰撞、伸缩后回零、移动状态、防脱落 |
| P1 | 信号/仪表 | 34 | 红石输入、传感与显示输出；机体局部朝向、边沿触发、断连与重载 |
| P2 | 实用组件 | 13 | 独立记录各部件预期用途；检查独有状态、依赖，适用的自然触发与持久化 |
| P2 | 建材/装饰 | 401 | 放入、旋转、渲染、碰撞和保存；分功能验证门、窗、活板门、水浸、攀爬、材质与铜氧化；所有 ID 做逐一装配冒烟 |
| P2 | 内部组件 | 8 | 与父方块一起验证生成、回收与残留；不把不应独装的生成物暴露成积木 |
| — | 未分类 | 0 | 分类只是验收路由；更新 JAR 时任何未匹配项留在 CSV 中，不能跳过 |

共用回归：原版装卸/转向保留，不恢复对身体内方块的通用右键交互；专用控制另立测试。效果服端判定，脱离/卸载不残留；每类实现、实测与证据分开记，模块通过后单独保存。不要把方块能显示或编译通过记成可运行。

### 当前测试实例的机械扩展资源清单

```bash
python3 mc-unified/source/real-walkers/robot/workshop/coverage/addon_inventory.py \
  mc-unified/instance/mods > /tmp/create-addon-robot-coverage.csv
```

另有 **392 个**去重扩展候选 ID：Create Connected 109、Create Diesel Generators 65、Power Grid 77；Aeronautics 组合包内的 Aeronautics 43、Offroad 3、Simulated 95。每项均有封装后的 blockstate 与英文键证据。Sable 本身未在扫描范围的命名空间提供这两类候选，它是需要单独验证的机体物理基础，而非据此判为不相关。扩展的动力源、传动和物理行为需和基础版分开验收，不以安装成功或基础版通过类推。

### 2026-12-10 第二项实机：右臂向东，原版动力通过原版轴

`RobotDrillHorizontalQA.java` 是只应注入 QA 构建的固定台架。复制现有 HaloQA 存档到同一实例下的 RobotHorizontalQA（变量检查和 JVM 属性防止它在普通世界运行），以 `-Drealwalkers.robot.drill=true -Drealwalkers.robot.drillHorizontalQA=true -Drealwalkers.robot.drillTrace=true` 启动。取原来不用的机体槽：右臂机钻、右侧躯干轴、左侧躯干原生 Creative Motor；三者在实体的工作间内连续相接，不用给钻头直接造转速。

**通过：** 断动力时石头不动且轴 0 RPM；给动力后马达、轴、钻头均为 16 RPM，正东侧接触石块破碎，紧邻上方对照石块不变，服务器 `FINAL passed=true`。该测试是静止、朝向为东的特定机体台架，既不是安装 UI 测试，也不覆盖转身/行走、不同负荷或扩展件。临时存档已移除，原模组 JAR 已恢复。原始日志保留在测试实例，不随本仓库公开。
