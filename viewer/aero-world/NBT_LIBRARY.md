# Minecraft 建筑蓝图库（2026-12-06）
用户明确要求 NBT 建筑展示网站，不要 AeroWorld 品牌、施工工具或机械控制面板。原 builder.html URL 保留为旧游戏菜单兼容入口，用户界面名称为「我的世界 · 建筑蓝图库」。
参考产品：
- https://schemstudio.com/explore — 目录、类别、成品封面、预览和文件格式。
- https://schemalook.com/preview — 浏览器真实 3D、层切、材料统计。
- https://schemat.io/view — 独立三维查看、视角和原文件下载。
- https://www.minecraftmaps.com/tools/structure-viewer — Java 结构模板 NBT。
- https://github.com/misode/deepslate — NBT 与 Minecraft WebGL 结构渲染技术参考。
- https://github.com/ewanhowell5195/minecraft-structure-viewer — 独立浏览器结构预览与资源加载。
本次没有复制上游网站代码或资产。三栋原有建筑生成标准 gzip Java structure NBT（DataVersion 3955, size, palette, blocks, entities）；CI 再读取实际 NBT 渲染商品图并检查状态往返。真实世界原有街区 NBT 原件复制且保留 27 个方块实体 NBT；附原实机前后对比图，不把其称为三维渲染图。详情解析真实 NBT 材料和尺寸；下载原件；独立3D viewer 使用原版 JAR（CDN下载失败则本地导入）及可选全整合包。静态模型渲染不执行 Mod Java、Create、Sable。原版资产不重新发布。原生游戏导入三栋程序化蓝图未实际通过游戏验证；街区商店需原工程归属初始化步骤。
