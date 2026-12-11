# 航空学：沿旋转接缝漫游

## 要实现的体验
两个原生维度继续单独运行、保留自己的天空与光影。接缝面由水平逐步转到竖直、
倒置、继续回转，与驾驶镜头和重力分开。大型航空学载具能沿缝移动、停留或倒车；
其两侧看得见、能碰撞、能与实际世界交互，船上货物、非玩家生物和乘客只有一个权威状态。
不是转相机冒充转接缝，也不是预录画面或停住模拟。

## 技术参考和取舍
- [Immersive Portals 实现文档](https://qouteall.fun/immptl/wiki/Implementation-Details.html)：
  独立的维度渲染环境、裁剪平面、真正跨界的两份碰撞约束。实现应按同一帧平面裁剪两侧，
  约束映回同一个船体，不能各自推动一艘复制船。
- [NeoForge 1.21.1 主维护者的渲染兼容说明](https://github.com/UpperMoon0/ImmersivePortals/blob/main/docs/renderer-backends.md)：
  Sodium、Iris 阴影和半透明阶段必须分别保存并恢复各自状态。这里参考设计，不把第三方兼容范围当成本项目成绩。
- [Insomniac GDC：Shifts and Rifts](https://www.gdcvault.com/play/1027872/Shifts-and-Rifts-Dimensional-Tech)：
  参考渲染和 I/O 并行筹备的思路，沿前进区域分批预加载、可见部分优先。不把预加载冒充实际渲染。
- [Hazelight 的 Split Fiction 技术访谈](https://www.unrealengine.com/developer-interviews/sci-fi-and-fantasy-worlds-collide-in-ue5-powered-co-op-adventure-split-fiction)：
  参考双世界如何配合玩法，不推断其使用了相同的裁剪或物理方案。

## 当前
`RotatingSeam` 提供一个时钟驱动的正交接缝平面（含水平、竖直、倒置）、成对锚点、精确盒单元
平面裁剪及尾部交接约束。12,001 次离线移动采样约等于十分钟游戏刻，**不是实机录像或性能测试**。
固定平面 R47 是现有船体停车回归，和新旋转渲染不是同一个验收。

## 接入与验收
1. 从游戏服务端同步一份锚点与时钟，客户端内插同一平面；接入两侧可见区块，先单层 stencil
   与精确裁剪，同一视角深度测试覆盖真实的地形、船体、实体、液体和云。
2. 保持 Sable 一艘船，实时裁剪两侧碰撞，单一求解器归并，按世界所有权路由放置/交互。
   不能让转动本身自动传人、清掉所踩甲板或改变重力；完全脱离才交接。窗口预热与回收按占用，
   不能因短超时突然卸掉一半。
3. 固定 Minecraft/NeoForge、Sable、Sodium/Iris、Complementary 版本。开关光影分别验接缝的
   两侧阴影、水与玻璃、远景、粒子、实际交互，并记录帧间隔 P95/P99、最慢帧、1% low
   和内存曲线。不能把软件渲染的成绩外推到硬件，也不声称所有光影包通用。
4. 最终录满连续十分钟：大型航空学船沿缝驾驶、停留后踏步/操作、重复全圈旋转、
   进两边后返回。不剪掉失败、不循环画面。轮到接缝处依旧能同时见两个世界、保持真实碰撞，
   不掉人货、不读条、不异常闪帧或镜头跳位；光照天然不同不作为失败。
