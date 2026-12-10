# REME Living Skin — 原版双层动态纹理
研发状态：alpha.2；仅本地玩家、明确授权的区域和预绘制 PNG 帧。不是已验证的完整游戏成品。
沿用 mc-studio/mods/npc 的 NeoForge 1.21.1 / 21.1.262 / Java 21 / ModDevGradle 2.0.148。
不增加模型、骨骼、渲染层或几何体。保留原版 Steve/Alex 的体型、UV、盔甲和外层开关。
每个身体部分 6 个面，6 个部分 x 6 x 2 层 = 72 个独立 UV 面。可手工标注任意眼睛或纹理区域。
运行时只替换明确匹配的本地玩家皮肤纹理引用，保留原 PlayerSkin 的其余字段。
没有配置、校验失败或未匹配均回退原版；不联网、不发布第三方皮肤。暂不支持远端玩家自动识别、真实头发几何飘动、连续亚像素形变和自动语义识别。

## 配置（重启客户端生效）
第一次启动在 latest.log 找到 LivingSkin local binding 行，记录 UUID、sourceTexture、model。
创建 config/reme_livingskin/<UUID>/，放入原始 skin.png、profile.json 和区域 mask/帧文件。
profile.json:
```json
{"version":1,"sourceTexture":"从日志复制","model":"WIDE","sha256":"原始 PNG 文件 SHA256","regions":[{"driver":"BLINK","mask":"eye-mask.png","frames":["skin.png","eye-half.png","eye-closed.png"],"period":93,"offset":0}]}
```
所有 PNG 为 64x64；mask 的非透明像素为允许变更的 UV 像素；每一帧必须是完整皮肤且 mask 之外完全等于原图。
多个区域必须不重叠。支持 BLINK / IDLE / MOVE / LOOK_X / LOOK_Y / HURT / SLEEP / EYES。BLINK/IDLE/MOVE 由 20Hz tick 驱动，离散帧；LOOK_X/Y 以转头和俯仰角选帧，不是真实眼球追踪。眼白、肤色、无瞳孔、无眼角色由作者标注，不猜。
注意 sourceTexture 与文件 hash 仅验证配置绑定及本地文件完整性，尚未对实际 GPU 原皮肤做逐像素比对。不要拿错误皮肤制作 profile。
运行 `gradle verifySkinCore build`；CI 核验独立 jar。没有实机视觉证据之前不声明画面或兼容性通过。

## Alpha.2 组合眼睛驱动
EYES 必须提供 7 帧：neutral, left, right, up, down, half, closed。睡眠优先闭眼；自然眨眼覆盖视线帧；其他时间由头身相对转角、俯仰角选择方向。无瞳孔或不支持某方向时该帧应原样复制 neutral，绝不自动绘制假瞳孔。独立区域可设置不同 offset。当前仍是 64×64 离散帧，不是亚像素形变。
## 私有本地皮肤复现工具
`python -m pip install pillow`
`python tools/build_pilot.py /path/to/skins.zip /path/to/output`
按 SHA256 匹配18张已人工圈定区域的实际样本；16张动画原型，2张反例保留。记录所有72个UV面非透明像素计数；保护未标注像素和基础层透明度。原始皮肤和预览素材不纳入公开仓库。当前仅初步人工原型，不是2967张剩余皮肤已经复核，也不是游戏实测通过。
## 研究记录
见 RESEARCH.md。下一阶段：全身标注器、批量数据审查、连续变形合成器、游戏画面验证、与 EMF/ETF/第一人称/盔甲的共存策略。所有第三方样本留本地，公开仅上传授权代码、合成测试素材及汇总。

## Alpha.3 research core
See NATIVE-SURFACE-CONTRACT.md. ContinuousEye is an explicit-patch CPU reference compositor with floating-point gaze, dilation, curved lid coverage and continuous blink timing. It is not wired to the existing Minecraft runtime. The current playable runtime still requires alpha.2 manual profiles. No automatic or multiplayer support is claimed.

