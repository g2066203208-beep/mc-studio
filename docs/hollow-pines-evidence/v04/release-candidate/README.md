# Hollow Pines 条件浅检出候选（未启用）

**本轮只归档到 docs，不应用到正式流程、不另开发布。** 原 Pages `49949672394` 已继续越过 Checkout；本目录只保存下一轮可审查候选与离线回归。没有改正式 `.github/workflows/`、`scripts/` 或游戏源码。

## 固定来源与文件

基线为 `95d5c2eb40a17af156567bf7059fcfaae48efa58`，通过 GitHub 固定提交读取原文件，保留为 `baseline-deploy-viewer.yml`、`baseline-reuse-pages-site.sh`。候选为同目录的 `deploy-viewer.yml`、`reuse-pages-site.sh`；`candidate.patch` 仅包含这两个正式路径的拟议差异。

已读根 AGENTS、README、STATUS、HANDOFF、项目索引。没有禁止准备候选的规则；独立分支/PR、不得覆盖其他开发流、复用既有发布、先验证后交付等约束保留。当前工作区是恢复的源码快照，不是假称为已提交 Git worktree。

## 最小改动

1. `Checkout viewer`：只有 `push` 且提交消息以 `hollow-pines:` 开头时 `fetch-depth=1`，所有其他事件仍为 `0`。YAML 的其他结构、全部构建/Node/浏览器验证、并发与部署步骤不变。
2. `reuse-pages-site.sh`：基线必须为合法 40 位 hex SHA；如果本地缺该提交且当前仓库为 shallow，最多执行一次 `git fetch --no-tags --depth=1 origin "$sha"`。不 checkout、不 reset、不 unshallow、不拉 tags；失败保持 `reused=false`，继续完整构建。
3. 明确处理 `git diff` 非零退出，禁止把无法比较误当作“没有非白名单变化”。
4. 把原 `git diff | grep -Ev | grep -q` 改为已成功保存的 diff 文件和单次 `grep -Eqv`，避免大量输出时 `pipefail` / SIGPIPE 使判断错误。白名单正则本身未变。

`reuse` 只需 `cat-file` 验证两个 commit 及 `git diff` 比较其快照；它不需要完整祖先链。因此两个独立 depth-1 快照足以执行该比较。**这不等于已经验证完整发布链无其他历史依赖。** 后续 `prepare-blueprint-site.sh` 仍有不带 depth 的 `git fetch origin library_commit`，可能再次获取历史，须在后续批次分别评估。

## 语义与风险边界

- Hollow Pines 源码原本不在 `reuse` 的白名单；实际修改游戏时仍会运行既有完整构建与验证。此候选首先减少检出历史的可能下载量，不增加新的免检路径。
- 原脚本最多尝试 10 个成功运行；浅库候选只额外取一个缺失基线。若最先取到的产物过期，而后面的 SHA 尚不存在，可能减少缓存命中，仍安全回完整构建。完整仓库不会增加 fetch。
- 当前快照和固定基线自身可能仍很大；GitHub 精确 SHA fetch 的权限/网络及后续取库步骤均可能影响总耗时。**没有测得 GitHub Checkout 加速，不承诺时间收益。**
- 现有完整发布/复用会处理其他网页路径；候选不改其行为，也不把它描述为“只有 Hollow 文件发生字节变化”的新 overlay 路线。
- 下一轮启用须独立审查、检查 running/pending 队列，并由同一个既有 workflow 执行。当前运行正常推进，不是切换条件。

## 可复现测试

```bash
python docs/hollow-pines-evidence/v04/release-candidate/test_release_fix.py
```

依赖 Python、Git、Bash、PyYAML。测试仅在本目录临时子目录创建真实 Git 工作仓库和本地 bare origin，通过 `file://` 执行真实 shallow clone / 精确 fetch；GitHub CLI 被本地 stub 替代，禁止其他 Git 网络协议。临时仓库完成后清理，结果保存 `test-results.json`。

本次 **11 项通过**：缺失基线可精确取回且快照 diff 正确；Hollow/其他非白名单改动回完整构建且 HEAD/源码不变；允许的 skin 快照仍可按旧逻辑复用；不存在的合法 SHA fetch 失败回完整构建；完整仓库无新增 fetch；多个候选最多一次 fetch；非法 SHA 被跳过；真实 Git 缺失 ref 导致 diff 失败时不下载产物；6,000 个非白名单路径（超过 128 KiB）不可误复用；API 失败回完整构建；YAML 可解析且除条件 depth 外与基线结构完全相同，Bash 语法通过。

这是离线 Git 语义、失败路径与工作流结构回归；没有新 Actions、浏览器或部署实测。
