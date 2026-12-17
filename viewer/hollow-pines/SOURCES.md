# Hollow Pines 0.4 · 来源与许可

## 原创内容

项目中的地形生成、地图布局、建筑及道具构造、角色与敌人几何、动作计算、玩法规则、界面、程序音效及联机适配代码为本次演示实现。没有从 Darkwood 提取模型、贴图、音乐、声音或关卡资源。参考方向为俯视恐怖生存体验，项目不声称与该游戏存在授权或官方关系。

当前 0.4 的地面、树皮、树叶、木板和角色表面均由 `world3d.js` 中的原创像素簇与有限色板生成；运行时不加载下列照片 PBR 贴图。构建也不再下载这些旧资产。

以下清单保留 0.3 的历史来源与哈希，便于追溯已有发布内容。它们不是 0.4 视觉效果的来源。

## 0.3 历史 PBR 材质（0.4 已停用）

| 素材 | 作者 | 使用的文件 | 官方来源 |
|---|---|---|---|
| Forest Ground 01 | Rob Tuytel | 1K JPEG：Diffuse、OpenGL Normal、Roughness | [Poly Haven / Forest Ground 01](https://polyhaven.com/a/forrest_ground_01) |
| Bark Brown 02 | Rob Tuytel | 1K JPEG：Diffuse、OpenGL Normal、Roughness | [Poly Haven / Bark Brown 02](https://polyhaven.com/a/bark_brown_02) |

两个官方素材页均注明作者和 CC0。许可说明：[Poly Haven Asset License](https://polyhaven.com/license)。这里只使用下载的素材文件，不包含网站页面、商标或宣传预览图。

`assets/pbr/sources.json` 是完整下载清单，记录每个文件的官方直接下载 URL、来源页面、作者、许可、字节长度及 SHA-256。文件名中的 `forrest_ground_01` 为上游正式标识，保留其拼写。

| 文件 | SHA-256 |
|---|---|
| `forrest_ground_01_diff_1k.jpg` | `3dd6875cb3908e022a3c45ebbffa5e84c670ff2691fbbb6dc9ea4bff88523800` |
| `forrest_ground_01_nor_gl_1k.jpg` | `32528a7cdee962cc0b248ee4023a74d0df175737ea90e1eb425122351e0bdab4` |
| `forrest_ground_01_rough_1k.jpg` | `30d8b56a03d7b12da16f58011b675662a40e58e1cdc768119a5f03968140058c` |
| `bark_brown_02_diff_1k.jpg` | `920fa0bed0c9d78c1d530e99795113afd532d7db746de440f4a85d7c83ed0f1a` |
| `bark_brown_02_nor_gl_1k.jpg` | `0d5e691e8ad8bcd093a3587887fda2a6b4a948b5708a4f256f7919584c6eb857` |
| `bark_brown_02_rough_1k.jpg` | `68125592de36e15bae7aa6db85c4d135aeb7e5653199ba226483a70f6d69837d` |

## 软件依赖

| 依赖 | 锁定版本 | 用途 | 来源与许可 |
|---|---|---|---|
| Three.js | 0.180.0 / r180 | WebGL 三维渲染与官方附加模块 | [官方仓库](https://github.com/mrdoob/three.js/tree/r180)，[MIT License](https://github.com/mrdoob/three.js/blob/r180/LICENSE) |
| PeerJS | 1.5.5 | 公共信令与 WebRTC DataChannel 适配 | [官方仓库](https://github.com/peers/peerjs)，[官方文档](https://peerjs.com/docs/)，MIT License；构建产物附 `vendor/peerjs-LICENSE` |

依赖版本以 `package-lock.json` 为准。发布包应保留 `vendor/three/LICENSE` 和 `vendor/peerjs-LICENSE`，以及其他实际分发依赖自带的版权与许可文件。原项目实现的许可按仓库声明处理；外部素材的 CC0 和依赖的 MIT 不自动变更整个项目的许可。

核对日期：2026-12-17（Asia/Shanghai）。材质作者与许可已对照 Poly Haven 官方页面；下载文件校验以随包的 `assets/pbr/sources.json` 为准。

2026-12-17 v0.5：五层闭合枝簇、四色叶面、竖屏投影视野、日间保色组合与本地保存模块均为项目原创实现；无新增外部资产或依赖。色调映射仍调用固定 Three r180 的 MIT shader chunk，未替换授权来源。


2026-12-17 12:29：三闭合针簇与低档四面体网格由 `world3d.js` 中原创参数化几何生成，源文件与提交Git哈希为版本追踪依据。无新增外部素材或依赖。

2026-12-17 13:29：原创 `terrainPalette` 5类×4色的林地纹理；实际树干位置生成有限半径针叶腐殖层，路面与路肩独立，大小仍512×512 RGBA。种子73013/42/912345生成字节SHA256由world3d-geometry.test.mjs固定回归。无外部资产。


2026-12-17 18:34：原创外延远景三层六尖针叶冠体与种子散布由 `world3d.js` 实时生成，复用既有原创32px针叶图集，无新增第三方素材或依赖；Git源文件blob及提交哈希为版本追踪依据。

2026-12-17 19:30：原创双针簇松枝闭合几何与每簇 UV 由 world3d.js 生成，复用原创针叶图集，无新增第三方素材或依赖；源码 Git blob/commit 追踪。

2026-12-17 20:35：原创双针簇垂向比例随枝长限制，高低档共用，无新增资产或依赖；源码 Git blob/commit 追踪。

2026-12-17 21:34：原创林地双尺度图集（512宏观分类、1024实际像素），针叶短划、路面碎石、苔藓边缘均为 world3d.js 参数化有限色板，不使用外部贴图；Git源文件哈希记录版本。无新增依赖。


2026-12-17 22:34：原创抖动林床微图案与三维分叉枯枝，world3d.js 参数化生成、复用原创树皮图集。无新增外部素材或依赖，源码Git blob/commit追踪。

2026-12-17 23:28：原创本地遮挡定位符，由 render.js 参数化生成单个32三角网格，颜色与尺寸不使用外部素材；Git源文件blob/commit追踪。
