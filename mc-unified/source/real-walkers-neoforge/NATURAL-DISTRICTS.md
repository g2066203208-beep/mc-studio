# Natural-city districts

The standard natural-terrain Survival preset uses the original capital's organic street planner, civic lot allocator, architectural blueprints and industrial kit. The terrain adapter surveys real loaded chunks, rejects water/ice/occupied plots, grades each buildable footprint to a measured bench and preserves neighbouring hills. A town is not marked complete after its first market: physical housing and civic roles accumulate across multiple suitable districts. Unsafe candidate parcels are skipped; failed district centres are recorded so the next search moves to a different location.

Through-roads with an 11-column cross-section use a deterministic longitudinal cut/fill solver with grade spacing, carried into a second physical headroom and soil preflight before writes. A fallback path is not counted as a full-width road. Roads in other branches and victory on every major civic build still require native verification. Nothing is generated into the unmarked legacy/Superflat save.

Verification separates original blueprint placement, physical road sections, and territorial registration. The first normal-terrain Survival world produced the original market and nearby streets automatically. That one district is not the entire city or city-to-city network.

## Before the first player enters

When a **new natural-world atlas** is installed, Godone calls the native district builder synchronously during `ServerStartedEvent`, before the integrated client is released by `MinecraftServer.isReady()`. It attempts the five existing surface-faction capitals, not all 100 territory claims. Each capital gets a terrain-scored site inside its confirmed territory. The existing block-verified planner surveys nearby chunks, lays roads, and places road-facing buildings, including the town hall. No special preview blocks or commands are needed.

Only the startup pass can load generation chunks synchronously. It processes one district at a time, releases its own tickets on every exit, and checks between build steps for the per-city and overall time budgets. One synchronous chunk request can exceed the soft budget. `GODONE_PRE_ENTRY_CITY` labels a starter core only when a physical wide-road section, a civic hall with paved frontage, and housing have actually been placed. Early failures are left for ordinary surveyed growth; incomplete startup work does not mark a regional sector fully surveyed. Reopening an existing atlas does not replay startup. This is not a complete city, continuous gate-to-gate or wagon acceptance signal.

Validation on this change: the JVM city-profile regression passed 10 seeds, and a Java 21 diagnostic comparison against the pinned base introduced no new errors. A full build and a first-entry NeoForge test remain blocked on this cloud attachment: some baseline sources/third-party dependencies are missing, and the approved natural save is not available. The unrelated old save has not been launched or changed.

## Godone | City First preset

This explicit **new-world** preset changes the order at the chunk generator rather than retrofitting loaded towns. The seed allocates the five main capitals, 9 × 9 chunk footprints, four gates and actual plots before terrain and ecological features are placed. The city generator builds each chunk's reserved surface, a four-gate curtain, eleven-block axes, homes, one hall, one market, and garden pockets. Vanilla underground noise remains intact except for the foundation interface; outside elevations blend back to base terrain over 48 blocks. City interiors skip vanilla structures/carvers/decoration where they would collide, and outside the buffer vanilla biome features continue. Nether/End remain vanilla. Registration is separate from normal worlds: existing saves keep the stored generator. The other four capital layouts are fixed from the same seed; their chunks become physical as those areas generate, not as proof that they are preloaded.

Spring City is the selected normal spawn for this preset and its 81 inner chunks are brought to FULL before the first join. The legacy repair and wall builders do not run over this preset's district. This does not add a new save automatically, replace player saves, implement furnished civic gameplay, or claim the full world has been prebuilt. Native launch, placement timing, moving wagon clearance and the world-selection screen still need an in-game test.

City First checks: Java 21 compiled the generator against the local NeoForge 21.1.268 API; a 500 seed/faction paired-case test checked four connected gate approaches, civic frontage, housing and transition bounds. Preset tags and translations parse. The rest of the restored source checkout still has baseline missing dependencies / symbols; this is not a complete runtime build.


### 城市优先：城外引道与办事大厅

- 四个城门各沿原轴线预留 48 格长、11 格宽的引道。门外头 8 格保持同一标高，之后按种子地形高度渐升降；接路两侧和终端逐步过渡到自然地表。建城区和引道避开原版结构及植被占位。不等玩家走到城门才铺路。
- 城市优先大厅生成小队和土地/委托两个真实讲台。只在预定坐标、两个讲台都完好且归同一领地时登记，沿用原办事大厅交互；普通讲台和普通存档不接管。
- 几何测试覆盖四向连续宽度与高程；不等于马车实机或大厅菜单已打通。验收需在 NeoForge 第一次进世界后，从城外步行/驾驶穿门，进入大厅实点两个柜台。

### 新建世界的默认入口

- Minecraft 客户端从「创建新世界」进入时，只把原版普通预设的初始选择换成「Godone｜城市优先」。它通过游戏自带的选项更新同步生成维度，不换存档；玩家仍可选普通、超平坦或其他预设。重新创建已有世界、读取旧档、服务端指定预设不会被改写。
- 参考 [The Lost Cities 的区块分工](https://mcjty.eu/docs/mods/lost-cities/structure)：生成顺序按道路、建筑、空地和邻接自然地形分工。Godone 实现的是自有算法，不依赖也不复制该模组。

### 百城共用一套参数化生成器

每个世界种子一次规划 100 个领地中心，按区块索引查询，避免在每个区块遍历所有城市。主城在初次进入前准备；其余领地的实体建筑随对应区块正常生成，在玩家到达前生成，不在启动时强行把整张地图同时加载。城门、路和地块规则共用；主世界五个阵营分别传入材质、占地、墙高、屋顶和花园比例参数，未指定阵营的领地沿用普通城镇参数。没有手摆结构，也没有为百城制作静态地图。天界教程布局不由这个主世界生成器处理。

### 构建恢复说明

补齐了锁定的马车编译依赖，以及断开的城门队列、目击复查、NPC 口碑和告示牌坐标引用。现有版本没有可核实的完整司法流程源码：检查只读实际货物并按禁运标签拒绝通行，发现标签不自动没收或拘押；已有剧情押送仍读实际状态。未将这一步宣称为完整司法恢复。使用标准 Java 21 对全部生产源码编译无错误；NeoForge 运行和世界验收另行完成。


### 默认自然世界直接生成城市结构

新建世界保持原版「默认」类型。确认开局身份后，仅把新建主世界的普通噪声生成器包上一层 Godone 城市结构；原候选主世界的生物群系、噪声参数、种子和世界高度继续使用，城外仍生成原版地形，住宅和道路随区块生成。下界、末地、旧档、从已有世界重建、其他预设及不兼容的自定义生成器不改。旧的 `realwalkers:city_first` 预设/生成器 ID 保留读取兼容，但不再出现在常规和扩展预设列表。
