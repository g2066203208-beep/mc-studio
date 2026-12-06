# AeroWorld 原生建筑直播接入 v0.1
本分支延续 PR #35 的 viewer/aero-world，而非新建浏览器游戏。native.html 是真实远程画面入口。默认只读，未连接时明确显示未连接。它没有自行运行 Java，也没有已配置的公网主机。

## 主机部署（独立持久化 Linux 主机，非 GitHub Pages）
使用已有完整实例安装工具（main 的 projects/instance-cloud-20261206），严格安装 45 JAR、核对 63 Mod ID。单独 checkout 原生施工 PR #159，按其 prepare.py 生成隔离世界和施工 harness；不得使用私人存档。安装 x11vnc、novnc、websockify、xvfb、xauth 及施工所需依赖。使用 x11vnc -storepasswd 交互生成专用密码文件并 chmod 600。不要提交凭据。将 VNC_PASSWORD_FILE 设置为其绝对路径。
在隔离主机上从施工工作树调用：
```bash
xvfb-run -a -s '-screen 0 1280x720x24' bash /path/to/relay.sh --view-only -- bash projects/aerogarage-workshop/tooling/run.sh /path/to/isolated-instance /path/to/evidence
```
该模式直接观看真实施工流程；原施工脚本完成或失败后串流会结束。relay.sh 也可以包装持续运行的原生客户端命令。默认两个端口只绑定 loopback；不要公开 VNC 或未认证的 WebSocket。配置独立 HTTPS 反向代理、身份认证、WebSocket upgrade、访问控制和持久化存储后，才将私有 vnc.html 地址交给页面。默认服务器强制只读。私有操作员如需键鼠控制，必须另行明确启用 --control 并使用专属身份验证的会话；禁止把控制端与观看端混用。iframe 若被 CSP 或登录策略阻止，使用独立窗口。
noVNC 是初期真实窗口串流方案，鼠标相对移动、延迟、帧率和手机操作待测；需要更低延迟可评估 WebRTC。不得把远程页面加载成功视为游戏已进入世界。
参考：https://novnc.com/noVNC/docs/EMBEDDING.html 与 https://docs.github.com/en/actions/reference/limits 。

## 验收
- 网页可打开、HTTPS 地址校验、断开并明确无连接状态。
- 真实客户端进入隔离世界、精确 Mod ID、实际方块模型和动画、原版与 Mod 方块互动。
- 同一世界实时观看施工、截图和 NBT 回导；Create 传动，Sable 组装、驾驶、碰撞、拆装回写逐项实机测试。
- 当前仅入口和私有串流脚本；无部署主机、无连接画面、无实际功能验收、无持续自动施工。现有 GitHub Pages 发布配置未确认，不修改原站线上分支。
