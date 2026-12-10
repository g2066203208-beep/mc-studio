# 天堂返程 · 无缝实现对照与实测

## 一手对照
- [Immersive Portals 实现说明](https://qouteall.fun/immptl/wiki/Implementation-Details)：同时保留多个客户端世界；按可见性逐步流式加载；维度数据包携带世界归属；绘制每帧前切换相机侧世界；对传送门内容用模板或独立帧缓冲裁剪。天堂不照搬网络协议、模组或递归引擎。
- [1.21 原项目 MyGameRenderer](https://github.com/iPortalTeam/ImmersivePortalsMod/blob/1.21/src/main/java/qouteall/imm_ptl/core/render/MyGameRenderer.java)：目标世界的渲染器、粒子和级别上下文独立。
- [BetterPortals 原项目](https://github.com/Johni0702/BetterPortals)：旧版可见且无载入界面方案，仅作历史对照，不引入依赖。
- [NeoForge CE 渲染管线文档](https://github.com/UpperMoon0/ImmersivePortals/blob/main/docs/renderer-backends.md)：Iris/阴影/透明材质、区块编译、Flywheel 各自独立实测，不把普通渲染路径推广为光影已兼容。Sable 需完整验证船体、乘员和动作状态。

## 独立实现
沿用已有自研 ScenePackets/SceneClient：天堂下落边界前渐进发送 2×2 真实目标区块与光照。只为上层空气落点追加每列地表附近最多三段网格，不发整片世界。原自动返程由服务器处理，预加载失败不拦返程，不查阵营，不放物理门，不把旧世界截图当新世界。当前实验开关：`-Drealwalkers.heaven.prewarmReturn=true -Dnativecloud.detachedAdoptTest=true`，尚未默认启用。

## 实测
HaloQA 同一实例、关闭光影、位置 X=31.5/Z=-24.5。天堂内向客户端发送 4 个主世界实区块，提前创建了独立世界和 23 层真实地形网格。下落穿越现有边界后服务器回主世界 Y=322 并保留速度约 −1.0584；客户端使用准备好的世界，在首个符合条件的主世界渲染帧提交了 23 层预建地形。日志：`HEAVEN_WARM streamed four actual Overworld chunks`、`NATIVE_SCENE reused detached world`、`NATIVE_SCENE submitted 23 prebuilt destination layers on first eligible render`。

不把日志等同于无黑屏：仍需逐帧视频、开 Complementary、冷区快速下落、返程性能、Y=319 远离原点的整片天空玻璃、Sable 完整跨界。
