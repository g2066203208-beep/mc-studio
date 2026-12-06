# 建筑蓝图修改与入库规则
- 商品式展示页只看成品。编辑由开发者/助手在仓库中进行，不将编辑器强加给浏览用户。
- 目前主分支实际跟踪的结构文件只有 projects/aerogarage-townscape/pack/data/aerogarage/structure/townscape_20261206.nbt 和 mods/npc/src/main/resources/data/reme_npc/structure/empty.nbt（NPC 空模板，不是建筑）。另外三栋由 showroom-catalog.mjs 生成；并非原游戏历史存档。其他分支、本地世界、未上传蓝图还没有全量清点。
- 三栋程序化建筑：改 viewer/aero-world/showroom-catalog.mjs 中的实际方块方案，运行 scripts/build-nbt-library.mjs，检查 scripts/test-nbt-library.mjs，再执行现有 showroom 渲染与浏览器测试；封面和下载读取同一份生成 NBT。不得用 AI 概念图替代结构渲染。
- 原生建筑：保留原件，建立新的修订文件。scripts/edit_structure.py source.nbt patch.json revised.nbt 接受 base_sha256 和 edits（pos, expect:{id,state}, set:{id,state}）；修改前检查坐标、状态及原文件 SHA-256，拒绝覆盖原件或直接替换有 BlockEntity NBT 的方块。修订后保留其他方块、实体和 NBT 类型。需要显式验收并将新修订文件登记到目录，不能假称自动入库；改动商店/机械等特殊部件需原版游戏测试。
- 实测 run 47599347437：真实街区 NBT 副本 [0,0,0] light_gray_concrete -> stone_bricks，只有这一坐标变化，27 个方块实体数据原样保留，原件 SHA 未变。演示副本不作为正式设计修改发布。
- Pages 47598737000 两次部署失败，渲染及打包均通过，GitHub 最后仅返回 Deployment failed, try again later；不能说正式站点已上线。
