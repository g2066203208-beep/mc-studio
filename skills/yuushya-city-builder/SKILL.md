# 方块小镇现代城市 AI 建筑学习 Skill

每轮从 construction-library/blueprints 实际清单选择缺失用途，禁止仅汇报。先检索 research/yuushya-city/episodes 中相关已验证样本；参考现实建筑照片和文字（保存链接及观察，不搬运版权图），记录本轮设计决策。优先使用实际 NBT 中核实的 Yuushya 状态；新状态需核对锁定 JAR 的 blockstates、模型和原生注册表。每个建筑独立 ID，生成 NBT，检查边界、重复位置、地基、路线、门窗朝向、光照、碰撞、真实渲染。对照参考图进行视觉评估；未测项为 null 或 pending，不得虚构评分。

学习闭环：检索 → 参考 → 设计 → 生成 → 静态测试 → 原生测试 → 真实截图评审 → 修正 → 发布 → 写入 episode。评分包含外观比例、材质、方块细节、功能、可通行性和真实证据；仅真实证据支持的项目给分。失败案例同样保留，下一轮优先避免已知错误。跨建筑累计方块 ID 和状态覆盖；分母取当前实际注册表，未获得则不报百分比。

运行 `node scripts/build_yuushya_modern_bakery.mjs` 复现首个独立候选；`node scripts/retrieve_yuushya_city_lessons.mjs bakery glazing` 检索相似样本。仅将通过验收的结构推入 construction-library/blueprints，检查固定施工页面和旧 ID。此系统是 GitHub 持久化检索增强学习，不是已经训练了大模型权重。

## 全量资源与原生尺寸知识（2026-12-07）
- 先运行 scripts/yuushya_resource_inventory.py，固定实际 JAR 的 SHA-256。resource/blocks.jsonl 与 items.jsonl 在 yuushya-knowledge-data 数据分支，资源 ID 不能冒充原生注册 ID。模型元素含负坐标/跨格，旋转结果为资源估计，原生 baked quads 才是最终依据。
- 碰撞、选取、支撑必须独立采集；空世界测量不能代表邻接/动态状态的全局最大包络。未知为 null，不填默认立方体。每个 ID 的用途、放置步骤、组合及反例必须补充证据，不用名称猜测事实。
- 第一轮原生 Actions 47750289793 安装成功、未产生数据，日志显示大量缺模型警告；未确定是致命错误还是超时。新版增加进度、延长采集窗口，资源普查独立执行。用户要求最大范围与准确尺寸。
