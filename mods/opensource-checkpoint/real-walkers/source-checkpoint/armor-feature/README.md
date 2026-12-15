# 白模与像素材质生成器 · Godone 迁移用源码
Java 21 可独立验。包名及资源命名空间对齐公开恢复检查点 Real Walkers；近期正式 Godone 源码及客户端尚未合并/实测，勿将本目录作为新模组另装。
- `ArmorWhiteModel`：根据结构化语义或游戏上下文生成新的几何，不拷贝参考模型坐标与 RGB。
- `PixelFacetMaterials`：通用的网格像素风格，不依赖盔甲模型。固定的共同项是精确透明轮廓、成块的明暗和方向性细节；金属才用硬亮边，布以大片褶影、皮革以短缝线、木以顺纹、石以错层、陶瓷以少量平滑窄亮边表达。
- `ArmorMaterialPass`：在生成出来的零件上按**材料类型**输出像素，不按实体厚薄猜测材质，不重绘或挪动 UV。对已有图集应由宿主提供每个 UV 岛的有效掩模。
- `verify.sh`：Java 21 无渲染服务器验证；输出六种材质样例和三种盔甲几何在 build/。
- 规范中的抽象来自玛莲妮亚结构取样与 V3 上色课题；研究参考 [ShapeAssembly](https://rkjones4.github.io/shapeAssembly.html) 和 [Derek Yu 像素画教程](https://derekyu.com/makegames/pixelart.html)。未训练模型权重；文本入口需要宿主真正的语言规划器。
