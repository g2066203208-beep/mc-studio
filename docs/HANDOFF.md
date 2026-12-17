# 桌面端 / 网页端交接

## 用户目标

GitHub 是整个 Minecraft 工作室的开发中心。代码、需求、研究结论、任务状态、测试证据与产物版本需要在仓库中留档，不能仅保存在某一个聊天里。用户主要游玩并提出需求，助手负责工程工作。

## 接手入口

1. 阅读 `AGENTS.md`、`README.md`、`docs/STATUS.md` 和本文件。
2. 检查当前分支、HEAD、未提交更改及相关 PR，避免覆盖其他会话的工作。
3. Minecraft 1.21.1 / NeoForge 21.1.248 / Java 21 为当前暂定基线。
4. Linux/云端在仓库根目录执行 `bash scripts/build.sh`。Windows 本机可执行 `scripts/Build.ps1`。
5. 云端无需 `local/environment.json`、Windows 游戏目录或用户存档。
6. 完成修改后提交代码并记录结果。具备远程写权限时推送任务分支、创建 PR，核对对应提交的 Actions 结果。

## 当前工作

- 最小 Mod 工程已经在 Windows + Java 21 下构建成功。
- 尚无玩法功能；没有测试源码，不能把 `test NO-SOURCE` 写成自动化测试通过。
- GitHub 专用私有仓库：https://github.com/g2066203208-beep/mc-studio。初始化 PR #1 已合并到 main，合并提交 facfadeeafe4fcfe055d33754259885012196e4d。
- 仓库应包含全部工程文件及 Gradle wrapper JAR；不要上传 local、build、存档或第三方整合包。
- 已验证云端构建：https://github.com/g2066203208-beep/mc-studio/actions/runs/39402002769。对应 PR head 为 11c6feca3e25ca2f5be8e9a86a04a94b756ec036；build 和上传产物步骤均成功。
- 下一任务：根据用户玩法需求实现首个功能，然后独立分支、PR、Actions，再由本机会话进行游戏验证。
- 网页聊天只有实际提供 GitHub 写工具或可写执行环境时才能修改和提交。若只有搜索/阅读工具，明确说明能力缺口，不声称已提交。

## 交付记录要求

每个任务记录：需求、实现、分支/提交/PR、构建结果、游戏实测结果、已知限制、下一步。
游戏启动、完整整合包兼容和本机部署由具备本机访问能力的会话验证；编译成功不能替代这些验收。

## 可复制给另一个聊天

请接手这个 GitHub 仓库的 Minecraft Mod 开发。先读取 AGENTS.md、README.md、docs/STATUS.md 和 docs/HANDOFF.md，检查最新提交与相关 PR，再继续任务。默认 MC 1.21.1、NeoForge 21.1.248、Java 21。使用独立任务分支，构建后提交代码并同步交接记录；明确区分编译结果和游戏内测试结果。

## 2026-10-21：沉浸车辆模型研究 Skill（新任务）

- 用户要求把持续模型研究变为可复用 GitHub Skill；在独立分支 `docs/immersive-vehicle-model-skill` 增加 `skills/immersive-vehicles-modeling/SKILL.md`、真实 OBJ+JSON 的五种车辆研究矩阵、造型/UV/动画/安装契约、原创摩托车示例、纯标准库 OBJ/PNG/JSONC 检查器与单测。
- Skill 和网格检查不是已经创建原创摩托车 OBJ，也不表示 Minecraft、Sable 或公开网页版已通过真实游戏测试；下一位助手在用户要求做摩托车时按 Skill 创建并提供真正可旋转检视的新模型。
- 已有真实 3D 源码 `viewer/index.html`，主要针对 Mustang；如果要预览自己制作的摩托车需扩展支持任意 OBJ+PNG。
- 操作门槛：审查来源许可后使用原创资产；执行自动化测试，再审阅 CI 和 PR。

## 2026-10-21：纠正无缝维度项目路由（以现存 WorldSeam 为准）

