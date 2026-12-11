# X=0 双世界飞行试验

独立新建存档显示名 `QA X0 Two Worlds`，不复制现有存档。X=0 是裁剪面；负 X 是玩家所在的真实主世界，正 X 画真正的 `minecraft:the_nether`。这一轮是沿接缝观察飞行，不把它算成已实现实体跨维。天堂地板用项目原有的云方块，在接缝左侧按当地地表高度铺试飞边沿，不替换整片地形。初始摆位在开始录像之前，录像里用原版飞行输入沿轴前进，不发传送命令。

- `-Dnativecloud.splitAxisFlightQa=true` 仅启用这个实验。开启 `-Dnativecloud.createFreshAxisSaveQa=true` 仅允许原生客户端新建指定测试存档，若已存在即拒绝覆盖；复测用已建的唯一同名档，关闭自动新建。
- 使用 NeoForge 源码 `runClient`，现有 Complementary 光影。测试场景中运行 `qasplitaxis`。需要已有的目标区块订阅、独立原生目标画面和延迟合成选项。
- 录像脚本 `x0-flight-record.sh` 在已进入新档后才运行。起飞前核对目标确为地狱且渲染钩子执行；验收最终必须看画面本身是否同时有真实主世界和地狱地形，录像连续至少一分钟。不以蓝底、FPS 复读、换维剪接、手摆地狱方块或普通传送冒充通过。
- 独立的目标 G-buffer 深度初始化实验仅在显式启用 `nativecloud.portalDepthSeedQa` 时，在目标像素第一次地形提交前运行。不清来源世界的深度，也不作为功能已通过的证明。

首次实机在 Complementary 下生成了两侧真实地形，目标实绘采样大于零；但向 +Z 飞行会把正 X 的地狱拍在左边，且手动 F5 未保证第三人称。复测沿 -Z 飞行，使负 X 落在屏幕左侧，并由测试场景明确设置后方第三人称、退出恢复原视角。

复测记录：同一个新存档、原整包开启 Complementary；X=-0.35 沿 Z=30 向负 Z 飞行，长 62 秒、不剪切。画面左侧是真主世界，右侧是真地狱。白色云方块边沿取当地地表 Y=74。正向飞过接缝的实体迁移及碰撞不在本轮证明范围内。

F8 在本测试开启不暂停世界的 X 接缝条，范围 ±8 格，不因拖动重建目的客户端世界。滑条修改裁剪面的世界坐标，目标视角的 X 映射保持不变；镜头处在正 X 一侧时取反裁剪区域。此滑条只控制本客户端的视图，不会改变碰撞、迁移玩家或移动已放下的云方块。归零按钮返回 X=0。

F8 实机复测：人物原地，接缝从 X=0 向负 X、正 X 拖动；两侧地形随坐标重新裁切。15 秒原始画面已保留。测试坐标为 -3.47、+3.53，最后手动拖回约 +0.03。

真实交互试验另开源码开关 `nativecloud.splitAxisPhysicalQa`，仍只允许原来的唯一测试档。物理试验固定 X=0，不把客户端滑条当作服务端边界；尝试使用相同 X/Z 格网和整数 Y 偏移、目标区块可用及真实碰撞检查，记录真正服务端维度的放置/破坏事件。当前交接仍走原生维度切换，不能以这个试验宣称无读条或已经无缝。

接缝统一格网 `AxisSeamGrid` 使用整格双端锚点，保留小数位置、不用地狱门 8:1。独立回归检查通过（偏移、正反映射、越界滞回）。`AxisSeamLink` 将端点定义为维度注册键；实体抵达前要求碰撞箱覆盖的每一个目的区块已加载、世界边界有效、原生碰撞为空。首轮现场仍以主世界和地狱为测试端点。普通 Mob/NPC 自己跨过接缝的原生交接仅由测试开关 `nativecloud.splitAxisMobQa` 启用，不代表 AI 主动寻路、载具或无读条已经通过。

物理试验实录：按 D，服务端从 `minecraft:overworld` 进入 `minecraft:the_nether`（Y79→61）；按 A，回到主世界（Y61→79）。X/Z 原比例，Z 始终 30。光影在原生切换时重新创建管线，实录有加载界面，未通过无缝。鼠标确实在地狱放置金块并触发破坏，但回程前错打了已经被画面裁掉的地狱 X<0 一格。本轮加服务端格网所有权检查阻止这类隐藏编辑；未跑完两侧反复放置/拆除，也未验证 NPC、村民与第三维度。

20:27 存档直接复读：同一 X/Z 与 Y 下，地狱 (0,62,27) 和 (0,62,28) 两块是真实 `minecraft:gold_block`；主世界同两坐标均为 `minecraft:stone`。用 `qa/checks/read_saved_block.py` 直接只读 Anvil 数据，不将事件回调等同持久化。固定测试基准 Y=74，避免把上一轮摆的测试垫又算进地表高度。

`nativecloud.splitAxisRequireClientReadyQa=true` 新的源码试验：只有目标窗口完整到达、目的地玩家一圈区块存在、视距相容且目标原生的地形通道有正像素证据，才允许服务端交接并尝试接管预备 ClientLevel。默认不改普通流程；这一步不把跳过加载画面当通过，也不宣称 Iris 跨维管线已接管。

