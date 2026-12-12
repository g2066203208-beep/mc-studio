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

## 高空冷开与低空返回对照（13:55 CST 轮次）

- 仍用同一个 JJ 测试存档、同一缓存，原生 Voxy 0.6.0 与 Sodium 0.8.13，不加载 SeedGen，不手动刷新或生成远处区块。登录后站在 (-8207.5, 414, -2431.5)，固定 yaw=90°、pitch=12°；先只降至 Y190，距实测地表约 16–17 格，再回原机位。此轮是 Voxy 软件渲染诊断，不是开启光影或 256 区块可玩的验收。
- 首轮冷开高处 Voxy 边界计数保持 0；降至 Y190 增到 75，回到 Y414 后仍保留 75。[发布版边界接入源码](https://github.com/xiaoancute/voxy-neoforge/blob/v0.6.0/src/main/java/me/cortex/voxy/client/mixin/sodium/MixinRenderSectionManager.java) 区分原版网格区段的加入/移除。因此开局为 0 不能独立证明版本钩子坏了；同版本在低处确实能增加计数。这个计数也不能直接证明远海缺口的因果。
- 1280×720 原图在相同高空锚点定点比较，RGB 各通道距背景色 (175,207,254) 不超过 10 判为疑似露天空。第三个取样窗 (x1030–1094, y475–499) 首轮 1,268/1,625 变 0，较大取样窗 (x850–1249, y410–529) 7,344/48,000 变 2,792，离开后隔数秒再拍数字不变。画面仍有海面缺口；数值不是全面修复、性能或可视半径。
- 复跑加入同机位等待对照：冷开高处约 42/82 秒时小窗均为 **1,244/1,625**；降到 Y190 后边界同样增至 75，回 Y414 初次抽帧 **1,252/1,625**，再等约 12 秒为 **993/1,625**。大窗则为 7,134、6,385、7,159、4,435。没有重现首轮小窗归零，排除「下去再回来就一定修复」；高处单等这 40 秒也未修同一个小窗。
- 对照复跑前后的原生库，半径 256 外接正方形内 **42,672 个区段键完全相同，新增 0、移除 0**。8 个压缩值不同（6 个 LOD0、2 个 LOD1），全部水平落在距玩家最多 7 个区块的范围内；远处内容未改，同机位的远处画面仍有变化。这个差异属于客户端呈现或由邻近内容触发的选择，不是远处数据重算。诊断不把圆形索引、区段数或天空像素当帧率或可玩面积。两次客户端均正常保存退出，正式存档校验不变。
- 后续先固定同一高度，只改变看看地面再恢复原朝向的路径，分离近景上传和单纯的观察角度/网格队列，再决定要不要做 Sodium 版本对照。没有证据支持降级作为修复，未改集成依赖或第三方二进制，也不做自动刷新或全图重算。

## 只转镜头，不降高度（14:25 CST 轮次）

- 继续使用刚关闭的同一 QA 缓存、同一 Voxy 0.6.0/Sodium 0.8.13，无 SeedGen、无光影、无刷新命令、无新增远块任务。锚点 (-8207.5,414,-2431.5) 与 yaw=90° 不动；入世界 52 秒拍基线，pitch 12°→87° 约 40 秒，再回 12° 并于约 38 和 50 秒后拍摄。日志确认两次相同位置指令，全部遥测样本的 Sodium 边界计数均为 0。
- 同一 1280×720、同一上轮 RGB 阈值，小取样窗背景 1,244→1,253→1,253 / 1,625；大窗 6,172→8,346→10,218 / 48,000。俯视再恢复不是修复：同机位大窗背景反而增加。顶层节点仍为 1,265；这是画面不稳定的证据，不足以分开视锥裁剪、异步网格、LOD 层选择或透明网格。
- 原生缓存只读比较仍是 42,672 键，无新增、无删除；12 处值有变化，覆盖范围离玩家最多 15 个区块，小窗所在远处内容没动。说明复现这种画面变化不必先降到近地，也不必先让 Sodium 边界从零增长。不发布改画质的替代，也不把原生刷新当解法。
- 单客户端已正常保存退出，正式存档校验不变。下一轮优先在控制实际加载版本和帧条件后比较兼容矩阵明确列出的 Sodium 版本，或在现有原生版记录同一批远海可见网格的重复性；若不能得到可重复的小窗与大窗改善，不改正式依赖。

## 单变量 Sodium 发行版对照（14:55 CST 轮次）

- 已按 [Voxy NeoForge v0.6.0 的兼容表](https://github.com/xiaoancute/voxy-neoforge/blob/v0.6.0/README.md#status) 验证官方 [Sodium 0.8.12 NeoForge 下载](https://modrinth.com/mod/sodium/version/S3DUMfBo) 的 SHA-512。仅在同一锁保护的测试运行目录换运行时文件，没改源码编译依赖或正式实例。游戏模组表和实际加载类都只看到 `sodium@0.8.12+mc1.21.1`；Voxy 仍为 0.6.0。
- 同存档、同视距及同一锚点，复现上一轮俯视再恢复的操作，SeedGen 和光影仍关闭。0.8.13 的小窗为 1,244→1,253→1,253，0.8.12 为 786→1,249→1,249（各 1,625 像素）。后一版开局这张好一些，但回头后缺口仍在；大窗 0.8.12 为 3,955→10,214→6,196（各 48,000），不稳定。这是一组顺序测试，类似视野差异不能归成稳定的版本性能收益；没有验 FPS 或硬件 GPU。
- 两次关闭后库对比：42,672 个键不增不减，9 处值变更均离玩家最多 8 个区块，都不覆盖固定远景缺口。0.8.12 也出现在边界计数为 0 时画面仍变化。不能把缺口归成仅有 0.8.13 才会发生的回归。
- 全维度正常保存后退出，原测试版 0.8.13 已恢复，正式档校验不变。后续不再将降级、重刷或全范围重算作为解法；以真正 JJ 水面和远处播放稳定性为目标，先对照同一处粗地表数据与已从真实区块纠正的海面，再逐片去验证，不改原生渲染器。


## 第三处真实 JJ 海面补片与回头后稳定性（15:55 CST 轮次）

- 原生 Voxy 0.6.0、Sodium 0.8.13，同一 QA 档与机位 (-8207.5,414,-2431.5)，yaw 90°、pitch 12°。不启用 SeedGen、光影或全量刷新。按上一轮的缺口屏幕位置预估第三片，中心区块 (-556,-195)，半径 1。在原机位先拍两次（间隔 12 秒），然后通过单票、已有的严格完整区块/光照条件，把真实 JJ 数据交给原生 Voxy。距玩家约 43 区块（两坐标轴最大值），14–16 秒内接收 9/9，无失败。未改变视距。
- 小窗采用原来的阈值和尺寸：1,254、1,254 → 543、543 / 1,625。保持位置和高度只俯视再恢复，回到原角度后为 541、541；原来两块已补海面的小窗全程为 0。实图可见这一片真海面填进去，仍有边缘缺口。大窗为 6,244、6,311 → 6,498、5,486 → 5,020、5,410 / 48,000，不能说整片远海稳定或没有跳变。
- 真区块在 (-8888,-3112) 的 WORLD_SURFACE 高度图返回顶面上方 Y63，OCEAN_FLOOR 返回 Y1；Voxy 新增的 LOD0 在 Y62 为水、Y63 为空气。带补片前的保留库同列无 LOD0，粗层把 Y62、Y63 都采为水；补片后粗层在这两点仍为水。说明粗索引存在不等于正确边界或正确画出来，而不是调用刷新就能修好。
- 关闭后只读签名：42,672→42,967 区段键，新增 295（264 LOD0、31 LOD1）、删除 0、更新 75。游戏全维度保存后正常退出，正式档校验不变。既没改第三方模组，也没有重算或清空缓存。复用正确数据、只定点修缺的办法继续试，下一步要测试冷进存档的持久性，并缩小到真正受影响的海面列，避免为了远景每次都生成一大片完整区块。这轮不是 256 区块全景、开光影或帧率验收。


## 完全退出再进档：已修远海不重新生成（16:25 CST 轮次）

- 关闭前一轮客户端后，从干净 JVM 重新进同一 QA 世界，运行时仍为 Voxy 0.6.0 / Sodium 0.8.13；不加载 SeedGen、不启用预热或补块命令、不刷新、不改变视距。锚点坐标、视野和像素判定与上轮一致。约 48/60 秒拍两次，随后只改 pitch 12°→87°→12°，保持位置和高度，再拍两次。
- 最新补片小窗四次露天空像素为 **543、543、542、541 / 1,625**，与退出前 541–543 一致，接近补片前 1,254 的 **43%**。先前修的两个小窗均维持 0。大窗仍为 5,517、5,415、5,497、5,944 / 48,000，说明补片有效而整片远景仍有缺口、仍会变化。
- 对比彻底退出后的磁盘库：**42,967 个键零增删**，6 个值变化全为离玩家最多 6 个区块的 LOD0，三处远海的缓存均未重写。未见 Voxy Prewarm 或原生自动强制刷新。证明这三块局部数据可复用，不必每次进档重算；不能据此说全半径 256 正常。各维度正常保存，正式档校验不变。
- 下一步缩小为真正缺地表边界的列来测单票预算，另外以同一视角进行光影和硬件帧时间验收。不能用远处粗缓存的索引数代替画面或帧率。


## 自动选一个真正缺的海面区块（18:02 CST 用户要求后）

- 用最近一次正常关闭后的 native Voxy 签名，对固定海面候选检查 Y62；
  有 LOD0 容器就保守跳过，至少存在粗层才进入候选。脚本会跳过已经修过的
  (-556,-195)，选出 (-555,-183)，离固定玩家 42 区块，自动投一个单票；
  不启动 SeedGen、不刷新、不改视距或 JAR。是测试启动器自动安排，不是正式存档后台服务。
- 03:06:09–13（测试服务器日志时区）原生接收 1/1，失败 0；玩家未移位。
  真实地形列 (-8872,-2920) 的地表高度图 Y63、海底高度图 Y32；
  LOD0 为 Y62 水、Y63 空气，更粗层仍将两格视为水。
- 保存退出后缓存 42,967→43,079 个键，删除 0、更新 29；读取新签名再给原候选，
  不会重复安排同一处。原三个已修采样小窗数值 0 / 0 / 543 均不变。
  单块补片仅提供小局部变化，大窗露天像素 5,149→6,243→6,422，
  所以绝不能说整体更好或不卡；应继续定位远处画面的不稳定，而非大量发票。
- 正式档校验不变，QA 所有维度正常保存和关闭。半小时任务仍启用；
  后续按同一单实例给 Voxy 留出测试轮次，验证目标海面改善再扩大，不全量重算。


## 三个单票海面补点（19:06 CST 后的 Voxy 实机）
保持同一固定机位、原生 Voxy 0.6.0/Sodium 0.8.13，不加 SeedGen、光影或全局刷新；
从已落盘的签名选 (-556,-185)、(-557,-187)、(-555,-189)，逐一提交；
三次原生接收均 1/1、零失败。相同取样的大窗露天空 5,341／4,812
变为 2,628／3,474（总 48,000）；小窗 543／259 变为 0／280（总
1,625）。旧的两个已修小窗仍为 0。大窗改善但仍跳变，不算稳定或完整。
正常保存退出后缓存 43,079→43,368，新增 289、删除 0、更新 42；正式档校验不变。
后续只做范围验证和实际视觉，不拿数据增加当成整张图验收。
