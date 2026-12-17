# v0.4 下一轮性能定位（只读建议）

依据：[最终 visual-review](visual-review.json)、[移动端记录](mobile-controls-report.json) 及当前 `render.js` / `world3d.js`。720×450、balanced 日景记录为 172 calls / 174,721 triangles / 223 ms；近景为 313 / 412,673 / 172 ms。这些是 **SwiftShader 不同帧的统计**；阴影是否刷新也未分账，不能据此断言提速或 GPU 瓶颈。

共同对照：同一机器/浏览器、种子 73013、同一状态和镜头、相同内部尺寸、固定画质（禁自动切档），分别固定 15:00 / 23:00；预热后每组连续采样 30 秒、重复三次，记录帧时 P50/P95、CPU 分段时间及逐帧 calls/triangles。真实 GPU 时间仅在计时扩展可用且结果有效时报告。

| 定位位置 | 下一步可测实验与预算 |
|---|---|
| `Renderer.render()`、`_applyQuality()`：阴影刷新 | 先分开记录阴影刷新帧/缓存帧，拆出 shadow 与 beauty/composite 的 draws，避免把 `scenePasses: 1` 当作总绘制次数。保持 **1 次场景 + 1 次合成**；常规阴影刷新频率不超现有 high 10 / balanced 6.25 / low 4 Hz；屋顶/门变化仍须当帧刷新。确认耗时分布后再决定是否优化阴影提交。 |
| `humanoid()` / `creature()` 与 `_updateActors()`：多 Mesh 关节及更新 | 每个角色含多件独立 Mesh；先测相同 1 人、4 人状态的逐角色 draws 与更新 CPU 时间。候选只合并**同一关节内、同材质、相对变换固定**的部件；建议保留门槛为角色 beauty draws 降低 ≥20%、三角数和材质数不增，并逐姿态核对外形/握持不变。数值是候选验收预算，不是已实现收益。 |
| `chunkedInstances()` / `buildEnvironment().update()`：植被分块 | 当前为 18 米格、整格可见性与整格实例提交。只对比格边长 12 / 18 / 24 米，保持种子、密度、LOD 和可见范围不变；记录可见格、提交实例、beauty/shadow 三角数与 calls。候选保留预算：三角提交下降 ≥15%、calls 增幅 ≤5%，且重复对照的 P95 不退化；不满足则保留 18 米。不得通过删近景树、裁掉阴影或降低像素清晰度达标。 |

本文件没有实施源修改、浏览器测试或发布操作；没有从单点软件 FPS 推导硬件表现。
