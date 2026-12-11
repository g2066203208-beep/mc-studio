# 40×40 天堂与航空学：只从源码运行的 QA 分支

基线是 `a7157a8efcddf4850aeed39bef9982211f422a38`。将此前 R37 试验的 66 个 Java 文件和两组 Mixin 声明与现有公开源码合并，不能据此宣称功能已恢复。默认公共分支不受影响。新增编译依赖是已有上游 Sable 2.0.6 及其声明附带的 Companion 1.6.0，旧 Real Walkers JAR 不在编译路径或模组目录。

- 先按本工程 `QA.md` 准备合法依赖，只把可回滚测试世界复制到 `live-qa/saves/SourceHeavenQA`。
- 用 `gradle -I qa/source-client.init.gradle -PmodDependenciesDir=/path/to/third-party-mods -PqaWorld=SourceHeavenQA -PqaWideHeaven=true runClient`。试验入口 Y224 不改正式云门 Y319。
- 在同一 QA 存档和独占客户端用 `qa/heaven-physical-view.sh` 测真实破口、步行接近、100 个目标区块、主世界云、实际登上 26×37 格载具、连续跨过。脚本需要在一次性 QA 存档中启用指令，并提供 `D` 输出路径、客户端 `DISPLAY`，以及把客户端控制台保存到 `D/live.log`。不能将脚本应用于正式存档。
- 录屏需验证口侧没切维时有清楚的真实地形与云，实际步行登船，船尾清线且玩家进入主世界后仍站稳；任何一次没有全部实际发生，都不能称完整无缝。另验光影和无玩家目的地的普通实体。

历史 R37 虽有真船、58 刻真实脚底接触及释放，船下降到约 Y128.3 后一直停在接缝附近，超时未见完整跨界。R38 是把这条路线迁到不封装模组的可复现源码入口，并不是行为修复或默认分支发布。

## 第一轮源码实机

R38 已实际从编译目录启动，并在隔离存档用生存输入击破天堂玻璃。客户端保持在天堂，接收对面的 100 个真实区块，上传 425 层网格，并记录了原版主世界云层绘制。录屏的第一机位俯角过大，脚下石台挡住中央视野，不能作为双向景色还原的证据。26×37 载具为 Sable 原生 1392 方块，真实登上后保持 27 刻原生接触触发释放；约 Y128.3 停住，尾部没过，明确失败。原存档 87 项校验全同。此次未验证光影。
R39 更换站位与俯角，转镜头不用传送命令；在历史停止高度对两边原生方块碰撞做两次只读扫描。脚本对未完成跨界返回失败，不再把录制结束的 0 当成功。

R38 测试存档方块扫描确认破玻璃时临时加入的踩脚石留在船底下方 (1, 126, 0)，其余测试摆设与落地后自动复原的玻璃不混报。R40 版在走上泊位之后、开始连续录制之前，只清理这一块 QA 踩脚石，然后仍用原生物理测试。当前仍待运行复核。

## R40：大型载具物理跨界通过，画面验收未过

- R39 两次原生扫描证实目标取样范围中没有实体方块碰撞，而天堂一侧的踩脚石 (1,126,0) 仍位于船底下。R40 仅在这一试验去掉石头，船继续正常下沉并清尾，说明停船是测试布置问题。
- Y127 天堂→Y224 附近主世界原生航空学船共 1392 方块。跨界 30 刻，30 刻甲板接触；船和乘客为同一身份，位置、乘客速度和船的线/角速度报告误差为 0。到达后 24/24 刻仍原生触地且存活，测试脚本退出 0。
- 录像未达到视觉验收：门边主要看到天空和台阶，切换有明显视角折转。不能用截图或物理指标宣称看清真实地表与云且全程无闪。当前用软件渲染，帧追踪仅 CPU 回调；本轮关光影，没验反向、到达后独立走跳或无玩家目的地。
- 仅隔离存档，不动正式安装；原 87 保存文件 SHA-256 全部一致。R41 在隔离配置试验关闭 Real Camera 视角绑定，将观察端前沿做成透明实物玻璃，并在稳定落脚之后走几步，区分主世界景色构图、相机旋转和实际载人。关闭 Real Camera 的结果不能冒充兼容验收。

## R41：复现载人成功，但确实录到了加载界面

