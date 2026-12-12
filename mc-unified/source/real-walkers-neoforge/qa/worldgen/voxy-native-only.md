# 原生 Voxy｜安装、设置与验收

The independent horizon renderer was rejected and removed. This fixture only
uses the released Voxy 0.6.0 NeoForge renderer and Voxy SeedGen 0.3.1's normal
LOD input path. No shader replacement, extra terrain layers, JAR editing or
production-save changes. Verify these package versions and the exact cached
camera before comparing with past runs.

- [Pinned Voxy fork](https://github.com/xiaoancute/voxy-neoforge/releases/tag/v0.6.0).
  In its installed config, one section-render-distance unit is 32 chunks.
  The previous value 16 meant 512 chunks of renderer reach, so the visible
  cliff could not be explained by a 16-chunk renderer setting.
- [Pinned SeedGen build](https://modrinth.com/mod/voxy-seedgen/version/d4Wve2GS).
  Its fill radius covers input generation, not pixels. Keep the incompatible
  experimental extended-ring path off; retain real-chunk generation for
  nearby vanilla gameplay only. Do not run Voxygen at the same time.


## 怎么用（Minecraft 1.21.1 / NeoForge）

1. 先退出游戏，备份实例里的 Voxy 配置。下载 [Voxy NeoForge 0.6.0](https://github.com/xiaoancute/voxy-neoforge/releases/tag/v0.6.0) 与 [Voxy SeedGen 0.3.1 的 NeoForge 1.21.1 版](https://modrinth.com/mod/voxy-seedgen/version/d4Wve2GS)，放到实例的 mods 目录。不要混装另一个 Voxy 版本，也不要同时跑 Voxygen。Sodium、Forgified Fabric API 等按 [Voxy 兼容说明](https://github.com/xiaoancute/voxy-neoforge/blob/neoforge-1.21.1/README.md)配套；已经正常工作的模组不要为了试远景一并升级。
2. 启动一次生成配置，退出后编辑 config/voxy-client.toml。确保 enableRendering=true、ingestEnabled=true。想给 256 区块留余量，可把 sectionRenderDistance 设为 9（配置半径 288 区块）；这是渲染上限，不会替你生成远景。Minecraft 原版游戏视距可保持 6–10，避免同时要求原版渲染远处的完整区块。
3. 在 config/voxyseedgen.json 中设置 fillRadius=256、threads=3、extendedDistance=false、realChunks=false、serverGeneration=false。从 3 个种子计算线程起步，硬件和帧时间合适再试更高，不要直接把原版视距也拉满。不加任何自绘地形，不需要添加旧的测试 JVM 参数。平常先保留 Voxy 环境雾；关闭雾仅用于排查缺块有没有被掩盖。
4. 进 JJ 测试存档，在无遮挡高处停住等 SeedGen 完成，再看海岸和最远山脊。区分三个指标：配置半径、缓存地址覆盖、**屏幕上连续无洞的距离**。只有最后一项过了，才能报「看到了 256 区块」。先在测试档验，不清空原来的 Voxy 缓存和正式世界。

## QA test profile, not a release preset

Reuse current JJ seed 162601 save, camera (-8207.5,414,-2431.5), vanilla
view 6, simulation 5, shader pack unselected, Mesa llvmpipe. Use unmodified
Voxy 0.6.0 (check pinned artifact SHA-256) with Sodium and Iris in place.
Voxy config: sectionRenderDistance=9 (288-chunk configured reach), workers=4,
vanilla seam overlap=2 blocks, environmental fog disabled for this diagnostic,
stats enabled. SeedGen: fillRadius=256, workers=3, realChunks=false,
serverGeneration=false, extendedDistance=false. Same cached QA world was
already used before; this is not a cold performance comparison and not a
GPU benchmark.

Use VoxyNativeCacheAudit after game exit, with the bundled upstream RocksDB
JNI 10.9.1 provided as a local dependency. The script opens the store
read-only and counts indexed horizontal footprints by ring and finest stored
LOD. An entry can be blank/AIR or only cover a Y layer unrelated to the
surface; **stored footprint is not visible terrain and not full world chunks**.
Do not judge visual coverage from this count alone.

## Native 256 test outcome

At fixed camera (-8207.5,414,-2431.5), SeedGen reported completion in
118.6 s with 3 workers. Its 212,608 chunk equivalents include alignment
padding and are not native Anvil FULL chunks. The closed-world, read-only
RocksDB probe found indexed horizontal addresses for 205,861/205,861
chunk positions inside the target disk, including 48,276 of 48,276 in
the 224–256 ring. This only rules out missing **horizontal index addresses**
at all mip levels; it does not establish surface-bearing geometry, valid
light/water, correct child meshes or an unoccluded view. Some keys can be AIR.
The approximately 2.5-minute native-only capture still shows clear water and
land holes. Thus even waiting for this generator to finish does not pass
visual coverage. SeedGen reported 2 average FPS on cloud software rendering;
not a hardware target or a cold A/B performance gain.

Next isolate whether a region in a visible hole has a valid surface mesh at
the expected Y: compare the pinned input with a small native complete-chunk
ingest at the same coordinates, then repeat from the same camera with the
standard Voxy fog settings. Do not add an independent terrain renderer again.

## 固定机位复开同一缓存（12:25 CST）

- JJ 原测试档、同一机位、Voxy 0.6.0 与 Sodium 0.8.13，配置不变。只在这轮不加载 SeedGen 模组，不清 Voxy 缓存；未开启光影。六张固定机位实机采样各间隔约 10 秒。
- 游戏退出前后的存储内容用 RocksDB 只读比较。半径 256 的外接正方形里，41,895 个区段键全部保留，新增 0、移除 0；41,820 个压缩值逐字节相同，75 个有变化（48 个 LOD0 的变化全落在玩家周边，其余是覆盖近处的更粗层级）。这不是 41,895 个原版区块。
- 海面缺口仍在，同一个机位的某些画面内容仍在变化。稳定采样窗口中，两次无待处理几何任务的读数分别绘了 2,499 和 2,457 个区段，顶层节点数 1,265 不变。区段数不同本身并不能定位缺口，但结合画面可以排除「全部区块重新生成」；也可排除「必须有 SeedGen 正在运行才出现」。
- 仍需区分历史 SeedGen 写入的数据和 Voxy 运行时建网格、选择可见区段的问题。下一次只在某个能从机位投影定位的缺口，换入小片真实 JJ 区块；正式存档不动。

## 对同一个海面缺口换入真实 JJ 区块（12:51 CST）

- 保留原缓存、同机位 (-8207.5, 414, -2431.5)、同一 JJ 测试存档（种子 162601）和相同显示设置，SeedGen 不加载。启动加 `-PqaVoxyPrewarm -PqaVoxyCacheComparison`。该模式只允许在 Voxy Seed Preview QA 存档手动运行，禁止前方或扇形自动补图，不改第三方 JAR。
- 游戏内执行 `/voxylodqa start -563 -188 1`。9 个真正完成生成、光照就绪的区块经 Voxy 原生入口补入，9/9 成功、0 失败，约 27 秒（第一个约 13 秒）。Anvil 复核目标 3×3 均为 FULL；中心取样的海面 Y62，海底 Y11（高度图存第一个空位：63/12）。
- 1280×720 原图中，缺口中央 x925–974、y452–462 的 550 个像素，补入前都是露天背景色，补入后及约 10 秒后复拍均不再是该背景色。实拍显示局部水面填上，旁边大洞仍在，近景 LOD 依旧可见变化。至少这一片可由真实数据修复，不代表所有缺口同因，也不排除渲染切层问题。
- 与上一轮缓存复开相比，原 41,895 个区段没有删除，其中 16 个值变化，新增 351 个不同高度/LOD 的区段。正式存档校验值不变。此项是画面回归，不是 FPS 通过。

不要大范围重算完整区块。先用第二个海岸/陆地缺口复验，再决定如何识别缺失地表、只补异常数据；限制后台队列，让游戏服务端 tick 优先。

## 第二片海域复验与原缓存体素抽查（12:55 CST）

- 同一测试存档和固定机位，SeedGen 仍不加载，未重置缓存，原配置不动。第二个 3×3 以区块 (-560,-192) 为中心，9/9 原版区块约 15 秒送入 Voxy、0 失败。原图第二个取样窗 x995–1032/y470–481 的 456 像素，之前全部露出背景色，之后两次抽帧都是 0；第一片的取样窗也继续覆盖。大缺口仍存在，不能报全景修复；本轮未测 FPS 提升。
- 对**替换前**备份做只读解码，按 [v0.6.0 区段键格式](https://github.com/xiaoancute/voxy-neoforge/blob/v0.6.0/src/main/java/me/cortex/voxy/common/world/WorldEngine.java) 与 [存储结构](https://github.com/xiaoancute/voxy-neoforge/blob/v0.6.0/src/main/java/me/cortex/voxy/common/world/SaveLoadSystem3.java) 校验区段地址及本地映射。两实景采样列 (-8997,Y62,-2999) 和 (-8952,Y62,-3064)，补前的 LOD1–4 **已经有水**，无 LOD0。补后两处都有 LOD0 水。不能把「看见天空」解释为「该处的任意层缓存都缺水」，否则会误把全部远景重算。抽查仅是两个坐标，不证明所有粗层数据都正确，也不能仅凭这里指认遮挡、半透明水网格或 LOD 切换哪一个是根因。
- 下一对照优先核验：完全相同的粗层缓存中，是否只在细分/遮挡路径切换时丢掉已存在的水。用固定相机和单变量对照，及原生 Voxy 发行版；不要部署关闭显示效果或扩大实区块生成半径来掩盖。目前未改正式存档，已正常退出单客户端。

## 原生刷新对照与缓存体素取样（13:25 CST）

- 同一机位、缓存和渲染设置，不加载 SeedGen，不请求远处真实区块。手动 `/voxy refresh` 确实重建渲染器；回执显示 Sodium 同步 0 个区段。刷新前绘制约 2,286 个区段，刷新后日志显示 0，约 12 秒回到 1,479；这只是区段绘制数，不是 FPS。未修补的固定取样窗（x1030–1094、y475–499）在前、约 20 秒后、约 48 秒后各有 1,259/1,625 个背景色像素；另外两个已补取样窗始终是 0。刷新原渲染器未修复大洞，不建议自动反复刷新。仅高空一处、云端软件渲染；Sodium 同步为 0 不能单独证明是原因。
- `qa/checks/ReadVoxyValues.java` 和 `qa/checks/voxy_surface_voxel.py` 为**离线只读**工具，从实际缓存输出指定世界坐标的方块名、LOD、子节点位图，区分「没存」「空气」「水」，不会把水平索引计作有效地表。只在 Minecraft 正常退出后使用。在 Linux 安装系统 libzstd，编译 Java 时把本地 rocksdbjni 10.9.1 放进 classpath，再用 Python 传入 `--java`、`--classpath` 和该存档的 voxy 目录；负坐标前加 `--`。在备份和现有库上实测了两点：原缓存 Y62 的 LOD1–4 都解码为水，LOD0 不存在；Y64 的粗层为空气，LOD1 不存在。补真实区块后，Y62 的 LOD0 为水、Y63 为气。仍需区分水面在建网格阶段被省略，还是后续选择可见网格时被剔除。
- 下一步在同一存档和渲染设置下，用着重水面区段及 Sodium 边界的测试；若测版本差异，只换同一环境中一个已核实兼容的 Sodium 发行版，回来恢复原文件。不清缓存、不修改 Voxy JAR、正式存档不动。