## Alpha.4 automatic experimental runtime
No profile is required for the conservative supported eyes. Reads already-decoded vanilla skins; recognizes 18 exact pilot fingerprints (16 animations, 2 preserve controls), plus unoccluded mirrored two-pixel eyes only when local context agrees. Unknown layouts remain vanilla. Temporary 256x256 UV atlas, continuous eye poses, no new geometry. Local and remote players separately tracked; max 16 active textures, cleanup after 10 seconds and world changes. config/reme_livingskin/auto.properties enables global/remote/per-player/per-fingerprint switches; existing explicit local profiles take priority. EMF/ETF/3D Skin Layers installed => entire renderer bypassed for safety, not yet a region-level adapter. No in-game editor, automatic hair/cloth or verified multiplayer yet. No claim of full corpus semantic coverage. See ALPHA-04.md.

## Alpha.6 — F8 skin editor
F8 opens the local on-device editor in world; choose player, global/remote/player/skin switches, select detected regions on full atlas, toggle individual eyes, and add manual blink or pupil regions on any of 72 faces. Add blink: two corners then lid sample. Add pupil: additionally choose pupil sample and pupil-free backing sample. Marks persist per normalized skin hash and model, overlapping manual mark replaces automatic patch. Undo removes last mark; Reset clears manual marks. No source skin mutation. Existing renderer-conflict bypass still applies; UI and remote rendering require real-client verification. Layout and English labels are initial; this is not a full editor or completed corpus. 

## Alpha.7 surface animation
F8 cycles Options / Eyes / Surfaces. Mark Hair or Cloth on any UV face with two corners; animated texture only, pin rectangle edges and preserve all alpha, reject eye overlap. No added geometry or automatic hair/cloth semantic recognition. Live UV preview, independent face-group blink timing, natural irregular blink schedule, per-player surface switches, and runtime first-change witness log. Preview deliberately shows motion even if a player is disabled; actual world honors settings. Not tested in a real client yet.

## Alpha.8 corpus batch 001
Exact atlas/model reviewed records; 72 decisions including 50 eye annotation candidates, 8 protected, 14 deferred. Explicit per-texel multicolor pupil/backing maps. See corpus/PROGRESS.md and tools/corpus_inventory.py. Full corpus not yet semantically reviewed; no raw third-party PNGs bundled.

## Alpha.9 — batch 002 and full Java corpus audit
144 reviewed ledger rows, 90 explicit animation marks, 14 protected, 40 deferred. Local full 2,985 PNG archive ran through actual Java plans: 162 animated source records passed neutral identity, no writes outside masks, three pose samples and original restoration, 0 errors. See corpus/PROGRESS.md and corpus/batch-002-summary.json. The local full index is not distributed publicly. Reproduce with `bash tools/audit_corpus_java.sh /path/skins.zip /path/mod.jar /path/private.tsv`. Actual client visual approval for all skins not claimed.

## Alpha.10 — batch 003
Source indices 144–215 inspected (one duplicate). 71 new exact ledger entries, 17 annotated candidates, 10 protected, 44 deferred. Closure preview rejects lingering pupil and hair artifacts, not just invalid pixels. Full local Java audit: 2,985 records, 178 with effective animation, 367 regions, 534 tested poses, 0 errors. See corpus/batch-003-summary.json. No raw PNGs published.

## Lazy-install target: client-only adaptive presets (development)
The runtime adapts local and remote players from vanilla decoded 64x64 images. It sends no custom network payload, changes no server/player data, and does not rewrite a skin file or alter the original model/cape/elytra. The existing compatibility guard returns vanilla when a conflicting renderer is installed. The 2985-skin website is a QA corpus; it is not a runtime dependency. F8 now includes Presets: AUTO (default conservative), Head eyes, Multi-eye (opt-in exploratory all-face detection), Manual only, Original. Presets persist per normalized skin hash and model; manual corrections win over auto except in Original. Invalid or fully/partly occluded patches are excluded by the strict runtime alpha and visibility guard. Unsupported/ambiguous skins may remain vanilla until user correction. Nearby textures are bounded; own skin gets priority and distant remotes update at a lower rate. The implementation still needs real client and vanilla-server multiplayer regression, including unmodded clients, other renderer combinations, crowded servers and skin changes. No claim of guaranteed compatibility or all semantic eyes recognized. Existing website draft corrections are NOT blindly imported into runtime presets; only validated fingerprint rules are eligible.
