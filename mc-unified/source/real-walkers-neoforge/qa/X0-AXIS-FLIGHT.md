# X=0 双世界飞行试验

独立新建存档显示名 `QA X0 Two Worlds`，不复制现有存档。X=0 是裁剪面；负 X 是玩家所在的真实主世界，正 X 画真正的 `minecraft:the_nether`。这一轮是沿接缝观察飞行，不把它算成已实现实体跨维。天堂地板用项目原有的云方块，在接缝左侧按当地地表高度铺试飞边沿，不替换整片地形。初始摆位在开始录像之前，录像里用原版飞行输入沿轴前进，不发传送命令。

- `-Dnativecloud.splitAxisFlightQa=true` 仅启用这个实验。开启 `-Dnativecloud.createFreshAxisSaveQa=true` 仅允许原生客户端新建指定测试存档，若已存在即拒绝覆盖；复测用已建的唯一同名档，关闭自动新建。
- 使用 NeoForge 源码 `runClient`，现有 Complementary 光影。测试场景中运行 `qasplitaxis`。需要已有的目标区块订阅、独立原生目标画面和延迟合成选项。
- 录像脚本 `x0-flight-record.sh` 在已进入新档后才运行。起飞前核对目标确为地狱且渲染钩子执行；验收最终必须看画面本身是否同时有真实主世界和地狱地形，录像连续至少一分钟。不以蓝底、FPS 复读、换维剪接、手摆地狱方块或普通传送冒充通过。
- 独立的目标 G-buffer 深度初始化实验仅在显式启用 `nativecloud.portalDepthSeedQa` 时，在目标像素第一次地形提交前运行。不清来源世界的深度，也不作为功能已通过的证明。
