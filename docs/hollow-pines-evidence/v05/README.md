# 枯松林 v0.5 · 本批验证证据

记录日期：2026-12-17（Asia/Shanghai）。本目录保存真实隔离预检、正式发布的原始 JSON、选取的实机截图及线上验证记录；没有改写报告结果、重新绘制截图或复制整个原始压缩包。

**PR #213 已合并，v0.5.0 已于北京时间 2026-12-17 14:42 实际发布，正式域名资源与线上操作验证通过。** `preflight/`、`release/` 与线上记录分别保留各自来源，不把 localhost 预检当作正式域名验收。

## 源码与来源

- 合并：[PR #213](https://github.com/g2066203208-beep/mc-studio/pull/213)，正式合并提交 [`2c677fa9c9dab7e0c0cea6da59ff6ca814b6faf9`](https://github.com/g2066203208-beep/mc-studio/commit/2c677fa9c9dab7e0c0cea6da59ff6ca814b6faf9)。
- 预检源 HEAD：`c7497ad`；[隔离预检 49992303164](https://github.com/g2066203208-beep/mc-studio/actions/runs/49992303164) 已成功。
- `visual-review.json` 实际记录的源码为 GitHub PR 测试合并提交 `d17f8718a4682314327a7bc0f902ada1d85dac5c`。它与最终正式合并 SHA 不同，不能混写。
- 原始包：`hollow-pines-c7497ad-preflight.zip`，15,663,786 bytes；SHA-256：`e0cc346b4ace9bc8ab54c4a8289f6504d8a5a8f9203c6c98a4172bdd33ea2357`。此值由实际下载文件计算，原包未重复加入 Git。
- 环境：Google Chrome **158.0.8127.88**，GitHub Actions、SwiftShader 软件渲染。
- 正式发布：[49993204896](https://github.com/g2066203208-beep/mc-studio/actions/runs/49993204896)，最终 SUCCESS；生产报告 source 为 `2c677fa9c9dab7e0c0cea6da59ff6ca814b6faf9`。

## 本批实际改动

本批继续现有三维游戏：重塑松树枝簇的体积与轮廓，调整林地画面和手机取景；保留真实深度／模板遮挡。补齐单人本地记录、刷新后继续、覆盖新局确认、损坏记录备份恢复，并同步夜间恢复首帧的光照与相机。单人记录保留 RNG、噪声、居民敌人、物资、门、任务和昼夜，不使用删掉权威字段的网络快照。AI 演示与联机不覆盖单人旅程。

## 验证结果与准确范围

| 项目 | 本次结果 | 证据与范围 |
|---|---|---|
| 实际浏览器功能 | **81 / 81** 检查通过，未捕获页面错误 **0** | [browser-report.json](preflight/browser-report.json)，运行地址为测试主机 localhost |
| 保存与真实刷新 | **通过** | [save-resume-report.json](preflight/save-resume-report.json)：种子 42，恢复前后模拟时间均 4.20 秒、RNG 均 4039376617、18 名居民敌人；完整状态比较通过 |
| 新局／演示／坏档 | **通过** | 实际 UI 取消新局保留记录；演示及其后台事件保留单人存档；损坏主记录后正常继续入口可恢复有效备份 |
| 夜间记录恢复 | **通过** | 恢复后为 solo 且暂停，daylight 为 0、phase 为 night；相机误差约 6.85×10⁻¹⁴，生命状态 100 与渲染历史一致；按继续后才推进模拟 |
| 触屏输入与布局 | **横竖屏均通过** | [mobile-controls-report.json](preflight/mobile-controls-report.json)：844×390、390×844；真实 Chromium 触摸事件、独立指针、按钮命中及清理；不是实体手机 |
| 合作连接 | **实际 WebRTC PASS** | [webrtc-report.json](preflight/webrtc-report.json)：同一 CI 主机两个隔离 Chromium context、真实 DataChannel、不同玩家；远端移动 128.1126 单位，共享拾取恰好一次，选中 host↔host / UDP |
| 画面与动作取样 | **运行成功，非最终美术通过** | [visual-review.json](preflight/visual-review.json)：无运行错误，25 张实际动作帧；步行 124.8 单位，挥斧冷却覆盖 0.07—0.6033 秒 |
| 本地角色通视负例 | **指定位置通过** | 实际模板诊断通过；四个户外敌人位置新增直接可见 ID 像素均为 0。不等于任意场景没有间接轮廓提示 |
| 帧时间 | **仅记录** | 每组 12 个同夹具 RAF 间隔，SwiftShader 软件环境；不能据此宣称真实 GPU／手机帧率或性能门槛通过 |

## 代表性真实画面

| 图像 | 含义 |
|---|---|
| [forest-review-day.png](preflight/forest-review-day.png) / [forest-review-night.png](preflight/forest-review-night.png) | 同种子、位置与镜头的受控户外日夜画面，均为真实游戏网格。日光已分别稳定至 1 / 0；旧 8842fad 基线夜图仍有 0.02 的过渡残量，不能作为严格纯夜光照数值对照 |
| [pixel-day.png](preflight/pixel-day.png) / [pixel-night.png](preflight/pixel-night.png) | 真实室内日夜渲染，均衡档；暂停设置时间的画面审查夹具，不代表完整生存流程录像 |
| [mobile-portrait.png](preflight/mobile-portrait.png) | 390×844 竖屏触控测试后的实际游戏 HUD，非 Android／iOS 实机截图 |
| [singleplayer-continue-menu.png](preflight/singleplayer-continue-menu.png) | 实际刷新页面后出现的单人继续入口 |
| [singleplayer-night-restored.png](preflight/singleplayer-night-restored.png) | 夜间存档回归夹具恢复后的暂停画面，用于检查首帧环境与取景 |

## 未通过或未覆盖的发行要求

- 未执行真实 Android／iOS 的热运行、系统中断、音频恢复和稳定帧率验收。
- 未验证不同物理设备／不同网络的四人长时合作、全部 NAT 组合和完整合作撤离。
- 未完成至少 10 分钟的指定硬件性能基准、长期资源循环、听感和最终美术验收。
- 记录属于本浏览器的单人本地数据；本轮没有云端跨设备存档、房主迁移或联机世界持久化。
- 功能、截图生成和构建成功不等于用户认可美术，也不等于已达到商业发行品质。

## 正式发布与线上验证

[Pages 49993204896](https://github.com/g2066203208-beep/mc-studio/actions/runs/49993204896) 的 route、hollow-quick、deploy 均 SUCCESS。北京时间 14:42:10 的发布日志确认正式 SHA 已到达 Pages；随后又从外部 HTTP 和线上浏览器分别核验。

| 检查 | 实际结果与来源 |
|---|---|
| 正式发布源 | `2c677fa9c9dab7e0c0cea6da59ff6ca814b6faf9`；[metadata.json](release/metadata.json) |
| 正式版本复测 | Node 24/24，Chromium **81/81**，WebRTC PASS，**22** 帧动作；[browser-report.json](release/browser-report.json)、[visual-review.json](release/visual-review.json)、[webrtc-report.json](release/webrtc-report.json)。这与预检的25帧是两次独立采样 |
| 生产存档与手机 | [save-resume-report.json](release/save-resume-report.json)、[mobile-controls-report.json](release/mobile-controls-report.json) 均通过；夜间恢复daylight=0、先暂停、相机误差约4.97×10⁻¹⁴ |
| 发布隔离 | [manifest-verification.json](release/manifest-verification.json) verified=true；非Hollow的16,215文件、64,566,584字节保持一致。[route.json](release/route.json) 与 [provenance.json](release/provenance.json) 保留基线和源树身份 |
| 正式HTTPS | [online-http.json](online-http.json)：11个URL均200；build-info版本0.5.0、releaseId=2c677fa9c9da；9个JS/CSS与发布提交逐字节一致，HTML/importmap缓存标识正确 |
| 正式页面操作 | [online-browser.json](online-browser.json)：实际进入单人、保存退出、刷新、继续、恢复后移动和再次暂停保存6项通过；恢复前后15:24/00:12、26m、生命100、弹药2/18、任务相同。移动后为29m/15:25；退出时保持暂停，避免测试人物自行死亡 |

生产证据原包：[artifact 17088566084](https://github.com/g2066203208-beep/mc-studio/actions/runs/49993204896/artifacts/17088566084)，SHA-256 `8998d117456b8a283ca9081147bbc571c0f644aea994cd7719d86f0e54d9c9cf`，下载后已核验，未重复加入Git。正式页面交互来自云Chrome，没有注入隐藏游戏状态或改写存档；当前浏览器声音保持关闭，因此不把本次操作视为听感验证。

## 本目录副本的尺寸与 SHA-256

以下副本直接来自上述原始包。摘要标识本批具体字节；不作为额外功能测试。

| 文件 | bytes | SHA-256 |
|---|---:|---|
| [browser-report.json](preflight/browser-report.json) | 39,034 | `66c35b169bf3ba9bf89a959692d7cf01268ace6001b4694a7e2647eb5a3325f6` |
| [save-resume-report.json](preflight/save-resume-report.json) | 596 | `d6798ebc7b74187f5c8f2a8de05289e757c59d6bcb950e76758b5948b2f81632` |
| [mobile-controls-report.json](preflight/mobile-controls-report.json) | 14,683 | `5c7bedd1a9d31b3ffe91c6b288753acacc790cdd4a2ba9167662ef481d252145` |
| [visual-review.json](preflight/visual-review.json) | 108,017 | `bab70968500cf55b801e45b9724985eb2e7300eb4336d2249703adab3672dff4` |
| [webrtc-report.json](preflight/webrtc-report.json) | 4,955 | `9502e96afb954497a38b540fb108f247e5a76b59900011d74859827a004da56c` |
| [forest-review-day.png](preflight/forest-review-day.png) | 219,206 | `192a9b10eeeff9bf474e13e882e95db9b767faa9ed50dd633eda5d1834f7152f` |
| [forest-review-night.png](preflight/forest-review-night.png) | 215,945 | `a4cd486642d9c77d605f760f1532bc758ed626331ed45270710e77be7c3a0630` |
| [pixel-day.png](preflight/pixel-day.png) | 283,003 | `8bdb594f054dd723c58c3bae21045617af9c5a1aeda4e93cb47ff1dc5fd06afb` |
| [pixel-night.png](preflight/pixel-night.png) | 336,703 | `3e008d94af6f142731f506e094bf393ebe5b1b2b47989a941ad7d4bf79494f12` |
| [mobile-portrait.png](preflight/mobile-portrait.png) | 110,959 | `9fe6d29101ef8b2101edfb454aec6ce399755671ba8773d478f6ca574c89a13e` |
| [singleplayer-continue-menu.png](preflight/singleplayer-continue-menu.png) | 729,715 | `0fabf280e17b1eb8cbfc1c9adfb778bb106b87469894990e8ab1615451759692` |
| [singleplayer-night-restored.png](preflight/singleplayer-night-restored.png) | 187,471 | `d468a302fe4fe6eabecab9f2d6395ae341dde9a931d14f90c2e18eaf6c195815` |
