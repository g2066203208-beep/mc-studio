# Hollow Pines · 联机后续检查

记录日期：2026-12-17（Asia/Shanghai）。本次只读审查与本文档写入；没有修改生产运行代码、创建测试房间、调整网络配置、重启或取消部署。

部署源码为 `07c9fa5`，Pages 构建记录为 [49863175632](https://github.com/g2066203208-beep/mc-studio/actions/runs/49863175632)。该次 build/deploy 已成功，真实 CI 结果已下载，见文末部署后补充。下文保留此前失败的诊断和未经证明的根因边界。

## 结论边界

云浏览器记录证明双方已经获得本地及远端 SDP、ICE 候选收集完成，但没有选中候选对或 DataChannel 打开的成功证据，加入方随后超时。**不能把根因认定为云浏览器限制、NAT、TURN 服务、信令服务或某一个应用缺陷。**

应用代码确有一处可复现的计时阶段混用：房主的 12 秒 HELLO 期限包含了尚未完成的 ICE / DataChannel 建立过程，而客机只有在 DataChannel 打开后才发送 HELLO。它可能终止慢连接；当前日志没有记录房主实际执行关闭的原因和时刻，因此尚不能证明它导致了本次失败。

证据记录：`docs/hollow-pines-evidence/v03-cloud-webrtc.json`。SDP 成功不等于 ICE 连通，ICE gathering `complete` 也不代表找到了可用路径。协议版本校验、玩家分配、物资同步等业务逻辑在 DataChannel 建立后才执行；当前证据不支持先把故障归于这些逻辑。

## 已核对的源码

| 项目 | 固定证据 |
|---|---|
| 应用 | `dist/network.js`，协议 `hollow-pines-v3-diurnal` |
| 应用 SHA-256 | `a3baf3475bb1900a37501fda86e265383700ea3523240466853b92ab21cd35bc` |
| 实际运行 PeerJS | 1.5.5；`dist/vendor/peerjs.min.js` 与锁定 npm 包的同名文件逐字节一致 |
| PeerJS SHA-256 | `7604d8c31bec4f134b0d15c2d80b1d095ea18af005354f439f14291fcd7b4168` |
| 固定版本源代码 | 对照该 npm 包 `peerjs.min.js.map` 的 `sourcesContent`：`lib/peer.ts`、`lib/dataconnection/DataConnection.ts`、`lib/negotiator.ts`、`lib/util.ts` |

构建会把官方 source map 放入 `vendor/peerjs.min.js.map`，可按上述源文件键复核；不用以最新版文档的默认配置替代实际 1.5.5 运行代码。

### 1. 房主计时在通道打开之前启动

当前应用顺序：

1. 房主 `peer.on('connection')` 调用 `accept(conn)`。
2. `accept()` 立即创建 12 秒计时器：未收到 HELLO 就执行 `conn.close()`。
3. 客机 `join()` 创建连接并开始 16 秒等待。
4. 客机只在 `conn.on('open')` 内发送 HELLO；房主收到后才清除 12 秒计时器并发送 WELCOME。

固定版本 PeerJS 的 `lib/peer.ts` 在处理 OFFER、创建并登记 DataConnection 后就发出 `connection` 事件；它不是 DataChannel 可读写的保证。[DataConnection 文档](https://peerjs.com/client/api/data-connection) 将连接就绪定义为其自己的 `open` 事件。

因此，一个在房主收到 OFFER 后超过 12 秒才准备就绪的连接会被应用提前关闭，即使客机的 16 秒窗口尚未结束。这是代码层面的明确时间上限；是否解释本次 ICE 停在 `new` 仍需真实关闭日志。

### 2. 关闭原因可能未出现在现有日志中

PeerJS 1.5.5 的 `DataConnection.close()` 先清理 Negotiator / RTCPeerConnection 并移除连接，随后检查 `this.open`。连接还没打开时会直接返回，不发出应用目前依赖的 DataConnection `close` 事件。

当前房主计时器在关闭前没有记录原因，也没有保存最后一份 RTC 统计。因此“房主没有响应”的客机最终提示不足以区分应用主动关闭和底层连接失败。下一轮需要在调用关闭前记录阶段、持续时间与原因，而不是只增加等待时间。

### 3. Peer 级错误没有结束正在等待的 join

`openPeer()` 成功后收到 Peer 级 `error` 只调用 `fail()`；`join()` 的 Promise 监听了 DataConnection 错误，却没有收到这个 Peer 级失败作为拒绝结果。固定版本 Negotiator 在 SDP / candidate 处理异常时会向 provider Peer 上报 WebRTC 错误。

这意味着某些真实错误可以先出现，随后被 16 秒通用超时覆盖。客户端当前诊断主要保存翻译后的 `message`，没有完整保留错误类型与失败阶段。此处是明确的错误传播 / 诊断缺口，**并非本次记录已经发生该异常的证据**。

### 不应据此作出的推断

- 实际 1.5.5 包已经包含 STUN 与两个公共 TURN 入口，不能说“没有 TURN”。配置存在不证明服务可达、凭据有效或已经取得 relay candidate。
- 已有 SDP 不证明后续 trickle ICE candidate 全部成功交换。
- 房间码与目标 Peer 已进入 SDP 交换，通用“检查房间码”提示不能作为实际根因。
- `_resumeToken` 和 `tokens` 当前没有实现会话恢复；`peer.reconnect()` 恢复的是信令连接。不要将现有状态提示理解为已完成游戏重连或房主迁移。

## 下一轮最小工作顺序

**当前部署期间不实施运行代码改动。** 部署后先读取真实 CI 的 `webrtc-report.json`、两端截图及错误阶段。若 CI 指向相同的慢建立 / 提前关闭路径，准备以下局部修复；若 CI 成功，保留云测试为未解决的特定环境记录，再优先做不同设备与网络测试。

1. **补足阶段记录。** 分别记录信令就绪、收到 OFFER / SDP、ICE 状态、DataChannel open、HELLO、WELCOME、主动关闭及失败原因。记录本地/远端 candidate 数量与类型、选中 pair、发送/接收字节数；不保存 IP、完整 SDP 或凭据。使用 `addEventListener` 增加观察器，不覆盖 PeerJS 已使用的 `onicecandidate`。
2. **分开两种超时。** ICE / DataChannel 建立使用独立、两端协调的总期限；HELLO / WELCOME 的短期限从通道实际打开后开始。任何超时都带阶段原因清理连接。Peer 级致命错误应结束当前 join，保留错误类型，避免随后被通用超时覆盖。
3. **添加延迟打开回归。** 模拟连接在 12 秒之后、总建立期限之前才发出 open，然后发送 HELLO，验证成功 WELCOME 和第二名玩家加入；另测建立超时、打开后不发 HELLO、Peer 级错误、清理后无悬挂计时器。此测试只证明协议与生命周期，不能作为真实 WebRTC 通过证据。
4. **真实两人，再四人。** 使用真实独立客户端，记录不同玩家身份、相同种子与昼夜配置、远端移动、共享物资只领取一次、救援、全流程撤离和离开清理。再覆盖不同设备 / 不同网络。只有实际完成的组别计为通过，AI 或同页替身不算真人联机。
5. **有证据后选择传输后备。** 若缺少可用 relay candidate，验证受控 TURN 配置及短期凭据，并在受控 relay-only 测试中确认真实选中 relay pair 与双向字节流。不要仅因换了配置就宣称问题解决。

## GitHub Pages 与服务器后备的边界

[GitHub Pages 是静态站点托管](https://docs.github.com/en/pages/getting-started-with-github-pages/what-is-github-pages)，可继续承载前端与资源，但不能在该站点内运行常驻房间服务器或 TURN 服务。

[PeerJS 的信令服务器只负责协商](https://peerjs.com/client/faq)。自行部署 PeerServer 不会自动提供 TURN 中继或权威游戏状态。若最终需要 WebSocket 后备，前端仍保留在 Pages，另在获授权的服务上运行 WSS 房间服务，复用 `shared.js` 的输入 / 状态 / 模拟规则。后端位置、资源费用、房间寿命、重连语义和凭据管理需要单独落实，不能在公开仓库或静态前端中存放永久服务密钥。

这只是后续架构选择；当前没有创建、部署或配置任何后备服务。

## 部署后补充：真实 CI 双端通过，云失败仍保留

2026-12-17 01:55（Asia/Shanghai），上述 run 的实际产物记录两个隔离 Chromium context 通过公开 PeerJS 信令建立原生 RTCDataChannel。两端连接与 ICE 均 connected，选中 host↔host / UDP candidate pair，约650 KB与37 KB双向数据。两个不同玩家身份、远端移动124.19模拟单位、共享物资只领取一次均通过；完整浏览器报告23项PASS。原始证据为 `docs/hollow-pines-evidence/ci-browser-report.json`、`ci-webrtc-report.json`，从 artifact 17032065460 下载，未重写测试状态。

这是同一 CI 主机上的两个真实客户端，不是跨设备/NAT/TURN覆盖，也没有验证四人或完整合作撤离。房主 `transportAudit.opened=false` 是只拦截主动创建通道的辅助探针未覆盖入站通道；真实连接和RTC统计双方均open/connected，客机原生DataChannel探针确实打开。下一轮完善入站探针，同时保留原始数据。

CI通过不消除上述12秒HELLO计时混用和Peer级错误传播缺口，修复后仍需真实复测。云浏览器的旧失败为单独INCONCLUSIVE记录，根因尚未证明，不描述为已经修好。