真实甲板接触 31 刻后释放，跨界 30/30、抵达后 24/24 原生脚底接触；但连续录像有“加载地形”，窗口也仍主要是天空。日志确认目标世界已复用且目标区块已在客户端，首批预编译网格却约 2.98 秒后才提交。原因之一是宽窗口把空中到达相机与地表网格锚点用同一高度界限：目标 Y224 与地表约 Y63 相差约 161，超过原 96 格限制。R42 保留数据复用和窄门原 8 格边界；对同一已确认目标世界及横向区块范围内的宽门，使用真实玩家视线附近的合法相机，防止过高的到达点挡住首帧提交。新增八例自动回归已通过。这不是简单隐藏加载界面；原逻辑仍要求目标世界、实际 chunk 和首帧网格都就绪。视觉修正待 R42 实机核实。

### R42 连续实录与 R43 远景对照

R42 修正高度后，实际目标网格在约 153ms 内赶在原版加载画面之前提交。原始连续屏录的跨门段逐帧检查未见加载界面，船尾清线，抵达后原生脚底接触 24/24，实际走了几步。仍有镜头跳变，门口远景没拍清；这一趟不是全功能无缝，没验证反向、光影或载其他实体。未生成包，正式实例未改。

R43 检查另一独立原因：高空透视的对面地表比来源世界正常雾距远。用 `-PqaWideTargetFog=true` 时只在无光影的窗内异世界网格绘制中，根据真实目标相机与目标地表高度计算雾区；绘制后立刻恢复起始和结束距离，来源世界与跨维后正式渲染逻辑不变。测试中只比较真实网格，不改尺寸、不画假地形。三个离线检查已过，实际窗口效果待验。

### R43 failed; R44 occupied regression
R43 stock-renderer fog trial logged 80 to 219 blocks with 425 submitted layers,
but the portal edge screenshot still lacks recognizable remote terrain. Do not
enable as a fix. Same hull did transfer with 30/30 native straddle contact and
zero transfer-state error; destination deck was only 17/24. On arrival the
client found the native vessel but not its foot collision from the first pose,
then abandoned at squared displacement 2.536 from the stale arrival point.
First eligible destination frame submitted at 208 ms; this log does not prove
no visual flash or uninterrupted playback.

R44 keeps the destination UUID, bounded timeout, no-snap handshake and actual
same-column collision test. It separates horizontal departure from bounded
vertical movement while the receiving ship descends; the branch rejects jumps
before taking ownership. Fog trial disabled for regression. Live verdict pending.

### R45 reproduction tool (opt-in; no change to normal rendering)
Use `-Dnativecloud.wideTargetTerrainSampleQa=true` for the isolated stock
renderer. Once per prepared wide Overworld scene it queries samples from
real terrain section meshes near the terrain anchor using the live aperture
stencil, once with source depth and once without. Both queries disable color
and depth writes and are read only when available. A positive stencil-only
result and zero depth result points to source depth occlusion. Two zeros
require checking the camera projection, stencil coverage and section selection;
this is not a terrain visibility pass, and the diagnostic frame is not usable
as a performance benchmark. No shader-pack path changed. Do not hand out this
instrumented run as the final visual deliverable.

R44 live result: manual board of the same 26×37 aircraft, straddle 30/30,
tail clear, exact transfer position and momentum, destination deck 24/24,
rider alive, and actual movement after the contact window. First prepared
destination frame callback at 300 ms; do not call it no-stall. The 25 s
uncut recording still shows the dock/glass obscuring the panorama and an
obvious light change at the seam. Forward-only without a shader pack.

### R46 active animation stack, R47 repeated stationary overlap
R46 verified both resource packs and the independent source-built camera bridge
in the same client session; native aircraft transfer retained deck 24/24. Its
unobstructed dock still shows predominantly sky before crossing, not an approved
panorama. Natural native lighting differences are not a failure. No binary
managed by this project was built or replaced.

R47 adds the opt-in `nativecloud.sableSeamParkQa` physical throttle and
`nativecloud.portalComparisonLongGate` for a disposable test. Expect
SABLE_PARK_HELD at phases 0 and 2 for 600 consecutive server ticks each (with
measured low movement, geometry straddling and a single hull UUID), around a
full source-side retreat, before any handoff. After 24/24 native destination
contact the caller may walk. The control sends Sable velocity corrections,
not a hull position override, player teleport, forced attachment, or pause.
Long gate/prewarm windows are QA-only, not a production occupancy lease.
This test is not a claim of remote half rendering, a real commanded round trip
after transfer, cargo or non-player entity preservation; those still need tests.