R7 接管证据：目的地回执有 100 个真区块，服务端准予跨入，客户端确认复用了已预备的 Nether ClientLevel；随后原生区块包打到了被拒绝并释放的候选 renderer 上，SectionOcclusionGraph 为空，单机游戏断开，未验过。修正是在实际选择 renderer 的同一位置把目标 ClientLevel 的区块通知重新绑定到最终采用的 renderer；不能据此宣称已经无缝。仅对正在接管的测试场景加绑。用于恢复断开后滞留地狱角色的指令动作发生在录制前。
`nativecloud.splitAxisMobFixtureQa` 另加最小村民+Walker 测试：目的地必须没有玩家，原版移动/碰撞跨过真实接缝，若抵达记录同一 UUID、主手两枚绿宝石、源侧移除和目的地存在。这个受控侧移与 NPC 自己寻路是不同的验收。

R9 复测：确认双向真的换世界，两个方向均接管了预载 ClientLevel，同轮未出现先前的区块回调协议断线；Iris 仍在两次都重建管线，尚非无缝。

F8 旧版只是视觉。后续源码开关 `nativecloud.splitAxisAuthoritativeControlQa` 则把整数 X 作为服务端唯一坐标：两端所在区块就绪才提交；客户端实际采用服务端回执。同一坐标参与穿越方向、放拆边界、窗口几何和跨区块时的订阅起点。跨到另一侧区块需重订阅真实窗口，不能拿老画面平移顶替。上述仍在测试，不宣称同时可编辑另一维或完成双向无读条。

R10 用实体夹具实测：村民和 Walker 横越进入零玩家的 Nether，UUID 各自保留，主手都保留两枚绿宝石，源侧实体移除，关档后从实际 Nether 实体 region 查到两者，在主世界原接缝区块查无副本。仅证明受控跨越和持久化；未验自主寻路、反向无人迁移或所有物品栏字段。

R11 在同一个存档开 Complementary 实测：服务端活动坐标从 0→-3→+4，目标区块窗口首列 -5→-6→-5，各回执 100 个真实区块。飞行途中 X=2.935 仍在主世界，越过新 X=4 后，于 X=5.113 真进入地狱。50 秒原片与日志已核对。移动时仍可见目标范围短暂刷新，且过界仍走 Iris 重建；移动边界下的两侧实际放拆尚未复测。

## Paired six-face aperture (same X0 source and QA save)

The approved browser behavior is now coded in the original SplitAxis / SceneClient / PreviewClient paths. Keep the existing QA save and the same pinned dependencies and shader pack. The six-face variant is opt-in: add `-Dnativecloud.splitAxisSixFacesQa=true` to the existing physical X0 run. Keep its existing detached rendering, adoption, live Iris, and draw-proof switches and also enable `-Dnativecloud.nativeRendererAdoptionQa=true -Dnativecloud.nativeRendererShaderQa=true`. It expects the in-game `angel` scoreboard team for opening; ordinary travel does not require that team once the matching face is opened, within the singleplayer tester. Retain the original launch and avoid any option which auto-creates a save when it is missing.

1. Enter the existing **QA X0 Two Worlds** save, run `/qasplitaxis`, face the invisible boundary and left-click (or press **G**). The server raycasts against the actual six planes with a block occlusion check and only opens the struck surface and the reverse face in the target dimension.
2. Before moving, confirm the view through the open face comes from real target chunks. From each approach record the same camera flying into Nether, orbiting, re-entering the reverse surface, and orbiting the Overworld. Try sealed control, all twelve carrying a different opening state, and a real target block occlusion. The shader path paints both worlds from their own live data and masks the view to those faces; it must not fill blank output with a screenshot.
3. Verify `X0_FACE_OPEN` records exactly the selected pair, `PORTAL_DIRECT_COMMIT` the same client player and retained destination renderer on both journeys. Any ordinary fallback, rebuild during crossing, obstructed face in that route, missing native target pixels, frame spike, or inability to re-enter is not a seamless pass. The prepared scene for the reverse journey can still be rebuilt after entering; preserving both active Iris pipelines without a rebuild remains a separate verification goal.
4. Run the original X0 regression with six-face mode disabled. This opt-in single-player route does not prove NPC natural traversal, arbitrary worlds, Heaven's normal pane, or Sable ship crossing. Nothing is authorized to replace the formal instance or modify a packaged JAR.

JDK 21 direct source check of `PairedFacesCheck` covers twelve directional pairs, independent masks, continuous segment contact, the exact boundary, targets outside the face, no retrigger when exiting, and deterministic animated interference colors. This is not a Minecraft frame or integration test.

### Shared NeoForge studio instance

For the cloud studio, use one game directory, `aeronautics-1211/dev/run`. Set `-PqaGameDir=<studio>/run` for the source client and `-PmodDependenciesDir=<studio>/run/mods` for compilation. Load the sibling `real-camera-touch-motion` source with `-PcameraBridgeSourceDir=<its source checkout>`. Third-party originals belong in `run/mods`; the official Fresh Animations base ZIP and Details ZIP belong in `run/resourcepacks` (base below Details); the shader belongs in `run/shaderpacks`. Both first-party projects are supplied as classes/resources by ModDevGradle, not as JARs in that directory. Use `-PqaWorld=QA X0 Two Worlds` when that world already exists and do not open other studio saves for this QA.

For six-face QA only, the saved Nether at the default anchor has solid netherrack across the west-to-east exit. The same world has a natural open cavity around `(0,76,58)`, checked read-only from its Anvil regions. Use `-Dnativecloud.splitAxisNetherFloorQa=68 -Dnativecloud.splitAxisNetherFaceZQa=58` in this single-player save to test there without carving or changing terrain. Both dimensions keep their integer block grids; only the paired anchor mapping changes. The six-face session lasts 14,400 game ticks with matching bounded tickets, so prewarming no longer takes most of the available test window. This does not change the normal Heaven gate or the non-six-face X=0 test.