- **真实项目是 WorldSeam（界缝）**：`feat/worldseam-standalone` 分支里的 `mods/worldseam/`，独立 NeoForge/Gradle 工程、Mod ID `worldseam`、Java 包 `dev.reme.worldseam`、独立 CI；详见 [PR #21](https://github.com/g2066203208-beep/mc-studio/pull/21)。
- 检查该分支 `mods/worldseam/gradle.properties` 时版本为 **`0.9.0-dev`**；`mods/worldseam/README.md` 记录了 0.8 可编辑维度堆叠和 0.9 双维度区块驻留。PR #21 当时仍未合入 `main`，所以仅查看 main 会漏掉已有代码。
- **禁止另起新 Mod 或平行目录**：此前误建 `projects/seamless-dimensions/` 是检查不完整造成的重复，已撤销。后续唯一开发源在 WorldSeam 原工程分支，不覆盖 0.8/0.9 已有实现、配置或测试。
- 本无缝维度对话只负责跨维度渲染、稳定双维度加载、垂直维度排序与边界映射；不改 NPC、Create/Aeronautics/Sable 网站或 `mod/` 等其他项目。
- **验收状态**：已有 0.8/0.9 功能源码和测试机制，但尚不能宣称完成真正跨维多 LevelRenderer 同帧视觉拼接、完整实体/流体/粒子/光照同步和全兼容。单独检查其 PR、CI、客户端原始截图和日志。

## 2026-12-06：AeroGarage 样板区副本

按用户要求只在独立任务分支保留 [原生结构快照](../projects/aerogarage-townscape/)。原 AeroGarage 审核世界、既有 Mod 和旧工作流未覆盖。导出范围为两个区块的建筑，不含玩家存档或第三方二进制；见项目 README 区分原世界实走与导入后的待测项。

## 2026-12-06：完整云端 Minecraft 实例
如需还原云电脑真实运行环境，不要只安装 AeroGarage 建筑使用的几个 Mod。使用 [云端实例锁定版](../projects/instance-cloud-20261206/) 和独立 Actions 流程。版本冻结为 MC 1.21.1 / NeoForge 21.1.268 / Java 21；这不替其他工程升级加载器。原私人存档和账号不入库。

## 2026-12-06：网页建筑工坊（非串流）
用户明确要求 GitHub Pages 独立运行的建筑小游戏，使用真实资源。入口 viewer/aero-world/builder.html，保留原有托管游戏。使用现存完整实例清单和私有资源导出器，不公开未经授权的 JAR/素材。模板为版本化方案逐块施工；未移植动态方块和 Sable。详细边界见 viewer/aero-world/BUILDER.md。

## 2026-12-08：蓝图同场景创造模式
- 任务分支 `feat/blueprint-creative-play-20261208`：基于 95c31a6676b2 的蓝图库和施工预览，新增 3D 展示区启动按钮、第一人称相机、WASD、飞行/跳跃、碰撞、触屏控制、九格原版方块热栏与拆放。大世界拼装入口也在普通蓝图库启用。
- 当前加载 NBT/材质复用；游玩修改为临时副本，可导出 JSON 差异，退出恢复原始蓝图和楼层剖面。不是完整 Minecraft Java 客户端、没有原生 Mod 机制、多人联机或无限地形。
- workspace-test.cjs 新增单栋与大世界的浏览器回归；发布依赖现有 Pages 资源构建和浏览器验收。提交时尚未完成新一轮 CI。

## 2026-12-11：坚守者娘独立网页角色
- 分支 `feat/werewolf-warden-remodel-20261211`，现有狼人 V6 保留，通过 `viewer/werewolf/?character=warden` 切换。原创 Three.js 网格、像素纹理、层级动画、裙褶、发光感知角、提灯、悬浮巨手；不使用原作者的 YSM 包、贴图或截图作为模型。
- 造型参考：原作者工房 https://gf.bilibili.com/item/detail/1105216046 ，作者动态 https://www.bilibili.com/opus/1043226833002168322 ，立体手作 https://www.bilibili.com/video/BV167dVBCEYx/ ，实物照片 https://3dgo.app/models/makerworld/2673936 。参考作品作者伊洛是哥斯拉嘛及协作者。此为独立重建的初版，不宣称原模型授权、原版精确还原或 Minecraft YSM 文件兼容。
- 新增桌面/移动 WebGL 回归：真实三角形、正侧背截图、巨手移动/隐藏、闭眼和特写；提交时未执行浏览器，发布需通过既有 werewolf-quick CI。未触及游戏 Mod、存档和其它网页资源。

## 2026-12-11：坚守者娘 V2 重塑
- 用户否决 V1 美术效果。对照实体照片正常照明 https://makerworld.bblmw.com/makerworld/model/US759e464760c8d3/design/a283a6dc89836528.png 与荧光照明 https://makerworld.bblmw.com/makerworld/model/US759e464760c8d3/design/2be0f5e248250107.png ，来源 https://3dgo.app/models/makerworld/2673936 。原作者商店注明个人使用，模型库注明保留权利；不下载、转发原作者包。
- V2 增大头部，重做外翻短发、斜刘海、青色发束、镂空十字感知角、细褶金色裙摆、深色外裙、提灯与黄色不规则巨手护甲；替换条纹材质，使用独立32px像素材质组，降低光照强度。V1 以 legacy=1 入口保留，狼 V6 不改。浏览器测试新增 V2 几何特征断言，功能验收不能代替视觉相似度；未实测视觉前不得称为准确复刻。


## 2026-12-17：枯松林真实 3D 合作生存游戏

- 用户已将本聊天目标切换为原创 HOLLOW PINES（枯松林）游戏开发，使用 GitHub。不要恢复已取消的皮肤/盔甲/像素头像任务，不修改其他项目。
- 独立源码：`viewer/hollow-pines/`；首批任务分支：`feat/hollow-pines-3d-20261217`；Pages 目标：<https://g2066203208-beep.github.io/mc-studio/hollow-pines/>。
- 最新要求：真正三维、程序世界和动态昼夜；白天阳光温暖治愈，夜间强心理恐怖，严格零 jumpscare。持续开发到完整发行门槛；不能将“世界第一”作为已验证结果。
- 接续先读 [发行门槛](HOLLOW_PINES_RELEASE_PLAN.md) 和 [进度台账](HOLLOW_PINES_PROGRESS.md)，再读该源码目录 README、QA 和 SOURCES。区分逻辑、真实 WebGL、真实联机与线上验证。
- 本轮已建立真实 Three.js 网格、种子高度场/植被/据点/人物、2–4 人房主权威协议和真实任务控制器；v0.3 正在整合昼夜、声音和无突现敌人。公开信令成功不等于 DataChannel 成功，当前不能声称联机或性能达标。
- 每小时续作已获授权并启用；有独立环境/权限/配额限制时如实保存阻塞。复用既有 Pages 流程，检查队列、避免取消其他任务或重复发布。


### Hollow Pines v0.3 部署后接续（2026-12-17）

PR #208 已合并，游戏部署源码 `07c9fa57b92aefc9002deed6d79081fa2b94c495`，Actions `49863175632` build/deploy success。正式路径 https://g2066203208-beep.github.io/mc-studio/hollow-pines/ 实际可玩；16个资源HTTP/哈希核验通过。23项浏览器检查和同一CI主机两个隔离客户端的真实WebRTC移动/共享物资通过；这不包括跨设备/NAT/四人完整游戏。性能、现有树冠/人物可读性、存档/长期生存、音频听感和实体设备仍未通过。每小时续作已启用。后续从最新main的新分支继续，先读 `docs/HOLLOW_PINES_PROGRESS.md` 和 `HOLLOW_PINES_NETWORK_FOLLOWUP.md`；证据在 `docs/hollow-pines-evidence/`。本次部署后仅补docs，不再触发Pages；下一次实际源码改进按既有发布流程一次合并。

### 枯松林接续（2026-12-17 03:27）
- 新分支 `feat/hollow-pines-canopy-20261217` 基于尚未合并的联机修复 `6e35438`，包含真实松树枝簇几何和 LOD 优化、持久化测试及最新进度。实际 Three r180 核心几何测试通过，未测浏览器/实机；先完成验收再合并、一次部署。详见 [进度](HOLLOW_PINES_PROGRESS.md)。

### 枯松林接续（2026-12-17 05:29）
- PR #210 预发布 49897889378 构建/Node 通过，Chromium 固定墙钟装填断言失败，未执行触屏/WebRTC。继续在同一待合并分支修复短开火输入丢失（RAF 与网络包间锁存），以真实短按、模拟时间和弹药守恒测试复测；详情见进度。不要绕过失败门槛合并或重复部署。


### 枯松林接续（2026-12-17 06:26）
- PR #210 的 49909881366 构建/Node 通过，实际 Chromium 手电筒固定墙钟断言失败。改为状态驱动验证，同时减少固定子步、插值和准星重复地形射线。详见进度。未确认实机画面、触屏/WebRTC或新发布前不合并。


### 枯松林接续（2026-12-17 07:32）
- 预发布 49921302254 原始报告已下载审查，25/25 真实 Chromium 检查通过（含触屏和双端 WebRTC），PR #210 已合并 a062477；性能和美术仍未达标，正式页面直连 DNS 失败。新分支 feat/hollow-pines-cabin-floor-20261217 修正石基与木地板共面深度冲突，添加真实几何回归，待 CI/画面对照后再合并。详见进度。


### 枯松林接续（2026-12-17 08:30）
- a062477 Pages 49932393722 build/deploy success，实际域名仍 DNS 受限。PR #211 地板分支真实 Chromium 25/25、双端 WebRTC PASS，截图仍有点状阴影。续作暖色日照、本地及队友外衣、本地玩家深度遮挡定位环，增加真实 WebGL 帧缓冲回归；保留 PR #211 等本批完整验收后合并一次发布。详见 [进度](HOLLOW_PINES_PROGRESS.md)。


### 枯松林接续（2026-12-17 09:05）
- 用户最新优先级：UI、操作、手机适配，且保留真三维像素美术重做。集中 PR #211；首版 ed2e69a 实际预检49945322771成功，图仍未达审美通过。第二版已重写手机 CSS/指针输入、精简真实地表/木纹、近镜头/阴影更新，新增横竖屏多指浏览器与正确动作采样。以最新head的CI与线上字节为准，不复用旧通过结论。生产a062477尚未替换；当前交互任务在做最终复测，请先读最新进度和PR再继续。详见 HOLLOW_PINES_PROGRESS.md、viewer/hollow-pines/QA.md。


<!-- HOLLOW_PINES_V04_HANDOFF -->
### 枯松林 v0.4 已实际上线（2026-12-17）

游戏源PR211/95d5c2e、发布修复PR212/49af52c8764b585e5c383225a6a505ad8697d2dc均已合并；Pages49960116052完整success。线上build-info已是0.4.0/49af52c；24HTTPS请求/80断言、6项正式页面实际交互均通过。生产Node9/9、Chromium72/72、横竖屏触控、真实双端WebRTC、4静态图+25动作帧齐全，非Hollow16,215文件/64,566,584字节保持一致。看[进度](HOLLOW_PINES_PROGRESS.md)与[证据](hollow-pines-evidence/v04/README.md)。本次后置证据只改docs，不再次发布。

每小时任务继续。PR213的30619cc用角色深度/stencil解决直接敌人透显，户外昼夜与4敌人位置负例已有；CI49960009962仍失败，原因是visual-review调用不支持的low档而等候超时，手机专项未完成。先核对新HEAD并修正确质量接口、完成缺项后再考虑合并；该候选不在已发布49af里。保留双拇指修复，继续树冠/像素美术、性能、实体手机和跨网络四人，零jumpscare，不恢复其他项目，不能称商业完成。
<!-- /HOLLOW_PINES_V04_HANDOFF -->

### 枯松林接续（2026-12-17 09:29）
- v0.4 源码 PR #211 已合并 95d5c2e；证据 PR #212 独立维护。新隔离分支 feat/hollow-pines-local-canopy-20261217 仅修改本地角色前景树冠 shader、相关回归和进度；待实际 WebGL 截图对照与预检。检查现有 Pages 49949672394 后再决定后续发布，勿重复发布。详见 HOLLOW_PINES_PROGRESS.md。

### 枯松林接续（2026-12-17 10:25）
- PR #213 继续基于 4110b6d 修复开孔可能泄露敌人的缺陷，改为实际本地玩家深度模板位；增加 WebGL 负例和户外昼夜/手机尺寸对照。新头待完整 CI 和逐图验收，不合并竞争 #212 的独立发布。详见进度。

### 枯松林接续（2026-12-17 11:31）
- #213 整合最新 main 生产证据，修正无效 low 档：提供真实可选固定省电模式，专项测试验证设置持久化、真实遮挡负例及横竖尺寸同条件对照（含UI）。待新预检及真实图审查，未发布。不得将同机或viewport当作实体手机；详见进度。


- 枯松林 PR #213：dbedd8c 的CI49968794233成功，已实际审图发现手机UI截图为暂停且非粗指针context，树枝仍显宽大三角块。最新候选改为三闭合针簇/每枝、低档保留三尖端，几何预算下降；新粗指针手机画面验收待CI，不合并或重复发布。详见 HOLLOW_PINES_PROGRESS.md。

- 枯松林 PR #213：1780a60 真实CI49976806606成功，实际横竖粗指针游戏HUD无暂停覆盖，四位置敌人直接像素负例通过；日间仍过绿。续作真实树位置针叶腐殖层、道路肩带、湿苔/暖草五类有限像素纹理，真实Three r180三种子哈希与道路/局部性回归通过；本地Chromium策略拒绝导航，新头需CI截图逐图验证，不合并或重复发布。详见进度。


<!-- HOLLOW_PINES_V05_HANDOFF -->
### 枯松林 v0.5 已实际上线（2026-12-17 14:42，Asia/Shanghai）
用户明确继续本恐怖游戏。#213 已合并为 `2c677fa9c9dab7e0c0cea6da59ff6ca814b6faf9`；Pages 49993204896 的 route/hollow-quick/deploy 全 success。生产 Node 24/24、真实 Chromium 81/81、双 context WebRTC PASS、22 动作帧、错误数组空；非 Hollow 的 16,215 文件/64,566,584 字节保持一致。正式域名11个HTTPS资源、9个源码字节对照均通过，build-info已是0.5.0/2c677fa9c9da；云浏览器实际保存→刷新→继续→恢复移动→暂停保存共6项通过。

新增完整单人存档/备份、夜间直接恢复且先暂停、竖屏更宽视野。已两轮亲自审图并将大菱形叶修为分段针叶枝簇。最终预检c7497ad/49992303164为25动作帧，生产2c677fa为22帧，勿混写。详见 HOLLOW_PINES_PROGRESS.md 顶部及 hollow-pines-evidence/v05/README.md；历史状态不代表现在线上版本。商业美术、实体手机、跨网络四人、听感与长期玩法仍未验收。保留零 jumpscare、真实3D、手机操作和既有发布隔离；后置证据只改docs，不重复发布。下一轮从最新main开新分支，先核对线上版本、开放PR和Actions，再做普通野外行走路线的树冠/遮挡及同条件性能改进。
<!-- /HOLLOW_PINES_V05_HANDOFF -->

### 枯松林 · 2026-12-17 14:33

#213 已由并行会话合并 main 2c677fa，Pages49993204896运行中。实际对照原始图确认前景叶片仍大、林下视野不足，续作独立分支 feat/hollow-pines-forest-sightlines-20261217：提高下枝轮、缩短枝幅、原创定向五阶针簇像素纹理及新增回归。候选待真实CI和固定镜头复审，不覆盖并行提交或重复发布。详见[进度](HOLLOW_PINES_PROGRESS.md)。

### 枯松林 · 2026-12-17 16:34

#215 原 head 54da948 预检成功，但实际对照图北侧露出天空，新增四侧/四角48m真实种子地形外延与高低档射线几何回归。保持最新 main 的 v0.5 发布证据；仅候选分支，未发布。新 head 需真实 CI 和图审，容器 DNS、连接浏览器上下文受限。详见进度顶部。


### 枯松林接续（2026-12-17 18:34）
- #215 原8d12474真实预检50011960419成功，已实际下载审图：地形露空修复，前景针叶仍偏大。续作共享高低档地形顶点的种子远景三维林、无阴影及额外碰撞、几何预算与锚定回归。新 head 尚待实际预检及逐图审查，勿提前合并或重复部署。详见进度。

### 枯松林接续（2026-12-17 19:30）
- #215 1382fa63 的50033525073实际CI成功，下载图审仍见巨大前景叶及部分人物遮挡。新候选改为沿枝错列的两闭合针簇、每簇UV、高低档共享外缘、几何预算不增；新 head 需实际CI、固定镜头和手机图审，未发布，勿复用旧验收。见进度顶部。


### 枯松林接续（2026-12-17 20:35）
- #215 原07ed652的50043201789真实CI失败于Node松枝compactness（24/25），浏览器未执行。根因短顶枝的垂向下限不随长度缩小；新代码采用同LOD长度限制、原门槛不变，67种子独立几何数值回放新0失败（非Three/WebGL），新增诊断。等待实际新CI/逐图审查，不合并未验收版本，不重复发布。详见进度顶部。


### 枯松林接续（2026-12-17 21:34）
- #215 原46b8494的CI50054679378全通过并已审实际昼夜、横竖图；仍有粗大平色林地与枝冠遮挡。新候选运行时1024双尺度林地图集（保留512宏观分类和色板），新回归待CI，不改变玩法、现有Pages或其他项目。详见进度。