R47 result: native contact released the 26×37 hull after 28 support ticks,
but the tail cleared before even the first 600-tick hold. Test aborted (43);
the 116 s QA capture is not a maneuvering or lighting acceptance video.
R48 uses extents measured from the assembled non-air cells, commands a slower
approach, and logs measured minimum, maximum and midpoint, plus actual and
requested vertical speed to distinguish a wrong reference from braking lag.
The R48 source client started; result pending. Official QA input save: all 87
baseline checksums match. Project mod binary: unchanged.

R48 result: real hull bounds and physical braking worked. Same 26×37 hull
held two stationary straddles (600 consecutive ticks each, rider contacted all
600 each); in between the whole vessel retreated to source, then approached
again. Forward transfer occurred, but destination contact was 23/24, so the
suite correctly exited 43. The 116.2 s uncut no-shader video had long sky-only
segments and was delivered as requested, not as compositing acceptance.

R52: rear third-person, solid berth, the exact same 26×37 hull and rider did
reach the Overworld. Native deck contact was 294/294 straddle ticks and
24/24 initial destination ticks. Recorded 59.63 s uncut; real ocean becomes
visible after passing, but the portal preview still lacks a clear destination
scene and the camera later clips into the character. This was not a two-way,
rotating, shader-pack, or visual seamlessness pass.

R53: targeted Heaven-to-Overworld descent, real 26×37 hull and rider; same hull
and player landed, with 24/24 post-transfer deck contact. Logs explicitly
confirm the previous camera window rejected the tethered camera (position
29.17,232.72,0.32; rider block y217); after proof of the actual prepared
rider column, a prebuilt real target scene submitted before receiving UI
at 227 ms. Every frame at 49–55 s was reviewed, no ReceivingLevelScreen.
R52 preceding capture did show it around 49.9 s, not a visual pass. R53 still
shows a short destination hull draw gap and inadequate gate-side terrain
view; this is therefore a no-loading-screen check, not a seamless route pass.
Only the third-person QA path exercised, shader pack off.

R54 changes the isolated third-person Heaven descent to a real Overworld Y120
aperture, with source and target pane heights driving the exact same hull
translation (-7), rather than a handoff at a stale Y224/Y319. A narrowly
scoped camera eligibility check uses the tethered player's distance to the
aperture, so a 23-block camera boom alone cannot make a truly visible aperture
ineligible. Test flags include -Dangelgate.altitude=120; no production save
or default changed. Inspect true pre-crossing terrain, followed by the aircraft
and player arriving near Y120. This change is not a claim that visual overlap
or aircraft rendering across both dimensions now passes.

R54: source plane Y127.125, target plane Y120.125, delta Y -7. Actual
pre-cross third-person frame from Heaven shows true Overworld water and
icebergs within the lower opening. The same hull and rider descend, exact
transfer state, 24/24 native contact after crossing. All frames in 27–34 s
were reviewed: no terrain-loading UI, but a short gap in target hull drawing
remains; the far portion of the gate is not filled by target scenery. 38.6 s
uncut QA recording and source-side capture delivered to owner, diagnostics only.

R54 logs explain visual reloading: gate viewport compiled 10x10 chunks
(425 real layers); then ship prep installed a separate 4x4 arrival stage
(70 layers). Same Overworld ClientLevel was reused on crossing, but Iris
reinitialized render pipeline and Sable rebuilt destination rendering.
R55 makes the wide survey a distinct, bounded render-only owner when a real
matching narrow arrival streams. Only use it while authenticated current
gate snapshots are fresh, with matching connection, source and target, and
coverage. Dispose after gate close/source change. Test uses Y120; it does
not yet promise stable ship mesh on first destination frame.


