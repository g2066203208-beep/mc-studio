# NPC 模型与动作联动检查

- FA Details 2.4.1 在唯一客户端的资源重载名单中，但包内没有 player、player_slim 或 walker 的 CEM。它不能给 Real Walkers 人形 NPC 自动补玩家模型。FA Player 按用户指示保持移除。
- Touch’n Motion 1.0.5 的 DrawnEntities.inWorld 接口经实际 JAR 核对仍存在。Real Walkers 有普通 NPC → WalkerPlayerView → PlayerRenderer 的路径及对应 mixin；Touch 的 EMF 钩子检测 Player，或受支持的马类，不会把普通自定义 Walker 直接当玩家。
- Real Walkers 渲染器的亡灵三到六阶、二阶白骨与决斗形态在普通玩家代理之前直接返回。Better Combat 原生的刺击、横扫和伤害已验过，但这不是 Touch 的脚底贴合或手部交互证据。
- 下一实现：保留种族轮廓和物品层，在独立的 NPC 渲染分支上共享 Touch 兼容姿势，不打开全局 FA Player；先核实 NPC 的世界位置与脚底采样，再实测上下台阶和手部交互。打斗时 Better Combat 保留攻击优先权，不叠覆盖。
