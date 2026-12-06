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

## 2026-12-06：Dot 云端 NeoForge 安装更新

- 独立任务分支 `feat/dot-neoforge-cloud-install`，新增 `scripts/dot-neoforge-stage.sh` 和 `.github/workflows/dot-neoforge-cloud.yml`。
- 测试候选为 MC 1.21.1 / Java 21 / NeoForge 21.1.262（main 的独立 NPC 工程要求该版本）；不是无条件升级正式实例。采用现有官方下载脚本的 Create 6.0.10、Aeronautics 1.3.2、Sable 2.0.6 版本匹配规则，加独立 REME NPC 0.6.7-dev。实际精确版本、文件哈希及依赖写入报告。
- Actions 在 GitHub 托管临时 Ubuntu 环境安装 NeoForge 客户端、构建独立 NPC、检查顶层 Mod ID 冲突。只上传报告和安装日志，不上传第三方 JAR、账号或存档。不宣称已完成登录、客户端启动、全依赖兼容或完整整合包。
- Dot 云电脑需由 Dot 自己访问现有实例：先只读确定启动器实际 gameDir、加载器版本、所有 Mod ID/版本与配置，再备份存档/配置并比较候选。可在 Dot 上从本分支运行 `bash scripts/dot-neoforge-stage.sh /绝对路径/全新实例目录`，仅在新目录安装，原有路径存在则拒绝操作。当前没有 Dot 部署连接或其完整 Mod 清单；禁止用候选覆盖原实例。仓库当前为 public，不注册 Dot 私有机器为该仓库 self-hosted runner。
- CI 与 Dot 实机验收状态需分别记录；本次尚未验证 Dot 实机。