### R55 measured / R56 test
- R55, opt-in: third-person physical descent, 26×37 vessel, 40×40 gate, Overworld Y120. Player and same hull reached the destination with zero measured transfer-coordinate/velocity errors and 24/24 native deck ticks. Open aperture continued using the 100-chunk survey during 16-chunk occupied prep; first destination frame submitted 70 near layers. Around 29s in the continuous capture, no loading screen was visible in frame contact sheets, but the ship disappeared briefly and terrain narrowed. Not seamless. Render callback max interval 218.774 ms in this run, not GPU present timing; no shader-pack or general performance claim.
- R56 test flags add `-Dnativecloud.portalCarryWideSurveyQa=true`: transfer a verified survey's mesh ownership, not chunk ownership, into the same authorized arrival. Restrict supplemental drawing to outside the near core and to uncompiled live sections; far-only drawing is explicitly excluded from loading-readiness evidence. Keep the existing bounded carry expiration and cleanup. Package/save untouched. Judge actual frames, not just submitted meshes.


### Retained live renderer gate (2026-12-11)
- The current `PreparedPortalRespawnMixin` changes only `new ClientLevel` in vanilla `handleRespawn`; `SceneClient.adoptPreparedLevel` attaches the shared live `LevelRenderer`. R55 logged outgoing Iris pipeline destruction and a temporarily missing Sable hull. Retaining distant meshes (R56/R57) is a control, not the solution. Visibility of the loading UI is not an acceptance criterion on its own.
- Upstream comparison: Immersive Portals 1.21 `ClientWorldLoader.java:61-66,380-458` retains per-dimension worlds and renderers; `teleportation/ClientTeleportationManager.java:443-498` selects the existing destination renderer and lightmap and rebinds the actual local player/vehicle. Its ordinary-vehicle code is not Sable support. Use this architecture as reference, do not copy code wholesale.
- Next implementation: one authenticated portal session owns active and remote worlds, per-world live renderer, chunk/entity feeds and light/shader state. Before crossing, the target view must use that same prewarmed live renderer, including visible target sections and Sable data for the same hull UUID. Add a dedicated client/server commit for portal crossings; keep vanilla transitions unchanged for non-portal travel. Switch references at a frame boundary while preserving camera interpolation and player/hull identity. Keep both dimensions active while straddling, clip both halves, and never duplicate simulation authority. Cancel/wait when destination is not genuinely ready. Readiness cannot be a timer or distant proxy draw.
- Gate before calling this complete: per-world instance and GPU resource generation IDs remain stable from preview through main view (excluding deliberate resource reload); no portal-path vanilla respawn or pipeline destroy/create at crossing; actual native hull draw on first arrival frame, continuous camera, native deck contact and visible target terrain verified in real third-person frames. First prove Y120 down and back, then Complementary and occupied straddling/rotation. Each isolated test produces a source revision, timestamped checks and uncut video; no modification of original save/pack.


### R57 result / R58–R59 scene adoption
- R57 fixed the rectangle center match (minimum chunk indices differ). In third person on the actual Heaven Y127 → Overworld Y120 route, 199 far meshes survived into the live arrival along with 70 near layers; actual vessel and rider arrived, 24/24 native deck ticks. The ship disappears briefly near 30s despite mostly continuous terrain, so still not seamless. CPU render callbacks reached 295.064 ms in this software-rendered run, not a GPU display measurement.
- R58 uses the aperture's actual live ClientLevel for arrival if all authoritative near chunk payloads exactly equal the already-prepared corresponding chunks. Incompatible/core changes keep the tested fallback. Hash provenance: R58 started compiling the initial promotion before the final core-readiness guard was written. R59 builds a5fb6b934c7851a89f64ee297649aa20d4042ca7 with the finalized partition; distant geometry cannot satisfy readiness. Neither test yet bypasses the shared native renderer lifecycle. Record the observed promotion/fallback and actual frames separately.


### R62 measured: retained renderer and live block updates
- Exact source `9ff418032563e1c1b31969ef16f5904250182c09`, isolated third-person descent at Overworld Y120. Sixteen genuine destination red-wool updates reached the still-in-Heaven client; four render sections recompiled. The red marker was not visibly identifiable from the setup camera; do not claim visual proof.
- The exact destination native `LevelRenderer` identity was observed at preparation and adoption without a second `setLevel`, and the verified 10×10 destination world was reused. This excludes shaderpack reuse, native ship resource continuity, and a dedicated player transfer protocol.
- Actual 46.13-s third-person capture dropped to a low camera briefly near 39s and the hull vanished before rebuilding. Native deck contacts were 18/24, a regression from R59. Debug CPU callback maximum was 324.9 ms, not presentation timing. No seamless claim. Keep this failed recording uncut, improve camera and hull continuity before broader rotation. Formal pack and save not replaced.
