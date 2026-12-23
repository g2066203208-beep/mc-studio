# V131 黑长直后发（可编辑）

Blender 5.3.1。保留 V128 的长直发轮廓，V131 仅增加每束宽度微差、沿发束的油画明暗。后脑为原头皮上的原生 Hair Curves + 活 Geometry Nodes，无另建发帽；鬓角和刘海另行处理。源头部模型是 V46。

- 原始完整版保留；此便携 .blend 去除隐藏参考和无关对象，并将 4096px 遮罩以 1024px 16 位 PNG 打包。相同相机实渲逐像素完全相同（MAE=0）。
- 便携文件 SHA-256: 8739bdca3eba5c7e1cc55cacbe3b1b0999edc6cf49d4efc248f13cbb9c42e46a
- 初始发束数 136；V131 生成 6,054 面。未经游戏端导入验证，不是最终游戏资产。
- 源几何节点、笔触材质来自 Blender Studio OVERGROWN (CC BY)，已调整导向、密度、宽度、颜色及 UV 和法线连接。官方 demo: https://download.blender.org/demo/splash/blender-5.3-splash.blend ; https://studio.blender.org/blog/blender-5-3-splash-screen-study/ 。
- 浣熊面/体/耳/爪的重建验证：27,444 根引导曲线、1,509,420 个四边面，逐点及自定义法线误差为零。非作者未公开的原始梳毛流程。
