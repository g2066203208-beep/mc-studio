# Real Camera 原生 Touch’n Motion 联动

Minecraft 1.21.1 / NeoForge 客户端附加模组。搭配 Real Camera 0.7.8-beta、Touch’n Motion 1.0.5、EMF Compat Core 2.4.0、EMF/ETF 和 **Fresh Animations: Player Extension**。这是独立的新实现；不要和之前会重画身体的联动补丁或防穿模二次补丁叠装。

将 JAR 放入 `mods` 后启动游戏，Real Camera 需要处在其自身的第一人称绑定模式。这个模组不替你启用 Real Camera 或资源包，也不改任何设置。使用 Fresh Moves 的玩家模型不会自动换成 Player Extension。

只让 Touch’n Motion 的原动作进入 Real Camera 自己的第一人称身体渲染。镜头位置、渲染调用、身体网格、深度筛选、顶点及第三方 JAR 保持原样。修复的是两个接口问题：隐形绑定取样不抢动作求解，原生可见通道的动作求解拿到正确的世界坐标。
