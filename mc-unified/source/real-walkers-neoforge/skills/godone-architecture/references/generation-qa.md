# 参考步骤如何变成验收

## 已核对的参考
- [黑辉极乐鸟：破败民居实录](https://www.bilibili.com/video/BV1kb421e7i6/)：只抽查约 35:00 和 42:43 片段，不声称看完。35 分钟附近可见门洞上方做出外挑木板，吊灯直接挂在凹进墙体的木构件下。42:43 看到砖檐收边逐级交错并接回连续砌体。借的是让凸出的细部有层次、有连接；不复制作者原模型、素材或整栋风格。
- [BlueNerd 的临街房示例](https://www.youtube.com/watch?v=kOx7FqkQgeE)：成品画面支持屋脊顺街、将小山墙局部放大、把入口与窗框做进深。不是完整播放记录。
- [LionCheater 的住宅施工章节](https://www.planetminecraft.com/project/minecraft-medieval-house-with-interior-tutorial-5470401/)：用柱架、楼板、墙、屋顶、扩建、细部、烟囱、内饰的顺序切分工作。章节不是运行证据。

## 参数与回归
- 地块及用途从布局确定，不由立面装饰占用。住宅的受保护入户净空默认为 2 格，楼梯逐格上升，常住床必须登记到实际床头。若变更楼层高或楼梯类型，补一份从床到地面门外的实机路线。
- 保证保留的窗、灯、花盆、门、床在正常原版形状与朝向下能正确承托或组成成对方块。吊灯检查的是对应面的中心支撑，包括上、下半砖的区别及吊链上端；檐梁应延伸到结构而不是浮在空中。
- 生成器 R28 的 `ArchitectureChecks` 检查已落下的方块，默认输出建筑类型、区块、世界坐标，不改正式存档。测试时加 `-Dgodone.qa.strictArchitecture=true` 可把发现报成失败；跨区块屋面、形状朝向和 NPC 实际操作另外核对。整城保存后的独立只读排查可用 `scripts/audit-save.py`。
- 不要靠放开净空、删除家庭床位，或把功能 NPC 传送进建筑来让检查通过。可见缺陷不能通过只拍一个角度取消。设计审美和跨建筑路网仍要人看、进游戏走。
- 门廊是室内与街道的过渡，不是房间的一部分。单格有顶门廊应经正确朝向的实门通往安全的露天落脚点；不要把无门的墙洞放行。改门廊后，除查门扇和净空，还要在同一实机档确认招募能为 NPC 分配床位，并逐个记录出门、到柜台、进后仓和下班回床；只有床位存在不算通过。

## 公共建筑：先做结构再做饰面
- [pi_mo：如何建造一座教堂](https://www.bilibili.com/video/BV1AhNs6oEpf/)：已播放核对约 5:00 的分层立面讲解和 8:50 左右的侧墙施工列架。先让落地扶壁、立柱和空窗之间形成重复开间，再让窗玻璃后退形成厚度。春明城只借开间、层次和洞口的逻辑，不照抄哥特式双塔轮廓或素材。
- [黑辉极乐鸟：中世纪城市商业区](https://www.bilibili.com/video/BV1gw4m1v7Ks/)：播放中约 29:35 可见先沿道路和台地落立柱与横梁，再在框架里组织铺面。不能拿不同颜色的方块代替入口、台地与建筑框架的关系。
- R29 教堂新图核对两侧每跨石基到外柱连续、尖拱从五格收到三格最后一格、玻璃内退一格、日光可通过。保留钟楼、讲台、长椅和两翼床位的独立验收；不要拿外墙一张照片证明上述功能。
- [Catlinecrafting 市政厅实录，B 站转载](https://www.bilibili.com/video/BV1ZQzmB8E1Q/)：已看开头成品和约 13:24 的搭建段，前后山墙先立轮廓，侧墙用线脚和成组窗洞确定层高；广场侧中央入口比街边开窗更显眼。用于春明城市政厅的下一轮设计对照，尚未据此改市政厅。
- 每个自选案例分别记录起型、平面、断面、细部和内外动线，标明看完、部分观看或未看。对 Godone 分开写清保留的功能锚点、借鉴的结构规则、不照搬的外形。一个技巧不算看完整期；一个样板不代表覆盖整城。

### 警务所起型（R32）
- 职能对照：[Historic England 的 Pevensey Court House 档案](https://historicengland.org.uk/education/schools-resources/educational-images/the-court-house-the-village-street-pevensey-east-sussex-ioe01-01265-17)，是办事空间与拘留空间有明确区分的历史案例，不把现存立面当作原样复原。
- 体块对照：[AegonCraft 的中世纪房与瞭望楼教程项目](https://www.planetminecraft.com/project/minecraft-how-to-build-medieval-house-watch-tower/)。核对的是作者项目说明，不当作完整看完视频，不复用其蓝图。警务所自有的目标是低办事厅、朝街长屋脊、独立入口雨棚以及偏侧的高瞭望体块；前台、拘留区和道路仍按 Godone 现存位置。

### 有作业面的临水建筑（R35）
- 参考 [Stevler 钓鱼码头建造实录（B 站转载）](https://www.bilibili.com/video/BV1Yx4y1o7JP/)。分段看了开头约 0:20 的檐下作业空间、0:31 的成品体块、7:29 的搭建画面，可见先把实木横梁接到深色承重体，而不是把一片薄屋顶贴在墙上。没有完整观看或复用原建筑投影。
- 可复用模块 WaterfrontCraft 分开生成偏脊短坡/缓坡屋顶、落底木桩和开放作业平台。雨棚只覆盖装卸区，屋门至码头的中央三格不放家具，真正的抛线水域不加屋面。干湿边界、两处门、现有便门和室内功能不因外观升级迁移。
- 验收看新档实际方块，并各拍岸边与水边。核查工作梁、栏门、两道屋门、储物桶、工作台、床和码头空水，不能只看编译结果。

### 林缘作业建筑（R36）
- 案例对照：[AmazeMC 的锯木厂成品](https://www.planetminecraft.com/project/sawmill-with-decor-amazemc/)展示了木料储存和处理空间的区分；本次核对公开成品和说明，未复制地图或投影，也未宣称看完教学。
- God One 按林缘、朝路方向来选一块地，只预留作业院及上方净空，不铺平整片林子。卸下原木、加工区、成品栈分别在通道两侧。原生石切机仅表示加工站，不是自动锯木系统。

### 旅馆整栋翻新（R37）
- 分段看了 [ItsMarloe 中世纪旅馆教程（B 站转载）](https://www.bilibili.com/video/BV12P4y1h7Av/)：开头约 0:08 的错落屋面、石烟囱与檐下窗，以及约 44:55 的客房床边家具，未宣称看完全片。春明城借鉴建筑分层、明确的入口与客房收纳，不复制作者布局或投影。
- God One 在原旅馆地块用单独生成器重建两层布置和后院。对街正门、楼梯、四间客房、九桌饭厅、接待和厨房都按新版坐标注册；炉具/库存/餐柜保留现有交互。侧门连后院卸货棚，不和入住入口共用门。
- 验收分开记录方块与实机动线、NPC 实际入住和餐饮订单闭环。前者通过不代表后两者通过。

### 结构原档怎么转成自己的规则（R38）
- [MineColonies 官方 Medieval Spruce 旅馆蓝图](https://github.com/ldtteam/minecolonies/tree/version/main/src/main/resources/blueprints/minecolonies/medievalspruce/fundamentals)：实际下载并读过一到三级的原始数据，三档外框同为 13×20×15。God One 借鉴固定地块与关键落点，不移植格式和资产。
- [Dungeons and Taverns](https://modrinth.com/mod/dungeons-and-taverns/) 1.21.1 数据包：检查了入口、院子、主屋、储料、长凳与商车的原始 NBT。它把模块放到不同连接点。God One 据此区分住客通道与后勤通道，将后门对准空的工作巷而非炉身。
- R38 的 InnWalkContract 直接查实际生成的公共过道、客房走廊、卸货通道和九桌菜单/餐柜，客房床还要检查方块实体。严格验收可失败并报对应位置；普通生成只报问题。阶段升级只验证房屋使用条件，NPC 全流程另测。

### Spring City road finishes (R40)

References for design, not copied assets:
- [MineColonies Colonial road blueprint inventory](https://github.com/ldtteam/minecolonies/tree/7e5256af423a6f4ab4193441d9a82154ace0f5d6/src/main/resources/blueprints/minecolonies/colonial/infrastructure/roads) separately names corners, junctions, intersections, straight links, gradual slopes and steep stairs, each with variants. The category separation is useful; their stair modules are not our wagon approaches.
- [MineColonies pathfinding documentation](https://minecolonies.com/wiki/systems/pathing/) distinguishes navigation and waypoints from road finishes. Likewise keep ours tied to the underlying road mask, not the palette.

God One's first pass preserves the existing rank-4/3/2/1 masks and doorway links. The main road and the plaza get different stone/brick treatments, side streets use cobble, and access lanes use earth/gravel. Gate approaches interleave stone and earth over distance instead of switching on one straight line. The sampler uses world coordinates across chunk seams and places only full floor blocks, leaving the existing width, profile and light locations unchanged. Pre-R40 saves retain their encoded revision.

Acceptance: compare the prior/new road mask byte-for-byte, sample the generated pavement and clearance at the gate, review actual client images, then drive a loaded wagon both ways before labeling the wagon route tested. Bridge geometry and regional connector rerouting are separate from this surface pass.

### Spring City residential courts (R41)

Reference: [BlueNerd's garden and planting examples](https://www.youtube.com/watch?v=nMkFycf-fR8). The applicable idea is to frame entrances with low planting and separate greens, utility surfaces and footpaths; no third-party assets are packaged.

Keep one detached home per parcel. Expand each side wall one block into the leftover grass while keeping a gap at roof level. Preserve the three-wide entrance and the door, bed and service pins; give the rear three-wide lane its own paving and separate planted and utility side areas. Plant low front pockets and isolated rear canopy, never across the lanes. Infill only a fronting garden parcel between two pre-existing same-facing residential parcels, not hills, farms, civic lots or non-fronting parks. Older generation revisions retain the previous yard and walls. Verify all three real bed heads, three-by-four rear passages, and the actual distinction between detached homes, courts and travel lanes in the client.

### Spring City street-end infill (R42)

Extend an existing same-facing row into one immediately adjacent garden frontage only where the rear remains garden. Evaluate neighbors against the previous revision to prevent recursive in-fill. Do not rezone non-fronting greens, roads, or public services. Independently, invite pedestrians off the road only at eligible junction gardens. New rest courts use a short terraced gravel walk with a bench and low planting; generation skips obstructed or steep cells, rather than flattening an entire garden. Carriage lane masks remain unchanged. Check this with the eight-seed NeighborhoodPocketRegression, then inspect the actual new-world save at the parcel and street corner.
