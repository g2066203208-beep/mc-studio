# Hollow Pines 0.4 · 当前审查状态

日期：2026-12-17（Asia/Shanghai）。最新开发在 PR #211，生产尚为 a062477。以下当前记录优先于后面的 0.3 历史文字。

## 像素渲染首版 ed2e69a

[隔离预检 49945322771](https://github.com/g2066203208-beep/mc-studio/actions/runs/49945322771) success；Node 8 个测试入口、真实 Chromium 26 项检查通过、页面异常 0。同一 CI 主机的两个独立 Chromium context 建立实际 WebRTC 通道并验证移动和共享物资一次领取；不是跨设备/跨网络测试。

[完整原始产物 17067266740](https://github.com/g2066203208-beep/mc-studio/actions/runs/49945322771/artifacts/17067266740) 共 31 件文件，ZIP 11,118,991 bytes，SHA-256 `6f9fbbfe1591f5deecdc2a550086a254097232e3dd317582d3d73b0238d226ee`。已实际下载并查看昼夜、近景、阴影诊断和动作帧。结论：不是美术通过。仍有过密地面格块、重复木纹、偏远镜头和手机中心 HUD 遮挡。

首版动作证据不合格：行走后半段撞墙位置不变；斧击采样漏掉主要动作，仅取得少数收势帧。新版 `visual-review.cjs` 改为先寻找无碰撞走廊，再对正常游戏输入产生的每个真实渲染帧取样，记录时间、人物位置、冷却和 `actor.userData.pose`。不直接写动作或胜利状态。

首版日景在画质改变后未等待新统计与屋顶稳定，导致首图仍标 auto-low，其余为 balanced；不能当作严格同档阴影对照。新版明确等待 balanced、屋顶淡出和连续真实帧后再记录。

性能未通过：首版软件渲染的 day 样本 0.7 FPS / 1414 ms（含切档/初次渲染影响），后续 balanced 夜景约 2.3 FPS / 439 ms。没有据此声称在真实手机或硬件 GPU 上流畅。

## 本轮第二版待验收内容

- 手机界面整份 CSS 重写，折叠任务/设置/装备，中央留空；横竖屏、滚动菜单和安全区域独立布局。
- 两个摇杆各自持有真实 pointerId；右摇杆只瞄准；攻击按键支持短按锁存和持续按住。pointercancel、lostcapture、blur、pagehide、地图、尺寸变化清理输入。
- 浏览器手机测试新增横屏 844×390 与竖屏 390×844：菜单可达、44px 触点和命中、布局不重叠、双摇杆、第三指攻击、松手保留另外两指、原生触摸取消、blur 处理、短按一发、装备与地图。
- 第二版木纹稀疏化、地面连续色块、窄枝簇、较近镜头、遮挡变化即时刷新阴影及奶金灯色。必须依据新 Actions 截图判定，不能继承首版的通过。
- 当前原始材质已停用照片 PBR，构建不再下载它们，保留历史来源清单。版本改为 0.4.0。

## 复现

`npm ci --ignore-scripts && npm run build && npm test`。实际浏览器脚本 `tests/browser-smoke.cjs` 调用 `tests/mobile-controls.cjs`，随后执行 `tests/visual-review.cjs`。既有 `.github/workflows/hollow-pines-preflight.yml` 负责真实 Chromium/SwiftShader 与原始产物留存。

不将触摸仿真当作实体 Android/iOS 验收；不将模拟音频图当作听感；不将一两个 FPS 采样当作性能基准；不将功能 CI 当作审美认可。

---

# 以下是保留的 0.3 历史记录

# Hollow Pines 0.3 · 验证记录

记录日期：2026-12-17（Asia/Shanghai）。本记录区分当前版本逻辑测试、真实浏览器观察与旧版本构建结果；未执行或未成功的项目不会计入通过。

源码已有 [1c7c94b 检查点](https://github.com/g2066203208-beep/mc-studio/commit/1c7c94b)，发布工作位于 [PR #208](https://github.com/g2066203208-beep/mc-studio/pull/208)。**v0.3 独立安装/构建已通过，尚未发布到 GitHub Pages；线上验收仍待完成。**

## v0.3 已执行的逻辑检查

| 项目 | 结果 | 证据与边界 |
|---|---|---|
| 共享模拟 | **17 项通过** | `tests/sim.test.mjs`；包含昼夜、天气连续性、开场安全与无临时刷怪规则 |
| 联机协议 | **7 项通过，模拟传输** | `tests/network.test.mjs`；内存 Peer 替身，不能证明真实 DataChannel |
| 三维几何与关节 | **2 项通过** | `tests/world3d-geometry.test.mjs`；真实网格、实例植被、地标、屋顶/墙体、门和关节变换；不等于画面审美或性能通过 |
| WebAudio 图与生命周期 | **10 组断言通过，模拟音频图** | `tests/audio-graph.test.mjs`；包括环境同步、鸟鸣调度、禁用惊吓提示、渐变、音源上限、静音和释放；未验证实际声音输出或听感 |
| 实际演示控制器，种子 73013 | **通过** | **87.40 秒**完成；两名 AI 撤离；10 次射击、5 次击杀 |
| 实际演示控制器，种子 42 | **通过** | **88.53 秒**完成；两名 AI 撤离；6 次射击 |
| 音频世界数据回归 | **通过** | 实际世界结构与客户端调用兼容；该项同样不是听感验收 |

`tests/client-demo-result.json` 已由当前 `node tests/client-demo.test.mjs` 的真实输出更新。两局都从实际客户端声明的 **17:12** 开始，初始日光权重约 **0.9817**；都在 **69.02 秒、19:30 左右**进入完整夜间，然后完成撤离。燃油、保险丝、设备启动、完整的 **60 秒信号阶段**与战斗均通过模拟规则执行，没有直接写入胜利状态。

上述“两名角色”均为明确标记的 AI。它们完成任务不构成两个真人或两个设备联机成功的证据。

模拟覆盖种子 **0、1、42、73013、73014、912345、4294967295**：布局复现、目标可达、高度连续、地基平坦、物资与交互点可行走，以及碰撞、弹药、救援、撤离和快照。新检查确认午后干燥开局、暮色/午夜/黎明数值连续、环境读取不改变 RNG、敌人预置在所有出生点至少 620 模拟单位以外、夜间只调度已有居民步行、到达保护和近战前摇。没有穷举所有可能种子。

## 真实浏览器与性能：部分通过，仍有未结项

| 项目 | 当前结论 | 具体观察 |
|---|---|---|
| 三维场景与基础交互 | **部分手动验收通过** | 已确认真实三维画面、移动、拾取与射击消耗；没有把旧二维检查当作当前证据 |
| 低档像素日间性能 | **观察记录，未达到整体流畅验收** | 云浏览器 **681 × 468** 的日间画面约 **11–13 FPS**；诊断快照含 13.3 FPS / 75 ms |
| 高档性能 | **仍需优化** | 另一轮云浏览器观察约 **1.8 FPS**；档位、视角与负载不同，不作为统一硬件基准 |
| 最新调色及树冠修改 | **已实际查看，仍属开发美术** | 已查看精细档日间和深夜场景，实心树冠不再消失；保留真实截图，尚不称发行品质 |
| 完整桌面、触屏及一局流程 | **待完整浏览器复测** | 部分交互成功不能替代全部操作和完整任务验收 |
| 正式 Pages | **尚未部署** | 无 v0.3 线上发布成功结论 |

基础交互记录：按 S 约 1200 ms，玩家从 `(1129, 921)` 移动至约 `(1101, 1003.9)`；拾取弹药后备用弹药 `18 → 26`；按空格后已装填弹药 `2 → 1`。这些是对应操作的结果，不代表所有武器、触屏或联机已通过。

性能数值来自具体云浏览器场景。联机失败时的客机诊断还记录过约 **1.2 FPS**，因此不能把单端日间 11–13 FPS 扩展为所有场景的保证。后续需记录最终版本、档位、分辨率、设备/渲染器、场景和连续帧率，再判断是否满足发行要求。

## 真实 WebRTC：INCONCLUSIVE，未通过

证据：[v03-cloud-webrtc.json](../../docs/hollow-pines-evidence/v03-cloud-webrtc.json)。测试使用真实云浏览器的两个标签页，观察到：

- 房主创建房间成功；双方均已有本地与远端 SDP。
- 两端 ICE 候选收集达到 `complete`，但 RTC / ICE 状态仍为 `new`，DataChannel 为 `false`。
- 没有选中候选对或 DataChannel 打开的成功证据；加入方随后超时。
- 未完成两个独立玩家的同步移动、共享拾取或合作撤离，因此**真实联机不能标为 PASS**。

当前不能断言失败一定由云环境、NAT、公共服务或应用代码中的某一个因素导致。跨设备、不同网络的连接仍需独立测试，游戏音频听感另行验收。

## 旧构建证据的版本边界

**v0.2** 的隔离发布目录曾实际通过 `npm ci --ignore-scripts`、`npm run build`、当时的四文件 `npm test` 和开发服务器 HTTP 检查；构建下载并核验六个材质文件，准备 14 个 Three.js 附加模块，15 项 HTTP 资源返回成功。

这些结果保留为依赖与打包流程的历史证据。**v0.3 已另行实际通过独立目录 npm ci 和 npm run build**：六个官方材质 SHA 校验通过，14 个 Three.js 附加模块就位，六个本地 JS 的 importmap 和 CSS/入口版本标识通过检查。游戏五个测试文件分别执行通过；正式浏览器 CI 与 Pages 仍待最终部署结果。没有继承 v0.2 的线上通过标记。

## 复现与剩余门槛

在 `viewer/hollow-pines/` 完成构建后执行：

```sh
node tests/sim.test.mjs
node tests/network.test.mjs
node tests/client-demo.test.mjs
node tests/world3d-geometry.test.mjs
node tests/audio-graph.test.mjs
```

`tests/browser-smoke.cjs` 准备了 WebGL / 三维网格、种子切换、桌面与触屏操作，以及两个独立 Chromium context 的实际 PeerJS 连接检查。它需要 HTTP 服务、`playwright-core` 和 Chrome/Chromium。例如开发服务器运行后：

```sh
HOLLOW_PINES_URL=http://localhost:3000/ CHROME_BIN=/absolute/path/to/chrome node tests/browser-smoke.cjs
```

脚本未完成连接时必须记录 **INCONCLUSIVE**，不能计作多人通过；连接建立后出现同步或重复领取错误应记录 **FAIL**。即使两个同机 context 通过，也不能代替跨设备、跨网络验收。CI 证据保存在 `hollow-pines-qa/`，上传为 `hollow-pines-browser-qa` artifact；实际执行结果出现前只把这些视为验证计划。

发布前继续完成最终构建、最后画面修改的视觉复核、可玩帧率、真实听感、触屏与完整流程，以及真实合作连接。发行要求见 [HOLLOW_PINES_RELEASE_PLAN.md](../../docs/HOLLOW_PINES_RELEASE_PLAN.md)。

## v0.3 最新手动观察

最终树冠模型与调色在真实 WebGL 浏览器中显示，已保存 [午后游戏画面](../../docs/hollow-pines-evidence/v03-day-local.jpg) 和 [深夜环境预览](../../docs/hollow-pines-evidence/v03-night-local.jpg)。夜图是菜单明确标注的 23:00 环境预览，不是完整一局录像。再次实际操作 S 移动、E 拾取和空格射击，UI 显示备用弹药 18→26、已装填 2→1；按 R 开始装填、Esc 暂停；声音开关状态正确切换。操作日志只证明这些步骤，真实听感仍未验收。
