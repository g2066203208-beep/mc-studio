# ONE GOD — 奥术派 Hands-on 四阶原生施法实验 v0.1
基线：Real Walkers 无缝天堂 qa/heaven-source-only-r38，Minecraft 1.21.1 / NeoForge 21.1.268 / Java 21。原有 ID 和存档不变。
- 竖轴六元素 火水风土光暗；横轴五符文 投射/护盾/连锁/领域/爆发。右键打开十字选择，点击两轴各一项（也可方向键），右键或 Enter 确认；左键触发服务端 12 tick 蓄力、释放、12 tick 恢复。
- 使用原版 PlayerRenderer 渲染实际双臂和玩家皮肤，不画替代手臂。不带物品时的第四阶实验，较低阶的媒介/魔药课程尚未接入。
- 服务器校验显式 QA 标志、创造模式、双手空、元素/符文索引、魔力与冷却；此实验不修改玩家正式血统或阵营。粒子与效果在服务端执行。
- 单独的原生 QA 工程直接编译同三份 arcane Java 源码；不加载旧 Real Walkers JAR，不声称整个原有模组通过。当前只测试施法交互/动画；第六阶领域的持续规则、媒介、魔药、升阶、联机复验等尚未实现。这里 FIELD 是瞬时范围效果，不是六阶持续领域。
- 全量源工程启动：沿用 QA.md 的依赖与 runClient 方式，另需为本地测试 JVM 传入 -Donegod.arcane.qa=true（服务端/单人集成服务端）。不在正式存档开启此标志。
- 证据：以 Actions 的实际 X11 录屏、服务端 ARCANE_START/ARCANE_RELEASE、客户端 ARCANE_NATIVE_HAND_RENDER 为准；在编译和运行完成前不标为通过。