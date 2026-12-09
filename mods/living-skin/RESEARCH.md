# 技术路线核对 2026-12-09
需求硬约束：原版两层皮肤、零附加几何体、所有区域允许独立纹理动画。
已有工程基准：mods/npc/build.gradle、gradle.properties、.github/workflows/npc-standalone.yml。
## 参考
- Fresh Moves https://modrinth.com/resourcepack/tras-fresh-player ; https://github.com/IthanMendoza/Fresh-Moves ：player.jem / player_slim.jem 存在 eyes 子模型；它不是纯纹理替换，不能照抄几何结构。
- ETF https://github.com/Traben-0/Entity_Texture_Features ：ETFPlayerTexture 从皮肤编码读取 blink 和 jacket choice；ETFTexture 管理 blinkIdentifier、blink2Identifier。借鉴状态/贴图分离，不复制固定 UV 元数据布局。
- EMF https://github.com/Traben-0/Entity_Model_Features ：动画表达式、模型状态；不依赖其模型替换能力。
- SkinsAndCapes https://github.com/CodeAndCubes/SkinsAndCapes ：core/platform/LiveTexture.java、Platform.java、SkinAnimator.java；纯 Java 核心与版本渲染适配层分离，原皮肤纹理 getter 接入思路。我们不下载网络皮肤。
- 3D Skin Layers https://modrinth.com/mod/3dskinlayers ：替换外层为 3D 模型，与本项目限制相反，只作为兼容检查对象。
- NeoForge 1.21.1 API https://lexxie.dev/neoforge/1.21.1/net/minecraft/client/renderer/texture/DynamicTexture.html ; https://lexxie.dev/neoforge/1.21.1/net/minecraft/client/resources/PlayerSkin.html ; https://lexxie.dev/neoforge/1.21.1/com/mojang/blaze3d/platform/NativeImage.html ：可注册动态纹理、像素上传、保留 PlayerSkin 模型标识。
## 取舍
仅以纹理运动模拟头发/衣袖/衣摆纹理变化，不能让轮廓伸出原有立方体；如果需要亚像素平滑，应在原有 UV 上将 atlas 放大至 128/256，按整数像素对齐并对区域限制形变，不增加几何体。尚未实现。
每个语义区域用独立 mask + frame + driver；允许正脸、背面、脚底、手臂、外层、独眼、多眼、无眼。人工复核之前不默认启用自动候选。眼睛不能用肤色或眼白阈值作为唯一标准。
兼容门槛：原版客户端 + NeoForge，然后 ETF、EMF/Fresh Moves、3D Skin Layers、第一人称、盔甲和不同 GUI；当前均未实测。对其他纹理替换器不声称兼容，未来需要定义渲染优先级并验证。
