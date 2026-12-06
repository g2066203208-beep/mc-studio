# AeroWorld 建筑工坊
网页独立运行，非远程串流。入口 `viewer/aero-world/builder.html`，沿用 AeroWorld 的原始 JAR 静态模型解析器。地块 64³，五阶段住宅施工、暂停、速度、轨道视角、逐块编辑、楼层剖视、撤销重做、浏览器存档、JSON 及 MC 1.21.1 数据包导出。
原版资源缺失时以线框标记，不使用伪造纹理。导入原版及整合包 JAR 或私有资源 ZIP；可从完整锁定实例运行 `projects/instance-cloud-20261206/tooling/export-browser-assets.py --instance /path/instance --vanilla-jar /path/1.21.1.jar --out /path/private-assets`，先核对 45 个外层 Mod SHA-256，提取原版和内嵌资源。不要把未经授权的原版/Mod 素材提交到公开仓库。当前浏览器解析仅支持常见静态模型，特殊渲染、动态动画、Create 传动和 Sable 物理尚未移植。资源需要本地选择，尚未自动同步或持久缓存。施工动画为版本化预设方案，不是在线 AI 实时联机同步。
数据包仅包含 setblock 指令；需在独立 Minecraft 测试世界从空地执行，未包含方块实体 NBT、原版碰撞验证或自动清除整个区域。网页测试与真实 Minecraft 导入验收分别记录。
